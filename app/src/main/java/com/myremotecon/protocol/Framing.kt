package com.myremotecon.protocol

import java.io.ByteArrayOutputStream
import java.io.InputStream

object Framing {
    const val MAX_FRAME_BYTES = 1_048_576

    fun encode(payload: ByteArray): ByteArray {
        val prefix = Varint.encode(payload.size)
        return prefix + payload
    }

    fun readFrame(input: InputStream): ByteArray {
        val length = Varint.read(input)
        if (length < 0 || length > MAX_FRAME_BYTES) {
            throw ProtocolException("잘못된 프레임 길이: $length")
        }
        val payload = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(payload, read, length - read)
            if (n < 0) throw ProtocolException("프레임을 읽는 중 연결이 종료되었습니다")
            read += n
        }
        return payload
    }
}

/**
 * Accumulates TCP chunks and emits complete varint-prefixed protobuf frames.
 */
class FrameAssembler {
    private val buffer = ByteArrayOutputStream()

    fun feed(chunk: ByteArray): List<ByteArray> {
        buffer.write(chunk)
        val data = buffer.toByteArray()
        val frames = mutableListOf<ByteArray>()
        var offset = 0
        while (offset < data.size) {
            val decoded = try {
                Varint.decode(data, offset)
            } catch (_: ProtocolException) {
                break
            }
            val (length, consumed) = decoded
            if (length > Framing.MAX_FRAME_BYTES) {
                throw ProtocolException("잘못된 프레임 길이: $length")
            }
            val frameStart = offset + consumed
            val frameEnd = frameStart + length
            if (frameEnd > data.size) break
            frames += data.copyOfRange(frameStart, frameEnd)
            offset = frameEnd
        }
        buffer.reset()
        if (offset < data.size) {
            buffer.write(data, offset, data.size - offset)
        }
        return frames
    }
}
