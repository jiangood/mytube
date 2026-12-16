package com.jiangood.mytube.data.extractor

import android.content.Context
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

/**
 * Process-wide extractor setup. NewPipe is global state; the app is Chinese
 * only, so the extractor always requests Simplified Chinese content.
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
    fun init(context: Context) {
        NewPipe.init(
            MyTubeDownloader(context.cacheDir),
            // Include the country so YouTube receives a complete locale such as
            // "zh-CN" and localizes relative dates like comment timestamps.
            Localization("zh", "CN"),
            ContentCountry("CN"),
        )
        initialized = true
    }

    fun ensureInitialized(context: Context) {
        if (!initialized) init(context)
    }
}
