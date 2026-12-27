package com.auraplayer

import com.auraplayer.data.repository.UPDATE_MANIFEST_PUBLIC_KEY_SPKI_BASE64
import com.auraplayer.data.repository.VersionJsonPayload
import com.auraplayer.data.repository.parseVersionJsonPayload
import com.auraplayer.data.repository.updateManifestRejectionReason
import com.auraplayer.data.repository.updateManifestSigningBytes
import com.auraplayer.data.repository.verifyUpdateManifestSignature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Firma ECDSA del manifiesto version.json y consistencia con la clave publicada. */
class UpdateManifestSigningTest {
    private fun baseDir(): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        return if (File(base, "app").exists()) base else base.parentFile ?: base
    }

    private fun rootFile(rel: String): File = File(baseDir(), rel)

    private fun testKeyPair(): KeyPair =
        KeyPairGenerator.getInstance("EC").run {
            initialize(ECGenParameterSpec("secp256r1"))
            generateKeyPair()
        }

    private fun signedPayload(
        keyPair: KeyPair,
        versionCode: Long = 315L,
        versionName: String = "8.2.0",
        downloadUrl: String = "https://github.com/davidchaparro780-wq/D4ve/releases/download/v8.2.0/app-release.apk",
        sha256: String = "a".repeat(64),
    ): VersionJsonPayload {
        val canonical =
            updateManifestSigningBytes(
                versionCode = versionCode,
                versionName = versionName,
                downloadUrl = downloadUrl,
                sha256 = sha256,
            )
        val signature =
            Signature.getInstance("SHA256withECDSA").run {
                initSign(keyPair.private)
                update(canonical)
                sign()
            }
        val sigBase64 = Base64.getEncoder().encodeToString(signature)
        val json =
            "{\"versionCode\":$versionCode,\"versionName\":\"$versionName\"," +
                "\"downloadUrl\":\"$downloadUrl\",\"changelog\":\"Notas\"," +
                "\"fileSizeMb\":10.7,\"sha256\":\"$sha256\",\"signature\":\"$sigBase64\"}"
        return requireNotNull(parseVersionJsonPayload(json))
    }

    @Test
    fun `valid manifest signature verifies and tampering any signed field is rejected`() {
        val keyPair = testKeyPair()
        val publicKey = Base64.getEncoder().encodeToString(keyPair.public.encoded)
        val payload = signedPayload(keyPair)

        assertEquals("a".repeat(64), payload.sha256)
        assertTrue(verifyUpdateManifestSignature(payload, publicKey))

        assertFalse(verifyUpdateManifestSignature(payload.copy(versionCode = 316L), publicKey))
        assertFalse(verifyUpdateManifestSignature(payload.copy(versionName = "8.2.1"), publicKey))
        assertFalse(
            verifyUpdateManifestSignature(
                payload.copy(downloadUrl = "https://github.com/davidchaparro780-wq/D4ve/releases/download/v9.0.0/app-release.apk"),
                publicKey,
            ),
        )
        assertFalse(verifyUpdateManifestSignature(payload.copy(sha256 = "b".repeat(64)), publicKey))
        assertFalse(verifyUpdateManifestSignature(payload.copy(signature = ""), publicKey))
        assertFalse(verifyUpdateManifestSignature(payload.copy(signature = "AAAA"), publicKey))

        val otherPublicKey = Base64.getEncoder().encodeToString(testKeyPair().public.encoded)
        assertFalse(verifyUpdateManifestSignature(payload, otherPublicKey))
        assertFalse(verifyUpdateManifestSignature(payload, "no-es-clave"))
        assertFalse(verifyUpdateManifestSignature(payload.copy(sha256 = ""), publicKey))
    }

    @Test
    fun `manifest rejection reasons cover missing sha signature and unsafe url`() {
        val keyPair = testKeyPair()
        val publicKey = Base64.getEncoder().encodeToString(keyPair.public.encoded)
        val valid = signedPayload(keyPair)

        assertNull(updateManifestRejectionReason(valid, publicKey))
        assertTrue(updateManifestRejectionReason(valid.copy(sha256 = ""), publicKey)!!.contains("SHA-256"))
        assertTrue(updateManifestRejectionReason(valid.copy(signature = ""), publicKey)!!.contains("firma"))
        val evil = signedPayload(keyPair, downloadUrl = "https://evil.example/app-release.apk")
        assertTrue(updateManifestRejectionReason(evil, publicKey)!!.contains("host"))
        assertTrue(updateManifestRejectionReason(valid, "clave-invalida")!!.contains("firma"))
    }

    @Test
    fun `canonical signing payload matches release workflow format`() {
        val expected =
            "dave-update-manifest-v1\n315\n8.2.0\n" +
                "https://github.com/davidchaparro780-wq/D4ve/releases/download/v8.2.0/app-release.apk\n" +
                "${"A".repeat(64).lowercase()}\n"
        val actual =
            updateManifestSigningBytes(
                versionCode = 315L,
                versionName = " v8.2.0 ",
                downloadUrl = " https://github.com/davidchaparro780-wq/D4ve/releases/download/v8.2.0/app-release.apk ",
                sha256 = "sha256:${"A".repeat(64)}",
            ).toString(Charsets.UTF_8)
        assertEquals(expected, actual)
    }

    @Test
    fun `pinned public key matches repository pem and is a valid ec key`() {
        val pem = rootFile("scripts/update-manifest-public.pem").readText()
        val pemBase64 =
            pem.lineSequence()
                .filterNot { it.startsWith("-----") }
                .joinToString("")
                .filterNot { it.isWhitespace() }
        assertEquals(UPDATE_MANIFEST_PUBLIC_KEY_SPKI_BASE64, pemBase64)

        val key =
            KeyFactory.getInstance("EC").generatePublic(
                X509EncodedKeySpec(Base64.getDecoder().decode(UPDATE_MANIFEST_PUBLIC_KEY_SPKI_BASE64)),
            )
        assertEquals("EC", key.algorithm)
        assertNotNull(key.encoded)
    }

    @Test
    fun `release workflow signs manifest with secret and verifies against public key`() {
        val workflow = rootFile(".github/workflows/release.yml").readText()
        assertTrue(workflow.contains("secrets.UPDATE_MANIFEST_PRIVATE_KEY"))
        assertTrue(workflow.contains("\"dave-update-manifest-v1\\n\""))
        assertTrue(workflow.contains("scripts/update-manifest-public.pem"))
        assertTrue(workflow.contains("\"signature\""))
        assertTrue(workflow.contains("\"openssl\", \"dgst\", \"-sha256\""))
        assertTrue(workflow.contains("\"-verify\""))
    }
}
