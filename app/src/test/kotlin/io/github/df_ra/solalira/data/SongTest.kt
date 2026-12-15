package io.github.df_ra.solalira.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongTest {
  private fun song(sizeBytes: Long = 0, durationMs: Long = 0, mimeType: String? = null, fileName: String = "") =
    Song(1, "Title", null, null, 1, durationMs, fileName = fileName, sizeBytes = sizeBytes, mimeType = mimeType)

  @Test
  fun bitrate_isTheSizeOverTheDuration_andNullWhenEitherIsMissing() {
    assertEquals(256L, song(sizeBytes = 3_648_000, durationMs = 114_000).bitrateKbps)
    assertNull(song(sizeBytes = 0, durationMs = 114_000).bitrateKbps)
    assertNull(song(sizeBytes = 3_648_000, durationMs = 0).bitrateKbps)
  }

  @Test
  fun sizeText_isInKilobytesBelowAMegabyte_inMegabytesAbove_andNullWhenUnknown() {
    assertEquals("512 KB", song(sizeBytes = 512 * 1024).sizeText)
    assertEquals("3.5 MB".replace('.', decimalSeparator()), song(sizeBytes = 3_670_016).sizeText)
    assertNull(song(sizeBytes = 0).sizeText)
  }

  @Test
  fun sizeText_changesUnitAtExactlyOneMegabyte() {
    assertEquals("1023 KB", song(sizeBytes = 1_048_575).sizeText)
    assertEquals("1.0 MB".replace('.', decimalSeparator()), song(sizeBytes = 1_048_576).sizeText)
  }

  @Test
  fun format_isTheMimeType_elseTheExtension_elseNull() {
    assertEquals("audio/mpeg", song(mimeType = "audio/mpeg", fileName = "a.mp3").format)
    assertEquals("flac", song(fileName = "a.flac").format)
    assertNull(song(fileName = "noextension").format)
    // The extension is what follows the last dot.
    assertEquals("flac", song(fileName = "a.b.flac").format)
  }

  private fun decimalSeparator(): Char = "%.1f".format(1.5)[1]
}
