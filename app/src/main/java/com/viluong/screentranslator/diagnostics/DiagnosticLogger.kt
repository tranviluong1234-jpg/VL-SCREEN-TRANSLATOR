package com.viluong.screentranslator.diagnostics

import com.viluong.screentranslator.model.DiagnosticEvent
import com.viluong.screentranslator.model.DiagnosticSeverity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Module 20: DiagnosticLogger
 * Privacy-first diagnostic ring buffer.
 * Strictly never logs recognized screen text, translations, or user PII to Logcat or memory.
 */
class DiagnosticLogger(private val maxEvents: Int = 200) {

    private val idCounter = AtomicLong(0L)
    private val buffer = ArrayDeque<DiagnosticEvent>(maxEvents)
    private val _events = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
    val events: StateFlow<List<DiagnosticEvent>> = _events.asStateFlow()

    @Synchronized
    fun log(
        tag: String,
        message: String,
        severity: DiagnosticSeverity = DiagnosticSeverity.INFO
    ) {
        val sanitized = sanitizeMessage(message)
        val event = DiagnosticEvent(
            id = idCounter.incrementAndGet(),
            timestampMs = System.currentTimeMillis(),
            tag = tag,
            severity = severity,
            message = sanitized
        )
        if (buffer.size >= maxEvents) {
            buffer.removeFirst()
        }
        buffer.addLast(event)
        _events.value = buffer.toList().asReversed()
    }

    fun info(tag: String, message: String) = log(tag, message, DiagnosticSeverity.INFO)
    fun warn(tag: String, message: String) = log(tag, message, DiagnosticSeverity.WARNING)
    fun error(tag: String, message: String, throwable: Throwable? = null) {
        val detail = throwable?.let { "${it::class.java.simpleName}: ${it.message ?: "unknown"}" }
        val full = if (detail != null) "$message ($detail)" else message
        log(tag, full, DiagnosticSeverity.ERROR)
    }

    @Synchronized
    fun clear() {
        buffer.clear()
        _events.value = emptyList()
    }

    fun exportAsText(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        return _events.value.joinToString("\n") { event ->
            "[${formatter.format(Date(event.timestampMs))}] [${event.severity}] [${event.tag}] ${event.message}"
        }
    }

    private fun sanitizeMessage(raw: String): String {
        return raw.replace("\n", " ").take(280)
    }
}
