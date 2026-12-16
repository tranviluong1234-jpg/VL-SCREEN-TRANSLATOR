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
 * Converts ImageReader frames into ARGB_8888 Bitmaps safely across all GPU row strides
 * (handling Honor/Qualcomm/MediaTek planes where the final row omits trailing stride padding).
 * Only masks the interactive FloatingControlPanel bounds; translated text overlays use FLAG_SECURE
 * so they are never masked over new underlying text during scrolling.
 */
class ScreenFrameProcessor(private val logger: DiagnosticLogger) {

    @Volatile
    private var panelExclusionRect: Rect? = null

    private val maskPaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    fun updateControlPanelBounds(rect: Rect?) {
        panelExclusionRect = rect?.let { Rect(it) }
    }

    fun processImageToBitmap(image: Image, targetWidth: Int, targetHeight: Int): Bitmap? {
        return try {
            val plane = image.planes.firstOrNull() ?: return null
            val buffer: ByteBuffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowBytes = targetWidth * pixelStride

            buffer.rewind()
            val outBitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)

            if (rowStride == rowBytes && buffer.remaining() >= rowBytes * targetHeight) {
                outBitmap.copyPixelsFromBuffer(buffer)
            } else {
                // Safe row-by-row copy: avoids BufferUnderflow/RuntimeException when final row omits padding
                val tightBuffer = ByteBuffer.allocateDirect(rowBytes * targetHeight)
                val rowScratch = ByteArray(rowBytes)
                val step = rowStride.coerceAtLeast(rowBytes)
                for (row in 0 until targetHeight) {
                    val rowOffset = row * step
                    if (rowOffset + rowBytes > buffer.limit()) break
                    buffer.position(rowOffset)
                    buffer.get(rowScratch, 0, rowBytes)
                    tightBuffer.put(rowScratch, 0, rowBytes)
                }
                tightBuffer.rewind()
                outBitmap.copyPixelsFromBuffer(tightBuffer)
            }

            val panelRect = panelExclusionRect
            if (panelRect != null && !panelRect.isEmpty) {
                val canvas = Canvas(outBitmap)
                canvas.drawRect(panelRect, maskPaint)
            }
            outBitmap
        } catch (t: Throwable) {
            logger.error("ScreenFrameProcessor", "Lỗi chuyển đổi Image sang Bitmap", t)
            null
        }
    }

    /**
     * Samples pixels along the outer perimeter of [box] to estimate the real underlying background color.
     */
    fun sampleSurroundingBackground(bitmap: Bitmap, box: Rect): Int {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 2 || h <= 2) return 0xFFF8FAFF.toInt()

        val sampleCoords = listOf(
            (box.left - 4).coerceIn(0, w - 1) to box.centerY().coerceIn(0, h - 1),
            (box.right + 4).coerceIn(0, w - 1) to box.centerY().coerceIn(0, h - 1),
            box.centerX().coerceIn(0, w - 1) to (box.top - 4).coerceIn(0, h - 1),
            box.centerX().coerceIn(0, w - 1) to (box.bottom + 4).coerceIn(0, h - 1)
        )

        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0
        val panelRect = panelExclusionRect

        for ((x, y) in sampleCoords) {
            if (panelRect != null && panelRect.contains(x, y)) continue
            val pixel = bitmap.getPixel(x, y)
            sumR += Color.red(pixel)
            sumG += Color.green(pixel)
            sumB += Color.blue(pixel)
            count++
        }

        if (count == 0) return 0xFFF8FAFF.toInt()
        return Color.rgb(
            (sumR / count).toInt().coerceIn(0, 255),
            (sumG / count).toInt().coerceIn(0, 255),
            (sumB / count).toInt().coerceIn(0, 255)
        )
    }

    fun release() {
        panelExclusionRect = null
    }
}
