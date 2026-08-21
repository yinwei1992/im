package com.xxx.live.rtmp

import com.xxx.live.muxer.FlvTag
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.concurrent.BlockingQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * RTMP Network Publisher Client.
 */
class RtmpClient {

    interface RtmpCallback {
        fun onConnected()
        fun onPublishing()
        fun onDisconnected()
        fun onError(error: Exception)
    }

    private var socket: Socket? = null
    private var inputStream: BufferedInputStream? = null
    private var outputStream: BufferedOutputStream? = null

    private val isRunning = AtomicBoolean(false)
    private val isPublishing = AtomicBoolean(false)
    private var sendThread: Thread? = null

    private val chunkStream = RtmpChunkStream(4096)
    private val handshake = RtmpHandshake()

    private var callback: RtmpCallback? = null
    val totalSentBytes = AtomicLong(0L)
    val droppedFrames = AtomicLong(0L)

    fun setCallback(cb: RtmpCallback) {
        this.callback = cb
    }

    fun connect(rtmpUrl: String) {
        if (isRunning.get()) {
            disconnect()
        }

        val parsed = parseUrl(rtmpUrl)
        val host = parsed.host
        val port = parsed.port
        val app = parsed.app
        val streamName = parsed.streamName

        logI("Connecting to RTMP: host=$host, port=$port, app=$app, stream=$streamName")

        Thread({
            try {
                isRunning.set(true)
                sendQueue.clear()
                totalSentBytes.set(0L)
                droppedFrames.set(0L)
                val s = Socket()
                s.tcpNoDelay = true
                s.keepAlive = true
                s.sendBufferSize = 256 * 1024
                s.receiveBufferSize = 64 * 1024
                s.soTimeout = 10000
                logI("Socket connecting to $host:$port...")
                s.connect(InetSocketAddress(host, port), 5000)
                socket = s
                logI("Socket connected!")

                val input = BufferedInputStream(s.getInputStream())
                val output = BufferedOutputStream(s.getOutputStream())
                inputStream = input
                outputStream = output

                // 1. Handshake
                logI("Performing RTMP Handshake...")
                handshake.perform(input, output)
                logI("RTMP Handshake SUCCESS!")

                // 2. Set chunk size to 4096
                val chunkSize = 4096
                chunkStream.setChunkSize(chunkSize)
                val setChunkMsg = RtmpCommand.createSetChunkSize(chunkSize)
                chunkStream.writeMessage(output, setChunkMsg)
                output.flush()

                // 3. Connect Command
                val tcUrl = "rtmp://$host:$port/$app"
                val connectMsg = RtmpCommand.createConnect(app, tcUrl)
                chunkStream.writeMessage(output, connectMsg)

                // 4. Stream commands
                val releaseMsg = RtmpCommand.createReleaseStream(streamName)
                chunkStream.writeMessage(output, releaseMsg)

                val fcPubMsg = RtmpCommand.createFCPublish(streamName)
                chunkStream.writeMessage(output, fcPubMsg)

                val createStreamMsg = RtmpCommand.createCreateStream()
                chunkStream.writeMessage(output, createStreamMsg)

                val publishMsg = RtmpCommand.createPublish(streamName, streamId = 1)
                chunkStream.writeMessage(output, publishMsg)
                output.flush()

                logI("RTMP Publish commands sent!")

                isPublishing.set(true)
                callback?.onConnected()
                callback?.onPublishing()

                // Start read and send threads
                startReadLoop(input)
                startSendLoop(output)

            } catch (e: Exception) {
                logE("RTMP Connect error: ${e.message}", e)
                disconnect()
                callback?.onError(e)
            }
        }, "RtmpConnectThread").start()
    }

    private var readThread: Thread? = null

    private fun startReadLoop(input: BufferedInputStream) {
        readThread = Thread({
            logI("RtmpReadThread started")
            val buffer = ByteArray(4096)
            while (isRunning.get()) {
                try {
                    val read = input.read(buffer)
                    if (read == -1) {
                        logI("RTMP Server closed stream input")
                        break
                    }
                } catch (e: java.net.SocketTimeoutException) {
                    // Timeout is expected on idle read, continue loop
                    continue
                } catch (e: Exception) {
                    if (isRunning.get()) {
                        logE("RtmpReadThread read exception: ${e.message}")
                    }
                    break
                }
            }
            logI("RtmpReadThread ended")
        }, "RtmpReadThread").apply { start() }
    }

    private fun startSendLoop(output: BufferedOutputStream) {
        sendThread = Thread({
            logI("RtmpSendThread started")
            while (isRunning.get()) {
                try {
                    val message = sendQueue.poll(100, TimeUnit.MILLISECONDS) ?: continue
                    chunkStream.writeMessage(output, message)
                    totalSentBytes.addAndGet(message.payload.size.toLong())
                    output.flush()
                } catch (e: Exception) {
                    if (isRunning.get()) {
                        logE("RtmpSendThread error: ${e.message}", e)
                        disconnect()
                        callback?.onError(e)
                    }
                }
            }
            logI("RtmpSendThread ended")
        }, "RtmpSendThread").apply { start() }
    }

