package io.github.dfra.reproductor.ui.main

import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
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
  private const val MAX_BYTES = 12 * 1024 * 1024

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

/**
 * Dos tonos para la carátula de reemplazo, derivados de [seed] (el álbum o el título): cada álbum
 * recibe siempre el mismo color. La claridad está limitada para que el icono blanco de encima
 * contraste al menos 3:1 en cualquier tono.
 */
internal fun placeholderColors(seed: String): Pair<Color, Color> {
  val hue = ((seed.hashCode() % 360) + 360) % 360
  return Color.hsv(hue.toFloat(), 0.58f, 0.50f) to Color.hsv(((hue + 40) % 360).toFloat(), 0.68f, 0.32f)
}

/** Carátula de reemplazo: degradado propio del álbum con una nota encima. */
@Composable
internal fun ArtPlaceholder(seed: String, modifier: Modifier = Modifier, corner: Dp = 6.dp, iconSize: Dp = 24.dp) {
  val (start, end) = remember(seed) { placeholderColors(seed) }
  Box(
    modifier = modifier.clip(RoundedCornerShape(corner)).background(Brush.linearGradient(listOf(start, end))),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      painter = painterResource(R.drawable.ic_music_note),
      contentDescription = null,
      modifier = Modifier.size(iconSize),
      tint = Color.White,
    )
  }
}

/**
 * Carátula de una canción o álbum, leída a [sizePx] y guardada en la caché con [cacheKey]. Sin
 * carátula (o en un teléfono anterior a Android 10) muestra un degradado propio de [seed]. Es
 * decorativa: el lector de pantalla la ignora.
 */
@Composable
internal fun Art(
  songId: Long,
  cacheKey: Long,
  seed: String,
  sizePx: Int,
  modifier: Modifier = Modifier,
  corner: Dp = 6.dp,
  iconSize: Dp = 24.dp,
  /** Carátula elegida por el usuario; si existe, manda sobre la del archivo. */
  customCover: String? = null,
) {
  val context = LocalContext.current
  if (customCover != null) {
    CustomArt(customCover, seed, sizePx, modifier, corner, iconSize)
    return
  }
  val bitmap by
    produceState(initialValue = ArtCache.get(cacheKey), songId, cacheKey) {
      val cached = ArtCache.get(cacheKey)
      value = cached
      if (cached == null && !ArtCache.hasNoArt(cacheKey) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val loaded =
          withContext(artDispatcher) {
            runCatching { context.contentResolver.loadThumbnail(songUri(songId), Size(sizePx, sizePx), null) }.getOrNull()
          }
        if (loaded != null) ArtCache.put(cacheKey, loaded) else ArtCache.markNoArt(cacheKey)
        value = loaded
      }
    }
  val current = bitmap
  if (current != null) {
    Image(
      bitmap = current.asImageBitmap(),
      contentDescription = null,
      modifier = modifier.clip(RoundedCornerShape(corner)),
      contentScale = ContentScale.Crop,
    )
  } else {
    ArtPlaceholder(seed, modifier, corner = corner, iconSize = iconSize)
  }
}

/** Clave de caché de una carátula elegida, a un tamaño dado; lejos de los ids de álbum reales. */
private fun customCoverKey(name: String, sizePx: Int): Long =
  (1L shl 61) or ((name.hashCode().toLong() and 0xFFFFFFFFL) shl 12) or sizePx.toLong()

/** Lee una carátula elegida, reducida al tamaño pedido para no gastar memoria de más. */
internal fun decodeCustomCover(context: android.content.Context, name: String, sizePx: Int): Bitmap? =
  runCatching {
      val file = java.io.File(io.github.dfra.reproductor.data.coversDir(context), name)
      val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
      android.graphics.BitmapFactory.decodeFile(file.path, bounds)
      val sample = Integer.highestOneBit((minOf(bounds.outWidth, bounds.outHeight) / sizePx).coerceAtLeast(1))
      android.graphics.BitmapFactory.decodeFile(file.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    }
    .getOrNull()

@Composable
private fun CustomArt(name: String, seed: String, sizePx: Int, modifier: Modifier, corner: Dp, iconSize: Dp) {
  val context = LocalContext.current
  val key = customCoverKey(name, sizePx)
  val bitmap by
    produceState(initialValue = ArtCache.get(key), key) {
      // Al cambiar de carátula la clave cambia, pero el estado conserva la imagen anterior: hay que
      // reasignarlo siempre, o la nueva no se cargaría hasta volver a entrar en la pantalla.
      val cached = ArtCache.get(key)
      value = cached
      if (cached == null) {
        val loaded = withContext(artDispatcher) { decodeCustomCover(context, name, sizePx) }
        if (loaded != null) ArtCache.put(key, loaded)
        value = loaded
      }
    }
  val current = bitmap
  if (current != null) {
    Image(
      bitmap = current.asImageBitmap(),
      contentDescription = null,
      modifier = modifier.clip(RoundedCornerShape(corner)),
      contentScale = ContentScale.Crop,
    )
  } else {
    ArtPlaceholder(seed, modifier, corner = corner, iconSize = iconSize)
  }
}

/** Carátula pequeña para las filas de una lista. */
@Composable
internal fun Thumbnail(songId: Long, albumId: Long, seed: String, modifier: Modifier = Modifier, customCover: String? = null) {
  Art(songId, cacheKey = albumId, seed = seed, sizePx = THUMBNAIL_PX, modifier = modifier.size(48.dp), customCover = customCover)
}

private const val COVER_PX = 320

/** Clave de caché aparte para las carátulas medianas, lejos de los ids de álbum reales. */
private const val COVER_KEY_BASE = Long.MIN_VALUE / 2

/** Carátula mediana para la cuadrícula de álbumes; el tamaño lo da [modifier]. */
@Composable
internal fun Cover(songId: Long, albumId: Long, seed: String, modifier: Modifier = Modifier, customCover: String? = null) {
  Art(
    songId,
    cacheKey = COVER_KEY_BASE + albumId,
    seed = seed,
    sizePx = COVER_PX,
    modifier = modifier,
    corner = 12.dp,
    iconSize = 48.dp,
    customCover = customCover,
  )
}
/** Icono en un recuadro del mismo tamaño que una miniatura, para que todas las filas alineen igual. */
@Composable
internal fun GroupIcon(icon: Int, modifier: Modifier = Modifier) {
  Surface(modifier = modifier.size(48.dp), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        painter = painterResource(icon),
        contentDescription = null,
        modifier = Modifier.size(24.dp),
        tint = MaterialTheme.colorScheme.onSecondaryContainer,
      )
    }
  }
}