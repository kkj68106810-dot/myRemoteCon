package com.myremotecon.protocol.androidtv

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.MessageDigest

class PairingSecretTest {
    private val clientMod = BigInteger("C1A2B3C4D5E6F708192A3B4C5D6E7F80", 16)
    private val clientExp = BigInteger("010001", 16)
    private val serverMod = BigInteger("A1B2C3D4E5F60718293A4B5C6D7E8F90", 16)
    private val serverExp = BigInteger("010001", 16)

    @Test
    fun unsignedBytesStripLeadingZeros() {
        val value = BigInteger("00FF", 16)
        assertArrayEquals(byteArrayOf(0xFF.toByte()), PairingSecret.unsignedBytes(value))
    }

    @Test
    fun secretUsesSha256OverKeysAndNonce() {
        val nonce = "B2C3"
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(PairingSecret.unsignedBytes(clientMod))
        digest.update(PairingSecret.unsignedBytes(clientExp))
        digest.update(PairingSecret.unsignedBytes(serverMod))
        digest.update(PairingSecret.unsignedBytes(serverExp))
        digest.update(PairingSecret.hexToBytes(nonce))
        val expected = digest.digest()
        val checksum = "%02X".format(expected[0].toInt() and 0xFF)
        val result = PairingSecret.compute(clientMod, clientExp, serverMod, serverExp, checksum + nonce)
        assertTrue(result.checksumMatches)
        assertArrayEquals(expected, result.secret)
        assertEquals(32, result.secret.size)
    }

    @Test
    fun wrongChecksumIsRejectedLocally() {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(PairingSecret.unsignedBytes(clientMod))
        digest.update(PairingSecret.unsignedBytes(clientExp))
        digest.update(PairingSecret.unsignedBytes(serverMod))
        digest.update(PairingSecret.unsignedBytes(serverExp))
        digest.update(PairingSecret.hexToBytes("B2C3"))
        val expected = digest.digest()
        val wrong = if ((expected[0].toInt() and 0xFF) == 0) "01B2C3" else "00B2C3"
        val result = PairingSecret.compute(clientMod, clientExp, serverMod, serverExp, wrong)
        assertFalse(result.checksumMatches)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonHexCode() {
        PairingSecret.compute(clientMod, clientExp, serverMod, serverExp, "ZZZZZZ")
    }
}
