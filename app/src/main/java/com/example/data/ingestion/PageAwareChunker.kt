package com.example.data.ingestion

import com.example.data.local.entity.DocumentChunkEntity

data class PageText(
    val pageNumber: Int,
    val text: String
)

object PageAwareChunker {
    private const val TARGET_WORDS = 180
    private const val OVERLAP_WORDS = 30
    private const val MIN_WORDS = 12

    fun chunk(
        documentId: Long,
        pageTexts: List<PageText>,
        targetWords: Int = TARGET_WORDS,
        overlapWords: Int = OVERLAP_WORDS
    ): List<DocumentChunkEntity> {
        require(targetWords > 0) { "targetWords must be positive." }
        require(overlapWords >= 0) { "overlapWords cannot be negative." }
        require(overlapWords < targetWords) { "overlapWords must be smaller than targetWords." }

        val chunks = mutableListOf<DocumentChunkEntity>()
        var chunkIndex = 0

        pageTexts
            .sortedBy { it.pageNumber }
            .forEach { page ->
                val words = page.text
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .split(" ")
                    .filter { it.isNotBlank() }

                if (words.isEmpty()) return@forEach
                if (words.size <= targetWords) {
                    chunks.add(
                        DocumentChunkEntity(
                            documentId = documentId,
                            pageNumber = page.pageNumber,
                            chunkIndex = chunkIndex++,
                            chunkText = words.joinToString(" "),
                            embeddingJson = ""
                        )
                    )
                    return@forEach
                }

                var startWord = 0
                while (startWord < words.size) {
                    var endWord = (startWord + targetWords).coerceAtMost(words.size)
                    if (words.size - endWord in 1 until MIN_WORDS) {
                        endWord = words.size
                    }

                    chunks.add(
                        DocumentChunkEntity(
                            documentId = documentId,
                            pageNumber = page.pageNumber,
                            chunkIndex = chunkIndex++,
                            chunkText = words.subList(startWord, endWord).joinToString(" "),
                            embeddingJson = ""
                        )
                    )

                    if (endWord == words.size) break
                    startWord = (endWord - overlapWords).coerceAtLeast(startWord + 1)
                }
            }

        return chunks
    }
}
