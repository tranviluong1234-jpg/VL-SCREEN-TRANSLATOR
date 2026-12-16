package com.viluong.screentranslator.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.viluong.screentranslator.R
import com.viluong.screentranslator.ViLuongApp
import com.viluong.screentranslator.model.RuntimeSnapshot
import com.viluong.screentranslator.model.ServiceStatus
import com.viluong.screentranslator.model.TranslationOverlayItem
import com.viluong.screentranslator.model.UserSettings
import com.viluong.screentranslator.overlay.OverlayManager
import com.viluong.screentranslator.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Module 5: ScreenCaptureService
 * Foreground Service (FOREGROUND_SERVICE_MEDIA_PROJECTION) orchestrating:
 * - Single MediaProjection session (Android 14+ compliant, single VirtualDisplay, onStop callback)
 * - Event-driven ImageReader.OnImageAvailableListener + Smart Scroll settle timer
 * - Continuous scroll detection: caches latest bitmap so stopping a finger swipe
 *   always triggers OCR & translation even when VirtualDisplay emits no further frames.
 */
class ScreenCaptureService : LifecycleService(), OverlayManager.Callbacks {

    private lateinit var app: ViLuongApp
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private var scanLoopJob: Job? = null
    private var settingsJob: Job? = null
    private var latestSettings = UserSettings()
    private var currentDisplayedItems: List<TranslationOverlayItem> = emptyList()

    private val hasNewImage = AtomicBoolean(false)
    private val frameSequence = AtomicLong(0L)
    private val suppressMotionUntilMs = AtomicLong(0L)
    private val needsBaselineSync = AtomicBoolean(false)
    private val forceScanRequested = AtomicBoolean(false)
    private val pipelineMutex = Mutex()
    private var latestCachedBitmap: Bitmap? = null

