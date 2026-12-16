package com.viluong.screentranslator

import android.graphics.Rect
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import com.viluong.screentranslator.model.OcrBlock
import com.viluong.screentranslator.model.OcrScript
import com.viluong.screentranslator.model.TranslationOverlayItem
import com.viluong.screentranslator.ocr.ChangeDetectionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangeDetectionEngineTest {

    @Test
    fun diffOcrBlocks_retainsVisibleMatchesAndSchedulesOnlyNewBlocks() {
        val logger = DiagnosticLogger()
        val engine = ChangeDetectionEngine(logger)

        val existing = listOf(
            TranslationOverlayItem(
                id = "old_1",
                sourceText = "Hello world",
                translatedText = "Xin chào thế giới",
                sourceLanguage = "en",
                boundingBox = Rect(100, 300, 400, 360),
                readingOrder = 0,
                contentVersion = 1L
            )
        )

        val scanned = listOf(
            OcrBlock(
                id = "new_1",
                text = "Hello   world",
                boundingBox = Rect(100, 260, 400, 320), // scrolled upward slightly
                lineCount = 1,
                readingOrder = 0,
                scriptHint = OcrScript.LATIN
            ),
            OcrBlock(
                id = "new_2",
                text = "New paragraph below",
                boundingBox = Rect(100, 900, 500, 980),
                lineCount = 1,
                readingOrder = 1,
                scriptHint = OcrScript.LATIN
            )
        )

        val diff = engine.diffOcrBlocks(
            newBlocks = scanned,
            currentOverlayItems = existing,
            screenHeight = 2400,
            screenChangedSignificantly = true
        )

        assertEquals(1, diff.retainedItems.size)
        assertEquals("Xin chào thế giới", diff.retainedItems.first().translatedText)
        assertEquals(260, diff.retainedItems.first().boundingBox.top)

        assertEquals(1, diff.blocksNeedingTranslation.size)
        assertEquals("New paragraph below", diff.blocksNeedingTranslation.first().text)
    }

    @Test
    fun diffOcrBlocks_preservesAllTranslationsWhenScreenUnchangedAndOcrReturnsEmpty() {
        val logger = DiagnosticLogger()
        val engine = ChangeDetectionEngine(logger)

        val existing = listOf(
            TranslationOverlayItem(
                id = "keep_1",
                sourceText = "Breaking news",
                translatedText = "Tin nóng",
                sourceLanguage = "en",
                boundingBox = Rect(80, 240, 480, 310),
                readingOrder = 0,
                contentVersion = 1L
            )
        )

        val diff = engine.diffOcrBlocks(
            newBlocks = emptyList(),
            currentOverlayItems = existing,
            screenHeight = 2400,
            screenChangedSignificantly = false,
            frameHasVisualContrast = true
        )

        assertEquals(1, diff.retainedItems.size)
        assertEquals("Tin nóng", diff.retainedItems.first().translatedText)
        assertTrue(diff.blocksNeedingTranslation.isEmpty())
    }

    @Test
    fun diffOcrBlocks_preservesUnmatchedBlockOnUnchangedScreenAndSmoothsJitter() {
        val logger = DiagnosticLogger()
        val engine = ChangeDetectionEngine(logger)

        val existing = listOf(
            TranslationOverlayItem(
                id = "block_1",
                sourceText = "Article header",
                translatedText = "Tiêu đề bài viết",
                sourceLanguage = "en",
                boundingBox = Rect(100, 300, 500, 360),
                readingOrder = 0,
                contentVersion = 1L
            ),
            TranslationOverlayItem(
                id = "block_2",
                sourceText = "Subheading text",
                translatedText = "Phụ đề",
                sourceLanguage = "en",
                boundingBox = Rect(100, 500, 420, 550),
                readingOrder = 1,
                contentVersion = 1L
            )
        )

        // OCR detects only block_1 with 2px jitter; temporarily misses block_2 while screen did NOT change
        val scanned = listOf(
            OcrBlock(
                id = "scan_1",
                text = "Article header",
                boundingBox = Rect(102, 301, 501, 361),
                lineCount = 1,
                readingOrder = 0,
                scriptHint = OcrScript.LATIN
            )
        )

        val diff = engine.diffOcrBlocks(
            newBlocks = scanned,
            currentOverlayItems = existing,
            screenHeight = 2400,
            screenChangedSignificantly = false
        )

        assertEquals(2, diff.retainedItems.size)
        // Jitter <= 4px should keep exact original box coordinates (no flicker)
        val retainedHeader = diff.retainedItems.first { it.id == "block_1" }
        assertEquals(Rect(100, 300, 500, 360), retainedHeader.boundingBox)
        assertTrue(diff.blocksNeedingTranslation.isEmpty())
    }

    @Test
    fun computeStableKey_isInvariantAcrossVerticalScroll() {
        val k1 = ChangeDetectionEngine.computeStableKey("Hello   World", Rect(100, 300, 400, 360))
        val k2 = ChangeDetectionEngine.computeStableKey("Hello World", Rect(104, 880, 404, 940))
        assertEquals(k1, k2)
    }

    @Test
    fun computeIoU_returnsZeroForNonOverlappingRects() {
        val a = Rect(0, 0, 100, 100)
        val b = Rect(200, 200, 300, 300)
        assertEquals(0f, ChangeDetectionEngine.computeIoU(a, b))
        assertTrue(ChangeDetectionEngine.computeIoU(Rect(0, 0, 100, 100), Rect(0, 0, 100, 100)) == 1f)
    }
}
