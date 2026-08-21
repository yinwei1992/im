package com.xxx.live.codec

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Bundle
import android.view.Surface
import com.xxx.live.api.VideoConfig
import com.xxx.live.capture.VideoFrame
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * H.264 (AVC) Hardware Video Encoder using Android MediaCodec.
 */
class H264Encoder(
    private val videoConfig: VideoConfig
) : VideoEncoder {

    private var mediaCodec: MediaCodec? = null
    private var inputSurface: Surface? = null
    private val isRunning = AtomicBoolean(false)
    private var drainThread: Thread? = null
    private var outputListener: ((EncodedVideoPacket) -> Unit)? = null

    private var selectedColorFormat: Int = MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
    private var sps: ByteArray? = null
    private var pps: ByteArray? = null

    // Preallocated buffers to eliminate GC pauses
    private var rawFrameBuffer: ByteArray? = null
    private var convertedFrameBuffer: ByteArray? = null

    @Synchronized
    override fun prepare(): Surface? {
        try {
            mediaCodec?.stop()
            mediaCodec?.release()
        } catch (e: Exception) {
            // ignore
        }
        mediaCodec = null
        sps = null
        pps = null

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        selectedColorFormat = selectColorFormat(codec)

        val format = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            videoConfig.width,
            videoConfig.height
        ).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, selectedColorFormat)
            setInteger(MediaFormat.KEY_BIT_RATE, videoConfig.bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, videoConfig.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1) // 1s keyframe interval for low latency
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
            try {
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
                setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel31)
            } catch (e: Exception) {
                // ignore if not supported
            }
        }

        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        mediaCodec = codec
        return inputSurface
    }

    private fun selectColorFormat(codec: MediaCodec): Int {
        val caps = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val supported = caps.colorFormats
        val preferred = intArrayOf(
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
        )
        for (pref in preferred) {
            if (supported.contains(pref)) {
                return pref
            }
        }
        return MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
    }

    @Synchronized
    override fun start() {
        if (isRunning.get()) return
        val codec = mediaCodec ?: return
        try {
            codec.start()
            isRunning.set(true)

            drainThread = Thread({
                drainEncoder()
            }, "H264DrainThread").apply { start() }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun encodeFrame(frame: VideoFrame) {
        if (!isRunning.get()) return
        val codec = mediaCodec ?: return

        try {
            val inputBufferIndex = codec.dequeueInputBuffer(10_000)
            if (inputBufferIndex >= 0 && isRunning.get()) {
                val inputBuffer = codec.getInputBuffer(inputBufferIndex) ?: return
                inputBuffer.clear()
                val data = frame.data
                data.rewind()
                val remaining = data.remaining()

                if (rawFrameBuffer == null) {
                    android.util.Log.i("LiveLab_Video", "Encoder input: ${frame.width}x${frame.height}, expected: ${videoConfig.width}x${videoConfig.height}, colorFormat=$selectedColorFormat")
                }

                var raw = rawFrameBuffer
                if (raw == null || raw.size != remaining) {
                    raw = ByteArray(remaining)
                    rawFrameBuffer = raw
                }
                data.get(raw, 0, remaining)

                var converted = convertedFrameBuffer
                if (converted == null || converted.size != remaining) {
                    converted = ByteArray(remaining)
                    convertedFrameBuffer = converted
                }

                convertNv21ToCodecFormat(raw, converted, frame.width, frame.height)
                val size = minOf(remaining, inputBuffer.remaining())
                inputBuffer.put(converted, 0, size)

                codec.queueInputBuffer(
                    inputBufferIndex,
                    0,
                    size,
                    frame.timestampUs,
                    0
                )
            }
        } catch (e: IllegalStateException) {
            // Can happen safely when stopping/releasing
        } catch (e: Exception) {
            if (isRunning.get()) {
                e.printStackTrace()
            }
        }
    }

    private fun convertNv21ToCodecFormat(nv21: ByteArray, out: ByteArray, width: Int, height: Int) {
        val ySize = width * height
        when (selectedColorFormat) {
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar -> {
                // NV21 (VUVU...) -> NV12 (UVUV...): Swap U and V for hardware encoder
                System.arraycopy(nv21, 0, out, 0, ySize)
                var i = ySize
                while (i < nv21.size - 1) {
                    out[i] = nv21[i + 1]     // U
                    out[i + 1] = nv21[i]     // V
                    i += 2
                }
            }
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar -> {
                // NV21 -> I420 (YYYY... + UUUU... + VVVV...)
                val uSize = ySize / 4
                System.arraycopy(nv21, 0, out, 0, ySize)
                var uIdx = ySize
                var vIdx = ySize + uSize
                var i = ySize
                while (i < nv21.size - 1) {
                    if (uIdx < ySize + uSize) out[uIdx++] = nv21[i + 1] // U
                    if (vIdx < nv21.size) out[vIdx++] = nv21[i]         // V
                    i += 2
                }
            }
            else -> {
                System.arraycopy(nv21, 0, out, 0, nv21.size)
            }
        }
    }

    private fun drainEncoder() {
        val bufferInfo = MediaCodec.BufferInfo()

        while (isRunning.get()) {
            val codec = mediaCodec ?: break
            try {
                val outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outputBufferIndex >= 0) {
                    val outputBuffer = codec.getOutputBuffer(outputBufferIndex)
                    if (outputBuffer != null && bufferInfo.size > 0) {
                        outputBuffer.position(bufferInfo.offset)
                        outputBuffer.limit(bufferInfo.offset + bufferInfo.size)

                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                            // Extract SPS/PPS
                            extractSpsPps(outputBuffer, bufferInfo.size)
                        } else {
                            val isKeyFrame = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                            val outData = ByteBuffer.allocateDirect(bufferInfo.size)
                            outData.put(outputBuffer)
                            outData.flip()

                            val cloneInfo = MediaCodec.BufferInfo().apply {
                                set(0, bufferInfo.size, bufferInfo.presentationTimeUs, bufferInfo.flags)
                            }

                            outputListener?.invoke(
                                EncodedVideoPacket(
                                    data = outData,
                                    info = cloneInfo,
                                    isKeyFrame = isKeyFrame,
                                    sps = sps,
                                    pps = pps
                                )
                            )
                        }
                    }
                    codec.releaseOutputBuffer(outputBufferIndex, false)
                }
            } catch (e: IllegalStateException) {
                // Ignore when stopping
                break
            } catch (e: Exception) {
                if (isRunning.get()) {
                    e.printStackTrace()
                }
            }
        }
    }

    private fun extractSpsPps(buffer: ByteBuffer, length: Int) {
        val bytes = ByteArray(length)
        buffer.get(bytes)
        buffer.rewind()

        val nalus = splitAnnexBNalus(bytes)
        for (nalu in nalus) {
            if (nalu.isNotEmpty()) {
                val nalType = (nalu[0].toInt() and 0x1F)
                if (nalType == 7) { // SPS
                    sps = nalu
                } else if (nalType == 8) { // PPS
                    pps = nalu
                }
            }
        }
    }

    companion object {
        /**
         * Splits an Annex-B byte array (with 00 00 00 01 or 00 00 01 start codes) into clean NAL units.
         */
        fun splitAnnexBNalus(data: ByteArray): List<ByteArray> {
            val nalus = mutableListOf<ByteArray>()
            val offsets = mutableListOf<Pair<Int, Int>>() // (nalStartOffset, startCodeLen)
            var i = 0
            while (i < data.size - 2) {
                if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) {
                    if (data[i + 2] == 1.toByte()) {
                        offsets.add(Pair(i + 3, 3))
                        i += 3
                        continue
                    } else if (i < data.size - 3 && data[i + 2] == 0.toByte() && data[i + 3] == 1.toByte()) {
                        offsets.add(Pair(i + 4, 4))
                        i += 4
                        continue
                    }
                }
                i++
            }

            if (offsets.isEmpty()) {
                if (data.isNotEmpty()) {
                    nalus.add(data)
                }
                return nalus
            }

            for (idx in 0 until offsets.size) {
                val start = offsets[idx].first
                val end = if (idx + 1 < offsets.size) {
                    val nextStart = offsets[idx + 1].first
                    val nextStartCodeLen = offsets[idx + 1].second
                    nextStart - nextStartCodeLen
                } else {
                    data.size
                }
                if (end > start) {
                    val nalu = ByteArray(end - start)
                    System.arraycopy(data, start, nalu, 0, nalu.size)
                    nalus.add(nalu)
                }
            }
            return nalus
        }
    }

    override fun setBitrate(bitrateBps: Int) {
        val bundle = Bundle().apply {
            putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, bitrateBps)
        }
        try {
            mediaCodec?.setParameters(bundle)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun requestKeyFrame() {
        val bundle = Bundle().apply {
            putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
        }
        try {
            mediaCodec?.setParameters(bundle)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun setOutputListener(listener: (EncodedVideoPacket) -> Unit) {
        this.outputListener = listener
    }

    @Synchronized
    override fun stop() {
        if (!isRunning.getAndSet(false)) return
        try {
            drainThread?.interrupt()
            drainThread?.join(300)
        } catch (e: InterruptedException) {
            // ignore
        }
        drainThread = null

        try {
            mediaCodec?.stop()
        } catch (e: Exception) {
            // ignore
        }
    }

    override fun getSps(): ByteArray? = sps
    override fun getPps(): ByteArray? = pps

    @Synchronized
    override fun release() {
        stop()
        try {
            mediaCodec?.release()
        } catch (e: Exception) {
            // ignore
        }
        mediaCodec = null
        sps = null
        pps = null
    }
}
