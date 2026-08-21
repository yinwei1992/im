package com.xxx.live.api

import android.content.Context
import android.view.Surface
import androidx.lifecycle.LifecycleOwner

/**
 * Top-level Live Stream Engine entry point.
 */
interface LiveEngine {

    /** Current state of the engine. */
    val currentState: LiveState

    /** Current active configuration. */
    val config: LiveConfig

    /**
     * Initializes the LiveEngine with application context and configuration.
     */
    fun init(context: Context, config: LiveConfig)

    /**
     * Sets or attaches preview surface/lifecycle for local camera rendering.
     */
    fun startPreview(lifecycleOwner: LifecycleOwner, surface: Any? = null)

    /**
     * Stops the local camera preview.
     */
    fun stopPreview()

    /**
     * Starts live streaming to the specified URL or configured publish URL.
     */
    fun startStream(url: String? = null)

    /**
     * Stops the live streaming session.
     */
    fun stopStream()

    /**
     * Switches between front and back cameras.
     */
    fun switchCamera()

    /**
     * Mutes or unmutes the audio stream.
     */
    fun setMute(isMuted: Boolean)

    /**
     * Dynamically updates the video bitrate (in bps).
     */
    fun setBitrate(bitrateBps: Int)

    /**
     * Registers a listener for state and event notifications.
     */
    fun addListener(listener: LiveListener)

    /**
     * Unregisters a previously registered listener.
     */
    fun removeListener(listener: LiveListener)

    /**
     * Releases all native resources, camera, codecs, and networking sockets.
     */
    fun release()

    companion object {
        /**
         * Factory function to create a new instance of LiveEngine.
         * The implementation will be loaded dynamically or via LiveEngineImpl.
         */
        var factory: (() -> LiveEngine)? = null

        fun create(): LiveEngine {
            val f = factory
            if (f != null) return f()
            // Fallback reflection instantiate com.xxx.live.core.LiveEngineImpl
            return try {
                val clazz = Class.forName("com.xxx.live.core.LiveEngineImpl")
                clazz.getDeclaredConstructor().newInstance() as LiveEngine
            } catch (e: Exception) {
                throw IllegalStateException("LiveEngine implementation not found. Ensure live-core is included in dependencies.", e)
            }
        }
    }
}
