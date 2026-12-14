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

/** Carátulas elegidas por el usuario. Se guardan dentro de la app; los archivos de música no se tocan. */
interface CoverStore {
  /** Copia la imagen de [imageUri] a la app, recortada en cuadrado, y devuelve su nombre; null si no se pudo leer. */
  suspend fun importCover(imageUri: String): String?

  /** Borra las carátulas guardadas que ya no usa ninguna canción. */
  suspend fun sweep(inUse: Set<String>)
}

/** Para pruebas y vistas previas: no guarda nada. */
object NoCoverStore : CoverStore {
  override suspend fun importCover(imageUri: String): String? = null

  override suspend fun sweep(inUse: Set<String>) = Unit
}

private const val MAX_SIDE_PX = 1024

/** Carpeta privada de la app donde viven las carátulas elegidas. */
fun coversDir(context: Context): File = File(context.applicationContext.filesDir, "caratulas")

class FileCoverStore(context: Context) : CoverStore {
  private val appContext = context.applicationContext

  override suspend fun importCover(imageUri: String): String? =
    withContext(Dispatchers.IO) {
      runCatching {
          val resolver = appContext.contentResolver
          val source = Uri.parse(imageUri)

          // Primero solo las medidas, para no cargar en memoria una foto enorme.
          val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
          val shortSide = minOf(bounds.outWidth, bounds.outHeight)
          if (shortSide <= 0) return@runCatching null
          val sample = Integer.highestOneBit((shortSide / MAX_SIDE_PX).coerceAtLeast(1))

          val decoded =
            resolver.openInputStream(source)?.use {
              BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null

          // Las fotos de cámara guardan el giro aparte; se aplica para que no salgan de lado.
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
          // Nombre nuevo en cada elección: así la carátula anterior no queda en la caché de imágenes.
          val name = "caratula_${System.currentTimeMillis()}.jpg"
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
