package com.myremotecon.protocol.webos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SsapAndPointerTest {
    @Test
    fun registerWithoutKeyOmitsClientKey() {
        val json = SsapMessages.register(null)
        val parsed = SsapMessages.parse(json)
        assertEquals("register", parsed.type)
        assertEquals(SsapMessages.REGISTER_ID, parsed.id)
        assertEquals("PROMPT", parsed.pairingType)
        assertNull(parsed.clientKey)
        assertTrue(json.contains("CONTROL_MOUSE_AND_KEYBOARD"))
        assertTrue(json.contains("CONTROL_INPUT_TEXT"))
    }

    @Test
    fun registerWithSavedKeyIncludesClientKey() {
        val json = SsapMessages.register("abc123")
        val parsed = SsapMessages.parse(json)
        assertEquals("abc123", parsed.clientKey)
    }

    @Test
    fun registeredResponseExposesClientKey() {
        val parsed = SsapMessages.parse(
            """{"type":"registered","id":"register_0","payload":{"client-key":"deadbeef"}}""",
        )
        assertEquals("registered", parsed.type)
        assertEquals("deadbeef", parsed.clientKey)
    }

    @Test
    fun requestEncodingIncludesUriAndPayload() {
        val json = SsapMessages.request("req_1", SsapMessages.INSERT_TEXT, SsapMessages.insertTextPayload("안녕"))
        val parsed = SsapMessages.parse(json)
        assertEquals("request", parsed.type)
        assertEquals(SsapMessages.INSERT_TEXT, parsed.uri)
        assertEquals("안녕", parsed.payload["text"])
        assertEquals(0L, (parsed.payload["replace"] as Number).toLong())
    }

    @Test
    fun pointerSocketResponseParsesPath() {
        val parsed = SsapMessages.parse(
            """{"type":"response","id":"req_2","payload":{"socketPath":"wss://192.168.0.10:3001/resources/abc/netinput"}}""",
        )
        assertEquals("wss://192.168.0.10:3001/resources/abc/netinput", parsed.socketPath)
    }

    @Test
    fun pointerButtonFrameFormat() {
        val frame = PointerFrames.button(WebOsButtons.HOME)
        assertEquals("type:button\nname:HOME\n\n", frame)
        val parsed = PointerFrames.parse(frame)
        assertEquals("button", parsed["type"])
        assertEquals("HOME", parsed["name"])
    }

    @Test
    fun pointerMoveAndClickFrames() {
        assertEquals("type:move\ndx:12\ndy:-4\ndown:0\n\n", PointerFrames.move(12, -4))
        assertEquals("type:click\n\n", PointerFrames.click())
        assertEquals("type:scroll\ndx:0\ndy:1\n\n", PointerFrames.scroll(0, 1))
    }

    @Test
    fun ssdpParserReadsLocationAndDetectsLg() {
        val response = """
            HTTP/1.1 200 OK
            LOCATION: http://192.168.0.42:1234/description.xml
            SERVER: WebOS/1.0 UPnP/1.0
            ST: urn:lge-com:service:webos-second-screen:1
            USN: uuid:lg-tv::urn:lge-com:service:webos-second-screen:1
        """.trimIndent()
        val hit = SsdpParser.parse(response)
        assertEquals("192.168.0.42", hit.host)
        assertTrue(SsdpParser.isWebOs(hit, response))
        assertFalse(SsdpParser.isWebOs(SsdpParser.parse("HTTP/1.1 200 OK\r\nST: upnp:rootdevice"), "upnp:rootdevice"))
        assertEquals("거실 TV", SsdpParser.friendlyNameFromDescription("<root><friendlyName>거실 TV</friendlyName></root>"))
        assertTrue(SsdpParser.searchRequest().contains(SsdpParser.SEARCH_TARGET))
    }

    @Test
    fun externalInputListAndSwitchEncoding() {
        val listRequest = SsapMessages.request("req_in", SsapMessages.GET_EXTERNAL_INPUT_LIST)
        val parsedList = SsapMessages.parse(listRequest)
        assertEquals(SsapMessages.GET_EXTERNAL_INPUT_LIST, parsedList.uri)

        val switchRequest = SsapMessages.request(
            "req_sw",
            SsapMessages.SWITCH_INPUT,
            SsapMessages.switchInputPayload("HDMI_1"),
        )
        val parsedSwitch = SsapMessages.parse(switchRequest)
        assertEquals(SsapMessages.SWITCH_INPUT, parsedSwitch.uri)
        assertEquals("HDMI_1", parsedSwitch.payload["inputId"])

        val devices = WebOsInput.parse(
            SsapMessages.parse(
                """{"type":"response","id":"req_in","payload":{"devices":[{"id":"HDMI_1","label":"HDMI 1","connected":true},{"id":"TV","label":"TV"}]}}""",
            ).payload,
        )
        assertEquals(2, devices.size)
        assertEquals("HDMI_1", devices[0].id)
        assertEquals("HDMI 1", devices[0].label)
        assertEquals(true, devices[0].connected)
        assertEquals("TV", WebOsInput.inputId(com.myremotecon.domain.RemoteCommand.TV))
        assertEquals("HDMI_2", WebOsInput.inputId(com.myremotecon.domain.RemoteCommand.HDMI_2))
        assertEquals("type:button\nname:INPUT_HUB\n\n", PointerFrames.button(WebOsButtons.INPUT_HUB))
    }
}
