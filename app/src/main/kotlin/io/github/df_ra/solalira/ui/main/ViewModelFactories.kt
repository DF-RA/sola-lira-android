package io.github.df_ra.solalira.ui.main

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.df_ra.solalira.data.FileCoverStore
import io.github.df_ra.solalira.data.MediaStoreSongRepository
import io.github.df_ra.solalira.data.PreferencesSettingsRepository
import io.github.df_ra.solalira.data.SystemArtworkRepository
import io.github.df_ra.solalira.data.SqlitePlaylistRepository
import io.github.df_ra.solalira.playback.Media3PlaybackController

/** The settings ViewModel over the preferences of the app. */
internal fun settingsViewModelFactory(context: Context): ViewModelProvider.Factory {
  val appContext = context.applicationContext
  return viewModelFactory { initializer { SettingsViewModel(PreferencesSettingsRepository.shared(appContext)) } }
}

/** The main ViewModel over the phone's music, the database, the player and the cover files. */
internal fun mainScreenViewModelFactory(context: Context): ViewModelProvider.Factory {
  val appContext = context.applicationContext
  return viewModelFactory {
    initializer {
      val database = SqlitePlaylistRepository(appContext)
      MainScreenViewModel(
        MediaStoreSongRepository(appContext),
        Media3PlaybackController(appContext),
        database,
        database,
        SystemArtworkRepository(appContext),
        createSavedStateHandle(),
        FileCoverStore(appContext),
      )
    }
  }
}
