package io.github.dfra.reproductor.ui.main

import io.github.dfra.reproductor.data.FAVORITES_KEY
import io.github.dfra.reproductor.data.Library
import io.github.dfra.reproductor.data.Playlist
import io.github.dfra.reproductor.data.PlaylistData
import io.github.dfra.reproductor.data.PlaylistRepository
import io.github.dfra.reproductor.data.Song
import io.github.dfra.reproductor.data.SongRepository
import io.github.dfra.reproductor.data.formatDuration
import io.github.dfra.reproductor.data.movedIndex
import io.github.dfra.reproductor.data.playlistIdOf
import io.github.dfra.reproductor.data.playlistKey
import io.github.dfra.reproductor.data.resolveGroup
import io.github.dfra.reproductor.playback.PlaybackController
import io.github.dfra.reproductor.playback.PlaybackState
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
  ) = MainScreenViewModel(songs, playback, playlists)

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
    viewModel.onQueryChange("algo")
    viewModel.onGroupClick("album:10")

    viewModel.onBack()
    assertNull(viewModel.browsing.value.openKey)
    assertEquals("algo", viewModel.browsing.value.query)

    viewModel.onBack()
    assertEquals("", viewModel.browsing.value.query)
  }

  @Test
  fun onBack_closesNowPlayingBeforeAnythingElse() {
    val viewModel = viewModel()
    viewModel.onGroupClick("album:10")
    viewModel.onOpenNowPlaying()

    viewModel.onBack()

    assertEquals(false, viewModel.browsing.value.isNowPlayingOpen)
    assertEquals("album:10", viewModel.browsing.value.openKey)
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

    viewModel.onCreatePlaylist("  Viaje  ", SAMPLE[1])
    val created = viewModel.playlists.value.playlists.single()
    assertEquals("Viaje", created.name)
    assertEquals(listOf("Music/b.mp3"), created.paths)
  }

  @Test
  fun onDeletePlaylist_closesItIfOpen() = runTest {
    val viewModel = viewModel()
    viewModel.onCreatePlaylist("Viaje")
    val id = viewModel.playlists.value.playlists.single().id
    viewModel.onGroupClick(playlistKey(id))

    viewModel.onDeletePlaylist(id)

    assertNull(viewModel.browsing.value.openKey)
    assertTrue(viewModel.playlists.value.playlists.isEmpty())
  }

  @Test
  fun playlist_keepsOrder_movesAndRemovesSongs() = runTest {
    val viewModel = viewModel()
    viewModel.onCreatePlaylist("Viaje")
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
        favorites = listOf("Music/b.mp3", "Music/borrado.mp3"),
        playlists = listOf(Playlist(7, "Viaje", listOf("Music/b.mp3", "Music/a.mp3"))),
      )
    assertEquals(listOf(2L), resolveGroup(FAVORITES_KEY, library, data)?.songs?.map { it.id })
    assertEquals(listOf(2L, 1L), resolveGroup(playlistKey(7), library, data)?.songs?.map { it.id })
    assertNull(resolveGroup(playlistKey(99), library, data))
    assertEquals("Album", resolveGroup("album:10", library, data)?.title)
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
    if (fail) throw IllegalStateException("sin acceso")
    return SAMPLE
  }
}

private class FakePlayback : PlaybackController {
  override val state = MutableStateFlow(PlaybackState())
  var queue: List<Song>? = null
  var startIndex: Int = -1

  override fun playSongs(songs: List<Song>, startIndex: Int) {
    queue = songs
    this.startIndex = startIndex
  }

  override fun togglePlayPause() {}

  override fun next() {}

  override fun previous() {}

  override fun seekTo(positionMs: Long) {}

  override fun toggleShuffle() {}

  override fun cycleRepeat() {}

  override fun currentPositionMs(): Long = 0

  override fun release() {}
}

/** Listas en memoria con las mismas reglas que la base real. */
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