    private fun logI(msg: String) {
        try {
            android.util.Log.i("LiveLab_RTMP", msg)
        } catch (e: Throwable) {
            println("[LiveLab_RTMP] $msg")
        }
    }

    private fun logE(msg: String, tr: Throwable? = null) {
        try {
            android.util.Log.e("LiveLab_RTMP", msg, tr)
        } catch (e: Throwable) {
            println("[LiveLab_RTMP] ERROR: $msg")
            tr?.printStackTrace()
        }
    }

    companion object {
        private const val MAX_QUEUE_CAPACITY = 150
        private const val CONGESTION_DROP_P_FRAME_THRESHOLD = 15 // ~500ms of lag
        private const val CRITICAL_QUEUE_THRESHOLD = 45          // ~1.5s of lag
    }

    private val sendQueue = java.util.concurrent.LinkedBlockingQueue<RtmpMessage>(MAX_QUEUE_CAPACITY)

    fun getQueueSize(): Int = sendQueue.size
    fun getQueueOccupancyRatio(): Double = sendQueue.size.toDouble() / MAX_QUEUE_CAPACITY.toDouble()

    fun sendFlvTag(tag: FlvTag) {
        if (!isPublishing.get()) return

        val csid = when (tag.tagType) {
            FlvTag.TAG_TYPE_AUDIO -> RtmpMessage.CSID_AUDIO
            FlvTag.TAG_TYPE_VIDEO -> RtmpMessage.CSID_VIDEO
            FlvTag.TAG_TYPE_SCRIPT -> RtmpMessage.CSID_DATA
            else -> RtmpMessage.CSID_COMMAND
        }

        val messageType = when (tag.tagType) {
            FlvTag.TAG_TYPE_AUDIO -> RtmpMessage.TYPE_AUDIO
            FlvTag.TAG_TYPE_VIDEO -> RtmpMessage.TYPE_VIDEO
            FlvTag.TAG_TYPE_SCRIPT -> RtmpMessage.TYPE_DATA_AMF0
            else -> RtmpMessage.TYPE_COMMAND_AMF0
        }

        val isAudio = tag.isAudio
        val isKeyframe = tag.isVideoKeyframe || tag.isSequenceHeader
        val currentQueueSize = sendQueue.size

        // WEAK NETWORK ADAPTATION (丢P保I保音):
        // 1. Audio and Video Sequence Headers / Keyframes are NEVER dropped on congestion.
        // 2. If queue builds up (network slow), immediately drop incoming Video P-frames.
        if (!isAudio && !isKeyframe && currentQueueSize >= CONGESTION_DROP_P_FRAME_THRESHOLD) {
            droppedFrames.incrementAndGet()
            return
        }

        // 3. If queue reaches critical threshold, purge old P-frames to clear socket backlog
        if (currentQueueSize >= CRITICAL_QUEUE_THRESHOLD) {
            val iterator = sendQueue.iterator()
            var purged = 0
            while (iterator.hasNext() && purged < 10) {
                val item = iterator.next()
                if (item.isVideo && !item.isVideoKeyframe && !item.isSequenceHeader) {
                    iterator.remove()
                    droppedFrames.incrementAndGet()
                    purged++
                }
            }
        }

        val msg = RtmpMessage(
            csid = csid,
            messageType = messageType,
            timestamp = tag.timestamp,
            streamId = 1,
            payload = tag.data
        )

        val success = sendQueue.offer(msg)
        if (!success) {
            droppedFrames.incrementAndGet()
        }
    }

    fun disconnect() {
        if (!isRunning.getAndSet(false)) return
        isPublishing.set(false)

        try {
            sendThread?.interrupt()
            sendThread?.join(500)
        } catch (e: Exception) {
            // ignore
        }
        sendThread = null

        try {
            readThread?.interrupt()
            readThread?.join(500)
        } catch (e: Exception) {
            // ignore
        }
        readThread = null

        sendQueue.clear()

        try {
            outputStream?.close()
            inputStream?.close()
            socket?.close()
        } catch (e: Exception) {
            // ignore
        }
        socket = null
        inputStream = null
        outputStream = null

        callback?.onDisconnected()
    }

    private data class ParsedUrl(val host: String, val port: Int, val app: String, val streamName: String)

    private fun parseUrl(rawUrl: String): ParsedUrl {
        var url = rawUrl.trim()
        if (!url.startsWith("rtmp://", ignoreCase = true)) {
            url = "rtmp://$url"
        }
        val regex = Regex("""rtmp://([^:/]+)(?::(\d+))?(/.*)?""", RegexOption.IGNORE_CASE)
        val match = regex.find(url)
        if (match != null) {
            val host = match.groupValues[1]
            val portStr = match.groupValues[2]
            val port = if (portStr.isNotEmpty()) portStr.toInt() else 1935
            val path = (match.groupValues.getOrNull(3) ?: "").trimStart('/')
            val parts = path.split('/', limit = 2)
            val app = if (parts.isNotEmpty() && parts[0].isNotEmpty()) parts[0] else "live"
            val streamName = if (parts.size > 1 && parts[1].isNotEmpty()) parts[1] else "livestream"
            return ParsedUrl(host, port, app, streamName)
        }
        return ParsedUrl("127.0.0.1", 1935, "live", "livestream")
    }
}
