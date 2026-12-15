package io.github.df_ra.solalira.ui.main

import io.github.df_ra.solalira.data.AlbumView
import io.github.df_ra.solalira.data.AppPalette
import io.github.df_ra.solalira.data.ListDensity
import io.github.df_ra.solalira.data.MusicMenu
import io.github.df_ra.solalira.data.NavLabels
import io.github.df_ra.solalira.data.NavStyle
import io.github.df_ra.solalira.data.SettingsRepository
import io.github.df_ra.solalira.data.ViewOptions
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsViewModelTest {
  @Test
  fun state_startsWithWhatTheRepositoryHolds() {
    val repository = FakeSettings(AppPalette.OCEAN, ViewOptions(nav = NavStyle.TABS))
    val viewModel = SettingsViewModel(repository)

    assertEquals(AppPalette.OCEAN, viewModel.palette.value)
    assertEquals(NavStyle.TABS, viewModel.view.value.nav)
  }

  @Test
  fun onPaletteChange_changesTheState_andIsSaved() {
    val repository = FakeSettings()
    val viewModel = SettingsViewModel(repository)

    viewModel.onPaletteChange(AppPalette.CORAL)

    assertEquals(AppPalette.CORAL, viewModel.palette.value)
    assertEquals(listOf(AppPalette.CORAL), repository.savedPalettes)
  }

  @Test
  fun onViewChange_changesTheState_andIsSaved() {
    val repository = FakeSettings()
    val viewModel = SettingsViewModel(repository)
    val chosen =
      ViewOptions(
        nav = NavStyle.TABS,
        density = ListDensity.COMPACT,
        albums = AlbumView.LIST,
        navLabels = NavLabels.NONE,
        musicMenu = MusicMenu.ON_SECOND_TAP,
      )

    viewModel.onViewChange { chosen }

    assertEquals(chosen, viewModel.view.value)
    assertEquals(listOf(chosen), repository.savedViews)
  }
}

/** Keeps the choices in memory and remembers each one it was asked to save. */
private class FakeSettings(palette: AppPalette = AppPalette.VIOLET, view: ViewOptions = ViewOptions()) : SettingsRepository {
  override val palette = MutableStateFlow(palette)
  override val view = MutableStateFlow(view)
  val savedPalettes = mutableListOf<AppPalette>()
  val savedViews = mutableListOf<ViewOptions>()

  override fun setPalette(palette: AppPalette) {
    savedPalettes += palette
    this.palette.value = palette
  }

  override fun updateView(change: (ViewOptions) -> ViewOptions) {
    view.value = change(view.value)
    savedViews += view.value
  }
}