    private var captureWidth = 0
    private var captureHeight = 0
    private var captureDensityDpi = 0

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            app.diagnosticLogger.warn(
                "ScreenCaptureService",
                "MediaProjection bị dừng bởi hệ thống Android hoặc người dùng."
            )
            updateSnapshot {
                copy(
                    serviceStatus = ServiceStatus.INACTIVE,
                    mediaProjectionActive = false,
                    lastStopReason = "Phiên chụp màn hình đã bị hệ thống hoặc người dùng dừng."
                )
            }
            stopCaptureAndSelf("MediaProjection.Callback.onStop")
        }
    }

    override fun onCreate() {
        super.onCreate()
        app = application as ViLuongApp
        createNotificationChannel()
        app.overlayManager.onControlPanelBoundsUpdated = { panelRect ->
            app.screenFrameProcessor.updateControlPanelBounds(panelRect)
        }
        settingsJob = lifecycleScope.launch {
            app.preferencesStore.settingsFlow.collect { settings ->
                latestSettings = settings
                app.textRecognitionEngine.updateConcurrencyLimit(settings.maxConcurrentOcr)
                app.ttsEngine.setSpeechRate(settings.ttsSpeechRate)
                app.ttsEngine.setEnabled(settings.ttsEnabled)
                app.overlayManager.updateSettingsAndStatus(
                    settings = settings,
                    paused = _snapshot.value.serviceStatus == ServiceStatus.PAUSED
                )
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || data == null) {
                    app.diagnosticLogger.warn("ScreenCaptureService", "Token MediaProjection không hợp lệ.")
                    stopSelf()
                    return START_NOT_STICKY
                }

                if (!Settings.canDrawOverlays(this)) {
                    app.diagnosticLogger.warn("ScreenCaptureService", "Thiếu quyền Overlay khi khởi chạy service.")
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundCompat(paused = false)
                startProjectionSession(resultCode, data)
            }

            ACTION_PAUSE -> setPaused(true)
            ACTION_RESUME -> setPaused(false)
            ACTION_STOP -> stopCaptureAndSelf("Người dùng tắt dịch")
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (mediaProjection == null) return
        val (newW, newH, newDpi) = resolveDisplayMetrics()
        if (newW != captureWidth || newH != captureHeight) {
            app.diagnosticLogger.info(
                "ScreenCaptureService",
                "Màn hình xoay hoặc đổi kích thước (${newW}x$newH), cập nhật ImageReader & VirtualDisplay."
            )
            reconfigureCaptureSurface(newW, newH, newDpi)
            app.changeDetectionEngine.reset()
            app.overlayManager.onDisplayMetricsChanged()
        }
    }

    private fun startProjectionSession(resultCode: Int, data: Intent) {
        releaseProjectionResources()

        try {
            val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mpManager.getMediaProjection(resultCode, data)
            if (projection == null) {
                app.diagnosticLogger.error("ScreenCaptureService", "getMediaProjection trả về null")
                stopSelf()
                return
            }

            captureThread = HandlerThread("ViLuongCaptureThread").apply { start() }
            captureHandler = Handler(captureThread!!.looper)
            projection.registerCallback(projectionCallback, captureHandler)
            mediaProjection = projection

            val (w, h, dpi) = resolveDisplayMetrics()
            reconfigureCaptureSurface(w, h, dpi)

            app.overlayManager.attach(this, latestSettings)
            if (latestSettings.ttsEnabled) {
                app.ttsEngine.ensureInitialized()
            }

            updateSnapshot {
                copy(
                    serviceStatus = ServiceStatus.ACTIVE,
                    mediaProjectionActive = true,
                    overlayAttached = true,
                    lastStopReason = null,
                    lastError = null
                )
            }
            app.diagnosticLogger.info("ScreenCaptureService", "Phiên dịch màn hình đã hoạt động (${w}x$h)")
            startSmartScrollLoop()
        } catch (t: Throwable) {
            app.diagnosticLogger.error("ScreenCaptureService", "Lỗi khởi tạo MediaProjection", t)
            updateSnapshot {
                copy(
                    serviceStatus = ServiceStatus.ERROR,
                    lastError = t.message ?: "Lỗi khởi tạo MediaProjection"
                )
            }
            stopCaptureAndSelf("Lỗi khởi tạo MediaProjection")
        }
    }

    private fun reconfigureCaptureSurface(width: Int, height: Int, dpi: Int) {
        captureWidth = width
        captureHeight = height
        captureDensityDpi = dpi

        val existingDisplay = virtualDisplay
        val oldReader = imageReader

        val newReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        newReader.setOnImageAvailableListener({ reader ->
            val image = try {
                reader.acquireLatestImage()
            } catch (_: Throwable) {
                null
            } ?: return@setOnImageAvailableListener

            try {
                val bmp = app.screenFrameProcessor.processImageToBitmap(image, width, height)
                if (bmp != null) {
                    replaceCachedBitmap(bmp)
                    hasNewImage.set(true)
                    frameSequence.incrementAndGet()
                }
            } finally {
                image.close()
            }
        }, captureHandler)
        imageReader = newReader

        if (existingDisplay == null) {
            virtualDisplay = mediaProjection?.createVirtualDisplay(
                "ViLuongScreenTranslatorDisplay",
                width,
                height,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                newReader.surface,
                null,
                captureHandler
            )
        } else {
            existingDisplay.resize(width, height, dpi)
            existingDisplay.surface = newReader.surface
        }

        oldReader?.close()
    }

    /**
     * Core Smart Scroll Loop:
     * - Triggers initial scan immediately on session start or user resume.
     * - Detects genuine content motion outside status/nav/panel regions and runs OCR+translation
     *   ONLY after scroll settles (250-400ms).
     * - Never runs idle re-OCR loops or clears displayed translations before new results complete,
     *   ensuring translated text remains visible indefinitely until user stops or scrolls/switches app.
     */
    private fun startSmartScrollLoop() {
        scanLoopJob?.cancel()
        scanLoopJob = lifecycleScope.launch(Dispatchers.Default) {
            var pendingScrollSettle = false
            var lastMotionDetectedAtMs = 0L
            var forceImmediateScan = true

            while (isActive) {
                val status = _snapshot.value.serviceStatus
                if (status != ServiceStatus.ACTIVE) {
                    delay(180L)
                    continue
                }

                val motionInterval = if (latestSettings.batterySaverMode) {
                    240L
                } else {
                    latestSettings.motionDetectIntervalMs.coerceIn(150L, 250L)
                }
                val settleDelay = latestSettings.scrollSettleDelayMs.coerceIn(250L, 400L)
                val now = System.currentTimeMillis()
                val panelBounds = app.screenFrameProcessor.getControlPanelBounds()
                val ignoreRects = if (panelBounds != null) listOf(panelBounds) else emptyList()

                if (forceScanRequested.compareAndSet(true, false)) {
                    pendingScrollSettle = false
                    val snapshotBmp = copyCachedBitmap()
                    if (snapshotBmp != null) {
                        try {
                            runOcrAndTranslatePipeline(
                                initialBitmap = snapshotBmp,
                                screenChangedSignificantly = false
                            )
                        } finally {
                            if (!snapshotBmp.isRecycled) snapshotBmp.recycle()
                        }
                    }
                } else if (hasNewImage.compareAndSet(true, false)) {
                    val snapshotBmp = copyCachedBitmap()
                    if (snapshotBmp != null) {
                        try {
                            if (forceImmediateScan) {
                                forceImmediateScan = false
                                pendingScrollSettle = false
                                app.changeDetectionEngine.syncBaseline(snapshotBmp)
                                runOcrAndTranslatePipeline(
                                    initialBitmap = snapshotBmp,
                                    screenChangedSignificantly = true
                                )
                            } else if (now < suppressMotionUntilMs.get() || needsBaselineSync.compareAndSet(true, false)) {
                                // Frame emitted by our own overlay render/restore: sync baseline instead of triggering scroll
                                app.changeDetectionEngine.syncBaseline(snapshotBmp)
                            } else {
                                val diff = app.changeDetectionEngine.evaluateFrameChange(
                                    bitmap = snapshotBmp,
                                    ignoreRects = ignoreRects
                                )
                                if (diff.isSignificantChange) {
                                    pendingScrollSettle = true
                                    lastMotionDetectedAtMs = now
                                }
                            }
                        } finally {
                            if (!snapshotBmp.isRecycled) snapshotBmp.recycle()
                        }
                    }
                } else if (forceImmediateScan) {
                    val snapshotBmp = copyCachedBitmap()
                    if (snapshotBmp != null) {
                        try {
                            forceImmediateScan = false
                            pendingScrollSettle = false
                            app.changeDetectionEngine.syncBaseline(snapshotBmp)
                            runOcrAndTranslatePipeline(
                                initialBitmap = snapshotBmp,
                                screenChangedSignificantly = true
                            )
                        } finally {
                            if (!snapshotBmp.isRecycled) snapshotBmp.recycle()
                        }
                    }
                } else if (pendingScrollSettle && (now - lastMotionDetectedAtMs) >= settleDelay) {
                    // Finger lifted & screen settled -> capture clean underlying frame and update overlays
                    pendingScrollSettle = false
                    val snapshotBmp = copyCachedBitmap()
                    if (snapshotBmp != null) {
                        try {
                            runOcrAndTranslatePipeline(
                                initialBitmap = snapshotBmp,
                                screenChangedSignificantly = true
                            )
                        } finally {
                            if (!snapshotBmp.isRecycled) snapshotBmp.recycle()
                        }
                    }
                }

                delay(motionInterval)
            }
        }
    }

    /**
     * Momentarily hides the non-FLAG_SECURE text overlay ONLY during a confirmed scroll/resume
     * frame capture so MediaProjection sees the clean underlying text, without clearing
     * [currentDisplayedItems] or detaching the overlay window.
     */
    private suspend fun captureCleanUnderlyingFrame(fallbackBitmap: Bitmap): Pair<Bitmap, Boolean> {
        if (currentDisplayedItems.isEmpty() || !_snapshot.value.overlayAttached) {
            return fallbackBitmap to false
        }
        val seqBeforeHide = frameSequence.get()
        app.overlayManager.setTextOverlayVisibleSync(false)
        try {
            var waited = 0L
            while (waited < 90L && frameSequence.get() == seqBeforeHide) {
                delay(15L)
                waited += 15L
            }
            val cleanCopy = if (frameSequence.get() > seqBeforeHide) copyCachedBitmap() else null
            return if (cleanCopy != null) {
                cleanCopy to true
            } else {
                fallbackBitmap to false
            }
        } finally {
            app.overlayManager.setTextOverlayVisibleSync(true)
            needsBaselineSync.set(true)
            suppressMotionUntilMs.set(System.currentTimeMillis() + 260L)
        }
    }

    private suspend fun runOcrAndTranslatePipeline(
        initialBitmap: Bitmap,
        screenChangedSignificantly: Boolean
    ) = pipelineMutex.withLock {
        if (_snapshot.value.serviceStatus != ServiceStatus.ACTIVE) return@withLock
        updateSnapshot { copy(ocrBusy = true) }

        var dedicatedCleanBmp: Bitmap? = null
        try {
            val (captureBitmap, ownsCleanCopy) = captureCleanUnderlyingFrame(initialBitmap)
            if (ownsCleanCopy) {
                dedicatedCleanBmp = captureBitmap
            }

            val ocrStart = System.currentTimeMillis()
            val rawBlocks = app.textRecognitionEngine.recognize(captureBitmap, latestSettings.preferredOcrScript)
            val ocrLatency = System.currentTimeMillis() - ocrStart

            val enrichedBlocks = rawBlocks.map { block ->
                val bgSample = app.screenFrameProcessor.sampleSurroundingBackground(captureBitmap, block.boundingBox)
                block.copy(estimatedBgColor = bgSample)
            }

            val hasContrast = app.changeDetectionEngine.hasVisualContrast(captureBitmap)
            val diffResult = app.changeDetectionEngine.diffOcrBlocks(
                newBlocks = enrichedBlocks,
                currentOverlayItems = currentDisplayedItems,
                screenHeight = captureBitmap.height,
                screenChangedSignificantly = screenChangedSignificantly,
                frameHasVisualContrast = hasContrast
            )

            // IMPORTANT: Do NOT clear or overwrite currentDisplayedItems before new translations complete!
            val blocksWithLang = mutableListOf<Pair<com.viluong.screentranslator.model.OcrBlock, String>>()
            for (block in diffResult.blocksNeedingTranslation) {
                val detected = app.languageDetectionEngine.detectForBlock(
                    text = block.text,
                    targetLang = latestSettings.targetLanguage
                )
                if (detected.shouldTranslate) {
                    blocksWithLang.add(block to detected.languageCode)
                }
            }

            val batch = app.translationQueue.processBlocks(
                requests = blocksWithLang,
                targetLang = latestSettings.targetLanguage,
                contentVersion = diffResult.contentVersion
            )

            if (_snapshot.value.serviceStatus != ServiceStatus.ACTIVE) {
                return@withLock
            }

            val merged = (diffResult.retainedItems + batch.items)
                .sortedBy { it.readingOrder }

            // Preserve existing overlay if translation returned nothing solely due to missing model
            val shouldKeepPreviousOnMissingModel =
                merged.isEmpty() && batch.missingModelLanguage != null && currentDisplayedItems.isNotEmpty()

            if (!shouldKeepPreviousOnMissingModel) {
                currentDisplayedItems = merged
                app.overlayManager.updateTranslations(
                    items = merged,
                    settings = latestSettings,
                    frameWidth = captureBitmap.width,
                    frameHeight = captureBitmap.height
                )
                needsBaselineSync.set(true)
                suppressMotionUntilMs.set(System.currentTimeMillis() + 260L)
            }

            if (latestSettings.ttsEnabled && batch.items.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    app.ttsEngine.speakOrderedItems(batch.items, forceReadAll = false)
                }
            }

            updateSnapshot {
                copy(
                    ocrBusy = false,
                    activeBlockCount = currentDisplayedItems.size,
                    lastOcrLatencyMs = ocrLatency,
                    lastTranslationLatencyMs = batch.lastLatencyMs,
                    cacheHitRatePercent = app.translationCache.hitRatePercent(),
                    lastError = batch.missingModelLanguage?.let {
                        "Thiếu mô hình offline cho ngôn ngữ '$it'. Vui lòng tải trong Cài đặt."
                    }
                )
            }
        } catch (t: Throwable) {
            app.diagnosticLogger.error("ScreenCaptureService", "Lỗi pipeline OCR/Dịch", t)
            updateSnapshot {
                copy(
                    ocrBusy = false,
                    lastError = t.message ?: "Lỗi nhận diện hoặc dịch"
                )
            }
        } finally {
            dedicatedCleanBmp?.let { if (!it.isRecycled) it.recycle() }
            updateSnapshot { copy(ocrBusy = false) }
        }
    }

    @Synchronized
    private fun replaceCachedBitmap(fresh: Bitmap) {
        val old = latestCachedBitmap
        latestCachedBitmap = fresh
        if (old != null && old !== fresh && !old.isRecycled) {
            old.recycle()
        }
    }

    @Synchronized
    private fun copyCachedBitmap(): Bitmap? {
        val src = latestCachedBitmap ?: return null
        if (src.isRecycled) return null
        return src.copy(Bitmap.Config.ARGB_8888, false)
    }

    @Synchronized
    private fun clearCachedBitmap() {
        latestCachedBitmap?.let { if (!it.isRecycled) it.recycle() }
        latestCachedBitmap = null
        hasNewImage.set(false)
    }

    override fun onPauseResumeRequested() {
        val paused = _snapshot.value.serviceStatus == ServiceStatus.PAUSED
        setPaused(!paused)
    }

    override fun onStopRequested() {
        stopCaptureAndSelf("Người dùng nhấn tắt trên bảng điều khiển nổi")
    }

    override fun onTtsToggled(enabled: Boolean) {
        lifecycleScope.launch {
            app.preferencesStore.update { it.copy(ttsEnabled = enabled) }
        }
    }

    private fun setPaused(paused: Boolean) {
        if (mediaProjection == null) return
        if (paused) {
            updateSnapshot { copy(serviceStatus = ServiceStatus.PAUSED, ocrBusy = false) }
            app.ttsEngine.stopSpeaking()
            app.overlayManager.updateSettingsAndStatus(latestSettings, paused = true)
            startForegroundCompat(paused = true)
            app.diagnosticLogger.info("ScreenCaptureService", "Đã tạm dừng nhận diện mới")
        } else {
            updateSnapshot { copy(serviceStatus = ServiceStatus.ACTIVE) }
            app.changeDetectionEngine.reset()
            app.overlayManager.updateSettingsAndStatus(latestSettings, paused = false)
            startForegroundCompat(paused = false)
            app.diagnosticLogger.info("ScreenCaptureService", "Tiếp tục dịch màn hình")
            forceScanRequested.set(true)
        }
    }

    private fun stopCaptureAndSelf(reason: String) {
        app.diagnosticLogger.info("ScreenCaptureService", "Dừng phiên chụp: $reason")
        scanLoopJob?.cancel()
        scanLoopJob = null
        forceScanRequested.set(false)
        needsBaselineSync.set(false)
        suppressMotionUntilMs.set(0L)
        frameSequence.set(0L)
        currentDisplayedItems = emptyList()
        app.overlayManager.detach()
        app.ttsEngine.clearSessionHistory()
        app.changeDetectionEngine.reset()
        app.screenFrameProcessor.release()
        clearCachedBitmap()
        releaseProjectionResources()

        updateSnapshot {
            RuntimeSnapshot(
                serviceStatus = ServiceStatus.INACTIVE,
                mediaProjectionActive = false,
                overlayAttached = false,
                lastStopReason = reason
            )
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseProjectionResources() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null

        runCatching { imageReader?.close() }
        imageReader = null

        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        mediaProjection = null

        runCatching { captureThread?.quitSafely() }
        captureThread = null
        captureHandler = null
    }

    private fun resolveDisplayMetrics(): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            val dpi = resources.configuration.densityDpi
            Triple(bounds.width(), bounds.height(), dpi)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            Triple(metrics.widthPixels, metrics.heightPixels, metrics.densityDpi)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun startForegroundCompat(paused: Boolean) {
        val notification = buildNotification(paused)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(paused: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val pauseResumeActionIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, ScreenCaptureService::class.java).apply {
                action = if (paused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = if (paused) {
            getString(R.string.notification_title_paused)
        } else {
            getString(R.string.notification_title_active)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_translate)
            .setContentTitle(title)
            .setContentText("Xử lý hoàn toàn trên thiết bị · Không gửi dữ liệu ra ngoài")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(
                0,
                if (paused) getString(R.string.notification_action_resume)
                else getString(R.string.notification_action_pause),
                pauseResumeActionIntent
            )
            .addAction(0, getString(R.string.notification_action_stop), stopIntent)
            .build()
    }

    override fun onDestroy() {
        settingsJob?.cancel()
        scanLoopJob?.cancel()
        clearCachedBitmap()
        releaseProjectionResources()
        app.overlayManager.detach()
        app.screenFrameProcessor.release()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.viluong.screentranslator.action.START"
        const val ACTION_PAUSE = "com.viluong.screentranslator.action.PAUSE"
        const val ACTION_RESUME = "com.viluong.screentranslator.action.RESUME"
        const val ACTION_STOP = "com.viluong.screentranslator.action.STOP"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        private const val CHANNEL_ID = "viluong_screen_capture_channel"
        private const val NOTIFICATION_ID = 1986

        private val _snapshot = MutableStateFlow(RuntimeSnapshot())
        val snapshot: StateFlow<RuntimeSnapshot> = _snapshot.asStateFlow()

        private fun updateSnapshot(transform: RuntimeSnapshot.() -> RuntimeSnapshot) {
            _snapshot.value = _snapshot.value.transform()
        }

        fun sendStopCommand(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
