package com.example.ragandroidapp.rag_helper

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.text.textembedder.TextEmbedder
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.sqrt

class LocalRagEngine(private val context: Context) {

    // Dedicated single thread to satisfy native C++ JNI thread-affinity rules
    private val aiDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val mutex = Mutex()

    private var textEmbedder: TextEmbedder? = null
    private var llmEngine: Engine? = null
    private var conversation: Conversation? = null
    private var indexedChunks: List<PdfChunk> = emptyList()

    suspend fun initializeModels(
        llmModelPath: String = "/data/local/tmp/gemma-4-E2B-it.litertlm",
        embedderAssetName: String = "universal_sentence_encoder.tflite"
    ) = withContext(aiDispatcher) {
        mutex.withLock {
            // 1. Initialize MediaPipe TextEmbedder
            if (textEmbedder == null) {
                val baseOptions = BaseOptions.builder()
                    .setModelAssetPath(embedderAssetName)
                    .build()
                val options = TextEmbedder.TextEmbedderOptions.builder()
                    .setBaseOptions(baseOptions)
                    .build()
                textEmbedder = TextEmbedder.createFromOptions(context, options)
            }

            // 2. Initialize Google AI Edge LiteRT-LM Engine
            if (llmEngine == null) {
                val engineConfig = EngineConfig(
                    modelPath = llmModelPath,
                    backend = Backend.CPU // Switch to Backend.GPU on high-end devices if supported
                )
                val engine = Engine(engineConfig)
                engine.initialize()
                llmEngine = engine
                conversation = engine.createConversation(ConversationConfig())
            }
        }
    }

    suspend fun indexPdfChunks(chunks: List<PdfChunk>) = withContext(aiDispatcher) {
        mutex.withLock {
            val embedder = textEmbedder ?: error("Embedder not initialized")
            indexedChunks = chunks.map { chunk ->
                val vector = embedder.embed(chunk.text)
                    .embeddingResult()
                    .embeddings()
                    .first()
                    .floatEmbedding()
                chunk.copy(embedding = vector)
            }
        }
    }

    fun retrieveTopChunks(query: String, topK: Int = 3): List<PdfChunk> {
        val embedder = textEmbedder ?: return emptyList()
        if (indexedChunks.isEmpty()) return emptyList()

        val queryVector = embedder.embed(query)
            .embeddingResult()
            .embeddings()
            .first()
            .floatEmbedding()

        return indexedChunks
            .mapNotNull { chunk ->
                val vec = chunk.embedding ?: return@mapNotNull null
                chunk to cosineSimilarity(queryVector, vec)
            }
            .sortedByDescending { it.second }
            .take(topK)
            .map { it.first }
    }

    fun askQuestionStream(question: String, topChunks: List<PdfChunk>): Flow<String> = flow {
        val contextBlock = topChunks.joinToString("\n\n") {
            "[Page ${it.pageNumber}]: ${it.text}"
        }

        val prompt = """
            You are a helpful document assistant. Answer the user's question ONLY using the provided PDF excerpts below.
            If the answer is not in the excerpts, say "I cannot find that information in the uploaded PDF."
            
            PDF Excerpts:
            $contextBlock
            
            Question: $question
            Answer:
        """.trimIndent()

        mutex.withLock {
            val activeConversation = conversation ?: error("LLM not initialized")
            activeConversation.sendMessageAsync(Message.of(prompt)).collect { response ->
                emit(response.toString())
            }
        }
    }.flowOn(aiDispatcher)

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        var normA = 0f
        var normB = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom == 0f) 0f else dot / denom
    }

    fun close() {
        conversation?.close()
        llmEngine?.close()
        textEmbedder?.close()
    }
}
