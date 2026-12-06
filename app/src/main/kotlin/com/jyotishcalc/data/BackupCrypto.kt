package com.jyotishcalc.data

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password protection for backup files (plain JVM crypto, so it is unit-testable off-device).
 * Layout: "JCB1" | iterations:int32 | salt:16 | iv:12 | AES-256-GCM ciphertext+tag.
 * Key = PBKDF2-HMAC-SHA256(password, salt, iterations). The header is authenticated as AAD.
 */
object BackupCrypto {
    private val MAGIC = byteArrayOf('J'.code.toByte(), 'C'.code.toByte(), 'B'.code.toByte(), '1'.code.toByte())
    private const val ITERATIONS = 150_000
    private const val HEADER = 4 + 4 + 16 + 12

    fun isEncrypted(b: ByteArray): Boolean = b.size > HEADER + 16 && b.copyOfRange(0, 4).contentEquals(MAGIC)

    fun encrypt(plain: ByteArray, password: CharArray): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also(rnd::nextBytes)
        val iv = ByteArray(12).also(rnd::nextBytes)
        val header = ByteBuffer.allocate(HEADER).put(MAGIC).putInt(ITERATIONS).put(salt).put(iv).array()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(password, salt, ITERATIONS), GCMParameterSpec(128, iv))
        c.updateAAD(header)
        return header + c.doFinal(plain)
    }

    /** @throws GeneralSecurityException on a wrong password or a modified file. */
    fun decrypt(blob: ByteArray, password: CharArray): ByteArray {
        if (!isEncrypted(blob)) throw GeneralSecurityException("Not an encrypted backup")
        val buf = ByteBuffer.wrap(blob)
        buf.position(4)
        val iterations = buf.int
        if (iterations !in 10_000..5_000_000) throw GeneralSecurityException("Damaged backup header")
        val salt = ByteArray(16).also { buf.get(it) }
        val iv = ByteArray(12).also { buf.get(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(128, iv))
        c.updateAAD(blob, 0, HEADER)
        return c.doFinal(blob, HEADER, blob.size - HEADER)
    }

    private fun key(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
