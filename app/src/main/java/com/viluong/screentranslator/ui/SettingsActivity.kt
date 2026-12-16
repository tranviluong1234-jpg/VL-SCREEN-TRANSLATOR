package com.viluong.screentranslator.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.viluong.screentranslator.ui.theme.ViLuongTheme

/**
 * Module 2: SettingsActivity
 * Dedicated Compose settings entry point launched from FloatingControlPanel
 * or long-pressing the Quick Settings Tile (ACTION_QS_TILE_PREFERENCES).
 */
class SettingsActivity : ComponentActivity() {

    private val viewModel: TranslatorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ViLuongTheme {
                TranslatorAppShell(
                    viewModel = viewModel,
                    initialRoute = "display"
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshAllStatus()
    }
}
