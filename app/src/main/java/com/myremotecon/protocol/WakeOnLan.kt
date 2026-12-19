package com.myremotecon.protocol

object WakeOnLan {
    fun parseMac(mac: String): ByteArray {
        val hex = mac.trim().replace(":", "").replace("-", "").replace(".", "")
        require(hex.length == 12 && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            "MAC 주소 형식이 올바르지 않습니다"
        }
        return ByteArray(6) { index ->
            hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    fun magicPacket(mac: String): ByteArray {
        val macBytes = parseMac(mac)
        val packet = ByteArray(6 + 16 * 6)
        for (i in 0 until 6) packet[i] = 0xFF.toByte()
        for (i in 0 until 16) {
            System.arraycopy(macBytes, 0, packet, 6 + i * 6, 6)
        }
        return packet
    }
}
