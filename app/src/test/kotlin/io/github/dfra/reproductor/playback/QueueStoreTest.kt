package io.github.dfra.reproductor.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueStoreTest {
  private val queue =
    SavedQueue(
      entries =
        listOf(
          QueueEntry(1, "Recórcholis \"entre comillas\"", "Claudio Rubio", "Recórcholis", 10),
          QueueEntry(2, "Sin etiquetas", null, null, 0),
          QueueEntry(3, "Con carátula elegida", "Artista", "Álbum", 5, "/data/caratulas/caratula_1.jpg"),
        ),
      index = 1,
      positionMs = 73_500,
      isShuffleOn = true,
      repeatMode = RepeatMode.ONE,
    )

  @Test
  fun savedQueue_survivesBeingWrittenAndReadBack() {
    assertEquals(queue, savedQueueFromJson(queue.toJson()))
  }

  @Test
  fun brokenOrEmptyText_givesNoQueue() {
    assertNull(savedQueueFromJson("esto no es json"))
    assertNull(savedQueueFromJson("{\"entries\":[]}"))
  }

  @Test
  fun outOfRangeValues_areBroughtBackIntoRange() {
    val read = savedQueueFromJson(queue.copy(index = 99, positionMs = -5).toJson())
    assertEquals(queue.entries.lastIndex, read?.index)
    assertEquals(0L, read?.positionMs)
  }

  @Test
  fun repeatMode_cyclesOffAllOne() {
    assertEquals(RepeatMode.ALL, RepeatMode.OFF.next())
    assertEquals(RepeatMode.ONE, RepeatMode.ALL.next())
    assertEquals(RepeatMode.OFF, RepeatMode.ONE.next())
  }

  @Test
  fun equalizerSettings_surviveBeingWrittenAndReadBack() {
    val manual = EqualizerSettings(isEnabled = true, levels = listOf(300, -150, 0, 1500, -1500), preset = null)
    assertEquals(manual, decodeEqualizerSettings(manual.encode()))
    val preset = EqualizerSettings(isEnabled = false, levels = listOf(0, 0), preset = 3)
    assertEquals(preset, decodeEqualizerSettings(preset.encode()))
  }

  @Test
  fun brokenEqualizerSettings_giveNothing() {
    assertNull(decodeEqualizerSettings(null))
    assertNull(decodeEqualizerSettings("1;-"))
    assertNull(decodeEqualizerSettings("1;-;300,abc"))
  }
}
