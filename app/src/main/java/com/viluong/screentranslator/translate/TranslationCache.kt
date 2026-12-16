package com.viluong.screentranslator.translate

import android.util.LruCache
import java.util.concurrent.atomic.AtomicInteger

/**
 * Module 12: TranslationCache
 * Thread-safe LRU memory cache keyed by normalized source text, source language, target language,
 * and content revision bucket. Ensures scrolling back to previously seen content renders instantaneously.
 */
class TranslationCache(maxEntries: Int = 1500) {

    data class CacheEntry(
        val translatedText: String,
        val sourceLanguage: String,
        val contentVersion: Long,
        val cachedAtMs: Long
    )

    private val lru = object : LruCache<String, CacheEntry>(maxEntries) {}
    private val hits = AtomicInteger(0)
    private val misses = AtomicInteger(0)

    fun get(sourceText: String, sourceLang: String, targetLang: String): CacheEntry? {
        val key = buildKey(sourceText, sourceLang, targetLang)
        val entry = lru.get(key)
        if (entry != null) {
            hits.incrementAndGet()
        } else {
            misses.incrementAndGet()
        }
        return entry
    }

    fun put(
        sourceText: String,
        sourceLang: String,
        targetLang: String,
        translatedText: String,
        contentVersion: Long
    ) {
        val key = buildKey(sourceText, sourceLang, targetLang)
        lru.put(
            key,
            CacheEntry(
                translatedText = translatedText,
                sourceLanguage = sourceLang,
                contentVersion = contentVersion,
                cachedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun hitRatePercent(): Int {
        val h = hits.get()
        val total = h + misses.get()
        return if (total == 0) 0 else ((h * 100f) / total).toInt()
    }

    fun clear() {
        lru.evictAll()
        hits.set(0)
        misses.set(0)
    }

    private fun buildKey(text: String, sourceLang: String, targetLang: String): String {
        val normalized = text.trim().replace(Regex("\\s+"), " ")
        return "${sourceLang}_${targetLang}_${normalized.hashCode()}_${normalized.length}"
    }
}
