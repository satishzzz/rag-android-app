package com.example.ragandroidapp.rag_helper

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PdfChunk(
    val pageNumber: Int,
    val text: String,
    val embedding: FloatArray? = null
)

class PdfProcessor(private val context: Context) {

    init {
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    suspend fun extractChunks(
        uri: Uri,
        chunkSize: Int = 600,
        overlap: Int = 100
    ): List<PdfChunk> = withContext(Dispatchers.IO) {
        val chunks = mutableListOf<PdfChunk>()

        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            PDDocument.load(inputStream).use { document ->
                val stripper = PDFTextStripper()
                for (page in 1..document.numberOfPages) {
                    stripper.startPage = page
                    stripper.endPage = page
                    val rawText = stripper.getText(document)
                        .replace("\\s+".toRegex(), " ")
                        .trim()

                    if (rawText.isNotEmpty()) {
                        var start = 0
                        while (start < rawText.length) {
                            val end = minOf(start + chunkSize, rawText.length)
                            val slice = rawText.substring(start, end)
                            chunks.add(PdfChunk(pageNumber = page, text = slice))
                            if (end == rawText.length) break
                            start += (chunkSize - overlap)
                        }
                    }
                }
            }
        }
        chunks
    }
}
