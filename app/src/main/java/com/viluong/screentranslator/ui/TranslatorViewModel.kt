package com.viluong.screentranslator.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.viluong.screentranslator.ViLuongApp
import com.viluong.screentranslator.capture.CapturePermissionActivity
import com.viluong.screentranslator.capture.ScreenCaptureService
import com.viluong.screentranslator.data.TranslationHistoryEntity
import com.viluong.screentranslator.model.DiagnosticEvent
import com.viluong.screentranslator.model.LanguagePackInfo
import com.viluong.screentranslator.model.RuntimeSnapshot
import com.viluong.screentranslator.model.ServiceStatus
import com.viluong.screentranslator.model.UserSettings
import com.viluong.screentranslator.tts.VietnameseTtsEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TranslatorViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ViLuongApp

    val settings: StateFlow<UserSettings> = app.preferencesStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserSettings()
    )

    val runtimeSnapshot: StateFlow<RuntimeSnapshot> = ScreenCaptureService.snapshot
    val languagePacks: StateFlow<List<LanguagePackInfo>> = app.languagePackManager.packs
    val networkConnected: StateFlow<Boolean> = app.languagePackManager.networkConnected
    val diagnosticEvents: StateFlow<List<DiagnosticEvent>> = app.diagnosticLogger.events
    val ttsState: StateFlow<VietnameseTtsEngine.TtsState> = app.ttsEngine.state

    private val _modelSearchQuery = MutableStateFlow("")
    val modelSearchQuery: StateFlow<String> = _modelSearchQuery.asStateFlow()

    val filteredLanguagePacks: StateFlow<List<LanguagePackInfo>> = combine(
        app.languagePackManager.packs,
        _modelSearchQuery
    ) { packs, query ->
        val q = query.trim().lowercase()
        if (q.isEmpty()) packs
        else packs.filter {
            it.displayNameVi.lowercase().contains(q) ||
                it.languageCode.lowercase().contains(q) ||
                it.ocrNote.lowercase().contains(q)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _bundleDownloading = MutableStateFlow(false)
    val bundleDownloading: StateFlow<Boolean> = _bundleDownloading.asStateFlow()

    private val _historyQuery = MutableStateFlow("")
    val historyQuery: StateFlow<String> = _historyQuery.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val historyItems: StateFlow<List<TranslationHistoryEntity>> = _historyQuery
        .flatMapLatest { query ->
            if (query.isBlank()) app.historyRepository.observeRecent()
            else app.historyRepository.search(query.trim())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _permissionState = MutableStateFlow(readPermissions())
    val permissionState: StateFlow<PermissionStatusUi> = _permissionState.asStateFlow()

    private val _actionFeedback = MutableStateFlow<String?>(null)
    val actionFeedback: StateFlow<String?> = _actionFeedback.asStateFlow()

    data class PermissionStatusUi(
        val canDrawOverlays: Boolean,
        val hasNotifications: Boolean,
        val ignoringBatteryOpt: Boolean,
        val networkAvailable: Boolean,
        val isHonorDevice: Boolean
    )

    init {
        refreshAllStatus()
        app.ttsEngine.ensureInitialized()
    }

    fun refreshAllStatus() {
        _permissionState.value = readPermissions()
        viewModelScope.launch {
            app.languagePackManager.refreshStatus()
        }
    }

    private fun readPermissions(): PermissionStatusUi {
        val pm = app.permissionManager
        return PermissionStatusUi(
            canDrawOverlays = pm.canDrawOverlays(),
            hasNotifications = pm.hasNotificationPermission(),
            ignoringBatteryOpt = pm.isIgnoringBatteryOptimizations(),
            networkAvailable = pm.isNetworkAvailable(),
            isHonorDevice = pm.isHonorOrMagicOsDevice()
        )
    }

    fun toggleTranslationSession() {
        val current = runtimeSnapshot.value.serviceStatus
        if (current == ServiceStatus.ACTIVE || current == ServiceStatus.PAUSED) {
            ScreenCaptureService.sendStopCommand(app)
            return
        }

        if (!app.permissionManager.canDrawOverlays()) {
            _actionFeedback.value = "Cần cấp quyền Hiển thị trên ứng dụng khác (Overlay) trước khi bắt đầu."
            app.startActivity(app.permissionManager.createOverlaySettingsIntent())
            return
        }

        viewModelScope.launch {
            val modelsReady = app.languagePackManager.hasReadyOfflinePair()
            if (!modelsReady) {
                _actionFeedback.value = "Chưa tải mô hình Tiếng Việt và ít nhất 1 ngôn ngữ nguồn. Hãy tải gói ngôn ngữ trước."
                return@launch
            }
            val captureIntent = Intent(app, CapturePermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(captureIntent)
        }
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            app.preferencesStore.update(transform)
        }
    }

    fun setModelSearchQuery(query: String) {
        _modelSearchQuery.value = query
    }

    fun downloadLanguageModel(code: String) {
        viewModelScope.launch {
            val res = app.languagePackManager.downloadModel(code, requireWifi = false)
            res.onSuccess {
                _actionFeedback.value = "Đã tải xong gói ngôn ngữ '$code' để dịch offline."
            }.onFailure { err ->
                _actionFeedback.value = err.message ?: "Không thể tải gói ngôn ngữ '$code'."
            }
        }
    }

    fun downloadEssentialBundle() {
        if (_bundleDownloading.value) return
        viewModelScope.launch {
            _bundleDownloading.value = true
            try {
                val res = app.languagePackManager.downloadEssentialBundle()
                res.onSuccess { count ->
                    _actionFeedback.value = "Đã sẵn sàng $count/5 gói ngôn ngữ thiết yếu (Việt, Anh, Trung, Nhật, Hàn)."
                }.onFailure { err ->
                    _actionFeedback.value = err.message ?: "Tải bộ ngôn ngữ thiết yếu thất bại."
                }
            } finally {
                _bundleDownloading.value = false
            }
        }
    }

    fun deleteLanguageModel(code: String) {
        viewModelScope.launch {
            val res = app.languagePackManager.deleteModel(code)
            res.onSuccess {
                _actionFeedback.value = "Đã xóa mô hình '$code'."
            }.onFailure { err ->
                _actionFeedback.value = err.message ?: "Không thể xóa mô hình '$code'."
            }
        }
    }

    fun setHistoryQuery(query: String) {
        _historyQuery.value = query
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { app.historyRepository.deleteById(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { app.historyRepository.clearAll() }
    }

    fun speakText(text: String) {
        app.ttsEngine.speakSingle(text)
    }

    fun openInstallTtsVoice() {
        runCatching { app.startActivity(app.ttsEngine.createInstallVoiceDataIntent()) }
            .onFailure { _actionFeedback.value = "Không mở được trình cài đặt giọng nói của thiết bị." }
    }

    fun openOverlaySettings() {
        app.startActivity(app.permissionManager.createOverlaySettingsIntent())
    }

    fun openBatteryOptimizationSettings() {
        runCatching { app.startActivity(app.permissionManager.createBatteryOptimizationIntent()) }
            .onFailure { app.startActivity(app.permissionManager.createAppDetailsIntent()) }
    }

    fun openAppDetailsSettings() {
        app.startActivity(app.permissionManager.createAppDetailsIntent())
    }

    fun clearDiagnostics() {
        app.diagnosticLogger.clear()
    }

    fun exportDiagnosticsText(): String = app.diagnosticLogger.exportAsText()

    fun clearFeedback() {
        _actionFeedback.value = null
    }
}
