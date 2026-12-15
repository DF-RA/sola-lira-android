package io.github.df_ra.solalira.ui.main

import io.github.df_ra.solalira.data.FAVORITES_KEY
import io.github.df_ra.solalira.data.CoverStore
import io.github.df_ra.solalira.data.Library
import io.github.df_ra.solalira.data.MetaField
import io.github.df_ra.solalira.data.MetadataData
import io.github.df_ra.solalira.data.MetadataRepository
import io.github.df_ra.solalira.data.Playlist
import io.github.df_ra.solalira.data.PlaylistData
import io.github.df_ra.solalira.data.PlaylistRepository
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.SongRepository
import io.github.df_ra.solalira.data.formatDuration
import io.github.df_ra.solalira.data.movedIndex
import io.github.df_ra.solalira.data.playlistIdOf
import io.github.df_ra.solalira.data.playlistKey
import io.github.df_ra.solalira.data.resolveGroup
import io.github.df_ra.solalira.playback.PLAYBACK_SPEEDS
import io.github.df_ra.solalira.playback.PlaybackController
import io.github.df_ra.solalira.playback.PlaybackState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainScreenViewModelTest {
  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun viewModel(
    songs: FakeSongRepository = FakeSongRepository(),
    playback: FakePlayback = FakePlayback(),
    playlists: FakePlaylists = FakePlaylists(),
    metadata: FakeMetadata = FakeMetadata(),
    covers: FakeCovers = FakeCovers(),
  ) = MainScreenViewModel(songs, playback, playlists, metadata, covers)

  @Test
  fun uiState_startsWaitingForPermission() {
    assertEquals(MainScreenUiState.NeedsPermission, viewModel().uiState.value)
  }

  @Test
  fun loadSongs_showsClassifiedLibrary() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    assertEquals(MainScreenUiState.Success(Library.from(SAMPLE)), viewModel.uiState.value)
  }

  @Test
  fun loadSongs_reportsRepositoryFailure() = runTest {
    val viewModel = viewModel(songs = FakeSongRepository(fail = true))
    viewModel.loadSongs()
    assertTrue(viewModel.uiState.value is MainScreenUiState.Error)
  }

  @Test
  fun onSongClick_playsTheShownListFromThatSong() {
    val playback = FakePlayback()
    viewModel(playback = playback).onSongClick(SAMPLE[1], SAMPLE)
    assertEquals(SAMPLE, playback.queue)
    assertEquals(1, playback.startIndex)
  }

  @Test
  fun onSongClick_withSongOutsideTheList_doesNothing() {
    val playback = FakePlayback()
    viewModel(playback = playback).onSongClick(SAMPLE[1], SAMPLE.take(1))
    assertNull(playback.queue)
  }

  @Test
  fun onBack_closesOpenGroupFirst_thenClearsSearch() {
    val viewModel = viewModel()
    viewModel.onQueryChange("something")
    viewModel.onGroupClick("album:10")

    viewModel.onBack()
    assertNull(viewModel.browsing.value.openKey)
    assertEquals("something", viewModel.browsing.value.query)

    viewModel.onBack()
    assertEquals("", viewModel.browsing.value.query)
  }

  @Test
  fun onBack_closesNowPlayingBeforeAnythingElse() {
    val viewModel = viewModel()
    viewModel.onGroupClick("album:10")
    viewModel.onOpenNowPlaying()

    viewModel.onBack()

    assertNull(viewModel.browsing.value.overlay)
    assertEquals("album:10", viewModel.browsing.value.openKey)
  }

  @Test
  fun onTabSelected_closesOpenGroupAndSearch() {
    val viewModel = viewModel()
    viewModel.onQueryChange("something")
    viewModel.onGroupClick("album:10")

    viewModel.onTabSelected(LibraryTab.ARTISTS)

    assertEquals(Browsing(tab = LibraryTab.ARTISTS, musicTab = LibraryTab.ARTISTS), viewModel.browsing.value)
  }

  @Test
  fun musicView_isRememberedWhileVisitingOtherSections() {
    val viewModel = viewModel()
    viewModel.onTabSelected(LibraryTab.ALBUMS)
    viewModel.onTabSelected(LibraryTab.FAVORITES)

    assertEquals(LibraryTab.FAVORITES, viewModel.browsing.value.tab)
    assertEquals(LibraryTab.ALBUMS, viewModel.browsing.value.musicTab)
  }

  @Test
  fun sections_areTheMusicViewsFoldersPlaylistsAndFavorites_andTheAppOpensOnSongs() {
    assertEquals(MUSIC_TABS + listOf(LibraryTab.FOLDERS, LibraryTab.PLAYLISTS, LibraryTab.FAVORITES), LibraryTab.entries)
    assertEquals(LibraryTab.SONGS, viewModel().browsing.value.tab)
    assertEquals(LibraryTab.SONGS, viewModel().browsing.value.musicTab)
  }

  @Test
  fun onPlaybackSpeed_reachesThePlayer_andTheStateShowsWhatThePlayerUses() {
    val playback = FakePlayback()
    val viewModel = viewModel(playback = playback)
    assertEquals(1f, viewModel.playbackState.value.speed)

    viewModel.onPlaybackSpeed(1.25f)

    assertEquals(1.25f, playback.requestedSpeed)
    assertEquals(1.25f, viewModel.playbackState.value.speed)
  }

  @Test
  fun onBack_fromQueue_returnsToNowPlaying() {
    val viewModel = viewModel()
    viewModel.onOpenOverlay(Overlay.QUEUE)
    viewModel.onBack()
    assertEquals(Overlay.NOW_PLAYING, viewModel.browsing.value.overlay)
  }

  private fun MainScreenViewModel.library() = (uiState.value as MainScreenUiState.Success).library

  @Test
  fun onSetGenre_assignsToAllSongs_andEmptyGoesBackToTheFile() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    assertEquals(listOf(null), viewModel.library().genres.map { it.title })

    viewModel.onSetGenre(SAMPLE, "  Jazz ")
    assertEquals(listOf("Jazz"), viewModel.library().genres.map { it.title })
    assertEquals(2, viewModel.library().genres.single().songs.size)

    viewModel.onSetGenre(SAMPLE, "")
    assertEquals(listOf(null), viewModel.library().genres.map { it.title })
  }

  @Test
  fun onEditTags_showsTheEdit_andKeepsNothingWhenEqualToTheFile() = runTest {
    val metadata = FakeMetadata()
    val viewModel = viewModel(metadata = metadata)
    viewModel.loadSongs()

    viewModel.onEditTags(SAMPLE[1], TagEdit(title = "Other", artist = "Someone", album = "", genre = "Rock"))

    val edited = viewModel.library().songs.first { it.id == 2L }
    assertEquals("Someone", edited.artist)
    assertEquals("Rock", edited.genre)
    assertNull(edited.album)
    assertEquals(setOf(MetaField.ARTIST, MetaField.GENRE), metadata.saved["Music/b.mp3"]?.keys)
  }

  @Test
  fun onSetCover_appliesToEverySong_andReplacingOrRemovingDeletesTheOldFile() = runTest {
    val covers = FakeCovers()
    val playback = FakePlayback()
    val viewModel = viewModel(covers = covers, playback = playback)
    viewModel.loadSongs()

    viewModel.onSetCover(SAMPLE, "content://photo/1")
    // The queue is told, so the notification changes its image.
    assertEquals(listOf("cover_1.jpg", "cover_1.jpg"), playback.refreshedWith?.map { it.customCover })
    assertEquals(listOf("cover_1.jpg", "cover_1.jpg"), viewModel.library().songs.map { it.customCover })
    assertEquals(setOf("cover_1.jpg"), covers.files)

    viewModel.onSetCover(SAMPLE, "content://photo/2")
    assertEquals(setOf("cover_2.jpg"), covers.files)

    viewModel.onRemoveCover(SAMPLE)
    assertTrue(viewModel.library().songs.all { it.customCover == null })
    assertTrue(covers.files.isEmpty())
  }

  @Test
  fun onSetCover_withAnUnreadableImage_changesNothing() = runTest {
    val covers = FakeCovers(isReadable = false)
    val viewModel = viewModel(covers = covers)
    viewModel.loadSongs()

    viewModel.onSetCover(SAMPLE, "content://photo/broken")

    assertTrue(viewModel.library().songs.all { it.customCover == null })
  }

  @Test
  fun onHide_removesFromLibrary_andOnUnhideBringsBack() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()

    viewModel.onHide(listOf(SAMPLE[0]))
    assertEquals(listOf(2L), viewModel.library().songs.map { it.id })
    assertEquals(listOf(1L), viewModel.library().hidden.map { it.id })
    assertTrue(viewModel.library().albums.none { it.title == "Album" })

    viewModel.onUnhide(SAMPLE[0])
    assertEquals(2, viewModel.library().songs.size)
    assertTrue(viewModel.library().hidden.isEmpty())
  }

  @Test
  fun onGoToAlbum_andArtist_openTheGroupThatHoldsTheSong() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    viewModel.onOpenNowPlaying()

    viewModel.onGoToAlbum(SAMPLE[0])
    assertEquals("album:10", viewModel.browsing.value.openKey)
    assertNull(viewModel.browsing.value.overlay)

    viewModel.onGoToArtist(SAMPLE[0])
    assertEquals("artist:artist", viewModel.browsing.value.openKey)
  }

  @Test
  fun onShuffleAll_turnsShuffleOn_andOnPlayNextQueuesTheSong() {
    val playback = FakePlayback()
    val viewModel = viewModel(playback = playback)

    viewModel.onShuffleAll(SAMPLE)
    assertEquals(SAMPLE, playback.queue)
    assertTrue(playback.isShuffled)
    assertTrue(playback.startIndex in SAMPLE.indices)

    viewModel.onPlayNext(SAMPLE[1])
    assertEquals(SAMPLE[1], playback.nextUp)
  }

  @Test
  fun onToggleFavorite_addsThenRemoves() = runTest {
    val viewModel = viewModel()
    viewModel.onToggleFavorite(SAMPLE[0])
    assertEquals(listOf("Music/a.mp3"), viewModel.playlists.value.favorites)
    viewModel.onToggleFavorite(SAMPLE[0])
    assertTrue(viewModel.playlists.value.favorites.isEmpty())
  }

  @Test
  fun onCreatePlaylist_trimsName_ignoresBlank_andCanStartWithASong() = runTest {
    val viewModel = viewModel()
    viewModel.onCreatePlaylist("   ")
    assertTrue(viewModel.playlists.value.playlists.isEmpty())

    viewModel.onCreatePlaylist("  Trip  ", SAMPLE[1])
    val created = viewModel.playlists.value.playlists.single()
    assertEquals("Trip", created.name)
    assertEquals(listOf("Music/b.mp3"), created.paths)
  }

  @Test
  fun onDeletePlaylist_closesItIfOpen() = runTest {
    val viewModel = viewModel()
    viewModel.onCreatePlaylist("Trip")
    val id = viewModel.playlists.value.playlists.single().id
    viewModel.onGroupClick(playlistKey(id))

    viewModel.onDeletePlaylist(id)

    assertNull(viewModel.browsing.value.openKey)
    assertTrue(viewModel.playlists.value.playlists.isEmpty())
  }

  @Test
  fun playlist_keepsOrder_movesAndRemovesSongs() = runTest {
    val viewModel = viewModel()
    viewModel.onCreatePlaylist("Trip")
    val id = viewModel.playlists.value.playlists.single().id
    viewModel.onAddToPlaylist(id, SAMPLE[0])
    viewModel.onAddToPlaylist(id, SAMPLE[1])
    viewModel.onAddToPlaylist(id, SAMPLE[0])
    assertEquals(listOf("Music/a.mp3", "Music/b.mp3"), viewModel.playlists.value.playlists.single().paths)

    viewModel.onMoveInPlaylist(id, SAMPLE[1], -1)
    assertEquals(listOf("Music/b.mp3", "Music/a.mp3"), viewModel.playlists.value.playlists.single().paths)

    viewModel.onRemoveFromPlaylist(id, SAMPLE[1])
    assertEquals(listOf("Music/a.mp3"), viewModel.playlists.value.playlists.single().paths)
  }

  @Test
  fun resolveGroup_followsStoredOrder_andSkipsFilesThatAreGone() {
    val library = Library.from(SAMPLE)
    val data =
      PlaylistData(
        favorites = listOf("Music/b.mp3", "Music/deleted.mp3"),
        playlists = listOf(Playlist(7, "Trip", listOf("Music/b.mp3", "Music/a.mp3"))),
      )
    assertEquals(listOf(2L), resolveGroup(FAVORITES_KEY, library, data)?.songs?.map { it.id })
    assertEquals(listOf(2L, 1L), resolveGroup(playlistKey(7), library, data)?.songs?.map { it.id })
    assertNull(resolveGroup(playlistKey(99), library, data))
    assertEquals("Album", resolveGroup("album:10", library, data)?.title)
  }

  @Test
  fun resolveGroup_findsAFolderByItsKey_andNothingForAnUnknownOne() {
    val library = Library.from(SAMPLE)
    assertEquals(library.songs.toSet(), resolveGroup("folder:Music", library, PlaylistData())?.songs?.toSet())
    assertNull(resolveGroup("folder:", library, PlaylistData()))
  }

  @Test
  fun playlistKeys_andMoves() {
    assertEquals(7L, playlistIdOf(playlistKey(7)))
    assertNull(playlistIdOf(FAVORITES_KEY))
    assertNull(playlistIdOf("album:3"))
    assertEquals(0, movedIndex(0, -1, 3))
    assertEquals(2, movedIndex(2, 1, 3))
    assertEquals(1, movedIndex(0, 1, 3))
  }

  @Test
  fun labels_forEqualizerAndDetails() {
    assertEquals("60 Hz", frequencyLabel(60, '.'))
    assertEquals("3.6 kHz", frequencyLabel(3600, '.'))
    assertEquals("3,6 kHz", frequencyLabel(3600, ','))
    assertEquals("14 kHz", frequencyLabel(14000, '.'))
    assertEquals("+3.0 dB", decibelLabel(300, '.'))
    assertEquals("+3,0 dB", decibelLabel(300, ','))
    assertEquals("0.0 dB", decibelLabel(0, '.'))
    assertEquals("−15.0 dB", decibelLabel(-1500, '.'))
    assertEquals(listOf("0.75×", "1×", "1.1×", "1.25×", "1.5×", "1.75×", "2×"), PLAYBACK_SPEEDS.map { speedLabel(it, '.') })
    assertEquals(listOf("0,75×", "1×", "1,1×", "1,25×", "1,5×", "1,75×", "2×"), PLAYBACK_SPEEDS.map { speedLabel(it, ',') })
    assertEquals("1.05×", speedLabel(1.05f, '.'))
    assertEquals("1.33×", speedLabel(1.3333f, '.'))
    assertEquals(256L, bitrateKbps(3_648_000, 114_000))
    assertNull(bitrateKbps(0, 114_000))
  }

  @Test
  fun formatDuration_minutesAndHours() {
    assertEquals("0:00", formatDuration(0))
    assertEquals("0:00", formatDuration(-5))
    assertEquals("3:35", formatDuration(215_000))
    assertEquals("0:59", formatDuration(59_499))
    assertEquals("1:00", formatDuration(59_500))
    assertEquals("1:02:05", formatDuration(3_725_000))
  }
}

