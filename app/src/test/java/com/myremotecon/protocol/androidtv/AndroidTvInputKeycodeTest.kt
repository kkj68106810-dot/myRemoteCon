package com.myremotecon.protocol.androidtv

import com.myremotecon.domain.RemoteCommand
import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidTvInputKeycodeTest {
    @Test
    fun inputAndHdmiCommandsMapToAndroidKeycodes() {
        assertEquals(178, RemoteKeyCode.TV_INPUT)
        assertEquals(170, RemoteKeyCode.TV)
        assertEquals(243, RemoteKeyCode.TV_INPUT_HDMI_1)
        assertEquals(244, RemoteKeyCode.TV_INPUT_HDMI_2)
        assertEquals(245, RemoteKeyCode.TV_INPUT_HDMI_3)
        assertEquals(246, RemoteKeyCode.TV_INPUT_HDMI_4)

        assertEquals(RemoteKeyCode.TV_INPUT, AndroidTvCommandMap.keyCode(RemoteCommand.INPUT))
        assertEquals(RemoteKeyCode.TV_INPUT_HDMI_1, AndroidTvCommandMap.keyCode(RemoteCommand.HDMI_1))
        assertEquals(RemoteKeyCode.TV_INPUT_HDMI_2, AndroidTvCommandMap.keyCode(RemoteCommand.HDMI_2))
        assertEquals(RemoteKeyCode.TV_INPUT_HDMI_3, AndroidTvCommandMap.keyCode(RemoteCommand.HDMI_3))
        assertEquals(RemoteKeyCode.TV_INPUT_HDMI_4, AndroidTvCommandMap.keyCode(RemoteCommand.HDMI_4))
        assertEquals(RemoteKeyCode.TV, AndroidTvCommandMap.keyCode(RemoteCommand.TV))
    }

    @Test
    fun hdmiKeyInjectEncodesKeycode() {
        val payload = RemoteMessages.keyInject(RemoteKeyCode.TV_INPUT_HDMI_1)
        val parsed = com.myremotecon.protocol.ProtobufReader(payload).fields()
        val nested = parsed.first { it.number == 10 }
        val inner = com.myremotecon.protocol.ProtobufReader(nested.bytes)
        assertEquals(243, inner.first(1)?.asInt())
    }
}
