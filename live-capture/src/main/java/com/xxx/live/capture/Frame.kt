package com.xxx.live.capture

import java.nio.ByteBuffer

/**
 * Base representation of raw or encoded media frames.
 */
sealed class Frame(
    val timestampUs: Long,
    val data: ByteBuffer
)

/**
 * Raw or intermediate video frame.
 */
class VideoFrame(
    timestampUs: Long,
    data: ByteBuffer,
    val width: Int,
    val height: Int,
    val rotation: Int = 0,
    val pixelFormat: PixelFormat = PixelFormat.YUV420_888
) : Frame(timestampUs, data) {
    enum class PixelFormat {
        NV21,
        I420,
        YUV420_888,
        RGBA
    }
}

/**
 * Raw PCM audio frame.
 */
class AudioFrame(
    timestampUs: Long,
    data: ByteBuffer,
    val sampleRate: Int = 44100,
    val channelCount: Int = 2,
    val bitDepth: Int = 16
) : Frame(timestampUs, data)
