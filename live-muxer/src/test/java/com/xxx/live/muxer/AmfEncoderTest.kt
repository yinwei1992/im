package com.xxx.live.muxer

import org.junit.Assert.*
import org.junit.Test

class AmfEncoderTest {

    @Test
    fun testWriteNumber() {
        val encoder = AmfEncoder()
        encoder.writeNumber(42.0)
        val bytes = encoder.toByteArray()

        assertEquals(9, bytes.size) // 1 byte type (0x00) + 8 bytes double
        assertEquals(AmfEncoder.TYPE_NUMBER, bytes[0])
    }

    @Test
    fun testWriteString() {
        val encoder = AmfEncoder()
        encoder.writeString("test")
        val bytes = encoder.toByteArray()

        // 1 byte type (0x02) + 2 bytes length (4) + 4 bytes UTF-8 string = 7 bytes
        assertEquals(7, bytes.size)
        assertEquals(AmfEncoder.TYPE_STRING, bytes[0])
        assertEquals(0, bytes[1].toInt())
        assertEquals(4, bytes[2].toInt())
        assertEquals('t'.code.toByte(), bytes[3])
    }

    @Test
    fun testWriteBoolean() {
        val encoder = AmfEncoder()
        encoder.writeBoolean(true)
        val bytes = encoder.toByteArray()

        assertEquals(2, bytes.size)
        assertEquals(AmfEncoder.TYPE_BOOLEAN, bytes[0])
        assertEquals(1, bytes[1].toInt())
    }

    @Test
    fun testWriteObject() {
        val encoder = AmfEncoder()
        val map = mapOf("width" to 1920.0, "enable" to true)
        encoder.writeObject(map)
        val bytes = encoder.toByteArray()

        assertTrue(bytes.isNotEmpty())
        assertEquals(AmfEncoder.TYPE_OBJECT, bytes[0])
        // Must end with object end marker 0x00 0x00 0x09
        assertEquals(0, bytes[bytes.size - 3].toInt())
        assertEquals(0, bytes[bytes.size - 2].toInt())
        assertEquals(AmfEncoder.TYPE_OBJECT_END, bytes[bytes.size - 1])
    }
}
