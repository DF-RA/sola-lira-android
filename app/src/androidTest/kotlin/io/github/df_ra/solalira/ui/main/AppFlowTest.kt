package io.github.df_ra.solalira.ui.main

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import io.github.df_ra.solalira.R
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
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
  fun playlistSong_isRemovedFromTheMenuOfItsRow() {
    waitForLibrary()
    rowMenu(SONG, R.string.add_to_playlist)
    tap(inDialog(text(R.string.new_playlist)))
    waitFor(dialogField())
    rule.onNode(dialogField()).performTextInput(PLAYLIST)
    tap(inDialog(text(R.string.create)))
    tap(section(R.string.tab_playlists))
    tap(row(PLAYLIST))
    waitFor(row(SONG))

    rowMenu(SONG, R.string.remove_from_playlist)

    waitFor(hasText(text(R.string.empty_playlist)))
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

  @Test
  fun theme_isChosen_andKept() {
    waitForLibrary()
    appMenu(text(R.string.theme))
    tap(inDialog(text(R.string.theme_ocean)))
    waitFor(selectedOption(text(R.string.theme_ocean)))
    assertEquals("OCEAN", saved(SETTINGS, THEME_KEY))

    tap(inDialog(text(R.string.close)))
    waitGone(hasAnyAncestor(isDialog()))
    appMenu(text(R.string.theme))
    waitFor(selectedOption(text(R.string.theme_ocean)))
  }

  @Test
  fun viewOptions_areChosen_andKept() {
    waitForLibrary()
    appMenu(text(R.string.view_options))
    for ((option, key, value) in VIEW_CHOICES) {
      chooseInDialog(text(option))
      waitFor(selectedOption(text(option)))
      assertEquals(value, saved(SETTINGS, key))
    }
    // The tabs of the top replaced the bar of the bottom.
    waitFor(hasText(text(R.string.tab_artists)) and isSelectable())

    tap(inDialog(text(R.string.close)))
    waitGone(hasAnyAncestor(isDialog()))
    appMenu(text(R.string.view_options))
    for ((option, _, _) in VIEW_CHOICES) waitFor(selectedOption(text(option)))
  }

  @Test
  fun newMusic_appearsAfterUpdatingTheLibrary() {
    // Measured on Android 8, in 1.2.0 and in this version: updating the library did not show the
    // music copied into a new folder.
    assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
    waitForLibrary()
    for (path in listOf(NEW_FOLDER_PATH, NEW_DOWNLOADS_PATH)) {
      val copied = shell("rm -rf $path; mkdir -p $path && cp $SOURCE_SONG $path/ && ls $path")
      assertTrue("The test song was not copied to $path: $copied", copied.contains(".mp3"))
    }
    tap(section(R.string.nav_explore))
    waitFor(row(FOLDER))
    rule.onNode(row(NEW_FOLDER)).assertDoesNotExist()
    rule.onNode(row(NEW_DOWNLOADS_FOLDER)).assertDoesNotExist()

    appMenu(text(R.string.rescan))

    // Both the music and the downloads folders are looked at.
    for (folder in listOf(NEW_FOLDER, NEW_DOWNLOADS_FOLDER)) {
      rule.waitUntil(RESCAN_TIMEOUT_MS) { runCatching { rule.onNode(list).performScrollToNode(hasText(folder)) }.isSuccess }
      waitFor(row(folder))
    }
  }

  @Test
  fun chosenPhoto_isApplied_afterTheActivityIsRecreated() {
    waitForLibrary()
    val before = viewModel()
    val album = before.library().albums.first()
    before.onPickCoverFor(album.key)

    // As if the picker were open: the system recreates the activity.
    rule.activityRule.scenario.recreate()
    val after = viewModel()
    assertSame(before, after)
    val photo = File(rule.activity.cacheDir, "photo.png")
    photo.outputStream().use { flatBitmap(Color.RED).compress(Bitmap.CompressFormat.PNG, 100, it) }
    after.onCoverPicked(Uri.fromFile(photo).toString())

    rule.waitUntil(TIMEOUT_MS) { after.library().albums.single { it.key == album.key }.hasCustomCover }
    after.onRemoveCover(album.songs)
    rule.waitUntil(TIMEOUT_MS) { after.library().songs.all { it.customCover == null } }
    photo.delete()
  }

  private fun viewModel() = ViewModelProvider(rule.activity)[MainScreenViewModel::class.java]

  private fun MainScreenViewModel.library() = (uiState.value as MainScreenUiState.Success).library

  /** The copied music must not stay in the index for the next test. */
  @After
  fun removeNewFolder() {
    for ((folder, path) in listOf(NEW_FOLDER to NEW_FOLDER_PATH, NEW_DOWNLOADS_FOLDER to NEW_DOWNLOADS_PATH)) {
      shell("content delete --uri content://media/external/audio/media --where \"_data like '%/$folder/%'\"; rm -rf $path")
    }
  }

  /** An option of the dialog that is chosen: it is scrolled into view first, as the dialog may not fit. */
  private fun chooseInDialog(label: String) {
    waitFor(inDialog(label))
    rule.onNode(inDialog(label)).performScrollTo().performClick()
  }

  private fun selectedOption(label: String): SemanticsMatcher = inDialog(label) and isSelectable() and isSelected()

  private companion object {
    const val PLAYLIST = "Test playlist"
    const val NEW_FOLDER = "JustCopied"
    const val NEW_FOLDER_PATH = "/sdcard/Music/$NEW_FOLDER"
    const val NEW_DOWNLOADS_FOLDER = "JustDownloaded"
    const val NEW_DOWNLOADS_PATH = "/sdcard/Download/$NEW_DOWNLOADS_FOLDER"
    const val SOURCE_SONG = "/sdcard/Music/Prueba/Lethargie.LP/Lethargie-st_lp-02-Abendgebet.mp3"
    const val RESCAN_TIMEOUT_MS = 40_000L

    /** Option of the view dialog, the preference it is saved in and the value it takes. */
    val VIEW_CHOICES =
      listOf(
        Triple(R.string.view_nav_tabs, VIEW_NAV_KEY, "TABS"),
        Triple(R.string.view_music_menu_second, VIEW_MUSIC_MENU_KEY, "ON_SECOND_TAP"),
        Triple(R.string.view_labels_none, VIEW_LABELS_KEY, "NONE"),
        Triple(R.string.view_compact, VIEW_DENSITY_KEY, "COMPACT"),
        Triple(R.string.view_list, VIEW_ALBUMS_KEY, "LIST"),
      )
  }
}
