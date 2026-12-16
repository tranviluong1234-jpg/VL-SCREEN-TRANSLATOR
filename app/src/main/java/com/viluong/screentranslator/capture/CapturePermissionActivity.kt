package com.viluong.screentranslator.capture

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.viluong.screentranslator.ViLuongApp

/**
 * Module 4: CapturePermissionActivity
 * Transparent single-session Activity launched from Quick Settings Tile or MainActivity
 * to obtain a fresh MediaProjection consent token (compliant with Android 14+ single-use rules)
 * and forward it immediately to ScreenCaptureService.
 */
class CapturePermissionActivity : ComponentActivity() {

    private val app: ViLuongApp by lazy { application as ViLuongApp }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        launchMediaProjectionPrompt()
    }

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            app.diagnosticLogger.info("CapturePermission", "Người dùng đã cấp quyền MediaProjection")
            val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_START
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
        } else {
            app.diagnosticLogger.warn("CapturePermission", "Người dùng từ chối quyền chụp màn hình")
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!app.permissionManager.canDrawOverlays()) {
            app.diagnosticLogger.warn("CapturePermission", "Thiếu quyền Overlay trước khi xin MediaProjection")
            startActivity(app.permissionManager.createOverlaySettingsIntent())
            finish()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !app.permissionManager.hasNotificationPermission()
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchMediaProjectionPrompt()
        }
    }

    private fun launchMediaProjectionPrompt() {
        val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mpManager.createScreenCaptureIntent())
    }
}
