package com.jiangood.mytube.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.jiangood.mytube.BuildConfig
import com.jiangood.mytube.data.download.DownloadCancellation
import com.jiangood.mytube.data.download.NetworkMonitor
import com.jiangood.mytube.data.download.RangeDownloader
import com.jiangood.mytube.data.extractor.MyTubeDownloader
import com.jiangood.mytube.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val versionName: String,
    val notes: String,
    val downloadUrl: String?,
    val releaseUrl: String,
    val versionCode: Long? = null,
)

object UpdateChecker {

    private const val REPO = "jiangood/mytube"
    private const val RELEASES_URL =
        "https://api.github.com/repos/$REPO/releases?per_page=1"
    private const val MANIFEST_URL =
        "https://github.com/$REPO/releases/latest/download/version.json"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /**
     * Reads the newest release from the version manifest published with every
     * release. The manifest needs no API quota, so the check keeps working when
     * GitHub's API is rate limited or blocked; the API remains as a fallback for
     * older releases that did not ship a manifest yet.
     */
    suspend fun latest(): UpdateInfo? = withContext(Dispatchers.IO) {
        fetchManifest() ?: fetchApi()
    }

    private fun fetchManifest(): UpdateInfo? = runCatching {
        val request = Request.Builder()
            .url(MANIFEST_URL)
            .header("User-Agent", MyTubeDownloader.USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val json = JSONObject(response.body?.string() ?: error("Empty response"))
            val versionName = json.optString("versionName").removePrefix("v")
            if (versionName.isBlank()) error("Manifest has no versionName")
            val apk = json.optString("apk")
            val tag = json.optString("tag").ifBlank { "v$versionName" }
            UpdateInfo(
                versionName = versionName,
                notes = json.optString("notes"),
                downloadUrl = apk.takeIf { it.isNotBlank() }
                    ?.let { "https://github.com/$REPO/releases/download/$tag/$it" },
                releaseUrl = "https://github.com/$REPO/releases/tag/$tag",
                versionCode = json.optLong("versionCode").takeIf { it > 0 },
            )
        }
    }.onFailure {
        AppLog.w("Update", "Version manifest unavailable: ${it.message}")
    }.getOrNull()

    private fun fetchApi(): UpdateInfo? = runCatching {
        val request = Request.Builder()
            .url(RELEASES_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", MyTubeDownloader.USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body?.string() ?: error("Empty response")
            val releases = JSONArray(body)
            if (releases.length() == 0) error("No releases")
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
    }.onFailure {
        AppLog.w("Update", "GitHub release check failed: ${it.message}")
    }.getOrNull()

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

    suspend fun download(
        context: Context,
        info: UpdateInfo,
        cancellation: DownloadCancellation = DownloadCancellation(),
        onProgress: (downloaded: Long, total: Long, bytesPerSecond: Long) -> Unit = { _, _, _ -> },
    ): File =
        withContext(Dispatchers.IO) {
            val url = info.downloadUrl ?: error("Release has no APK")
            AppLog.i("Update", "Downloading ${info.versionName} from $url")
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, "MyTube-${info.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk")
            val partial = File(dir, "${target.name}.part")

            // Keep this version's partial download (the file plus its
            // ".parts" directory and ".meta.json" sidecar) so an interrupted
            // APK download resumes, and remove leftovers from other versions.
            dir.listFiles()?.forEach { file ->
                if (!file.name.startsWith(partial.name)) {
                    runCatching { file.deleteRecursively() }
                }
            }
            File(context.cacheDir, "mytube-update.apk").delete()

            val downloader = RangeDownloader(client)
            val monitor = NetworkMonitor(context)
            var lastBytes = 0L
            var lastTime = System.currentTimeMillis()
            var rate = 0.0
            downloader.download(
                url = url,
                target = partial,
                cancellation = cancellation,
                isOnline = monitor::isOnline,
                onProgress = { downloaded, total ->
                    val now = System.currentTimeMillis()
                    val elapsed = now - lastTime
                    if (elapsed >= 300) {
                        val instant = (downloaded - lastBytes) * 1000.0 / elapsed
                        rate = if (rate <= 0.0) instant else rate * 0.7 + instant * 0.3
                        lastBytes = downloaded
                        lastTime = now
                    }
                    onProgress(downloaded, if (total > 0) total else -1L, rate.toLong())
                },
            )
            downloader.clear(partial)

            if (!partial.renameTo(target)) {
                partial.delete()
                error("Could not finalize the downloaded APK")
            }
            if (!isInstallable(context, target, info)) {
                target.delete()
                error("Downloaded APK is not a newer ${info.versionName} build")
            }
            AppLog.i("Update", "Downloaded ${target.name} (${target.length()} bytes)")
            target
        }

    /**
     * Confirms the downloaded APK is actually newer than the running app and
     * carries the version advertised by the release. Installing an APK that is
     * not newer makes Android reject the update with a "same version" error.
     */
    fun isInstallable(context: Context, apk: File, expected: UpdateInfo): Boolean {
        val archive = context.packageManager.getPackageArchiveInfo(
            apk.absolutePath,
            PackageManager.GET_META_DATA,
        ) ?: return false
        val versionCode = PackageInfoCompat.getLongVersionCode(archive)
        val versionName = archive.versionName?.substringBefore('-').orEmpty()
        return versionCode > BuildConfig.VERSION_CODE && versionName == expected.versionName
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
