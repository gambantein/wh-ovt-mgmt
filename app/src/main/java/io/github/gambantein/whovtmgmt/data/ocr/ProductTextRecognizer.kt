package io.github.gambantein.whovtmgmt.data.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import io.github.gambantein.whovtmgmt.domain.model.Box
import io.github.gambantein.whovtmgmt.domain.model.RecognizedLine
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** 写真の文字を端末内で読み取る（F14）。行ごとの文字と画像上の位置を返す */
@Singleton
class ProductTextRecognizer @Inject constructor() {
    private val recognizer by lazy {
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    }

    suspend fun recognize(bitmap: Bitmap): List<RecognizedLine> {
        val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        return text.textBlocks.flatMap { block ->
            block.lines.mapNotNull { line ->
                val rect = line.boundingBox ?: return@mapNotNull null
                val value = line.text.trim()
                if (value.isEmpty()) null else RecognizedLine(value, Box(rect.left, rect.top, rect.right, rect.bottom))
            }
        }
    }
}
