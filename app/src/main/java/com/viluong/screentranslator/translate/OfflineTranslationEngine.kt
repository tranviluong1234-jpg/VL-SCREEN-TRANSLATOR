package com.viluong.screentranslator.translate

import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

/**
 * Module 10: OfflineTranslationEngine
 * Strictly on-device offline translation using ML Kit Translation.
 * Target is always Vietnamese. Never sends text over the network and never fakes translations
 * when models are not yet downloaded.
 */
class OfflineTranslationEngine(
    private val languagePackManager: LanguagePackManager,
    private val logger: DiagnosticLogger
) {
    sealed class TranslationOutcome {
        data class Success(val translatedText: String, val latencyMs: Long) : TranslationOutcome()
        data class MissingModel(val missingLanguageCode: String, val message: String) : TranslationOutcome()
        data class UnsupportedLanguage(val languageCode: String, val message: String) : TranslationOutcome()
        data class Failed(val message: String) : TranslationOutcome()
    }

    private val translators = ConcurrentHashMap<String, Translator>()

    suspend fun translateOffline(
        text: String,
        sourceLangTag: String,
        targetLangTag: String = TranslateLanguage.VIETNAMESE
    ): TranslationOutcome {
        val sourceCode = TranslateLanguage.fromLanguageTag(sourceLangTag)
            ?: return TranslationOutcome.UnsupportedLanguage(
                sourceLangTag,
                "Ngôn ngữ '$sourceLangTag' chưa được ML Kit Translation hỗ trợ."
            )

        val targetCode = TranslateLanguage.fromLanguageTag(targetLangTag)
            ?: TranslateLanguage.VIETNAMESE

        if (sourceCode == targetCode) {
            return TranslationOutcome.Success(text, 0L)
        }

        // Strict offline readiness check — never attempt silent network download during translation
        if (!languagePackManager.isModelDownloaded(targetCode)) {
            return TranslationOutcome.MissingModel(
                targetCode,
                "Chưa tải mô hình Tiếng Việt ($targetCode). Vui lòng tải trong mục Tải mô hình dịch."
            )
        }

        if (!languagePackManager.isModelDownloaded(sourceCode)) {
            return TranslationOutcome.MissingModel(
                sourceCode,
                "Chưa tải mô hình ngôn ngữ nguồn ($sourceCode). Vui lòng tải gói ngôn ngữ trước."
            )
        }

        val key = "${sourceCode}_$targetCode"
        val translator = translators.getOrPut(key) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(sourceCode)
                .setTargetLanguage(targetCode)
                .build()
            Translation.getClient(options)
        }

        return try {
            val startMs = System.currentTimeMillis()
            val translated = translator.translate(text).await().trim()
            val elapsed = System.currentTimeMillis() - startMs
            if (translated.isEmpty()) {
                TranslationOutcome.Failed("Kết quả dịch rỗng")
            } else {
                TranslationOutcome.Success(translated, elapsed)
            }
        } catch (t: Throwable) {
            logger.error("OfflineTranslation", "Lỗi dịch offline ($sourceCode -> $targetCode)", t)
            TranslationOutcome.Failed(t.message ?: "Lỗi dịch offline")
        }
    }

    fun close() {
        translators.values.forEach { translator ->
            runCatching { translator.close() }
        }
        translators.clear()
    }
}
