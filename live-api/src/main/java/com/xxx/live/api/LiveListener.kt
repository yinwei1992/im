package com.xxx.live.api

/**
 * Event callbacks for live streaming events, statistics, and errors.
 */
interface LiveListener {
    /**
     * Triggered when the streaming state transitions.
     */
    fun onStateChanged(newState: LiveState)

    /**
     * Triggered periodically with streaming statistics.
     */
    fun onStats(stats: LiveStats)

    /**
     * Triggered when an error occurs during capture, encoding, or transmission.
     */
    fun onError(error: LiveError)

    /**
     * Triggered when an automatic reconnection attempt begins.
     */
    fun onReconnectAttempt(attemptIndex: Int, maxAttempts: Int) {}
}

/**
 * Real-time streaming metrics.
 */
data class LiveStats(
    val fps: Double = 0.0,
    val videoBitrateKbps: Double = 0.0,
    val audioBitrateKbps: Double = 0.0,
    val totalSentBytes: Long = 0L,
    val droppedFrames: Long = 0L,
    val rttMs: Long = 0L
)
