package com.example.data.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/**
 * Production implementation of [EmbeddingScheduler] using AndroidX WorkManager.
 */
class WorkManagerEmbeddingScheduler(
    private val context: Context
) : EmbeddingScheduler {

    override fun scheduleDocumentIndexing(documentId: Long) {
        val constraints = Constraints.Builder()
            .setRequiresStorageNotLow(true)
            .build()

        val request = OneTimeWorkRequestBuilder<EmbeddingIndexWorker>()
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to documentId))
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                WorkRequest.MIN_BACKOFF_MILLIS,
                TimeUnit.MILLISECONDS
            )
            .addTag("embedding_indexing")
            .addTag("doc_$documentId")
            .build()

        // ExistingWorkPolicy.REPLACE is intentional: EmbeddingIndexWorker operates idempotently
        // and commits in bounded batches of 20 chunks. If document chunks are re-ingested or updated,
        // replacing previous work safely cancels the running worker, commits in-flight batches,
        // and seamlessly continues from the first unindexed chunk without leaving duplicates or orphaned state.
        WorkManager.getInstance(context).enqueueUniqueWork(
            "index_document_$documentId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    override fun scheduleAllPendingIndexing() {
        val constraints = Constraints.Builder()
            .setRequiresStorageNotLow(true)
            .build()

        val request = OneTimeWorkRequestBuilder<EmbeddingIndexWorker>()
            .setInputData(workDataOf(EmbeddingIndexWorker.KEY_DOCUMENT_ID to EmbeddingIndexWorker.SENTINEL_INDEX_ALL))
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                WorkRequest.MIN_BACKOFF_MILLIS,
                TimeUnit.MILLISECONDS
            )
            .addTag("embedding_indexing")
            .addTag("index_all")
            .build()

        // ExistingWorkPolicy.KEEP prevents queuing redundant full-vault scans when one is already running
        WorkManager.getInstance(context).enqueueUniqueWork(
            "index_all_pending",
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}
