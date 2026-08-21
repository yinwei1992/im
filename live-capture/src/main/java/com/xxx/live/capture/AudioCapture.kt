package com.xxx.live.capture

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.xxx.live.api.AudioConfig
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Audio capture implementation using AudioRecord.
 */
class AudioCapture(
    private val audioConfig: AudioConfig
) {
    private var audioRecord: AudioRecord? = null
    private var isRecording = AtomicBoolean(false)
    private var isMuted = AtomicBoolean(false)
    private var recordThread: Thread? = null
    private var frameListener: ((AudioFrame) -> Unit)? = null
    private var bufferSizeInBytes: Int = 0

    // Audio effects for noise cancellation & echo suppression
    private var aec: android.media.audiofx.AcousticEchoCanceler? = null
    private var ns: android.media.audiofx.NoiseSuppressor? = null
    private var agc: android.media.audiofx.AutomaticGainControl? = null

    fun setFrameListener(listener: (AudioFrame) -> Unit) {
        this.frameListener = listener
    }

    fun setMute(muted: Boolean) {
        isMuted.set(muted)
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (isRecording.get()) return

        val channelConfig = if (audioConfig.channelCount == 1) {
            AudioFormat.CHANNEL_IN_MONO
        } else {
            AudioFormat.CHANNEL_IN_STEREO
        }

        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBufferSize = AudioRecord.getMinBufferSize(
            audioConfig.sampleRate,
            channelConfig,
            audioFormat
        )
        bufferSizeInBytes = minBufferSize * 2

        try {
            // Use VOICE_COMMUNICATION for built-in echo cancellation & noise suppression
            var record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                audioConfig.sampleRate,
                channelConfig,
                audioFormat,
                bufferSizeInBytes
            )

            if (record.state != AudioRecord.STATE_INITIALIZED) {
                // Fallback to standard MIC if VOICE_COMMUNICATION not supported
                record = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    audioConfig.sampleRate,
                    channelConfig,
                    audioFormat,
                    bufferSizeInBytes
                )
            }

            if (record.state != AudioRecord.STATE_INITIALIZED) {
                android.util.Log.e("LiveLab_Audio", "AudioRecord initialization failed!")
                record.release()
                return
            }

            // Enable hardware audio effects
            val sessionId = record.audioSessionId
            try {
                if (android.media.audiofx.AcousticEchoCanceler.isAvailable()) {
                    aec = android.media.audiofx.AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
                }
                if (android.media.audiofx.NoiseSuppressor.isAvailable()) {
                    ns = android.media.audiofx.NoiseSuppressor.create(sessionId)?.apply { enabled = true }
                }
                if (android.media.audiofx.AutomaticGainControl.isAvailable()) {
                    agc = android.media.audiofx.AutomaticGainControl.create(sessionId)?.apply { enabled = true }
                }
            } catch (e: Exception) {
                // ignore effect errors
            }

            audioRecord = record
            record.startRecording()
            isRecording.set(true)
            android.util.Log.i("LiveLab_Audio", "AudioRecord started with AEC/NS: sampleRate=${audioConfig.sampleRate}")

            recordThread = Thread({
                readAudioLoop()
            }, "LiveAudioCaptureThread").apply { start() }

        } catch (e: Exception) {
            android.util.Log.e("LiveLab_Audio", "AudioRecord start exception: ${e.message}", e)
            stop()
        }
    }

    private fun readAudioLoop() {
        val samplesPerChunk = 1024
        val bytesPerSample = audioConfig.bitDepth / 8
        val chunkSize = samplesPerChunk * audioConfig.channelCount * bytesPerSample
        val buffer = ByteArray(chunkSize)
        val outputBuffer = ByteBuffer.allocateDirect(chunkSize)
        var totalFrames = 0L

        while (isRecording.get()) {
            val readBytes = audioRecord?.read(buffer, 0, chunkSize) ?: -1
            if (readBytes > 0) {
                outputBuffer.clear()
                if (isMuted.get()) {
                    for (i in 0 until readBytes) {
                        outputBuffer.put(0.toByte())
                    }
                } else {
                    outputBuffer.put(buffer, 0, readBytes)
                }
                outputBuffer.flip()

                val timestampUs = System.nanoTime() / 1000
                val frame = AudioFrame(
                    timestampUs = timestampUs,
                    data = outputBuffer,
                    sampleRate = audioConfig.sampleRate,
                    channelCount = audioConfig.channelCount,
                    bitDepth = audioConfig.bitDepth
                )
                if (totalFrames++ % 200 == 0L) {
                    android.util.Log.i("LiveLab_Audio", "Captured $totalFrames audio frames")
                }
                frameListener?.invoke(frame)
            } else if (readBytes < 0) {
                android.util.Log.w("LiveLab_Audio", "AudioRecord read returned error: $readBytes")
            }
        }
    }

    fun stop() {
        isRecording.set(false)
        try {
            recordThread?.join(500)
        } catch (e: InterruptedException) {
            // ignore
        }
        recordThread = null

        try {
            aec?.release()
            aec = null
            ns?.release()
            ns = null
            agc?.release()
            agc = null
            audioRecord?.stop()
            audioRecord?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        audioRecord = null
    }

    fun release() {
        stop()
        frameListener = null
    }
}
