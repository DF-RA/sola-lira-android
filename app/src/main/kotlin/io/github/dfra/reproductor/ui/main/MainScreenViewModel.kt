package io.github.dfra.reproductor.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.dfra.reproductor.data.Library
import io.github.dfra.reproductor.data.PlaylistData
import io.github.dfra.reproductor.data.PlaylistRepository
import io.github.dfra.reproductor.data.Song
import io.github.dfra.reproductor.data.SongRepository
import io.github.dfra.reproductor.data.playlistKey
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
  PLAYLISTS,
}

/** Por dónde anda el usuario dentro de la biblioteca. */
data class Browsing(
  val tab: LibraryTab = LibraryTab.SONGS,
  val query: String = "",
  /** Clave del álbum, artista, carpeta o lista abierto; null en las pestañas. */
  val openKey: String? = null,
  /** La pantalla completa de la canción que suena, por encima de todo lo demás. */
  val isNowPlayingOpen: Boolean = false,
)

class MainScreenViewModel(
  private val songRepository: SongRepository,
  private val playback: PlaybackController,
  private val playlistRepository: PlaylistRepository,
) : ViewModel() {
  private val _uiState = MutableStateFlow<MainScreenUiState>(MainScreenUiState.NeedsPermission)
  val uiState: StateFlow<MainScreenUiState> = _uiState.asStateFlow()

  private val _browsing = MutableStateFlow(Browsing())
  val browsing: StateFlow<Browsing> = _browsing.asStateFlow()

  private val _playlists = MutableStateFlow(PlaylistData())
  val playlists: StateFlow<PlaylistData> = _playlists.asStateFlow()

  val playbackState: StateFlow<PlaybackState> = playback.state

  /** Se llama cuando el permiso de audio ya está concedido. */
  fun loadSongs() {
    _uiState.value = MainScreenUiState.Loading
    viewModelScope.launch {
      _uiState.value =
        try {
          _playlists.value = playlistRepository.load()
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

  fun onGroupClick(key: String) {
    _browsing.value = _browsing.value.copy(openKey = key)
  }

  fun onOpenNowPlaying() {
    _browsing.value = _browsing.value.copy(isNowPlayingOpen = true)
  }

  /** Vuelve un paso: cierra la pantalla de reproducción, luego el grupo abierto, luego la búsqueda. */
  fun onBack() {
    val current = _browsing.value
    _browsing.value =
      when {
        current.isNowPlayingOpen -> current.copy(isNowPlayingOpen = false)
        current.openKey != null -> current.copy(openKey = null)
        else -> current.copy(query = "")
      }
  }

  /** Toca la canción elegida y deja como cola la lista en la que estaba. */
  fun onSongClick(song: Song, shownSongs: List<Song>) {
    val index = shownSongs.indexOfFirst { it.id == song.id }
    if (index >= 0) playback.playSongs(shownSongs, index)
  }

  fun onPlayPauseClick() = playback.togglePlayPause()

  fun onNextClick() = playback.next()

  fun onPreviousClick() = playback.previous()

  fun onSeek(positionMs: Long) = playback.seekTo(positionMs)

  fun onToggleShuffle() = playback.toggleShuffle()

  fun onCycleRepeat() = playback.cycleRepeat()

  fun currentPositionMs(): Long = playback.currentPositionMs()

  /** La canción que suena, buscada en la biblioteca; null si aún no cargó o ya no está. */
  fun currentSong(): Song? {
    val id = playbackState.value.currentSongId ?: return null
    return (_uiState.value as? MainScreenUiState.Success)?.library?.songs?.firstOrNull { it.id == id }
  }

  fun onToggleFavoriteOfCurrent() {
    currentSong()?.let(::onToggleFavorite)
  }

  fun onToggleFavorite(song: Song) = change {
    setFavorite(song.path, isFavorite = song.path !in _playlists.value.favorites)
  }

  /** Crea una lista; si viene [firstSong], la deja ya dentro. */
  fun onCreatePlaylist(name: String, firstSong: Song? = null) {
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return
    change {
      val id = createPlaylist(cleanName)
      if (firstSong != null) addSong(id, firstSong.path)
    }
  }

  fun onRenamePlaylist(id: Long, name: String) {
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return
    change { renamePlaylist(id, cleanName) }
  }

  fun onDeletePlaylist(id: Long) {
    if (_browsing.value.openKey == playlistKey(id)) {
      _browsing.value = _browsing.value.copy(openKey = null)
    }
    change { deletePlaylist(id) }
  }

  fun onAddToPlaylist(playlistId: Long, song: Song) = change { addSong(playlistId, song.path) }

  fun onRemoveFromPlaylist(playlistId: Long, song: Song) = change { removeSong(playlistId, song.path) }

  fun onMoveInPlaylist(playlistId: Long, song: Song, delta: Int) = change {
    moveSong(playlistId, song.path, delta)
  }

  /** Aplica un cambio en las listas y vuelve a leerlas para que la pantalla muestre lo guardado. */
  private fun change(block: suspend PlaylistRepository.() -> Unit) {
    viewModelScope.launch {
      playlistRepository.block()
      _playlists.value = playlistRepository.load()
    }
  }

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
