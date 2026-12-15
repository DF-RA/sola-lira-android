package io.github.df_ra.solalira.ui.main

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.data.GroupKind
import io.github.df_ra.solalira.data.Library
import io.github.df_ra.solalira.data.NavStyle
import io.github.df_ra.solalira.data.Playlist
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.SongGroup
import io.github.df_ra.solalira.data.ViewOptions
import org.junit.Test

/**
 * What the screen shows for each kind of group: names, empty messages and menus. The groups are
 * built here, so each kind can be tried on its own, with no name and with no songs.
 */
class GroupKindOnScreenTest : AppTest() {
  private val tagged = Song(1, TITLE, "Artist", "Album", 7, 60_000, folder = "Music", fileName = "t.mp3", genre = "Rock")
  private val playlist = Playlist(5, "Trip", emptyList())

  /** The key says nothing about the kind: the screen has to go by [kind]. */
  private fun group(kind: GroupKind, title: String? = null, songs: List<Song> = listOf(tagged)) =
    SongGroup(key = "key-${kind.name}", kind = kind, title = title, songs = songs)

  private fun opened(kind: GroupKind, title: String? = null, songs: List<Song> = listOf(tagged)) = OpenGroup(group(kind, title, songs))

  private fun openPlaylist(songs: List<Song> = listOf(tagged)) =
    OpenGroup(group(GroupKind.PLAYLIST, playlist.name, songs), playlist)

  /** Tells which case failed. */
  private fun case(name: Any, block: () -> Unit) {
    try {
      block()
    } catch (e: Throwable) {
      throw AssertionError("$name: ${e.message}", e)
    }
  }

  /** The activity already set its own content, so the screen under test goes in a view of its own. */
  private fun setScreen(content: @Composable () -> Unit) {
    rule.runOnUiThread { rule.activity.setContentView(ComposeView(rule.activity).apply { setContent(content) }) }
  }

  private fun show(open: OpenGroup?) {
    setScreen {
      MainScreen(
        uiState = MainScreenUiState.Success(Library.from(listOf(tagged))),
        permissionDenied = false,
        onRequestPermission = {},
        openGroup = open,
        view = TABS,
      )
    }
  }

  private fun texts(vararg ids: Int) = ids.map { text(it) }

  private fun assertOnly(expected: String, among: List<String>) {
    waitFor(hasText(expected))
    rule.onAllNodes(hasText(expected)).assertCountEquals(1)
    among.filter { it != expected }.forEach { rule.onAllNodes(hasText(it)).assertCountEquals(0) }
  }

  @Test
  fun groupWithNoName_showsTheUnknownNameOfItsKind() {
    val names =
      listOf(
        GroupKind.ALBUM to R.string.unknown_album,
        GroupKind.ARTIST to R.string.unknown_artist,
        GroupKind.GENRE to R.string.unknown_genre,
        GroupKind.FOLDER to R.string.unknown_folder,
        GroupKind.HIDDEN to R.string.hidden_files,
        GroupKind.DUPLICATES to R.string.duplicates,
        GroupKind.FAVORITES to R.string.favorites,
      )
    val all = texts(*names.map { it.second }.toIntArray())
    for ((kind, name) in names) {
      case(kind) {
        show(opened(kind))
        assertOnly(text(name), all)
      }
    }
  }

  @Test
  fun groupWithAName_showsIt_andNotTheUnknownOne() {
    val unknown = texts(R.string.unknown_album, R.string.unknown_artist, R.string.unknown_genre, R.string.unknown_folder)
    for (kind in listOf(GroupKind.ALBUM, GroupKind.ARTIST, GroupKind.GENRE, GroupKind.FOLDER)) {
      case(kind) {
        show(opened(kind, title = "Own name"))
        assertOnly("Own name", unknown)
      }
    }
  }

  @Test
  fun emptyGroup_showsTheMessageOfItsKind() {
    val messages =
      listOf(
        "hidden" to (opened(GroupKind.HIDDEN, songs = emptyList()) to R.string.empty_hidden),
        "duplicates" to (opened(GroupKind.DUPLICATES, songs = emptyList()) to R.string.empty_duplicates),
        "playlist" to (openPlaylist(emptyList()) to R.string.empty_playlist),
      )
    val all = texts(R.string.empty_hidden, R.string.empty_duplicates, R.string.empty_playlist, R.string.empty_favorites)
    for ((name, shown) in messages) {
      case(name) {
        show(shown.first)
        assertOnly(text(shown.second), all)
      }
    }
  }

