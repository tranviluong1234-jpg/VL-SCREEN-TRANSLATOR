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

        val diff = engine.diffOcrBlocks(scanned, existing, screenHeight = 2400)

        assertEquals(1, diff.retainedItems.size)
        assertEquals("Xin chào thế giới", diff.retainedItems.first().translatedText)
        assertEquals(260, diff.retainedItems.first().boundingBox.top)

        assertEquals(1, diff.blocksNeedingTranslation.size)
        assertEquals("New paragraph below", diff.blocksNeedingTranslation.first().text)
    }

    @Test
    fun computeIoU_returnsZeroForNonOverlappingRects() {
        val a = Rect(0, 0, 100, 100)
        val b = Rect(200, 200, 300, 300)
        assertEquals(0f, ChangeDetectionEngine.computeIoU(a, b))
        assertTrue(ChangeDetectionEngine.computeIoU(Rect(0, 0, 100, 100), Rect(0, 0, 100, 100)) == 1f)
    }
}
