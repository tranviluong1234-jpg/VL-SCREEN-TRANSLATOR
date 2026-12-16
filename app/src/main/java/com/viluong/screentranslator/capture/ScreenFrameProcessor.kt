package com.viluong.screentranslator.capture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.Image
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import java.nio.ByteBuffer

/**
 * Module 6: ScreenFrameProcessor
 * Converts ImageReader frames into pooled ARGB_8888 Bitmaps without holding old frame references,
 * masks out the app's own overlay & floating panel windows to eliminate OCR feedback loops,
 * and samples surrounding neutral background colors for Mode A overlay cards.
 */
class ScreenFrameProcessor(private val logger: DiagnosticLogger) {

    @Volatile
    private var reusableBitmap: Bitmap? = null

    @Volatile
    private var exclusionRects: List<Rect> = emptyList()

    private val maskPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    fun updateOverlayExclusionRects(rects: List<Rect>) {
        exclusionRects = rects.map { Rect(it) }
    }

    /**
     * Extracts the latest ImageReader plane into a pooled Bitmap.
     * Caller receives ownership of a compact working copy or null if frame skipped.
     * Never keeps stale Bitmaps in memory across stops.
     */
    @Synchronized
    fun processImageToBitmap(image: Image, targetWidth: Int, targetHeight: Int): Bitmap? {
        return try {
            val plane = image.planes.firstOrNull() ?: return null
            val buffer: ByteBuffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * targetWidth
            val paddedWidth = targetWidth + rowPadding / pixelStride

            val scratch = ensureScratchBitmap(paddedWidth, targetHeight)
            buffer.rewind()
            scratch.copyPixelsFromBuffer(buffer)

            val cropped = Bitmap.createBitmap(scratch, 0, 0, targetWidth, targetHeight)
            val rects = exclusionRects
            if (rects.isNotEmpty()) {
                val canvas = Canvas(cropped)
                for (rect in rects) {
                    canvas.drawRect(rect, maskPaint)
                }
            }
            cropped
        } catch (t: Throwable) {
            logger.error("ScreenFrameProcessor", "Lỗi chuyển đổi Image sang Bitmap", t)
            null
        }
    }

    /**
     * Samples pixels along the outer perimeter of [box] to estimate a neutral card background color
     * for Mode A text replacement, avoiding reading inside excluded overlay areas.
     */
    fun sampleSurroundingBackground(bitmap: Bitmap, box: Rect): Int {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 2 || h <= 2) return 0xFF111827.toInt()

        val sampleCoords = listOf(
            (box.left - 6).coerceIn(0, w - 1) to box.centerY().coerceIn(0, h - 1),
            (box.right + 6).coerceIn(0, w - 1) to box.centerY().coerceIn(0, h - 1),
            box.centerX().coerceIn(0, w - 1) to (box.top - 6).coerceIn(0, h - 1),
            box.centerX().coerceIn(0, w - 1) to (box.bottom + 6).coerceIn(0, h - 1)
        )

        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0

        for ((x, y) in sampleCoords) {
            if (exclusionRects.any { it.contains(x, y) }) continue
            val pixel = bitmap.getPixel(x, y)
            sumR += Color.red(pixel)
            sumG += Color.green(pixel)
            sumB += Color.blue(pixel)
            count++
        }

        if (count == 0) return 0xFF111827.toInt()
        val r = (sumR / count).toInt().coerceIn(0, 255)
        val g = (sumG / count).toInt().coerceIn(0, 255)
        val b = (sumB / count).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun ensureScratchBitmap(width: Int, height: Int): Bitmap {
        val existing = reusableBitmap
        if (existing != null && !existing.isRecycled && existing.width == width && existing.height == height) {
            return existing
        }
        existing?.recycle()
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            reusableBitmap = it
        }
    }

    @Synchronized
    fun release() {
        reusableBitmap?.let {
            if (!it.isRecycled) it.recycle()
        }
        reusableBitmap = null
        exclusionRects = emptyList()
    }
}
