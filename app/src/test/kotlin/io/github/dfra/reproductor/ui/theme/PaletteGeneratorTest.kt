package io.github.dfra.reproductor.ui.theme

import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeVibrant
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Genera `Palettes.kt`: los colores de cada tema de la app, calculados con el algoritmo de color de
 * Material 3 a partir de un color base, en claro y oscuro y con tres niveles de contraste. Así los
 * tonos no se eligen a ojo y cada pareja texto/fondo cumple el contraste que Material garantiza.
 *
 * Para cambiar o añadir un tema: editar [SEEDS], correr esta prueba y copiar
 * `app/build/generated-palettes/Palettes.kt` a `app/src/main/kotlin/.../ui/theme/`.
 */
class PaletteGeneratorTest {
  /** Nombre del tema en el código → color base. El primero es el tema por defecto. */
  private val seeds =
    linkedMapOf(
      "VIOLET" to 0xFF7C4DFF.toInt(),
      "CORAL" to 0xFFFF4F7B.toInt(),
      "EMERALD" to 0xFF00B777.toInt(),
      "OCEAN" to 0xFF0091C9.toInt(),
      "AMBER" to 0xFFFFA000.toInt(),
    )

  /** Los papeles de color en el orden en que `Palettes.kt` los lee. */
  private val roles =
    listOf(
      "primary", "onPrimary", "primaryContainer", "onPrimaryContainer",
      "secondary", "onSecondary", "secondaryContainer", "onSecondaryContainer",
      "tertiary", "onTertiary", "tertiaryContainer", "onTertiaryContainer",
      "error", "onError", "errorContainer", "onErrorContainer",
      "background", "onBackground", "surface", "onSurface",
      "surfaceVariant", "onSurfaceVariant", "outline", "outlineVariant",
      "scrim", "inverseSurface", "inverseOnSurface", "inversePrimary",
      "surfaceDim", "surfaceBright", "surfaceContainerLowest", "surfaceContainerLow",
      "surfaceContainer", "surfaceContainerHigh", "surfaceContainerHighest",
    )

  private val contrastLevels = listOf(0.0, 0.5, 1.0)

  private fun colorsFor(seed: Int, isDark: Boolean, contrast: Double): List<Int> {
    val scheme = SchemeVibrant(Hct.fromInt(seed), isDark, contrast)
    val colors = MaterialDynamicColors()
    return roles.map { role ->
      // Según la versión de la librería, cada papel es un método (`primary()`) o una propiedad.
      val getter = "get" + role.replaceFirstChar { it.uppercase() }
      val method = colors.javaClass.methods.first { it.parameterCount == 0 && (it.name == role || it.name == getter) }
      val dynamicColor = method.invoke(colors)
      dynamicColor.javaClass.getMethod("getArgb", com.materialkolor.dynamiccolor.DynamicScheme::class.java)
        .invoke(dynamicColor, scheme) as Int
    }
  }

  @Test
  fun generatePalettes() {
    val out = StringBuilder()
    out.appendLine("// Archivo generado por PaletteGeneratorTest. No editar a mano: cambiar los colores base y regenerar.")
    out.appendLine("package io.github.dfra.reproductor.ui.theme")
    out.appendLine()
    out.appendLine("/** Papeles de color, en el orden de cada arreglo: ${roles.joinToString(", ")}. */")
    out.appendLine("internal const val PALETTE_ROLE_COUNT = ${roles.size}")
    out.appendLine()
    out.appendLine("/** Color base de cada tema, para mostrarlo como muestra al elegir. */")
    out.appendLine("internal val PALETTE_SEEDS: Map<String, Long> = mapOf(")
    seeds.forEach { (name, seed) -> out.appendLine("  \"$name\" to 0x${"%08X".format(seed)},") }
    out.appendLine(")")
    out.appendLine()
    out.appendLine("/** Clave: tema, \"L\" o \"D\" (claro u oscuro) y nivel de contraste 0, 1 o 2. */")
    out.appendLine("internal val PALETTE_COLORS: Map<String, LongArray> = mapOf(")
    for ((name, seed) in seeds) {
      for (isDark in listOf(false, true)) {
        contrastLevels.forEachIndexed { level, contrast ->
          val values = colorsFor(seed, isDark, contrast).joinToString(", ") { "0x${"%08X".format(it)}" }
          out.appendLine("  \"${name}_${if (isDark) "D" else "L"}_$level\" to longArrayOf($values),")
        }
      }
    }
    out.appendLine(")")

    val file = File("build/generated-palettes/Palettes.kt")
    file.parentFile.mkdirs()
    file.writeText(out.toString())
    assertTrue(file.length() > 1000)
  }
}
