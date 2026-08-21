package com.xxx.live.muxer

import java.io.ByteArrayOutputStream

/**
 * Standard FLV Tag representation.
 */
data class FlvTag(
    val tagType: Int,
    val timestamp: Long,
    val data: ByteArray,
    val streamId: Int = 0
) {
    companion object {
        const val TAG_TYPE_AUDIO = 8
        const val TAG_TYPE_VIDEO = 9
        const val TAG_TYPE_SCRIPT = 18

        // Video Frame Types
        const val FRAME_TYPE_KEYFRAME = 1
        const val FRAME_TYPE_INTER = 2

        // Video Codec IDs
        const val CODEC_ID_AVC = 7

        // AVC Packet Types
        const val AVC_SEQUENCE_HEADER = 0
        const val AVC_NALU = 1
        const val AVC_END_OF_SEQUENCE = 2

        // Audio Codec IDs
        const val AUDIO_FORMAT_AAC = 10

        // AAC Packet Types
        const val AAC_SEQUENCE_HEADER = 0
        const val AAC_RAW = 1
    }

    val isAudio: Boolean get() = tagType == TAG_TYPE_AUDIO
    val isVideo: Boolean get() = tagType == TAG_TYPE_VIDEO
    val isVideoKeyframe: Boolean get() = tagType == TAG_TYPE_VIDEO && data.isNotEmpty() && ((data[0].toInt() and 0xF0) ushr 4) == FRAME_TYPE_KEYFRAME
    val isSequenceHeader: Boolean get() {
        if (tagType == TAG_TYPE_VIDEO && data.size >= 2) {
            return (data[1].toInt() and 0xFF) == AVC_SEQUENCE_HEADER
        }
        if (tagType == TAG_TYPE_AUDIO && data.size >= 2) {
            return (data[1].toInt() and 0xFF) == AAC_SEQUENCE_HEADER
        }
        return tagType == TAG_TYPE_SCRIPT
    }

    /**
     * Serializes this FLV Tag including 11-byte FLV Tag Header and payload.
     */
    fun toBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        val dataSize = data.size

        // Tag Type (1 byte)
        out.write(tagType and 0xFF)

        // Data Size (3 bytes)
        out.write((dataSize shr 16) and 0xFF)
        out.write((dataSize shr 8) and 0xFF)
        out.write(dataSize and 0xFF)

        // Timestamp (3 bytes)
        out.write(((timestamp and 0xFFFFFF) shr 16).toInt() and 0xFF)
        out.write(((timestamp and 0xFFFFFF) shr 8).toInt() and 0xFF)
        out.write((timestamp and 0xFFFFFF).toInt() and 0xFF)

        // Timestamp Extended (1 byte)
        out.write(((timestamp shr 24) and 0xFF).toInt())

        // StreamID (3 bytes, always 0)
        out.write((streamId shr 16) and 0xFF)
        out.write((streamId shr 8) and 0xFF)
        out.write(streamId and 0xFF)

        // Data Payload
        out.write(data)

        return out.toByteArray()
    }
}
