package com.jiangood.mytube.ui.read

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.ai.AiProvider
import com.jiangood.mytube.data.ai.AiSummaryClient
import com.jiangood.mytube.data.ai.AiSummaryConfig
import com.jiangood.mytube.data.article.ArticleBuilder
import com.jiangood.mytube.data.local.AppSettings
import com.jiangood.mytube.data.local.LibraryRepository
import com.jiangood.mytube.data.local.SettingsRepository
import com.jiangood.mytube.data.model.SubtitleTrack
import com.jiangood.mytube.data.model.VideoArticle
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.repo.ContentRepository
import com.jiangood.mytube.util.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class ReadUiState(
    val videoId: String = "",
    val details: VideoDetails? = null,
    val article: VideoArticle? = null,
    val tracks: List<SubtitleTrack> = emptyList(),
    val selectedTrackUrl: String? = null,
    val loading: Boolean = false,
    val error: Boolean = false,
    val captionsUnavailable: Boolean = false,
    val captionsFailed: Boolean = false,
    val saved: Boolean = false,
    val aiConfigured: Boolean = false,
    val summarizing: Boolean = false,
    val summaryError: Boolean = false,
    val showAiSetup: Boolean = false,
    val showAiConsent: Boolean = false,
)

class ReadViewModel(
    private val repository: ContentRepository,
    private val library: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val aiSummaryClient: AiSummaryClient,
) : ViewModel() {

    private val _state = MutableStateFlow(ReadUiState())
    val state: StateFlow<ReadUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            library.data.collect { data ->
                val videoId = _state.value.videoId
                if (videoId.isBlank()) return@collect
                val saved = data.savedArticles.any { it.article.videoId == videoId }
                _state.update { it.copy(saved = saved) }
            }
        }
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _state.update {
                    it.copy(aiConfigured = settings.toAiConfig().isConfigured)
                }
            }
        }
    }

    fun load(videoId: String) {
        if (videoId.isBlank()) return
        viewModelScope.launch {
            val saved = library.data.first().savedArticles
                .firstOrNull { it.article.videoId == videoId }
                ?.article
            val settings = settingsRepository.settings.first()
            _state.value = ReadUiState(
                videoId = videoId,
                article = saved,
                saved = saved != null,
                loading = true,
                aiConfigured = settings.toAiConfig().isConfigured,
            )

            val details = runCatching { repository.video(videoId) }
                .onFailure { error ->
                    AppLog.w("Read", "Could not load video $videoId", error)
                }
                .getOrNull()
            if (details == null) {
                _state.update {
                    it.copy(loading = false, error = it.article == null)
                }
                return@launch
            }

            val tracks = sortTracks(details.subtitles)
            val selected = chooseTrack(tracks)
            _state.update {
                it.copy(
                    details = details,
                    tracks = tracks,
                    selectedTrackUrl = selected?.url,
                    article = it.article ?: ArticleBuilder.fromDescription(details),
                )
            }
            if (selected == null) {
                _state.update {
                    it.copy(
                        loading = false,
                        captionsUnavailable = it.article?.fromCaptions != true,
                    )
                }
                return@launch
            }
            loadCaptions(details, selected)
        }
    }

    fun selectTrack(track: SubtitleTrack) {
        val details = _state.value.details ?: return
        viewModelScope.launch { loadCaptions(details, track) }
    }

    /** Retries the current caption track after a transient download/parse failure. */
    fun retryCaptions() {
        val state = _state.value
        if (state.loading) return
        val details = state.details ?: return
        val track = state.tracks.firstOrNull { it.url == state.selectedTrackUrl } ?: return
        viewModelScope.launch { loadCaptions(details, track) }
    }

    fun toggleSaved() {
        val article = _state.value.article ?: return
        viewModelScope.launch { library.toggleSavedArticle(article) }
    }

    fun requestSummary() {
        if (_state.value.article == null || _state.value.summarizing) return
        _state.update { it.copy(summarizing = true, summaryError = false) }
        viewModelScope.launch {
            val settings = settingsRepository.settings.first()
            when {
                !settings.toAiConfig().isConfigured -> {
                    _state.update { it.copy(summarizing = false, showAiSetup = true) }
                }
                !settings.aiSummaryConsent -> {
                    _state.update { it.copy(summarizing = false, showAiConsent = true) }
                }
                else -> generateSummary(settings)
            }
        }
    }

    fun confirmAiConsent() {
        viewModelScope.launch {
            settingsRepository.setAiSummaryConsent(true)
            _state.update { it.copy(showAiConsent = false) }
            generateSummary(settingsRepository.settings.first())
        }
    }

    fun dismissAiSetup() {
        _state.update { it.copy(showAiSetup = false) }
    }

    fun dismissAiConsent() {
        _state.update { it.copy(showAiConsent = false) }
    }

    fun retrySummary() {
        _state.update { it.copy(summaryError = false) }
        requestSummary()
    }

    private suspend fun generateSummary(settings: AppSettings) {
        val article = _state.value.article ?: return
        val config = settings.toAiConfig()
        if (!config.isConfigured) {
            _state.update { it.copy(summarizing = false, showAiSetup = true) }
            return
        }
        _state.update { it.copy(summarizing = true, summaryError = false) }
        runCatching { aiSummaryClient.summarize(config, article, settings.language) }
            .onSuccess { summary ->
                if (_state.value.article == article) {
                    val updated = article.copy(
                        aiSummary = summary,
                        aiSummaryModel = config.displayName,
                    )
                    _state.update { it.copy(article = updated, summarizing = false) }
                    library.updateSavedArticle(updated)
                } else {
                    _state.update { it.copy(summarizing = false) }
                }
            }
            .onFailure { error ->
                AppLog.w("Read", "AI summary failed for ${article.videoId}", error)
                _state.update { it.copy(summarizing = false, summaryError = true) }
            }
    }

    private suspend fun loadCaptions(details: VideoDetails, track: SubtitleTrack) {
        _state.update {
            it.copy(
                loading = true,
                selectedTrackUrl = track.url,
                captionsUnavailable = false,
                captionsFailed = false,
                summarizing = false,
                summaryError = false,
            )
        }
        val cues = runCatching { repository.captions(track) }
            .onFailure { error ->
                AppLog.w("Read", "Could not load captions for ${details.videoId}", error)
            }
            .getOrNull()

        if (cues.isNullOrEmpty()) {
            _state.update {
                it.copy(
                    loading = false,
                    captionsFailed = it.article?.fromCaptions != true,
                    article = it.article ?: ArticleBuilder.fromDescription(details),
                )
            }
            return
        }

        val article = ArticleBuilder.build(
            details = details,
            cues = cues,
            language = track.language,
            autoGenerated = track.autoGenerated,
        )
        _state.update {
            it.copy(
                loading = false,
                article = article,
                captionsFailed = !article.fromCaptions,
            )
        }
    }

    private fun sortTracks(tracks: List<SubtitleTrack>): List<SubtitleTrack> =
        tracks.sortedWith(
            compareBy<SubtitleTrack> { it.autoGenerated }
                .thenBy { it.language == null }
                .thenBy { it.label.lowercase(Locale.ROOT) },
        )

    private fun chooseTrack(tracks: List<SubtitleTrack>): SubtitleTrack? {
        val preferred = Locale.getDefault().language.lowercase(Locale.ROOT)
        fun matches(track: SubtitleTrack): Boolean {
            val language = track.language?.lowercase(Locale.ROOT) ?: return false
            return language == preferred || language.startsWith("$preferred-")
        }
        return tracks.firstOrNull { !it.autoGenerated && matches(it) }
            ?: tracks.firstOrNull { !it.autoGenerated }
            ?: tracks.firstOrNull { matches(it) }
            ?: tracks.firstOrNull()
    }
}

private fun AppSettings.toAiConfig(): AiSummaryConfig = when (aiProvider) {
    AiProvider.FREE -> AiSummaryConfig(
        provider = AiProvider.FREE,
        baseUrl = AiSummaryConfig.FREE_BASE_URL,
        model = AiSummaryConfig.FREE_MODEL,
        apiKey = "",
    )

    AiProvider.CUSTOM -> AiSummaryConfig(
        provider = AiProvider.CUSTOM,
        baseUrl = aiBaseUrl,
        model = aiModel,
        apiKey = aiApiKey,
    )
}
