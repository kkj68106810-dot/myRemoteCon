package com.myremotecon.protocol.hid

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HidReportsTest {
    @Test
    fun keyboardReportLayout() {
        val report = HidReports.keyboard(modifiers = HidKeyboard.MOD_LEFT_SHIFT, keys = intArrayOf(HidKeyboard.KEY_UP))
        assertEquals(8, report.size)
        assertEquals(HidKeyboard.MOD_LEFT_SHIFT.toByte(), report[0])
        assertEquals(0.toByte(), report[1])
        assertEquals(HidKeyboard.KEY_UP.toByte(), report[2])
        assertArrayEquals(ByteArray(8), HidReports.keyboardRelease())
    }

    @Test
    fun consumerReportIsLittleEndianUsage() {
        val report = HidReports.consumer(HidConsumer.HOME)
        assertEquals(2, report.size)
        assertEquals(0x23.toByte(), report[0])
        assertEquals(0x02.toByte(), report[1])
        assertArrayEquals(byteArrayOf(0, 0), HidReports.consumerRelease())
        val input = HidReports.consumer(HidConsumer.MEDIA_SELECT)
        assertEquals(0x83.toByte(), input[0])
        assertEquals(0x00.toByte(), input[1])
    }

    @Test
    fun mouseReportClampsAndPacksButtons() {
        val report = HidReports.mouse(buttons = 1, dx = 200, dy = -200, wheel = 3)
        assertEquals(4, report.size)
        assertEquals(1.toByte(), report[0])
        assertEquals(127.toByte(), report[1])
        assertEquals((-127).toByte(), report[2])
        assertEquals(3.toByte(), report[3])
    }

    @Test
    fun asciiTypingMapsLettersAndSymbols() {
        val a = HidReports.asciiStroke('a')!!
        assertEquals(0x04, a.usage)
        assertEquals(0, a.modifiers)
        val upper = HidReports.asciiStroke('A')!!
        assertEquals(0x04, upper.usage)
        assertEquals(HidKeyboard.MOD_LEFT_SHIFT, upper.modifiers)
        assertEquals(HidKeyboard.KEY_ENTER, HidReports.asciiStroke('\n')!!.usage)
        assertTrue(HidReports.containsUnsupportedAscii("안녕"))
        assertFalse(HidReports.containsUnsupportedAscii("TV 123!"))
    }

    @Test
    fun descriptorContainsThreeReportIds() {
        val descriptor = HidDescriptor.COMPOSITE.toList()
        assertTrue(descriptor.windowed(2).any { it[0] == 0x85.toByte() && it[1] == HidDescriptor.REPORT_ID_KEYBOARD.toByte() })
        assertTrue(descriptor.windowed(2).any { it[0] == 0x85.toByte() && it[1] == HidDescriptor.REPORT_ID_MOUSE.toByte() })
        assertTrue(descriptor.windowed(2).any { it[0] == 0x85.toByte() && it[1] == HidDescriptor.REPORT_ID_CONSUMER.toByte() })
    }
}
