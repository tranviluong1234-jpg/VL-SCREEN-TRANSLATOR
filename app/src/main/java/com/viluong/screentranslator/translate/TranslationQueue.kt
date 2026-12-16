package com.viluong.screentranslator.translate

import com.viluong.screentranslator.data.TranslationHistoryRepository
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import com.viluong.screentranslator.model.OcrBlock
import com.viluong.screentranslator.model.TranslationOverlayItem
import com.viluong.screentranslator.ocr.ChangeDetectionEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Module 11: TranslationQueue
 * Bounded concurrent translation dispatcher with TranslationCache lookup and Room history recording.
 * Prevents unbounded queue growth during rapid user scrolling.
 */
class TranslationQueue(
    private val translationEngine: OfflineTranslationEngine,
    private val cache: TranslationCache,
    private val historyRepository: TranslationHistoryRepository,
    private val logger: DiagnosticLogger,
    maxConcurrentTranslations: Int = 2,
    private val maxBatchSize: Int = 24
) {
    data class BatchResult(
        val items: List<TranslationOverlayItem>,
        val missingModelLanguage: String? = null,
        val lastLatencyMs: Long = 0L
    )

    private val semaphore = Semaphore(maxConcurrentTranslations.coerceIn(1, 3))

    suspend fun processBlocks(
        requests: List<Pair<OcrBlock, String>>,
        targetLang: String,
        contentVersion: Long
    ): BatchResult = coroutineScope {
        if (requests.isEmpty()) {
            return@coroutineScope BatchResult(emptyList())
        }

        // Enforce bounded queue: prioritize the first [maxBatchSize] viewport-sorted items
        val boundedRequests = requests.take(maxBatchSize)
        var missingModel: String? = null
        var maxLatency = 0L

        val deferred = boundedRequests.map { (block, sourceLang) ->
            async {
                val cached = cache.get(block.text, sourceLang, targetLang)
                if (cached != null) {
                    return@async TranslationOverlayItem(
                        id = block.id,
                        sourceText = block.text,
                        translatedText = cached.translatedText,
                        sourceLanguage = sourceLang,
                        boundingBox = block.boundingBox,
                        readingOrder = block.readingOrder,
                        averageLineHeightPx = block.averageLineHeightPx,
                        sampledBgColor = block.estimatedBgColor,
                        contentVersion = contentVersion,
                        isFromCache = true,
                        stableKey = ChangeDetectionEngine.computeStableKey(block.text, block.boundingBox)
                    )
                }

                semaphore.withPermit {
                    when (val outcome = translationEngine.translateOffline(block.text, sourceLang, targetLang)) {
                        is OfflineTranslationEngine.TranslationOutcome.Success -> {
                            if (outcome.latencyMs > maxLatency) {
                                maxLatency = outcome.latencyMs
                            }
                            cache.put(
                                sourceText = block.text,
                                sourceLang = sourceLang,
                                targetLang = targetLang,
                                translatedText = outcome.translatedText,
                                contentVersion = contentVersion
                            )
                            historyRepository.recordIfNew(
                                sourceText = block.text,
                                translatedText = outcome.translatedText,
                                sourceLang = sourceLang,
                                targetLang = targetLang
                            )
                            TranslationOverlayItem(
                                id = block.id,
                                sourceText = block.text,
                                translatedText = outcome.translatedText,
                                sourceLanguage = sourceLang,
                                boundingBox = block.boundingBox,
                                readingOrder = block.readingOrder,
                                averageLineHeightPx = block.averageLineHeightPx,
                                sampledBgColor = block.estimatedBgColor,
                                contentVersion = contentVersion,
                                isFromCache = false,
                                stableKey = ChangeDetectionEngine.computeStableKey(block.text, block.boundingBox)
                            )
                        }
                        is OfflineTranslationEngine.TranslationOutcome.MissingModel -> {
                            missingModel = outcome.missingLanguageCode
                            logger.warn("TranslationQueue", outcome.message)
                            null
                        }
                        is OfflineTranslationEngine.TranslationOutcome.UnsupportedLanguage -> {
                            logger.warn("TranslationQueue", outcome.message)
                            null
                        }
                        is OfflineTranslationEngine.TranslationOutcome.Failed -> {
                            logger.warn("TranslationQueue", outcome.message)
                            null
                        }
                    }
                }
            }
        }

        val completed = deferred.awaitAll().filterNotNull()
        BatchResult(
            items = completed,
            missingModelLanguage = missingModel,
            lastLatencyMs = maxLatency
        )
    }
}
