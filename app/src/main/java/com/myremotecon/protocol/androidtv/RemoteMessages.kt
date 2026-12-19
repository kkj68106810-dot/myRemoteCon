package com.myremotecon.protocol.androidtv

import com.myremotecon.protocol.ProtobufReader
import com.myremotecon.protocol.ProtobufWriter

object RemoteKeyCode {
    const val HOME = 3
    const val BACK = 4
    const val DPAD_UP = 19
    const val DPAD_DOWN = 20
    const val DPAD_LEFT = 21
    const val DPAD_RIGHT = 22
    const val DPAD_CENTER = 23
    const val VOLUME_UP = 24
    const val VOLUME_DOWN = 25
    const val POWER = 26
    const val ENTER = 66
    const val MENU = 82
    const val MEDIA_PLAY_PAUSE = 85
    const val MEDIA_REWIND = 89
    const val MEDIA_FAST_FORWARD = 90
    const val MUTE = 91
    const val VOLUME_MUTE = 164
    const val CHANNEL_UP = 166
    const val CHANNEL_DOWN = 167
    const val TV = 170
    const val TV_POWER = 177
    const val TV_INPUT = 178
    const val TV_INPUT_HDMI_1 = 243
    const val TV_INPUT_HDMI_2 = 244
    const val TV_INPUT_HDMI_3 = 245
    const val TV_INPUT_HDMI_4 = 246
}

object RemoteDirection {
    const val START_LONG = 1
    const val END_LONG = 2
    const val SHORT = 3
}

object RemoteFeature {
    const val PING = 1
    const val KEY = 1 shl 1
    const val IME = 1 shl 2
    const val VOICE = 1 shl 3
    const val POWER = 1 shl 5
    const val VOLUME = 1 shl 6
    const val APP_LINK = 1 shl 9

    const val CLIENT_FEATURES = PING or KEY or IME or POWER or VOLUME or APP_LINK
}

enum class RemoteIncomingType {
    CONFIGURE,
    SET_ACTIVE,
    ERROR,
    PING_REQUEST,
    PING_RESPONSE,
    IME_KEY_INJECT,
    IME_BATCH_EDIT,
    IME_SHOW_REQUEST,
    START,
    SET_VOLUME,
    UNKNOWN,
}

data class RemoteIncoming(
    val type: RemoteIncomingType,
    val features: Int = 0,
    val pingValue: Int = 0,
    val started: Boolean = false,
    val imeCounter: Int = 0,
    val fieldCounter: Int = 0,
    val volumeLevel: Int = 0,
    val volumeMax: Int = 0,
    val volumeMuted: Boolean = false,
    val model: String? = null,
    val vendor: String? = null,
)

object RemoteMessages {
    fun configure(features: Int = RemoteFeature.CLIENT_FEATURES): ByteArray {
        val deviceInfo = ProtobufWriter().apply {
            writeString(1, "myRemoteCon")
            writeString(2, "myRemoteCon")
            writeVarint(3, 1)
            writeString(4, "1")
            writeString(5, "myRemoteCon")
            writeString(6, "1.0.0")
        }.toByteArray()
        val configure = ProtobufWriter().apply {
            writeVarint(1, features)
            writeMessage(2, deviceInfo)
        }.toByteArray()
        return wrap(1, configure)
    }

    fun setActive(features: Int = RemoteFeature.CLIENT_FEATURES): ByteArray {
        val payload = ProtobufWriter().apply { writeVarint(1, features) }.toByteArray()
        return wrap(2, payload)
    }

    fun pingResponse(value: Int): ByteArray {
        val payload = ProtobufWriter().apply { writeVarint(1, value) }.toByteArray()
        return wrap(9, payload)
    }

    fun keyInject(keyCode: Int, direction: Int = RemoteDirection.SHORT): ByteArray {
        val payload = ProtobufWriter().apply {
            writeVarint(1, keyCode)
            writeVarint(2, direction)
        }.toByteArray()
        return wrap(10, payload)
    }

