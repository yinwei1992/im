package com.xxx.live.muxer

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets

/**
 * AMF0 (Action Message Format) Serializer for RTMP and FLV Script Data.
 */
class AmfEncoder {

    companion object {
        const val TYPE_NUMBER: Byte = 0x00
        const val TYPE_BOOLEAN: Byte = 0x01
        const val TYPE_STRING: Byte = 0x02
        const val TYPE_OBJECT: Byte = 0x03
        const val TYPE_NULL: Byte = 0x05
        const val TYPE_ECMA_ARRAY: Byte = 0x08
        const val TYPE_OBJECT_END: Byte = 0x09
    }

    private val byteStream = ByteArrayOutputStream()
    private val dataStream = DataOutputStream(byteStream)

    fun writeNumber(value: Double): AmfEncoder = apply {
        dataStream.writeByte(TYPE_NUMBER.toInt())
        dataStream.writeDouble(value)
    }

    fun writeBoolean(value: Boolean): AmfEncoder = apply {
        dataStream.writeByte(TYPE_BOOLEAN.toInt())
        dataStream.writeByte(if (value) 1 else 0)
    }

    fun writeString(value: String): AmfEncoder = apply {
        dataStream.writeByte(TYPE_STRING.toInt())
        writeUtf8(value)
    }

    fun writeNull(): AmfEncoder = apply {
        dataStream.writeByte(TYPE_NULL.toInt())
    }

    fun writeObject(map: Map<String, Any?>): AmfEncoder = apply {
        dataStream.writeByte(TYPE_OBJECT.toInt())
        for ((key, value) in map) {
            writeUtf8(key)
            writeValue(value)
        }
        // Object end marker: 0x00 0x00 0x09
        dataStream.writeShort(0)
        dataStream.writeByte(TYPE_OBJECT_END.toInt())
    }

    fun writeEcmaArray(map: Map<String, Any?>): AmfEncoder = apply {
        dataStream.writeByte(TYPE_ECMA_ARRAY.toInt())
        dataStream.writeInt(map.size)
        for ((key, value) in map) {
            writeUtf8(key)
            writeValue(value)
        }
        // Object end marker: 0x00 0x00 0x09
        dataStream.writeShort(0)
        dataStream.writeByte(TYPE_OBJECT_END.toInt())
    }

    private fun writeUtf8(str: String) {
        val bytes = str.toByteArray(StandardCharsets.UTF_8)
        dataStream.writeShort(bytes.size)
        dataStream.write(bytes)
    }

    private fun writeValue(value: Any?) {
        when (value) {
            null -> writeNull()
            is Number -> writeNumber(value.toDouble())
            is Boolean -> writeBoolean(value)
            is String -> writeString(value)
            is Map<*, *> -> {
                @Suppress("UNCHECKED_CAST")
                writeObject(value as Map<String, Any?>)
            }
            else -> writeString(value.toString())
        }
    }

    fun toByteArray(): ByteArray {
        dataStream.flush()
        return byteStream.toByteArray()
    }

    fun reset() {
        byteStream.reset()
    }
}
