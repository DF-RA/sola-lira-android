package io.github.df_ra.solalira.data

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import io.github.df_ra.solalira.ui.main.AppTest
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The covers as the phone gives them: chosen files of the app and, from Android 10, the images
 * inside the music files. It reads the test music of the device: [WITH_COVER] has one inside and
 * [WITHOUT_COVER] has none.
 */
class ArtworkRepositoryTest : AppTest() {
  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private val folder = coversDir(context)
  private val cache = ArtCache()
  private val repository = SystemArtworkRepository(context, cache)

  private val chosen = ArtworkRequest(songId = 1, sizePx = LARGE_PX, owner = ALBUM, customCover = CHOSEN)
  private val withCover by lazy { ArtworkRequest(songId = songId(WITH_COVER), sizePx = LARGE_PX, owner = ALBUM) }
  private val withoutCover by lazy { ArtworkRequest(songId = songId(WITHOUT_COVER), sizePx = LARGE_PX, owner = ALBUM) }

  @After
  fun deleteTestFiles() {
    folder.listFiles { file -> file.name.startsWith(TEST_PREFIX) }?.forEach { it.delete() }
  }

  private fun songId(titleStart: String): Long =
    context.contentResolver
      .query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Media._ID), "title like ?", arrayOf("$titleStart%"), null)
      .use { cursor ->
        checkNotNull(cursor).also { check(it.moveToFirst()) { "The test music has no song titled $titleStart" } }.getLong(0)
      }

  private fun writeCover(name: String, color: Int = Color.RED) {
    folder.mkdirs()
    val image = Bitmap.createBitmap(SOURCE_PX, SOURCE_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
    File(folder, name).outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  private fun assumeEmbeddedCoversCanBeRead() = assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)

  @Test
  fun chosenCover_isReadFromTheAppFolder_andKeptInMemory() = runBlocking {
    writeCover(CHOSEN)
    assertNull(repository.cached(chosen))

    val loaded = repository.load(chosen)

    assertNotNull(loaded)
    assertSame(loaded, repository.cached(chosen))
    assertSame(loaded, repository.load(chosen))
  }

  @Test
  fun chosenCoverWithNoOwner_isReadEachTime_andNeverKept() = runBlocking {
    writeCover(CHOSEN)
    val request = chosen.copy(owner = null)

    val first = repository.load(request)
    val second = repository.load(request)

    assertNotNull(first)
    assertNotNull(second)
    assertNotSame(first, second)
    assertNull(repository.cached(request))
  }

  @Test
  fun chosenCovers_areKeptByNameAndBySize() = runBlocking {
    writeCover(CHOSEN)
    writeCover(OTHER, Color.BLUE)
    val otherName = chosen.copy(customCover = OTHER)
    val smaller = chosen.copy(sizePx = SMALL_PX)

    val first = repository.load(chosen)
    val other = repository.load(otherName)
    val small = repository.load(smaller)

    assertNotNull(first)
    assertNotNull(other)
    assertNotNull(small)
    assertNotSame(first, other)
    assertEquals(Color.BLUE, other!!.getPixel(1, 1))
    assertNotSame(first, small)
    assertEquals(LARGE_PX, first!!.width)
    assertEquals(SMALL_PX, small!!.width)
    assertSame(first, repository.cached(chosen))
    assertSame(other, repository.cached(otherName))
    assertSame(small, repository.cached(smaller))
  }

  @Test
  fun chosenCover_whoseFileIsGone_givesNothing() = runBlocking {
    assertNull(repository.load(chosen))
    assertNull(repository.cached(chosen))
    // It is not an album "without a cover": the file may come back.
    writeCover(CHOSEN)
    assertNotNull(repository.load(chosen))
  }

  @Test
  fun chosenCover_thatCannotBeRead_givesNothing() = runBlocking {
    folder.mkdirs()
    File(folder, CHOSEN).writeBytes(ByteArray(GARBAGE_BYTES) { 7 })

    assertNull(repository.load(chosen))
    assertNull(repository.cached(chosen))
    // The same name, readable, loads: the repository does read the folder.
    writeCover(CHOSEN)
    assertNotNull(repository.load(chosen))
  }

  @Test
  fun aChosenCover_wins_overTheOneInTheFile() = runBlocking {
    assumeEmbeddedCoversCanBeRead()
    writeCover(CHOSEN)

    val loaded = repository.load(withCover.copy(customCover = CHOSEN))

    assertEquals(Color.RED, loaded!!.getPixel(1, 1))
  }

  @Test
  fun chosenCover_thatCannotBeRead_doesNotFallBackToTheOneInTheFile() = runBlocking {
    assumeEmbeddedCoversCanBeRead()
    folder.mkdirs()
    File(folder, CHOSEN).writeBytes(ByteArray(GARBAGE_BYTES) { 7 })

    // The song does have a cover of its own, and it is not what the user chose.
    assertNull(repository.load(withCover.copy(customCover = CHOSEN)))
  }

  @Test
  fun coverInTheFile_isReadAtTheSizeAsked() = runBlocking {
    assumeEmbeddedCoversCanBeRead()

    val small = repository.load(withCover)
    val large = repository.load(withCover.copy(sizePx = 2 * LARGE_PX))

    assertNotNull(small)
    assertNotNull(large)
    assertTrue("${small!!.width} px asked for $LARGE_PX, ${large!!.width} px for ${2 * LARGE_PX}", large.width > small.width)
  }

  @Test
  fun coverInTheFile_isReadOnce_thenComesFromMemory() = runBlocking {
    assumeEmbeddedCoversCanBeRead()
    assertNull(repository.cached(withCover))

    val loaded = repository.load(withCover)

    assertNotNull(loaded)
    assertSame(loaded, repository.cached(withCover))
    assertSame(loaded, repository.load(withCover))
    assertFalse(cache.hasNoArt(KEY))
  }

  @Test
  fun sameAlbum_atTwoSizes_isKeptAsTwoImages() = runBlocking {
    assumeEmbeddedCoversCanBeRead()
    val thumbnail = withCover.copy(sizePx = SMALL_PX)

    val small = repository.load(thumbnail)
    val large = repository.load(withCover)

    assertNotNull(small)
    assertNotNull(large)
    assertNotSame(small, large)
    assertSame(small, repository.cached(thumbnail))
    assertSame(large, repository.cached(withCover))
  }

  @Test
  fun albumAndSong_withTheSameNumber_areNotMixedUp() = runBlocking {
    assumeEmbeddedCoversCanBeRead()
    val ofTheSong = withoutCover.copy(owner = SONG)

    assertNotNull(repository.load(withCover))

    assertNull(repository.cached(ofTheSong))
    assertNull(repository.load(ofTheSong))
    // The song is the one without a cover: only its own owner is remembered as missing.
    assertTrue(cache.hasNoArt(ArtKey(SONG, null, LARGE_PX)))
    assertFalse(cache.hasNoArt(KEY))
    assertNotNull(repository.cached(withCover))
  }

  @Test
  fun coverInTheFile_withNoOwner_isNeverKept() = runBlocking {
    assumeEmbeddedCoversCanBeRead()
    val request = withCover.copy(owner = null)

    assertNotNull(repository.load(request))
    assertNull(repository.cached(request))
  }

  @Test
  fun albumWithoutACover_isRememberedAsMissing_untilForgetMissing() = runBlocking {
    assumeEmbeddedCoversCanBeRead()
    assertFalse(cache.hasNoArt(KEY))

    assertNull(repository.load(withoutCover))
    assertTrue(cache.hasNoArt(KEY))

    repository.forgetMissing()
    assertFalse(cache.hasNoArt(KEY))
  }

  @Test
  fun albumRememberedAsMissing_isNotReadAgain_untilForgetMissing() = runBlocking {
    assumeEmbeddedCoversCanBeRead()
    // This song does have a cover: if the answer is still "none", the file was not read.
    cache.markNoArt(KEY)

    assertNull(repository.load(withCover))

    repository.forgetMissing()
    assertNotNull(repository.load(withCover))
  }

  @Test
  fun beforeAndroid10_coversInTheFilesAreNotRead_andTheAlbumIsNotRememberedAsMissing() = runBlocking {
    assumeTrue(Build.VERSION.SDK_INT < Build.VERSION_CODES.Q)

    assertNull(repository.load(withCover))
    assertNull(repository.load(withoutCover))

    assertFalse(cache.hasNoArt(KEY))
    // A chosen cover is a file of the app, and it does load.
    writeCover(CHOSEN)
    assertNotNull(repository.load(withCover.copy(customCover = CHOSEN)))
  }

  private companion object {
    val ALBUM = CoverOwner.Album(7)
    val SONG = CoverOwner.Song(7)
    val KEY = ArtKey(ALBUM, null, LARGE_PX)
    const val TEST_PREFIX = "test_"
    const val CHOSEN = "test_chosen.png"
    const val OTHER = "test_other.png"
    const val SOURCE_PX = 128
    const val LARGE_PX = 64
    const val SMALL_PX = 16
    const val GARBAGE_BYTES = 64
    const val WITH_COVER = "Can you hear"
    const val WITHOUT_COVER = "Abendgebet"
  }
}
