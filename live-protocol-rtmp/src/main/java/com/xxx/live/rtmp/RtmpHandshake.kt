package com.xxx.live.rtmp

import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom

/**
 * Standard Simple RTMP Handshake implementation.
 * C0 + C1 -> S0 + S1 -> C2 -> S2
 */
class RtmpHandshake {

    companion object {
        const val HANDSHAKE_SIZE = 1536
        const val RTMP_VERSION: Byte = 3
    }

    private val random = SecureRandom()

    fun perform(input: InputStream, output: OutputStream) {
        // 1. Send C0 + C1
        val c0c1 = ByteArray(1 + HANDSHAKE_SIZE)
        c0c1[0] = RTMP_VERSION

        // C1 Timestamp (4 bytes)
        val uptime = (System.currentTimeMillis() / 1000).toInt()
        c0c1[1] = ((uptime shr 24) and 0xFF).toByte()
        c0c1[2] = ((uptime shr 16) and 0xFF).toByte()
        c0c1[3] = ((uptime shr 8) and 0xFF).toByte()
        c0c1[4] = (uptime and 0xFF).toByte()

        // C1 Zero (4 bytes)
        c0c1[5] = 0
        c0c1[6] = 0
        c0c1[7] = 0
        c0c1[8] = 0

        // C1 Random bytes (1528 bytes)
        val randomBytes = ByteArray(HANDSHAKE_SIZE - 8)
        random.nextBytes(randomBytes)
        System.arraycopy(randomBytes, 0, c0c1, 9, randomBytes.size)

        output.write(c0c1)
        output.flush()

        // 2. Read S0 + S1
        val s0s1 = ByteArray(1 + HANDSHAKE_SIZE)
        readFully(input, s0s1)

        val s0Version = s0s1[0]
        if (s0Version != RTMP_VERSION) {
            throw IllegalStateException("Invalid RTMP version received from server: $s0Version")
        }

        // 3. Send C2 (Copy of S1 with client timestamp)
        val c2 = ByteArray(HANDSHAKE_SIZE)
        System.arraycopy(s0s1, 1, c2, 0, HANDSHAKE_SIZE)
        output.write(c2)
        output.flush()

        // 4. Read S2
        val s2 = ByteArray(HANDSHAKE_SIZE)
        readFully(input, s2)
    }

    private fun readFully(input: InputStream, buffer: ByteArray) {
        var totalRead = 0
        while (totalRead < buffer.size) {
            val read = input.read(buffer, totalRead, buffer.size - totalRead)
            if (read == -1) {
                throw IllegalStateException("Connection closed unexpectedly during RTMP handshake")
            }
            totalRead += read
        }
    }
}
