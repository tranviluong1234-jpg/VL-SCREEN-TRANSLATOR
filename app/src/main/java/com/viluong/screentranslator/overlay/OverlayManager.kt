package com.viluong.screentranslator.overlay

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import com.viluong.screentranslator.model.TranslationOverlayItem
import com.viluong.screentranslator.model.UserSettings
import com.viluong.screentranslator.tts.VietnameseTtsEngine
import com.viluong.screentranslator.ui.SettingsActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Module 13: OverlayManager
 * Manages two decoupled WindowManager overlays:
 *  1) Non-touchable Mode A text overlay (FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_SECURE)
 *     so scrolling and touching underlying apps works seamlessly.
 *  2) Interactive FloatingControlPanel (FLAG_NOT_FOCUSABLE | FLAG_SECURE) that can be dragged anywhere.
 *
 * Also computes safe insets (status bar + navigation bar) and publishes exclusion rectangles
 * to ScreenFrameProcessor so the overlay never triggers a self-capture OCR loop.
 */
class OverlayManager(
    private val context: Context,
    private val ttsEngine: VietnameseTtsEngine,
    private val logger: DiagnosticLogger
) {
    interface Callbacks {
        fun onPauseResumeRequested()
        fun onStopRequested()
        fun onTtsToggled(enabled: Boolean)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var textRenderer: TextReplacementRenderer? = null
    private var textLayoutParams: WindowManager.LayoutParams? = null

    private var controlPanel: FloatingControlPanel? = null
    private var panelLayoutParams: WindowManager.LayoutParams? = null

    private var callbacks: Callbacks? = null
    private var latestItems: List<TranslationOverlayItem> = emptyList()
    private var latestSettings: UserSettings = UserSettings()
    private var latestPanelBounds: Rect = Rect()
    private var isPaused: Boolean = false

    var onExclusionRectsUpdated: ((List<Rect>) -> Unit)? = null

    private val _isAttached = MutableStateFlow(false)
    val isAttached: StateFlow<Boolean> = _isAttached.asStateFlow()

    fun attach(callbacks: Callbacks, initialSettings: UserSettings) {
        this.callbacks = callbacks
        this.latestSettings = initialSettings
        mainHandler.post {
            if (!Settings.canDrawOverlays(context)) {
                logger.warn("OverlayManager", "Chưa được cấp quyền vẽ đè (SYSTEM_ALERT_WINDOW)")
                return@post
            }
            if (_isAttached.value) return@post

            try {
                attachTextOverlayWindow()
                attachControlPanelWindow()
                _isAttached.value = true
                logger.info("OverlayManager", "Đã gắn lớp phủ Mode A và bảng điều khiển nổi")
            } catch (t: Throwable) {
                logger.error("OverlayManager", "Không thể gắn WindowManager overlay", t)
                detachInternal()
            }
        }
    }

    fun updateTranslations(items: List<TranslationOverlayItem>, settings: UserSettings) {
        latestItems = items
        latestSettings = settings
        mainHandler.post {
            val renderer = textRenderer ?: return@post
            val insets = resolveSafeInsets()
            renderer.updateContent(items, settings, insets)
            publishExclusionRects()
        }
    }

    fun updateSettingsAndStatus(settings: UserSettings, paused: Boolean) {
        latestSettings = settings
        isPaused = paused
        mainHandler.post {
            controlPanel?.updateStates(paused = paused, ttsOn = settings.ttsEnabled)
            textRenderer?.updateContent(latestItems, settings, resolveSafeInsets())
        }
    }

    fun clearTranslationsOnly() {
        latestItems = emptyList()
        mainHandler.post {
            textRenderer?.clearAll()
            publishExclusionRects()
        }
    }

    fun onDisplayMetricsChanged() {
        mainHandler.post {
            if (!_isAttached.value) return@post
            textRenderer?.updateContent(latestItems, latestSettings, resolveSafeInsets())
            controlPanel?.reportCurrentScreenBounds()
        }
    }

    fun detach() {
        mainHandler.post { detachInternal() }
    }

    private fun detachInternal() {
        textRenderer?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        controlPanel?.let { panel ->
            runCatching { windowManager.removeViewImmediate(panel) }
        }
        textRenderer = null
        textLayoutParams = null
        controlPanel = null
        panelLayoutParams = null
        latestItems = emptyList()
        latestPanelBounds = Rect()
        _isAttached.value = false
        onExclusionRectsUpdated?.invoke(emptyList())
        logger.info("OverlayManager", "Đã gỡ bỏ toàn bộ lớp phủ")
    }

    private fun attachTextOverlayWindow() {
        val renderer = TextReplacementRenderer(context)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        windowManager.addView(renderer, params)
        textRenderer = renderer
        textLayoutParams = params
    }

    private fun attachControlPanelWindow() {
        val dm = context.resources.displayMetrics
        val panel = FloatingControlPanel(
            context = context,
            onPauseResumeClicked = { callbacks?.onPauseResumeRequested() },
            onStopClicked = { callbacks?.onStopRequested() },
            onToggleTtsClicked = {
                val next = !latestSettings.ttsEnabled
                callbacks?.onTtsToggled(next)
            },
            onSpeakNowClicked = {
                ttsEngine.speakOrderedItems(latestItems, forceReadAll = true)
            },
            onOpenSettingsClicked = {
                val intent = Intent(context, SettingsActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            },
            onDragBy = { dx, dy -> moveControlPanel(dx, dy) },
            onLayoutBoundsChanged = { rect ->
                latestPanelBounds = rect
                publishExclusionRects()
            }
        )
        panel.updateStates(paused = isPaused, ttsOn = latestSettings.ttsEnabled)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SECURE or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) WindowManager.LayoutParams.FLAG_BLUR_BEHIND else 0,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels * 0.08f).toInt()
            y = (dm.heightPixels * 0.14f).toInt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blurBehindRadius = 28
            }
        }

        windowManager.addView(panel, params)
        controlPanel = panel
        panelLayoutParams = params
    }

    private fun moveControlPanel(dx: Int, dy: Int) {
        val panel = controlPanel ?: return
        val params = panelLayoutParams ?: return
        val dm = context.resources.displayMetrics
        val maxX = (dm.widthPixels - panel.width).coerceAtLeast(0)
        val maxY = (dm.heightPixels - panel.height).coerceAtLeast(0)
        params.x = (params.x + dx).coerceIn(0, maxX)
        params.y = (params.y + dy).coerceIn(0, maxY)
        runCatching { windowManager.updateViewLayout(panel, params) }
    }

    private fun resolveSafeInsets(): Rect {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            Rect(insets.left, insets.top, insets.right, insets.bottom)
        } else {
            val statusResId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
            val navResId = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
            val top = if (statusResId > 0) context.resources.getDimensionPixelSize(statusResId) else 64
            val bottom = if (navResId > 0) context.resources.getDimensionPixelSize(navResId) else 96
            Rect(0, top, 0, bottom)
        }
    }

    private fun publishExclusionRects() {
        val rects = mutableListOf<Rect>()
        if (!latestPanelBounds.isEmpty) {
            rects.add(Rect(latestPanelBounds))
        }
        for (item in latestItems) {
            rects.add(Rect(item.boundingBox))
        }
        onExclusionRectsUpdated?.invoke(rects)
    }
}
