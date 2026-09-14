package com.example.data.embedding

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * Result of embedding inference for a chunk or query string.
 */
data class EmbeddingResult(
    val vector: FloatArray,
    val blob: ByteArray,
    val tokenCount: Int,
    val modelName: String,
    val modelVersion: Int,
    val contentHash: String
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as EmbeddingResult
        if (!vector.contentEquals(other.vector)) return false
        if (!blob.contentEquals(other.blob)) return false
        if (tokenCount != other.tokenCount) return false
        if (modelName != other.modelName) return false
        if (modelVersion != other.modelVersion) return false
        if (contentHash != other.contentHash) return false

        return true
    }

    override fun hashCode(): Int {
        var result = vector.contentHashCode()
        result = 31 * result + blob.contentHashCode()
        result = 31 * result + tokenCount
        result = 31 * result + modelName.hashCode()
        result = 31 * result + modelVersion
        result = 31 * result + contentHash.hashCode()
        return result
    }
}

/**
 * Common contract for embedding generation in DocMind AI.
 */
interface EmbeddingEngine : AutoCloseable {
    val modelName: String
    val modelVersion: Int
    val dimension: Int

    suspend fun generateEmbedding(text: String): EmbeddingResult?
}

object EmbeddingUtils {
    const val DEFAULT_MODEL_NAME = "all-MiniLM-L6-v2-qint8-arm64"
    const val CURRENT_EMBEDDING_VERSION = 1
    const val EMBEDDING_DIMENSION = 384
    const val BLOB_BYTE_SIZE = EMBEDDING_DIMENSION * 4 // 1,536 bytes

    /**
     * Serializes FloatArray to little-endian IEEE 754 ByteArray (1,536 bytes).
     */
    fun vectorToBlob(vector: FloatArray): ByteArray {
        require(vector.size == EMBEDDING_DIMENSION) {
            "Expected vector of size $EMBEDDING_DIMENSION, got ${vector.size}"
        }
        val buffer = ByteBuffer.allocate(vector.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        buffer.asFloatBuffer().put(vector)
        return buffer.array()
    }

    /**
     * Deserializes little-endian IEEE 754 ByteArray (1,536 bytes) to FloatArray (384 floats).
     */
    fun blobToVector(blob: ByteArray): FloatArray {
        require(blob.size == BLOB_BYTE_SIZE) {
            "Expected blob of size $BLOB_BYTE_SIZE bytes, got ${blob.size}"
        }
        val floatBuffer = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        val vector = FloatArray(floatBuffer.remaining())
        floatBuffer.get(vector)
        return vector
    }

    /**
     * Computes dot product between two L2-normalized unit vectors.
     * For unit vectors, dot product is mathematically equivalent to cosine similarity.
     */
    fun cosineSimilarity(v1: FloatArray, v2: FloatArray): Float {
        require(v1.size == v2.size) { "Vector dimensions must match: ${v1.size} vs ${v2.size}" }
        var dot = 0.0f
        for (i in v1.indices) {
            dot += v1[i] * v2[i]
        }
        return dot
    }

    /**
     * Computes SHA-256 hex string of input text for chunk content drift detection.
     */
    fun computeSha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(text.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }
}
