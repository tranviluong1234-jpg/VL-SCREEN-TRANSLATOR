package com.viluong.screentranslator

import com.viluong.screentranslator.translate.TranslationCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class TranslationCacheTest {

    @Test
    fun cache_normalizesWhitespaceAndTracksHitRate() {
        val cache = TranslationCache(maxEntries = 10)
        cache.put(
            sourceText = "Good   morning\nVietnam",
            sourceLang = "en",
            targetLang = "vi",
            translatedText = "Chào buổi sáng Việt Nam",
            contentVersion = 1L
        )

        val miss = cache.get("Unseen text", "en", "vi")
        assertNull(miss)

        val hit = cache.get("Good morning Vietnam", "en", "vi")
        assertNotNull(hit)
        assertEquals("Chào buổi sáng Việt Nam", hit?.translatedText)
        assertEquals(50, cache.hitRatePercent())
    }
}
