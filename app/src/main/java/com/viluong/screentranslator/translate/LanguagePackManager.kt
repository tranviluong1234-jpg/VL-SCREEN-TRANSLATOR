package com.viluong.screentranslator.translate

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.viluong.screentranslator.diagnostics.DiagnosticLogger
import com.viluong.screentranslator.model.LanguagePackInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Collections

/**
 * Module 17: LanguagePackManager
 * Manages all 59 on-device ML Kit offline translation models.
 * Fixes download failures caused by strict NET_CAPABILITY_VALIDATED checks,
 * supports live network state observation, concurrent/batch downloads, and clear error reporting.
 */
class LanguagePackManager(
    private val context: Context,
    private val logger: DiagnosticLogger
) {
    private val modelManager = RemoteModelManager.getInstance()

    private data class PackSpec(
        val code: String,
        val displayName: String,
        val ocrSupported: Boolean,
        val ocrNote: String,
        val popularOrder: Int = 99
    )

    private val supportedPacks: List<PackSpec> = buildAllSupportedPacks()

    private val _packs = MutableStateFlow<List<LanguagePackInfo>>(emptyList())
    val packs: StateFlow<List<LanguagePackInfo>> = _packs.asStateFlow()

    private val _networkConnected = MutableStateFlow(checkNetworkConnected())
    val networkConnected: StateFlow<Boolean> = _networkConnected.asStateFlow()

    private val downloadingSet = Collections.synchronizedSet(mutableSetOf<String>())
    private val errorMap = Collections.synchronizedMap(mutableMapOf<String, String?>())

    init {
        registerNetworkObserver()
    }

    private fun registerNetworkObserver() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _networkConnected.value = true
                }

                override fun onLost(network: Network) {
                    _networkConnected.value = checkNetworkConnected()
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    _networkConnected.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }
            })
        }
    }

    suspend fun refreshStatus(): List<LanguagePackInfo> = withContext(Dispatchers.IO) {
        _networkConnected.value = checkNetworkConnected()
        return@withContext try {
            val downloadedModels = modelManager.getDownloadedModels(TranslateRemoteModel::class.java).await()
            val downloadedCodes = downloadedModels.map { it.language }.toSet()

            val updated = supportedPacks.map { spec ->
                val isDownloaded = spec.code in downloadedCodes
                if (isDownloaded) {
                    errorMap.remove(spec.code)
                }
                LanguagePackInfo(
                    languageCode = spec.code,
                    displayNameVi = spec.displayName,
                    ocrSupported = spec.ocrSupported,
                    ocrNote = spec.ocrNote,
                    isDownloaded = isDownloaded,
                    isDownloading = spec.code in downloadingSet,
                    errorMessage = errorMap[spec.code]
                )
            }
            _packs.value = updated
            updated
        } catch (t: Throwable) {
            logger.error("LanguagePackManager", "Không thể kiểm tra danh sách mô hình đã tải", t)
            if (_packs.value.isEmpty()) {
                _packs.value = supportedPacks.map { spec ->
                    LanguagePackInfo(
                        languageCode = spec.code,
                        displayNameVi = spec.displayName,
                        ocrSupported = spec.ocrSupported,
                        ocrNote = spec.ocrNote,
                        isDownloaded = false,
                        isDownloading = spec.code in downloadingSet,
                        errorMessage = errorMap[spec.code]
                    )
                }
            }
            _packs.value
        }
    }

    suspend fun isModelDownloaded(languageCode: String): Boolean {
        val mlKitCode = resolveMlKitCode(languageCode) ?: return false
        return try {
            val model = TranslateRemoteModel.Builder(mlKitCode).build()
            modelManager.isModelDownloaded(model).await()
        } catch (_: Throwable) {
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

    suspend fun downloadModel(languageCode: String, requireWifi: Boolean = false): Result<Unit> =
        withContext(Dispatchers.IO) {
            val mlKitCode = resolveMlKitCode(languageCode)
                ?: return@withContext Result.failure(
                    IllegalArgumentException("Ngôn ngữ không được ML Kit hỗ trợ: $languageCode")
                )

            _networkConnected.value = checkNetworkConnected()
            if (!_networkConnected.value) {
                val msg = "Không phát hiện kết nối mạng. Vui lòng bật Wi-Fi hoặc 4G/5G để tải gói '$mlKitCode'."
                logger.warn("LanguagePackManager", msg)
                errorMap[mlKitCode] = msg
                refreshStatus()
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val gmsStatus = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
            if (gmsStatus != ConnectionResult.SUCCESS && gmsStatus != ConnectionResult.SERVICE_UPDATING) {
                val msg = "Thiết bị thiếu hoặc cần cập nhật Google Play Services để tải mô hình ML Kit (mã=$gmsStatus)."
                logger.warn("LanguagePackManager", msg)
                errorMap[mlKitCode] = msg
                refreshStatus()
                return@withContext Result.failure(IllegalStateException(msg))
            }

            errorMap.remove(mlKitCode)
            downloadingSet.add(mlKitCode)
            refreshStatus()

            try {
                val model = TranslateRemoteModel.Builder(mlKitCode).build()
                val conditionsBuilder = DownloadConditions.Builder()
                if (requireWifi) {
                    conditionsBuilder.requireWifi()
                }
                logger.info("LanguagePackManager", "Bắt đầu tải mô hình ngôn ngữ: $mlKitCode")
                modelManager.download(model, conditionsBuilder.build()).await()
                errorMap.remove(mlKitCode)
                logger.info("LanguagePackManager", "Tải thành công mô hình: $mlKitCode")
                Result.success(Unit)
            } catch (t: Throwable) {
                val errMsg = buildFriendlyDownloadError(mlKitCode, t)
                logger.error("LanguagePackManager", errMsg, t)
                errorMap[mlKitCode] = errMsg
                Result.failure(IllegalStateException(errMsg, t))
            } finally {
                downloadingSet.remove(mlKitCode)
                refreshStatus()
            }
        }

    suspend fun downloadEssentialBundle(): Result<Int> {
        val essentials = listOf(
            TranslateLanguage.VIETNAMESE,
            TranslateLanguage.ENGLISH,
            TranslateLanguage.CHINESE,
            TranslateLanguage.JAPANESE,
            TranslateLanguage.KOREAN
        )
        var downloadedCount = 0
        var lastFailure: Throwable? = null
        for (code in essentials) {
            if (isModelDownloaded(code)) {
                downloadedCount++
                continue
            }
            val res = downloadModel(code, requireWifi = false)
            if (res.isSuccess) {
                downloadedCount++
            } else {
                lastFailure = res.exceptionOrNull()
            }
        }
        return if (downloadedCount > 0 || lastFailure == null) {
            Result.success(downloadedCount)
        } else {
            Result.failure(lastFailure)
        }
    }

    suspend fun deleteModel(languageCode: String): Result<Unit> = withContext(Dispatchers.IO) {
        val mlKitCode = resolveMlKitCode(languageCode)
            ?: return@withContext Result.failure(IllegalArgumentException("Mã ngôn ngữ không hợp lệ: $languageCode"))
        return@withContext try {
            val model = TranslateRemoteModel.Builder(mlKitCode).build()
            modelManager.deleteDownloadedModel(model).await()
            errorMap.remove(mlKitCode)
            refreshStatus()
            logger.info("LanguagePackManager", "Đã xóa mô hình không sử dụng: $mlKitCode")
            Result.success(Unit)
        } catch (t: Throwable) {
            logger.error("LanguagePackManager", "Lỗi xóa mô hình $mlKitCode", t)
            Result.failure(t)
        }
    }

    private fun resolveMlKitCode(languageCode: String): String? {
        val all = TranslateLanguage.getAllLanguages()
        if (languageCode in all) return languageCode
        return TranslateLanguage.fromLanguageTag(languageCode)
    }

    private fun buildFriendlyDownloadError(code: String, t: Throwable): String {
        val raw = t.message.orEmpty()
        return when {
            raw.contains("network", ignoreCase = true) || raw.contains("UNAVAILABLE", ignoreCase = true) ->
                "Không thể kết nối máy chủ tải mô hình ($code). Kiểm tra mạng hoặc tắt DNS chặn Google."
            raw.contains("space", ignoreCase = true) || raw.contains("STORAGE", ignoreCase = true) ->
                "Không đủ dung lượng trống để lưu mô hình '$code' (~30MB)."
            else -> "Tải mô hình '$code' thất bại: ${raw.ifBlank { t::class.java.simpleName }}"
        }
    }

    private fun checkNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun buildAllSupportedPacks(): List<PackSpec> {
        val priorityAndNames = mapOf(
            TranslateLanguage.VIETNAMESE to Triple("Tiếng Việt (Đích bắt buộc)", 1, "Ngôn ngữ đích"),
            TranslateLanguage.ENGLISH to Triple("Tiếng Anh (English)", 2, "OCR Latin hỗ trợ đầy đủ"),
            TranslateLanguage.CHINESE to Triple("Tiếng Trung (Giản thể & Phồn thể)", 3, "OCR Chinese v2 hỗ trợ"),
            TranslateLanguage.JAPANESE to Triple("Tiếng Nhật (日本語)", 4, "OCR Japanese v2 hỗ trợ"),
            TranslateLanguage.KOREAN to Triple("Tiếng Hàn (한국어)", 5, "OCR Korean v2 hỗ trợ"),
            TranslateLanguage.FRENCH to Triple("Tiếng Pháp (Français)", 6, "OCR Latin hỗ trợ"),
            TranslateLanguage.GERMAN to Triple("Tiếng Đức (Deutsch)", 7, "OCR Latin hỗ trợ"),
            TranslateLanguage.SPANISH to Triple("Tiếng Tây Ban Nha (Español)", 8, "OCR Latin hỗ trợ"),
            TranslateLanguage.PORTUGUESE to Triple("Tiếng Bồ Đào Nha (Português)", 9, "OCR Latin hỗ trợ"),
            TranslateLanguage.ITALIAN to Triple("Tiếng Ý (Italiano)", 10, "OCR Latin hỗ trợ"),
            TranslateLanguage.INDONESIAN to Triple("Tiếng Indonesia (Bahasa)", 11, "OCR Latin hỗ trợ"),
            TranslateLanguage.MALAY to Triple("Tiếng Mã Lai (Bahasa Melayu)", 12, "OCR Latin hỗ trợ"),
            TranslateLanguage.TAGALOG to Triple("Tiếng Philippines (Tagalog)", 13, "OCR Latin hỗ trợ"),
            TranslateLanguage.DUTCH to Triple("Tiếng Hà Lan (Nederlands)", 14, "OCR Latin hỗ trợ"),
            TranslateLanguage.POLISH to Triple("Tiếng Ba Lan (Polski)", 15, "OCR Latin hỗ trợ"),
            TranslateLanguage.TURKISH to Triple("Tiếng Thổ Nhĩ Kỳ (Türkçe)", 16, "OCR Latin hỗ trợ"),
            TranslateLanguage.SWEDISH to Triple("Tiếng Thụy Điển (Svenska)", 17, "OCR Latin hỗ trợ"),
            TranslateLanguage.DANISH to Triple("Tiếng Đan Mạch (Dansk)", 18, "OCR Latin hỗ trợ"),
            TranslateLanguage.NORWEGIAN to Triple("Tiếng Na Uy (Norsk)", 19, "OCR Latin hỗ trợ"),
            TranslateLanguage.FINNISH to Triple("Tiếng Phần Lan (Suomi)", 20, "OCR Latin hỗ trợ"),
            TranslateLanguage.CZECH to Triple("Tiếng Séc (Čeština)", 21, "OCR Latin hỗ trợ"),
            TranslateLanguage.SLOVAK to Triple("Tiếng Slovakia (Slovenčina)", 22, "OCR Latin hỗ trợ"),
            TranslateLanguage.HUNGARIAN to Triple("Tiếng Hungary (Magyar)", 23, "OCR Latin hỗ trợ"),
            TranslateLanguage.ROMANIAN to Triple("Tiếng Romania (Română)", 24, "OCR Latin hỗ trợ"),
            TranslateLanguage.CROATIAN to Triple("Tiếng Croatia (Hrvatski)", 25, "OCR Latin hỗ trợ"),
            TranslateLanguage.SLOVENIAN to Triple("Tiếng Slovenia (Slovenščina)", 26, "OCR Latin hỗ trợ"),
            TranslateLanguage.ESTONIAN to Triple("Tiếng Estonia (Eesti)", 27, "OCR Latin hỗ trợ"),
            TranslateLanguage.LATVIAN to Triple("Tiếng Latvia (Latviešu)", 28, "OCR Latin hỗ trợ"),
            TranslateLanguage.LITHUANIAN to Triple("Tiếng Litva (Lietuvių)", 29, "OCR Latin hỗ trợ"),
            TranslateLanguage.CATALAN to Triple("Tiếng Catalan (Català)", 30, "OCR Latin hỗ trợ"),
            TranslateLanguage.GALICIAN to Triple("Tiếng Galicia (Galego)", 31, "OCR Latin hỗ trợ"),
            TranslateLanguage.ICELANDIC to Triple("Tiếng Iceland (Íslenska)", 32, "OCR Latin hỗ trợ"),
            TranslateLanguage.IRISH to Triple("Tiếng Ireland (Gaeilge)", 33, "OCR Latin hỗ trợ"),
            TranslateLanguage.WELSH to Triple("Tiếng Wales (Cymraeg)", 34, "OCR Latin hỗ trợ"),
            TranslateLanguage.MALTESE to Triple("Tiếng Malta (Malti)", 35, "OCR Latin hỗ trợ"),
            TranslateLanguage.ALBANIAN to Triple("Tiếng Albania (Shqip)", 36, "OCR Latin hỗ trợ"),
            TranslateLanguage.AFRIKAANS to Triple("Tiếng Afrikaans", 37, "OCR Latin hỗ trợ"),
            TranslateLanguage.SWAHILI to Triple("Tiếng Swahili", 38, "OCR Latin hỗ trợ"),
            TranslateLanguage.HINDI to Triple("Tiếng Hindi (हिन्दी)", 39, "OCR Devanagari hỗ trợ"),
            TranslateLanguage.MARATHI to Triple("Tiếng Marathi (मराठी)", 40, "OCR Devanagari hỗ trợ"),
            TranslateLanguage.THAI to Triple("Tiếng Thái (ไทย)", 41, "Dịch offline hỗ trợ; OCR chữ Thái chưa có trong ML Kit"),
            TranslateLanguage.RUSSIAN to Triple("Tiếng Nga (Русский)", 42, "Dịch offline hỗ trợ; cần OCR Cyrillic bổ sung"),
            TranslateLanguage.UKRAINIAN to Triple("Tiếng Ukraina (Українська)", 43, "Dịch offline hỗ trợ; cần OCR Cyrillic bổ sung"),
            TranslateLanguage.BELARUSIAN to Triple("Tiếng Belarus (Беларуская)", 44, "Dịch offline hỗ trợ; cần OCR Cyrillic bổ sung"),
            TranslateLanguage.BULGARIAN to Triple("Tiếng Bungari (Български)", 45, "Dịch offline hỗ trợ; cần OCR Cyrillic bổ sung"),
            TranslateLanguage.MACEDONIAN to Triple("Tiếng Macedonia (Македонски)", 46, "Dịch offline hỗ trợ; cần OCR Cyrillic bổ sung"),
            TranslateLanguage.ARABIC to Triple("Tiếng Ả Rập (العربية)", 47, "Dịch offline hỗ trợ; cần OCR Ả Rập bổ sung"),
            TranslateLanguage.PERSIAN to Triple("Tiếng Ba Tư (فارسی)", 48, "Dịch offline hỗ trợ; cần OCR Ả Rập bổ sung"),
            TranslateLanguage.URDU to Triple("Tiếng Urdu (اردو)", 49, "Dịch offline hỗ trợ; cần OCR Ả Rập bổ sung"),
            TranslateLanguage.HEBREW to Triple("Tiếng Do Thái (עברית)", 50, "Dịch offline hỗ trợ; cần OCR Do Thái bổ sung"),
            TranslateLanguage.GREEK to Triple("Tiếng Hy Lạp (Ελληνικά)", 51, "Dịch offline hỗ trợ; cần OCR Hy Lạp bổ sung"),
            TranslateLanguage.BENGALI to Triple("Tiếng Bengal (বাংলা)", 52, "Dịch offline hỗ trợ; cần OCR Bengal bổ sung"),
            TranslateLanguage.TAMIL to Triple("Tiếng Tamil (தமிழ்)", 53, "Dịch offline hỗ trợ; cần OCR Tamil bổ sung"),
            TranslateLanguage.TELUGU to Triple("Tiếng Telugu (తెలుగు)", 54, "Dịch offline hỗ trợ; cần OCR Telugu bổ sung"),
            TranslateLanguage.KANNADA to Triple("Tiếng Kannada (ಕನ್ನಡ)", 55, "Dịch offline hỗ trợ; cần OCR Kannada bổ sung"),
            TranslateLanguage.GUJARATI to Triple("Tiếng Gujarat (ગુજરાતી)", 56, "Dịch offline hỗ trợ; cần OCR Gujarat bổ sung"),
            TranslateLanguage.GEORGIAN to Triple("Tiếng Georgia (ქართული)", 57, "Dịch offline hỗ trợ; cần OCR Georgia bổ sung"),
            TranslateLanguage.ESPERANTO to Triple("Tiếng Quốc tế ngữ (Esperanto)", 58, "OCR Latin hỗ trợ"),
            TranslateLanguage.HAITIAN_CREOLE to Triple("Tiếng Haiti (Kreyòl)", 59, "OCR Latin hỗ trợ")
        )

        val nonOcrCodes = setOf(
            TranslateLanguage.THAI, TranslateLanguage.RUSSIAN, TranslateLanguage.UKRAINIAN,
            TranslateLanguage.BELARUSIAN, TranslateLanguage.BULGARIAN, TranslateLanguage.MACEDONIAN,
            TranslateLanguage.ARABIC, TranslateLanguage.PERSIAN, TranslateLanguage.URDU,
            TranslateLanguage.HEBREW, TranslateLanguage.GREEK, TranslateLanguage.BENGALI,
            TranslateLanguage.TAMIL, TranslateLanguage.TELUGU, TranslateLanguage.KANNADA,
            TranslateLanguage.GUJARATI, TranslateLanguage.GEORGIAN
        )

        return TranslateLanguage.getAllLanguages()
            .distinct()
            .map { code ->
                val meta = priorityAndNames[code]
                if (meta != null) {
                    PackSpec(
                        code = code,
                        displayName = meta.first,
                        ocrSupported = code !in nonOcrCodes,
                        ocrNote = meta.third,
                        popularOrder = meta.second
                    )
                } else {
                    val localeName = java.util.Locale.forLanguageTag(code).getDisplayName(java.util.Locale("vi", "VN"))
                        .replaceFirstChar { it.uppercase() }
                    PackSpec(
                        code = code,
                        displayName = "$localeName ($code)",
                        ocrSupported = code !in nonOcrCodes,
                        ocrNote = if (code !in nonOcrCodes) "OCR Latin hỗ trợ" else "Dịch offline hỗ trợ",
                        popularOrder = 80
                    )
                }
            }
            .sortedWith(compareBy<PackSpec> { it.popularOrder }.thenBy { it.displayName })
    }
}
