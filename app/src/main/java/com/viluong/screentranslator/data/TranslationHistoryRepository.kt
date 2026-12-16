package com.viluong.screentranslator.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.viluong.screentranslator.model.OcrScript
import com.viluong.screentranslator.model.OverlayDisplayStyle
import com.viluong.screentranslator.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "viluong_translator_prefs")

class UserPreferencesStore(private val context: Context) {

    private object Keys {
        val TARGET_LANG = stringPreferencesKey("target_language")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val TTS_RATE = floatPreferencesKey("tts_speech_rate")
        val AUTO_FIT_FONT = booleanPreferencesKey("auto_fit_font_size")
        val TEXT_SIZE_SP = floatPreferencesKey("overlay_text_size_sp")
        val BG_COLOR = intPreferencesKey("overlay_bg_color")
        val BG_ALPHA = floatPreferencesKey("overlay_bg_alpha")
        val TEXT_COLOR = intPreferencesKey("overlay_text_color")
        val OVERLAY_STYLE = stringPreferencesKey("overlay_style")
        val OCR_SCRIPT = stringPreferencesKey("preferred_ocr_script")
        val MOTION_INTERVAL = longPreferencesKey("motion_detect_interval_ms")
        val SCROLL_SETTLE = longPreferencesKey("scroll_settle_delay_ms")
        val MAX_OCR = intPreferencesKey("max_concurrent_ocr")
        val BATTERY_SAVER = booleanPreferencesKey("battery_saver_mode")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            targetLanguage = prefs[Keys.TARGET_LANG] ?: "vi",
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: false,
            ttsSpeechRate = prefs[Keys.TTS_RATE] ?: 1.0f,
            autoFitFontSize = prefs[Keys.AUTO_FIT_FONT] ?: true,
            overlayTextSizeSp = prefs[Keys.TEXT_SIZE_SP] ?: 14f,
            overlayBgColorArgb = prefs[Keys.BG_COLOR] ?: 0xFFF8FAFF.toInt(),
            overlayBgAlpha = prefs[Keys.BG_ALPHA] ?: 0.88f,
            overlayTextColorArgb = prefs[Keys.TEXT_COLOR] ?: 0xFF1E1B4B.toInt(),
            overlayStyle = prefs[Keys.OVERLAY_STYLE]?.let {
                runCatching { OverlayDisplayStyle.valueOf(it) }.getOrNull()
            } ?: OverlayDisplayStyle.MODE_A_LIQUID_GLASS,
            preferredOcrScript = prefs[Keys.OCR_SCRIPT]?.let {
                runCatching { OcrScript.valueOf(it) }.getOrNull()
            } ?: OcrScript.AUTO,
            motionDetectIntervalMs = (prefs[Keys.MOTION_INTERVAL] ?: 180L).coerceIn(150L, 250L),
            scrollSettleDelayMs = (prefs[Keys.SCROLL_SETTLE] ?: 300L).coerceIn(250L, 400L),
            maxConcurrentOcr = (prefs[Keys.MAX_OCR] ?: 1).coerceIn(1, 2),
            batterySaverMode = prefs[Keys.BATTERY_SAVER] ?: false
        )
    }

    suspend fun update(transform: (UserSettings) -> UserSettings) {
        context.dataStore.edit { prefs ->
            val current = UserSettings(
                targetLanguage = prefs[Keys.TARGET_LANG] ?: "vi",
                ttsEnabled = prefs[Keys.TTS_ENABLED] ?: false,
                ttsSpeechRate = prefs[Keys.TTS_RATE] ?: 1.0f,
                autoFitFontSize = prefs[Keys.AUTO_FIT_FONT] ?: true,
                overlayTextSizeSp = prefs[Keys.TEXT_SIZE_SP] ?: 14f,
                overlayBgColorArgb = prefs[Keys.BG_COLOR] ?: 0xFFF8FAFF.toInt(),
                overlayBgAlpha = prefs[Keys.BG_ALPHA] ?: 0.88f,
                overlayTextColorArgb = prefs[Keys.TEXT_COLOR] ?: 0xFF1E1B4B.toInt(),
                overlayStyle = prefs[Keys.OVERLAY_STYLE]?.let {
                    runCatching { OverlayDisplayStyle.valueOf(it) }.getOrNull()
                } ?: OverlayDisplayStyle.MODE_A_LIQUID_GLASS,
                preferredOcrScript = prefs[Keys.OCR_SCRIPT]?.let {
                    runCatching { OcrScript.valueOf(it) }.getOrNull()
                } ?: OcrScript.AUTO,
                motionDetectIntervalMs = prefs[Keys.MOTION_INTERVAL] ?: 180L,
                scrollSettleDelayMs = prefs[Keys.SCROLL_SETTLE] ?: 300L,
                maxConcurrentOcr = prefs[Keys.MAX_OCR] ?: 1,
                batterySaverMode = prefs[Keys.BATTERY_SAVER] ?: false
            )
            val next = transform(current)
            prefs[Keys.TARGET_LANG] = next.targetLanguage
            prefs[Keys.TTS_ENABLED] = next.ttsEnabled
            prefs[Keys.TTS_RATE] = next.ttsSpeechRate.coerceIn(0.6f, 1.8f)
            prefs[Keys.AUTO_FIT_FONT] = next.autoFitFontSize
            prefs[Keys.TEXT_SIZE_SP] = next.overlayTextSizeSp.coerceIn(10f, 24f)
            prefs[Keys.BG_COLOR] = next.overlayBgColorArgb
            prefs[Keys.BG_ALPHA] = next.overlayBgAlpha.coerceIn(0.45f, 1.0f)
            prefs[Keys.TEXT_COLOR] = next.overlayTextColorArgb
            prefs[Keys.OVERLAY_STYLE] = next.overlayStyle.name
            prefs[Keys.OCR_SCRIPT] = next.preferredOcrScript.name
            prefs[Keys.MOTION_INTERVAL] = next.motionDetectIntervalMs.coerceIn(150L, 250L)
            prefs[Keys.SCROLL_SETTLE] = next.scrollSettleDelayMs.coerceIn(250L, 400L)
            prefs[Keys.MAX_OCR] = next.maxConcurrentOcr.coerceIn(1, 2)
            prefs[Keys.BATTERY_SAVER] = next.batterySaverMode
        }
    }
}

