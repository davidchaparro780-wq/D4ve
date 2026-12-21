package com.auraplayer

import com.auraplayer.data.repository.extractApkSignerCertDigests
import com.auraplayer.data.repository.sha256BytesHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Verifica el respaldo de lectura de firma del APK desde el APK Signing Block
 * (usado cuando PackageManager.getPackageArchiveInfo no devuelve signingInfo).
 */
class ApkSigningBlockTest {

    private fun u32(v: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
    private fun u64(v: Long) = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array()
    private fun lp(bytes: ByteArray) = ByteArrayOutputStream().apply {
        write(u32(bytes.size))
        write(bytes)
    }.toByteArray()

    private fun syntheticApk(certificates: List<ByteArray>, includeSigningBlock: Boolean = true): ByteArray {
        val pilots = if (includeSigningBlock) {
            val signers = ByteArrayOutputStream()
            for (cert in certificates) {
                val signedData = ByteArrayOutputStream().apply {
                    write(lp(ByteArray(0))) // digests
                    write(lp(lp(cert)))    // certificates (un solo certificado)
                    write(lp(ByteArray(0))) // additional attributes
                }.toByteArray()
                val signer = ByteArrayOutputStream().apply {
                    write(lp(signedData))
                    write(lp(ByteArray(4))) // signatures (dummy)
                    write(lp(ByteArray(4))) // public key (dummy)
                }.toByteArray()
                signers.write(lp(signer))
            }
            val schemeValue = ByteArrayOutputStream().apply {
                write(lp(signers.toByteArray()))
            }.toByteArray()
            val pair = ByteArrayOutputStream().apply {
                write(u32(0x7109871a)) // APK Signature Scheme v2 ID
                write(schemeValue)
            }.toByteArray()
            val pairs = ByteArrayOutputStream().apply {
                write(u64(pair.size.toLong())) // pair length = id + value
                write(pair)
            }.toByteArray()
            val blockSize = pairs.size + 24L // pairs + footer size + magic
            ByteArrayOutputStream().apply {
                write(u64(blockSize))
                write(pairs)
                write(u64(blockSize))
                write("APK Sig Block 42".toByteArray(Charsets.US_ASCII))
            }.toByteArray()
        } else ByteArray(0)

        val cdOffset = pilots.size
        val centralDirectory = ByteArray(16) { it.toByte() }
        val eocd = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x06054b50) // EOCD signature
            putShort(0)
            putShort(0)
            putShort(0)
            putShort(0)
            putInt(0)
            putInt(cdOffset)   // central directory offset
            putShort(0)        // comment length
        }.array()
        return pilots + centralDirectory + eocd
    }

    @Test
    fun `extracts signer certificate sha256 from v2 signing block`() {
        val cert = "certificado-der-de-prueba".toByteArray()
        val tmp = File.createTempFile("dave-signed-", ".apk")
        try {
            tmp.writeBytes(syntheticApk(listOf(cert)))
            assertEquals(setOf(sha256BytesHex(cert)), extractApkSignerCertDigests(tmp))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `extracts every signer certificate from signing block`() {
        val certA = "cert-a".toByteArray()
        val certB = "cert-b".toByteArray()
        val tmp = File.createTempFile("dave-multisigner-", ".apk")
        try {
            tmp.writeBytes(syntheticApk(listOf(certA, certB)))
            assertEquals(setOf(sha256BytesHex(certA), sha256BytesHex(certB)), extractApkSignerCertDigests(tmp))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `returns empty when apk has no signing block`() {
        val tmp = File.createTempFile("dave-unsigned-", ".apk")
        try {
            tmp.writeBytes(syntheticApk(emptyList(), includeSigningBlock = false))
            assertTrue(extractApkSignerCertDigests(tmp).isEmpty())
        } finally {
            tmp.delete()
        }
    }
}
