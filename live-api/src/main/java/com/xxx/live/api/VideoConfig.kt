package com.xxx.live.api

/**
 * Configuration parameters for video capture and encoding.
 */
data class VideoConfig(
    val width: Int = 720,
    val height: Int = 1280,
    val fps: Int = 30,
    val bitrate: Int = 2_000_000, // 2 Mbps
    val keyFrameIntervalSeconds: Int = 2,
    val isFrontCamera: Boolean = true,
    val orientation: Int = 0, // 0, 90, 180, 270
    val mimeType: String = "video/avc" // H.264
)
