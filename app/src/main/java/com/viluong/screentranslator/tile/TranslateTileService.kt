package com.viluong.screentranslator.tile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.viluong.screentranslator.R
import com.viluong.screentranslator.ViLuongApp
import com.viluong.screentranslator.capture.CapturePermissionActivity
import com.viluong.screentranslator.capture.ScreenCaptureService
import com.viluong.screentranslator.model.ServiceStatus
import com.viluong.screentranslator.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Module 3: TranslateTileService
 * Official Android Quick Settings Tile ("DỊCH MÀN HÌNH").
 * Reflects authentic ScreenCaptureService state (INACTIVE, ACTIVE, UNAVAILABLE)
 * and never fakes an active state when permissions or offline models are missing.
 */
class TranslateTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        val app = application as ViLuongApp
        stateObserverJob?.cancel()
        stateObserverJob = scope.launch {
            ScreenCaptureService.snapshot.collect { snapshot ->
                val hasOverlay = app.permissionManager.canDrawOverlays()
                val hasModels = app.languagePackManager.hasReadyOfflinePair()
                updateTileUi(
                    serviceStatus = snapshot.serviceStatus,
                    hasOverlay = hasOverlay,
                    hasModels = hasModels
                )
            }
        }
    }

    override fun onStopListening() {
        stateObserverJob?.cancel()
        stateObserverJob = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val app = application as ViLuongApp
        val currentStatus = ScreenCaptureService.snapshot.value.serviceStatus

        // If active or paused -> stop immediately and release all resources
        if (currentStatus == ServiceStatus.ACTIVE || currentStatus == ServiceStatus.PAUSED) {
            ScreenCaptureService.sendStopCommand(this)
            updateTileUi(ServiceStatus.INACTIVE, hasOverlay = true, hasModels = true)
            return
        }

        // Verify Overlay permission first
        if (!app.permissionManager.canDrawOverlays()) {
            app.diagnosticLogger.warn("TranslateTileService", "Chưa có quyền Overlay, mở hướng dẫn cấp quyền")
            launchActivityFromTile(app.permissionManager.createOverlaySettingsIntent())
            return
        }

        // Verify offline translation models exist before launching capture
        scope.launch {
            val ready = app.languagePackManager.hasReadyOfflinePair()
            if (!ready) {
                app.diagnosticLogger.warn(
                    "TranslateTileService",
                    "Chưa tải mô hình dịch offline; chuyển hướng người dùng đến màn hình tải mô hình."
                )
                val openModels = Intent(this@TranslateTileService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra(MainActivity.EXTRA_START_ROUTE, "models")
                }
                launchActivityFromTile(openModels)
                return@launch
            }

            // Launch CapturePermissionActivity to obtain a valid MediaProjection token
            val captureIntent = Intent(this@TranslateTileService, CapturePermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            launchActivityFromTile(captureIntent)
        }
    }

    private fun updateTileUi(
        serviceStatus: ServiceStatus,
        hasOverlay: Boolean,
        hasModels: Boolean
    ) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.qs_tile_label)

        when {
            serviceStatus == ServiceStatus.ACTIVE || serviceStatus == ServiceStatus.PAUSED -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.qs_tile_subtitle_active)
                }
            }
            !hasOverlay || !hasModels -> {
                tile.state = Tile.STATE_UNAVAILABLE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.qs_tile_subtitle_unavailable)
                }
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.qs_tile_subtitle_inactive)
                }
            }
        }
        tile.updateTile()
    }

    private fun launchActivityFromTile(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                2026,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
