package com.viluong.screentranslator.model

import android.graphics.Rect

enum class ServiceStatus {
    INACTIVE,
    STARTING,
    ACTIVE,
    PAUSED,
    ERROR
}

enum class OcrScript(val displayName: String, val mlKitSupported: Boolean) {
    AUTO("Tự động đa ngôn ngữ", true),
    LATIN("Latin (Anh, Pháp, Đức, Tây Ban Nha...)", true),
    CHINESE("Tiếng Trung (Giản thể & Phồn thể)", true),
    JAPANESE("Tiếng Nhật", true),
    KOREAN("Tiếng Hàn", true),
    DEVANAGARI("Devanagari (Hindi...)", true),
    THAI("Tiếng Thái (Cần OCR bổ sung)", false)
}

enum class OverlayDisplayStyle(val displayName: String) {
    MODE_A_LIQUID_GLASS("Chế độ A — Kính lỏng (Liquid Glass)"),
    MODE_A_ADAPTIVE_TINT("Chế độ A — Lấy mẫu màu nền xung quanh"),
    MODE_A_SOLID_BLOCK("Chế độ A — Che chữ gốc bằng nền đặc")
}

data class OcrBlock(
    val id: String,
    val text: String,
    val boundingBox: Rect,
    val lineCount: Int,
    val readingOrder: Int,
    val scriptHint: OcrScript,
    val averageLineHeightPx: Float = 32f,
    val estimatedBgColor: Int? = null
)

data class DetectedLanguageResult(
    val languageCode: String,
    val confidence: Float,
    val isReliable: Boolean,
    val shouldTranslate: Boolean,
    val skipReason: String? = null
)

data class TranslationOverlayItem(
    val id: String,
    val sourceText: String,
    val translatedText: String,
    val sourceLanguage: String,
    val boundingBox: Rect,
    val readingOrder: Int,
    val averageLineHeightPx: Float = 32f,
    val sampledBgColor: Int? = null,
    val contentVersion: Long,
    val isFromCache: Boolean = false,
    val stableKey: String = "",
    val missedScanCount: Int = 0
)

data class LanguagePackInfo(
    val languageCode: String,
    val displayNameVi: String,
    val ocrSupported: Boolean,
    val ocrNote: String,
    val isDownloaded: Boolean,
    val isDownloading: Boolean = false,
    val errorMessage: String? = null
)

enum class DiagnosticSeverity {
    INFO,
    WARNING,
    ERROR
}

data class DiagnosticEvent(
    val id: Long,
    val timestampMs: Long,
    val tag: String,
    val severity: DiagnosticSeverity,
    val message: String
)

data class UserSettings(
    val targetLanguage: String = "vi",
    val ttsEnabled: Boolean = false,
    val ttsSpeechRate: Float = 1.0f,
    val autoFitFontSize: Boolean = true,
    val overlayTextSizeSp: Float = 14f,
    val overlayBgColorArgb: Int = 0xFFF8FAFF.toInt(),
    val overlayBgAlpha: Float = 0.88f,
    val overlayTextColorArgb: Int = 0xFF1E1B4B.toInt(),
    val overlayStyle: OverlayDisplayStyle = OverlayDisplayStyle.MODE_A_LIQUID_GLASS,
    val preferredOcrScript: OcrScript = OcrScript.AUTO,
    val motionDetectIntervalMs: Long = 180L,
    val scrollSettleDelayMs: Long = 300L,
    val maxConcurrentOcr: Int = 1,
    val batterySaverMode: Boolean = false
)

data class RuntimeSnapshot(
    val serviceStatus: ServiceStatus = ServiceStatus.INACTIVE,
    val mediaProjectionActive: Boolean = false,
    val overlayAttached: Boolean = false,
    val ocrBusy: Boolean = false,
    val activeBlockCount: Int = 0,
    val lastOcrLatencyMs: Long = 0L,
    val lastTranslationLatencyMs: Long = 0L,
    val cacheHitRatePercent: Int = 0,
    val lastStopReason: String? = null,
    val lastError: String? = null
)
