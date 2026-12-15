package io.github.df_ra.solalira

import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.df_ra.solalira.ui.main.SettingsViewModel
import io.github.df_ra.solalira.ui.main.settingsViewModelFactory
import io.github.df_ra.solalira.ui.theme.SolaLiraTheme

class MainActivity : ComponentActivity() {
  // Created when setContent first asks for it, so the saved theme is known before the first frame.
  private val settings: SettingsViewModel by viewModels { settingsViewModelFactory(this) }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // The layout is designed for tall screens: on phones the app does not rotate. Tablets do.
    if (resources.configuration.smallestScreenWidthDp < 600) {
      requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    // The app is always dark: light icons in the system bars, whatever the phone mode.
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      val palette by settings.palette.collectAsStateWithLifecycle()
      SolaLiraTheme(palette = palette) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MainNavigation(settings) }
      }
    }
  }
}
