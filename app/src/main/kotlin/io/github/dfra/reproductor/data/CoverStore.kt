package io.github.dfra.reproductor.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Covers chosen by the user. They are stored inside the app; the music files are not touched. */
interface CoverStore {
  /** Copies the image at [imageUri] into the app, cropped to a square, and returns its name; null if it could not be read. */
  suspend fun importCover(imageUri: String): String?

  /** Deletes the stored covers that no song uses anymore. */
  suspend fun sweep(inUse: Set<String>)
}

/** For tests and previews: stores nothing. */
object NoCoverStore : CoverStore {
  override suspend fun importCover(imageUri: String): String? = null

  override suspend fun sweep(inUse: Set<String>) = Unit
}

private const val MAX_SIDE_PX = 1024

/** Private app folder where the chosen covers live. */
fun coversDir(context: Context): File = File(context.applicationContext.filesDir, "covers")

class FileCoverStore(context: Context) : CoverStore {
  private val appContext = context.applicationContext

  override suspend fun importCover(imageUri: String): String? =
    withContext(Dispatchers.IO) {
      runCatching {
          val resolver = appContext.contentResolver
          val source = Uri.parse(imageUri)

          // Only the dimensions first, to avoid loading a huge photo into memory.
          val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
          val shortSide = minOf(bounds.outWidth, bounds.outHeight)
          if (shortSide <= 0) return@runCatching null
          val sample = Integer.highestOneBit((shortSide / MAX_SIDE_PX).coerceAtLeast(1))

          val decoded =
            resolver.openInputStream(source)?.use {
              BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null

          // Camera photos store the rotation separately; it is applied so they do not come out sideways.
          val rotation =
            resolver.openInputStream(source)?.use {
              when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
              }
            } ?: 0f

          val side = minOf(decoded.width, decoded.height)
          val square =
            Bitmap.createBitmap(
              decoded,
              (decoded.width - side) / 2,
              (decoded.height - side) / 2,
              side,
              side,
              Matrix().apply { postRotate(rotation) },
              true,
            )
          val finalBitmap =
            if (square.width > MAX_SIDE_PX) Bitmap.createScaledBitmap(square, MAX_SIDE_PX, MAX_SIDE_PX, true) else square

          val dir = coversDir(appContext).apply { mkdirs() }
          // A new name on every choice: that way the previous cover does not linger in the image cache.
          val name = "cover_${System.currentTimeMillis()}.jpg"
          File(dir, name).outputStream().use { finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
          name
        }
        .getOrNull()
    }

  override suspend fun sweep(inUse: Set<String>) =
    withContext(Dispatchers.IO) {
      coversDir(appContext).listFiles()?.forEach { file -> if (file.name !in inUse) file.delete() }
      Unit
    }
}
