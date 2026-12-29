package com.autoledger.app.engine

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs

class OfflineOcrEngine {
    private val recognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    suspend fun recognizeLinesReadingOrder(bitmap: Bitmap): List<String> =
        suspendCancellableCoroutine { cont ->
            // Crop out the top status bar (~6% height) so clock/battery/network speed never pollute OCR text
            val topCrop = (bitmap.height * 0.06f).toInt().coerceIn(0, bitmap.height / 4)
            val cropped = if (topCrop > 0 && bitmap.height - topCrop > 100) {
                Bitmap.createBitmap(bitmap, 0, topCrop, bitmap.width, bitmap.height - topCrop)
            } else {
                bitmap
            }
            val image = InputImage.fromBitmap(cropped, 0)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val rawLines = visionText.textBlocks.flatMap { block ->
                        block.lines.mapNotNull { line ->
                            val text = line.text.trim()
                            val box = line.boundingBox
                            if (text.isEmpty() || box == null) null else OcrBox(text, box.left, box.centerY(), box.height())
                        }
                    }
                    if (cropped !== bitmap && !cropped.isRecycled) cropped.recycle()
                    if (cont.isActive) {
                        cont.resume(sortIntoReadingRows(rawLines))
                    }
                }
                .addOnFailureListener {
                    if (cropped !== bitmap && !cropped.isRecycled) cropped.recycle()
                    if (cont.isActive) {
                        cont.resume(emptyList())
                    }
                }
        }

    fun close() {
        runCatching { recognizer.close() }
    }

    internal data class OcrBox(
        val text: String,
        val left: Int,
        val centerY: Int,
        val height: Int,
    )

    companion object {
        /**
         * Groups OCR lines that share the same visual horizontal row (e.g. left label "支付方式" and
         * right-aligned value "招商银行储蓄卡(1234)") so label->value ordering is preserved for parsers.
         */
        internal fun sortIntoReadingRows(boxes: List<OcrBox>): List<String> {
            if (boxes.isEmpty()) return emptyList()
            val byY = boxes.sortedBy { it.centerY }
            val rows = ArrayList<MutableList<OcrBox>>()
            for (box in byY) {
                val tolerance = (box.height * 0.65f).toInt().coerceIn(18, 42)
                val targetRow = rows.lastOrNull()?.takeIf { row ->
                    val avgY = row.map { it.centerY }.average()
                    abs(box.centerY - avgY) <= tolerance
                }
                if (targetRow != null) {
                    targetRow.add(box)
                } else {
                    rows.add(mutableListOf(box))
                }
            }
            return rows.flatMap { row ->
                row.sortedBy { it.left }.map { it.text }
            }.distinct()
        }
    }
}
