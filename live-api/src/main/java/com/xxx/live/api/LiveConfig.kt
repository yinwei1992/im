package com.xxx.live.api

/**
 * Aggregated live streaming configuration.
 */
data class LiveConfig(
    val publishUrl: String = "",
    val videoConfig: VideoConfig = VideoConfig(),
    val audioConfig: AudioConfig = AudioConfig(),
    val autoReconnect: Boolean = true,
    val maxReconnectAttempts: Int = 5,
    val reconnectIntervalMs: Long = 3000L,
    val adaptiveBitrateEnabled: Boolean = true
) {
    class Builder {
        private var publishUrl: String = ""
        private var videoConfig: VideoConfig = VideoConfig()
        private var audioConfig: AudioConfig = AudioConfig()
        private var autoReconnect: Boolean = true
        private var maxReconnectAttempts: Int = 5
        private var reconnectIntervalMs: Long = 3000L
        private var adaptiveBitrateEnabled: Boolean = true

        fun setPublishUrl(url: String) = apply { this.publishUrl = url }
        fun setVideoConfig(config: VideoConfig) = apply { this.videoConfig = config }
        fun setAudioConfig(config: AudioConfig) = apply { this.audioConfig = config }
        fun setAutoReconnect(enable: Boolean) = apply { this.autoReconnect = enable }
        fun setMaxReconnectAttempts(attempts: Int) = apply { this.maxReconnectAttempts = attempts }
        fun setReconnectIntervalMs(interval: Long) = apply { this.reconnectIntervalMs = interval }
        fun setAdaptiveBitrateEnabled(enable: Boolean) = apply { this.adaptiveBitrateEnabled = enable }

        fun build(): LiveConfig = LiveConfig(
            publishUrl = publishUrl,
            videoConfig = videoConfig,
            audioConfig = audioConfig,
            autoReconnect = autoReconnect,
            maxReconnectAttempts = maxReconnectAttempts,
            reconnectIntervalMs = reconnectIntervalMs,
            adaptiveBitrateEnabled = adaptiveBitrateEnabled
        )
    }
}
