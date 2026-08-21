package com.xxx.live.codec

import android.media.MediaCodec
import com.xxx.live.capture.AudioFrame
import java.nio.ByteBuffer

/**
 * Encoded audio output data.
 */
data class EncodedAudioPacket(
    val data: ByteBuffer,
    val info: MediaCodec.BufferInfo,
    val audioSpecificConfig: ByteArray? = null
)

/**
 * Audio encoder abstraction interface.
 */
interface AudioEncoder {
    fun prepare()
    fun start()
    fun encodeFrame(frame: AudioFrame)
    fun getAudioSpecificConfig(): ByteArray? = null
    fun setOutputListener(listener: (EncodedAudioPacket) -> Unit)
    fun stop()
    fun release()
}
