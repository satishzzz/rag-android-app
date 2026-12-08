package com.example.ragandroidapp.presentation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun PdfRagScreen(viewModel: RagViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsState()
    var questionText by remember { mutableStateOf("") }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { viewModel.onPdfSelected(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Offline PDF Q&A (On-Device RAG)",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Status: ${state.status}",
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Button(
            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
            enabled = state.isReadyForPdf && !state.isGenerating,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("1. Upload PDF")
        }

        OutlinedTextField(
            value = questionText,
            onValueChange = { questionText = it },
            label = { Text("2. Ask a question about the PDF") },
            enabled = state.isPdfIndexed && !state.isGenerating,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = { viewModel.askQuestion(questionText) },
            enabled = state.isPdfIndexed && !state.isGenerating && questionText.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (state.isGenerating) "Thinking..." else "Ask Question")
        }

        if (state.answer.isNotEmpty()) {
            HorizontalDivider()
            if (state.citedPages.isNotEmpty()) {
                Text(
                    text = "Sources: Page ${state.citedPages.joinToString(", ")}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = state.answer,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}