package com.xxx.live.network

import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Manages auto-reconnect strategy with exponential backoff.
 */
class ReconnectManager(
    private val maxAttempts: Int = 5,
    private val baseIntervalMs: Long = 2000L,
    private val maxIntervalMs: Long = 15000L
) {
    interface ReconnectCallback {
        fun onPerformReconnect(attemptIndex: Int, maxAttempts: Int)
        fun onReconnectFailed()
    }

    private val handler = Handler(Looper.getMainLooper())
    private val currentAttempt = AtomicInteger(0)
    private val isReconnecting = AtomicBoolean(false)
    private var callback: ReconnectCallback? = null

    fun setCallback(cb: ReconnectCallback) {
        this.callback = cb
    }

    fun startReconnect() {
        if (isReconnecting.get()) return
        isReconnecting.set(true)
        currentAttempt.set(0)
        scheduleNext()
    }

    private fun scheduleNext() {
        val attempt = currentAttempt.incrementAndGet()
        if (attempt > maxAttempts) {
            isReconnecting.set(false)
            callback?.onReconnectFailed()
            return
        }

        // Exponential backoff: base * 1.5^(attempt - 1)
        val delay = (baseIntervalMs * Math.pow(1.5, (attempt - 1).toDouble())).toLong().coerceAtMost(maxIntervalMs)

        handler.postDelayed({
            if (isReconnecting.get()) {
                callback?.onPerformReconnect(attempt, maxAttempts)
            }
        }, delay)
    }

    fun notifyReconnectSuccess() {
        cancel()
    }

    fun notifyReconnectFailed() {
        if (isReconnecting.get()) {
            scheduleNext()
        }
    }

    fun cancel() {
        isReconnecting.set(false)
        currentAttempt.set(0)
        handler.removeCallbacksAndMessages(null)
    }
}
