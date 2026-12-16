package io.chronoscore.party

import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Turns link messages into frames and back: JSON, compressed (zlib, which browsers unpack with
 * DecompressionStream("deflate")) once it is worth it.
 */
object LinkCodec {
    /** Smaller messages go as they are: compressing them saves no packet. */
    private const val DEFLATE_FROM = 200

    fun frames(message: HostMessage, frameSize: Int): List<ByteArray> {
        val json = PartyJson.encodeToString(HostMessage.serializer(), message).encodeToByteArray()
        if (json.size >= DEFLATE_FROM) {
            val packed = deflate(json)
            if (packed.size < json.size) return Frames.split(packed, frameSize, deflated = true)
        }
        return Frames.split(json, frameSize)
    }

    /** A guest's message from its reassembled bytes; null when it doesn't read as one. */
    fun guestMessage(bytes: ByteArray, deflated: Boolean): GuestMessage? {
        val json = if (deflated) inflate(bytes) ?: return null else bytes
        return runCatching { PartyJson.decodeFromString(GuestMessage.serializer(), json.decodeToString()) }.getOrNull()
    }

    /** A host message, as the guest page reads it (tests). */
    fun hostMessage(bytes: ByteArray, deflated: Boolean): HostMessage? {
        val json = if (deflated) inflate(bytes) ?: return null else bytes
        return runCatching { PartyJson.decodeFromString(HostMessage.serializer(), json.decodeToString()) }.getOrNull()
    }

    fun deflate(bytes: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        try {
            deflater.setInput(bytes)
            deflater.finish()
            val out = ByteArrayOutputStream(bytes.size / 2 + 16)
            val buffer = ByteArray(1024)
            while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    /** Inflates [bytes], or null when they're broken or would grow past [Frames.MAX_MESSAGE]. */
    fun inflate(bytes: ByteArray): ByteArray? {
        val inflater = Inflater()
        try {
            inflater.setInput(bytes)
            val out = ByteArrayOutputStream(bytes.size * 4)
            val buffer = ByteArray(1024)
            while (!inflater.finished()) {
                val n = inflater.inflate(buffer)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) return null
                out.write(buffer, 0, n)
                if (out.size() > Frames.MAX_MESSAGE) return null
            }
            return out.toByteArray()
        } catch (_: DataFormatException) {
            return null
        } finally {
            inflater.end()
        }
    }
}
