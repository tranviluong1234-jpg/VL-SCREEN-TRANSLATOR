package com.viluong.screentranslator.translate

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import com.viluong.screentranslator.model.LanguagePackInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/**
 * Module 17: LanguagePackManager
 * Manages on-device ML Kit offline translation models.
 * Never reports offline readiness unless the model is physically verified on disk.
 */
class LanguagePackManager(
    private val context: Context,
    private val logger: DiagnosticLogger
) {
    private val modelManager = RemoteModelManager.getInstance()

    private val supportedPacks = listOf(
        PackSpec(TranslateLanguage.VIETNAMESE, "Tiếng Việt (Đích bắt buộc)", true, "Ngôn ngữ đích"),
        PackSpec(TranslateLanguage.ENGLISH, "Tiếng Anh (English)", true, "OCR Latin hỗ trợ đầy đủ"),
        PackSpec(TranslateLanguage.CHINESE, "Tiếng Trung (Giản thể & Phồn thể)", true, "OCR Chinese v2 hỗ trợ"),
        PackSpec(TranslateLanguage.JAPANESE, "Tiếng Nhật (日本語)", true, "OCR Japanese v2 hỗ trợ"),
        PackSpec(TranslateLanguage.KOREAN, "Tiếng Hàn (한국어)", true, "OCR Korean v2 hỗ trợ"),
        PackSpec(TranslateLanguage.FRENCH, "Tiếng Pháp (Français)", true, "OCR Latin hỗ trợ"),
        PackSpec(TranslateLanguage.GERMAN, "Tiếng Đức (Deutsch)", true, "OCR Latin hỗ trợ"),
        PackSpec(TranslateLanguage.SPANISH, "Tiếng Tây Ban Nha (Español)", true, "OCR Latin hỗ trợ"),
        PackSpec(TranslateLanguage.RUSSIAN, "Tiếng Nga (Русский)", false, "Cần OCR Cyrillic bổ sung"),
        PackSpec(TranslateLanguage.THAI, "Tiếng Thái (ไทย)", false, "ML Kit OCR chưa hỗ trợ chữ Thái offline")
    )

    private data class PackSpec(
        val code: String,
        val displayName: String,
        val ocrSupported: Boolean,
        val ocrNote: String
    )

    private val _packs = MutableStateFlow<List<LanguagePackInfo>>(emptyList())
    val packs: StateFlow<List<LanguagePackInfo>> = _packs.asStateFlow()

    private val downloadingSet = mutableSetOf<String>()

    suspend fun refreshStatus(): List<LanguagePackInfo> {
        return try {
            val downloadedModels = modelManager.getDownloadedModels(TranslateRemoteModel::class.java).await()
            val downloadedCodes = downloadedModels.map { it.language }.toSet()

            val updated = supportedPacks.map { spec ->
                LanguagePackInfo(
                    languageCode = spec.code,
                    displayNameVi = spec.displayName,
                    ocrSupported = spec.ocrSupported,
                    ocrNote = spec.ocrNote,
                    isDownloaded = spec.code in downloadedCodes,
                    isDownloading = spec.code in downloadingSet
                )
            }
            _packs.value = updated
            updated
        } catch (t: Throwable) {
            logger.error("LanguagePackManager", "Không thể kiểm tra danh sách mô hình đã tải", t)
            _packs.value
        }
    }

    suspend fun isModelDownloaded(languageCode: String): Boolean {
        val mlKitCode = TranslateLanguage.fromLanguageTag(languageCode) ?: return false
        return try {
            val model = TranslateRemoteModel.Builder(mlKitCode).build()
            modelManager.isModelDownloaded(model).await()
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Checks whether the mandatory Vietnamese target model and at least one source model are downloaded.
     */
    suspend fun hasReadyOfflinePair(): Boolean {
        if (!isModelDownloaded(TranslateLanguage.VIETNAMESE)) return false
        val packsList = refreshStatus()
        return packsList.any { it.languageCode != TranslateLanguage.VIETNAMESE && it.isDownloaded }
    }

    suspend fun downloadModel(languageCode: String, requireWifi: Boolean = false): Result<Unit> {
        val mlKitCode = TranslateLanguage.fromLanguageTag(languageCode)
            ?: return Result.failure(IllegalArgumentException("Ngôn ngữ không được ML Kit hỗ trợ: $languageCode"))

        if (!hasInternetConnection()) {
            val msg = "Không có kết nối Internet để tải gói ngôn ngữ $languageCode."
            logger.warn("LanguagePackManager", msg)
            updatePackError(languageCode, msg)
            return Result.failure(IllegalStateException(msg))
        }

        downloadingSet.add(languageCode)
        refreshStatus()

        return try {
            val model = TranslateRemoteModel.Builder(mlKitCode).build()
            val conditionsBuilder = DownloadConditions.Builder()
            if (requireWifi) {
                conditionsBuilder.requireWifi()
            }
            logger.info("LanguagePackManager", "Bắt đầu tải mô hình ngôn ngữ: $languageCode")
            modelManager.download(model, conditionsBuilder.build()).await()
            downloadingSet.remove(languageCode)
            refreshStatus()
            logger.info("LanguagePackManager", "Tải thành công mô hình: $languageCode")
            Result.success(Unit)
        } catch (t: Throwable) {
            downloadingSet.remove(languageCode)
            val errMsg = "Tải mô hình $languageCode thất bại: ${t.message ?: "Lỗi mạng"}"
            logger.error("LanguagePackManager", errMsg, t)
            refreshStatus()
            updatePackError(languageCode, errMsg)
            Result.failure(t)
        }
    }

    suspend fun deleteModel(languageCode: String): Result<Unit> {
        val mlKitCode = TranslateLanguage.fromLanguageTag(languageCode)
            ?: return Result.failure(IllegalArgumentException("Mã ngôn ngữ không hợp lệ: $languageCode"))
        return try {
            val model = TranslateRemoteModel.Builder(mlKitCode).build()
            modelManager.deleteDownloadedModel(model).await()
            refreshStatus()
            logger.info("LanguagePackManager", "Đã xóa mô hình không sử dụng: $languageCode")
            Result.success(Unit)
        } catch (t: Throwable) {
            logger.error("LanguagePackManager", "Lỗi xóa mô hình $languageCode", t)
            Result.failure(t)
        }
    }

    private fun updatePackError(languageCode: String, error: String) {
        _packs.value = _packs.value.map { pack ->
            if (pack.languageCode == languageCode) pack.copy(errorMessage = error, isDownloading = false)
            else pack
        }
    }

    private fun hasInternetConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
