package com.xxx.live.muxer

import com.xxx.live.api.AudioConfig
import com.xxx.live.api.VideoConfig
import com.xxx.live.codec.EncodedAudioPacket
import com.xxx.live.codec.EncodedVideoPacket
import java.io.ByteArrayOutputStream

/**
 * Muxes encoded video and audio frames into standard FLV Tags for RTMP streaming.
 */
class FlvMuxer(
    private val videoConfig: VideoConfig,
    private val audioConfig: AudioConfig
) {
    private var baseTimestampUs: Long = -1L
    private var lastVideoTimestampMs: Long = 0L
    private var lastAudioTimestampMs: Long = 0L
    private var sentVideoHeader = false
    private var sentAudioHeader = false

    fun reset() {
        baseTimestampUs = -1L
        lastVideoTimestampMs = 0L
        lastAudioTimestampMs = 0L
        sentVideoHeader = false
        sentAudioHeader = false
    }

    private fun computeVideoTimestamp(ptsUs: Long): Long {
        if (baseTimestampUs < 0) {
            baseTimestampUs = ptsUs
        }
        val diff = (ptsUs - baseTimestampUs) / 1000
        val ts = maxOf(0L, maxOf(lastVideoTimestampMs, diff))
        lastVideoTimestampMs = ts
        return ts
    }

    private fun computeAudioTimestamp(ptsUs: Long): Long {
        if (baseTimestampUs < 0) {
            baseTimestampUs = ptsUs
        }
        val diff = (ptsUs - baseTimestampUs) / 1000
        val ts = maxOf(0L, maxOf(lastAudioTimestampMs, diff))
        lastAudioTimestampMs = ts
        return ts
    }

    /**
     * Creates metadata script tag: @setDataFrame -> onMetaData
     */
    fun createMetadataTag(): FlvTag {
        val meta = mutableMapOf<String, Any?>(
            "duration" to 0.0,
            "width" to videoConfig.width.toDouble(),
            "height" to videoConfig.height.toDouble(),
            "videodatarate" to (videoConfig.bitrate / 1000.0),
            "framerate" to videoConfig.fps.toDouble(),
            "videocodecid" to FlvTag.CODEC_ID_AVC.toDouble(),
            "audiodatarate" to (audioConfig.bitrate / 1000.0),
            "audiosamplerate" to audioConfig.sampleRate.toDouble(),
            "audiosamplesize" to audioConfig.bitDepth.toDouble(),
            "stereo" to (audioConfig.channelCount == 2),
            "audiocodecid" to FlvTag.AUDIO_FORMAT_AAC.toDouble(),
            "encoder" to "LiveLab Android SDK"
        )

        val amf = AmfEncoder()
            .writeString("@setDataFrame")
            .writeString("onMetaData")
            .writeEcmaArray(meta)

        return FlvTag(
            tagType = FlvTag.TAG_TYPE_SCRIPT,
            timestamp = 0L,
            data = amf.toByteArray()
        )
    }

    /**
     * Generates AVC sequence header (AVCDecoderConfigurationRecord)
     */
    fun createAvcSequenceHeader(sps: ByteArray, pps: ByteArray): FlvTag {
        val out = ByteArrayOutputStream()
        // FrameType = 1 (KeyFrame), CodecID = 7 (AVC) -> 0x17
        out.write(0x17)
        // AVCPacketType = 0 (Sequence Header)
        out.write(FlvTag.AVC_SEQUENCE_HEADER)
        // CompositionTime = 0 (3 bytes)
        out.write(0)
        out.write(0)
        out.write(0)

        // AVCDecoderConfigurationRecord (ISO/IEC 14496-15)
        out.write(1) // configurationVersion = 1
        out.write(sps.getOrElse(1) { 0x42.toByte() }.toInt() and 0xFF) // AVCProfileIndication
        out.write(sps.getOrElse(2) { 0x00.toByte() }.toInt() and 0xFF) // profile_compatibility
        out.write(sps.getOrElse(3) { 0x1E.toByte() }.toInt() and 0xFF) // AVCLevelIndication
        out.write(0xFF) // lengthSizeMinusOne = 3 (4-byte NALU length header)
        out.write(0xE1) // numOfSequenceParameterSets = 1

        // SPS Length (2 bytes) + SPS Data
        out.write((sps.size shr 8) and 0xFF)
        out.write(sps.size and 0xFF)
        out.write(sps)

        // PPS Length (2 bytes) + PPS Data
        out.write(1) // numOfPictureParameterSets = 1
        out.write((pps.size shr 8) and 0xFF)
        out.write(pps.size and 0xFF)
        out.write(pps)

        sentVideoHeader = true
        return FlvTag(
            tagType = FlvTag.TAG_TYPE_VIDEO,
            timestamp = 0L,
            data = out.toByteArray()
        )
    }

    /**
     * Packages an encoded video packet into an FLV Video Tag.
     */
    fun muxVideo(packet: EncodedVideoPacket): List<FlvTag> {
        val tags = mutableListOf<FlvTag>()
        val timestamp = computeVideoTimestamp(packet.info.presentationTimeUs)

        val buffer = packet.data
        buffer.rewind()
        val rawBytes = ByteArray(buffer.remaining())
        buffer.get(rawBytes)

        val nalus = com.xxx.live.codec.H264Encoder.splitAnnexBNalus(rawBytes)

        var detectedSps = packet.sps
        var detectedPps = packet.pps

        val videoNalus = mutableListOf<ByteArray>()
        for (nalu in nalus) {
            if (nalu.isEmpty()) continue
            val nalType = (nalu[0].toInt() and 0x1F)
            if (nalType == 7) { // SPS
                detectedSps = nalu
            } else if (nalType == 8) { // PPS
                detectedPps = nalu
            } else {
                videoNalus.add(nalu)
            }
        }

        // Send sequence header if available and not sent yet
        if (!sentVideoHeader && detectedSps != null && detectedPps != null) {
            tags.add(createAvcSequenceHeader(detectedSps, detectedPps))
        }

        if (videoNalus.isNotEmpty()) {
            val frameType = if (packet.isKeyFrame) FlvTag.FRAME_TYPE_KEYFRAME else FlvTag.FRAME_TYPE_INTER
            val headerByte = (frameType shl 4) or FlvTag.CODEC_ID_AVC

            val out = ByteArrayOutputStream()
            out.write(headerByte)
            out.write(FlvTag.AVC_NALU) // AVCPacketType = 1 (NALU)
            // CompositionTime = 0 (3 bytes)
            out.write(0)
            out.write(0)
            out.write(0)

            for (nalu in videoNalus) {
                val naluSize = nalu.size
                out.write((naluSize shr 24) and 0xFF)
                out.write((naluSize shr 16) and 0xFF)
                out.write((naluSize shr 8) and 0xFF)
                out.write(naluSize and 0xFF)
                out.write(nalu)
            }

            tags.add(
                FlvTag(
                    tagType = FlvTag.TAG_TYPE_VIDEO,
                    timestamp = timestamp,
                    data = out.toByteArray()
                )
            )
        }

        return tags
    }

    /**
     * Generates AAC sequence header (AudioSpecificConfig)
     */
    fun createAacSequenceHeader(asc: ByteArray): FlvTag {
        val soundType = if (audioConfig.channelCount == 2) 1 else 0
        val headerByte = (10 shl 4) or (3 shl 2) or (1 shl 1) or soundType

        val out = ByteArrayOutputStream()
        out.write(headerByte)
        out.write(FlvTag.AAC_SEQUENCE_HEADER)
        out.write(asc)

        sentAudioHeader = true
        return FlvTag(
            tagType = FlvTag.TAG_TYPE_AUDIO,
            timestamp = 0L,
            data = out.toByteArray()
        )
    }

    private fun generateAacConfig(sampleRate: Int, channelCount: Int): ByteArray {
        val sampleRateIndex = when (sampleRate) {
            96000 -> 0
            88200 -> 1
            64000 -> 2
            48000 -> 3
            44100 -> 4
            32000 -> 5
            24000 -> 6
            22050 -> 7
            16000 -> 8
            12000 -> 9
            11025 -> 10
            8000 -> 11
            7350 -> 12
            else -> 4
        }
        val profile = 2 // AAC-LC
        val asc = ByteArray(2)
        asc[0] = ((profile shl 3) or (sampleRateIndex shr 1)).toByte()
        asc[1] = (((sampleRateIndex and 0x01) shl 7) or (channelCount shl 3)).toByte()
        return asc
    }

    /**
     * Packages an encoded audio packet into an FLV Audio Tag.
     */
    fun muxAudio(packet: EncodedAudioPacket): List<FlvTag> {
        val tags = mutableListOf<FlvTag>()
        val timestamp = computeAudioTimestamp(packet.info.presentationTimeUs)

        val asc = packet.audioSpecificConfig ?: generateAacConfig(audioConfig.sampleRate, audioConfig.channelCount)
        if (!sentAudioHeader) {
            tags.add(createAacSequenceHeader(asc))
        }

        val soundType = if (audioConfig.channelCount == 2) 1 else 0
        val headerByte = (10 shl 4) or (3 shl 2) or (1 shl 1) or soundType

        val out = ByteArrayOutputStream()
        out.write(headerByte)
        out.write(FlvTag.AAC_RAW)

        val buffer = packet.data
        buffer.rewind()
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        out.write(bytes)

        tags.add(
            FlvTag(
                tagType = FlvTag.TAG_TYPE_AUDIO,
                timestamp = timestamp,
                data = out.toByteArray()
            )
        )
        return tags
    }
}
