package com.xxx.live.codec

import android.media.MediaCodec
import android.view.Surface
import com.xxx.live.capture.VideoFrame
import java.nio.ByteBuffer

/**
 * Encoded video output data.
 */
data class EncodedVideoPacket(
    val data: ByteBuffer,
    val info: MediaCodec.BufferInfo,
    val isKeyFrame: Boolean,
    val sps: ByteArray? = null,
    val pps: ByteArray? = null
)

/**
 * Video encoder abstraction interface.
 */
interface VideoEncoder {
    fun prepare(): Surface?
    fun start()
    fun encodeFrame(frame: VideoFrame)
    fun setBitrate(bitrateBps: Int)
    fun requestKeyFrame()
    fun getSps(): ByteArray? = null
    fun getPps(): ByteArray? = null
    fun setOutputListener(listener: (EncodedVideoPacket) -> Unit)
    fun stop()
    fun release()
}