private val SAMPLE =
  listOf(
    Song(1, "Sample", "Artist", "Album", 10, 215_000, folder = "Music", fileName = "a.mp3"),
    Song(2, "Other", null, null, 11, 100_000, folder = "Music", fileName = "b.mp3"),
  )

private class FakeSongRepository(private val fail: Boolean = false) : SongRepository {
  override suspend fun loadSongs(): List<Song> {
    if (fail) throw IllegalStateException("no access")
    return SAMPLE
  }
}

private class FakePlayback : PlaybackController {
  override val state = MutableStateFlow(PlaybackState())
  var queue: List<Song>? = null
  var startIndex: Int = -1

  var isShuffled = false
  var nextUp: Song? = null

  override fun playSongs(songs: List<Song>, startIndex: Int, shuffle: Boolean) {
    queue = songs
    this.startIndex = startIndex
    isShuffled = shuffle
  }

  override fun playNext(song: Song) {
    nextUp = song
  }

  var refreshedWith: List<Song>? = null

  override fun refreshQueue(songs: List<Song>) {
    refreshedWith = songs
  }

  override fun togglePlayPause() {}

  override fun next() {}

  override fun previous() {}

  override fun seekTo(positionMs: Long) {}

  override fun toggleShuffle() {}

  override fun cycleRepeat() {}

