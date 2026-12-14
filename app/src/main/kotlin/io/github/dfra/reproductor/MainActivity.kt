package io.github.dfra.reproductor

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
import io.github.dfra.reproductor.ui.main.ViewSettings
import io.github.dfra.reproductor.ui.theme.ReproductorTheme
import io.github.dfra.reproductor.ui.theme.ThemeSettings

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    enableEdgeToEdge()
    ThemeSettings.load(this)
    ViewSettings.load(this)
    setContent {
      val palette by ThemeSettings.palette.collectAsStateWithLifecycle()
      ReproductorTheme(palette = palette) { Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MainNavigation() } }
    }
  }
}
