package com.viluong.screentranslator.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.viluong.screentranslator.ui.screens.AboutScreen
import com.viluong.screentranslator.ui.screens.DiagnosticsScreen
import com.viluong.screentranslator.ui.screens.DisplaySettingsScreen
import com.viluong.screentranslator.ui.screens.HistoryScreen
import com.viluong.screentranslator.ui.screens.HomeScreen
import com.viluong.screentranslator.ui.screens.LanguagesScreen
import com.viluong.screentranslator.ui.screens.ModelsScreen
import com.viluong.screentranslator.ui.screens.OverlayBackgroundSettingsScreen
import com.viluong.screentranslator.ui.screens.PermissionsScreen
import com.viluong.screentranslator.ui.screens.TextSizeSettingsScreen
import com.viluong.screentranslator.ui.screens.TtsSettingsScreen
import com.viluong.screentranslator.ui.theme.LiquidGlassBackdrop

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslatorAppShell(
    viewModel: TranslatorViewModel,
    initialRoute: String = "home"
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsState()
    val snapshot by viewModel.runtimeSnapshot.collectAsState()
    val permissions by viewModel.permissionState.collectAsState()
    val filteredPacks by viewModel.filteredLanguagePacks.collectAsState()
    val allPacks by viewModel.languagePacks.collectAsState()
    val networkConnected by viewModel.networkConnected.collectAsState()
    val modelSearchQuery by viewModel.modelSearchQuery.collectAsState()
    val bundleDownloading by viewModel.bundleDownloading.collectAsState()
    val history by viewModel.historyItems.collectAsState()
    val historyQuery by viewModel.historyQuery.collectAsState()
    val events by viewModel.diagnosticEvents.collectAsState()
    val ttsState by viewModel.ttsState.collectAsState()
    val feedback by viewModel.actionFeedback.collectAsState()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: initialRoute
    val topRoutes = setOf("home", "models", "display", "history")

    LaunchedEffect(feedback) {
        feedback?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearFeedback()
        }
    }

    LiquidGlassBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (currentRoute !in topRoutes) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color(0x40070D1A),
                            titleContentColor = Color(0xFFF8FAFC),
                            navigationIconContentColor = Color(0xFFF8FAFC)
                        ),
                        title = { Text("Vĩ Lương Screen Translator") },
                        navigationIcon = {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                            }
                        }
                    )
                }
            },
            bottomBar = {
                val navShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(navShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x30FFFFFF), Color(0x4D070D1A))
                            )
                        )
                        .border(1.dp, Color(0x4DFFFFFF), navShape)
                        .navigationBarsPadding()
                ) {
                    NavigationBar(containerColor = Color.Transparent) {
                        val itemColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFF38BDF8),
                            selectedTextColor = Color(0xFF38BDF8),
                            indicatorColor = Color(0x2B38BDF8),
                            unselectedIconColor = Color(0xFFCBD5E1),
                            unselectedTextColor = Color(0xFFCBD5E1)
                        )
                        NavigationBarItem(
                            selected = currentRoute == "home",
                            onClick = { navController.navigate("home") { launchSingleTop = true } },
                            icon = { Icon(Icons.Filled.Home, contentDescription = "Trang chủ") },
                            label = { Text("Trang chủ") },
                            colors = itemColors
                        )
                        NavigationBarItem(
                            selected = currentRoute == "models",
                            onClick = { navController.navigate("models") { launchSingleTop = true } },
                            icon = { Icon(Icons.Filled.Translate, contentDescription = "Mô hình") },
                            label = { Text("Mô hình") },
                            colors = itemColors
                        )
                        NavigationBarItem(
                            selected = currentRoute == "display",
                            onClick = { navController.navigate("display") { launchSingleTop = true } },
                            icon = { Icon(Icons.Filled.Settings, contentDescription = "Cài đặt") },
                            label = { Text("Cài đặt") },
                            colors = itemColors
                        )
                        NavigationBarItem(
                            selected = currentRoute == "history",
                            onClick = { navController.navigate("history") { launchSingleTop = true } },
                            icon = { Icon(Icons.Filled.History, contentDescription = "Lịch sử") },
                            label = { Text("Lịch sử") },
                            colors = itemColors
                        )
                    }
                }
            }
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = initialRoute,
                modifier = Modifier.padding(padding)
            ) {
                composable("home") {
                    HomeScreen(
                        snapshot = snapshot,
                        permissions = permissions,
                        packs = allPacks,
                        settings = settings,
                        onToggleService = { viewModel.toggleTranslationSession() },
                        onNavigate = { route -> navController.navigate(route) }
                    )
                }
                composable("permissions") {
                    PermissionsScreen(
                        permissions = permissions,
                        onRequestOverlay = { viewModel.openOverlaySettings() },
                        onRequestBattery = { viewModel.openBatteryOptimizationSettings() },
                        onOpenAppDetails = { viewModel.openAppDetailsSettings() },
                        onRefresh = { viewModel.refreshAllStatus() }
                    )
                }
                composable("languages") {
                    LanguagesScreen(
                        settings = settings,
                        onSelectScript = { script ->
                            viewModel.updateSettings { it.copy(preferredOcrScript = script) }
                        }
                    )
                }
                composable("models") {
                    ModelsScreen(
                        packs = filteredPacks,
                        searchQuery = modelSearchQuery,
                        networkAvailable = networkConnected || permissions.networkAvailable,
                        bundleDownloading = bundleDownloading,
                        onSearchQueryChange = { viewModel.setModelSearchQuery(it) },
                        onDownloadEssentialBundle = { viewModel.downloadEssentialBundle() },
                        onDownload = { code -> viewModel.downloadLanguageModel(code) },
                        onDelete = { code -> viewModel.deleteLanguageModel(code) },
                        onRefresh = { viewModel.refreshAllStatus() }
                    )
                }
                composable("display") {
                    DisplaySettingsScreen(
                        settings = settings,
                        onUpdateSettings = { transform -> viewModel.updateSettings(transform) }
                    )
                }
                composable("text_size") {
                    TextSizeSettingsScreen(
                        settings = settings,
                        onUpdateSettings = { transform -> viewModel.updateSettings(transform) }
                    )
                }
                composable("overlay_bg") {
                    OverlayBackgroundSettingsScreen(
                        settings = settings,
                        onUpdateSettings = { transform -> viewModel.updateSettings(transform) }
                    )
                }
                composable("tts") {
                    TtsSettingsScreen(
                        settings = settings,
                        ttsState = ttsState,
                        onUpdateSettings = { transform -> viewModel.updateSettings(transform) },
                        onTestSpeak = {
                            viewModel.speakText("Xin chào, Vĩ Lương Screen Translator đã sẵn sàng đọc bản dịch Tiếng Việt.")
                        },
                        onInstallVoiceData = { viewModel.openInstallTtsVoice() }
                    )
                }
                composable("history") {
                    HistoryScreen(
                        items = history,
                        query = historyQuery,
                        onQueryChange = { viewModel.setHistoryQuery(it) },
                        onSpeak = { viewModel.speakText(it) },
                        onDeleteItem = { viewModel.deleteHistoryItem(it) },
                        onClearAll = { viewModel.clearHistory() }
                    )
                }
                composable("diagnostics") {
                    DiagnosticsScreen(
                        snapshot = snapshot,
                        events = events,
                        onExportText = { viewModel.exportDiagnosticsText() },
                        onClear = { viewModel.clearDiagnostics() }
                    )
                }
                composable("about") {
                    AboutScreen()
                }
            }
        }
    }
}
