package io.github.df_ra.solalira.playback

import android.content.Context
import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** An equalizer band: its center frequency and its current level in millibels. */
data class EqualizerBand(val centerHz: Int, val level: Int)

data class EqualizerState(
  val isEnabled: Boolean,
  val bands: List<EqualizerBand>,
  /** Level limits the phone supports, in millibels. */
  val minLevel: Int,
  val maxLevel: Int,
  val presets: List<String>,
  /** Preset in use; null if the bands were moved by hand. */
  val preset: Int?,
)

/**
 * Bridge between the screen and the playback service for what does not go through the media
 * session: the equalizer and the sleep timer. Both live in the same process.
 */
object PlaybackExtras {
  private val _equalizer = MutableStateFlow<EqualizerState?>(null)
  /** null while the service has not created the equalizer, or if the phone does not offer one. */
  val equalizer: StateFlow<EqualizerState?> = _equalizer.asStateFlow()

  private val _sleepTimerEndsAt = MutableStateFlow<Long?>(null)
  /** Time (system clock, in milliseconds) at which the music will pause by itself; null if there is no timer. */
  val sleepTimerEndsAt: StateFlow<Long?> = _sleepTimerEndsAt.asStateFlow()

  internal var host: Host? = null

  /** What the service can do when the screen asks for it. */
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

/** What is kept of the equalizer between sessions. */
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
 * The system equalizer, attached to the player's audio session. It saves the setting to apply
 * it again next time. If the phone does not offer one, it does nothing.
 */
internal class EqualizerEngine(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences("equalizer", Context.MODE_PRIVATE)
  private var equalizer: Equalizer? = null
  private var preset: Int? = null

  /** Creates the equalizer on [audioSessionId] and applies the saved setting to it. */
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
              // Some systems pad the name with NUL characters, which breaks accessibility tools.
              presets =
                List(current.numberOfPresets.toInt()) { index ->
                  current.getPresetName(index.toShort()).filterNot(Char::isISOControl).trim()
                },
              preset = preset,
            )
          }
          .getOrNull()
      }
    PlaybackExtras.publish(state)
    return state
  }

  private companion object {
    const val KEY = "settings"
  }
}
