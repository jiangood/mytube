package com.jiangood.mytube.data.extractor

import android.content.Context
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.util.Locale

/**
 * Process-wide extractor setup. NewPipe is global state; keeping the
 * initialization here makes it easy to re-apply localization when the user
 * changes the app language.
 */
object Extractor {

    @Volatile
    private var initialized = false

    @get:Synchronized
    val service: StreamingService
        get() {
            check(initialized) { "Extractor.init() must run before use" }
            return NewPipe.getService(0)
        }

    @Synchronized
    fun init(context: Context, languageTag: String? = null) {
        val locale = languageTag?.let(Locale::forLanguageTag)
            ?: context.resources.configuration.locales[0]
        val country = locale.country.ifBlank {
            when (locale.language) {
                "zh" -> "CN"
                "en" -> "US"
                else -> "US"
            }
        }
        NewPipe.init(
            MyTubeDownloader(context.cacheDir),
            // Include the country so YouTube receives a complete locale such as
            // "zh-CN" and localizes relative dates like comment timestamps.
            Localization(locale.language, country),
            ContentCountry(country),
        )
        initialized = true
    }

    fun ensureInitialized(context: Context) {
        if (!initialized) init(context)
    }
}
