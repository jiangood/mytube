package com.jiangood.mytube.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.jiangood.mytube.ai.SummaryRepository
import com.jiangood.mytube.cast.CastRepository
import com.jiangood.mytube.data.download.DownloadRepository
import com.jiangood.mytube.data.local.LibraryRepository
import com.jiangood.mytube.data.local.SettingsRepository
import com.jiangood.mytube.data.repo.ContentRepository
import com.jiangood.mytube.myTubeApp

@Composable
fun rememberContentRepository(): ContentRepository {
    val context = LocalContext.current
    return remember(context) { context.myTubeApp.container.contentRepository }
}

@Composable
fun rememberLibraryRepository(): LibraryRepository {
    val context = LocalContext.current
    return remember(context) { context.myTubeApp.container.libraryRepository }
}

@Composable
fun rememberDownloadRepository(): DownloadRepository {
    val context = LocalContext.current
    return remember(context) { context.myTubeApp.container.downloadRepository }
}

@Composable
fun rememberCastRepository(): CastRepository {
    val context = LocalContext.current
    return remember(context) { context.myTubeApp.container.castRepository }
}

@Composable
fun rememberSettingsRepository(): SettingsRepository {
    val context = LocalContext.current
    return remember(context) { context.myTubeApp.container.settingsRepository }
}

@Composable
fun rememberSummaryRepository(): SummaryRepository {
    val context = LocalContext.current
    return remember(context) { context.myTubeApp.container.summaryRepository }
}
