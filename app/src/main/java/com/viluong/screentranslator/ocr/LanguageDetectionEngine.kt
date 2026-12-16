package com.viluong.screentranslator.ocr

import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.languageid.LanguageIdentifier
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import com.viluong.screentranslator.model.DetectedLanguageResult
import kotlinx.coroutines.tasks.await

/**
 * Module 9: LanguageDetectionEngine
 * Per-block offline language detection using ML Kit Language Identification.
 * Filters out pure numbers/symbols, short noise, already-Vietnamese text, and low-confidence blocks.
 */
class LanguageDetectionEngine(private val logger: DiagnosticLogger) {

    private val identifier: LanguageIdentifier by lazy {
        LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder()
                .setConfidenceThreshold(0.45f)
                .build()
        )
    }

    suspend fun detectForBlock(text: String, targetLang: String = "vi"): DetectedLanguageResult {
        val cleaned = text.trim()
        if (cleaned.length < 2) {
            return DetectedLanguageResult(
                languageCode = "und",
                confidence = 0f,
                isReliable = false,
                shouldTranslate = false,
                skipReason = "Đoạn quá ngắn"
            )
        }

        if (isPurelyNumericOrSymbols(cleaned)) {
            return DetectedLanguageResult(
                languageCode = "und",
                confidence = 1f,
                isReliable = true,
                shouldTranslate = false,
                skipReason = "Chỉ chứa số/ký hiệu"
            )
        }

        return try {
            val candidates = identifier.identifyPossibleLanguages(cleaned).await()
            val top = candidates.firstOrNull()
            val code = top?.languageTag ?: LanguageIdentifier.UNDETERMINED_LANGUAGE_TAG
            val confidence = top?.confidence ?: 0f

            if (code == LanguageIdentifier.UNDETERMINED_LANGUAGE_TAG) {
                val heuristic = inferFallbackScriptLanguage(cleaned)
                if (heuristic != null) {
                    return DetectedLanguageResult(
                        languageCode = heuristic,
                        confidence = 0.55f,
                        isReliable = false,
                        shouldTranslate = heuristic != targetLang
                    )
                }
                return DetectedLanguageResult(
                    languageCode = "und",
                    confidence = confidence,
                    isReliable = false,
                    shouldTranslate = false,
                    skipReason = "Không xác định được ngôn ngữ"
                )
            }

            // Normalize Chinese variants (zh-Latn / zh-Hans / zh-Hant -> zh)
            val normalizedCode = when {
                code.startsWith("zh") -> "zh"
                else -> code
            }

            if (normalizedCode == targetLang || (normalizedCode == "vi") || hasStrongVietnameseDiacritics(cleaned)) {
                return DetectedLanguageResult(
                    languageCode = "vi",
                    confidence = confidence,
                    isReliable = true,
                    shouldTranslate = false,
                    skipReason = "Đã là tiếng Việt"
                )
            }

            DetectedLanguageResult(
                languageCode = normalizedCode,
                confidence = confidence,
                isReliable = confidence >= 0.55f,
                shouldTranslate = true
            )
        } catch (t: Throwable) {
            logger.error("LanguageDetection", "Lỗi nhận diện ngôn ngữ đoạn văn bản", t)
            DetectedLanguageResult(
                languageCode = "und",
                confidence = 0f,
                isReliable = false,
                shouldTranslate = false,
                skipReason = "Lỗi Language ID"
            )
        }
    }

    private fun isPurelyNumericOrSymbols(text: String): Boolean {
        val hasLetter = text.any { it.isLetter() }
        if (!hasLetter) return true
        // Skip very short 2-3 char uppercase acronyms/timestamps like "12:30 PM" or "OK"
        val letterCount = text.count { it.isLetter() }
        return letterCount < 2
    }

    private fun hasStrongVietnameseDiacritics(text: String): Boolean {
        val vietnameseChars = "ăâđêôơưĂÂĐÊÔƠƯàáảãạằắẳẵặầấẩẫậèéẻẽẹềếểễệìíỉĩịòóỏõọồốổỗộờớởỡợùúủũụừứửữựỳýỷỹỵ"
        val matches = text.count { it in vietnameseChars }
        return matches >= 2
    }

    private fun inferFallbackScriptLanguage(text: String): String? {
        var cjk = 0
        var kana = 0
        var hangul = 0
        var latin = 0
        for (ch in text) {
            when {
                ch in '\u3040'..'\u30FF' -> kana++
                ch in '\u4E00'..'\u9FFF' -> cjk++
                ch in '\uAC00'..'\uD7AF' -> hangul++
                ch in 'A'..'Z' || ch in 'a'..'z' -> latin++
            }
        }
        return when {
            kana > 0 -> "ja"
            hangul > 0 -> "ko"
            cjk > 0 -> "zh"
            latin >= 3 -> "en"
            else -> null
        }
    }

    fun close() {
        runCatching { identifier.close() }
    }
}
