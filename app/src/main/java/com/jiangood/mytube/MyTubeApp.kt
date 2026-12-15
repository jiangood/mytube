package com.jiangood.mytube

import android.app.Application
import android.content.Context
import com.jiangood.mytube.ai.SummaryRepository
import com.jiangood.mytube.cast.CastRepository
import com.jiangood.mytube.data.download.DownloadRepository
import com.jiangood.mytube.data.extractor.Extractor
import com.jiangood.mytube.link.LinkServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.jiangood.mytube.data.local.LibraryRepository
import com.jiangood.mytube.data.local.FlutterDataImporter
import com.jiangood.mytube.data.local.LibraryStore
import com.jiangood.mytube.data.local.SettingsRepository
import com.jiangood.mytube.data.repo.ContentRepository
import com.jiangood.mytube.util.AppLog

class MyTubeApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            AppLog.e("Crash", "Uncaught exception in ${thread.name}", throwable)
            previousHandler?.uncaughtException(thread, throwable)
        }
        Extractor.init(this)
        container = AppContainer(this)
        LinkServer.start(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                FlutterDataImporter.importIfNeeded(
                    this@MyTubeApp,
                    container.libraryRepository,
                    container.settingsRepository,
                )
            }
        }
    }
}

/**
 * Hand-written dependency container. It starts deliberately small; each
 * feature adds its repository here instead of pulling in a DI framework.
 */
class AppContainer(private val application: Application) {
    val appContext: Context get() = application.applicationContext
    val contentRepository: ContentRepository by lazy { ContentRepository(appContext) }
    val libraryRepository: LibraryRepository by lazy {
        LibraryRepository(LibraryStore(appContext))
    }
    val downloadRepository: DownloadRepository by lazy {
        DownloadRepository(appContext, settingsRepository, contentRepository)
    }
    val castRepository: CastRepository by lazy {
        CastRepository(appContext)
    }
    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(appContext)
    }
    val summaryRepository: SummaryRepository by lazy {
        SummaryRepository(appContext, contentRepository, settingsRepository)
    }
}

val Context.myTubeApp: MyTubeApp
    get() = applicationContext as MyTubeApp