    fun imeBatchEdit(text: String, imeCounter: Int, fieldCounter: Int): ByteArray {
        val imeObject = ProtobufWriter().apply {
            writeVarint(1, text.length)
            writeVarint(2, text.length)
            writeString(3, text)
        }.toByteArray()
        val editInfo = ProtobufWriter().apply {
            writeVarint(1, 1)
            writeMessage(2, imeObject)
        }.toByteArray()
        val batch = ProtobufWriter().apply {
            writeVarint(1, imeCounter)
            writeVarint(2, fieldCounter)
            writeMessage(3, editInfo)
        }.toByteArray()
        return wrap(21, batch)
    }

    fun appLink(link: String): ByteArray {
        val payload = ProtobufWriter().apply { writeString(1, link) }.toByteArray()
        return wrap(90, payload)
    }

    fun parse(bytes: ByteArray): RemoteIncoming {
        val fields = ProtobufReader(bytes).fields()
        val payload = fields.firstOrNull { it.number != 0 } ?: return RemoteIncoming(RemoteIncomingType.UNKNOWN)
        val nested = if (payload.bytes.isNotEmpty()) ProtobufReader(payload.bytes) else null
        return when (payload.number) {
            1 -> RemoteIncoming(
                type = RemoteIncomingType.CONFIGURE,
                features = nested?.first(1)?.asInt() ?: 0,
                model = nested?.first(2)?.bytes?.let { ProtobufReader(it).first(1)?.asString() },
                vendor = nested?.first(2)?.bytes?.let { ProtobufReader(it).first(2)?.asString() },
            )
            2 -> RemoteIncoming(
                type = RemoteIncomingType.SET_ACTIVE,
                features = nested?.first(1)?.asInt() ?: 0,
            )
            3 -> RemoteIncoming(RemoteIncomingType.ERROR)
            8 -> RemoteIncoming(
                type = RemoteIncomingType.PING_REQUEST,
                pingValue = nested?.first(1)?.asInt() ?: 0,
            )
            9 -> RemoteIncoming(
                type = RemoteIncomingType.PING_RESPONSE,
                pingValue = nested?.first(1)?.asInt() ?: 0,
            )
            20 -> {
                val appInfo = nested?.first(1)?.bytes
                val textStatus = nested?.first(2)?.bytes
                RemoteIncoming(
                    type = RemoteIncomingType.IME_KEY_INJECT,
                    imeCounter = appInfo?.let { ProtobufReader(it).first(1)?.asInt() } ?: 0,
                    fieldCounter = textStatus?.let { ProtobufReader(it).first(1)?.asInt() } ?: 0,
                )
            }
            21 -> RemoteIncoming(
                type = RemoteIncomingType.IME_BATCH_EDIT,
                imeCounter = nested?.first(1)?.asInt() ?: 0,
                fieldCounter = nested?.first(2)?.asInt() ?: 0,
            )
            22 -> {
                val status = nested?.first(2)?.bytes
                RemoteIncoming(
                    type = RemoteIncomingType.IME_SHOW_REQUEST,
                    fieldCounter = status?.let { ProtobufReader(it).first(1)?.asInt() } ?: 0,
                )
            }
            40 -> RemoteIncoming(
                type = RemoteIncomingType.START,
                started = nested?.first(1)?.asBool() ?: false,
            )
            50 -> RemoteIncoming(
                type = RemoteIncomingType.SET_VOLUME,
                volumeMax = nested?.first(6)?.asInt() ?: 0,
                volumeLevel = nested?.first(7)?.asInt() ?: 0,
                volumeMuted = nested?.first(8)?.asBool() ?: false,
            )
            else -> RemoteIncoming(RemoteIncomingType.UNKNOWN)
        }
    }

    private fun wrap(field: Int, payload: ByteArray): ByteArray {
        return ProtobufWriter().apply { writeMessage(field, payload) }.toByteArray()
    }
}
