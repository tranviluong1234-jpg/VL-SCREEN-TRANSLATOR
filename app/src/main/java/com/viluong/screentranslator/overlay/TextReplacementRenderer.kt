package com.viluong.screentranslator.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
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
 * - Covers source text region with adaptive sampled or neutral solid background.
 * - Auto-scales Vietnamese font size and wraps multi-line text using StaticLayout.
 * - Clamps within safe screen insets (avoiding status bar and navigation bar).
 * - Deduplicates overlapping rectangles and avoids unnecessary redraws to prevent flicker.
 */
class TextReplacementRenderer(context: Context) : View(context) {

    private var items: List<TranslationOverlayItem> = emptyList()
    private var settings: UserSettings = UserSettings()
    private var safeInsets: Rect = Rect(0, 0, 0, 0)
    private var lastSignature: Int = 0

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(1f)
    }

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    private val padH = dpToPx(6f)
    private val padV = dpToPx(4f)
    private val cornerRadius = dpToPx(6f)
    private val minWidthPx = dpToPx(48f).toInt()

    fun updateContent(
        newItems: List<TranslationOverlayItem>,
        newSettings: UserSettings,
        newSafeInsets: Rect
    ) {
        val nextSig = computeSignature(newItems, newSettings, newSafeInsets)
        if (nextSig == lastSignature) return
        lastSignature = nextSig
        items = resolveNonOverlappingItems(newItems)
        settings = newSettings
        safeInsets = Rect(newSafeInsets)
        invalidate()
    }

    fun clearAll() {
        if (items.isEmpty()) return
        items = emptyList()
        lastSignature = 0
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (items.isEmpty() || width <= 0 || height <= 0) return

        val safeLeft = safeInsets.left + dpToPx(4f).toInt()
        val safeTop = safeInsets.top + dpToPx(4f).toInt()
        val safeRight = (width - safeInsets.right - dpToPx(4f).toInt()).coerceAtLeast(safeLeft + minWidthPx)
        val safeBottom = (height - safeInsets.bottom - dpToPx(4f).toInt()).coerceAtLeast(safeTop + 40)

        for (item in items) {
            drawItem(canvas, item, safeLeft, safeTop, safeRight, safeBottom)
        }
    }

    private fun drawItem(
        canvas: Canvas,
        item: TranslationOverlayItem,
        safeLeft: Int,
        safeTop: Int,
        safeRight: Int,
        safeBottom: Int
    ) {
        val srcBox = item.boundingBox
        val maxAvailableWidth = (safeRight - safeLeft).coerceAtLeast(minWidthPx)
        val targetWidth = max(srcBox.width() + (padH * 2).toInt(), minWidthPx)
            .coerceAtMost(maxAvailableWidth)

        val baseTextColor = resolveTextColor(item)
        val baseBgColor = resolveBackgroundColor(item)

        val contentWidth = (targetWidth - (padH * 2).toInt()).coerceAtLeast(24)
        val layout = buildAutoFittedLayout(
            text = item.translatedText,
            availableWidth = contentWidth,
            maxBoxHeight = max(srcBox.height() * 2, dpToPx(96f).toInt()),
            baseSp = settings.overlayTextSizeSp,
            textColor = baseTextColor
        )

        val boxWidth = max(targetWidth.toFloat(), layout.width + padH * 2)
            .coerceAtMost(maxAvailableWidth.toFloat())
        val boxHeight = max(srcBox.height().toFloat(), layout.height + padV * 2)

        val left = srcBox.left.toFloat()
            .coerceIn(safeLeft.toFloat(), (safeRight - boxWidth).coerceAtLeast(safeLeft.toFloat()))
        val top = srcBox.top.toFloat()
            .coerceIn(safeTop.toFloat(), (safeBottom - boxHeight).coerceAtLeast(safeTop.toFloat()))

        val rectF = RectF(left, top, left + boxWidth, min(safeBottom.toFloat(), top + boxHeight))

        bgPaint.color = baseBgColor
        if (settings.overlayStyle == OverlayDisplayStyle.MODE_A_LIQUID_GLASS) {
            val topColor = ColorUtils.blendARGB(baseBgColor, Color.WHITE, 0.16f)
            val bottomColor = ColorUtils.blendARGB(baseBgColor, Color.parseColor("#0284C7"), 0.18f)
            bgPaint.shader = android.graphics.LinearGradient(
                rectF.left,
                rectF.top,
                rectF.right,
                rectF.bottom,
                topColor,
                bottomColor,
                android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rectF, dpToPx(10f), dpToPx(10f), bgPaint)
            bgPaint.shader = null

            borderPaint.color = ColorUtils.setAlphaComponent(Color.WHITE, 115)
            canvas.drawRoundRect(rectF, dpToPx(10f), dpToPx(10f), borderPaint)
        } else {
            bgPaint.shader = null
            canvas.drawRoundRect(rectF, cornerRadius, cornerRadius, bgPaint)

            borderPaint.color = ColorUtils.setAlphaComponent(baseTextColor, 38)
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
            if (luminance > 0.45) Color.parseColor("#0F172A") else Color.parseColor("#F8FAFC")
        } else {
            settings.overlayTextColorArgb
        }
    }

    private fun buildAutoFittedLayout(
        text: String,
        availableWidth: Int,
        maxBoxHeight: Int,
        baseSp: Float,
        textColor: Int
    ): StaticLayout {
        var currentSp = baseSp.coerceIn(10f, 22f)
        val minSp = 9.5f
        textPaint.color = textColor

        while (true) {
            textPaint.textSize = spToPx(currentSp)
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, textPaint, availableWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.08f)
                .setIncludePad(false)
                .build()
            if (layout.height <= maxBoxHeight || currentSp <= minSp) {
                return layout
            }
            currentSp -= 1.2f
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
        insets: Rect
    ): Int {
        var result = s.hashCode()
        result = 31 * result + insets.hashCode()
        result = 31 * result + list.size
        for (item in list) {
            result = 31 * result + item.id.hashCode()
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
