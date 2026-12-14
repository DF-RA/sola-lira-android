package io.github.dfra.reproductor.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.dfra.reproductor.data.CoverStore
import io.github.dfra.reproductor.data.Library
import io.github.dfra.reproductor.data.NoCoverStore
import io.github.dfra.reproductor.data.MetaField
import io.github.dfra.reproductor.data.MetadataData
import io.github.dfra.reproductor.data.MetadataRepository
import io.github.dfra.reproductor.data.PlaylistData
import io.github.dfra.reproductor.data.PlaylistRepository
import io.github.dfra.reproductor.data.Song
import io.github.dfra.reproductor.data.SongRepository
import io.github.dfra.reproductor.data.applyMetadata
import io.github.dfra.reproductor.data.overrideFor
import io.github.dfra.reproductor.data.playlistKey
import io.github.dfra.reproductor.playback.EqualizerState
import io.github.dfra.reproductor.playback.PlaybackController
import io.github.dfra.reproductor.playback.PlaybackState
import io.github.dfra.reproductor.playback.QueueEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class LibraryTab {
  SONGS,
  ALBUMS,
  ARTISTS,
  GENRES,
  FOLDERS,
  PLAYLISTS,
  FAVORITES,
}

/** Formas de ver la música, de la unidad más pequeña a la que más agrupa. */
val MUSIC_TABS = listOf(LibraryTab.SONGS, LibraryTab.ALBUMS, LibraryTab.ARTISTS, LibraryTab.GENRES)

/** Pantallas completas que se abren por encima de la biblioteca. */
enum class Overlay {
  NOW_PLAYING,
  QUEUE,
  EQUALIZER,
}

/** Por dónde anda el usuario dentro de la app. */
data class Browsing(
  val tab: LibraryTab = LibraryTab.SONGS,
  val query: String = "",
  /** Clave del álbum, artista, género, carpeta o lista abierto; null en las pestañas. */
  val openKey: String? = null,
  val overlay: Overlay? = null,
  /** Última forma de ver la música que se eligió: por canción, álbum, artista o género. */
  val musicTab: LibraryTab = LibraryTab.SONGS,
)

/** Lo que el usuario escribió en el editor de etiquetas. */
data class TagEdit(val title: String, val artist: String, val album: String, val genre: String)

