package io.github.df_ra.solalira.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The color themes the user can choose. The first one is the default. */
enum class AppPalette {
  VIOLET,
  CORAL,
  EMERALD,
  OCEAN,
  AMBER,
}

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

/** What the user chose for how the app looks, kept between sessions. */
interface SettingsRepository {
  val palette: StateFlow<AppPalette>
  val view: StateFlow<ViewOptions>

  fun setPalette(palette: AppPalette)

  /** Changes the view options from the ones in force when it runs; the rest are kept as they are. */
  fun updateView(change: (ViewOptions) -> ViewOptions)
}

/**
 * Keeps the choices in the `settings` preferences. The app uses the one that [shared] gives, the
 * same for every activity: all of them see a change at once, and none can save over what another chose.
 */
class PreferencesSettingsRepository internal constructor(context: Context) : SettingsRepository {
  private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  private val _palette = MutableStateFlow(readPalette())
  override val palette: StateFlow<AppPalette> = _palette.asStateFlow()

  private val _view = MutableStateFlow(readView())
  override val view: StateFlow<ViewOptions> = _view.asStateFlow()

  private inline fun <reified T : Enum<T>> read(key: String, fallback: T): T {
    val saved = prefs.getString(key, null)
    return enumValues<T>().firstOrNull { it.name == saved } ?: fallback
  }

  private fun readPalette(): AppPalette = read(THEME_KEY, AppPalette.entries.first())

  private fun readView(): ViewOptions {
    val defaults = ViewOptions()
    return ViewOptions(
      nav = read("view_nav", defaults.nav),
      density = read("view_density", defaults.density),
      albums = read("view_albums", defaults.albums),
      navLabels = read("view_labels", defaults.navLabels),
      musicMenu = read("view_music_menu", defaults.musicMenu),
    )
  }

  override fun setPalette(palette: AppPalette) {
    _palette.value = palette
    prefs.edit().putString(THEME_KEY, palette.name).apply()
  }

  override fun updateView(change: (ViewOptions) -> ViewOptions) {
    _view.update(change)
    val options = _view.value
    prefs
      .edit()
      .putString("view_nav", options.nav.name)
      .putString("view_density", options.density.name)
      .putString("view_albums", options.albums.name)
      .putString("view_labels", options.navLabels.name)
      .putString("view_music_menu", options.musicMenu.name)
      .apply()
  }

  companion object {
    private const val PREFS = "settings"
    private const val THEME_KEY = "theme"

    private var instance: PreferencesSettingsRepository? = null

    /** The repository of the process; it is created the first time it is asked for. */
    @Synchronized
    fun shared(context: Context): PreferencesSettingsRepository =
      instance ?: PreferencesSettingsRepository(context).also { instance = it }
  }
}
