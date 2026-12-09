package com.jiangood.mytube.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.model.VideoItem
import com.jiangood.mytube.data.repo.ContentRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val suggestions: List<String> = emptyList(),
    val results: List<VideoItem> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: Boolean = false,
    val hasSearched: Boolean = false,
    val requestId: Int = 0,
    val nextPage: Any? = null,
    val filter: String? = null,
)

class SearchViewModel(private val repository: ContentRepository) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var suggestJob: Job? = null
    private var searchJob: Job? = null

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
        suggestJob?.cancel()
        if (query.length < 2) {
            _state.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestJob = viewModelScope.launch {
            delay(300)
            runCatching { repository.suggestions(query) }
                .onSuccess { suggestions ->
                    if (_state.value.query == query) {
                        _state.update { it.copy(suggestions = suggestions) }
                    }
                }
                .onFailure {
                    if (_state.value.query == query) {
                        _state.update { it.copy(suggestions = emptyList()) }
                    }
                }
        }
    }

    fun submit(query: String = _state.value.query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        suggestJob?.cancel()
        searchJob?.cancel()
        _state.update {
            it.copy(
                query = trimmed,
                suggestions = emptyList(),
                loading = true,
                error = false,
                hasSearched = true,
                requestId = it.requestId + 1,
                nextPage = null,
            )
        }
        searchJob = viewModelScope.launch {
            runCatching { repository.search(trimmed, _state.value.filter) }
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            results = page.items.distinctBy { item -> item.videoId },
                            loading = false,
                            nextPage = page.nextPage,
                        )
                    }
                }
                .onFailure {
                    _state.update {
                        it.copy(
                            loading = false,
                            error = true,
                            results = emptyList(),
                        )
                    }
                }
        }
    }

    fun loadNextPage() {
        val current = _state.value
        if (current.loading || current.loadingMore || current.nextPage == null) return
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            runCatching {
                repository.search(current.query, current.filter, current.nextPage)
            }.onSuccess { page ->
                _state.update {
                    it.copy(
                        results = (it.results + page.items).distinctBy { item -> item.videoId },
                        loadingMore = false,
                        nextPage = page.nextPage,
                    )
                }
            }.onFailure {
                _state.update { it.copy(loadingMore = false) }
            }
        }
    }

    fun useSuggestion(suggestion: String) {
        submit(suggestion)
    }

    fun setFilter(filter: String?) {
        if (_state.value.filter == filter) return
        _state.update { it.copy(filter = filter) }
        if (_state.value.hasSearched) submit()
    }

    fun clearQuery() {
        suggestJob?.cancel()
        searchJob?.cancel()
        _state.value = SearchUiState()
    }

    fun clear() {
        clearQuery()
    }
}
