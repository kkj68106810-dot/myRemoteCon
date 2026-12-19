package com.myremotecon.protocol.androidtv

import java.math.BigInteger
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey

data class PairingSecretResult(
    val secret: ByteArray,
    val checksumMatches: Boolean,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PairingSecretResult) return false
        return checksumMatches == other.checksumMatches && secret.contentEquals(other.secret)
    }

    override fun hashCode(): Int = 31 * secret.contentHashCode() + checksumMatches.hashCode()
}

object PairingSecret {
    fun compute(
        clientCert: X509Certificate,
        serverCert: X509Certificate,
        pairingCode: String,
    ): PairingSecretResult {
        val clientKey = clientCert.publicKey as? RSAPublicKey
            ?: throw IllegalArgumentException("클라이언트 인증서가 RSA가 아닙니다")
        val serverKey = serverCert.publicKey as? RSAPublicKey
            ?: throw IllegalArgumentException("TV 인증서가 RSA가 아닙니다")
        return compute(
            clientModulus = clientKey.modulus,
            clientExponent = clientKey.publicExponent,
            serverModulus = serverKey.modulus,
            serverExponent = serverKey.publicExponent,
            pairingCode = pairingCode,
        )
    }

    fun compute(
        clientModulus: BigInteger,
        clientExponent: BigInteger,
        serverModulus: BigInteger,
        serverExponent: BigInteger,
        pairingCode: String,
    ): PairingSecretResult {
        val code = pairingCode.trim().uppercase()
        require(code.length == 6) { "페어링 코드는 6자리 16진수여야 합니다" }
        val nonce = try {
            hexToBytes(code.substring(2))
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("페어링 코드는 6자리 16진수여야 합니다", e)
        }
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(unsignedBytes(clientModulus))
        digest.update(unsignedBytes(clientExponent))
        digest.update(unsignedBytes(serverModulus))
        digest.update(unsignedBytes(serverExponent))
        digest.update(nonce)
        val hash = digest.digest()
        val expectedChecksum = code.substring(0, 2).toInt(16)
        return PairingSecretResult(
            secret = hash,
            checksumMatches = (hash[0].toInt() and 0xFF) == expectedChecksum,
        )
    }

    fun unsignedBytes(value: BigInteger): ByteArray {
        val raw = value.abs().toByteArray()
        var start = 0
        while (start < raw.size - 1 && raw[start] == 0.toByte()) start++
        return if (start == 0) raw else raw.copyOfRange(start, raw.size)
    }

    fun hexToBytes(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "hex length must be even" }
        return ByteArray(hex.length / 2) { index ->
            hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }
}
