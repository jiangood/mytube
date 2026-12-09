package com.jiangood.mytube.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.jiangood.mytube.data.extractor.MyTubeDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val versionName: String,
    val notes: String,
    val downloadUrl: String?,
    val releaseUrl: String,
)

object UpdateChecker {

    private const val RELEASES_URL =
        "https://api.github.com/repos/jiangood/mytube/releases?per_page=1"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun latest(): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(RELEASES_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", MyTubeDownloader.USER_AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val releases = JSONArray(body)
                if (releases.length() == 0) return@use null
                val release = releases.getJSONObject(0)
                val tag = release.optString("tag_name").removePrefix("v")
                val assets = release.optJSONArray("assets")
                val apkUrl = findApkUrl(assets)
                UpdateInfo(
                    versionName = tag,
                    notes = release.optString("body"),
                    downloadUrl = apkUrl,
                    releaseUrl = release.optString("html_url"),
                )
            }
        }.getOrNull()
    }

    fun isNewer(remote: String, current: String): Boolean {
        val remoteParts = remote.substringBefore('-').split('.')
        val currentParts = current.substringBefore('-').split('.')
        val size = maxOf(remoteParts.size, currentParts.size)
        for (index in 0 until size) {
            val remoteValue = remoteParts.getOrNull(index)?.toIntOrNull() ?: 0
            val currentValue = currentParts.getOrNull(index)?.toIntOrNull() ?: 0
            if (remoteValue != currentValue) return remoteValue > currentValue
        }
        return false
    }

    suspend fun download(context: Context, url: String): File = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", MyTubeDownloader.USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body ?: error("Empty response")
            val target = File(context.cacheDir, "mytube-update.apk")
            target.outputStream().use { output ->
                body.byteStream().use { input -> input.copyTo(output) }
            }
            target
        }
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk,
        )
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun findApkUrl(assets: JSONArray?): String? {
        if (assets == null) return null
        val apks = (0 until assets.length()).mapNotNull { index ->
            val asset = assets.optJSONObject(index) ?: return@mapNotNull null
            val name = asset.optString("name")
            if (name.endsWith(".apk")) name to asset.optString("browser_download_url") else null
        }
        return apks.firstOrNull { it.first.contains("arm64") }?.second
            ?: apks.firstOrNull { it.first.contains("universal") }?.second
            ?: apks.firstOrNull()?.second
    }
}
