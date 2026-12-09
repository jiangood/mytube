package com.jiangood.mytube.data.extractor

import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import com.jiangood.mytube.link.RecaptchaStore
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * NewPipeExtractor's HTTP bridge. It is intentionally the only place that
 * knows how the extractor talks to the network.
 */
class MyTubeDownloader(cacheDir: File) : Downloader() {

    private val client = OkHttpClient.Builder()
        .cache(Cache(File(cacheDir, "newpipe-http"), 64L * 1024 * 1024))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), request.dataToSend()?.toRequestBody(contentType(request)))

        builder.header("User-Agent", USER_AGENT)
        if ((request.url().contains("youtube.com") || request.url().contains("googlevideo.com"))) {
            RecaptchaStore.cookie?.takeIf { it.isNotBlank() }?.let {
                builder.header("Cookie", it)
            }
        }
        request.headers().forEach { (name, values) ->
            when {
                values.size > 1 -> {
                    builder.removeHeader(name)
                    values.forEach { value -> builder.addHeader(name, value) }
                }
                values.size == 1 -> builder.header(name, values[0])
            }
        }

        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) {
                RecaptchaStore.requireChallenge(request.url())
                throw ReCaptchaException("reCaptcha Challenge requested", request.url())
            }
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body?.string().orEmpty(),
                response.request.url.toString(),
            )
        }
    }

    private fun contentType(request: Request): okhttp3.MediaType {
        val header = request.headers().entries
            .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
            ?.value
            ?.firstOrNull()
        return header?.let { it.toMediaTypeOrNull() }
            ?: "application/json; charset=utf-8".toMediaType()
    }

    companion object {
        // Keep this in sync with the Flutter client: the extractor's client
        // version probing is sensitive to the browser fingerprint.
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) " +
                "Gecko/20100101 Firefox/128.0"
    }
}
