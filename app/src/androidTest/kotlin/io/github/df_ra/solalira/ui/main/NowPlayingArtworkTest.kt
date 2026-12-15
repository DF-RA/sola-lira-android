package io.github.df_ra.solalira.ui.main

import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import io.github.df_ra.solalira.data.ArtworkRequest
import io.github.df_ra.solalira.playback.PlaybackState
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The large cover of the player, as drawn when the song changes. The covers are flat colors. */
class NowPlayingArtworkTest : AppTest() {
  private var songId by mutableLongStateOf(RED_SONG)
  private var chosenCover by mutableStateOf<String?>(null)

  private fun show(actions: ScreenActions) {
    rule.runOnUiThread {
      rule.activity.setContentView(
        ComposeView(rule.activity).apply {
          setContent {
            NowPlayingScreen(
              state = PlaybackState(currentSongId = songId, title = "Song $songId"),
              isFavorite = false,
              actions = actions,
              customCover = chosenCover,
            )
          }
        }
      )
    }
  }

  /** A pixel inside the cover, which is the square in the middle of the screen. */
  private fun coverPixel(): Int {
    val image = rule.onRoot().captureToImage().asAndroidBitmap()
    return image.getPixel(image.width / 2, (image.height * COVER_HEIGHT_FRACTION).toInt())
  }

  private fun isClose(color: Int) = isClose(coverPixel(), color)

  @Test
  fun largeCover_keepsThePreviousImageWhileTheNextIsRead_thenShowsTheNewOne() {
    val reading = CompletableDeferred<Unit>()
    show(
      ScreenActions(
        loadArtwork = { request ->
          when (request.songId) {
            RED_SONG -> flatBitmap(Color.RED)
            else -> {
              reading.await()
              flatBitmap(Color.BLUE)
            }
          }
        }
      )
    )
    rule.waitUntil(TIMEOUT_MS) { isClose(Color.RED) }

    songId = BLUE_SONG
    rule.waitForIdle()
    assertTrue("The previous cover went away while the next was read", isClose(Color.RED))

    reading.complete(Unit)
    rule.waitUntil(TIMEOUT_MS) { isClose(Color.BLUE) }
  }

  @Test
  fun largeCover_goingToASongWithoutOne_endsInTheGradient() {
    show(ScreenActions(loadArtwork = { request -> if (request.songId == RED_SONG) flatBitmap(Color.RED) else null }))
    rule.waitUntil(TIMEOUT_MS) { isClose(Color.RED) }

    songId = NO_COVER_SONG

    rule.waitUntil(TIMEOUT_MS) { !isClose(Color.RED) }
    rule.waitForIdle()
    assertTrue(!isClose(Color.RED) && !isClose(Color.BLUE))
  }

  @Test
  fun largeCover_asksForTheChosenCover_withNoOwnerAndAtTheLargeSize_andFollowsItsChange() {
    val requests = mutableListOf<ArtworkRequest>()
    chosenCover = RED_NAME
    show(ScreenActions(loadArtwork = { request -> requests += request; request.customCover?.let { COVERS[it] }?.let { flatBitmap(it) } }))
    rule.waitUntil(TIMEOUT_MS) { isClose(Color.RED) }

    // Another cover chosen for the same song: it is read again and drawn.
    chosenCover = BLUE_NAME
    rule.waitUntil(TIMEOUT_MS) { isClose(Color.BLUE) }

    assertEquals(listOf(RED_NAME, BLUE_NAME), requests.map { it.customCover })
    assertTrue("The large cover is asked with no owner", requests.all { it.owner == null })
    // Larger than the thumbnails (144 px) and the covers of the grid (320 px).
    assertTrue("The large cover is asked small: ${requests.map { it.sizePx }}", requests.all { it.sizePx > LARGEST_OTHER_COVER_PX })
  }

  private companion object {
    const val RED_NAME = "red"
    const val BLUE_NAME = "blue"
    val COVERS = mapOf(RED_NAME to Color.RED, BLUE_NAME to Color.BLUE)
    const val LARGEST_OTHER_COVER_PX = 320
    const val RED_SONG = 1L
    const val BLUE_SONG = 2L
    const val NO_COVER_SONG = 3L
    const val COVER_HEIGHT_FRACTION = 0.4f
  }
}
