package io.github.df_ra.solalira.ui.main

import androidx.lifecycle.ViewModel
import io.github.df_ra.solalira.data.AppPalette
import io.github.df_ra.solalira.data.SettingsRepository
import io.github.df_ra.solalira.data.ViewOptions
import kotlinx.coroutines.flow.StateFlow

/** The theme and the view options: what the user chose for how the app looks. */
class SettingsViewModel(private val settings: SettingsRepository) : ViewModel() {
  val palette: StateFlow<AppPalette> = settings.palette
  val view: StateFlow<ViewOptions> = settings.view

  fun onPaletteChange(palette: AppPalette) = settings.setPalette(palette)

  fun onViewChange(change: (ViewOptions) -> ViewOptions) = settings.updateView(change)
}
