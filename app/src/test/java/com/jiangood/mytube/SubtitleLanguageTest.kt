package com.jiangood.mytube

import com.jiangood.mytube.util.SubtitleLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleLanguageTest {

    @Test
    fun mapsDeviceLocaleToChineseOrEnglish() {
        assertEquals("zh-Hans", SubtitleLanguage.targetFor("zh-CN"))
        assertEquals("zh-Hans", SubtitleLanguage.targetFor("zh"))
        assertEquals("en", SubtitleLanguage.targetFor("en-US"))
        assertEquals("en", SubtitleLanguage.targetFor("ja-JP"))
        assertEquals("en", SubtitleLanguage.targetFor(null))
    }

    @Test
    fun matchesTargetTracks() {
        assertTrue(SubtitleLanguage.matches("zh-Hans", "zh-Hans"))
        assertTrue(SubtitleLanguage.matches("zh-CN", "zh-Hans"))
        assertTrue(SubtitleLanguage.matches("zh", "zh-Hans"))
        assertFalse(SubtitleLanguage.matches("zh-Hant", "zh-Hans"))
        assertFalse(SubtitleLanguage.matches("en", "zh-Hans"))
        assertTrue(SubtitleLanguage.matches("en-US", "en"))
        assertFalse(SubtitleLanguage.matches(null, "en"))
    }

    @Test
    fun appendsAndReplacesTranslationParameter() {
        val translated = SubtitleLanguage.translatedUrl(
            "https://www.youtube.com/api/timedtext?v=abc&lang=en&fmt=vtt",
            "zh-Hans",
        )
        assertTrue(translated.contains("tlang=zh-Hans"))
        assertTrue(translated.contains("fmt=vtt"))
        assertTrue(translated.contains("lang=en"))

        val replaced = SubtitleLanguage.translatedUrl(
            "https://www.youtube.com/api/timedtext?v=abc&tlang=fr&fmt=vtt",
            "en",
        )
        assertTrue(replaced.contains("tlang=en"))
        assertFalse(replaced.contains("tlang=fr"))
    }
}
