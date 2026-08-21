package com.xxx.live.rtmp

/**
 * RTMP Message definition.
 */
data class RtmpMessage(
    val csid: Int,
    val messageType: Int,
    val timestamp: Long,
    val streamId: Int,
    val payload: ByteArray
) {
    companion object {
        const val TYPE_SET_CHUNK_SIZE = 1
        const val TYPE_ABORT = 2
        const val TYPE_ACK = 3
        const val TYPE_USER_CONTROL = 4
        const val TYPE_WINDOW_ACK_SIZE = 5
        const val TYPE_SET_PEER_BANDWIDTH = 6
        const val TYPE_AUDIO = 8
        const val TYPE_VIDEO = 9
        const val TYPE_DATA_AMF0 = 18
        const val TYPE_COMMAND_AMF0 = 20

        const val CSID_PROTOCOL_CONTROL = 2
        const val CSID_COMMAND = 3
        const val CSID_AUDIO = 4
        const val CSID_VIDEO = 5
        const val CSID_DATA = 6
    }

    val isAudio: Boolean get() = messageType == TYPE_AUDIO
    val isVideo: Boolean get() = messageType == TYPE_VIDEO
    val isVideoKeyframe: Boolean get() = messageType == TYPE_VIDEO && payload.isNotEmpty() && ((payload[0].toInt() and 0xF0) ushr 4) == 1
    val isSequenceHeader: Boolean get() = (messageType == TYPE_VIDEO || messageType == TYPE_AUDIO) && payload.size >= 2 && payload[1].toInt() == 0
}
