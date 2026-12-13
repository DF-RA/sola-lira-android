package io.github.dfra.reproductor.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.dfra.reproductor.data.Library
import io.github.dfra.reproductor.data.Song
import io.github.dfra.reproductor.data.SongGroup
import io.github.dfra.reproductor.data.SongRepository
import io.github.dfra.reproductor.playback.PlaybackController
import io.github.dfra.reproductor.playback.PlaybackState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class LibraryTab {
  SONGS,
  ALBUMS,
  ARTISTS,
  FOLDERS,
}

/** Por dónde anda el usuario dentro de la biblioteca. */
data class Browsing(
  val tab: LibraryTab = LibraryTab.SONGS,
  val query: String = "",
  /** El álbum, artista o carpeta abierto; null en las pestañas. */
  val openGroup: SongGroup? = null,
)

class MainScreenViewModel(
  private val songRepository: SongRepository,
  private val playback: PlaybackController,
) : ViewModel() {
  private val _uiState = MutableStateFlow<MainScreenUiState>(MainScreenUiState.NeedsPermission)
  val uiState: StateFlow<MainScreenUiState> = _uiState.asStateFlow()

  private val _browsing = MutableStateFlow(Browsing())
  val browsing: StateFlow<Browsing> = _browsing.asStateFlow()

  val playbackState: StateFlow<PlaybackState> = playback.state

  /** Se llama cuando el permiso de audio ya está concedido. */
  fun loadSongs() {
    _uiState.value = MainScreenUiState.Loading
    viewModelScope.launch {
      _uiState.value =
        try {
          MainScreenUiState.Success(Library.from(songRepository.loadSongs()))
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          MainScreenUiState.Error(e)
        }
    }
  }

  fun onTabSelected(tab: LibraryTab) {
    _browsing.value = _browsing.value.copy(tab = tab)
  }

  fun onQueryChange(query: String) {
    _browsing.value = _browsing.value.copy(query = query)
  }

  fun onGroupClick(group: SongGroup) {
    _browsing.value = _browsing.value.copy(openGroup = group)
  }

  /** Vuelve un paso: cierra el grupo abierto o, si no hay, borra la búsqueda. */
  fun onBack() {
    val current = _browsing.value
    _browsing.value =
      if (current.openGroup != null) current.copy(openGroup = null) else current.copy(query = "")
  }

  /** Toca la canción elegida y deja como cola la lista en la que estaba. */
  fun onSongClick(song: Song, shownSongs: List<Song>) {
    val index = shownSongs.indexOfFirst { it.id == song.id }
    if (index >= 0) playback.playSongs(shownSongs, index)
  }

  fun onPlayPauseClick() = playback.togglePlayPause()

  fun onNextClick() = playback.next()

  fun onPreviousClick() = playback.previous()

  override fun onCleared() {
    playback.release()
  }
}

sealed interface MainScreenUiState {
  data object NeedsPermission : MainScreenUiState

  data object Loading : MainScreenUiState

  data class Error(val throwable: Throwable) : MainScreenUiState

  data class Success(val library: Library) : MainScreenUiState
}
