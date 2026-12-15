package io.github.df_ra.solalira.ui.main

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.github.df_ra.solalira.R
import org.junit.Test

/** What the app does, from end to end. */
class AppFlowTest : AppTest() {

  @Test
  fun opensOnSongs_andEverySectionShowsItsContent() {
    waitForLibrary()
    rule.onNode(section(R.string.tab_songs)).assertIsSelected()

    tap(section(R.string.tab_playlists))
    waitFor(hasText(text(R.string.no_playlists_yet)))
    tap(section(R.string.favorites))
    waitFor(hasText(text(R.string.empty_favorites)))
    tap(section(R.string.nav_explore))
    waitFor(row(FOLDER))
    returnToSongs()
  }

  @Test
  fun explore_opensAFolder_andGoesBack() {
    tap(section(R.string.nav_explore))
    scrollToRow(FOLDER)
    tap(row(FOLDER))

    waitFor(hasContentDescription(text(R.string.back)))
    waitFor(row(SONG))
    rule.onNode(hasText(FOLDER)).assertExists()
    rule.onNode(hasText(text(R.string.search_hint))).assertDoesNotExist()

    tap(hasContentDescription(text(R.string.back)))
    waitFor(hasText(text(R.string.search_hint)))
    waitFor(row(FOLDER))
  }

  @Test
  fun music_isViewedByAlbumArtistAndGenre() {
    waitForLibrary()
    var current = R.string.tab_songs
    for (next in listOf(R.string.tab_albums, R.string.tab_artists, R.string.tab_genres, R.string.tab_songs)) {
      tap(section(current))
      tapMenu(text(next))
      waitFor(section(next))
      rule.onNode(section(next)).assertIsSelected()
      current = next
    }
    waitForLibrary()
  }

  @Test
  fun tappingASong_playsIt_andTheControlsWork() {
    waitForLibrary()
    play(SONG)
    openNowPlaying(SONG)

    tap(hasContentDescription(text(R.string.pause)))
    waitFor(hasContentDescription(text(R.string.play)))
    tap(hasContentDescription(text(R.string.next)))
    waitGone(hasText(SONG))
    tap(hasContentDescription(text(R.string.previous)))
    waitFor(hasText(SONG))

    tap(hasContentDescription(text(R.string.shuffle_off)))
    waitFor(hasContentDescription(text(R.string.shuffle_on)))
    tap(hasContentDescription(text(R.string.repeat_off)))
    waitFor(hasContentDescription(text(R.string.repeat_all)))
  }

  @Test
  fun speed_changesFromThePlayer_andTheMenuShowsIt() {
    waitForLibrary()
    play(SONG)
    openNowPlaying(SONG)
    tap(hasContentDescription(text(R.string.playback_speed_spoken, speedLabel(1f))))
    tap(inDialog(speedLabel(1.25f)))
    waitFor(hasContentDescription(text(R.string.playback_speed_spoken, speedLabel(1.25f))))

    tap(hasContentDescription(text(R.string.close)))
    appMenu(text(R.string.playback_speed_value, speedLabel(1.25f)))
    tap(inDialog(text(R.string.playback_speed_normal, speedLabel(1f))))
    openAppMenu()
    waitFor(inMenu(text(R.string.playback_speed)))
  }

  @Test
  fun playlist_isCreated_takesASong_andIsDeleted() {
    waitForLibrary()
    rowMenu(SONG, R.string.add_to_playlist)
    tap(inDialog(text(R.string.new_playlist)))
    waitFor(dialogField())
    rule.onNode(dialogField()).performTextInput(PLAYLIST)
    tap(inDialog(text(R.string.create)))

    tap(section(R.string.tab_playlists))
    tap(row(PLAYLIST))
    waitFor(row(SONG))
    tap(hasContentDescription(text(R.string.back)))

    rowMenu(PLAYLIST, R.string.delete_playlist)
    tap(inDialog(text(R.string.delete)))
    waitFor(hasText(text(R.string.no_playlists_yet)))
  }

  @Test
  fun favorite_isAdded_andRemoved() {
    waitForLibrary()
    rowMenu(SONG, R.string.add_favorite)
    tap(section(R.string.favorites))
    waitFor(row(SONG))

    rowMenu(SONG, R.string.remove_favorite)
    waitFor(hasText(text(R.string.empty_favorites)))
  }

  @Test
  fun search_findsASong_andSaysWhenThereIsNone() {
    waitForLibrary()
    rule.onNode(hasSetTextAction()).performTextInput("abendg")
    waitFor(row(SONG))
    rule.onNode(hasSetTextAction()).performTextReplacement("zzzz")
    waitFor(hasText(text(R.string.no_results, "zzzz")))

    tap(hasContentDescription(text(R.string.clear_search)))
    waitForLibrary()
  }

  @Test
  fun hiddenSong_leavesTheLibrary_andComesBack() {
    waitForLibrary()
    rowMenu(SONG, R.string.hide)
    waitGone(row(SONG))

    appMenu(text(R.string.hidden_files))
    rowMenu(SONG, R.string.unhide)
    waitFor(hasText(text(R.string.empty_hidden)))
    tap(hasContentDescription(text(R.string.back)))
    waitForLibrary()
  }

  @Test
  fun editedTitle_isShownInTheLibrary() {
    waitForLibrary()
    rowMenu(SONG, R.string.edit_tags)
    val title = dialogField() and hasText(SONG)
    waitFor(title)
    rule.onNode(title).performTextReplacement("Aaa")
    tap(inDialog(text(R.string.save)))
    waitFor(row("Aaa"))
    waitGone(row(SONG))
  }

  @Test
  fun sleepTimer_isTurnedOn_andOff() {
    waitForLibrary()
    play(SONG)
    appMenu(text(R.string.sleep_timer))
    tap(inDialog(rule.activity.resources.getQuantityString(R.plurals.minutes, 90, 90)))
    appMenu(text(R.string.sleep_timer_on))
    tap(inDialog(text(R.string.sleep_timer_cancel)))
    openAppMenu()
    waitFor(inMenu(text(R.string.sleep_timer)))
  }

  private companion object {
    const val PLAYLIST = "Test playlist"
  }
}
