package io.github.dfra.reproductor.ui.main

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the main navigation of the library goes. */
enum class NavStyle {
  /** Bar at the bottom, within thumb reach: what the Android guidelines recommend for 3 to 5 destinations. */
  BOTTOM_BAR,
  /** Tabs at the top, all in view. */
  TABS,
}

enum class ListDensity {
  /** Two lines with cover. */
  COMFORTABLE,
  /** One line without cover: more songs fit per screen. */
  COMPACT,
}

enum class AlbumView {
  /** Grid of covers: the image is what tells an album apart. */
  GRID,
  LIST,
}

/** When the name of each section is shown in the bottom bar. */
enum class NavLabels {
  /** Only that of the section you are in: readable names without crowding the bar. */
  SELECTED,
  ALWAYS,
  NONE,
}

/** When the views menu of the music section opens. */
enum class MusicMenu {
  /** Whenever the section is tapped: the menu shows by itself that it exists. */
  ON_TAP,
  /** Only when tapped while already in it: coming back from another section takes one tap. */
  ON_SECOND_TAP,
}

/** How the user wants to see the library. */
data class ViewOptions(
  val nav: NavStyle = NavStyle.BOTTOM_BAR,
  val density: ListDensity = ListDensity.COMFORTABLE,
  val albums: AlbumView = AlbumView.GRID,
  val navLabels: NavLabels = NavLabels.ALWAYS,
  val musicMenu: MusicMenu = MusicMenu.ON_TAP,
)

/** The chosen view options, kept between sessions. */
object ViewSettings {
  private const val PREFS = "settings"

  private val _options = MutableStateFlow(ViewOptions())
  val options: StateFlow<ViewOptions> = _options.asStateFlow()

  private inline fun <reified T : Enum<T>> read(saved: String?, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == saved } ?: fallback

  fun load(context: Context) {
    val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val defaults = ViewOptions()
    _options.value =
      ViewOptions(
        nav = read(prefs.getString("view_nav", null), defaults.nav),
        density = read(prefs.getString("view_density", null), defaults.density),
        albums = read(prefs.getString("view_albums", null), defaults.albums),
        navLabels = read(prefs.getString("view_labels", null), defaults.navLabels),
        musicMenu = read(prefs.getString("view_music_menu", null), defaults.musicMenu),
      )
  }

  fun set(context: Context, options: ViewOptions) {
    _options.value = options
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString("view_nav", options.nav.name)
      .putString("view_density", options.density.name)
      .putString("view_albums", options.albums.name)
      .putString("view_labels", options.navLabels.name)
      .putString("view_music_menu", options.musicMenu.name)
      .apply()
  }
}