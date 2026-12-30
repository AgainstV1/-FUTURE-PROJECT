package com.example.data.localai

import java.io.BufferedInputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * What we can learn about a GGUF file from its metadata header alone.
 *
 * `expertCount > 1` means the file is a mixture-of-experts (MoE) model: it holds
 * `expertCount` expert weight sets per MoE layer and routes each token through only
 * `expertsUsedPerToken` of them. That is the property Kelvin relies on for low-RAM
 * devices: the experts stay in the GGUF on disk, and llama.cpp mmaps the file, so
 * only the pages of the experts a token actually routes to are pulled into RAM.
 */
data class GgufInfo(
    val version: Int,
    val architecture: String,
    val modelName: String,
    val expertCount: Int,
    val expertsUsedPerToken: Int,
    val blockCount: Int,
    val embeddingLength: Int,
    val contextLength: Int,
    val fileType: Int,
    val tensorCount: Long
) {
    val isMixtureOfExperts: Boolean get() = expertCount > 1
}

/**
 * Reads the metadata key/value block at the front of a GGUF file (the container
 * format llama.cpp uses). Only the header is read — tensor data is never touched.
 *
 * Spec: https://github.com/ggml-org/ggml/blob/master/docs/gguf.md
 */
object GgufHeaderReader {
    private const val MAGIC = "GGUF"
    private const val MAX_STRING_BYTES = 4 * 1024 * 1024
    private const val MAX_KV_COUNT = 1_000_000L

    fun read(path: String): GgufInfo? {
        val file = File(path)
        if (!file.isFile || file.length() < 24L) return null
        return runCatching {
            BufferedInputStream(FileInputStream(file), 64 * 1024).use { input -> parse(input) }
        }.getOrNull()
    }

    fun parse(input: InputStream): GgufInfo? {
        val magic = ByteArray(4)
        if (!readFully(input, magic)) return null
        if (String(magic, Charsets.US_ASCII) != MAGIC) return null

        val version = readUInt32(input)
        if (version < 2 || version > 3) return null

        val tensorCount = readUInt64(input)
        val kvCount = readUInt64(input)
        if (kvCount < 0 || kvCount > MAX_KV_COUNT) return null

        val scalars = HashMap<String, Any>()
        var index = 0L
        while (index < kvCount) {
            val key = readString(input) ?: return null
            val type = readUInt32(input)
            val value = readValue(input, type)
            if (value != null) scalars[key] = value
            index++
        }

        val architecture = scalars["general.architecture"] as? String ?: ""
        val modelName = scalars["general.name"] as? String ?: ""

        fun intOf(key: String): Int = (scalars[key] as? Number)?.toInt() ?: 0

        return GgufInfo(
            version = version,
            architecture = architecture,
            modelName = modelName,
            expertCount = intOf("$architecture.expert_count"),
            expertsUsedPerToken = intOf("$architecture.expert_used_count"),
            blockCount = intOf("$architecture.block_count"),
            embeddingLength = intOf("$architecture.embedding_length"),
            contextLength = intOf("$architecture.context_length"),
            fileType = intOf("general.file_type"),
            tensorCount = tensorCount
        )
    }

    /** GGUF value type ids (gguf.md). Arrays are skipped; their payload is never needed here. */
    private fun readValue(input: InputStream, type: Int): Any? = when (type) {
        0 -> readByteOrThrow(input).toLong() // UINT8
        1 -> readByteOrThrow(input).toLong() // INT8
        2 -> readUInt16(input) // UINT16
        3 -> readUInt16(input) // INT16
        4 -> readUInt32(input).toLong() // UINT32
        5 -> readUInt32(input).toLong() // INT32
        6 -> java.lang.Float.intBitsToFloat(readUInt32(input)).toDouble() // FLOAT32
        7 -> readByteOrThrow(input) != 0 // BOOL
        8 -> readString(input) // STRING
        9 -> {
            skipArray(input)
            null
        }
        10 -> readUInt64(input) // UINT64
        11 -> readUInt64(input) // INT64
        12 -> java.lang.Double.longBitsToDouble(readUInt64(input)) // FLOAT64
        else -> throw IllegalStateException("Unknown GGUF value type $type")
    }

    private fun skipArray(input: InputStream) {
        val elementType = readUInt32(input)
        val count = readUInt64(input)
        if (count < 0) throw IllegalStateException("Negative GGUF array length")

        val fixedSize = when (elementType) {
            0, 1, 7 -> 1
            2, 3 -> 2
            4, 5, 6 -> 4
            10, 11, 12 -> 8
            else -> 0
        }
        if (fixedSize > 0) {
            skipFully(input, count * fixedSize)
            return
        }
        if (elementType == 8) {
            var i = 0L
            while (i < count) {
                val length = readUInt64(input)
                skipFully(input, length)
                i++
            }
            return
        }
        var i = 0L
        while (i < count) {
            skipArray(input)
            i++
        }
    }

    private fun readString(input: InputStream): String? {
        val length = readUInt64(input)
        if (length < 0 || length > MAX_STRING_BYTES) throw IllegalStateException("Unreasonable GGUF string length $length")
        val bytes = ByteArray(length.toInt())
        if (!readFully(input, bytes)) throw EOFException("Truncated GGUF string")
        return String(bytes, Charsets.UTF_8)
    }

    private fun readUInt16(input: InputStream): Long {
        val b = ByteArray(2)
        if (!readFully(input, b)) throw EOFException("Truncated GGUF header")
        return (b[0].toLong() and 0xFF) or ((b[1].toLong() and 0xFF) shl 8)
    }

    private fun readUInt32(input: InputStream): Int {
        val b = ByteArray(4)
        if (!readFully(input, b)) throw EOFException("Truncated GGUF header")
        return (b[0].toInt() and 0xFF) or
            ((b[1].toInt() and 0xFF) shl 8) or
            ((b[2].toInt() and 0xFF) shl 16) or
            ((b[3].toInt() and 0xFF) shl 24)
    }

    private fun readUInt64(input: InputStream): Long {
        val b = ByteArray(8)
        if (!readFully(input, b)) throw EOFException("Truncated GGUF header")
        var value = 0L
        for (i in 0 until 8) {
            value = value or ((b[i].toLong() and 0xFF) shl (8 * i))
        }
        return value
    }

    private fun readByteOrThrow(input: InputStream): Int {
        val b = input.read()
        if (b < 0) throw EOFException("Truncated GGUF header")
        return b
    }

    private fun readFully(input: InputStream, target: ByteArray): Boolean {
        var offset = 0
        while (offset < target.size) {
            val read = input.read(target, offset, target.size - offset)
            if (read < 0) return false
            offset += read
        }
        return true
    }

    private fun skipFully(input: InputStream, count: Long) {
        var remaining = count
        val scratch = ByteArray(8 * 1024)
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
                continue
            }
            val read = input.read(scratch, 0, minOf(remaining, scratch.size.toLong()).toInt())
            if (read < 0) throw EOFException("Unexpected end of GGUF header")
            remaining -= read
        }
    }
}
