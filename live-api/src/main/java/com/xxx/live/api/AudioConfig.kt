package com.xxx.live.api

/**
 * Configuration parameters for audio capture and encoding.
 */
data class AudioConfig(
    val sampleRate: Int = 44100, // 44.1 kHz
    val channelCount: Int = 2, // Stereo = 2, Mono = 1
    val bitDepth: Int = 16, // PCM 16-bit
    val bitrate: Int = 64_000, // 64 kbps
    val mimeType: String = "audio/mp4a-latm", // AAC-LC
    val echoCancellation: Boolean = true,
    val noiseSuppression: Boolean = true
)
