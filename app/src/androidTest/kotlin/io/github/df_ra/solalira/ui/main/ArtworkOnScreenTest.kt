package io.github.df_ra.solalira.ui.main

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import io.github.df_ra.solalira.data.AlbumView
import io.github.df_ra.solalira.data.ArtworkRequest
import io.github.df_ra.solalira.data.CoverOwner
import io.github.df_ra.solalira.data.Library
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.ViewOptions
import io.github.df_ra.solalira.playback.PlaybackState
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The cover of a row, as drawn: what the user sees when the cover of an album is chosen, replaced
 * or removed. The covers are flat colors, so what is drawn can be read from one pixel.
 */
class ArtworkOnScreenTest : AppTest() {
  private val song = Song(1, TITLE, "Artist", "Album", 7, 60_000, folder = "Music", fileName = "t.mp3")
  private var cover by mutableStateOf<String?>(null)
  private var inGrid by mutableStateOf(true)

  /** The activity already set its own content, so the screen under test goes in a view of its own. */
  private fun show(actions: ScreenActions, playbackState: PlaybackState = PlaybackState()) {
    rule.runOnUiThread {
      rule.activity.setContentView(
        ComposeView(rule.activity).apply {
          setContent {
            MainScreen(
              uiState = MainScreenUiState.Success(Library.from(listOf(song.copy(customCover = cover)))),
              permissionDenied = false,
              onRequestPermission = {},
              playbackState = playbackState,
              actions = actions,
            )
          }
        }
      )
    }
    rule.onAllNodes(row()).assertCountEquals(1)
  }

  @Test
  fun chosenCover_changesAtOnce_whenSet_replacedAndRemoved() {
    // The album opens with its cover already in memory, as it does the second time it is seen.
    val inMemory = hashMapOf(RED to flatBitmap(Color.RED))
    cover = RED
    show(
      ScreenActions(
        cachedArtwork = { request -> request.customCover?.let(inMemory::get) },
        loadArtwork = { request ->
          request.customCover?.let { name ->
            COVERS[name]?.let { color -> flatBitmap(color).also { inMemory[name] = it } }
          }
        },
      )
    )
    waitForCover(Color.RED)
    // Replaced: the new image shows, not the one that was in memory.
    cover = BLUE
    waitForCover(Color.BLUE)
    // Back to one already in memory: it shows at once.
    cover = RED
    waitForCover(Color.RED)
    // Removed: the gradient of the album, not the last cover.
    cover = null
    waitForCoverToBeNeither(Color.RED, Color.BLUE)
    // One that cannot be read: nothing is left of the previous image either.
    cover = BLUE
    waitForCover(Color.BLUE)
    cover = MISSING
    waitForCoverToBeNeither(Color.RED, Color.BLUE)
  }

  @Test
  fun chosenCover_neverShowsThePreviousImage_whileTheNewOneIsRead() {
    val reading = CompletableDeferred<Unit>()
    val inMemory = HashMap<String, Bitmap>()
    show(
      ScreenActions(
        cachedArtwork = { request -> request.customCover?.let(inMemory::get) },
        loadArtwork = { request ->
          request.customCover?.let { name ->
            if (name == BLUE) reading.await()
            flatBitmap(COVERS.getValue(name)).also { inMemory[name] = it }
          }
        },
      )
    )
    cover = RED
    waitForCover(Color.RED)

    // The blue one takes its time: until it arrives, the red one must not be what is drawn.
    cover = BLUE
    rule.waitForIdle()
    assertTrue(colorsAreNot(Color.RED, Color.BLUE))
    reading.complete(Unit)
    waitForCover(Color.BLUE)

    // Red is in memory now: the first frame after the change already has it.
    cover = RED
    rule.waitForIdle()
    assertTrue(isClose(coverPixel(), Color.RED))
  }

