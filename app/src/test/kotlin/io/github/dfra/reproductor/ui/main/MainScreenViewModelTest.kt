package io.github.dfra.reproductor.ui.main

import io.github.dfra.reproductor.data.Song
import io.github.dfra.reproductor.data.SongRepository
import io.github.dfra.reproductor.data.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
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
    val viewModel = MainScreenViewModel(FakeSongRepository())
    assertEquals(MainScreenUiState.NeedsPermission, viewModel.uiState.value)
  }

  @Test
  fun loadSongs_showsSongsFromRepository() = runTest {
    val viewModel = MainScreenViewModel(FakeSongRepository())
    viewModel.loadSongs()
    assertEquals(MainScreenUiState.Success(SAMPLE), viewModel.uiState.value)
  }

  @Test
  fun loadSongs_reportsRepositoryFailure() = runTest {
    val viewModel = MainScreenViewModel(FakeSongRepository(fail = true))
    viewModel.loadSongs()
    assertTrue(viewModel.uiState.value is MainScreenUiState.Error)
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

private val SAMPLE = listOf(Song(1, "Sample", "Artist", "Album", 10, 215_000))

private class FakeSongRepository(private val fail: Boolean = false) : SongRepository {
  override suspend fun loadSongs(): List<Song> {
    if (fail) throw IllegalStateException("sin acceso")
    return SAMPLE
  }
}
