package io.github.dfra.reproductor.ui.main

import io.github.dfra.reproductor.data.Song
import io.github.dfra.reproductor.data.SongRepository
import io.github.dfra.reproductor.data.formatDuration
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

  @Test
  fun uiState_startsWaitingForPermission() {
    val viewModel = MainScreenViewModel(FakeSongRepository(), FakePlayback())
    assertEquals(MainScreenUiState.NeedsPermission, viewModel.uiState.value)
  }

  @Test
  fun loadSongs_showsSongsFromRepository() = runTest {
    val viewModel = MainScreenViewModel(FakeSongRepository(), FakePlayback())
    viewModel.loadSongs()
    assertEquals(MainScreenUiState.Success(SAMPLE), viewModel.uiState.value)
  }

  @Test
  fun loadSongs_reportsRepositoryFailure() = runTest {
    val viewModel = MainScreenViewModel(FakeSongRepository(fail = true), FakePlayback())
    viewModel.loadSongs()
    assertTrue(viewModel.uiState.value is MainScreenUiState.Error)
  }

  @Test
  fun onSongClick_playsWholeListFromThatSong() = runTest {
    val playback = FakePlayback()
    val viewModel = MainScreenViewModel(FakeSongRepository(), playback)
    viewModel.loadSongs()
    viewModel.onSongClick(SAMPLE[1])
    assertEquals(SAMPLE, playback.queue)
    assertEquals(1, playback.startIndex)
  }

  @Test
  fun onSongClick_beforeSongsLoad_doesNothing() {
    val playback = FakePlayback()
    val viewModel = MainScreenViewModel(FakeSongRepository(), playback)
    viewModel.onSongClick(SAMPLE[0])
    assertNull(playback.queue)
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
    Song(1, "Sample", "Artist", "Album", 10, 215_000),
    Song(2, "Other", null, null, 11, 100_000),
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

  override fun release() {}
}
