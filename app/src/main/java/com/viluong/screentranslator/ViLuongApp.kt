package com.viluong.screentranslator

import android.app.Application
import com.viluong.screentranslator.capture.ScreenFrameProcessor
import com.viluong.screentranslator.data.AppDatabase
import com.viluong.screentranslator.data.TranslationHistoryRepository
import com.viluong.screentranslator.data.UserPreferencesStore
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import com.viluong.screentranslator.ocr.ChangeDetectionEngine
import com.viluong.screentranslator.ocr.LanguageDetectionEngine
import com.viluong.screentranslator.ocr.TextRecognitionEngine
import com.viluong.screentranslator.overlay.OverlayManager
import com.viluong.screentranslator.permissions.PermissionManager
import com.viluong.screentranslator.translate.LanguagePackManager
import com.viluong.screentranslator.translate.OfflineTranslationEngine
import com.viluong.screentranslator.translate.TranslationCache
import com.viluong.screentranslator.translate.TranslationQueue
import com.viluong.screentranslator.tts.VietnameseTtsEngine

/**
 * Single authoritative dependency container for the entire application.
 * Guarantees there is strictly one OCR engine, one Translation engine,
 * one TTS engine, and one OverlayManager across Activities and Services.
 */
class ViLuongApp : Application() {

    lateinit var diagnosticLogger: DiagnosticLogger
        private set
    lateinit var permissionManager: PermissionManager
        private set
    lateinit var preferencesStore: UserPreferencesStore
        private set
    lateinit var historyRepository: TranslationHistoryRepository
        private set
    lateinit var languagePackManager: LanguagePackManager
        private set
    lateinit var textRecognitionEngine: TextRecognitionEngine
        private set
    lateinit var languageDetectionEngine: LanguageDetectionEngine
        private set
    lateinit var offlineTranslationEngine: OfflineTranslationEngine
        private set
    lateinit var translationCache: TranslationCache
        private set
    lateinit var translationQueue: TranslationQueue
        private set
    lateinit var changeDetectionEngine: ChangeDetectionEngine
        private set
    lateinit var screenFrameProcessor: ScreenFrameProcessor
        private set
    lateinit var overlayManager: OverlayManager
        private set
    lateinit var ttsEngine: VietnameseTtsEngine
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        diagnosticLogger = DiagnosticLogger()
        permissionManager = PermissionManager(this)
        preferencesStore = UserPreferencesStore(this)

        val database = AppDatabase.getInstance(this)
        historyRepository = TranslationHistoryRepository(database.translationHistoryDao())

        languagePackManager = LanguagePackManager(this, diagnosticLogger)
        textRecognitionEngine = TextRecognitionEngine(diagnosticLogger)
        languageDetectionEngine = LanguageDetectionEngine(diagnosticLogger)
        offlineTranslationEngine = OfflineTranslationEngine(languagePackManager, diagnosticLogger)
        translationCache = TranslationCache(maxEntries = 1500)
        translationQueue = TranslationQueue(
            translationEngine = offlineTranslationEngine,
            cache = translationCache,
            historyRepository = historyRepository,
            logger = diagnosticLogger
        )
        changeDetectionEngine = ChangeDetectionEngine(diagnosticLogger)
        screenFrameProcessor = ScreenFrameProcessor(diagnosticLogger)
        ttsEngine = VietnameseTtsEngine(this, diagnosticLogger)
        overlayManager = OverlayManager(
            context = this,
            ttsEngine = ttsEngine,
            logger = diagnosticLogger
        )
    }

    companion object {
        @Volatile
        lateinit var instance: ViLuongApp
            private set
    }
}