  var requestedSpeed: Float? = null

  /** Like the real player: the state reports the speed once it is applied. */
  override fun setSpeed(speed: Float) {
    requestedSpeed = speed
    state.value = state.value.copy(speed = speed)
  }

  override fun currentPositionMs(): Long = 0

  override fun release() {}
}

/** In-memory playlists with the same rules as the real database. */
private class FakePlaylists : PlaylistRepository {
  private val favorites = mutableListOf<String>()
  private val lists = LinkedHashMap<Long, Pair<String, MutableList<String>>>()
  private var nextId = 1L

  override suspend fun load() =
    PlaylistData(favorites.toList(), lists.map { (id, v) -> Playlist(id, v.first, v.second.toList()) })

  override suspend fun setFavorite(path: String, isFavorite: Boolean) {
    favorites.remove(path)
    if (isFavorite) favorites.add(0, path)
  }

  override suspend fun createPlaylist(name: String): Long {
    lists[nextId] = name to mutableListOf()
    return nextId++
  }

  override suspend fun renamePlaylist(id: Long, name: String) {
    lists[id]?.let { lists[id] = name to it.second }
  }

  override suspend fun deletePlaylist(id: Long) {
    lists.remove(id)
  }

  override suspend fun addSong(playlistId: Long, path: String) {
    lists[playlistId]?.second?.let { if (path !in it) it += path }
  }

