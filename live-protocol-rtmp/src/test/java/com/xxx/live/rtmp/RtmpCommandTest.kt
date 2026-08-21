package com.xxx.live.rtmp

import org.junit.Assert.*
import org.junit.Test

class RtmpCommandTest {

    @Test
    fun testCreateSetChunkSize() {
        val msg = RtmpCommand.createSetChunkSize(4096)
        assertEquals(RtmpMessage.CSID_PROTOCOL_CONTROL, msg.csid)
        assertEquals(RtmpMessage.TYPE_SET_CHUNK_SIZE, msg.messageType)
        assertEquals(4, msg.payload.size)
        // 4096 = 0x00001000
        assertEquals(0x10.toByte(), msg.payload[2])
        assertEquals(0x00.toByte(), msg.payload[3])
    }

    @Test
    fun testCreateConnect() {
        val msg = RtmpCommand.createConnect("live", "rtmp://localhost:1935/live")
        assertEquals(RtmpMessage.CSID_COMMAND, msg.csid)
        assertEquals(RtmpMessage.TYPE_COMMAND_AMF0, msg.messageType)
        assertTrue(msg.payload.isNotEmpty())
    }

    @Test
    fun testCreatePublish() {
        val msg = RtmpCommand.createPublish("stream", streamId = 1)
        assertEquals(RtmpMessage.CSID_COMMAND, msg.csid)
        assertEquals(1, msg.streamId)
        assertTrue(msg.payload.isNotEmpty())
    }
}
