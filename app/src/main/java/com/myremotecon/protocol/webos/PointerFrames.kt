package com.myremotecon.protocol.webos

object PointerFrames {
    fun button(name: String): String = "type:button\nname:$name\n\n"

    fun move(dx: Int, dy: Int, down: Int = 0): String =
        "type:move\ndx:$dx\ndy:$dy\ndown:$down\n\n"

    fun click(): String = "type:click\n\n"

    fun scroll(dx: Int, dy: Int): String = "type:scroll\ndx:$dx\ndy:$dy\n\n"

    fun parse(frame: String): Map<String, String> {
        return frame.trim().lineSequence()
            .filter { it.contains(':') }
            .associate { line ->
                val idx = line.indexOf(':')
                line.substring(0, idx) to line.substring(idx + 1)
            }
    }
}

object WebOsButtons {
    const val UP = "UP"
    const val DOWN = "DOWN"
    const val LEFT = "LEFT"
    const val RIGHT = "RIGHT"
    const val ENTER = "ENTER"
    const val BACK = "BACK"
    const val HOME = "HOME"
    const val MENU = "MENU"
    const val EXIT = "EXIT"
    const val MUTE = "MUTE"
    const val VOLUME_UP = "VOLUMEUP"
    const val VOLUME_DOWN = "VOLUMEDOWN"
    const val CHANNEL_UP = "CHANNELUP"
    const val CHANNEL_DOWN = "CHANNELDOWN"
    const val PLAY = "PLAY"
    const val PAUSE = "PAUSE"
    const val REWIND = "REWIND"
    const val FAST_FORWARD = "FASTFORWARD"
    const val INPUT_HUB = "INPUT_HUB"
}
