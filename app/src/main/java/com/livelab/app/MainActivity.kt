package com.livelab.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.xxx.live.api.*

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var statusText: TextView
    private lateinit var statsText: TextView
    private lateinit var urlInput: EditText
    private lateinit var publishButton: MaterialButton
    private lateinit var switchCameraBtn: MaterialButton
    private lateinit var muteBtn: MaterialButton

    private lateinit var liveEngine: LiveEngine
    private var isMuted = false
    private var isPublishing = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true
        val audioGranted = permissions[Manifest.permission.RECORD_AUDIO] == true
        if (cameraGranted && audioGranted) {
            initAndStartPreview()
        } else {
            statusText.text = "需要相机与麦克风权限才能直播"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 保持屏幕常亮，防止直播或预览期间息屏
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        previewView = findViewById(R.id.cameraPreview)
        previewView.keepScreenOn = true
        statusText = findViewById(R.id.statusText)
        statsText = findViewById(R.id.statsText)
        urlInput = findViewById(R.id.urlInput)
        urlInput.setText("rtmp://192.168.10.149:1935/live/livestream")
        publishButton = findViewById(R.id.publishButton)
        switchCameraBtn = findViewById(R.id.switchCameraBtn)
        muteBtn = findViewById(R.id.muteBtn)

        liveEngine = LiveEngine.create()

        publishButton.setOnClickListener { togglePublishing() }
        switchCameraBtn.setOnClickListener { liveEngine.switchCamera() }
        muteBtn.setOnClickListener { toggleMute() }

        ensurePermissions()
    }

    private fun ensurePermissions() {
        val cameraGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val audioGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        if (cameraGranted && audioGranted) {
            initAndStartPreview()
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    private fun initAndStartPreview() {
        val config = LiveConfig.Builder()
            .setVideoConfig(
                VideoConfig(
                    width = 720,
                    height = 1280,
                    fps = 30,
                    bitrate = 1_500_000,
                    isFrontCamera = true
                )
            )
            .setAudioConfig(
                AudioConfig(
                    sampleRate = 48000,
                    channelCount = 1,
                    bitrate = 64_000
                )
            )
            .setAdaptiveBitrateEnabled(true)
            .setAutoReconnect(true)
            .setMaxReconnectAttempts(5)
            .build()

        liveEngine.init(this, config)

        liveEngine.addListener(object : LiveListener {
            override fun onStateChanged(newState: LiveState) {
                android.util.Log.i("LiveLab_App", "State changed to: ${newState.name}")
                statusText.text = "状态: ${newState.name}"
                when (newState) {
                    LiveState.CONNECTING -> {
                        isPublishing = true
                        publishButton.text = "连接中 (点击取消)"
                    }
                    LiveState.STREAMING -> {
                        isPublishing = true
                        publishButton.text = "结束直播"
                    }
                    LiveState.STOPPED, LiveState.IDLE -> {
                        isPublishing = false
                        publishButton.text = "开始直播"
                    }
                    LiveState.RECONNECTING -> {
                        isPublishing = true
                        statusText.text = "网络抖动，正在自动恢复..."
                        publishButton.text = "正在重连..."
                    }
                    LiveState.ERROR -> {
                        isPublishing = false
                        statusText.text = "推流异常中断"
                        publishButton.text = "开始直播"
                        Toast.makeText(this@MainActivity, "推流中断，请检查推流服务", Toast.LENGTH_LONG).show()
                    }
                    else -> {}
                }
            }

            override fun onStats(stats: LiveStats) {
                val sentMb = stats.totalSentBytes / (1024.0 * 1024.0)
                statsText.text = String.format(
                    "FPS: %.1f | 码率: %.0f kbps | 发送: %.2f MB | 丢帧: %d",
                    stats.fps,
                    stats.videoBitrateKbps,
                    sentMb,
                    stats.droppedFrames
                )
            }

            override fun onError(error: LiveError) {
                android.util.Log.w("LiveLab_App", "LiveError [${error.code}]: ${error.message}", error.cause)
            }

            override fun onReconnectAttempt(attemptIndex: Int, maxAttempts: Int) {
                statusText.text = "正在尝试第 $attemptIndex/$maxAttempts 次重连..."
            }
        })

        liveEngine.startPreview(this, previewView)
    }

    private fun togglePublishing() {
        if (!isPublishing) {
            val url = urlInput.text.toString().trim()
            if (url.isEmpty()) {
                Toast.makeText(this, "请输入推流地址", Toast.LENGTH_SHORT).show()
                return
            }
            try {
                val audioManager = getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
                audioManager.mode = android.media.AudioManager.MODE_IN_COMMUNICATION
                audioManager.isSpeakerphoneOn = true
            } catch (e: Exception) {
                // ignore
            }
            liveEngine.startStream(url)
            publishButton.text = "停止直播"
            isPublishing = true
        } else {
            liveEngine.stopStream()
            try {
                val audioManager = getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
                audioManager.mode = android.media.AudioManager.MODE_NORMAL
            } catch (e: Exception) {
                // ignore
            }
            publishButton.text = "开始直播"
            isPublishing = false
            statsText.text = ""
        }
    }

    private fun toggleMute() {
        isMuted = !isMuted
        liveEngine.setMute(isMuted)
        muteBtn.text = if (isMuted) "静音: 开" else "静音: 关"
    }

    override fun onDestroy() {
        super.onDestroy()
        liveEngine.release()
    }
}
