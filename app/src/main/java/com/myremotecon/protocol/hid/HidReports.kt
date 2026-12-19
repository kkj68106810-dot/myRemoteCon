package com.myremotecon.protocol.hid

data class HidKeyStroke(
    val usage: Int,
    val modifiers: Int = 0,
)

object HidReports {
    fun keyboard(modifiers: Int = 0, keys: IntArray = intArrayOf()): ByteArray {
        val report = ByteArray(8)
        report[0] = (modifiers and 0xFF).toByte()
        report[1] = 0
        keys.take(6).forEachIndexed { index, usage ->
            report[2 + index] = (usage and 0xFF).toByte()
        }
        return report
    }

    fun keyboardRelease(): ByteArray = keyboard()

    fun consumer(usage: Int): ByteArray {
        return byteArrayOf(
            (usage and 0xFF).toByte(),
            ((usage shr 8) and 0xFF).toByte(),
        )
    }

    fun consumerRelease(): ByteArray = consumer(0)

    fun mouse(buttons: Int = 0, dx: Int = 0, dy: Int = 0, wheel: Int = 0): ByteArray {
        return byteArrayOf(
            (buttons and 0x07).toByte(),
            clampSigned(dx),
            clampSigned(dy),
            clampSigned(wheel),
        )
    }

    fun asciiStroke(char: Char): HidKeyStroke? {
        return when (char) {
            in 'a'..'z' -> HidKeyStroke(0x04 + (char - 'a'))
            in 'A'..'Z' -> HidKeyStroke(0x04 + (char - 'A'), HidKeyboard.MOD_LEFT_SHIFT)
            in '1'..'9' -> HidKeyStroke(0x1E + (char - '1'))
            '0' -> HidKeyStroke(0x27)
            '\n', '\r' -> HidKeyStroke(HidKeyboard.KEY_ENTER)
            '\t' -> HidKeyStroke(HidKeyboard.KEY_TAB)
            ' ' -> HidKeyStroke(HidKeyboard.KEY_SPACE)
            '-' -> HidKeyStroke(0x2D)
            '_' -> HidKeyStroke(0x2D, HidKeyboard.MOD_LEFT_SHIFT)
            '=' -> HidKeyStroke(0x2E)
            '+' -> HidKeyStroke(0x2E, HidKeyboard.MOD_LEFT_SHIFT)
            '[' -> HidKeyStroke(0x2F)
            '{' -> HidKeyStroke(0x2F, HidKeyboard.MOD_LEFT_SHIFT)
            ']' -> HidKeyStroke(0x30)
            '}' -> HidKeyStroke(0x30, HidKeyboard.MOD_LEFT_SHIFT)
            '\\' -> HidKeyStroke(0x31)
            '|' -> HidKeyStroke(0x31, HidKeyboard.MOD_LEFT_SHIFT)
            ';' -> HidKeyStroke(0x33)
            ':' -> HidKeyStroke(0x33, HidKeyboard.MOD_LEFT_SHIFT)
            '\'' -> HidKeyStroke(0x34)
            '"' -> HidKeyStroke(0x34, HidKeyboard.MOD_LEFT_SHIFT)
            '`' -> HidKeyStroke(0x35)
            '~' -> HidKeyStroke(0x35, HidKeyboard.MOD_LEFT_SHIFT)
            ',' -> HidKeyStroke(0x36)
            '<' -> HidKeyStroke(0x36, HidKeyboard.MOD_LEFT_SHIFT)
            '.' -> HidKeyStroke(0x37)
            '>' -> HidKeyStroke(0x37, HidKeyboard.MOD_LEFT_SHIFT)
            '/' -> HidKeyStroke(0x38)
            '?' -> HidKeyStroke(0x38, HidKeyboard.MOD_LEFT_SHIFT)
            '!' -> HidKeyStroke(0x1E, HidKeyboard.MOD_LEFT_SHIFT)
            '@' -> HidKeyStroke(0x1F, HidKeyboard.MOD_LEFT_SHIFT)
            '#' -> HidKeyStroke(0x20, HidKeyboard.MOD_LEFT_SHIFT)
            '$' -> HidKeyStroke(0x21, HidKeyboard.MOD_LEFT_SHIFT)
            '%' -> HidKeyStroke(0x22, HidKeyboard.MOD_LEFT_SHIFT)
            '^' -> HidKeyStroke(0x23, HidKeyboard.MOD_LEFT_SHIFT)
            '&' -> HidKeyStroke(0x24, HidKeyboard.MOD_LEFT_SHIFT)
            '*' -> HidKeyStroke(0x25, HidKeyboard.MOD_LEFT_SHIFT)
            '(' -> HidKeyStroke(0x26, HidKeyboard.MOD_LEFT_SHIFT)
            ')' -> HidKeyStroke(0x27, HidKeyboard.MOD_LEFT_SHIFT)
            else -> null
        }
    }

    fun asciiStrokes(text: String): List<HidKeyStroke> {
        return text.mapNotNull { asciiStroke(it) }
    }

    fun containsUnsupportedAscii(text: String): Boolean = text.any { asciiStroke(it) == null }

    private fun clampSigned(value: Int): Byte = value.coerceIn(-127, 127).toByte()
}
