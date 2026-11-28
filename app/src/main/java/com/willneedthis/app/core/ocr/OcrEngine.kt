package com.willneedthis.app.core.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** On-device text recognition for screenshots, so their words become searchable. */
@Singleton
class OcrEngine @Inject constructor(@ApplicationContext private val context: Context) {

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** Recognised text, or null when the image has none. Throws if ML Kit is unavailable. */
    suspend fun read(path: String): String? {
        val image = InputImage.fromFilePath(context, Uri.fromFile(File(path)))
        val result = recognizer.process(image).await()
        return result.textBlocks
            .joinToString("\n") { it.text.trim() }
            .trim()
            .take(MAX_CHARS)
            .takeIf { it.isNotEmpty() }
    }

    private companion object {
        const val MAX_CHARS = 8_000
    }
}
