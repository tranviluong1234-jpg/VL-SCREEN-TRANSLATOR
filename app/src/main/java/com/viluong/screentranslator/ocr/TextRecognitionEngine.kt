package com.viluong.screentranslator.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import com.viluong.screentranslator.model.OcrBlock
import com.viluong.screentranslator.model.OcrScript
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlin.math.max

/**
 * Module 8: TextRecognitionEngine
 * Single on-device ML Kit Text Recognition v2 engine supporting Latin, Chinese (Simplified & Traditional),
 * Japanese, Korean, and Devanagari. Preserves full boundingBox, coordinates, line order, and block grouping.
 *
 * Note on Thai script: ML Kit Text Recognition v2 does not bundle a Thai script model; when THAI is selected,
 * the engine reports this limitation honestly via diagnostics instead of faking recognition.
 */
class TextRecognitionEngine(private val logger: DiagnosticLogger) {

    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val chineseRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }
    private val japaneseRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    }
    private val koreanRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
    }
    private val devanagariRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    @Volatile
    private var concurrencySemaphore = Semaphore(1)

    fun updateConcurrencyLimit(maxConcurrent: Int) {
        concurrencySemaphore = Semaphore(maxConcurrent.coerceIn(1, 2))
    }

    suspend fun recognize(
        bitmap: Bitmap,
        preferredScript: OcrScript
    ): List<OcrBlock> {
        if (preferredScript == OcrScript.THAI) {
            logger.warn(
                "TextRecognition",
                "ML Kit Text Recognition chưa hỗ trợ nhận diện chữ Thái offline; quay về nhận diện đa ngôn ngữ hỗ trợ."
            )
        }

        return concurrencySemaphore.withPermit {
            val image = InputImage.fromBitmap(bitmap, 0)
            when (preferredScript) {
                OcrScript.LATIN -> runRecognizer(latinRecognizer, image, OcrScript.LATIN)
                OcrScript.CHINESE -> runRecognizer(chineseRecognizer, image, OcrScript.CHINESE)
                OcrScript.JAPANESE -> runRecognizer(japaneseRecognizer, image, OcrScript.JAPANESE)
                OcrScript.KOREAN -> runRecognizer(koreanRecognizer, image, OcrScript.KOREAN)
                OcrScript.DEVANAGARI -> runRecognizer(devanagariRecognizer, image, OcrScript.DEVANAGARI)
                OcrScript.AUTO, OcrScript.THAI -> recognizeAutoMultiScript(image)
            }
        }
    }

    /**
     * In AUTO mode, runs Latin first, then checks CJK/Korean only when needed or merges non-overlapping blocks
     * so Chinese/Japanese/Korean screens and mixed English-CJK interfaces are accurately captured.
     */
    private suspend fun recognizeAutoMultiScript(image: InputImage): List<OcrBlock> {
        val merged = mutableListOf<OcrBlock>()

        val latinBlocks = runRecognizer(latinRecognizer, image, OcrScript.LATIN)
        merged.addAll(latinBlocks)

        // Probe CJK if Latin found sparse text or to capture CJK characters alongside English UI labels
        val chineseBlocks = runRecognizer(chineseRecognizer, image, OcrScript.CHINESE)
        val hasJapaneseKana = chineseBlocks.any { block -> containsJapaneseKana(block.text) }
        val cjkBlocks = if (hasJapaneseKana) {
            runRecognizer(japaneseRecognizer, image, OcrScript.JAPANESE)
        } else {
            chineseBlocks
        }
        mergeNonOverlapping(merged, cjkBlocks)

        val koreanBlocks = runRecognizer(koreanRecognizer, image, OcrScript.KOREAN)
        val hangulOnly = koreanBlocks.filter { containsHangul(it.text) }
        mergeNonOverlapping(merged, hangulOnly)

        return sortByReadingOrder(merged)
    }

    private suspend fun runRecognizer(
        recognizer: TextRecognizer,
        image: InputImage,
        script: OcrScript
    ): List<OcrBlock> {
        return try {
            val result: Text = recognizer.process(image).await()
            val blocks = result.textBlocks.mapIndexedNotNull { idx, block ->
                val sortedLines = block.lines.sortedBy { it.boundingBox?.top ?: 0 }
                val lineHeights = sortedLines.mapNotNull { it.boundingBox?.height()?.takeIf { h -> h > 4 } }
                val tightRect = Rect()
                var hasLineRect = false
                for (line in sortedLines) {
                    val lb = line.boundingBox ?: continue
                    if (!hasLineRect) {
                        tightRect.set(lb)
                        hasLineRect = true
                    } else {
                        tightRect.union(lb)
                    }
                }
                val box = if (hasLineRect) tightRect else (block.boundingBox ?: return@mapIndexedNotNull null)

                val joinedLines = sortedLines
                    .joinToString("\n") { it.text.trim() }
                    .trim()
                if (joinedLines.isEmpty() || box.width() < 12 || box.height() < 10) {
                    return@mapIndexedNotNull null
                }

                val medianLineHeight = if (lineHeights.isNotEmpty()) {
                    val sortedH = lineHeights.sorted()
                    sortedH[sortedH.size / 2].toFloat()
                } else {
                    (box.height().toFloat() / max(1, sortedLines.size))
                }

                OcrBlock(
                    id = "${script.name}_${idx}_${box.left}_${box.top}",
                    text = joinedLines,
                    boundingBox = Rect(box),
                    lineCount = max(1, sortedLines.size),
                    readingOrder = idx,
                    scriptHint = script,
                    averageLineHeightPx = medianLineHeight
                )
            }
            sortByReadingOrder(blocks)
        } catch (t: Throwable) {
            logger.error("TextRecognition", "Lỗi OCR script ${script.name}", t)
            emptyList()
        }
    }

    private fun mergeNonOverlapping(target: MutableList<OcrBlock>, candidates: List<OcrBlock>) {
        for (candidate in candidates) {
            val hasOverlap = target.any { existing ->
                ChangeDetectionEngine.computeIoU(existing.boundingBox, candidate.boundingBox) > 0.35f
            }
            if (!hasOverlap) {
                target.add(candidate)
            } else if (containsCjkOrHangul(candidate.text)) {
                // Prefer CJK/Hangul recognizer output over garbled Latin output on identical region
                target.removeAll { existing ->
                    ChangeDetectionEngine.computeIoU(existing.boundingBox, candidate.boundingBox) > 0.35f &&
                        !containsCjkOrHangul(existing.text)
                }
                target.add(candidate)
            }
        }
    }

    private fun sortByReadingOrder(blocks: List<OcrBlock>): List<OcrBlock> {
        return blocks
            .sortedWith(compareBy<OcrBlock> { it.boundingBox.top / 24 }.thenBy { it.boundingBox.left })
            .mapIndexed { index, block -> block.copy(readingOrder = index) }
    }

    private fun containsJapaneseKana(text: String): Boolean {
        return text.any { ch -> ch in '\u3040'..'\u30FF' }
    }

    private fun containsHangul(text: String): Boolean {
        return text.any { ch -> ch in '\uAC00'..'\uD7AF' || ch in '\u1100'..'\u11FF' }
    }

    private fun containsCjkOrHangul(text: String): Boolean {
        return text.any { ch ->
            ch in '\u4E00'..'\u9FFF' ||
                ch in '\u3040'..'\u30FF' ||
                ch in '\uAC00'..'\uD7AF'
        }
    }

    fun close() {
        runCatching { latinRecognizer.close() }
        runCatching { chineseRecognizer.close() }
        runCatching { japaneseRecognizer.close() }
        runCatching { koreanRecognizer.close() }
        runCatching { devanagariRecognizer.close() }
    }
}
