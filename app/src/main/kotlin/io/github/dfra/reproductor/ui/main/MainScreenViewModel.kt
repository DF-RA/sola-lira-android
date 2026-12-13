package io.github.dfra.reproductor.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.dfra.reproductor.data.Song
import io.github.dfra.reproductor.data.SongRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainScreenViewModel(private val songRepository: SongRepository) : ViewModel() {
  private val _uiState = MutableStateFlow<MainScreenUiState>(MainScreenUiState.NeedsPermission)
  val uiState: StateFlow<MainScreenUiState> = _uiState.asStateFlow()

  /** Se llama cuando el permiso de audio ya está concedido. */
  fun loadSongs() {
    _uiState.value = MainScreenUiState.Loading
    viewModelScope.launch {
      _uiState.value =
        try {
          MainScreenUiState.Success(songRepository.loadSongs())
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          MainScreenUiState.Error(e)
        }
    }
  }
}

sealed interface MainScreenUiState {
  data object NeedsPermission : MainScreenUiState

  data object Loading : MainScreenUiState

  data class Error(val throwable: Throwable) : MainScreenUiState

  data class Success(val songs: List<Song>) : MainScreenUiState
}
