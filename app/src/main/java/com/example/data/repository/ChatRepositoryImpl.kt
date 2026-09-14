package com.example.data.repository

import com.example.data.local.dao.ChatDao
import com.example.data.local.entity.ChatMessageCitationEntity
import com.example.data.local.entity.ChatMessageEntity
import com.example.data.local.entity.ChatSessionEntity
import com.example.domain.model.ValidatedCitation
import com.example.domain.repository.ChatRepository
import kotlinx.coroutines.flow.Flow

class ChatRepositoryImpl(
    private val chatDao: ChatDao
) : ChatRepository {

    override fun getAllSessions(): Flow<List<ChatSessionEntity>> {
        return chatDao.getAllSessions()
    }

    override fun getMessagesForSession(sessionId: Long): Flow<List<ChatMessageEntity>> {
        return chatDao.getMessagesForSession(sessionId)
    }

    override suspend fun createSession(title: String): Long {
        return chatDao.insertSession(
            ChatSessionEntity(title = title, createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
        )
    }

    override suspend fun addMessage(
        sessionId: Long,
        role: String,
        content: String,
        sourceDocIds: String
    ): Long {
        val id = chatDao.insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = role,
                content = content,
                sourceDocIds = sourceDocIds,
                timestamp = System.currentTimeMillis()
            )
        )
        chatDao.updateSessionTimestamp(sessionId, System.currentTimeMillis())
        return id
    }

    override suspend fun addAssistantMessageWithCitations(
        sessionId: Long,
        content: String,
        sourceDocIds: String,
        citations: List<ValidatedCitation>
    ): Long {
        val message = ChatMessageEntity(
            sessionId = sessionId,
            role = "assistant",
            content = content,
            sourceDocIds = sourceDocIds,
            timestamp = System.currentTimeMillis()
        )
        val citationEntities = citations.map { citation ->
            ChatMessageCitationEntity(
                messageId = 0L,
                chunkId = citation.chunkId,
                documentId = citation.documentId,
                documentName = citation.documentName,
                pageNumber = citation.pageNumber,
                sourceIndex = citation.sourceIndex,
                snippetText = citation.snippetText
            )
        }
        val id = chatDao.insertAssistantMessageWithCitations(message, citationEntities)
        chatDao.updateSessionTimestamp(sessionId, System.currentTimeMillis())
        return id
    }

    override suspend fun getCitationsForMessage(messageId: Long): List<ChatMessageCitationEntity> {
        return chatDao.getCitationsForMessage(messageId)
    }

    override fun getCitationsForMessageFlow(messageId: Long): Flow<List<ChatMessageCitationEntity>> {
        return chatDao.getCitationsForMessageFlow(messageId)
    }

    override suspend fun deleteSession(sessionId: Long) {
        chatDao.deleteSession(sessionId)
    }
}
