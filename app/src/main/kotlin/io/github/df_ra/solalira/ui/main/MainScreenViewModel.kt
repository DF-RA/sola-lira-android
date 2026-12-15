package io.github.df_ra.solalira.ui.main

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.df_ra.solalira.data.ArtworkRepository
import io.github.df_ra.solalira.data.ArtworkRequest
import io.github.df_ra.solalira.data.CoverStore
import io.github.df_ra.solalira.data.FAVORITES_KEY
import io.github.df_ra.solalira.data.GroupKind
import io.github.df_ra.solalira.data.Library
import io.github.df_ra.solalira.data.MetaField
import io.github.df_ra.solalira.data.MetadataData
import io.github.df_ra.solalira.data.MetadataRepository
import io.github.df_ra.solalira.data.Playlist
import io.github.df_ra.solalira.data.PlaylistData
import io.github.df_ra.solalira.data.PlaylistRepository
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.SongGroup
import io.github.df_ra.solalira.data.SongRepository
import io.github.df_ra.solalira.data.applyMetadata
import io.github.df_ra.solalira.data.favoritesGroup
import io.github.df_ra.solalira.data.overrideFor
import io.github.df_ra.solalira.data.playlistGroup
import io.github.df_ra.solalira.data.playlistKey
import io.github.df_ra.solalira.data.resolveGroup
import io.github.df_ra.solalira.data.searchSongs
import io.github.df_ra.solalira.playback.EqualizerState
import io.github.df_ra.solalira.playback.PlaybackController
import io.github.df_ra.solalira.playback.PlaybackState
import io.github.df_ra.solalira.playback.QueueEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

/** What a search found, with the text it was for. */
data class SearchResults(val query: String, val songs: List<Song>)

/** The open group and, if it is a playlist, the playlist itself. */
data class OpenGroup(val group: SongGroup, val playlist: Playlist? = null)

/** A playlist with the songs it holds now; the files that are gone are left out. */
data class PlaylistWithSongs(val playlist: Playlist, val group: SongGroup)

/** The favorites before the library has loaded. */
internal val NO_FAVORITES = SongGroup(key = FAVORITES_KEY, kind = GroupKind.FAVORITES, title = null, songs = emptyList())

/** The song that is playing, as the library has it, and whether it is a favorite. */
data class CurrentSong(val song: Song, val isFavorite: Boolean)

/** What the user typed in the tag editor. */
data class TagEdit(val title: String, val artist: String, val album: String, val genre: String)

