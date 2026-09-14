package com.example.data.embedding

import android.content.Context
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Thread-safe provider for the shared [EmbeddingEngine] instance across WorkManager tasks.
 */
object EmbeddingEngineProvider {

    @Volatile
    private var instance: EmbeddingEngine? = null
    private val mutex = Mutex()

    /**
     * Obtains the shared [EmbeddingEngine] instance, lazily initializing from assets if needed.
     */
    suspend fun getOrCreate(context: Context): EmbeddingEngine {
        instance?.let { return it }

        return mutex.withLock {
            instance ?: run {
                val engine = OnnxEmbeddingEngine.fromAssets(context.applicationContext)
                instance = engine
                engine
            }
        }
    }

    /**
     * Overrides the shared instance for automated unit testing.
     */
    @VisibleForTesting
    fun setInstanceForTesting(engine: EmbeddingEngine?) {
        instance = engine
    }

    /**
     * Clears the shared instance and frees session resources.
     */
    fun reset() {
        instance?.close()
        instance = null
    }
}
