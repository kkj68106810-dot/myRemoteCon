package com.myremotecon.protocol

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream

object Varint {
    fun encode(value: Int): ByteArray {
        require(value >= 0) { "varint length must be non-negative" }
        val out = ByteArrayOutputStream(5)
        var remaining = value
        while (true) {
            if (remaining and 0x7F.inv() == 0) {
                out.write(remaining)
                return out.toByteArray()
            }
            out.write((remaining and 0x7F) or 0x80)
            remaining = remaining ushr 7
        }
    }

    fun decode(bytes: ByteArray, offset: Int = 0): Pair<Int, Int> {
        var result = 0
        var shift = 0
        var index = offset
        while (index < bytes.size) {
            val b = bytes[index].toInt() and 0xFF
            index++
            result = result or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) {
                return result to (index - offset)
            }
            shift += 7
            if (shift > 28) {
                throw ProtocolException("varint가 너무 깁니다")
            }
        }
        throw ProtocolException("varint가 중간에 끊겼습니다")
    }

    fun read(input: InputStream): Int {
        var result = 0
        var shift = 0
        while (true) {
            val b = input.read()
            if (b < 0) throw EOFException("연결이 종료되었습니다")
            result = result or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 28) throw ProtocolException("varint가 너무 깁니다")
        }
    }
}

class ProtocolException(message: String, cause: Throwable? = null) : Exception(message, cause)
