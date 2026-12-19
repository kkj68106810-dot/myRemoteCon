package com.myremotecon.protocol.hid

object HidDescriptor {
    const val REPORT_ID_KEYBOARD = 1
    const val REPORT_ID_MOUSE = 2
    const val REPORT_ID_CONSUMER = 3

    val COMPOSITE: ByteArray = byteArrayOf(
        // Keyboard
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x06, // Usage (Keyboard)
        0xA1.toByte(), 0x01, // Collection (Application)
        0x85.toByte(), REPORT_ID_KEYBOARD.toByte(),
        0x05, 0x07, // Usage Page (Key Codes)
        0x19, 0xE0.toByte(),
        0x29, 0xE7.toByte(),
        0x15, 0x00,
        0x25, 0x01,
        0x75, 0x01,
        0x95.toByte(), 0x08,
        0x81.toByte(), 0x02, // Modifier byte
        0x95.toByte(), 0x01,
        0x75, 0x08,
        0x81.toByte(), 0x01, // Reserved
        0x95.toByte(), 0x06,
        0x75, 0x08,
        0x15, 0x00,
        0x25, 0x65,
        0x05, 0x07,
        0x19, 0x00,
        0x29, 0x65,
        0x81.toByte(), 0x00, // 6-key rollover
        0xC0.toByte(),

        // Mouse
        0x05, 0x01,
        0x09, 0x02, // Mouse
        0xA1.toByte(), 0x01,
        0x85.toByte(), REPORT_ID_MOUSE.toByte(),
        0x09, 0x01, // Pointer
        0xA1.toByte(), 0x00,
        0x05, 0x09, // Buttons
        0x19, 0x01,
        0x29, 0x03,
        0x15, 0x00,
        0x25, 0x01,
        0x75, 0x01,
        0x95.toByte(), 0x03,
        0x81.toByte(), 0x02,
        0x75, 0x05,
        0x95.toByte(), 0x01,
        0x81.toByte(), 0x01,
        0x05, 0x01,
        0x09, 0x30, // X
        0x09, 0x31, // Y
        0x09, 0x38, // Wheel
        0x15, 0x81.toByte(),
        0x25, 0x7F,
        0x75, 0x08,
        0x95.toByte(), 0x03,
        0x81.toByte(), 0x06,
        0xC0.toByte(),
        0xC0.toByte(),

        // Consumer Control, 16-bit usage array
        0x05, 0x0C, // Consumer
        0x09, 0x01, // Consumer Control
        0xA1.toByte(), 0x01,
        0x85.toByte(), REPORT_ID_CONSUMER.toByte(),
        0x15, 0x00,
        0x26, 0xFF.toByte(), 0x03,
        0x19, 0x00,
        0x2A, 0xFF.toByte(), 0x03,
        0x75, 0x10,
        0x95.toByte(), 0x01,
        0x81.toByte(), 0x00,
        0xC0.toByte(),
    )
}

object HidKeyboard {
    const val KEY_ENTER = 0x28
    const val KEY_ESCAPE = 0x29
    const val KEY_BACKSPACE = 0x2A
    const val KEY_TAB = 0x2B
    const val KEY_SPACE = 0x2C
    const val KEY_RIGHT = 0x4F
    const val KEY_LEFT = 0x50
    const val KEY_DOWN = 0x51
    const val KEY_UP = 0x52
    const val MOD_LEFT_SHIFT = 0x02
}

object HidConsumer {
    const val POWER = 0x0030
    const val MENU = 0x0040
    const val CHANNEL_UP = 0x009C
    const val CHANNEL_DOWN = 0x009D
    const val PLAY_PAUSE = 0x00CD
    const val FAST_FORWARD = 0x00B3
    const val REWIND = 0x00B4
    const val MUTE = 0x00E2
    const val VOLUME_UP = 0x00E9
    const val VOLUME_DOWN = 0x00EA
    const val HOME = 0x0223
    const val BACK = 0x0224
    const val MEDIA_SELECT = 0x0083
}
