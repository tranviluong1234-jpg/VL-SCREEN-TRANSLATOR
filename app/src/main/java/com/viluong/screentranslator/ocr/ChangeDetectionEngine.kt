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
 * 1. Compares downsampled 16x24 frame grid luminance against previous baseline while ignoring
 *    status bar, navigation bar, and FloatingControlPanel regions so idle clock/battery updates
 *    never trigger spurious re-OCR.
 * 2. Waits for scroll settle delay (250-400ms) before triggering heavy OCR.
 * 3. Reconciles new OCR blocks against existing overlays by stable key & normalized text,
 *    preserving unchanged translations, preventing premature wipes when no real screen change
 *    occurred, and avoiding 1-2px jitter flicker.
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
     * with minimal CPU/battery overhead, ignoring system status/nav bars and [ignoreRects].
     */
    @Synchronized
    fun evaluateFrameChange(
        bitmap: Bitmap,
        changeThreshold: Float = 0.025f,
        ignoreRects: List<Rect> = emptyList()
    ): FrameDiffResult {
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

        val stepX = max(1, bitmap.width / gridCols)
        val stepY = max(1, bitmap.height / gridRows)
        val topStatusLimit = (bitmap.height * 0.055f).toInt()
        val bottomNavStart = (bitmap.height * 0.955f).toInt()

        var activeCells = 0
        var changedCells = 0
        var minCol = gridCols
        var maxCol = -1
        var minRow = gridRows
        var maxRow = -1

        for (r in 0 until gridRows) {
            val centerY = (r * stepY + stepY / 2).coerceIn(0, bitmap.height - 1)
            if (centerY < topStatusLimit || centerY > bottomNavStart) {
                continue
            }
            for (c in 0 until gridCols) {
                val centerX = (c * stepX + stepX / 2).coerceIn(0, bitmap.width - 1)
                if (ignoreRects.any { it.contains(centerX, centerY) }) {
                    continue
                }
                activeCells++
                val idx = r * gridCols + c
                if (abs(currentSig[idx] - prev[idx]) > 14) {
                    changedCells++
                    if (c < minCol) minCol = c
                    if (c > maxCol) maxCol = c
                    if (r < minRow) minRow = r
                    if (r > maxRow) maxRow = r
                }
            }
        }

        previousSignature = currentSig
        val ratio = if (activeCells > 0) changedCells.toFloat() / activeCells.toFloat() else 0f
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
     * Syncs the frame luminance baseline without signaling a motion/scroll event.
     * Used after our own overlay finishes rendering so overlay pixels never self-trigger re-OCR.
     */
    @Synchronized
    fun syncBaseline(bitmap: Bitmap) {
        previousSignature = computeGridSignature(bitmap)
        previousWidth = bitmap.width
        previousHeight = bitmap.height
    }

    /**
     * Detects whether the bitmap has real visual contrast (not a solid black/blank transition frame).
     */
    fun hasVisualContrast(bitmap: Bitmap): Boolean {
        val sig = computeGridSignature(bitmap)
        if (sig.isEmpty()) return false
        var minL = 255
        var maxL = 0
        for (v in sig) {
            if (v < minL) minL = v
            if (v > maxL) maxL = v
        }
        return (maxL - minL) >= 6
    }

    /**
     * Reconciles fresh OCR blocks against currently displayed translations:
     * - If no significant screen change occurred and OCR returns empty/partial results, keeps
     *   visible translations intact instead of wiping the overlay.
     * - Retains items whose normalized text/stableKey still exists on screen (updating boundingBox
     *   smoothly while avoiding sub-4px OCR jitter).
     * - Schedules only genuinely new or altered blocks for translation, ordered by viewport center.
     */
    @Synchronized
    fun diffOcrBlocks(
        newBlocks: List<OcrBlock>,
        currentOverlayItems: List<TranslationOverlayItem>,
        screenHeight: Int,
        screenChangedSignificantly: Boolean = true,
        frameHasVisualContrast: Boolean = true
    ): BlockDiffResult {
        val nextVersion = ++contentVersionCounter

        if (newBlocks.isEmpty()) {
            if ((!screenChangedSignificantly || !frameHasVisualContrast) && currentOverlayItems.isNotEmpty()) {
                val kept = currentOverlayItems.map { it.copy(contentVersion = nextVersion) }
                logger.info(
                    "ChangeDetection",
                    "Diff OCR v$nextVersion: khung hình không đổi/chuyển cảnh, giữ nguyên=${kept.size}"
                )
                return BlockDiffResult(
                    retainedItems = kept,
                    blocksNeedingTranslation = emptyList(),
                    contentVersion = nextVersion
                )
            }
            logger.info("ChangeDetection", "Diff OCR v$nextVersion: màn hình mới không có chữ, giữ=0")
            return BlockDiffResult(
                retainedItems = emptyList(),
                blocksNeedingTranslation = emptyList(),
                contentVersion = nextVersion
            )
        }

        val retained = mutableListOf<TranslationOverlayItem>()
        val toTranslate = mutableListOf<OcrBlock>()
        val seenNormalized = HashSet<String>()
        val matchedItemIds = HashSet<String>()

        for (block in newBlocks) {
            val norm = normalizeText(block.text)
            if (norm.isEmpty() || !seenNormalized.add(norm + "_" + block.boundingBox.top / 48)) {
                continue
            }

            val candidateKey = computeStableKey(block.text, block.boundingBox)
            val existingMatch = currentOverlayItems.firstOrNull { item ->
                if (matchedItemIds.contains(item.id)) return@firstOrNull false
                val itemNorm = normalizeText(item.sourceText)
                itemNorm == norm &&
                    (computeIoU(item.boundingBox, block.boundingBox) > 0.15f ||
                        abs(item.boundingBox.left - block.boundingBox.left) < 100 ||
                        (item.stableKey.isNotEmpty() && item.stableKey == candidateKey))
            }

            if (existingMatch != null) {
                matchedItemIds.add(existingMatch.id)
                val stabilizedRect = if (isWithinJitterTolerance(existingMatch.boundingBox, block.boundingBox, 4)) {
                    Rect(existingMatch.boundingBox)
                } else {
                    Rect(block.boundingBox)
                }
                retained.add(
                    existingMatch.copy(
                        boundingBox = stabilizedRect,
                        readingOrder = block.readingOrder,
                        averageLineHeightPx = block.averageLineHeightPx,
                        sampledBgColor = block.estimatedBgColor ?: existingMatch.sampledBgColor,
                        contentVersion = nextVersion,
                        stableKey = candidateKey,
                        missedScanCount = 0
                    )
                )
            } else {
                toTranslate.add(block)
            }
        }

        // If screen did NOT change significantly, keep unmatched items unless new OCR blocks directly replaced their region
        if (!screenChangedSignificantly) {
            for (item in currentOverlayItems) {
                if (matchedItemIds.contains(item.id)) continue
                val overwrittenByNewBlock = newBlocks.any { blk ->
                    computeIoU(item.boundingBox, blk.boundingBox) > 0.55f
                }
                if (!overwrittenByNewBlock) {
                    retained.add(item.copy(contentVersion = nextVersion))
                }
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

        fun computeStableKey(text: String, boundingBox: Rect): String {
            val norm = normalizeText(text)
            return "${norm.hashCode()}_${boundingBox.left / 48}"
        }

        fun isWithinJitterTolerance(a: Rect, b: Rect, tolerancePx: Int): Boolean {
            return abs(a.left - b.left) <= tolerancePx &&
                abs(a.top - b.top) <= tolerancePx &&
                abs(a.right - b.right) <= tolerancePx &&
                abs(a.bottom - b.bottom) <= tolerancePx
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