  @Test
  fun albumCovers_askForTheChosenCover_inTheGridAndInTheList_ofTheAlbumAtEachSize() {
    val requests = mutableListOf<ArtworkRequest>()
    cover = RED
    inGrid = true
    showAlbums(ScreenActions(loadArtwork = { request -> requests += request; null }))
    rule.waitUntil(TIMEOUT_MS) { requests.any { it.sizePx == GRID_COVER_PX } }
    val gridCover = requests.first { it.sizePx == GRID_COVER_PX }

    inGrid = false
    rule.waitUntil(TIMEOUT_MS) { requests.any { it.sizePx != GRID_COVER_PX } }
    val listThumbnail = requests.first { it.sizePx != GRID_COVER_PX }

    assertEquals(RED, gridCover.customCover)
    assertEquals(RED, listThumbnail.customCover)
    // The same album at two sizes: the repository keeps them apart by size.
    assertEquals(CoverOwner.Album(song.albumId), gridCover.owner)
    assertEquals(CoverOwner.Album(song.albumId), listThumbnail.owner)
    assertNotEquals(gridCover.sizePx, listThumbnail.sizePx)
  }

  @Test
  fun miniPlayer_asksForTheCoverOfItsSong_notTheOneOfItsAlbum() {
    val requests = mutableListOf<ArtworkRequest>()
    show(
      ScreenActions(loadArtwork = { request -> requests += request; null }),
      PlaybackState(currentSongId = song.id, title = PLAYING),
    )
    rule.waitUntil(TIMEOUT_MS) { requests.any { it.owner == CoverOwner.Song(song.id) } }

    // The row of the list asks for the cover of the album, at the same size.
    rule.waitUntil(TIMEOUT_MS) { requests.any { it.owner == CoverOwner.Album(song.albumId) } }
    assertEquals(setOf(THUMBNAIL_PX), requests.map { it.sizePx }.toSet())
  }

  /** The albums section, as a grid of covers or as a list. */
  private fun showAlbums(actions: ScreenActions) {
    rule.runOnUiThread {
      rule.activity.setContentView(
        ComposeView(rule.activity).apply {
          setContent {
            MainScreen(
              uiState = MainScreenUiState.Success(Library.from(listOf(song.copy(customCover = cover)))),
              permissionDenied = false,
              onRequestPermission = {},
              browsing = Browsing(tab = LibraryTab.ALBUMS, musicTab = LibraryTab.ALBUMS),
              actions = actions,
              view = ViewOptions(albums = if (inGrid) AlbumView.GRID else AlbumView.LIST),
            )
          }
        }
      )
    }
  }

  private fun row() = hasText(TITLE) and hasClickAction()

  /** The pixel at the center of the thumbnail: its margin, then half of its size. */
  private fun coverPixel(): Int {
    val image = rule.onNode(row()).captureToImage().asAndroidBitmap()
    val density = rule.activity.resources.displayMetrics.density
    return image.getPixel((THUMBNAIL_CENTER_DP * density).toInt(), image.height / 2)
  }

  private fun colorsAreNot(vararg colors: Int): Boolean = coverPixel().let { drawn -> colors.none { isClose(drawn, it) } }

  private fun waitForCover(color: Int) = rule.waitUntil(TIMEOUT_MS) { isClose(coverPixel(), color) }

  private fun waitForCoverToBeNeither(vararg colors: Int) {
    rule.waitUntil(TIMEOUT_MS) { colorsAreNot(*colors) }
    // Still so a moment later: it was not a frame in between.
    rule.waitForIdle()
    assertTrue(colorsAreNot(*colors))
  }

  private companion object {
    const val TITLE = "Tinted song"
    const val PLAYING = "Now playing song"
    const val RED = "red"
    const val BLUE = "blue"
    const val MISSING = "missing"
    const val GRID_COVER_PX = 320
    const val THUMBNAIL_PX = 144
    val COVERS = mapOf(RED to Color.RED, BLUE to Color.BLUE)

    /** A row has 16 dp of margin and then a 48 dp cover. */
    const val THUMBNAIL_CENTER_DP = 40
  }
}
