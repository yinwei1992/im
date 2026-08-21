package com.xxx.live.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.xxx.live.api.*
import com.xxx.live.capture.AudioCapture
import com.xxx.live.capture.CameraCapture
import com.xxx.live.codec.AacEncoder
import com.xxx.live.codec.H264Encoder
import com.xxx.live.muxer.FlvMuxer
import com.xxx.live.network.BitrateController
import com.xxx.live.network.NetworkMonitor
import com.xxx.live.network.ReconnectManager
import com.xxx.live.render.CameraPreviewRenderer
import com.xxx.live.rtmp.RtmpClient
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

/**
 * Coordinates capture, encode, muxing, network transmission, and stats reporting for a live session.
 */
class LiveSession(
    private val context: Context,
    var config: LiveConfig
) {
    private val stateMachine = LiveStateMachine()
    private val listeners = CopyOnWriteArrayList<LiveListener>()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var cameraCapture: CameraCapture? = null
    private var audioCapture: AudioCapture? = null
    private var videoEncoder: H264Encoder? = null
    private var audioEncoder: AacEncoder? = null
    private var flvMuxer: FlvMuxer? = null
    private var rtmpClient: RtmpClient? = null
    private var previewRenderer: CameraPreviewRenderer? = null

    private var networkMonitor: NetworkMonitor? = null
    private var reconnectManager: ReconnectManager? = null
    private var bitrateController: BitrateController? = null

    private var isStreaming = false
    private var statsRunnable: Runnable? = null
    private var lastSentBytes = AtomicLong(0L)
    private var lastStatsTimestamp = AtomicLong(0L)

    val currentState: LiveState
        get() = stateMachine.currentState

    init {
        stateMachine.addListener(object : LiveStateMachine.StateChangeListener {
            override fun onStateChanged(oldState: LiveState, newState: LiveState) {
                mainHandler.post {
                    for (l in listeners) {
                        l.onStateChanged(newState)
                    }
                }
            }
        })

        initPipeline()
    }

    private fun initPipeline() {
        stateMachine.transitionTo(LiveState.INITIALIZING)

        previewRenderer = CameraPreviewRenderer()
        cameraCapture = CameraCapture(context, config.videoConfig)
        audioCapture = AudioCapture(config.audioConfig)

        videoEncoder = H264Encoder(config.videoConfig)
        audioEncoder = AacEncoder(config.audioConfig)

        flvMuxer = FlvMuxer(config.videoConfig, config.audioConfig)
        rtmpClient = RtmpClient()

        networkMonitor = NetworkMonitor(context)
        reconnectManager = ReconnectManager(
            maxAttempts = config.maxReconnectAttempts,
            baseIntervalMs = config.reconnectIntervalMs
        )
        bitrateController = BitrateController(
            initialBitrate = config.videoConfig.bitrate
        )

        setupListeners()
        stateMachine.transitionTo(LiveState.IDLE)
    }

    private fun setupListeners() {
        cameraCapture?.setFrameListener { videoFrame ->
            if (isStreaming) {
                videoEncoder?.encodeFrame(videoFrame)
            }
        }

        audioCapture?.setFrameListener { audioFrame ->
            if (isStreaming) {
                audioEncoder?.encodeFrame(audioFrame)
            }
        }

        videoEncoder?.setOutputListener { videoPacket ->
            val muxer = flvMuxer ?: return@setOutputListener
            val client = rtmpClient ?: return@setOutputListener
            val tags = muxer.muxVideo(videoPacket)
            for (tag in tags) {
                client.sendFlvTag(tag)
            }
        }

        audioEncoder?.setOutputListener { audioPacket ->
            val muxer = flvMuxer ?: return@setOutputListener
            val client = rtmpClient ?: return@setOutputListener
            val tags = muxer.muxAudio(audioPacket)
            for (tag in tags) {
                client.sendFlvTag(tag)
            }
        }

        rtmpClient?.setCallback(object : RtmpClient.RtmpCallback {
            override fun onConnected() {
                // Send FLV metadata tag upon RTMP connection
                flvMuxer?.let { muxer ->
                    val metaTag = muxer.createMetadataTag()
                    rtmpClient?.sendFlvTag(metaTag)
                }
            }

            override fun onPublishing() {
                stateMachine.transitionTo(LiveState.STREAMING)
                reconnectManager?.notifyReconnectSuccess()
                mainHandler.post {
                    for (l in listeners) {
                        l.onStateChanged(LiveState.STREAMING)
                    }
                }

                // Immediately send onMetaData + AVC Sequence Header + AAC Sequence Header
                flvMuxer?.let { muxer ->
                    val metaTag = muxer.createMetadataTag()
                    rtmpClient?.sendFlvTag(metaTag)

                    val sps = videoEncoder?.getSps()
                    val pps = videoEncoder?.getPps()
                    if (sps != null && pps != null) {
                        val avcHeader = muxer.createAvcSequenceHeader(sps, pps)
                        rtmpClient?.sendFlvTag(avcHeader)
                    }

                    val asc = audioEncoder?.getAudioSpecificConfig()
                    if (asc != null) {
                        val aacHeader = muxer.createAacSequenceHeader(asc)
                        rtmpClient?.sendFlvTag(aacHeader)
                    }
                }

                // Immediately request IDR keyframe from encoder
                videoEncoder?.requestKeyFrame()
            }

            override fun onDisconnected() {
                if (isStreaming && config.autoReconnect) {
                    stateMachine.transitionTo(LiveState.RECONNECTING)
                    reconnectManager?.startReconnect()
                } else {
                    stateMachine.transitionTo(LiveState.STOPPED)
                }
            }

            override fun onError(error: Exception) {
                mainHandler.post {
                    val liveErr = when (error) {
                        is LiveError -> error
                        else -> LiveError.RtmpConnectError(error.message ?: "RTMP Error", error)
                    }
                    for (l in listeners) {
                        l.onError(liveErr)
                    }
                }
                if (isStreaming && config.autoReconnect) {
                    stateMachine.transitionTo(LiveState.RECONNECTING)
                    reconnectManager?.notifyReconnectFailed()
                } else {
                    stateMachine.transitionTo(LiveState.ERROR)
                }
            }
        })

        reconnectManager?.setCallback(object : ReconnectManager.ReconnectCallback {
            override fun onPerformReconnect(attemptIndex: Int, maxAttempts: Int) {
                mainHandler.post {
                    for (l in listeners) {
                        l.onReconnectAttempt(attemptIndex, maxAttempts)
                    }
                }
                val url = config.publishUrl
                if (url.isNotEmpty()) {
                    flvMuxer?.reset()
                    videoEncoder?.requestKeyFrame()
                    rtmpClient?.connect(url)
                }
            }

            override fun onReconnectFailed() {
                stateMachine.transitionTo(LiveState.ERROR)
                mainHandler.post {
                    for (l in listeners) {
                        l.onError(LiveError.NetworkDisconnectedError("Reconnection failed after max attempts"))
                    }
                }
            }
        })

        bitrateController?.setListener(object : BitrateController.BitrateChangeListener {
            override fun onBitrateChanged(newBitrate: Int) {
                videoEncoder?.setBitrate(newBitrate)
            }
        })

        networkMonitor?.setListener(object : NetworkMonitor.NetworkListener {
            override fun onNetworkAvailable(type: NetworkMonitor.NetworkType) {
                if (stateMachine.currentState == LiveState.RECONNECTING) {
                    reconnectManager?.startReconnect()
                }
            }

            override fun onNetworkLost() {
                if (isStreaming) {
                    stateMachine.transitionTo(LiveState.RECONNECTING)
                }
            }
        })
    }

    fun addListener(listener: LiveListener) {
        listeners.add(listener)
    }

    fun removeListener(listener: LiveListener) {
        listeners.remove(listener)
    }

    fun startPreview(lifecycleOwner: LifecycleOwner, surface: Any? = null) {
        val previewView = surface as? PreviewView
        previewView?.let { previewRenderer?.attachPreview(it) }
        cameraCapture?.start(lifecycleOwner, previewView)
        stateMachine.transitionTo(LiveState.PREVIEWING)
    }

    fun stopPreview() {
        cameraCapture?.stop()
        stateMachine.transitionTo(LiveState.IDLE)
    }

    fun startStream(url: String?) {
        val publishUrl = if (!url.isNullOrEmpty()) url else config.publishUrl
        if (publishUrl.isEmpty()) {
            val err = LiveError.RtmpConnectError("Publish URL cannot be empty")
            for (l in listeners) l.onError(err)
            return
        }

        config = config.copy(publishUrl = publishUrl)
        isStreaming = true
        stateMachine.transitionTo(LiveState.CONNECTING)

        flvMuxer?.reset()

        videoEncoder?.prepare()
        videoEncoder?.start()

        audioEncoder?.prepare()
        audioEncoder?.start()

        audioCapture?.start()

        networkMonitor?.start()
        bitrateController?.start()

        rtmpClient?.connect(publishUrl)

        startStatsLoop()
    }

    fun stopStream() {
        isStreaming = false
        stopStatsLoop()

        reconnectManager?.cancel()
        networkMonitor?.stop()
        bitrateController?.stop()

        rtmpClient?.disconnect()
        audioCapture?.stop()
        videoEncoder?.stop()
        audioEncoder?.stop()

        stateMachine.transitionTo(LiveState.STOPPED)
    }

    fun switchCamera() {
        cameraCapture?.switchCamera()
    }

    fun setMute(isMuted: Boolean) {
        audioCapture?.setMute(isMuted)
    }

    fun setBitrate(bitrateBps: Int) {
        videoEncoder?.setBitrate(bitrateBps)
    }

    private fun startStatsLoop() {
        lastStatsTimestamp.set(System.currentTimeMillis())
        lastSentBytes.set(0L)

        statsRunnable = object : Runnable {
            override fun run() {
                if (!isStreaming) return

                val now = System.currentTimeMillis()
                val elapsedSec = (now - lastStatsTimestamp.get()) / 1000.0
                val currentBytes = rtmpClient?.totalSentBytes?.get() ?: 0L
                val bytesDiff = currentBytes - lastSentBytes.get()

                lastStatsTimestamp.set(now)
                lastSentBytes.set(currentBytes)

                val bitrateKbps = if (elapsedSec > 0) (bytesDiff * 8 / 1000.0) / elapsedSec else 0.0
                val dropped = rtmpClient?.droppedFrames?.get() ?: 0L

                val stats = LiveStats(
                    fps = config.videoConfig.fps.toDouble(),
                    videoBitrateKbps = bitrateKbps,
                    audioBitrateKbps = config.audioConfig.bitrate / 1000.0,
                    totalSentBytes = currentBytes,
                    droppedFrames = dropped,
                    rttMs = 20L
                )

                for (l in listeners) {
                    l.onStats(stats)
                }

                val occupancy = rtmpClient?.getQueueOccupancyRatio() ?: 0.0
                if (config.adaptiveBitrateEnabled) {
                    bitrateController?.updateMetrics(dropped, occupancy)
                }

                mainHandler.postDelayed(this, 1000L)
            }
        }
        mainHandler.postDelayed(statsRunnable!!, 1000L)
    }

    private fun stopStatsLoop() {
        statsRunnable?.let { mainHandler.removeCallbacks(it) }
        statsRunnable = null
    }

    fun release() {
        stopStream()
        stopPreview()
        cameraCapture?.release()
        audioCapture?.release()
        videoEncoder?.release()
        audioEncoder?.release()
        previewRenderer?.release()
        listeners.clear()
        stateMachine.reset()
    }
}
