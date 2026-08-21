package com.xxx.live.muxer

import org.junit.Assert.*
import org.junit.Test

class FlvTagTest {

    @Test
    fun testFlvTagHeaderSerialization() {
        val payload = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val tag = FlvTag(
            tagType = FlvTag.TAG_TYPE_VIDEO,
            timestamp = 1000L,
            data = payload,
            streamId = 0
        )

        val bytes = tag.toBytes()
        // Total = 11 bytes header + 4 bytes payload = 15 bytes
        assertEquals(15, bytes.size)
        // Tag Type
        assertEquals(FlvTag.TAG_TYPE_VIDEO.toByte(), bytes[0])
        // Data Size (3 bytes): 4 -> 0x00, 0x00, 0x04
        assertEquals(0, bytes[1].toInt())
        assertEquals(0, bytes[2].toInt())
        assertEquals(4, bytes[3].toInt())
    }
}