  override suspend fun removeSong(playlistId: Long, path: String) {
    lists[playlistId]?.second?.remove(path)
  }

  override suspend fun moveSong(playlistId: Long, path: String, delta: Int) {
    val paths = lists[playlistId]?.second ?: return
    val from = paths.indexOf(path)
    if (from < 0) return
    paths.add(movedIndex(from, delta, paths.size), paths.removeAt(from))
  }
}

/** In-memory per-song data, with the same rules as the real database. */
private class FakeMetadata : MetadataRepository {
  val saved = HashMap<String, MutableMap<String, String>>()

  override suspend fun loadMetadata() = MetadataData(saved.mapValues { it.value.toMap() })

  override suspend fun setField(paths: Collection<String>, field: String, value: String?) {
    for (path in paths) {
      if (value == null) {
        saved[path]?.remove(field)
        if (saved[path]?.isEmpty() == true) saved.remove(path)
      } else {
        saved.getOrPut(path) { HashMap() }[field] = value
      }
    }
  }
}

/** In-memory covers: each import creates a new "file", like the real one. */
private class FakeCovers(private val isReadable: Boolean = true) : CoverStore {
  val files = mutableSetOf<String>()
  private var count = 0

  override suspend fun importCover(imageUri: String): String? {
    if (!isReadable) return null
    return "cover_${++count}.jpg".also { files += it }
  }

  override suspend fun sweep(inUse: Set<String>) {
    files.retainAll(inUse)
  }
}
