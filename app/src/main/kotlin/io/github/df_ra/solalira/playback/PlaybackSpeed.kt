package io.github.df_ra.solalira.playback

import android.content.Context
import kotlin.math.abs

const val DEFAULT_PLAYBACK_SPEED = 1f

/** The speeds the app offers, slowest first. */
val PLAYBACK_SPEEDS = listOf(0.75f, DEFAULT_PLAYBACK_SPEED, 1.1f, 1.25f, 1.5f, 1.75f, 2f)

/** Whether both speeds are shown as the same value: they are compared in hundredths, not bit by bit. */
internal fun isSameSpeed(a: Float, b: Float): Boolean = abs(a - b) < 0.005f

/** The speed to start with given the [saved] one; a value outside what the app offers goes back to normal. */
internal fun restoredSpeed(saved: Float): Float =
  if (saved >= PLAYBACK_SPEEDS.first() && saved <= PLAYBACK_SPEEDS.last()) saved else DEFAULT_PLAYBACK_SPEED

/** Keeps the chosen playback speed in the app preferences so it survives closing the app. */
class PlaybackSpeedStore(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences("playback", Context.MODE_PRIVATE)

  fun save(speed: Float) {
    prefs.edit().putFloat(KEY, speed).apply()
  }

  fun load(): Float = restoredSpeed(prefs.getFloat(KEY, DEFAULT_PLAYBACK_SPEED))

  private companion object {
    const val KEY = "speed"
  }
}
