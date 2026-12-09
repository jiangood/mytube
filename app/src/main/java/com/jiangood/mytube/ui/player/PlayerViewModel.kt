package com.jiangood.mytube.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jiangood.mytube.data.model.VideoDetails
import com.jiangood.mytube.data.repo.ContentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerUiState(
    val videoId: String = "",
    val details: VideoDetails? = null,
    val loading: Boolean = false,
    val error: Boolean = false,
)

class PlayerViewModel(private val repository: ContentRepository) : ViewModel() {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    fun load(videoId: String) {
        if (videoId.isBlank()) return
        viewModelScope.launch {
            _state.value = PlayerUiState(videoId = videoId, loading = true)
            runCatching { repository.video(videoId) }
                .onSuccess { details ->
                    _state.update { it.copy(details = details, loading = false) }
                }
                .onFailure {
                    _state.update { it.copy(loading = false, error = true) }
                }
        }
    }
}
