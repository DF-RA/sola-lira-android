package io.github.dfra.reproductor.playback

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.util.concurrent.Executors

/**
 * Imagen que la sesión entrega al sistema para la notificación y la pantalla de bloqueo. Si la
 * pista trae una carátula elegida por el usuario, se usa esa; si no, lo de siempre (la del archivo).
 */
@OptIn(UnstableApi::class)
internal class CoverBitmapLoader(private val fallback: BitmapLoader) : BitmapLoader {
  private val executor = Executors.newSingleThreadExecutor()

  override fun supportsMimeType(mimeType: String): Boolean = fallback.supportsMimeType(mimeType)

  override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = fallback.decodeBitmap(data)

  override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = fallback.loadBitmap(uri)

  override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap>? {
    val path = metadata.extras?.getString(EXTRA_COVER_PATH)
    if (path != null && File(path).exists()) {
      return Futures.submit<Bitmap>(
        { BitmapFactory.decodeFile(path) ?: throw IllegalStateException("No se pudo leer la carátula elegida") },
        executor,
      )
    }
    return fallback.loadBitmapFromMetadata(metadata)
  }
}