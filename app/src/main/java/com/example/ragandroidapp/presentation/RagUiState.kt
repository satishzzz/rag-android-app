package com.example.ragandroidapp.presentation

data class RagUiState(
    val status: String = "Initializing AI models...",
    val isReadyForPdf: Boolean = false,
    val isPdfIndexed: Boolean = false,
    val isGenerating: Boolean = false,
    val answer: String = "",
    val citedPages: List<Int> = emptyList()
)
