package com.viluong.screentranslator.tts

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import com.viluong.screentranslator.model.TranslationOverlayItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Module 16: VietnameseTtsEngine
 * Android TextToSpeech wrapper strictly configured for Vietnamese (vi-VN).
 * - Checks voice availability and exposes guidance if Vietnamese voice data is missing.
 * - Never speaks duplicates, partial/untranslated strings, or when muted.
 * - Stops cleanly when translation session stops.
 */
class VietnameseTtsEngine(
    private val context: Context,
    private val logger: DiagnosticLogger
) : TextToSpeech.OnInitListener {

    data class TtsState(
        val initialized: Boolean = false,
        val vietnameseAvailable: Boolean = false,
        val isSpeaking: Boolean = false,
        val enabled: Boolean = false,
        val statusMessage: String = "Đang khởi tạo giọng đọc Tiếng Việt..."
    )

    private var tts: TextToSpeech? = null
    private val _state = MutableStateFlow(TtsState())
    val state: StateFlow<TtsState> = _state.asStateFlow()

    private var speechRate: Float = 1.0f
    private val spokenSignatures = HashSet<String>()

    @Synchronized
    fun ensureInitialized() {
        if (tts == null) {
            tts = TextToSpeech(context.applicationContext, this)
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            _state.value = _state.value.copy(
                initialized = false,
                vietnameseAvailable = false,
                statusMessage = "Không thể khởi tạo Android TextToSpeech."
            )
            logger.warn("VietnameseTts", "Khởi tạo TTS thất bại (status=$status)")
            return
        }

        val viLocale = Locale("vi", "VN")
        val langResult = tts?.setLanguage(viLocale) ?: TextToSpeech.LANG_NOT_SUPPORTED
        val available = langResult != TextToSpeech.LANG_MISSING_DATA &&
            langResult != TextToSpeech.LANG_NOT_SUPPORTED

        tts?.setSpeechRate(speechRate)
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _state.value = _state.value.copy(isSpeaking = true)
            }

            override fun onDone(utteranceId: String?) {
                _state.value = _state.value.copy(isSpeaking = false)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _state.value = _state.value.copy(isSpeaking = false)
            }
        })

        _state.value = _state.value.copy(
            initialized = true,
            vietnameseAvailable = available,
            statusMessage = if (available) {
                "Giọng đọc Tiếng Việt (vi-VN) đã sẵn sàng"
            } else {
                "Thiết bị chưa cài dữ liệu giọng nói Tiếng Việt"
            }
        )
        logger.info("VietnameseTts", "TTS init: available=$available")
    }

    fun setEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(enabled = enabled)
        if (!enabled) {
            stopSpeaking()
        } else {
            ensureInitialized()
        }
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.6f, 1.8f)
        tts?.setSpeechRate(speechRate)
    }

    fun speakSingle(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        ensureInitialized()
        if (!_state.value.initialized || !_state.value.vietnameseAvailable) return
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "single_${clean.hashCode()}")
    }

    fun speakOrderedItems(items: List<TranslationOverlayItem>, forceReadAll: Boolean = false) {
        if (!_state.value.enabled && !forceReadAll) return
        ensureInitialized()
        if (!_state.value.initialized || !_state.value.vietnameseAvailable) return

        val ordered = items
            .sortedBy { it.readingOrder }
            .filter { it.translatedText.isNotBlank() && it.translatedText != it.sourceText }

        if (ordered.isEmpty()) return

        var firstQueued = forceReadAll
        for (item in ordered) {
            val sig = "${item.sourceLanguage}_${item.translatedText.trim().hashCode()}"
            if (!forceReadAll && !spokenSignatures.add(sig)) {
                continue
            }
            val mode = if (firstQueued) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            firstQueued = false
            tts?.speak(item.translatedText.trim(), mode, null, "item_${item.id}")
        }
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
        _state.value = _state.value.copy(isSpeaking = false)
    }

    fun clearSessionHistory() {
        spokenSignatures.clear()
        stopSpeaking()
    }

    fun createInstallVoiceDataIntent(): Intent {
        return Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun shutdown() {
        stopSpeaking()
        runCatching { tts?.shutdown() }
        tts = null
        spokenSignatures.clear()
        _state.value = TtsState()
    }
}
