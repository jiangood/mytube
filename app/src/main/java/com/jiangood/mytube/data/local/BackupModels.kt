package com.jiangood.mytube.data.local

import com.jiangood.mytube.data.download.DownloadTask
import kotlinx.serialization.Serializable

@Serializable
data class BackupPayload(
    val version: Int = 1,
    val library: LibraryData = LibraryData(),
    val downloads: List<DownloadTask> = emptyList(),
)
