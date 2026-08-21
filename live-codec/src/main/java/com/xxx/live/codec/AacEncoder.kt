package com.xxx.live.codec

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import com.xxx.live.api.AudioConfig
import com.xxx.live.capture.AudioFrame
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AAC-LC Hardware Audio Encoder using Android MediaCodec.
 */
class AacEncoder(
    private val audioConfig: AudioConfig
) : AudioEncoder {

    private var mediaCodec: MediaCodec? = null
    private val isRunning = AtomicBoolean(false)
    private var drainThread: Thread? = null
    private var outputListener: ((EncodedAudioPacket) -> Unit)? = null
    private var audioSpecificConfig: ByteArray? = null

    @Synchronized
    override fun prepare() {
        try {
            mediaCodec?.stop()
            mediaCodec?.release()
        } catch (e: Exception) {
            // ignore
        }
        mediaCodec = null
        audioSpecificConfig = null

        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            audioConfig.sampleRate,
            audioConfig.channelCount
        ).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, audioConfig.bitrate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }

        mediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
            configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        }

        // Generate default AudioSpecificConfig (2 bytes for AAC-LC)
        audioSpecificConfig = generateAudioSpecificConfig(audioConfig.sampleRate, audioConfig.channelCount)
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
            }, "AacDrainThread").apply { start() }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun encodeFrame(frame: AudioFrame) {
        if (!isRunning.get()) return
        val codec = mediaCodec ?: return

        try {
            val inputBufferIndex = codec.dequeueInputBuffer(10_000)
            if (inputBufferIndex >= 0 && isRunning.get()) {
                val inputBuffer = codec.getInputBuffer(inputBufferIndex) ?: return
                inputBuffer.clear()
                val data = frame.data
                data.rewind()
                val size = minOf(data.remaining(), inputBuffer.remaining())
                inputBuffer.put(data)

                codec.queueInputBuffer(
                    inputBufferIndex,
                    0,
                    size,
                    frame.timestampUs,
                    0
                )
            }
        } catch (e: IllegalStateException) {
            // Safe ignore when stopping
        } catch (e: Exception) {
            if (isRunning.get()) {
                e.printStackTrace()
            }
        }
    }

    private var baseAudioPtsUs: Long = -1L
    private var aacFrameIndex: Long = 0L

    private fun drainEncoder() {
        val bufferInfo = MediaCodec.BufferInfo()
        baseAudioPtsUs = -1L
        aacFrameIndex = 0L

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
                            val config = ByteArray(bufferInfo.size)
                            outputBuffer.get(config)
                            audioSpecificConfig = config
                        } else {
                            if (baseAudioPtsUs < 0) {
                                baseAudioPtsUs = bufferInfo.presentationTimeUs
                                aacFrameIndex = 0L
                            }
                            val exactPtsUs = baseAudioPtsUs + (aacFrameIndex++ * 1024 * 1_000_000L / audioConfig.sampleRate)

                            val outData = ByteBuffer.allocateDirect(bufferInfo.size)
                            outData.put(outputBuffer)
                            outData.flip()

                            val cloneInfo = MediaCodec.BufferInfo().apply {
                                set(0, bufferInfo.size, exactPtsUs, bufferInfo.flags)
                            }

                            outputListener?.invoke(
                                EncodedAudioPacket(
                                    data = outData,
                                    info = cloneInfo,
                                    audioSpecificConfig = audioSpecificConfig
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

    private fun generateAudioSpecificConfig(sampleRate: Int, channelCount: Int): ByteArray {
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

    override fun getAudioSpecificConfig(): ByteArray? = audioSpecificConfig

    override fun setOutputListener(listener: (EncodedAudioPacket) -> Unit) {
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

    @Synchronized
    override fun release() {
        stop()
        try {
            mediaCodec?.release()
        } catch (e: Exception) {
            // ignore
        }
        mediaCodec = null
        audioSpecificConfig = null
    }
}
