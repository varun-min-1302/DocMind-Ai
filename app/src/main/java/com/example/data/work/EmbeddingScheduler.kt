package com.example.data.work

/**
 * Interface defining the scheduling contract for background embedding indexing.
 */
interface EmbeddingScheduler {
    /**
     * Schedules asynchronous embedding generation for chunks belonging to [documentId].
     */
    fun scheduleDocumentIndexing(documentId: Long)

    /**
     * Schedules asynchronous embedding generation for all pending/stale chunks across all documents.
     */
    fun scheduleAllPendingIndexing()
}
