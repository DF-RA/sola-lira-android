package io.github.df_ra.solalira.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.df_ra.solalira.data.Song
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI tests for [io.github.df_ra.solalira.ui.main.MainScreen]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Before
  fun setup() {
    composeTestRule.setContent {
      MainScreen(
        uiState = MainScreenUiState.Success(io.github.df_ra.solalira.data.Library.from(FAKE_SONGS)),
        permissionDenied = false,
        onRequestPermission = {},
      )
    }
  }

  @Test
  fun songs_areListed() {
    FAKE_SONGS.forEach { composeTestRule.onNodeWithText(it.title).assertExists() }
  }
}

private val FAKE_SONGS =
  listOf(
    Song(1, "Sample1", "Artist", "Album", 1, 60_000),
    Song(2, "Sample2", null, null, 2, 120_000),
  )
