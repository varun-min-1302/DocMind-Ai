package com.example.data.embedding

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Local ONNX embedding engine executing all-MiniLM-L6-v2 INT8 ONNX model.
 *
 * Implements the exact pipeline:
 * WordPiece tokens -> input_ids, attention_mask, token_type_ids
 * -> ONNX forward pass
 * -> Attention-mask weighted mean pooling over non-padding tokens
 * -> L2 normalization to 384-dimensional unit vector
 * -> 1,536-byte Float32 BLOB
 */
class OnnxEmbeddingEngine(
    val tokenizer: WordPieceTokenizer,
    private val sessionProvider: () -> OrtSession,
    override val modelName: String = EmbeddingUtils.DEFAULT_MODEL_NAME,
    override val modelVersion: Int = EmbeddingUtils.CURRENT_EMBEDDING_VERSION
) : EmbeddingEngine {

    override val dimension: Int = EmbeddingUtils.EMBEDDING_DIMENSION

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession by lazy { sessionProvider() }
    private val mutex = Mutex()
    private var isClosed = false

    companion object {
        private const val MODEL_ASSET_DIR = "models/all-MiniLM-L6-v2"
        private const val MODEL_FILE_NAME = "model_qint8_arm64.onnx"
        private const val VOCAB_FILE_NAME = "vocab.txt"

        /**
         * Factory method to initialize from Android Context assets.
         */
        fun fromAssets(context: Context): OnnxEmbeddingEngine {
            val vocabStream = context.assets.open("$MODEL_ASSET_DIR/$VOCAB_FILE_NAME")
            val tokenizer = WordPieceTokenizer.fromInputStream(vocabStream)

            // Cache or copy model file to internal files directory for mmap performance
            val modelFile = File(context.filesDir, "$MODEL_ASSET_DIR/$MODEL_FILE_NAME")
            if (!modelFile.exists() || modelFile.length() != 23026053L) {
                modelFile.parentFile?.mkdirs()
                context.assets.open("$MODEL_ASSET_DIR/$MODEL_FILE_NAME").use { input ->
                    modelFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }

            val sessionProvider = {
                val env = OrtEnvironment.getEnvironment()
                val sessionOptions = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(2)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }
                env.createSession(modelFile.absolutePath, sessionOptions)
            }

            return OnnxEmbeddingEngine(
                tokenizer = tokenizer,
                sessionProvider = sessionProvider
            )
        }

        /**
         * Factory method to initialize directly from Files (for JVM tests).
         */
        fun fromFiles(modelFile: File, vocabFile: File): OnnxEmbeddingEngine {
            val tokenizer = vocabFile.inputStream().use {
                WordPieceTokenizer.fromInputStream(it)
            }

            val sessionProvider = {
                val env = OrtEnvironment.getEnvironment()
                val sessionOptions = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(2)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }
                env.createSession(modelFile.absolutePath, sessionOptions)
            }

            return OnnxEmbeddingEngine(
                tokenizer = tokenizer,
                sessionProvider = sessionProvider
            )
        }

        /**
         * Factory method to initialize directly from InputStreams.
         */
        fun fromStreams(modelStream: InputStream, vocabStream: InputStream): OnnxEmbeddingEngine {
            val tokenizer = WordPieceTokenizer.fromInputStream(vocabStream)
            val modelBytes = modelStream.use { it.readBytes() }

            val sessionProvider = {
                val env = OrtEnvironment.getEnvironment()
                val sessionOptions = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(2)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }
                env.createSession(modelBytes, sessionOptions)
            }

            return OnnxEmbeddingEngine(
                tokenizer = tokenizer,
                sessionProvider = sessionProvider
            )
        }
    }

    override suspend fun generateEmbedding(text: String): EmbeddingResult? = withContext(Dispatchers.Default) {
        if (text.isBlank()) return@withContext null

        mutex.withLock {
            if (isClosed) return@withContext null

            // 1. WordPiece tokenization
            val encoded = tokenizer.encode(text)
            val seqLen = encoded.tokens.size
            if (seqLen == 0) return@withContext null

            // 2. Prepare 2D input tensors [1, seqLen]
            val inputIds2D = arrayOf(encoded.inputIds)
            val attentionMask2D = arrayOf(encoded.attentionMask)
            val tokenTypeIds2D = arrayOf(encoded.tokenTypeIds)

            val inputIdsTensor = OnnxTensor.createTensor(env, inputIds2D)
            val attentionMaskTensor = OnnxTensor.createTensor(env, attentionMask2D)
            val tokenTypeIdsTensor = OnnxTensor.createTensor(env, tokenTypeIds2D)

            try {
                val inputs = mapOf(
                    "input_ids" to inputIdsTensor,
                    "attention_mask" to attentionMaskTensor,
                    "token_type_ids" to tokenTypeIdsTensor
                )

                // 3. ONNX Forward pass
                session.run(inputs).use { outputResult ->
                    val lastHiddenStateTensor = outputResult.get(0) as OnnxTensor
                    @Suppress("UNCHECKED_CAST")
                    val hiddenState3D = lastHiddenStateTensor.value as Array<Array<FloatArray>>
                    val tokenEmbeddings = hiddenState3D[0] // shape: [seqLen, 384]

                    // 4. Attention-mask weighted mean pooling over non-padding tokens
                    val pooled = FloatArray(dimension)
                    var validMaskSum = 0f

                    for (i in 0 until seqLen) {
                        val maskWeight = encoded.attentionMask[i].toFloat()
                        validMaskSum += maskWeight
                        val tokenVector = tokenEmbeddings[i]
                        for (d in 0 until dimension) {
                            pooled[d] += tokenVector[d] * maskWeight
                        }
                    }

                    val denominator = max(validMaskSum, 1e-9f)
                    for (d in 0 until dimension) {
                        pooled[d] /= denominator
                    }

                    // 5. L2 Normalization to unit vector (||v||_2 = 1.0)
                    var normSum = 0f
                    for (d in 0 until dimension) {
                        normSum += pooled[d] * pooled[d]
                    }
                    val l2Norm = max(sqrt(normSum), 1e-12f)
                    for (d in 0 until dimension) {
                        pooled[d] /= l2Norm
                    }

                    // 6. Serialize to 1,536-byte Float32 BLOB
                    val blob = EmbeddingUtils.vectorToBlob(pooled)
                    val contentHash = EmbeddingUtils.computeSha256(text)

                    EmbeddingResult(
                        vector = pooled,
                        blob = blob,
                        tokenCount = encoded.tokenCount,
                        modelName = modelName,
                        modelVersion = modelVersion,
                        contentHash = contentHash
                    )
                }
            } finally {
                inputIdsTensor.close()
                attentionMaskTensor.close()
                tokenTypeIdsTensor.close()
            }
        }
    }

    override fun close() {
        if (!isClosed) {
            isClosed = true
            session.close()
        }
    }
}
