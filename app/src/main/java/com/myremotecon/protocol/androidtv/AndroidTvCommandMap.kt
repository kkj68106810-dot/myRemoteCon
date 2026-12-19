package com.myremotecon.protocol.androidtv

import com.myremotecon.domain.RemoteCommand

object AndroidTvCommandMap {
    fun keyCode(command: RemoteCommand): Int? = when (command) {
        RemoteCommand.POWER -> RemoteKeyCode.POWER
        RemoteCommand.MUTE -> RemoteKeyCode.MUTE
        RemoteCommand.DPAD_UP -> RemoteKeyCode.DPAD_UP
        RemoteCommand.DPAD_DOWN -> RemoteKeyCode.DPAD_DOWN
        RemoteCommand.DPAD_LEFT -> RemoteKeyCode.DPAD_LEFT
        RemoteCommand.DPAD_RIGHT -> RemoteKeyCode.DPAD_RIGHT
        RemoteCommand.DPAD_CENTER -> RemoteKeyCode.DPAD_CENTER
        RemoteCommand.BACK -> RemoteKeyCode.BACK
        RemoteCommand.HOME -> RemoteKeyCode.HOME
        RemoteCommand.MENU -> RemoteKeyCode.MENU
        RemoteCommand.EXIT -> RemoteKeyCode.BACK
        RemoteCommand.VOLUME_UP -> RemoteKeyCode.VOLUME_UP
        RemoteCommand.VOLUME_DOWN -> RemoteKeyCode.VOLUME_DOWN
        RemoteCommand.CHANNEL_UP -> RemoteKeyCode.CHANNEL_UP
        RemoteCommand.CHANNEL_DOWN -> RemoteKeyCode.CHANNEL_DOWN
        RemoteCommand.PLAY_PAUSE -> RemoteKeyCode.MEDIA_PLAY_PAUSE
        RemoteCommand.REWIND -> RemoteKeyCode.MEDIA_REWIND
        RemoteCommand.FAST_FORWARD -> RemoteKeyCode.MEDIA_FAST_FORWARD
        RemoteCommand.INPUT -> RemoteKeyCode.TV_INPUT
        RemoteCommand.HDMI_1 -> RemoteKeyCode.TV_INPUT_HDMI_1
        RemoteCommand.HDMI_2 -> RemoteKeyCode.TV_INPUT_HDMI_2
        RemoteCommand.HDMI_3 -> RemoteKeyCode.TV_INPUT_HDMI_3
        RemoteCommand.HDMI_4 -> RemoteKeyCode.TV_INPUT_HDMI_4
        RemoteCommand.TV -> RemoteKeyCode.TV
    }
}
