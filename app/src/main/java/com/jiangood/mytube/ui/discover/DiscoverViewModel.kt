package com.jiangood.mytube.ui.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.local.LibraryRepository
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.data.repo.ContentRepository
import com.jiangood.mytube.util.AppLog
import com.jiangood.mytube.util.DISCOVERY_PAGE_SIZE
import com.jiangood.mytube.util.shuffledSubset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiscoverUiState(
    val videos: List<VideoItem> = emptyList(),
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val loaded: Boolean = false,
    val error: Boolean = false,
    val shuffleId: Int = 0,
)

class DiscoverViewModel(
    private val contentRepository: ContentRepository,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(DiscoverUiState())
    val state: StateFlow<DiscoverUiState> = _state.asStateFlow()

    private var pool: List<VideoItem> = emptyList()

    init {
        load()
    }

    fun load(forceRefresh: Boolean = false) {
        val current = _state.value
        if (current.loading || current.refreshing) return
        _state.update {
            it.copy(
                loading = pool.isEmpty(),
                refreshing = pool.isNotEmpty() && forceRefresh,
                error = false,
            )
        }
        viewModelScope.launch {
            val subscriptions = runCatching {
                libraryRepository.data.first().subscriptions
            }.getOrDefault(emptyList())
            val result = try {
                Result.success(contentRepository.discoverVideos(subscriptions, forceRefresh))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLog.w(TAG, "Could not load discovery candidates", error)
                Result.failure(error)
            }
            result.onSuccess { items ->
                if (items.isNotEmpty()) {
                    pool = items
                    _state.update {
                        it.copy(
                            videos = shuffledSubset(pool, DISCOVERY_PAGE_SIZE),
                            loading = false,
                            refreshing = false,
                            loaded = true,
                            error = false,
                            shuffleId = it.shuffleId + 1,
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            loaded = true,
                            error = pool.isEmpty(),
                        )
                    }
                }
            }.onFailure {
                _state.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        loaded = true,
                        error = pool.isEmpty(),
                    )
                }
            }
        }
    }

    fun shuffle() {
        val current = _state.value
        if (pool.isEmpty()) {
            if (!current.loading) load()
            return
        }
        val firstId = current.videos.firstOrNull()?.videoId
        var next = shuffledSubset(pool, DISCOVERY_PAGE_SIZE)
        if (pool.size > 1 && next.firstOrNull()?.videoId == firstId) {
            next = shuffledSubset(pool, DISCOVERY_PAGE_SIZE)
        }
        _state.update {
            it.copy(
                videos = next,
                loaded = true,
                error = false,
                shuffleId = it.shuffleId + 1,
            )
        }
    }

    fun randomVideo(): VideoItem? =
        _state.value.videos.randomOrNull() ?: pool.randomOrNull()

    private companion object {
        const val TAG = "Discover"
    }
}
