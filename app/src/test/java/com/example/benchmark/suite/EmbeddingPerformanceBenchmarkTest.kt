package com.example.benchmark.suite

import com.example.data.embedding.OnnxEmbeddingEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.system.measureNanoTime

class EmbeddingPerformanceBenchmarkTest {

    private fun findModelFiles(): Pair<File, File> {
        val modelFile = listOf(
            File("src/main/assets/models/all-MiniLM-L6-v2/model_qint8_arm64.onnx"),
            File("app/src/main/assets/models/all-MiniLM-L6-v2/model_qint8_arm64.onnx")
        ).firstOrNull { it.exists() } ?: error("model_qint8_arm64.onnx not found")

        val vocabFile = listOf(
            File("src/main/assets/models/all-MiniLM-L6-v2/vocab.txt"),
            File("app/src/main/assets/models/all-MiniLM-L6-v2/vocab.txt")
        ).firstOrNull { it.exists() } ?: error("vocab.txt not found")

        return modelFile to vocabFile
    }

    @Test
    fun `benchmark ONNX embedding latency cold warm and token length sweep`() = runTest {
        val (modelFile, vocabFile) = findModelFiles()

        // 1. Measure Cold Start (Model & Session Initialization)
        var engine: OnnxEmbeddingEngine? = null
        val coldInitNs = measureNanoTime {
            engine = OnnxEmbeddingEngine.fromFiles(modelFile, vocabFile)
        }
        val coldInitMs = coldInitNs / 1_000_000.0
        assertNotNull(engine)

        // 2. Measure First Embedding Inference (Cold Inference)
        val firstText = "Initial cold start inference benchmark test for ONNX runtime model."
        var firstResult: Any? = null
        val coldInferenceNs = measureNanoTime {
            firstResult = engine!!.generateEmbedding(firstText)
        }
        val coldInferenceMs = coldInferenceNs / 1_000_000.0
        assertNotNull(firstResult)

        // 3. Measure Warm Inference across Token Lengths (32, 64, 128, 256 tokens)
        val tokenLengths = listOf(32, 64, 128, 256)
        val sampleWord = "architecture "

        println("==========================================================================================")
        println("PHASE 3J BENCHMARK: ONNX EMBEDDING ENGINE PERFORMANCE (INT8 MiniLM on JVM)")
        println("==========================================================================================")
        println(String.format("Cold Initialization: %8.2f ms", coldInitMs))
        println(String.format("Cold First Inference: %7.2f ms", coldInferenceMs))
        println("------------------------------------------------------------------------------------------")
        println(String.format("%-14s | %-10s | %-10s | %-10s | %-10s", "Target Tokens", "Iterations", "Median (ms)", "p95 (ms)", "Avg (ms)"))
        println("------------------------------------------------------------------------------------------")

        for (targetTokens in tokenLengths) {
            // Generate text with approximately targetTokens
            val text = (1..targetTokens).joinToString(" ") { "token$it" }
            val iterations = 20
            val latenciesMs = mutableListOf<Double>()

            // Warmup run
            engine!!.generateEmbedding(text)

            for (i in 1..iterations) {
                val ns = measureNanoTime {
                    val res = engine!!.generateEmbedding(text)
                    assertNotNull(res)
                    assertEquals(384, res!!.vector.size)
                }
                latenciesMs.add(ns / 1_000_000.0)
            }

            latenciesMs.sort()
            val medianMs = latenciesMs[latenciesMs.size / 2]
            val p95Index = ((latenciesMs.size * 0.95).toInt()).coerceAtMost(latenciesMs.size - 1)
            val p95Ms = latenciesMs[p95Index]
            val avgMs = latenciesMs.average()

            println(String.format("%-14s | %-10d | %-10.2f | %-10.2f | %-10.2f", "~$targetTokens tokens", iterations, medianMs, p95Ms, avgMs))
        }
        println("==========================================================================================")
        assertTrue("Cold initialization should complete", coldInitMs > 0.0)
    }
}
