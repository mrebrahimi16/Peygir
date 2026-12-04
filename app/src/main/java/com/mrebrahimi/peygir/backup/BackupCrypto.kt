package com.mrebrahimi.peygir.backup

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCrypto {
    private val MAGIC = byteArrayOf('P'.code.toByte(), 'G'.code.toByte(), 'E'.code.toByte(), 1)
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 30_000
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128

    fun encrypt(plainBytes: ByteArray, password: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }

        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainBytes)

        return ByteBuffer.allocate(MAGIC.size + SALT_LEN + IV_LEN + cipherBytes.size)
            .put(MAGIC)
            .put(salt)
            .put(iv)
            .put(cipherBytes)
            .array()
    }

    fun decrypt(encryptedBytes: ByteArray, password: String): ByteArray {
        val minLen = MAGIC.size + SALT_LEN + IV_LEN + 16
        require(encryptedBytes.size >= minLen) { "Invalid encrypted backup file" }

        val buf = ByteBuffer.wrap(encryptedBytes)
        val magic = ByteArray(MAGIC.size).also { buf.get(it) }
        require(magic.contentEquals(MAGIC)) { "Unsupported backup header" }

        val salt = ByteArray(SALT_LEN).also { buf.get(it) }
        val iv = ByteArray(IV_LEN).also { buf.get(it) }
        val cipherBytes = ByteArray(buf.remaining()).also { buf.get(it) }

        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(cipherBytes)
    }

    fun encryptText(plainText: String, password: String): ByteArray {
        return encrypt(plainText.toByteArray(StandardCharsets.UTF_8), password)
    }

    fun decryptText(encryptedBytes: ByteArray, password: String): String {
        return String(decrypt(encryptedBytes, password), StandardCharsets.UTF_8)
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
            SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}