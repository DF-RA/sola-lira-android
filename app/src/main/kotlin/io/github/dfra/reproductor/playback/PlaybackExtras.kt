package io.github.dfra.reproductor.playback

import android.content.Context
import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Una banda del ecualizador: su frecuencia central y su nivel actual en milibelios. */
data class EqualizerBand(val centerHz: Int, val level: Int)

data class EqualizerState(
  val isEnabled: Boolean,
  val bands: List<EqualizerBand>,
  /** Límites de nivel que admite el teléfono, en milibelios. */
  val minLevel: Int,
  val maxLevel: Int,
  val presets: List<String>,
  /** Preajuste en uso; null si las bandas se movieron a mano. */
  val preset: Int?,
)

/**
 * Puente entre la pantalla y el servicio de reproducción para lo que no pasa por la sesión
 * multimedia: el ecualizador y el temporizador de apagado. Los dos viven en el mismo proceso.
 */
object PlaybackExtras {
  private val _equalizer = MutableStateFlow<EqualizerState?>(null)
  /** null mientras el servicio no ha creado el ecualizador, o si el teléfono no lo ofrece. */
  val equalizer: StateFlow<EqualizerState?> = _equalizer.asStateFlow()

  private val _sleepTimerEndsAt = MutableStateFlow<Long?>(null)
  /** Hora (reloj del sistema, en milisegundos) en que la música se pausará sola; null si no hay temporizador. */
  val sleepTimerEndsAt: StateFlow<Long?> = _sleepTimerEndsAt.asStateFlow()

  internal var host: Host? = null

  /** Lo que el servicio sabe hacer cuando la pantalla se lo pide. */
  internal interface Host {
    fun setEqualizerEnabled(isEnabled: Boolean)

    fun setBandLevel(band: Int, level: Int)

    fun useEqualizerPreset(index: Int)

    fun startSleepTimer(minutes: Int)

    fun cancelSleepTimer()
  }

  internal fun publish(state: EqualizerState?) {
    _equalizer.value = state
  }

  internal fun publishSleepTimer(endsAt: Long?) {
    _sleepTimerEndsAt.value = endsAt
  }

  fun setEqualizerEnabled(isEnabled: Boolean) = host?.setEqualizerEnabled(isEnabled)

  fun setBandLevel(band: Int, level: Int) = host?.setBandLevel(band, level)

  fun useEqualizerPreset(index: Int) = host?.useEqualizerPreset(index)

  fun startSleepTimer(minutes: Int) = host?.startSleepTimer(minutes)

  fun cancelSleepTimer() = host?.cancelSleepTimer()
}

/** Lo que se guarda del ecualizador entre sesiones. */
data class EqualizerSettings(val isEnabled: Boolean, val levels: List<Int>, val preset: Int?)

internal fun EqualizerSettings.encode(): String =
  listOf(if (isEnabled) "1" else "0", preset?.toString() ?: "-", levels.joinToString(",")).joinToString(";")

internal fun decodeEqualizerSettings(text: String?): EqualizerSettings? {
  val parts = text?.split(";") ?: return null
  if (parts.size != 3) return null
  val levels = if (parts[2].isEmpty()) emptyList() else parts[2].split(",").map { it.toIntOrNull() ?: return null }
  return EqualizerSettings(isEnabled = parts[0] == "1", levels = levels, preset = parts[1].toIntOrNull())
}

/**
 * El ecualizador del sistema, unido a la sesión de audio del reproductor. Guarda el ajuste para
 * aplicarlo de nuevo la próxima vez. Si el teléfono no lo ofrece, no hace nada.
 */
internal class EqualizerEngine(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences("ecualizador", Context.MODE_PRIVATE)
  private var equalizer: Equalizer? = null
  private var preset: Int? = null

  /** Crea el ecualizador sobre [audioSessionId] y le aplica el ajuste guardado. */
  fun attach(audioSessionId: Int) {
    release()
    val created = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
    if (created == null) {
      publish()
      return
    }
    equalizer = created
    val saved = decodeEqualizerSettings(prefs.getString(KEY, null))
    runCatching {
      if (saved != null) {
        val (min, max) = created.bandLevelRange.let { it[0].toInt() to it[1].toInt() }
        if (saved.preset != null && saved.preset in 0 until created.numberOfPresets) {
          created.usePreset(saved.preset.toShort())
          preset = saved.preset
        } else {
          saved.levels.take(created.numberOfBands.toInt()).forEachIndexed { band, level ->
            created.setBandLevel(band.toShort(), level.coerceIn(min, max).toShort())
          }
        }
        created.enabled = saved.isEnabled
      }
    }
    publish()
  }

  fun setEnabled(isEnabled: Boolean) = change { it.enabled = isEnabled }

  fun setBandLevel(band: Int, level: Int) = change {
    if (band in 0 until it.numberOfBands) {
      val range = it.bandLevelRange
      it.setBandLevel(band.toShort(), level.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
      preset = null
    }
  }

  fun usePreset(index: Int) = change {
    if (index in 0 until it.numberOfPresets) {
      it.usePreset(index.toShort())
      preset = index
    }
  }

  fun release() {
    runCatching { equalizer?.release() }
    equalizer = null
    preset = null
  }

  private fun change(block: (Equalizer) -> Unit) {
    val current = equalizer ?: return
    runCatching { block(current) }
    val state = publish() ?: return
    prefs.edit().putString(KEY, EqualizerSettings(state.isEnabled, state.bands.map { it.level }, state.preset).encode()).apply()
  }

  private fun publish(): EqualizerState? {
    val current = equalizer
    val state =
      if (current == null) {
        null
      } else {
        runCatching {
            val range = current.bandLevelRange
            EqualizerState(
              isEnabled = current.enabled,
              bands =
                List(current.numberOfBands.toInt()) { band ->
                  EqualizerBand(
                    centerHz = current.getCenterFreq(band.toShort()) / 1000,
                    level = current.getBandLevel(band.toShort()).toInt(),
                  )
                },
              minLevel = range[0].toInt(),
              maxLevel = range[1].toInt(),
              presets = List(current.numberOfPresets.toInt()) { current.getPresetName(it.toShort()) },
              preset = preset,
            )
          }
          .getOrNull()
      }
    PlaybackExtras.publish(state)
    return state
  }

  private companion object {
    const val KEY = "ajuste"
  }
}
