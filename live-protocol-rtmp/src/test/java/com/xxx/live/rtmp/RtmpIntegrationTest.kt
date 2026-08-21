package com.xxx.live.rtmp

import com.xxx.live.muxer.FlvTag
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class RtmpIntegrationTest {

    @Test
    fun testLivePublishToMediaMtx() {
        val client = RtmpClient()
        val latch = java.util.concurrent.CountDownLatch(1)
        var connected = false
        var publishing = false
        var error: Exception? = null

        client.setCallback(object : RtmpClient.RtmpCallback {
            override fun onConnected() {
                connected = true
                println("RTMP Test: Connected!")
            }

            override fun onPublishing() {
                publishing = true
                println("RTMP Test: Publishing!")
            }

            override fun onDisconnected() {
                println("RTMP Test: Disconnected!")
                latch.countDown()
            }

            override fun onError(err: Exception) {
                println("RTMP Test: Error: ${err.message}")
                error = err
                latch.countDown()
            }
        })

        client.connect("rtmp://127.0.0.1:1935/live/livestream")
        Thread.sleep(1000)

        // Create dummy AVC sequence header and video tags
        val sps = byteArrayOf(0x67, 0x42, 0x00, 0x1E, 0x95.toByte(), 0xA0.toByte(), 0x0B.toByte(), 0x77.toByte(), 0x78.toByte(), 0x10.toByte())
        val pps = byteArrayOf(0x68, 0xCE.toByte(), 0x38, 0x80.toByte())

        val muxer = com.xxx.live.muxer.FlvMuxer(
            com.xxx.live.api.VideoConfig(width = 720, height = 1280),
            com.xxx.live.api.AudioConfig()
        )

        val metaTag = muxer.createMetadataTag()
        client.sendFlvTag(metaTag)

        val seqHeader = muxer.createAvcSequenceHeader(sps, pps)
        client.sendFlvTag(seqHeader)

        // Send a few mock video frames
        val mockNalu = byteArrayOf(0x17, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x04, 0x65, 0x88.toByte(), 0x84.toByte(), 0x00)
        for (i in 0..10) {
            val tag = FlvTag(
                tagType = FlvTag.TAG_TYPE_VIDEO,
                timestamp = (i * 33).toLong(),
                data = mockNalu
            )
            client.sendFlvTag(tag)
            Thread.sleep(50)
        }

        Thread.sleep(500)
        client.disconnect()
    }
}
