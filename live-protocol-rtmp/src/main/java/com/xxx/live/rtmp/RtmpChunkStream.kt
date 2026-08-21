package com.xxx.live.rtmp

import java.io.ByteArrayOutputStream
import java.io.OutputStream

/**
 * Encodes RTMP messages into RTMP Chunks.
 */
class RtmpChunkStream(
    private var outChunkSize: Int = 4096
) {
    companion object {
        const val DEFAULT_CHUNK_SIZE = 128
    }

    fun setChunkSize(size: Int) {
        this.outChunkSize = size
    }

    /**
     * Serializes an RtmpMessage into RTMP Chunk packets and writes to output stream.
     */
    fun writeMessage(output: OutputStream, message: RtmpMessage) {
        val payload = message.payload
        val totalLength = payload.size
        var offset = 0

        // 1. First chunk (Format Type 0 - 11 bytes message header)
        val firstChunkSize = minOf(totalLength, outChunkSize)
        val header = createType0Header(
            csid = message.csid,
            timestamp = message.timestamp,
            length = totalLength,
            type = message.messageType,
            streamId = message.streamId
        )

        output.write(header)
        output.write(payload, 0, firstChunkSize)
        offset += firstChunkSize

        // 2. Subsequent chunks (Format Type 3 - 0 bytes message header)
        while (offset < totalLength) {
            val chunkSize = minOf(totalLength - offset, outChunkSize)
            val type3Header = createType3Header(message.csid)
            output.write(type3Header)
            output.write(payload, offset, chunkSize)
            offset += chunkSize
        }
    }

    private fun createType0Header(csid: Int, timestamp: Long, length: Int, type: Int, streamId: Int): ByteArray {
        val out = ByteArrayOutputStream()

        // Basic Header (fmt = 0)
        if (csid < 64) {
            out.write((0 shl 6) or csid)
        } else if (csid <= 319) {
            out.write(0 shl 6)
            out.write(csid - 64)
        } else {
            out.write((0 shl 6) or 1)
            val diff = csid - 64
            out.write(diff and 0xFF)
            out.write((diff shr 8) and 0xFF)
        }

        // Message Header (11 bytes)
        val hasExtendedTimestamp = timestamp >= 0xFFFFFF
        val ts = if (hasExtendedTimestamp) 0xFFFFFF else timestamp.toInt()

        // Timestamp (3 bytes)
        out.write((ts shr 16) and 0xFF)
        out.write((ts shr 8) and 0xFF)
        out.write(ts and 0xFF)

        // Message Length (3 bytes)
        out.write((length shr 16) and 0xFF)
        out.write((length shr 8) and 0xFF)
        out.write(length and 0xFF)

        // Message Type ID (1 byte)
        out.write(type and 0xFF)

        // Message Stream ID (4 bytes, little-endian)
        out.write(streamId and 0xFF)
        out.write((streamId shr 8) and 0xFF)
        out.write((streamId shr 16) and 0xFF)
        out.write((streamId shr 24) and 0xFF)

        // Extended Timestamp (4 bytes) if ts == 0xFFFFFF
        if (hasExtendedTimestamp) {
            out.write(((timestamp shr 24) and 0xFF).toInt())
            out.write(((timestamp shr 16) and 0xFF).toInt())
            out.write(((timestamp shr 8) and 0xFF).toInt())
            out.write((timestamp and 0xFF).toInt())
        }

        return out.toByteArray()
    }

    private fun createType3Header(csid: Int): ByteArray {
        val out = ByteArrayOutputStream()
        if (csid < 64) {
            out.write((3 shl 6) or csid)
        } else if (csid <= 319) {
            out.write((3 shl 6))
            out.write(csid - 64)
        } else {
            out.write((3 shl 6) or 1)
            val diff = csid - 64
            out.write(diff and 0xFF)
            out.write((diff shr 8) and 0xFF)
        }
        return out.toByteArray()
    }
}
