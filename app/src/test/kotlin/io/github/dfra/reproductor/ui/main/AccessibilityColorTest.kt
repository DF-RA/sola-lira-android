package io.github.dfra.reproductor.ui.main

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.dfra.reproductor.ui.theme.AppPalette
import io.github.dfra.reproductor.ui.theme.paletteScheme
import org.junit.Assert.assertTrue
import org.junit.Test

/** Contrast per WCAG: (lighter + 0.05) / (darker + 0.05). */
private fun contrast(a: Color, b: Color): Float {
  val (lighter, darker) = listOf(a.luminance(), b.luminance()).sortedDescending()
  return (lighter + 0.05f) / (darker + 0.05f)
}

class AccessibilityColorTest {
  @Test
  fun placeholderArt_keepsTheWhiteIconReadableInEveryHue() {
    // More than enough seeds to cover every possible hue.
    val worst = (0 until 2000).minOf { seed -> contrast(Color.White, placeholderColors("album $seed").first) }
    assertTrue("the white icon drops to $worst:1 over some gradient", worst >= 3f)
  }

  @Test
  fun everyTheme_meetsTextContrast_inLightAndDark_atEveryContrastLevel() {
    for (palette in AppPalette.entries) for (isDark in listOf(false, true)) for (level in 0..2) {
      val s = paletteScheme(palette, isDark, level)
      val textPairs =
        listOf(
          "text on background" to (s.onBackground to s.background),
          "text on surface" to (s.onSurface to s.surface),
          "secondary text on surface" to (s.onSurfaceVariant to s.surface),
          "secondary text on bottom bar" to (s.onSurfaceVariant to s.surfaceContainer),
          "primary color on surface" to (s.primary to s.surface),
          "text on primary button" to (s.onPrimary to s.primary),
          "text on secondary container" to (s.onSecondaryContainer to s.secondaryContainer),
        )
      for ((name, pair) in textPairs) {
        val ratio = contrast(pair.first, pair.second)
        assertTrue("$palette ${if (isDark) "dark" else "light"} level $level: $name gives $ratio:1", ratio >= 4.5f)
      }
    }
  }
}