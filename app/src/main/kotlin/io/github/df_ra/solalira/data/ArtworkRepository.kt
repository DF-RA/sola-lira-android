package io.github.df_ra.solalira.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import android.util.Size
import java.io.File
import java.util.Collections
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Whose cover it is: the cover of an album or the cover of one song. */
sealed interface CoverOwner {
  data class Album(val id: Long) : CoverOwner

  data class Song(val id: Long) : CoverOwner
}

/**
 * A cover to show: the file named [customCover] or else the image inside the file of [songId],
 * read at [sizePx]. It is kept in memory by [owner] and size, or by its name and size if it is a
 * chosen cover; with no [owner] it is read every time.
 */
data class ArtworkRequest(
  val songId: Long,
  val sizePx: Int,
  val owner: CoverOwner? = null,
  val customCover: String? = null,
)

/** Reads the covers to show on screen. A null answer means there is none to show. */
interface ArtworkRepository {
  /** The cover if it is already in memory; it never reads anything. */
  fun cached(request: ArtworkRequest): Bitmap?

  /** The cover, from memory or read now; null if the song has none or it cannot be read. */
  suspend fun load(request: ArtworkRequest): Bitmap?

  /** Forgets which albums were found to have no cover, so they are looked at again. */
  fun forgetMissing()
}

/** What an image in memory is told apart by: a chosen cover by its file name, any other by its owner; both with the size. */
internal data class ArtKey(val owner: CoverOwner?, val chosen: String?, val sizePx: Int)

/**
 * Covers already read, by key, with a fixed memory cap: when full it evicts the least recently
 * used ones. It also remembers the keys found to have no cover so they are not read again.
 */
internal class ArtCache {
  private val bitmaps =
    object : LruCache<ArtKey, Bitmap>(MAX_BYTES) {
      override fun sizeOf(key: ArtKey, value: Bitmap): Int = value.byteCount
    }
  private val withoutArt: MutableSet<ArtKey> = Collections.synchronizedSet(HashSet())

  fun get(key: ArtKey): Bitmap? = bitmaps.get(key)

  fun put(key: ArtKey, bitmap: Bitmap) {
    bitmaps.put(key, bitmap)
  }

  fun hasNoArt(key: ArtKey): Boolean = key in withoutArt

  fun markNoArt(key: ArtKey) {
    withoutArt += key
  }

  fun forgetMissing() = withoutArt.clear()

  companion object {
    private const val MAX_BYTES = 12 * 1024 * 1024

    /** One for the whole app, so the covers survive the screens that ask for them. */
    val shared = ArtCache()
  }
}

/** Reads of covers with an owner are few at a time, for the whole app, so scrolling the list fast does not overload the disk. */
private val keyedReads: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(2)

/**
 * Reads the image of a request: from the file of a chosen cover, or from the song file through
 * the system (Android 10 or later).
 */
internal class SystemArtworkRepository(context: Context, private val cache: ArtCache = ArtCache.shared) : ArtworkRepository {
  private val appContext = context.applicationContext

  private fun keyOf(request: ArtworkRequest): ArtKey? {
    val owner = request.owner ?: return null
    return if (request.customCover != null) ArtKey(null, request.customCover, request.sizePx) else ArtKey(owner, null, request.sizePx)
  }

  override fun cached(request: ArtworkRequest): Bitmap? = keyOf(request)?.let(cache::get)

  override suspend fun load(request: ArtworkRequest): Bitmap? {
    val key = keyOf(request)
    key?.let(cache::get)?.let { return it }
    val custom = request.customCover
    if (custom != null) {
      val loaded = withContext(dispatcherFor(key)) { decodeCustomCover(custom, request.sizePx) }
      if (loaded != null && key != null) cache.put(key, loaded)
      return loaded
    }
    // Before Android 10 there is no way to read it; that is not "this album has none".
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    if (key != null && cache.hasNoArt(key)) return null
    val loaded =
      withContext(dispatcherFor(key)) {
        runCatching {
            appContext.contentResolver.loadThumbnail(songUri(request.songId), Size(request.sizePx, request.sizePx), null)
          }
          .getOrNull()
      }
    if (key != null) {
      if (loaded != null) cache.put(key, loaded) else cache.markNoArt(key)
    }
    return loaded
  }

  override fun forgetMissing() = cache.forgetMissing()

  /** A cover with no owner is read at once, so it does not wait behind the thumbnails. */
  private fun dispatcherFor(key: ArtKey?): CoroutineDispatcher = if (key == null) Dispatchers.IO else keyedReads

  /** Reads a chosen cover, scaled down to the requested size so no extra memory is spent. */
  private fun decodeCustomCover(name: String, sizePx: Int): Bitmap? =
    runCatching {
        val file = File(coversDir(appContext), name)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val sample = Integer.highestOneBit((minOf(bounds.outWidth, bounds.outHeight) / sizePx).coerceAtLeast(1))
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
      }
      .getOrNull()
}
