package com.myremotecon.protocol

import java.io.ByteArrayOutputStream

class ProtobufWriter {
    private val out = ByteArrayOutputStream()

    fun writeVarint(field: Int, value: Long) {
        writeTag(field, 0)
        writeRawVarint(value)
    }

    fun writeVarint(field: Int, value: Int) = writeVarint(field, value.toLong() and 0xFFFFFFFFL)

    fun writeBool(field: Int, value: Boolean) = writeVarint(field, if (value) 1L else 0L)

    fun writeBytes(field: Int, value: ByteArray) {
        writeTag(field, 2)
        writeRawVarint(value.size.toLong())
        out.write(value)
    }

    fun writeString(field: Int, value: String) = writeBytes(field, value.toByteArray(Charsets.UTF_8))

    fun writeMessage(field: Int, nested: ByteArray) = writeBytes(field, nested)

    fun toByteArray(): ByteArray = out.toByteArray()

    private fun writeTag(field: Int, wireType: Int) {
        writeRawVarint(((field shl 3) or wireType).toLong())
    }

    private fun writeRawVarint(value: Long) {
        var remaining = value
        while (true) {
            if (remaining and 0x7FL.inv() == 0L) {
                out.write(remaining.toInt())
                return
            }
            out.write(((remaining and 0x7F) or 0x80).toInt())
            remaining = remaining ushr 7
        }
    }
}

data class ProtoField(
    val number: Int,
    val wireType: Int,
    val varint: Long = 0,
    val bytes: ByteArray = ByteArray(0),
) {
    fun asInt(): Int = varint.toInt()
    fun asString(): String = bytes.toString(Charsets.UTF_8)
    fun asBool(): Boolean = varint != 0L
}

class ProtobufReader(private val data: ByteArray) {
    fun fields(): List<ProtoField> {
        val result = mutableListOf<ProtoField>()
        var offset = 0
        while (offset < data.size) {
            val (tag, tagSize) = readVarint(offset)
            offset += tagSize
            val field = (tag ushr 3).toInt()
            val wire = (tag and 0x7).toInt()
            when (wire) {
                0 -> {
                    val (value, size) = readVarint(offset)
                    offset += size
                    result += ProtoField(field, wire, varint = value)
                }
                1 -> {
                    if (offset + 8 > data.size) throw ProtocolException("protobuf 64-bit 필드가 잘렸습니다")
                    result += ProtoField(field, wire, bytes = data.copyOfRange(offset, offset + 8))
                    offset += 8
                }
                2 -> {
                    val (length, size) = readVarint(offset)
                    offset += size
                    val len = length.toInt()
                    if (len < 0 || offset + len > data.size) {
                        throw ProtocolException("protobuf length-delimited 필드가 잘렸습니다")
                    }
                    result += ProtoField(field, wire, bytes = data.copyOfRange(offset, offset + len))
                    offset += len
                }
                5 -> {
                    if (offset + 4 > data.size) throw ProtocolException("protobuf 32-bit 필드가 잘렸습니다")
                    result += ProtoField(field, wire, bytes = data.copyOfRange(offset, offset + 4))
                    offset += 4
                }
                else -> throw ProtocolException("지원하지 않는 protobuf wire type: $wire")
            }
        }
        return result
    }

    fun first(number: Int): ProtoField? = fields().firstOrNull { it.number == number }

    private fun readVarint(offset: Int): Pair<Long, Int> {
        var result = 0L
        var shift = 0
        var index = offset
        while (index < data.size) {
            val b = data[index].toInt() and 0xFF
            index++
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result to (index - offset)
            shift += 7
            if (shift > 63) throw ProtocolException("protobuf varint가 너무 깁니다")
        }
        throw ProtocolException("protobuf varint가 중간에 끊겼습니다")
    }
}
