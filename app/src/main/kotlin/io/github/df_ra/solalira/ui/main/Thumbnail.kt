package io.github.df_ra.solalira.ui.main

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.data.ArtworkRequest

private const val THUMBNAIL_PX = 144

/**
 * Two tones for the placeholder cover, derived from [seed] (the album or the title): each album
 * always gets the same color. Lightness is capped so the white icon on top keeps a contrast of
 * at least 3:1 in any hue.
 */
internal fun placeholderColors(seed: String): Pair<Color, Color> {
  val hue = ((seed.hashCode() % 360) + 360) % 360
  return Color.hsv(hue.toFloat(), 0.58f, 0.50f) to Color.hsv(((hue + 40) % 360).toFloat(), 0.68f, 0.32f)
}

/** Placeholder cover: a gradient specific to the album with a note on top. */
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
 * Cover of a song or album, read at [sizePx] and cached under [cacheKey]. With no cover (or on a
 * phone older than Android 10) it shows a gradient specific to [seed]. It is decorative: the
 * screen reader ignores it.
 */
@Composable
internal fun Art(
  songId: Long,
  cacheKey: Long,
  seed: String,
  sizePx: Int,
  actions: ScreenActions,
  modifier: Modifier = Modifier,
  corner: Dp = 6.dp,
  iconSize: Dp = 24.dp,
  /** Cover chosen by the user; if present, it wins over the one in the file. */
  customCover: String? = null,
) {
  val request = ArtworkRequest(songId, sizePx, cacheKey, customCover)
  // What is already in memory for this request shows in its first frame; the image of the
  // previous request never does, whatever it takes to read the new one.
  val inMemory = remember(request) { actions.cachedArtwork(request) }
  var read by remember(request) { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(request) { if (inMemory == null) read = actions.loadArtwork(request) }
  val current = inMemory ?: read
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

/** Small cover for the rows of a list. */
@Composable
internal fun Thumbnail(
  songId: Long,
  albumId: Long,
  seed: String,
  actions: ScreenActions,
  modifier: Modifier = Modifier,
  customCover: String? = null,
) {
  Art(songId, cacheKey = albumId, seed = seed, sizePx = THUMBNAIL_PX, actions = actions, modifier = modifier.size(48.dp), customCover = customCover)
}

private const val COVER_PX = 320

/** Separate cache key for the medium covers, far from the real album ids. */
private const val COVER_KEY_BASE = Long.MIN_VALUE / 2

/** Medium cover for the album grid; the size comes from [modifier]. */
@Composable
internal fun Cover(
  songId: Long,
  albumId: Long,
  seed: String,
  actions: ScreenActions,
  modifier: Modifier = Modifier,
  customCover: String? = null,
) {
  Art(
    songId,
    cacheKey = COVER_KEY_BASE + albumId,
    seed = seed,
    sizePx = COVER_PX,
    actions = actions,
    modifier = modifier,
    corner = 12.dp,
    iconSize = 48.dp,
    customCover = customCover,
  )
}
/** Icon in a box the same size as a thumbnail, so all the rows line up the same. */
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