@Entity(tableName = "translation_history")
data class TranslationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceText: String,
    val translatedText: String,
    val sourceLang: String,
    val targetLang: String,
    val createdAtMs: Long,
    val contentHash: String
)

@Dao
interface TranslationHistoryDao {
    @Query("SELECT * FROM translation_history ORDER BY createdAtMs DESC LIMIT 200")
    fun observeRecent(): Flow<List<TranslationHistoryEntity>>

    @Query(
        "SELECT * FROM translation_history " +
            "WHERE sourceText LIKE '%' || :query || '%' OR translatedText LIKE '%' || :query || '%' " +
            "ORDER BY createdAtMs DESC LIMIT 200"
    )
    fun search(query: String): Flow<List<TranslationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: TranslationHistoryEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM translation_history WHERE contentHash = :hash)")
    suspend fun existsByHash(hash: String): Boolean

    @Query("DELETE FROM translation_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM translation_history")
    suspend fun clearAll()
}

@Database(entities = [TranslationHistoryEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun translationHistoryDao(): TranslationHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "viluong_translator.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

/**
 * Module 18: TranslationHistoryRepository
 */
class TranslationHistoryRepository(private val dao: TranslationHistoryDao) {
    fun observeRecent(): Flow<List<TranslationHistoryEntity>> = dao.observeRecent()
    fun search(query: String): Flow<List<TranslationHistoryEntity>> = dao.search(query)

    suspend fun recordIfNew(
        sourceText: String,
        translatedText: String,
        sourceLang: String,
        targetLang: String
    ) {
        val normalized = sourceText.trim()
        if (normalized.length < 3) return
        val hash = "${sourceLang}_${targetLang}_${normalized.hashCode()}"
        if (!dao.existsByHash(hash)) {
            dao.insert(
                TranslationHistoryEntity(
                    sourceText = normalized,
                    translatedText = translatedText.trim(),
                    sourceLang = sourceLang,
                    targetLang = targetLang,
                    createdAtMs = System.currentTimeMillis(),
                    contentHash = hash
                )
            )
        }
    }

    suspend fun deleteById(id: Long) = dao.deleteById(id)
    suspend fun clearAll() = dao.clearAll()
}
