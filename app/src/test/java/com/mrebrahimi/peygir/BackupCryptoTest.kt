package com.mrebrahimi.peygir

import com.mrebrahimi.peygir.backup.BackupCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupCryptoTest {

    @Test
    fun encryptAndDecryptRoundTrip() {
        val original = "{\"hello\":\"سلام پیگیر\"}"
        val encrypted = BackupCrypto.encryptText(original, "secret1234")
        val decrypted = BackupCrypto.decryptText(encrypted, "secret1234")
        assertEquals(original, decrypted)
    }

    @Test
    fun wrongPasswordFailsDecryption() {
        val encrypted = BackupCrypto.encryptText("data", "right-pass")
        assertThrows(Exception::class.java) {
            BackupCrypto.decryptText(encrypted, "wrong-pass")
        }
    }
}