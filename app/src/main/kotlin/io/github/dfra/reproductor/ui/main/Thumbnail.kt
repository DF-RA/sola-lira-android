package io.github.dfra.reproductor.ui.main

import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.dfra.reproductor.R
import io.github.dfra.reproductor.playback.songUri
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Carátulas pequeñas ya leídas, por álbum. Tiene un tope de memoria fijo: al llenarse descarta las
 * que hace más tiempo no se usan. También recuerda los álbumes sin carátula para no volver a pedirla.
 */
internal object ArtCache {
  private const val MAX_BYTES = 6 * 1024 * 1024

  private val bitmaps =
    object : LruCache<Long, Bitmap>(MAX_BYTES) {
      override fun sizeOf(key: Long, value: Bitmap): Int = value.byteCount
    }
  private val withoutArt: MutableSet<Long> = Collections.synchronizedSet(HashSet())

  fun get(albumId: Long): Bitmap? = bitmaps.get(albumId)

  fun put(albumId: Long, bitmap: Bitmap) {
    bitmaps.put(albumId, bitmap)
  }

  fun hasNoArt(albumId: Long): Boolean = albumId in withoutArt

  fun markNoArt(albumId: Long) {
    withoutArt += albumId
  }

  /** Tras volver a escanear, una carátula que faltaba puede haber aparecido. */
  fun forgetMissing() = withoutArt.clear()
}

/** Pocas lecturas a la vez, para que desplazar la lista rápido no sature el disco. */
private val artDispatcher = Dispatchers.IO.limitedParallelism(2)

private const val THUMBNAIL_PX = 144

/** Carátula pequeña de una canción o álbum; un icono de nota si no tiene o el teléfono es anterior a Android 10. */
@Composable
internal fun Thumbnail(songId: Long, albumId: Long, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val bitmap by
    produceState(initialValue = ArtCache.get(albumId), songId, albumId) {
      val cached = ArtCache.get(albumId)
      value = cached
      if (cached == null && !ArtCache.hasNoArt(albumId) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val loaded =
          withContext(artDispatcher) {
            runCatching {
                context.contentResolver.loadThumbnail(songUri(songId), Size(THUMBNAIL_PX, THUMBNAIL_PX), null)
              }
              .getOrNull()
          }
        if (loaded != null) ArtCache.put(albumId, loaded) else ArtCache.markNoArt(albumId)
        value = loaded
      }
    }
  val shape = RoundedCornerShape(6.dp)
  val current = bitmap
  if (current != null) {
    Image(
      bitmap = current.asImageBitmap(),
      contentDescription = null,
      modifier = modifier.size(48.dp).clip(shape),
      contentScale = ContentScale.Crop,
    )
  } else {
    Surface(modifier = modifier.size(48.dp), shape = shape, color = MaterialTheme.colorScheme.surfaceVariant) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          painter = painterResource(R.drawable.ic_music_note),
          contentDescription = null,
          modifier = Modifier.size(24.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

/** Icono en un recuadro del mismo tamaño que una miniatura, para que todas las filas alineen igual. */
@Composable
internal fun GroupIcon(icon: Int, modifier: Modifier = Modifier) {
  Surface(modifier = modifier.size(48.dp), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        painter = painterResource(icon),
        contentDescription = null,
        modifier = Modifier.size(24.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
