package io.github.df_ra.solalira.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.df_ra.solalira.data.CoverStore
import io.github.df_ra.solalira.data.Library
import io.github.df_ra.solalira.data.NoCoverStore
import io.github.df_ra.solalira.data.MetaField
import io.github.df_ra.solalira.data.MetadataData
import io.github.df_ra.solalira.data.MetadataRepository
import io.github.df_ra.solalira.data.PlaylistData
import io.github.df_ra.solalira.data.PlaylistRepository
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.SongRepository
import io.github.df_ra.solalira.data.applyMetadata
import io.github.df_ra.solalira.data.overrideFor
import io.github.df_ra.solalira.data.playlistKey
import io.github.df_ra.solalira.playback.EqualizerState
import io.github.df_ra.solalira.playback.PlaybackController
import io.github.df_ra.solalira.playback.PlaybackState
import io.github.df_ra.solalira.playback.QueueEntry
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

/** Ways of viewing the music, from the smallest unit to the one that groups the most. */
val MUSIC_TABS = listOf(LibraryTab.SONGS, LibraryTab.ALBUMS, LibraryTab.ARTISTS, LibraryTab.GENRES)

/** Full screens that open on top of the library. */
enum class Overlay {
  NOW_PLAYING,
  QUEUE,
  EQUALIZER,
}

/** Where the user is within the app. */
data class Browsing(
  val tab: LibraryTab = LibraryTab.SONGS,
  val query: String = "",
  /** Key of the open album, artist, genre, folder or playlist; null on the tabs. */
  val openKey: String? = null,
  val overlay: Overlay? = null,
  /** Last way of viewing the music that was chosen: by song, album, artist or genre. */
  val musicTab: LibraryTab = LibraryTab.SONGS,
)

/** What the user typed in the tag editor. */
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

  /** The songs as the phone delivers them, before applying what was edited in the app. */
  private var fileSongs: List<Song> = emptyList()
  private var metadata = MetadataData()

  private val library: Library?
    get() = (_uiState.value as? MainScreenUiState.Success)?.library

  /** Reads the music on the phone. Called once the permission is granted, and also to rescan. */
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

  // --- Navigation ---

  /** Switches section; if a group was open or a search was active, they are closed. */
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

  /** Goes back one step: closes the overlay screen, then the open group, then the search. */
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

  // --- Playback ---

  /** Plays the chosen song and leaves the list it was in as the queue. */
  fun onSongClick(song: Song, shownSongs: List<Song>) {
    val index = shownSongs.indexOfFirst { it.id == song.id }
    if (index >= 0) playback.playSongs(shownSongs, index)
  }

  /** Plays [songs] in random order, starting with any one of them. */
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

  fun onPlaybackSpeed(speed: Float) = playback.setSpeed(speed)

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

  /** The song that is playing, looked up in the library; null if it has not loaded yet or is gone. */
  fun currentSong(): Song? {
    val id = playbackState.value.currentSongId ?: return null
    return library?.songs?.firstOrNull { it.id == id }
  }

  fun onToggleFavoriteOfCurrent() {
    currentSong()?.let(::onToggleFavorite)
  }

  // --- Favorites and playlists ---

  fun onToggleFavorite(song: Song) = change {
    setFavorite(song.path, isFavorite = song.path !in _playlists.value.favorites)
  }

  /** Creates a playlist; if [firstSong] is given, it is put in right away. */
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

  /** Applies a change to the playlists and rereads them so the screen shows what was saved. */
  private fun change(block: suspend PlaylistRepository.() -> Unit) {
    viewModelScope.launch {
      playlistRepository.block()
      _playlists.value = playlistRepository.load()
    }
  }

  // --- Data stored per song: genre, tags, hidden ---

  /** Sets [genre] on all the [songs]; empty removes what was set and falls back to the file's genre. */
  fun onSetGenre(songs: List<Song>, genre: String) = changeMetadata {
    setField(songs.map { it.path }, MetaField.GENRE, genre.trim().ifEmpty { null })
  }

  /** Saves what was typed in the editor; a field that is empty or equal to the file's stores nothing. */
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

  /** Saves the chosen image as the cover of all the [songs] (those of an album). */
  fun onSetCover(songs: List<Song>, imageUri: String) {
    viewModelScope.launch {
      val name = coverStore.importCover(imageUri) ?: return@launch
      applyMetadataChange { setField(songs.map { it.path }, MetaField.COVER, name) }
      sweepCovers()
    }
  }

  /** Removes the chosen cover; the one in the file shows again, or the gradient if it has none. */
  fun onRemoveCover(songs: List<Song>) {
    viewModelScope.launch {
      applyMetadataChange { setField(songs.map { it.path }, MetaField.COVER, null) }
      sweepCovers()
    }
  }

  /** Carries the cover change to the queue (for the notification) and deletes unused images. */
  private suspend fun sweepCovers() {
    library?.let { playback.refreshQueue(it.songs) }
    coverStore.sweep(metadata.byPath.values.mapNotNull { it[MetaField.COVER] }.toSet())
  }

  fun onHide(songs: List<Song>) = changeMetadata { setField(songs.map { it.path }, MetaField.HIDDEN, "1") }

  fun onUnhide(song: Song) = changeMetadata { setField(listOf(song.path), MetaField.HIDDEN, null) }

  /** Applies a change to the stored data and reclassifies the library without rereading the phone. */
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
