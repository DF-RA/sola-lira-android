package io.github.df_ra.solalira.data

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import io.github.df_ra.solalira.ui.main.AppTest
import io.github.df_ra.solalira.ui.main.SettingsViewModel
import io.github.df_ra.solalira.ui.main.settingsViewModelFactory
import org.junit.Assert.assertEquals
import org.junit.Test

/** The choices of the user as the real preferences keep them. */
class SettingsRepositoryTest : AppTest() {
  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private val prefs = context.getSharedPreferences(SETTINGS, 0)

  /** What an activity gets when it opens: its own ViewModel, over the one repository of the process. */
  private fun settingsViewModelOfANewActivity(): SettingsViewModel =
    ViewModelProvider(ViewModelStore(), settingsViewModelFactory(context))[SettingsViewModel::class.java]

  @Test
  fun settingsNeverSaved_haveTheDefaults() {
    prefs.edit().clear().commit()

    val repository = PreferencesSettingsRepository(context)

    assertEquals(AppPalette.VIOLET, repository.palette.value)
    assertEquals(ViewOptions(), repository.view.value)
  }

  @Test
  fun unknownSavedValues_giveTheDefaults() {
    prefs
      .edit()
      .putString(THEME_KEY, "NEON")
      .putString(VIEW_NAV_KEY, "SIDEWAYS")
      .putString(VIEW_DENSITY_KEY, "")
      .putString(VIEW_ALBUMS_KEY, "grid")
      .putString(VIEW_LABELS_KEY, "NEVER")
      .putString(VIEW_MUSIC_MENU_KEY, "ALWAYS")
      .commit()

    val repository = PreferencesSettingsRepository(context)

    assertEquals(AppPalette.VIOLET, repository.palette.value)
    assertEquals(ViewOptions(), repository.view.value)
  }

  @Test
  fun settingsSavedByVersion120_areRespectedOnOpening() {
    prefs.edit().putString(THEME_KEY, "OCEAN").putString(VIEW_NAV_KEY, "TABS").commit()

    val repository = PreferencesSettingsRepository(context)

    assertEquals(AppPalette.OCEAN, repository.palette.value)
    assertEquals(ViewOptions(nav = NavStyle.TABS), repository.view.value)
  }

  @Test
  fun setPalette_changesTheState_andIsSavedUnderTheSameName() {
    val repository = PreferencesSettingsRepository(context)

    repository.setPalette(AppPalette.AMBER)

    assertEquals(AppPalette.AMBER, repository.palette.value)
    assertEquals("AMBER", prefs.getString(THEME_KEY, null))
    assertEquals(AppPalette.AMBER, PreferencesSettingsRepository(context).palette.value)
  }

  @Test
  fun updateView_changesTheState_andSavesEachOptionUnderTheSameName() {
    val repository = PreferencesSettingsRepository(context)
    val chosen =
      ViewOptions(
        nav = NavStyle.TABS,
        density = ListDensity.COMPACT,
        albums = AlbumView.LIST,
        navLabels = NavLabels.NONE,
        musicMenu = MusicMenu.ON_SECOND_TAP,
      )

    repository.updateView { chosen }

    assertEquals(chosen, repository.view.value)
    assertEquals(
      listOf("TABS", "COMPACT", "LIST", "NONE", "ON_SECOND_TAP"),
      listOf(VIEW_NAV_KEY, VIEW_DENSITY_KEY, VIEW_ALBUMS_KEY, VIEW_LABELS_KEY, VIEW_MUSIC_MENU_KEY).map { prefs.getString(it, null) },
    )
    assertEquals(chosen, PreferencesSettingsRepository(context).view.value)
  }

  @Test
  fun twoSettingsViewModels_shareOneStateOfTheSettings_andNeitherSavesOverTheOther() {
    val first = settingsViewModelOfANewActivity()
    // A second activity opens while the first is alive: the notification used to do that.
    val second = settingsViewModelOfANewActivity()

    second.onViewChange { it.copy(density = ListDensity.COMPACT) }
    assertEquals(ListDensity.COMPACT, first.view.value.density)

    first.onViewChange { it.copy(albums = AlbumView.LIST) }
    assertEquals(ViewOptions(density = ListDensity.COMPACT, albums = AlbumView.LIST), second.view.value)
    assertEquals("COMPACT", prefs.getString(VIEW_DENSITY_KEY, null))
    assertEquals("LIST", prefs.getString(VIEW_ALBUMS_KEY, null))

    first.onPaletteChange(AppPalette.CORAL)
    assertEquals(AppPalette.CORAL, second.palette.value)
    assertEquals("CORAL", prefs.getString(THEME_KEY, null))
  }

  @Test
  fun aSettingsViewModelCreatedLater_startsFromWhatTheOthersSaved() {
    settingsViewModelOfANewActivity().onViewChange { it.copy(density = ListDensity.COMPACT) }

    assertEquals(ListDensity.COMPACT, settingsViewModelOfANewActivity().view.value.density)
  }
}
