package com.auraplayer.data.repository

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal object VaultPinCrypto {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PREFIX = "pbkdf2_sha256\$v1\$"
    private const val ITERATIONS = 120_000
    private const val MAX_ITERATIONS = 2_000_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256
    private const val LEGACY_SHA256_HEX_LENGTH = 64

    fun hashPin(pin: String): String {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val derived = derive(pin, salt, ITERATIONS)
        val encoder = Base64.getEncoder().withoutPadding()
        return "$PREFIX$ITERATIONS\$${encoder.encodeToString(salt)}\$${encoder.encodeToString(derived)}"
    }

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun needsUpgrade(stored: String): Boolean = !stored.startsWith(PREFIX)

    fun verifyPin(pin: String, stored: String): Boolean {
        if (stored.startsWith(PREFIX)) return verifyStrong(pin, stored)
        if (isLegacySha256Hash(stored)) return verifyLegacySha256(pin, stored)
        return false
    }

    fun verifyDecoyPin(pin: String, stored: String): Boolean {
        if (stored.startsWith(PREFIX) || isLegacySha256Hash(stored)) return verifyPin(pin, stored)
        return constantTimeEquals(pin, stored)
    }

    private fun isLegacySha256Hash(stored: String): Boolean =
        stored.length == LEGACY_SHA256_HEX_LENGTH &&
            stored.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

    private fun verifyStrong(pin: String, stored: String): Boolean {
        return try {
            val parts = stored.removePrefix(PREFIX).split('$')
            if (parts.size != 3) return false
            val iterations = parts[0].toIntOrNull() ?: return false
            if (iterations !in 1..MAX_ITERATIONS) return false
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(parts[1])
            val expected = decoder.decode(parts[2])
            if (salt.isEmpty() || expected.isEmpty()) return false
            val actual = derive(pin, salt, iterations)
            MessageDigest.isEqual(actual, expected)
        } catch (e: Exception) {
            false
        }
    }

    private fun verifyLegacySha256(pin: String, stored: String): Boolean {
        return try {
            val bytes = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray(Charsets.UTF_8))
            val candidate = bytes.joinToString("") { "%02x".format(it) }
            constantTimeEquals(candidate, stored.lowercase())
        } catch (e: Exception) {
            false
        }
    }

    fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
}

internal object VaultFiles {
    fun hidden(path: String, marked: Set<String>): Boolean =
        path in marked || path.split('/').any { it == ".secure_vault" || it == ".dave_vault" }

    // Reserve a new name even for identical content. Cancellation must never own an older copy.
    fun reserve(dir: File, name: String, mirrors: List<File> = emptyList()): File {
        val original = File(name)
        val extension = original.extension.let { if (it.isEmpty()) "" else ".$it" }
        val occupied = (mirrors + dir).flatMap { it.list().orEmpty().asList() }
            .mapTo(hashSetOf()) { it.lowercase() }
        var index = 0
        while (true) {
            val candidate = if (index == 0) name else "${original.nameWithoutExtension}_$index$extension"
            index++
            if (candidate.lowercase() in occupied) continue
            val file = File(dir, candidate)
            if (file.createNewFile()) return file
        }
    }

    fun writeReserved(file: File, expected: Long, open: () -> InputStream) {
        try {
            val copied = open().use { input -> file.outputStream().use { input.copyTo(it) } }
            check(copied > 0 && (expected <= 0 || copied == expected) && file.length() == copied)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    fun cancelImport(primary: File, ownedMirror: File?) {
        if (ownedMirror != null && ownedMirror.exists()) check(ownedMirror.delete())
        check(primary.delete() || !primary.exists())
    }

    fun publish(source: File, open: () -> OutputStream?, publish: () -> Boolean, rollback: () -> Unit) {
        try {
            val expected = source.length()
            check(expected > 0)
            val copied = checkNotNull(open()).use { out -> source.inputStream().use { it.copyTo(out) } }
            check(copied == expected && publish())
        } catch (e: Exception) {
            rollback()
            throw e
        }
    }

    // Copies a legacy vault file into internal storage, verifies it, then deletes the source.
    // Returns null (without deleting anything) when the copy cannot be verified.
    fun migrateVerified(source: File, destinationDir: File): File? {
        if (!source.isFile) return null
        val expected = source.length()
        if (expected <= 0L) return null
        return try {
            if (!destinationDir.exists() && !destinationDir.mkdirs() && !destinationDir.exists()) {
                return null
            }
            val existing = File(destinationDir, source.name)
            if (existing.isFile && existing.length() == expected && filesEqual(existing, source)) {
                try {
                    source.delete()
                } catch (ignored: Exception) {
                }
                return existing
            }

            val target = reserve(destinationDir, source.name)
            writeReserved(target, expected) { source.inputStream() }
            if (target.length() <= 0L || target.length() != expected) {
                try {
                    target.delete()
                } catch (ignored: Exception) {
                }
                return null
            }
            val deleted = try {
                source.delete()
            } catch (ignored: Exception) {
                false
            }
            if (!deleted && source.exists()) {
                try {
                    target.delete()
                } catch (ignored: Exception) {
                }
                return null
            }
            target
        } catch (e: Exception) {
            null
        }
    }

    private fun filesEqual(a: File, b: File): Boolean {
        if (!a.isFile || !b.isFile || a.length() != b.length()) return false
        return try {
            a.inputStream().buffered().use { left ->
                b.inputStream().buffered().use { right ->
                    val leftBuffer = ByteArray(8192)
                    val rightBuffer = ByteArray(8192)
                    var equal = true
                    while (equal) {
                        val leftRead = left.read(leftBuffer)
                        val rightRead = right.read(rightBuffer)
                        if (leftRead != rightRead) {
                            equal = false
                            break
                        }
                        if (leftRead < 0) break
                        for (i in 0 until leftRead) {
                            if (leftBuffer[i] != rightBuffer[i]) {
                                equal = false
                                break
                            }
                        }
                    }
                    equal
                }
            }
        } catch (e: Exception) {
            false
        }
    }
}
