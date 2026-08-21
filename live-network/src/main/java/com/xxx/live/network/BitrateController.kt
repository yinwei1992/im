package com.xxx.live.network

import android.os.Handler
import android.os.Looper

/**
 * Adaptive Bitrate (ABR) Controller.
 * Dynamically scales video bitrate up/down based on network throughput and drop rate.
 */
class BitrateController(
    val initialBitrate: Int = 2_000_000,
    val minBitrate: Int = 600_000,
    val maxBitrate: Int = 4_000_000
) {
    interface BitrateChangeListener {
        fun onBitrateChanged(newBitrate: Int)
    }

    private var currentBitrate: Int = initialBitrate
    private var listener: BitrateChangeListener? = null
    private var lastDroppedFrames: Long = 0L
    private val handler = Handler(Looper.getMainLooper())
    private var isRunning = false

    fun setListener(listener: BitrateChangeListener) {
        this.listener = listener
    }

    fun start() {
        if (isRunning) return
        isRunning = true
        currentBitrate = initialBitrate
        lastDroppedFrames = 0L
    }

    fun updateMetrics(totalDroppedFrames: Long, queueOccupancyRatio: Double) {
        if (!isRunning) return

        val recentDrops = totalDroppedFrames - lastDroppedFrames
        lastDroppedFrames = totalDroppedFrames

        if (recentDrops > 2 || queueOccupancyRatio > 0.25) {
            // Congestion detected, step down bitrate by 25%
            val newBitrate = (currentBitrate * 0.75).toInt().coerceAtLeast(minBitrate)
            if (newBitrate != currentBitrate) {
                currentBitrate = newBitrate
                listener?.onBitrateChanged(currentBitrate)
            }
        } else if (recentDrops == 0L && queueOccupancyRatio < 0.08) {
            // Network is clear, gradually increase bitrate by 5%
            val newBitrate = (currentBitrate * 1.05).toInt().coerceAtMost(maxBitrate)
            if (newBitrate != currentBitrate) {
                currentBitrate = newBitrate
                listener?.onBitrateChanged(currentBitrate)
            }
        }
    }

    fun stop() {
        isRunning = false
        handler.removeCallbacksAndMessages(null)
    }
}
