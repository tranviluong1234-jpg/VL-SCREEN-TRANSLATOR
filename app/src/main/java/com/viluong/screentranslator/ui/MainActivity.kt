package com.viluong.screentranslator.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.viluong.screentranslator.ui.theme.ViLuongTheme

/**
 * Module 1: MainActivity
 * Primary Jetpack Compose application entry point.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: TranslatorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialRoute = intent?.getStringExtra(EXTRA_START_ROUTE) ?: "home"
        setContent {
            ViLuongTheme {
                TranslatorAppShell(
                    viewModel = viewModel,
                    initialRoute = initialRoute
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshAllStatus()
    }

    companion object {
        const val EXTRA_START_ROUTE = "extra_start_route"
    }
}
