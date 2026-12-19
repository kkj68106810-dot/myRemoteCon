package com.myremotecon.domain

enum class TransportMode {
    ANDROID_TV,
    WEBOS,
    BLUETOOTH,
    ;

    val badge: String
        get() = when (this) {
            ANDROID_TV -> "Android TV"
            WEBOS -> "LG webOS"
            BLUETOOTH -> "블루투스"
        }

    val shortLabel: String
        get() = when (this) {
            ANDROID_TV -> "Wi-Fi"
            WEBOS -> "LG"
            BLUETOOTH -> "블루투스"
        }
}

enum class ConnectionPhase {
    IDLE,
    DISCOVERING,
    CONNECTING,
    AWAITING_PAIRING,
    CONNECTED,
    RECONNECTING,
    ERROR,
}

enum class PairingKind {
    NONE,
    ANDROID_TV_CODE,
    WEBOS_PROMPT,
}

data class RemoteDevice(
    val id: String,
    val name: String,
    val mode: TransportMode,
    val host: String? = null,
    val port: Int? = null,
    val macAddress: String? = null,
    val bluetoothAddress: String? = null,
    val clientKey: String? = null,
    val paired: Boolean = false,
    val lastConnectedAt: Long = 0L,
)

enum class RemoteCommand {
    POWER,
    MUTE,
    DPAD_UP,
    DPAD_DOWN,
    DPAD_LEFT,
    DPAD_RIGHT,
    DPAD_CENTER,
    BACK,
    HOME,
    MENU,
    EXIT,
    VOLUME_UP,
    VOLUME_DOWN,
    CHANNEL_UP,
    CHANNEL_DOWN,
    PLAY_PAUSE,
    REWIND,
    FAST_FORWARD,
    INPUT,
    HDMI_1,
    HDMI_2,
    HDMI_3,
    HDMI_4,
    TV,
}

data class ExternalInput(
    val id: String,
    val label: String,
    val connected: Boolean? = null,
)

data class TvAppShortcut(
    val id: String,
    val label: String,
    val androidTvLink: String? = null,
    val webOsAppId: String? = null,
)

object TvApps {
    val shortcuts = listOf(
        TvAppShortcut("netflix", "Netflix", "https://www.netflix.com/title", "netflix"),
        TvAppShortcut("youtube", "YouTube", "https://www.youtube.com", "youtube.leanback.v4"),
        TvAppShortcut("tving", "TVING", "https://www.tving.com", "cj.eandm"),
        TvAppShortcut("wavve", "Wavve", "https://www.wavve.com", "pooq"),
        TvAppShortcut("disney", "Disney+", "https://www.disneyplus.com", "com.disney.disneyplus-prod"),
        TvAppShortcut("prime", "Prime", "https://app.primevideo.com", "amazon"),
    )
}

data class PointerEvent(
    val dx: Int = 0,
    val dy: Int = 0,
    val click: Boolean = false,
    val wheel: Int = 0,
    val buttons: Int = 0,
)

data class ConnectionSnapshot(
    val phase: ConnectionPhase = ConnectionPhase.IDLE,
    val mode: TransportMode = TransportMode.ANDROID_TV,
    val device: RemoteDevice? = null,
    val message: String = "연결되지 않음",
    val pairingKind: PairingKind = PairingKind.NONE,
    val tvOn: Boolean? = null,
    val volumeMuted: Boolean? = null,
    val stage: String? = null,
    val technicalDetail: String? = null,
)
