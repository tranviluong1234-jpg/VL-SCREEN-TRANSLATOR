package com.viluong.screentranslator.ocr

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import com.viluong.screentranslator.model.OcrBlock
import com.viluong.screentranslator.model.TranslationOverlayItem
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Module 7: ChangeDetectionEngine (Smart Scroll Translation Core)
 *
 * 1. Compares downsampled frame grid luminance against previous frame to detect motion (150-250ms).
 * 2. Waits for scroll settle delay (250-400ms) before triggering heavy OCR.
 * 3. Diffs new OCR blocks against previous blocks to keep existing visible items,
 *    deduplicate unchanged text, evict off-screen items, and prioritize viewport-centered new blocks.
 */
class ChangeDetectionEngine(private val logger: DiagnosticLogger) {

    data class FrameDiffResult(
        val changedRatio: Float,
        val isSignificantChange: Boolean,
        val changedRegionBounds: Rect?
    )

    data class BlockDiffResult(
        val retainedItems: List<TranslationOverlayItem>,
        val blocksNeedingTranslation: List<OcrBlock>,
        val contentVersion: Long
    )

    private var previousSignature: IntArray? = null
    private var previousWidth = 0
    private var previousHeight = 0
    private var contentVersionCounter = 1L

    private val gridCols = 16
    private val gridRows = 24

    /**
     * Computes a compact 16x24 luminance signature to detect screen motion or content updates
     * with minimal CPU/battery overhead.
     */
    @Synchronized
    fun evaluateFrameChange(bitmap: Bitmap, changeThreshold: Float = 0.015f): FrameDiffResult {
        val currentSig = computeGridSignature(bitmap)
        val prev = previousSignature

        if (prev == null || previousWidth != bitmap.width || previousHeight != bitmap.height) {
            previousSignature = currentSig
            previousWidth = bitmap.width
            previousHeight = bitmap.height
            return FrameDiffResult(
                changedRatio = 1f,
                isSignificantChange = true,
                changedRegionBounds = Rect(0, 0, bitmap.width, bitmap.height)
            )
        }

        var changedCells = 0
        var minCol = gridCols
        var maxCol = -1
        var minRow = gridRows
        var maxRow = -1

        for (r in 0 until gridRows) {
            for (c in 0 until gridCols) {
                val idx = r * gridCols + c
                if (abs(currentSig[idx] - prev[idx]) > 10) {
                    changedCells++
                    if (c < minCol) minCol = c
                    if (c > maxCol) maxCol = c
                    if (r < minRow) minRow = r
                    if (r > maxRow) maxRow = r
                }
            }
        }

        previousSignature = currentSig
        val ratio = changedCells.toFloat() / (gridCols * gridRows).toFloat()
        val region = if (maxCol >= minCol && maxRow >= minRow) {
            val cellW = bitmap.width / gridCols
            val cellH = bitmap.height / gridRows
            Rect(
                minCol * cellW,
                minRow * cellH,
                ((maxCol + 1) * cellW).coerceAtMost(bitmap.width),
                ((maxRow + 1) * cellH).coerceAtMost(bitmap.height)
            )
        } else {
            null
        }

        return FrameDiffResult(
            changedRatio = ratio,
            isSignificantChange = ratio >= changeThreshold,
            changedRegionBounds = region
        )
    }

    /**
     * Diffs fresh OCR blocks against currently displayed translations:
     * - Retains items whose normalized text still exists on screen (updating boundingBox if scrolled slightly).
     * - Schedules only genuinely new or altered blocks for translation, ordered by viewport center priority.
     */
    @Synchronized
    fun diffOcrBlocks(
        newBlocks: List<OcrBlock>,
        currentOverlayItems: List<TranslationOverlayItem>,
        screenHeight: Int
    ): BlockDiffResult {
        val nextVersion = ++contentVersionCounter
        val retained = mutableListOf<TranslationOverlayItem>()
        val toTranslate = mutableListOf<OcrBlock>()
        val seenNormalized = HashSet<String>()

        for (block in newBlocks) {
            val norm = normalizeText(block.text)
            if (norm.isEmpty() || !seenNormalized.add(norm + "_" + block.boundingBox.top / 48)) {
                continue
            }

            val existingMatch = currentOverlayItems.firstOrNull { item ->
                normalizeText(item.sourceText) == norm &&
                    (computeIoU(item.boundingBox, block.boundingBox) > 0.20f ||
                        abs(item.boundingBox.left - block.boundingBox.left) < 80)
            }

            if (existingMatch != null) {
                retained.add(
                    existingMatch.copy(
                        boundingBox = Rect(block.boundingBox),
                        readingOrder = block.readingOrder,
                        averageLineHeightPx = block.averageLineHeightPx,
                        sampledBgColor = block.estimatedBgColor ?: existingMatch.sampledBgColor,
                        contentVersion = nextVersion
                    )
                )
            } else {
                toTranslate.add(block)
            }
        }

        val viewportCenterY = screenHeight / 2
        val prioritized = toTranslate.sortedBy { block ->
            abs(block.boundingBox.centerY() - viewportCenterY)
        }

        logger.info(
            "ChangeDetection",
            "Diff OCR v$nextVersion: giữ lại=${retained.size}, mới cần dịch=${prioritized.size}"
        )

        return BlockDiffResult(
            retainedItems = retained,
            blocksNeedingTranslation = prioritized,
            contentVersion = nextVersion
        )
    }

    @Synchronized
    fun reset() {
        previousSignature = null
        previousWidth = 0
        previousHeight = 0
    }

    private fun computeGridSignature(bitmap: Bitmap): IntArray {
        val sig = IntArray(gridCols * gridRows)
        val stepX = max(1, bitmap.width / gridCols)
        val stepY = max(1, bitmap.height / gridRows)

        for (r in 0 until gridRows) {
            val y = (r * stepY + stepY / 2).coerceIn(0, bitmap.height - 1)
            for (c in 0 until gridCols) {
                val x = (c * stepX + stepX / 2).coerceIn(0, bitmap.width - 1)
                val px = bitmap.getPixel(x, y)
                val luma = (Color.red(px) * 30 + Color.green(px) * 59 + Color.blue(px) * 11) / 100
                sig[r * gridCols + c] = luma
            }
        }
        return sig
    }

    companion object {
        fun normalizeText(input: String): String {
            return input.trim().replace(Regex("\\s+"), " ")
        }

        fun computeIoU(a: Rect, b: Rect): Float {
            val interLeft = max(a.left, b.left)
            val interTop = max(a.top, b.top)
            val interRight = min(a.right, b.right)
            val interBottom = min(a.bottom, b.bottom)
            if (interRight <= interLeft || interBottom <= interTop) return 0f

            val interArea = (interRight - interLeft).toLong() * (interBottom - interTop).toLong()
            val areaA = a.width().toLong() * a.height().toLong()
            val areaB = b.width().toLong() * b.height().toLong()
            val union = areaA + areaB - interArea
            return if (union <= 0L) 0f else interArea.toFloat() / union.toFloat()
        }
    }
}
