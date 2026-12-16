package com.jiangood.mytube.ai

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
    private val content: ContentRepository,
    private val settings: SettingsRepository,
    private val client: OpenCodeGoClient = OpenCodeGoClient(),
) {

    suspend fun listModels(): List<OpenCodeModel> = withContext(Dispatchers.IO) {
        client.listModels()
    }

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
        if (transcript.isNullOrBlank()) {
            throw SummaryException(
                SummaryFailure.NO_TRANSCRIPT,
                "Captions unavailable for ${details.videoId}",
            )
        }
        val messages = SummaryPrompt.build(
            details = details,
            transcript = transcript,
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

    private companion object {
        const val TAG = "AiSummary"
    }
}
