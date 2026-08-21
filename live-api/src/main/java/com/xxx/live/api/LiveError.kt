package com.xxx.live.api

/**
 * Standard error representation for the Live SDK.
 */
sealed class LiveError(
    val code: Int,
    override val message: String,
    override val cause: Throwable? = null
) : Exception(message, cause) {

    class PermissionDeniedError(message: String = "Required permissions (Camera/Audio) were denied") :
        LiveError(1001, message)

    class CameraOpenError(message: String = "Failed to open camera device", cause: Throwable? = null) :
        LiveError(1002, message, cause)

    class AudioRecordError(message: String = "Failed to initialize or read from AudioRecord", cause: Throwable? = null) :
        LiveError(1003, message, cause)

    class VideoCodecError(message: String = "MediaCodec video encoder initialization or encoding failure", cause: Throwable? = null) :
        LiveError(2001, message, cause)

    class AudioCodecError(message: String = "MediaCodec audio encoder initialization or encoding failure", cause: Throwable? = null) :
        LiveError(2002, message, cause)

    class MuxerError(message: String = "FLV/Tag packaging failed", cause: Throwable? = null) :
        LiveError(3001, message, cause)

    class RtmpConnectError(message: String = "Failed to connect to RTMP server", cause: Throwable? = null) :
        LiveError(4001, message, cause)

    class RtmpHandshakeError(message: String = "RTMP handshake failed (C0-C2 / S0-S2)", cause: Throwable? = null) :
        LiveError(4002, message, cause)

    class RtmpPublishError(message: String = "RTMP stream publish rejected or stream creation failed", cause: Throwable? = null) :
        LiveError(4003, message, cause)

    class NetworkDisconnectedError(message: String = "Network connection lost during streaming", cause: Throwable? = null) :
        LiveError(5001, message, cause)

    class UnknownError(message: String = "An unknown error occurred", cause: Throwable? = null) :
        LiveError(9999, message, cause)
}
