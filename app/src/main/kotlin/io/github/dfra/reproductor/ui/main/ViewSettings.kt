package io.github.dfra.reproductor.ui.main

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Dónde va la navegación principal de la biblioteca. */
enum class NavStyle {
  /** Barra abajo, al alcance del pulgar: lo que recomienda la guía de Android para 3 a 5 destinos. */
  BOTTOM_BAR,
  /** Pestañas arriba, todas a la vista. */
  TABS,
}

enum class ListDensity {
  /** Dos líneas con carátula. */
  COMFORTABLE,
  /** Una línea sin carátula: caben más canciones por pantalla. */
  COMPACT,
}

enum class AlbumView {
  /** Mosaico de carátulas: la imagen es lo que distingue a un álbum. */
  GRID,
  LIST,
}

/** Cuándo se ve el nombre de cada apartado en la barra inferior. */
enum class NavLabels {
  /** Solo el del apartado en que estás: nombres legibles sin apretar la barra. */
  SELECTED,
  ALWAYS,
  NONE,
}

/** Cuándo se despliega el menú de vistas del apartado de música. */
enum class MusicMenu {
  /** Siempre que se toca el apartado: el menú enseña por sí solo que existe. */
  ON_TAP,
  /** Solo al tocarlo estando ya dentro: volver desde otro apartado cuesta un toque. */
  ON_SECOND_TAP,
}

/** Cómo quiere el usuario ver la biblioteca. */
data class ViewOptions(
  val nav: NavStyle = NavStyle.BOTTOM_BAR,
  val density: ListDensity = ListDensity.COMFORTABLE,
  val albums: AlbumView = AlbumView.GRID,
  val navLabels: NavLabels = NavLabels.ALWAYS,
  val musicMenu: MusicMenu = MusicMenu.ON_TAP,
)

/** Las opciones de vista elegidas, guardadas entre sesiones. */
object ViewSettings {
  private const val PREFS = "ajustes"

  private val _options = MutableStateFlow(ViewOptions())
  val options: StateFlow<ViewOptions> = _options.asStateFlow()

  private inline fun <reified T : Enum<T>> read(saved: String?, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == saved } ?: fallback

  fun load(context: Context) {
    val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val defaults = ViewOptions()
    _options.value =
      ViewOptions(
        nav = read(prefs.getString("vista_nav", null), defaults.nav),
        density = read(prefs.getString("vista_densidad", null), defaults.density),
        albums = read(prefs.getString("vista_albumes", null), defaults.albums),
        navLabels = read(prefs.getString("vista_nombres", null), defaults.navLabels),
        musicMenu = read(prefs.getString("vista_menu_musica", null), defaults.musicMenu),
      )
  }

  fun set(context: Context, options: ViewOptions) {
    _options.value = options
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString("vista_nav", options.nav.name)
      .putString("vista_densidad", options.density.name)
      .putString("vista_albumes", options.albums.name)
      .putString("vista_nombres", options.navLabels.name)
      .putString("vista_menu_musica", options.musicMenu.name)
      .apply()
  }
}