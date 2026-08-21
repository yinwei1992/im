package com.xxx.live.api

/**
 * Represents the lifecycle state of the live streaming session.
 */
enum class LiveState {
    /** Engine is idle and not initialized or stopped. */
    IDLE,

    /** Engine is initializing resources (camera, audio, encoders). */
    INITIALIZING,

    /** Local camera preview is active, but streaming is not started. */
    PREVIEWING,

    /** Connecting to the streaming server (e.g. RTMP handshake). */
    CONNECTING,

    /** Currently streaming audio/video to the server. */
    STREAMING,

    /** Network disconnected, attempting to reconnect. */
    RECONNECTING,

    /** Stream has been stopped. */
    STOPPED,

    /** An unrecoverable error occurred. */
    ERROR
}
