package com.myremotecon.protocol

import com.myremotecon.protocol.androidtv.PoloMessages
import com.myremotecon.protocol.androidtv.PoloPayload
import com.myremotecon.protocol.androidtv.RemoteDirection
import com.myremotecon.protocol.androidtv.RemoteIncomingType
import com.myremotecon.protocol.androidtv.RemoteKeyCode
import com.myremotecon.protocol.androidtv.RemoteMessages
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FramingAndProtobufTest {
    @Test
    fun varintRoundTrip() {
        listOf(0, 1, 127, 128, 300, 16_384, 1_048_575).forEach { value ->
            val encoded = Varint.encode(value)
            val (decoded, consumed) = Varint.decode(encoded)
            assertEquals(value, decoded)
            assertEquals(encoded.size, consumed)
        }
    }

    @Test
    fun framingUsesVarintLengthPrefix() {
        val payload = RemoteMessages.keyInject(RemoteKeyCode.DPAD_CENTER, RemoteDirection.SHORT)
        val frame = Framing.encode(payload)
        val (length, prefix) = Varint.decode(frame)
        assertEquals(payload.size, length)
        assertArrayEquals(payload, frame.copyOfRange(prefix, frame.size))
    }

    @Test
    fun assemblerHandlesSplitFrames() {
        val first = Framing.encode(RemoteMessages.pingResponse(7))
        val second = Framing.encode(RemoteMessages.setActive())
        val assembler = FrameAssembler()
        val part1 = assembler.feed(first.copyOfRange(0, 1))
        assertTrue(part1.isEmpty())
        val part2 = assembler.feed(first.copyOfRange(1, first.size) + second.copyOfRange(0, 2))
        assertEquals(1, part2.size)
        val part3 = assembler.feed(second.copyOfRange(2, second.size))
        assertEquals(1, part3.size)
        assertEquals(RemoteIncomingType.PING_RESPONSE, RemoteMessages.parse(part2[0]).type)
        assertEquals(RemoteIncomingType.SET_ACTIVE, RemoteMessages.parse(part3[0]).type)
    }

    @Test
    fun poloPairingRequestEncodesRequiredFields() {
        val bytes = PoloMessages.pairingRequest("myRemoteCon")
        val parsed = PoloMessages.parse(bytes)
        assertEquals(2, parsed.protocolVersion)
        assertEquals(200, parsed.status)
        assertEquals(PoloPayload.PAIRING_REQUEST, parsed.payload)
        val fields = ProtobufReader(bytes).fields()
        assertTrue(fields.any { it.number == 1 && it.asInt() == 2 })
        assertTrue(fields.any { it.number == 10 })
    }

    @Test
    fun remoteKeyInjectRoundTrip() {
        val encoded = RemoteMessages.keyInject(RemoteKeyCode.HOME, RemoteDirection.SHORT)
        val fields = ProtobufReader(encoded).fields()
        val inject = fields.first { it.number == 10 }
        val nested = ProtobufReader(inject.bytes)
        assertEquals(RemoteKeyCode.HOME, nested.first(1)?.asInt())
        assertEquals(RemoteDirection.SHORT, nested.first(2)?.asInt())
    }

    @Test
    fun remoteConfigureAndPingParse() {
        val configure = ProtobufWriter().apply {
            val device = ProtobufWriter().apply {
                writeString(1, "Chromecast")
                writeString(2, "Google")
            }.toByteArray()
            writeMessage(
                1,
                ProtobufWriter().apply {
                    writeVarint(1, 0x2FF)
                    writeMessage(2, device)
                }.toByteArray(),
            )
        }.toByteArray()
        val parsed = RemoteMessages.parse(configure)
        assertEquals(RemoteIncomingType.CONFIGURE, parsed.type)
        assertEquals("Chromecast", parsed.model)
        assertEquals("Google", parsed.vendor)

        val ping = ProtobufWriter().apply {
            writeMessage(8, ProtobufWriter().apply { writeVarint(1, 42) }.toByteArray())
        }.toByteArray()
        val pingParsed = RemoteMessages.parse(ping)
        assertEquals(RemoteIncomingType.PING_REQUEST, pingParsed.type)
        assertEquals(42, pingParsed.pingValue)
    }
}
