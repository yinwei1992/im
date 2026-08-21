package com.xxx.live.rtmp

import com.xxx.live.muxer.AmfEncoder

/**
 * Factory for creating standard RTMP Command & Control Messages.
 */
object RtmpCommand {

    /**
     * Creates SetChunkSize control message (Type 1, CSID 2)
     */
    fun createSetChunkSize(chunkSize: Int): RtmpMessage {
        val payload = ByteArray(4)
        payload[0] = ((chunkSize shr 24) and 0x7F).toByte()
        payload[1] = ((chunkSize shr 16) and 0xFF).toByte()
        payload[2] = ((chunkSize shr 8) and 0xFF).toByte()
        payload[3] = (chunkSize and 0xFF).toByte()

        return RtmpMessage(
            csid = RtmpMessage.CSID_PROTOCOL_CONTROL,
            messageType = RtmpMessage.TYPE_SET_CHUNK_SIZE,
            timestamp = 0L,
            streamId = 0,
            payload = payload
        )
    }

    /**
     * Creates RTMP 'connect' command (Transaction ID = 1)
     */
    fun createConnect(app: String, tcUrl: String): RtmpMessage {
        val commandObj = mapOf(
            "app" to app,
            "flashVer" to "FMLE/3.0 (compatible; LiveLab SDK)",
            "swfUrl" to "",
            "tcUrl" to tcUrl,
            "fpad" to false,
            "capabilities" to 15.0,
            "audioCodecs" to 3191.0,
            "videoCodecs" to 252.0,
            "videoFunction" to 1.0
        )

        val amf = AmfEncoder()
            .writeString("connect")
            .writeNumber(1.0) // Transaction ID 1
            .writeObject(commandObj)

        return RtmpMessage(
            csid = RtmpMessage.CSID_COMMAND,
            messageType = RtmpMessage.TYPE_COMMAND_AMF0,
            timestamp = 0L,
            streamId = 0,
            payload = amf.toByteArray()
        )
    }

    /**
     * Creates 'releaseStream' command
     */
    fun createReleaseStream(streamName: String, transactionId: Double = 2.0): RtmpMessage {
        val amf = AmfEncoder()
            .writeString("releaseStream")
            .writeNumber(transactionId)
            .writeNull()
            .writeString(streamName)

        return RtmpMessage(
            csid = RtmpMessage.CSID_COMMAND,
            messageType = RtmpMessage.TYPE_COMMAND_AMF0,
            timestamp = 0L,
            streamId = 0,
            payload = amf.toByteArray()
        )
    }

    /**
     * Creates 'FCPublish' command
     */
    fun createFCPublish(streamName: String, transactionId: Double = 3.0): RtmpMessage {
        val amf = AmfEncoder()
            .writeString("FCPublish")
            .writeNumber(transactionId)
            .writeNull()
            .writeString(streamName)

        return RtmpMessage(
            csid = RtmpMessage.CSID_COMMAND,
            messageType = RtmpMessage.TYPE_COMMAND_AMF0,
            timestamp = 0L,
            streamId = 0,
            payload = amf.toByteArray()
        )
    }

    /**
     * Creates 'createStream' command (Transaction ID = 4)
     */
    fun createCreateStream(transactionId: Double = 4.0): RtmpMessage {
        val amf = AmfEncoder()
            .writeString("createStream")
            .writeNumber(transactionId)
            .writeNull()

        return RtmpMessage(
            csid = RtmpMessage.CSID_COMMAND,
            messageType = RtmpMessage.TYPE_COMMAND_AMF0,
            timestamp = 0L,
            streamId = 0,
            payload = amf.toByteArray()
        )
    }

    /**
     * Creates 'publish' command (Stream ID = 1)
     */
    fun createPublish(streamName: String, streamId: Int = 1, transactionId: Double = 5.0): RtmpMessage {
        val amf = AmfEncoder()
            .writeString("publish")
            .writeNumber(transactionId)
            .writeNull()
            .writeString(streamName)
            .writeString("live")

        return RtmpMessage(
            csid = RtmpMessage.CSID_COMMAND,
            messageType = RtmpMessage.TYPE_COMMAND_AMF0,
            timestamp = 0L,
            streamId = streamId,
            payload = amf.toByteArray()
        )
    }

    /**
     * Creates 'FCUnpublish' command
     */
    fun createFCUnpublish(streamName: String, transactionId: Double = 6.0): RtmpMessage {
        val amf = AmfEncoder()
            .writeString("FCUnpublish")
            .writeNumber(transactionId)
            .writeNull()
            .writeString(streamName)

        return RtmpMessage(
            csid = RtmpMessage.CSID_COMMAND,
            messageType = RtmpMessage.TYPE_COMMAND_AMF0,
            timestamp = 0L,
            streamId = 0,
            payload = amf.toByteArray()
        )
    }

    /**
     * Creates 'deleteStream' command
     */
    fun createDeleteStream(streamId: Int = 1, transactionId: Double = 7.0): RtmpMessage {
        val amf = AmfEncoder()
            .writeString("deleteStream")
            .writeNumber(transactionId)
            .writeNull()
            .writeNumber(streamId.toDouble())

        return RtmpMessage(
            csid = RtmpMessage.CSID_COMMAND,
            messageType = RtmpMessage.TYPE_COMMAND_AMF0,
            timestamp = 0L,
            streamId = streamId,
            payload = amf.toByteArray()
        )
    }
}
