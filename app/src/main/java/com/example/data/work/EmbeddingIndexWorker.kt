package com.example.data.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.embedding.EmbeddingEngine
import com.example.data.embedding.EmbeddingEngineProvider
import com.example.data.embedding.EmbeddingUtils
import com.example.data.local.database.DocMindDatabase
import com.example.data.local.entity.DocumentChunkEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * WorkManager CoroutineWorker responsible for background, idempotent dense embedding indexing.
 *
 * Receives only small stable identifiers (documentId) through WorkManager input data.
 * Adheres strictly to the idempotency and content-drift detection rules specified in Phase 3D.
 */
class EmbeddingIndexWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val KEY_DOCUMENT_ID = "document_id"
        const val KEY_PROCESSED_COUNT = "processed_count"
        const val KEY_SKIPPED_COUNT = "skipped_count"
        const val KEY_TOTAL_CHUNKS = "total_chunks"
        const val BATCH_SIZE = 20

        /**
         * Sentinel document ID indicating that indexing should process pending chunks across the entire vault.
         * Usage is strictly bounded by [MAX_SENTINEL_SCAN_CHUNKS] to prevent full-database heap exhaustion.
         */
        const val SENTINEL_INDEX_ALL = -1L

        /**
         * Maximum number of chunks to inspect in a single execution when [documentId] is [SENTINEL_INDEX_ALL].
         */
        const val MAX_SENTINEL_SCAN_CHUNKS = 500
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.Default) {
        val documentId = inputData.getLong(KEY_DOCUMENT_ID, SENTINEL_INDEX_ALL)
        val database = DocMindDatabase.getInstance(applicationContext)

        // 1. Initialize or acquire the shared EmbeddingEngine
        val engine: EmbeddingEngine = try {
            EmbeddingEngineProvider.getOrCreate(applicationContext)
        } catch (e: Throwable) {
            // If the model cannot be initialized, retry or fail according to run attempt
            return@withContext if (runAttemptCount < 3) Result.retry() else Result.failure()
        }

        val currentModel = engine.modelName
        val currentVersion = engine.modelVersion

        var processedCount = 0
        var skippedCount = 0

        try {
            // 2. Load the chunks to inspect
            val chunks = if (documentId > 0) {
                database.documentDao().getChunksForDocument(documentId)
            } else {
                // Constrain sentinel full-vault indexing to bounded pending batch to prevent memory spikes
                val pending = database.documentDao().getAllPendingChunks(
                    currentVersion = currentVersion,
                    currentModel = currentModel,
                    limit = MAX_SENTINEL_SCAN_CHUNKS
                )
                if (pending.isNotEmpty()) {
                    pending
                } else {
                    database.documentDao().getAllChunks().take(MAX_SENTINEL_SCAN_CHUNKS)
                }
            }

            if (chunks.isEmpty()) {
                return@withContext Result.success(
                    workDataOf(
                        KEY_PROCESSED_COUNT to 0,
                        KEY_SKIPPED_COUNT to 0,
                        KEY_TOTAL_CHUNKS to 0
                    )
                )
            }

            val totalChunks = chunks.size

            // 3. Process chunks in bounded batches
            val chunksToUpdate = mutableListOf<DocumentChunkEntity>()

            for ((index, chunk) in chunks.withIndex()) {
                // Check cancellation
                if (isStopped) {
                    if (chunksToUpdate.isNotEmpty()) {
                        database.documentDao().updateChunks(chunksToUpdate)
                    }
                    return@withContext Result.retry()
                }

                // 4. Idempotency & Content Drift Check
                val currentHash = EmbeddingUtils.computeSha256(chunk.chunkText)
                val isUpToDate = chunk.embeddingData != null &&
                        chunk.embeddingModel == currentModel &&
                        chunk.embeddingVersion == currentVersion &&
                        chunk.contentHash == currentHash

                if (isUpToDate) {
                    skippedCount++
                    continue
                }

                // 5. Generate embedding
                val embeddingResult = engine.generateEmbedding(chunk.chunkText)
                if (embeddingResult != null) {
                    val updatedChunk = chunk.copy(
                        tokenCount = embeddingResult.tokenCount,
                        embeddingData = embeddingResult.blob,
                        embeddingModel = embeddingResult.modelName,
                        embeddingVersion = embeddingResult.modelVersion,
                        contentHash = embeddingResult.contentHash,
                        updatedAt = System.currentTimeMillis()
                    )
                    chunksToUpdate.add(updatedChunk)
                    processedCount++
                }

                // Commit batch when reaching BATCH_SIZE
                if (chunksToUpdate.size >= BATCH_SIZE) {
                    database.documentDao().updateChunks(chunksToUpdate)
                    chunksToUpdate.clear()
                    setProgress(
                        workDataOf(
                            "current" to index + 1,
                            "total" to totalChunks,
                            KEY_PROCESSED_COUNT to processedCount
                        )
                    )
                }
            }

            // Commit any remaining chunks
            if (chunksToUpdate.isNotEmpty()) {
                database.documentDao().updateChunks(chunksToUpdate)
                chunksToUpdate.clear()
            }

            Result.success(
                workDataOf(
                    KEY_PROCESSED_COUNT to processedCount,
                    KEY_SKIPPED_COUNT to skippedCount,
                    KEY_TOTAL_CHUNKS to totalChunks
                )
            )
        } catch (e: Throwable) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
