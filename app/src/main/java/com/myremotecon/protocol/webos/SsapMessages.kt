package com.myremotecon.protocol.webos

data class SsapMessage(
    val type: String,
    val id: String?,
    val uri: String?,
    val payload: Map<String, Any?>,
    val error: String?,
) {
    val clientKey: String? get() = JsonLite.string(payload, "client-key")
    val socketPath: String? get() = JsonLite.string(payload, "socketPath")
    val pairingType: String? get() = JsonLite.string(payload, "pairingType")
    val returnValue: Boolean
        get() = when (val value = payload["returnValue"]) {
            is Boolean -> value
            is String -> value.equals("true", ignoreCase = true)
            else -> false
        }
}

object SsapMessages {
    const val REGISTER_ID = "register_0"
    const val POINTER_SOCKET_URI = "ssap://com.webos.service.networkinput/getPointerInputSocket"
    const val VOLUME_UP = "ssap://audio/volumeUp"
    const val VOLUME_DOWN = "ssap://audio/volumeDown"
    const val SET_MUTE = "ssap://audio/setMute"
    const val GET_VOLUME = "ssap://audio/getVolume"
    const val TURN_OFF = "ssap://system/turnOff"
    const val INSERT_TEXT = "ssap://com.webos.service.ime/insertText"
    const val SEND_ENTER = "ssap://com.webos.service.ime/sendEnterKey"
    const val DELETE_CHARS = "ssap://com.webos.service.ime/deleteCharacters"
    const val LAUNCH = "ssap://system.launcher/launch"
    const val CHANNEL_UP = "ssap://tv/channelUp"
    const val CHANNEL_DOWN = "ssap://tv/channelDown"
    const val MEDIA_PLAY = "ssap://media.controls/play"
    const val MEDIA_PAUSE = "ssap://media.controls/pause"
    const val MEDIA_REWIND = "ssap://media.controls/rewind"
    const val MEDIA_FAST_FORWARD = "ssap://media.controls/fastForward"
    const val GET_EXTERNAL_INPUT_LIST = "ssap://tv/getExternalInputList"
    const val SWITCH_INPUT = "ssap://tv/switchInput"

    val PERMISSIONS = listOf(
        "LAUNCH",
        "LAUNCH_WEBAPP",
        "APP_TO_APP",
        "CLOSE",
        "CONTROL_AUDIO",
        "CONTROL_DISPLAY",
        "CONTROL_INPUT_JOYSTICK",
        "CONTROL_INPUT_MEDIA_PLAYBACK",
        "CONTROL_INPUT_TV",
        "CONTROL_POWER",
        "CONTROL_TV_SCREEN",
        "READ_APP_STATUS",
        "READ_CURRENT_CHANNEL",
        "READ_RUNNING_APPS",
        "READ_TV_CHANNEL_LIST",
        "WRITE_NOTIFICATION_TOAST",
        "READ_POWER_STATE",
        "CONTROL_INPUT_TEXT",
        "CONTROL_MOUSE_AND_KEYBOARD",
        "READ_INSTALLED_APPS",
    )

    fun register(clientKey: String? = null): String {
        val signed = linkedMapOf<String, Any?>(
            "created" to "20140509",
            "appId" to "com.lge.test",
            "vendorId" to "com.lge",
            "localizedAppNames" to mapOf("" to "LG Remote App", "ko-KR" to "리모컨 앱"),
            "localizedVendorNames" to mapOf("" to "LG Electronics"),
            "permissions" to listOf(
                "TEST_SECURE",
                "CONTROL_INPUT_TEXT",
                "CONTROL_MOUSE_AND_KEYBOARD",
                "READ_INSTALLED_APPS",
                "CONTROL_POWER",
                "READ_CURRENT_CHANNEL",
                "READ_RUNNING_APPS",
            ),
            "serial" to "2f930e2d2cfe083771f68e4fe7bb07",
        )
        val manifest = linkedMapOf<String, Any?>(
            "manifestVersion" to 1,
            "appVersion" to "1.1",
            "permissions" to PERMISSIONS,
            "signatures" to listOf(
                mapOf(
                    "signatureVersion" to 1,
                    "signature" to SIGNATURE,
                ),
            ),
            "signed" to signed,
        )
        val payload = linkedMapOf<String, Any?>(
            "forcePairing" to false,
            "pairingType" to "PROMPT",
            "manifest" to manifest,
        )
        if (!clientKey.isNullOrBlank()) {
            payload["client-key"] = clientKey
        }
        return JsonLite.stringify(
            linkedMapOf(
                "type" to "register",
                "id" to REGISTER_ID,
                "payload" to payload,
            ),
        )
    }

    fun request(id: String, uri: String, payload: Map<String, Any?>? = null): String {
        val message = linkedMapOf<String, Any?>(
            "type" to "request",
            "id" to id,
            "uri" to uri,
        )
        if (payload != null) message["payload"] = payload
        return JsonLite.stringify(message)
    }

    fun parse(text: String): SsapMessage {
        val root = JsonLite.asObject(JsonLite.parse(text))
        return SsapMessage(
            type = JsonLite.string(root, "type").orEmpty(),
            id = JsonLite.string(root, "id"),
            uri = JsonLite.string(root, "uri"),
            payload = JsonLite.obj(root, "payload"),
            error = JsonLite.string(root, "error"),
        )
    }

    fun insertTextPayload(text: String, replace: Boolean = false): Map<String, Any?> =
        mapOf("text" to text, "replace" to if (replace) 1 else 0)

    fun deletePayload(count: Int = 1): Map<String, Any?> = mapOf("count" to count)

    fun mutePayload(muted: Boolean): Map<String, Any?> = mapOf("mute" to muted)

    fun launchPayload(appId: String): Map<String, Any?> = mapOf("id" to appId)

    fun switchInputPayload(inputId: String): Map<String, Any?> = mapOf("inputId" to inputId)

    // Public LG SDK test signature used by webOS remote clients for the PROMPT manifest.
    private const val SIGNATURE =
        "eyJhbGdvcml0aG0iOiJSU0EtU0hBMjU2Iiwia2V5SWQiOiJ0ZXN0LXNpZ25pbm" +
            "ctY2VydCIsInNpZ25hdHVyZVZlcnNpb24iOjF9.hrVRgjCwXVvE2OOSpDZ58hR" +
            "+59aFNwYDyjQgKk3auukd7pcegmE2CzPCa0bJ0ZsRAcKkCTJrWo5iDzNhMBWRy" +
            "aMOv5zWSrthlf7G128qvIlpMT0YNY+n/FaOHE73uLrS/g7swl3/qH/BGFG2Hu4" +
            "RlL48eb3lLKqTt2xKHdCs6Cd4RMfJPYnzgvI4BNrFUKsjkcu+WD4OO2A27Pq1n" +
            "50cMchmcaXadJhGrOqH5YmHdOCj5NSHzJYrsW0HPlpuAx/ECMeIZYDh6RMqaFM" +
            "2DXzdKX9NmmyqzJ3o/0lkk/N97gfVRLW5hA29yeAwaCViZNCP8iC9aO0q9fQoj" +
            "oa7NQnAtw=="
}
