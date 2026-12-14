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

package io.github.df_ra.solalira.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The color themes the user can choose. The first one is the default. */
enum class AppPalette {
  VIOLET,
  CORAL,
  EMERALD,
  OCEAN,
  AMBER;

  /** Seed color of the theme, to show it as a swatch. */
  val seed: Color
    get() = Color(PALETTE_SEEDS.getValue(name))
}

/**
 * Colors of [palette] in light or dark. [contrastLevel] is 0 (normal), 1 (medium) or 2 (high);
 * all three come from the same seed color with the Material 3 algorithm (see PaletteGeneratorTest).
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
    ).withBrandSurfaces()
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
 * Contrast level the user asked for in the system accessibility settings (available since
 * Android 14): 0 normal, 1 medium, 2 high. On earlier versions it is always 0.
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

/** The theme chosen by the user, kept between sessions. */
object ThemeSettings {
  private const val PREFS = "settings"
  private const val KEY = "theme"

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

/** Background of the launcher icon; the app uses it as its own background. */
internal val BrandBackground = Color(0xFF1E1B2E)

/**
 * Replaces the surfaces of a dark scheme with the icon background and lighter steps of it, so that
 * bars, menus and dialogs still stand out. The accent colors of the palette are kept.
 */
private fun ColorScheme.withBrandSurfaces(): ColorScheme {
  fun lifted(fraction: Float) = lerp(BrandBackground, Color.White, fraction)
  return copy(
    background = BrandBackground,
    surface = BrandBackground,
    surfaceDim = BrandBackground,
    surfaceBright = lifted(0.16f),
    surfaceContainerLowest = lerp(BrandBackground, Color.Black, 0.25f),
    surfaceContainerLow = lifted(0.04f),
    surfaceContainer = lifted(0.07f),
    surfaceContainerHigh = lifted(0.11f),
    surfaceContainerHighest = lifted(0.15f),
  )
}

/** The app is always dark, whatever the phone setting: its background is the one of the icon. */
@Composable
fun SolaLiraTheme(palette: AppPalette = AppPalette.entries.first(), content: @Composable () -> Unit) {
  val contrastLevel = systemContrastLevel(LocalContext.current)
  MaterialTheme(
    colorScheme = paletteScheme(palette, isDark = true, contrastLevel),
    typography = Typography,
    content = content,
  )
}