class MainScreenViewModel(
  private val songRepository: SongRepository,
  private val playback: PlaybackController,
  private val playlistRepository: PlaylistRepository,
  private val metadataRepository: MetadataRepository,
  private val artwork: ArtworkRepository,
  private val savedState: SavedStateHandle,
  private val coverStore: CoverStore,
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

  /** One cover change at a time: a second photo must not delete the copy of the first before it is applied. */
  private val coverWork = Mutex()

  private val library: Library?
    get() = (_uiState.value as? MainScreenUiState.Success)?.library

  private val libraryFlow: Flow<Library?> = uiState.map { (it as? MainScreenUiState.Success)?.library }.distinctUntilChanged()

  // Each one is its own value. The search, the favorites, the playlists and the current song
  // combine only what they need: a change of the player does not repeat the search, and a change
  // of a playlist does not rebuild the favorites. The open group also follows every playlist, as it may be one.

  /** The open album, artist, genre, folder or playlist; null if none is open, it is gone or the library has not loaded. */
  val openGroup: StateFlow<OpenGroup?> =
    combine(libraryFlow, browsing.map { it.openKey }.distinctUntilChanged(), playlists) { library, key, data ->
        if (key == null || library == null) {
          null
        } else {
          val playlist = data.playlists.firstOrNull { playlistKey(it.id) == key }
          if (playlist != null) {
            OpenGroup(playlistGroup(library, playlist), playlist)
          } else {
            resolveGroup(key, library)?.let { OpenGroup(it) }
          }
        }
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, null)

  /** What the search finds; null when nothing is being searched. */
  val searchResults: StateFlow<SearchResults?> =
    combine(libraryFlow, browsing.map { it.query }.distinctUntilChanged()) { library, query ->
        if (library == null || query.isBlank()) null else SearchResults(query.trim(), searchSongs(library.songs, query))
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, null)

  /** The favorites with the songs they hold now; the files that are gone are left out. */
  val favoriteSongs: StateFlow<SongGroup> =
    combine(libraryFlow, playlists.map { it.favorites }.distinctUntilChanged()) { library, favorites ->
        if (library == null) NO_FAVORITES else favoritesGroup(library, favorites)
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, NO_FAVORITES)

  /** Each playlist with the songs it holds now; the files that are gone are left out. */
  val playlistSongs: StateFlow<List<PlaylistWithSongs>> =
    combine(libraryFlow, playlists.map { it.playlists }.distinctUntilChanged()) { library, lists ->
        if (library == null) emptyList() else lists.map { PlaylistWithSongs(it, playlistGroup(library, it)) }
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  /** The song that is playing; null if nothing plays, the library has not loaded yet or the song is gone. */
  val currentSong: StateFlow<CurrentSong?> =
    combine(libraryFlow, playbackState.map { it.currentSongId }.distinctUntilChanged(), playlists.map { it.favoritePaths }.distinctUntilChanged()) {
        library, id, favorites ->
        val song = if (id == null) null else library?.songs?.firstOrNull { it.id == id }
        song?.let { CurrentSong(it, it.path in favorites) }
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, null)

  /** Reads the music on the phone. */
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

  /** Reindexes the music and reads it again. */
  fun onRescan() {
    viewModelScope.launch {
      // Twice: the covers asked for while the system indexes may be noted as missing just before they appear.
      artwork.forgetMissing()
      songRepository.rescan()
      artwork.forgetMissing()
      loadSongs()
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

  fun onToggleFavoriteOfCurrent() {
    currentSong.value?.song?.let(::onToggleFavorite)
  }

  // --- Favorites and playlists ---

  fun onToggleFavorite(song: Song) = change {
    setFavorite(song.path, isFavorite = song.path !in _playlists.value.favoritePaths)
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

  /**
   * The picker opens to choose the cover of the album [groupKey]. Only the key is kept in the saved
   * state, which has a small size limit and must not grow with the album: the photo still has
   * where to go if Android destroys the activity and this ViewModel while the picker is open.
   */
  fun onPickCoverFor(groupKey: String) {
    savedState[COVER_TARGET_KEY] = groupKey
  }

  /** The picker closed: [imageUri] is the photo, or null if it was cancelled. */
  fun onCoverPicked(imageUri: String?) {
    val groupKey = savedState.get<String>(COVER_TARGET_KEY)
    savedState.remove<String>(COVER_TARGET_KEY)
    if (imageUri != null && groupKey != null) setCover(groupKey, imageUri)
  }

  /**
   * The photo is copied as soon as it arrives, unless another cover change is in progress, while
   * the permission to read it lasts. It is applied to the album once the library is there to say
   * which songs it has; if the load fails or the album is gone, nothing changes and the images
   * nobody uses are deleted.
   */
  private fun setCover(groupKey: String, imageUri: String) {
    viewModelScope.launch {
      coverWork.withLock {
        val name = coverStore.importCover(imageUri) ?: return@withLock
        val songs = awaitLibrary()?.albums?.firstOrNull { it.key == groupKey }?.songs.orEmpty()
        if (songs.isEmpty()) {
          deleteUnusedCovers()
          return@withLock
        }
        applyMetadataChange { setField(songs.map { it.path }, MetaField.COVER, name) }
        refreshQueueThenDeleteUnusedCovers()
      }
    }
  }

  /** Removes the chosen cover; the one in the file shows again, or the gradient if it has none. */
  fun onRemoveCover(songs: List<Song>) {
    viewModelScope.launch {
      coverWork.withLock {
        applyMetadataChange { setField(songs.map { it.path }, MetaField.COVER, null) }
        refreshQueueThenDeleteUnusedCovers()
      }
    }
  }

  /** The library once it is loaded; null if it could not be. It waits while it loads. */
  private suspend fun awaitLibrary(): Library? =
    (uiState.first { it is MainScreenUiState.Success || it is MainScreenUiState.Error } as? MainScreenUiState.Success)?.library

  /**
   * When a cover change is applied, carries it to the queue, which the notification shows, and only
   * then deletes the images nobody uses: the queue may still point to the one that was replaced.
   * If the library cannot load there are no songs to refresh the queue with, and it may still
   * point to the old image: nothing is deleted and the files stay for the next change.
   */
  private suspend fun refreshQueueThenDeleteUnusedCovers() {
    val library = awaitLibrary() ?: return
    playback.refreshQueue(library.songs)
    deleteUnusedCovers()
  }

  private suspend fun deleteUnusedCovers() {
    coverStore.sweep(metadataRepository.loadMetadata().byPath.values.mapNotNull { it[MetaField.COVER] }.toSet())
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

  // --- Covers ---

  fun cachedArtwork(request: ArtworkRequest): Bitmap? = artwork.cached(request)

  suspend fun loadArtwork(request: ArtworkRequest): Bitmap? = artwork.load(request)

  override fun onCleared() {
    playback.release()
  }

  private companion object {
    const val COVER_TARGET_KEY = "cover_target"
  }
}

sealed interface MainScreenUiState {
  data object NeedsPermission : MainScreenUiState

  data object Loading : MainScreenUiState

  data class Error(val throwable: Throwable) : MainScreenUiState

  data class Success(val library: Library) : MainScreenUiState
}
