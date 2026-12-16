package com.viluong.screentranslator

import android.content.Context
import android.graphics.Rect
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import com.viluong.screentranslator.model.OcrBlock
import com.viluong.screentranslator.model.OcrScript
import com.viluong.screentranslator.model.TranslationOverlayItem
import com.viluong.screentranslator.ocr.ChangeDetectionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChangeDetectionEngineTest {

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        try {
            val mlKitContextClass = Class.forName("com.google.mlkit.common.sdkinternal.MlKitContext")
            val initializeMethod = mlKitContextClass.getDeclaredMethod(
                "initializeIfNeeded",
                Context::class.java
            )
            initializeMethod.isAccessible = true
            initializeMethod.invoke(null, context)
        } catch (_: Throwable) {
            // Bỏ qua nếu đã khởi tạo hoặc môi trường không cần
        }
    }

    private fun rect(left: Int, top: Int, right: Int, bottom: Int): Rect =
        Rect(left, top, right, bottom)

    private fun assertRectEquals(expected: Rect, actual: Rect) {
        assertEquals("left", expected.left, actual.left)
        assertEquals("top", expected.top, actual.top)
        assertEquals("right", expected.right, actual.right)
        assertEquals("bottom", expected.bottom, actual.bottom)
    }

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
                boundingBox = rect(100, 300, 400, 360),
                readingOrder = 0,
                contentVersion = 1L
            )
        )

        val scanned = listOf(
            OcrBlock(
                id = "new_1",
                text = "Hello   world",
                boundingBox = rect(100, 260, 400, 320), // scrolled upward slightly
                lineCount = 1,
                readingOrder = 0,
                scriptHint = OcrScript.LATIN
            ),
            OcrBlock(
                id = "new_2",
                text = "New paragraph below",
                boundingBox = rect(100, 900, 500, 980),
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
                boundingBox = rect(80, 240, 480, 310),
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
                boundingBox = rect(100, 300, 500, 360),
                readingOrder = 0,
                contentVersion = 1L
            ),
            TranslationOverlayItem(
                id = "block_2",
                sourceText = "Subheading text",
                translatedText = "Phụ đề",
                sourceLanguage = "en",
                boundingBox = rect(100, 500, 420, 550),
                readingOrder = 1,
                contentVersion = 1L
            )
        )

        // OCR detects only block_1 with 2px jitter; temporarily misses block_2 while screen did NOT change
        val scanned = listOf(
            OcrBlock(
                id = "scan_1",
                text = "Article header",
                boundingBox = rect(102, 301, 501, 361),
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
        val retainedHeader = diff.retainedItems.first {
            it.translatedText == "Tiêu đề bài viết" || it.sourceText == "Article header"
        }
        assertRectEquals(rect(100, 300, 500, 360), retainedHeader.boundingBox)
        assertTrue(diff.blocksNeedingTranslation.isEmpty())
    }

    @Test
    fun computeStableKey_isInvariantAcrossVerticalScroll() {
        val k1 = ChangeDetectionEngine.computeStableKey("Hello   World", rect(100, 300, 400, 360))
        val k2 = ChangeDetectionEngine.computeStableKey("Hello World", rect(104, 880, 404, 940))
        assertEquals(k1, k2)
    }

    @Test
    fun computeIoU_returnsZeroForNonOverlappingRects() {
        val a = rect(0, 0, 100, 100)
        val b = rect(200, 200, 300, 300)
        assertEquals(0f, ChangeDetectionEngine.computeIoU(a, b), 0.001f)
        assertEquals(
            1f,
            ChangeDetectionEngine.computeIoU(rect(0, 0, 100, 100), rect(0, 0, 100, 100)),
            0.001f
        )
    }
}
