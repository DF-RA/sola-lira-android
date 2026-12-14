package io.github.df_ra.solalira

import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.df_ra.solalira.ui.main.ViewSettings
import io.github.df_ra.solalira.ui.theme.SolaLiraTheme
import io.github.df_ra.solalira.ui.theme.ThemeSettings

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // The layout is designed for tall screens: on phones the app does not rotate. Tablets do.
    if (resources.configuration.smallestScreenWidthDp < 600) {
      requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    enableEdgeToEdge()
    ThemeSettings.load(this)
    ViewSettings.load(this)
    setContent {
      val palette by ThemeSettings.palette.collectAsStateWithLifecycle()
      SolaLiraTheme(palette = palette) { Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MainNavigation() } }
    }
  }
}
