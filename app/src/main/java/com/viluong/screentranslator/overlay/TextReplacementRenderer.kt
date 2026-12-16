package com.viluong.screentranslator.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.view.View
import androidx.core.graphics.ColorUtils
import com.viluong.screentranslator.model.OverlayDisplayStyle
import com.viluong.screentranslator.model.TranslationOverlayItem
import com.viluong.screentranslator.model.UserSettings
import kotlin.math.max
import kotlin.math.min

/**
 * Module 14: TextReplacementRenderer
 * Renders Mode A replacement blocks onto a non-touchable transparent WindowManager surface.
 * - Maps capture frame coordinates directly to view coordinates using getLocationOnScreen() + scale,
 *   eliminating status-bar or cutout vertical misalignment.
 * - Smart Auto Font-Size Detection: measures each original OCR block's median line height
 *   and fits the Vietnamese translation directly over the exact source text bounds.
 */
class TextReplacementRenderer(context: Context) : View(context) {

    private var items: List<TranslationOverlayItem> = emptyList()
    private var settings: UserSettings = UserSettings()
    private var safeInsets: Rect = Rect(0, 0, 0, 0)
    private var frameWidth: Int = 0
    private var frameHeight: Int = 0
    private var lastSignature: Int = 0

    private val viewScreenLoc = IntArray(2)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(1f)
    }

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    private val padH = dpToPx(3f)
    private val padV = dpToPx(2f)
    private val cornerRadius = dpToPx(6f)

    @Synchronized
    fun updateContent(
        newItems: List<TranslationOverlayItem>,
        newSettings: UserSettings,
        newSafeInsets: Rect,
        captureFrameWidth: Int = 0,
        captureFrameHeight: Int = 0
    ) {
        val normalized = resolveNonOverlappingItems(newItems)
        val nextSig = computeSignature(normalized, newSettings, newSafeInsets, captureFrameWidth, captureFrameHeight)
        if (nextSig == lastSignature) return
        lastSignature = nextSig
        items = normalized
        settings = newSettings
        safeInsets = Rect(newSafeInsets)
        if (captureFrameWidth > 0 && captureFrameHeight > 0) {
            frameWidth = captureFrameWidth
            frameHeight = captureFrameHeight
        }
        invalidate()
    }

    @Synchronized
    fun clearAll() {
        if (items.isEmpty()) return
        items = emptyList()
        lastSignature = 0
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (items.isEmpty() || width <= 0 || height <= 0) return

        getLocationOnScreen(viewScreenLoc)
        val originX = viewScreenLoc[0].toFloat()
        val originY = viewScreenLoc[1].toFloat()

        val scaleX = if (frameWidth > 0) width.toFloat() / frameWidth.toFloat() else 1f
        val scaleY = if (frameHeight > 0) height.toFloat() / frameHeight.toFloat() else 1f

        val safeLeft = 0f
        val safeTop = 0f
        val safeRight = width.toFloat()
        val safeBottom = height.toFloat()

        for (item in items) {
            drawItem(canvas, item, originX, originY, scaleX, scaleY, safeLeft, safeTop, safeRight, safeBottom)
        }
    }

    private fun drawItem(
        canvas: Canvas,
        item: TranslationOverlayItem,
        originX: Float,
        originY: Float,
        scaleX: Float,
        scaleY: Float,
        safeLeft: Float,
        safeTop: Float,
        safeRight: Float,
        safeBottom: Float
    ) {
        val src = item.boundingBox
        val mappedLeft = src.left * scaleX - originX
        val mappedTop = src.top * scaleY - originY
        val mappedWidth = max(24f, src.width() * scaleX)
        val mappedHeight = max(18f, src.height() * scaleY)

        val maxAvailableWidth = (safeRight - safeLeft).coerceAtLeast(24f)
        val boxTargetWidth = min(maxAvailableWidth, mappedWidth + padH * 2f)
        val contentWidth = (boxTargetWidth - padH * 2f).toInt().coerceAtLeast(16)

        val baseTextColor = resolveTextColor(item)
        val baseBgColor = resolveBackgroundColor(item)

        val initialTextSizePx = if (settings.autoFitFontSize) {
            // Smart Auto Font-Size Detection: match the real scanned source text line height
            val scaledLineH = (item.averageLineHeightPx * scaleY).coerceAtLeast(12f)
            (scaledLineH * 0.78f).coerceIn(spToPx(9f), spToPx(34f))
        } else {
            spToPx(settings.overlayTextSizeSp)
        }

        val maxAllowedHeight = max(mappedHeight, mappedHeight * 1.25f)
        val layout = buildAutoFittedLayout(
            text = item.translatedText,
            availableWidth = contentWidth,
            maxBoxHeightPx = maxAllowedHeight.toInt(),
            initialSizePx = initialTextSizePx,
            textColor = baseTextColor
        )

        val finalWidth = max(boxTargetWidth, layout.width + padH * 2f).coerceAtMost(maxAvailableWidth)
        val finalHeight = max(mappedHeight, layout.height + padV * 2f)

        val left = (mappedLeft - padH).coerceIn(safeLeft, (safeRight - finalWidth).coerceAtLeast(safeLeft))
        val top = (mappedTop - padV).coerceIn(safeTop, (safeBottom - finalHeight).coerceAtLeast(safeTop))
        val right = min(safeRight, left + finalWidth)
        val bottom = min(safeBottom, top + finalHeight)

        val rectF = RectF(left, top, right, bottom)

        if (settings.overlayStyle == OverlayDisplayStyle.MODE_A_LIQUID_GLASS) {
            val topColor = ColorUtils.blendARGB(baseBgColor, Color.parseColor("#FFFFFF"), 0.28f)
            val bottomColor = ColorUtils.blendARGB(baseBgColor, Color.parseColor("#E0E7FF"), 0.22f)
            bgPaint.shader = LinearGradient(
                rectF.left,
                rectF.top,
                rectF.right,
                rectF.bottom,
                topColor,
                bottomColor,
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rectF, cornerRadius, cornerRadius, bgPaint)
            bgPaint.shader = null

            borderPaint.color = ColorUtils.setAlphaComponent(Color.parseColor("#6366F1"), 95)
            canvas.drawRoundRect(rectF, cornerRadius, cornerRadius, borderPaint)
        } else {
            bgPaint.shader = null
            bgPaint.color = baseBgColor
            canvas.drawRoundRect(rectF, cornerRadius, cornerRadius, bgPaint)

            borderPaint.color = ColorUtils.setAlphaComponent(baseTextColor, 36)
            canvas.drawRoundRect(rectF, cornerRadius, cornerRadius, borderPaint)
        }

        canvas.save()
        canvas.clipRect(rectF)
        canvas.translate(rectF.left + padH, rectF.top + padV)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun resolveBackgroundColor(item: TranslationOverlayItem): Int {
        val alphaInt = (settings.overlayBgAlpha.coerceIn(0.45f, 1.0f) * 255).toInt()
        val base = when (settings.overlayStyle) {
            OverlayDisplayStyle.MODE_A_ADAPTIVE_TINT -> item.sampledBgColor ?: settings.overlayBgColorArgb
            OverlayDisplayStyle.MODE_A_LIQUID_GLASS -> item.sampledBgColor ?: settings.overlayBgColorArgb
            OverlayDisplayStyle.MODE_A_SOLID_BLOCK -> settings.overlayBgColorArgb
        }
        return ColorUtils.setAlphaComponent(base, alphaInt)
    }

    private fun resolveTextColor(item: TranslationOverlayItem): Int {
        return if (
            (settings.overlayStyle == OverlayDisplayStyle.MODE_A_ADAPTIVE_TINT ||
                settings.overlayStyle == OverlayDisplayStyle.MODE_A_LIQUID_GLASS) &&
            item.sampledBgColor != null
        ) {
            val luminance = ColorUtils.calculateLuminance(item.sampledBgColor)
            if (luminance > 0.42) Color.parseColor("#1E1B4B") else Color.parseColor("#F8FAFC")
        } else {
            settings.overlayTextColorArgb
        }
    }

    private fun buildAutoFittedLayout(
        text: String,
        availableWidth: Int,
        maxBoxHeightPx: Int,
        initialSizePx: Float,
        textColor: Int
    ): StaticLayout {
        var currentPx = initialSizePx.coerceIn(spToPx(8.5f), spToPx(34f))
        val minPx = spToPx(8.5f)
        textPaint.color = textColor

        while (true) {
            textPaint.textSize = currentPx
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, textPaint, availableWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.02f)
                .setIncludePad(false)
                .build()
            if (layout.height <= maxBoxHeightPx || currentPx <= minPx) {
                return layout
            }
            currentPx -= spToPx(1.0f)
        }
    }

    private fun resolveNonOverlappingItems(raw: List<TranslationOverlayItem>): List<TranslationOverlayItem> {
        val accepted = mutableListOf<TranslationOverlayItem>()
        for (item in raw.sortedBy { it.readingOrder }) {
            val overlapsExisting = accepted.any { prev ->
                Rect.intersects(prev.boundingBox, item.boundingBox) &&
                    intersectionArea(prev.boundingBox, item.boundingBox) >
                    0.45f * (item.boundingBox.width().toLong() * item.boundingBox.height().toLong())
            }
            if (!overlapsExisting) {
                accepted.add(item)
            }
        }
        return accepted
    }

    private fun intersectionArea(a: Rect, b: Rect): Long {
        val left = max(a.left, b.left)
        val top = max(a.top, b.top)
        val right = min(a.right, b.right)
        val bottom = min(a.bottom, b.bottom)
        return if (right > left && bottom > top) {
            (right - left).toLong() * (bottom - top).toLong()
        } else 0L
    }

    private fun computeSignature(
        list: List<TranslationOverlayItem>,
        s: UserSettings,
        insets: Rect,
        fw: Int,
        fh: Int
    ): Int {
        var result = s.hashCode()
        result = 31 * result + insets.hashCode()
        result = 31 * result + fw
        result = 31 * result + fh
        result = 31 * result + list.size
        for (item in list) {
            result = 31 * result + (item.stableKey.ifEmpty { item.id }).hashCode()
            result = 31 * result + item.translatedText.hashCode()
            result = 31 * result + item.boundingBox.hashCode()
        }
        return result
    }

    private fun dpToPx(dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)

    private fun spToPx(sp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)
}