class MainScreenViewModel(
  private val songRepository: SongRepository,
  private val playback: PlaybackController,
  private val playlistRepository: PlaylistRepository,
  private val metadataRepository: MetadataRepository,
  private val coverStore: CoverStore = NoCoverStore,
) : ViewModel() {
  private val _uiState = MutableStateFlow<MainScreenUiState>(MainScreenUiState.NeedsPermission)
  val uiState: StateFlow<MainScreenUiState> = _uiState.asStateFlow()

  private val _browsing = MutableStateFlow(Browsing())
  val browsing: StateFlow<Browsing> = _browsing.asStateFlow()

  private val _playlists = MutableStateFlow(PlaylistData())
  val playlists: StateFlow<PlaylistData> = _playlists.asStateFlow()

  val playbackState: StateFlow<PlaybackState> = playback.state
  val equalizer: StateFlow<EqualizerState?> = playback.equalizer
  val sleepTimerEndsAt: StateFlow<Long?> = playback.sleepTimerEndsAt

  /** Las canciones tal como las entrega el teléfono, antes de aplicar lo editado en la app. */
  private var fileSongs: List<Song> = emptyList()
  private var metadata = MetadataData()

  private val library: Library?
    get() = (_uiState.value as? MainScreenUiState.Success)?.library

  /** Lee la música del teléfono. Se llama con el permiso ya concedido, y también para volver a escanear. */
  fun loadSongs() {
    _uiState.value = MainScreenUiState.Loading
    viewModelScope.launch {
      _uiState.value =
        try {
          _playlists.value = playlistRepository.load()
          metadata = metadataRepository.loadMetadata()
          fileSongs = songRepository.loadSongs()
          MainScreenUiState.Success(buildLibrary())
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          MainScreenUiState.Error(e)
        }
    }
  }

  private fun buildLibrary(): Library {
    val applied = applyMetadata(fileSongs, metadata)
    return Library.from(applied.visible, applied.hidden)
  }

  // --- Navegación ---

  /** Cambia de apartado; si había un grupo abierto o una búsqueda, se cierran. */
  fun onTabSelected(tab: LibraryTab) {
    val current = _browsing.value
    _browsing.value =
      current.copy(
        tab = tab,
        openKey = null,
        query = "",
        musicTab = if (tab in MUSIC_TABS) tab else current.musicTab,
      )
  }

  fun onQueryChange(query: String) {
    _browsing.value = _browsing.value.copy(query = query)
  }

  fun onGroupClick(key: String) {
    _browsing.value = _browsing.value.copy(openKey = key, overlay = null)
  }

  fun onOpenOverlay(overlay: Overlay) {
    _browsing.value = _browsing.value.copy(overlay = overlay)
  }

  fun onOpenNowPlaying() = onOpenOverlay(Overlay.NOW_PLAYING)

  /** Vuelve un paso: cierra la pantalla superpuesta, luego el grupo abierto, luego la búsqueda. */
  fun onBack() {
    val current = _browsing.value
    _browsing.value =
      when {
        current.overlay == Overlay.QUEUE -> current.copy(overlay = Overlay.NOW_PLAYING)
        current.overlay != null -> current.copy(overlay = null)
        current.openKey != null -> current.copy(openKey = null)
        else -> current.copy(query = "")
      }
  }

  fun onGoToAlbum(song: Song) {
    library?.albums?.firstOrNull { group -> group.songs.any { it.id == song.id } }?.let { onGroupClick(it.key) }
  }

  fun onGoToArtist(song: Song) {
    library?.artists?.firstOrNull { group -> group.songs.any { it.id == song.id } }?.let { onGroupClick(it.key) }
  }

  // --- Reproducción ---

  /** Toca la canción elegida y deja como cola la lista en la que estaba. */
  fun onSongClick(song: Song, shownSongs: List<Song>) {
    val index = shownSongs.indexOfFirst { it.id == song.id }
    if (index >= 0) playback.playSongs(shownSongs, index)
  }

  /** Pone a sonar [songs] en orden aleatorio, empezando por una cualquiera. */
  fun onShuffleAll(songs: List<Song>) {
    if (songs.isNotEmpty()) playback.playSongs(songs, songs.indices.random(), shuffle = true)
  }

  fun onPlayNext(song: Song) = playback.playNext(song)

  fun onPlayPauseClick() = playback.togglePlayPause()

  fun onNextClick() = playback.next()

  fun onPreviousClick() = playback.previous()

  fun onSeek(positionMs: Long) = playback.seekTo(positionMs)

  fun onToggleShuffle() = playback.toggleShuffle()

  fun onCycleRepeat() = playback.cycleRepeat()

  fun currentPositionMs(): Long = playback.currentPositionMs()

  fun queueSnapshot(): List<QueueEntry> = playback.queueSnapshot()

  fun onPlayQueueItem(index: Int) = playback.playQueueItem(index)

  fun onRemoveFromQueue(index: Int) = playback.removeFromQueue(index)

  fun onMoveInQueue(from: Int, to: Int) = playback.moveInQueue(from, to)

  fun onEqualizerEnabled(isEnabled: Boolean) = playback.setEqualizerEnabled(isEnabled)

  fun onBandLevel(band: Int, level: Int) = playback.setBandLevel(band, level)

  fun onEqualizerPreset(index: Int) = playback.useEqualizerPreset(index)

  fun onStartSleepTimer(minutes: Int) = playback.startSleepTimer(minutes)

  fun onCancelSleepTimer() = playback.cancelSleepTimer()

  /** La canción que suena, buscada en la biblioteca; null si aún no cargó o ya no está. */
  fun currentSong(): Song? {
    val id = playbackState.value.currentSongId ?: return null
    return library?.songs?.firstOrNull { it.id == id }
  }

  fun onToggleFavoriteOfCurrent() {
    currentSong()?.let(::onToggleFavorite)
  }

  // --- Favoritas y listas ---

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

  // --- Datos guardados por canción: género, etiquetas, ocultas ---

  /** Asigna [genre] a todas las [songs]; vacío quita lo asignado y vuelve al género del archivo. */
  fun onSetGenre(songs: List<Song>, genre: String) = changeMetadata {
    setField(songs.map { it.path }, MetaField.GENRE, genre.trim().ifEmpty { null })
  }

  /** Guarda lo escrito en el editor; un campo vacío o igual al del archivo no guarda nada. */
  fun onEditTags(song: Song, edit: TagEdit) {
    val fromFile = fileSongs.firstOrNull { it.path == song.path } ?: return
    val paths = listOf(song.path)
    changeMetadata {
      setField(paths, MetaField.TITLE, overrideFor(edit.title, fromFile.title))
      setField(paths, MetaField.ARTIST, overrideFor(edit.artist, fromFile.artist))
      setField(paths, MetaField.ALBUM, overrideFor(edit.album, fromFile.album))
      setField(paths, MetaField.GENRE, overrideFor(edit.genre, fromFile.genre))
    }
  }

  /** Guarda la imagen elegida como carátula de todas las [songs] (las de un álbum). */
  fun onSetCover(songs: List<Song>, imageUri: String) {
    viewModelScope.launch {
      val name = coverStore.importCover(imageUri) ?: return@launch
      applyMetadataChange { setField(songs.map { it.path }, MetaField.COVER, name) }
      sweepCovers()
    }
  }

  /** Quita la carátula elegida; vuelve a verse la del archivo, o el degradado si no trae. */
  fun onRemoveCover(songs: List<Song>) {
    viewModelScope.launch {
      applyMetadataChange { setField(songs.map { it.path }, MetaField.COVER, null) }
      sweepCovers()
    }
  }

  /** Lleva el cambio de carátula a la cola (para la notificación) y borra las imágenes sin uso. */
  private suspend fun sweepCovers() {
    library?.let { playback.refreshQueue(it.songs) }
    coverStore.sweep(metadata.byPath.values.mapNotNull { it[MetaField.COVER] }.toSet())
  }

  fun onHide(songs: List<Song>) = changeMetadata { setField(songs.map { it.path }, MetaField.HIDDEN, "1") }

  fun onUnhide(song: Song) = changeMetadata { setField(listOf(song.path), MetaField.HIDDEN, null) }

  /** Aplica un cambio en los datos guardados y reclasifica la biblioteca sin releer el teléfono. */
  private fun changeMetadata(block: suspend MetadataRepository.() -> Unit) {
    viewModelScope.launch { applyMetadataChange(block) }
  }

  private suspend fun applyMetadataChange(block: suspend MetadataRepository.() -> Unit) {
    metadataRepository.block()
    metadata = metadataRepository.loadMetadata()
    if (_uiState.value is MainScreenUiState.Success) {
      _uiState.value = MainScreenUiState.Success(buildLibrary())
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
