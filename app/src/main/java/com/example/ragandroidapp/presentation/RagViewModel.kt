package com.example.ragandroidapp.presentation

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ragandroidapp.rag_helper.LocalRagEngine
import com.example.ragandroidapp.rag_helper.PdfProcessor
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RagViewModel(application: Application) : AndroidViewModel(application) {
    private val ragEngine = LocalRagEngine(application)
    private val pdfProcessor = PdfProcessor(application)
    private var generationJob: Job? = null

    private val _uiState = MutableStateFlow(RagUiState())
    val uiState: StateFlow<RagUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                ragEngine.initializeModels()
                _uiState.update {
                    it.copy(
                        status = "Models loaded. Upload a PDF to begin.",
                        isReadyForPdf = true
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(status = "Model init failed: ${e.message}") }
            }
        }
    }

    fun onPdfSelected(uri: Uri) {
        viewModelScope.launch {
            try {
                _uiState.update {
                    it.copy(status = "Extracting & indexing PDF pages...", isPdfIndexed = false)
                }
                val chunks = pdfProcessor.extractChunks(uri)
                ragEngine.indexPdfChunks(chunks)
                _uiState.update {
                    it.copy(
                        status = "Indexed ${chunks.size} chunks. Ready for questions!",
                        isPdfIndexed = true
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(status = "PDF error: ${e.message}") }
            }
        }
    }

    fun askQuestion(question: String) {
        if (question.isBlank()) return
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            try {
                val topChunks = ragEngine.retrieveTopChunks(question)
                val pages = topChunks.map { it.pageNumber }.distinct().sorted()

                _uiState.update {
                    it.copy(
                        isGenerating = true,
                        answer = "",
                        citedPages = pages,
                        status = "Generating answer on-device..."
                    )
                }

                ragEngine.askQuestionStream(question, topChunks).collect { token ->
                    _uiState.update { current ->
                        current.copy(answer = current.answer + token)
                    }
                }

                _uiState.update {
                    it.copy(isGenerating = false, status = "Done.")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isGenerating = false, status = "Generation error: ${e.message}")
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        ragEngine.close()
    }
}
