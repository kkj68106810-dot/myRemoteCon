package com.myremotecon.protocol.androidtv

import com.myremotecon.protocol.ProtobufReader
import com.myremotecon.protocol.ProtobufWriter

object PoloStatus {
    const val OK = 200
    const val ERROR = 400
    const val BAD_CONFIGURATION = 401
    const val BAD_SECRET = 402
}

enum class PoloPayload {
    PAIRING_REQUEST,
    PAIRING_REQUEST_ACK,
    OPTIONS,
    CONFIGURATION,
    CONFIGURATION_ACK,
    SECRET,
    SECRET_ACK,
    NONE,
}

data class PoloMessage(
    val protocolVersion: Int,
    val status: Int,
    val payload: PoloPayload,
    val serverName: String? = null,
    val secret: ByteArray? = null,
)

object PoloMessages {
    const val PROTOCOL_VERSION = 2
    const val SERVICE_NAME = "atvremote"
    const val ENCODING_HEXADECIMAL = 3
    const val ROLE_INPUT = 1
    const val SYMBOL_LENGTH = 6

    fun pairingRequest(clientName: String): ByteArray {
        val request = ProtobufWriter().apply {
            writeString(1, SERVICE_NAME)
            writeString(2, clientName)
        }.toByteArray()
        return outer(payloadField = 10, payload = request)
    }

    fun options(): ByteArray {
        val encoding = ProtobufWriter().apply {
            writeVarint(1, ENCODING_HEXADECIMAL)
            writeVarint(2, SYMBOL_LENGTH)
        }.toByteArray()
        val options = ProtobufWriter().apply {
            writeMessage(1, encoding)
            writeVarint(3, ROLE_INPUT)
        }.toByteArray()
        return outer(payloadField = 20, payload = options)
    }

    fun configuration(): ByteArray {
        val encoding = ProtobufWriter().apply {
            writeVarint(1, ENCODING_HEXADECIMAL)
            writeVarint(2, SYMBOL_LENGTH)
        }.toByteArray()
        val configuration = ProtobufWriter().apply {
            writeMessage(1, encoding)
            writeVarint(2, ROLE_INPUT)
        }.toByteArray()
        return outer(payloadField = 30, payload = configuration)
    }

    fun secret(secret: ByteArray): ByteArray {
        val payload = ProtobufWriter().apply {
            writeBytes(1, secret)
        }.toByteArray()
        return outer(payloadField = 40, payload = payload)
    }

    fun parse(bytes: ByteArray): PoloMessage {
        val fields = ProtobufReader(bytes).fields()
        val version = fields.firstOrNull { it.number == 1 }?.asInt() ?: 1
        val status = fields.firstOrNull { it.number == 2 }?.asInt() ?: 0
        val payloadField = fields.firstOrNull { it.number in setOf(10, 11, 20, 30, 31, 40, 41) }
        val payload = when (payloadField?.number) {
            10 -> PoloPayload.PAIRING_REQUEST
            11 -> PoloPayload.PAIRING_REQUEST_ACK
            20 -> PoloPayload.OPTIONS
            30 -> PoloPayload.CONFIGURATION
            31 -> PoloPayload.CONFIGURATION_ACK
            40 -> PoloPayload.SECRET
            41 -> PoloPayload.SECRET_ACK
            else -> PoloPayload.NONE
        }
        var serverName: String? = null
        var secret: ByteArray? = null
        if (payloadField != null) {
            val nested = ProtobufReader(payloadField.bytes)
            if (payload == PoloPayload.PAIRING_REQUEST_ACK) {
                serverName = nested.first(1)?.asString()
            }
            if (payload == PoloPayload.SECRET || payload == PoloPayload.SECRET_ACK) {
                secret = nested.first(1)?.bytes
            }
        }
        return PoloMessage(version, status, payload, serverName, secret)
    }

    private fun outer(payloadField: Int, payload: ByteArray): ByteArray {
        return ProtobufWriter().apply {
            writeVarint(1, PROTOCOL_VERSION)
            writeVarint(2, PoloStatus.OK)
            writeMessage(payloadField, payload)
        }.toByteArray()
    }
}