  @Test
  fun songMenu_hasTheOptionsOfTheListItIsShownIn() {
    val common =
      texts(
        R.string.play_next,
        R.string.add_favorite,
        R.string.add_to_playlist,
        R.string.go_to_album,
        R.string.go_to_artist,
        R.string.edit_tags,
        R.string.details,
        R.string.share,
        R.string.hide,
      )
    val playlistOnly = texts(R.string.move_up, R.string.move_down, R.string.remove_from_playlist)
    val hiddenOnly = texts(R.string.unhide)
    val deleteFile = texts(R.string.delete_file)
    val canDelete = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    val everything = common + playlistOnly + hiddenOnly + deleteFile
    val cases =
      listOf(
        "hidden" to (opened(GroupKind.HIDDEN) to texts(R.string.unhide, R.string.details)),
        "duplicates" to (opened(GroupKind.DUPLICATES) to common + if (canDelete) deleteFile else emptyList()),
        "playlist" to (openPlaylist() to common + playlistOnly),
        "album" to (opened(GroupKind.ALBUM, "Album") to common),
      )
    for ((name, shown) in cases) {
      case(name) {
        show(shown.first)
        openRowMenu(TITLE)
        // Each option once: the row itself shows none of these texts.
        everything.forEach { option ->
          rule.onAllNodes(inMenu(option)).assertCountEquals(if (option in shown.second) 1 else 0)
        }
      }
    }
  }

  @Test
  fun songRow_offersTheScreenReaderActions_exceptInTheHiddenList() {
    val actions = SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)
    for ((kind, expected) in listOf(GroupKind.ALBUM to 1, GroupKind.HIDDEN to 0, GroupKind.DUPLICATES to 1)) {
      case(kind) {
        show(opened(kind))
        waitFor(hasText(TITLE))
        rule.onAllNodes(actions).assertCountEquals(expected)
      }
    }
  }

  @Test
  fun groupMenu_hasTheOptionsOfItsKind() {
    val shuffle = text(R.string.shuffle_group)
    val genre = text(R.string.assign_genre)
    val hide = text(R.string.hide_group)
    val pick = text(R.string.pick_cover)
    val remove = text(R.string.remove_cover)
    val everything = listOf(shuffle, genre, hide, pick, remove)
    val chosen = listOf(tagged.copy(customCover = "chosen.png"))
    val cases =
      listOf(
        "album" to (opened(GroupKind.ALBUM, "Album") to listOf(shuffle, genre, hide, pick)),
        "album with a chosen cover" to (opened(GroupKind.ALBUM, "Album", chosen) to listOf(shuffle, genre, hide, pick, remove)),
        "artist" to (opened(GroupKind.ARTIST, "Artist", chosen) to listOf(shuffle, genre, hide)),
        "genre" to (opened(GroupKind.GENRE, "Genre", chosen) to listOf(shuffle, genre, hide)),
        "folder" to (opened(GroupKind.FOLDER, "Folder", chosen) to listOf(shuffle, genre, hide)),
        "playlist" to (openPlaylist(chosen) to listOf(shuffle, genre, hide)),
        "hidden" to (opened(GroupKind.HIDDEN) to listOf(shuffle)),
        "duplicates" to (opened(GroupKind.DUPLICATES) to listOf(shuffle, genre, hide)),
      )
    for ((name, shown) in cases) {
      case(name) {
        show(shown.first)
        openAppMenu()
        everything.forEach { option -> rule.onAllNodes(inMenu(option)).assertCountEquals(if (option in shown.second) 1 else 0) }
      }
    }
  }

  @Test
  fun albumWithNoArtist_saysUnknownArtist_inTheList_andOtherGroupsSayNothing() {
    val kinds = listOf(GroupKind.ALBUM, GroupKind.ARTIST, GroupKind.GENRE, GroupKind.FOLDER)
    for (kind in kinds) {
      case(kind) {
        setScreen { GroupList(listOf(group(kind, title = "Group")), ScreenActions(), onDialog = {}) }
        // The name is its own; for an album, the artist is the one that is missing.
        waitFor(hasText("Group"))
        rule.onAllNodes(hasText(text(R.string.unknown_artist))).assertCountEquals(if (kind == GroupKind.ALBUM) 1 else 0)
      }
    }
  }

  private companion object {
    /** Tabs instead of the bottom bar: the bar repeats the name of the favorites. */
    val TABS = ViewOptions(nav = NavStyle.TABS)

    const val TITLE = "Tagged song"
  }
}
