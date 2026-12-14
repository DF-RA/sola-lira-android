/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.dfra.reproductor.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Los temas de color que el usuario puede elegir. El primero es el de fábrica. */
enum class AppPalette {
  VIOLET,
  CORAL,
  EMERALD,
  OCEAN,
  AMBER;

  /** Color base del tema, para mostrarlo como muestra. */
  val seed: Color
    get() = Color(PALETTE_SEEDS.getValue(name))
}

/**
 * Colores de [palette] en claro u oscuro. [contrastLevel] es 0 (normal), 1 (medio) o 2 (alto);
 * los tres salen del mismo color base con el algoritmo de Material 3 (ver PaletteGeneratorTest).
 */
internal fun paletteScheme(palette: AppPalette, isDark: Boolean, contrastLevel: Int): ColorScheme {
  val c = PALETTE_COLORS.getValue("${palette.name}_${if (isDark) "D" else "L"}_${contrastLevel.coerceIn(0, 2)}")
  return if (isDark) {
    darkColorScheme(
      primary = Color(c[0]),
      onPrimary = Color(c[1]),
      primaryContainer = Color(c[2]),
      onPrimaryContainer = Color(c[3]),
      secondary = Color(c[4]),
      onSecondary = Color(c[5]),
      secondaryContainer = Color(c[6]),
      onSecondaryContainer = Color(c[7]),
      tertiary = Color(c[8]),
      onTertiary = Color(c[9]),
      tertiaryContainer = Color(c[10]),
      onTertiaryContainer = Color(c[11]),
      error = Color(c[12]),
      onError = Color(c[13]),
      errorContainer = Color(c[14]),
      onErrorContainer = Color(c[15]),
      background = Color(c[16]),
      onBackground = Color(c[17]),
      surface = Color(c[18]),
      onSurface = Color(c[19]),
      surfaceVariant = Color(c[20]),
      onSurfaceVariant = Color(c[21]),
      outline = Color(c[22]),
      outlineVariant = Color(c[23]),
      scrim = Color(c[24]),
      inverseSurface = Color(c[25]),
      inverseOnSurface = Color(c[26]),
      inversePrimary = Color(c[27]),
      surfaceDim = Color(c[28]),
      surfaceBright = Color(c[29]),
      surfaceContainerLowest = Color(c[30]),
      surfaceContainerLow = Color(c[31]),
      surfaceContainer = Color(c[32]),
      surfaceContainerHigh = Color(c[33]),
      surfaceContainerHighest = Color(c[34]),
    )
  } else {
    lightColorScheme(
      primary = Color(c[0]),
      onPrimary = Color(c[1]),
      primaryContainer = Color(c[2]),
      onPrimaryContainer = Color(c[3]),
      secondary = Color(c[4]),
      onSecondary = Color(c[5]),
      secondaryContainer = Color(c[6]),
      onSecondaryContainer = Color(c[7]),
      tertiary = Color(c[8]),
      onTertiary = Color(c[9]),
      tertiaryContainer = Color(c[10]),
      onTertiaryContainer = Color(c[11]),
      error = Color(c[12]),
      onError = Color(c[13]),
      errorContainer = Color(c[14]),
      onErrorContainer = Color(c[15]),
      background = Color(c[16]),
      onBackground = Color(c[17]),
      surface = Color(c[18]),
      onSurface = Color(c[19]),
      surfaceVariant = Color(c[20]),
      onSurfaceVariant = Color(c[21]),
      outline = Color(c[22]),
      outlineVariant = Color(c[23]),
      scrim = Color(c[24]),
      inverseSurface = Color(c[25]),
      inverseOnSurface = Color(c[26]),
      inversePrimary = Color(c[27]),
      surfaceDim = Color(c[28]),
      surfaceBright = Color(c[29]),
      surfaceContainerLowest = Color(c[30]),
      surfaceContainerLow = Color(c[31]),
      surfaceContainer = Color(c[32]),
      surfaceContainerHigh = Color(c[33]),
      surfaceContainerHighest = Color(c[34]),
    )
  }
}

/**
 * Nivel de contraste que el usuario pidió en los ajustes de accesibilidad del sistema (existe
 * desde Android 14): 0 normal, 1 medio, 2 alto. En versiones anteriores siempre es 0.
 */
internal fun systemContrastLevel(context: Context): Int {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return 0
  val contrast = (context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.contrast ?: return 0
  return when {
    contrast >= 0.75f -> 2
    contrast >= 0.25f -> 1
    else -> 0
  }
}

/** El tema elegido por el usuario, guardado entre sesiones. */
object ThemeSettings {
  private const val PREFS = "ajustes"
  private const val KEY = "tema"

  private val _palette = MutableStateFlow(AppPalette.entries.first())
  val palette: StateFlow<AppPalette> = _palette.asStateFlow()

  fun load(context: Context) {
    val saved = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
    AppPalette.entries.firstOrNull { it.name == saved }?.let { _palette.value = it }
  }

  fun set(context: Context, palette: AppPalette) {
    _palette.value = palette
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, palette.name).apply()
  }
}

@Composable
fun ReproductorTheme(
  palette: AppPalette = AppPalette.entries.first(),
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val contrastLevel = systemContrastLevel(LocalContext.current)
  MaterialTheme(
    colorScheme = paletteScheme(palette, darkTheme, contrastLevel),
    typography = Typography,
    content = content,
  )
}
