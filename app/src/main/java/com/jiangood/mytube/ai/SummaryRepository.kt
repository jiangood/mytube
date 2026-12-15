package com.jiangood.mytube.ai

import android.content.Context
import com.jiangood.mytube.data.local.SettingsRepository
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.repo.ContentRepository
import com.jiangood.mytube.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Generates and caches video summaries with the user's OpenCode Go plan.
 */
class SummaryRepository(
    context: Context,
    private val content: ContentRepository,
    private val settings: SettingsRepository,
    private val client: OpenCodeGoClient = OpenCodeGoClient(),
) {
    private val appContext = context.applicationContext

    suspend fun summarize(
        details: VideoDetails,
        force: Boolean = false,
        onStage: (SummaryStage) -> Unit = {},
        onPartial: (String) -> Unit = {},
    ): String = withContext(Dispatchers.IO) {
        val current = settings.settings.first()
        val config = AiSummaryConfig(
            apiKey = current.openCodeGoApiKey,
            model = current.openCodeGoModel,
        )
        if (!config.isConfigured) {
            throw SummaryException(SummaryFailure.NOT_CONFIGURED, "OpenCode Go API key is missing")
        }
        if (!force) {
            content.cachedSummary(details.videoId, config.model)?.let { return@withContext it }
        }
        onStage(SummaryStage.FETCHING_TRANSCRIPT)
        val transcript = try {
            content.transcript(details.videoId)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.w(TAG, "Transcript unavailable for ${details.videoId}", error)
            null
        }
        val messages = SummaryPrompt.build(
            details = details,
            transcript = transcript,
            languageTag = currentLanguage(),
        )
        onStage(SummaryStage.GENERATING)
        var sawPartial = false
        val summary = client.summarize(config, messages) { partial ->
            if (!sawPartial) {
                sawPartial = true
                onStage(SummaryStage.STREAMING)
            }
            onPartial(partial)
        }
        content.saveSummary(details.videoId, config.model, summary)
        summary
    }

    private fun currentLanguage(): String {
        val locales = appContext.resources.configuration.locales
        if (locales.isEmpty) return "en"
        return locales.get(0).toLanguageTag()
    }

    private companion object {
        const val TAG = "AiSummary"
    }
}
