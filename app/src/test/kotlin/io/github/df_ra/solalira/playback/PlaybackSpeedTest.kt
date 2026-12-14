package io.github.df_ra.solalira.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSpeedTest {
  @Test
  fun speeds_areTheOfferedOnes_slowestFirst_andIncludeTheDefault() {
    assertEquals(listOf(0.75f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f), PLAYBACK_SPEEDS)
    assertEquals(1f, DEFAULT_PLAYBACK_SPEED)
    assertEquals(DEFAULT_PLAYBACK_SPEED, PlaybackState().speed)
  }

  @Test
  fun restoredSpeed_keepsWhatTheAppOffers_andFallsBackToNormalOtherwise() {
    PLAYBACK_SPEEDS.forEach { assertEquals(it, restoredSpeed(it)) }
    assertEquals(1.3f, restoredSpeed(1.3f))
    assertEquals(DEFAULT_PLAYBACK_SPEED, restoredSpeed(0f))
    assertEquals(DEFAULT_PLAYBACK_SPEED, restoredSpeed(0.74f))
    assertEquals(DEFAULT_PLAYBACK_SPEED, restoredSpeed(2.01f))
    assertEquals(DEFAULT_PLAYBACK_SPEED, restoredSpeed(-1f))
    assertEquals(DEFAULT_PLAYBACK_SPEED, restoredSpeed(Float.NaN))
    assertEquals(DEFAULT_PLAYBACK_SPEED, restoredSpeed(Float.POSITIVE_INFINITY))
  }

  @Test
  fun isSameSpeed_ignoresRoundingNoise_butTellsOfferedSpeedsApart() {
    assertTrue(isSameSpeed(1.1f, 1.1000001f))
    assertTrue(isSameSpeed(1f, DEFAULT_PLAYBACK_SPEED))
    assertFalse(isSameSpeed(1f, 1.1f))
    assertFalse(isSameSpeed(1.25f, 1.24f))
    PLAYBACK_SPEEDS.forEach { a -> assertEquals(1, PLAYBACK_SPEEDS.count { b -> isSameSpeed(a, b) }) }
  }
}
