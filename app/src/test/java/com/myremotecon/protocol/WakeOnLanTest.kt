package com.myremotecon.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class WakeOnLanTest {
    @Test
    fun magicPacketRepeatsMacSixteenTimes() {
        val packet = WakeOnLan.magicPacket("AA:BB:CC:DD:EE:FF")
        assertEquals(102, packet.size)
        repeat(6) { assertEquals(0xFF.toByte(), packet[it]) }
        val mac = byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0xDD.toByte(), 0xEE.toByte(), 0xFF.toByte())
        repeat(16) { block ->
            mac.forEachIndexed { index, byte ->
                assertEquals(byte, packet[6 + block * 6 + index])
            }
        }
    }
}
