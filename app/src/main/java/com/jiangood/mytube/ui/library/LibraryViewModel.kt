package com.jiangood.mytube.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.local.LibraryData
import com.jiangood.mytube.data.local.LibraryRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(private val repository: LibraryRepository) : ViewModel() {

    val data: StateFlow<LibraryData> = repository.data.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryData(),
    )

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    fun removeFavorite(videoId: String) {
        viewModelScope.launch { repository.removeFavorite(videoId) }
    }

    fun removeSavedArticle(videoId: String) {
        viewModelScope.launch { repository.removeSavedArticle(videoId) }
    }
}
