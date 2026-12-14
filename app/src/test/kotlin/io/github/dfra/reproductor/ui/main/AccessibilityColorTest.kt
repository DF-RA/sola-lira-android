package io.github.dfra.reproductor.ui.main

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.dfra.reproductor.ui.theme.AppPalette
import io.github.dfra.reproductor.ui.theme.paletteScheme
import org.junit.Assert.assertTrue
import org.junit.Test

/** Contraste según WCAG: (más claro + 0,05) / (más oscuro + 0,05). */
private fun contrast(a: Color, b: Color): Float {
  val (lighter, darker) = listOf(a.luminance(), b.luminance()).sortedDescending()
  return (lighter + 0.05f) / (darker + 0.05f)
}

class AccessibilityColorTest {
  @Test
  fun placeholderArt_keepsTheWhiteIconReadableInEveryHue() {
    // Semillas de sobra para recorrer todos los tonos posibles.
    val worst = (0 until 2000).minOf { seed -> contrast(Color.White, placeholderColors("álbum $seed").first) }
    assertTrue("el icono blanco baja a $worst:1 sobre algún degradado", worst >= 3f)
  }

  @Test
  fun everyTheme_meetsTextContrast_inLightAndDark_atEveryContrastLevel() {
    for (palette in AppPalette.entries) for (isDark in listOf(false, true)) for (level in 0..2) {
      val s = paletteScheme(palette, isDark, level)
      val textPairs =
        listOf(
          "texto sobre fondo" to (s.onBackground to s.background),
          "texto sobre superficie" to (s.onSurface to s.surface),
          "texto secundario sobre superficie" to (s.onSurfaceVariant to s.surface),
          "texto secundario sobre barra inferior" to (s.onSurfaceVariant to s.surfaceContainer),
          "color principal sobre superficie" to (s.primary to s.surface),
          "texto sobre botón principal" to (s.onPrimary to s.primary),
          "texto sobre contenedor secundario" to (s.onSecondaryContainer to s.secondaryContainer),
        )
      for ((name, pair) in textPairs) {
        val ratio = contrast(pair.first, pair.second)
        assertTrue("$palette ${if (isDark) "oscuro" else "claro"} nivel $level: $name da $ratio:1", ratio >= 4.5f)
      }
    }
  }
}