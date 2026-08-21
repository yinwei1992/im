package com.xxx.live.core

import android.content.Context
import androidx.lifecycle.LifecycleOwner
import com.xxx.live.api.LiveConfig
import com.xxx.live.api.LiveEngine
import com.xxx.live.api.LiveListener
import com.xxx.live.api.LiveState

/**
 * Default implementation of LiveEngine interface.
 */
class LiveEngineImpl : LiveEngine {

    private var session: LiveSession? = null
    private var appContext: Context? = null
    private var liveConfig: LiveConfig = LiveConfig()

    override val currentState: LiveState
        get() = session?.currentState ?: LiveState.IDLE

    override val config: LiveConfig
        get() = session?.config ?: liveConfig

    override fun init(context: Context, config: LiveConfig) {
        this.appContext = context.applicationContext
        this.liveConfig = config
        this.session = LiveSession(appContext!!, config)
    }

    override fun startPreview(lifecycleOwner: LifecycleOwner, surface: Any?) {
        checkSession().startPreview(lifecycleOwner, surface)
    }

    override fun stopPreview() {
        session?.stopPreview()
    }

    override fun startStream(url: String?) {
        checkSession().startStream(url)
    }

    override fun stopStream() {
        session?.stopStream()
    }

    override fun switchCamera() {
        session?.switchCamera()
    }

    override fun setMute(isMuted: Boolean) {
        session?.setMute(isMuted)
    }

    override fun setBitrate(bitrateBps: Int) {
        session?.setBitrate(bitrateBps)
    }

    override fun addListener(listener: LiveListener) {
        checkSession().addListener(listener)
    }

    override fun removeListener(listener: LiveListener) {
        session?.removeListener(listener)
    }

    override fun release() {
        session?.release()
        session = null
        appContext = null
    }

    private fun checkSession(): LiveSession {
        return session ?: throw IllegalStateException("LiveEngine is not initialized. Call init(context, config) first.")
    }
}
