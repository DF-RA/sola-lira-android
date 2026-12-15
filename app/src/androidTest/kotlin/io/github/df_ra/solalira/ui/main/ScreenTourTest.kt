package io.github.df_ra.solalira.ui.main

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performScrollTo
import io.github.df_ra.solalira.R
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Goes through the screens and saves a picture of each, to look for cut or odd texts by eye: no
 * test can tell that. It only runs when asked for, with `tools/ui-tests.sh`.
 */
class ScreenTourTest : AppTest() {

  @Test
  fun everyScreen() {
    assumeTrue(takesScreenshots)
    waitForLibrary()
    expectedLanguage?.let { language ->
      assertEquals("App language", language, rule.activity.resources.configuration.locales[0].language)
      waitFor(hasText(if (language == "es") "Canciones" else "Songs"))
    }
    screenshot("01_songs")

    tap(section(R.string.tab_songs))
    waitFor(inMenu(text(R.string.tab_albums)))
    screenshot("02_music_menu")
    tapMenu(text(R.string.tab_albums))
    waitFor(section(R.string.tab_albums))
    screenshot("03_albums")
    tap(section(R.string.tab_albums))
    tapMenu(text(R.string.tab_artists))
    screenshot("04_artists")
    tap(section(R.string.tab_artists))
    tapMenu(text(R.string.tab_genres))
    screenshot("05_genres")
    tap(section(R.string.tab_genres))
    tapMenu(text(R.string.tab_songs))

    tap(section(R.string.nav_explore))
    waitFor(row(FOLDER))
    screenshot("06_explore")
    tap(section(R.string.tab_playlists))
    waitFor(hasText(text(R.string.no_playlists_yet)))
    screenshot("07_playlists")
    tap(row(text(R.string.new_playlist)))
    waitFor(dialogField())
    screenshot("08_new_playlist")
    tap(inDialog(text(R.string.cancel)))
    tap(section(R.string.favorites))
    waitFor(hasText(text(R.string.empty_favorites)))
    screenshot("09_favorites")
    returnToSongs()

    openAppMenu()
    scrolled("10_app_menu", inMenu(text(R.string.privacy_policy)))
    tapMenu(text(R.string.view_options))
    scrolled("11_view", inDialog(text(R.string.view_list_note)))
    closeDialog()
    appMenu(text(R.string.theme))
    scrolled("12_theme", inDialog(text(R.string.theme_amber)))
    closeDialog()
    appMenu(text(R.string.sleep_timer))
    waitFor(inDialog(text(R.string.sleep_timer_hint)))
    screenshot("13_sleep_timer")
    closeDialog()
    appMenu(text(R.string.playback_speed))
    scrolled("14_speed", inDialog(speedLabel(2f)))
    closeDialog()

    openRowMenu(SONG)
    scrolled("15_song_menu", inMenu(text(R.string.hide)))
    tapMenu(text(R.string.edit_tags))
    scrolled("16_edit_tags", inDialog(text(R.string.edit_tags_note)))
    tap(inDialog(text(R.string.cancel)))
    rowMenu(SONG, R.string.details)
    scrolled("17_details", inDialog(text(R.string.detail_path)))
    closeDialog()

    // Paused: the progress of a song that plays never holds still.
    play(SONG)
    tap(hasContentDescription(text(R.string.pause)))
    waitFor(hasContentDescription(text(R.string.play)))
    screenshot("18_songs_with_player")
    openNowPlaying(SONG)
    screenshot("19_now_playing")
    tap(hasContentDescription(text(R.string.shuffle_off)))
    tap(hasContentDescription(text(R.string.queue_open)))
    waitFor(hasText(text(R.string.queue_shuffle_note)))
    screenshot("20_queue")
    tap(hasContentDescription(text(R.string.back)))
    tap(hasContentDescription(text(R.string.close)))
    appMenu(text(R.string.equalizer))
    waitFor(hasText(text(R.string.equalizer_enabled)) or hasText(text(R.string.equalizer_unavailable)))
    screenshot("21_equalizer")
  }

  /** The screen as it opens and, if it did not fit, also scrolled down to its last text. */
  private fun scrolled(name: String, last: SemanticsMatcher) {
    waitFor(last)
    screenshot(name)
    // A dialog whose texts always fit has nothing to scroll.
    if (rule.onAllNodes(last and hasAnyAncestor(hasScrollAction())).fetchSemanticsNodes().isEmpty()) return
    rule.onNode(last).performScrollTo()
    screenshot("${name}_end")
  }

  private fun closeDialog() {
    tap(inDialog(text(R.string.close)))
    waitGone(hasAnyAncestor(isDialog()))
  }
}
