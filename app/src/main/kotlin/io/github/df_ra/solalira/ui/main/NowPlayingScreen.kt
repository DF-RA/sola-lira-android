package io.github.df_ra.solalira.ui.main

import android.graphics.Bitmap
import android.os.Build
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.data.formatDuration
import io.github.df_ra.solalira.playback.DEFAULT_PLAYBACK_SPEED
import io.github.df_ra.solalira.playback.PlaybackState
import io.github.df_ra.solalira.playback.RepeatMode
import io.github.df_ra.solalira.playback.isSameSpeed
import io.github.df_ra.solalira.playback.songUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Full screen of the song that is playing: cover, progress and all the controls. */
@Composable
internal fun NowPlayingScreen(
  state: PlaybackState,
  isFavorite: Boolean,
  actions: ScreenActions,
  modifier: Modifier = Modifier,
  customCover: String? = null,
  onSpeedClick: () -> Unit = {},
) {
  val seed = state.album ?: state.title
  val artwork = rememberArtwork(state.currentSongId, customCover)
  // The background takes the color of the cover. It goes at 30% so the text keeps its contrast
  // even with a white or black cover.
  val tint = remember(artwork, seed) { artwork?.let(::averageColor) ?: placeholderColors(seed).first }
  val isLargeText = LocalDensity.current.fontScale >= LARGE_TEXT_SCALE
  Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .background(Brush.verticalGradient(0f to tint.copy(alpha = 0.30f), 0.65f to Color.Transparent))
          .systemBarsPadding()
          .padding(horizontal = 24.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = actions.onBack) {
          Icon(painterResource(R.drawable.ic_expand_more), stringResource(R.string.close))
        }
        Text(
          text = stringResource(R.string.now_playing),
          modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
          style = MaterialTheme.typography.titleMedium,
          // A single line: with large text it used to break mid-word.
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
        IconButton(onClick = { actions.onOpenOverlay(Overlay.QUEUE) }) {
          Icon(painterResource(R.drawable.ic_queue_music), stringResource(R.string.queue_open))
        }
        IconButton(onClick = actions.onToggleFavoriteOfCurrent) {
          Icon(
            painter = painterResource(if (isFavorite) R.drawable.ic_favorite else R.drawable.ic_favorite_border),
            contentDescription = stringResource(if (isFavorite) R.string.remove_favorite else R.string.add_favorite),
            tint = if (isFavorite) MaterialTheme.colorScheme.primary else LocalContentColor.current,
          )
        }
      }

      // The cover is a square that fits in the free space: on short screens it shrinks instead of
      // covering the header and the title.
      BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Artwork(artwork, seed, modifier = Modifier.size(minOf(maxWidth, maxHeight)))
      }

      Text(
        text = state.title,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text =
          listOf(state.artist ?: stringResource(R.string.unknown_artist), state.album ?: stringResource(R.string.unknown_album))
            .joinToString(" · "),
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = if (isLargeText) 2 else 1,
        overflow = TextOverflow.Ellipsis,
      )

      Progress(state, actions, onSpeedClick)

      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ToggleIcon(
          icon = R.drawable.ic_shuffle,
          description = if (state.isShuffleOn) R.string.shuffle_on else R.string.shuffle_off,
          isOn = state.isShuffleOn,
          onClick = actions.onToggleShuffle,
        )
        IconButton(onClick = actions.onPrevious, modifier = Modifier.size(56.dp)) {
          Icon(painterResource(R.drawable.ic_skip_previous), stringResource(R.string.previous), Modifier.size(36.dp))
        }
        FilledIconButton(onClick = actions.onPlayPause, modifier = Modifier.size(72.dp)) {
          Icon(
            painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = stringResource(if (state.isPlaying) R.string.pause else R.string.play),
            modifier = Modifier.size(40.dp),
          )
        }
        IconButton(onClick = actions.onNext, enabled = state.hasNext, modifier = Modifier.size(56.dp)) {
          Icon(painterResource(R.drawable.ic_skip_next), stringResource(R.string.next), Modifier.size(36.dp))
        }
        ToggleIcon(
          icon = if (state.repeatMode == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
          description =
            when (state.repeatMode) {
              RepeatMode.OFF -> R.string.repeat_off
              RepeatMode.ALL -> R.string.repeat_all
              RepeatMode.ONE -> R.string.repeat_one
            },
          isOn = state.repeatMode != RepeatMode.OFF,
          onClick = actions.onCycleRepeat,
        )
      }
    }
  }
}

/** Button for a mode (shuffle, repeat): filled when active, just the icon when not. */
@Composable
private fun ToggleIcon(icon: Int, description: Int, isOn: Boolean, onClick: () -> Unit) {
  // Active: filled background besides the color, so the state does not rely on the tone alone.
  if (isOn) {
    FilledTonalIconButton(onClick = onClick) {
      Icon(painterResource(icon), contentDescription = stringResource(description))
    }
  } else {
    IconButton(onClick = onClick) {
      Icon(
        painter = painterResource(icon),
        contentDescription = stringResource(description),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** Progress bar: it updates by itself while playing and allows seeking by dragging. */
@Composable
private fun Progress(state: PlaybackState, actions: ScreenActions, onSpeedClick: () -> Unit) {
  var positionMs by remember { mutableLongStateOf(actions.positionMs()) }
  var dragged by remember { mutableStateOf<Float?>(null) }

  LaunchedEffect(state.currentSongId, state.isPlaying) {
    positionMs = actions.positionMs()
    while (state.isPlaying) {
      delay(500)
      positionMs = actions.positionMs()
    }
  }

  val duration = state.durationMs
  val shownMs = dragged?.let { (it * duration).toLong() } ?: positionMs.coerceAtMost(duration.coerceAtLeast(0))
  Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
    val positionLabel = stringResource(R.string.song_position)
    val positionSpoken = stringResource(R.string.position_of, formatDuration(shownMs), formatDuration(duration))
    Slider(
      // The screen reader says "0:05 of 1:54" instead of a percentage.
      modifier = Modifier.semantics {
        contentDescription = positionLabel
        stateDescription = positionSpoken
      },
      value = if (duration > 0) (shownMs.toFloat() / duration).coerceIn(0f, 1f) else 0f,
      onValueChange = { dragged = it },
      onValueChangeFinished = {
        dragged?.let { fraction ->
          val target = (fraction * duration).toLong()
          actions.onSeek(target)
          positionMs = target
        }
        dragged = null
      },
      enabled = duration > 0,
    )
    // The speed button shares the line of the times, so it costs the cover only the 8 dp that keep
    // it clear of the play button below.
    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp)) {
      Text(formatDuration(shownMs), modifier = Modifier.align(Alignment.TopStart), style = MaterialTheme.typography.bodySmall)
      SpeedButton(state.speed, onSpeedClick, modifier = Modifier.align(Alignment.TopCenter))
      Text(formatDuration(duration), modifier = Modifier.align(Alignment.TopEnd), style = MaterialTheme.typography.bodySmall)
    }
  }
}

/** Current speed as a small pill that opens the speed dialog; filled when it is not the normal one. */
@Composable
private fun SpeedButton(speed: Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val label = speedLabel(speed)
  val spoken = stringResource(R.string.playback_speed_spoken, label)
  val isNormal = isSameSpeed(speed, DEFAULT_PLAYBACK_SPEED)
  val colors = MaterialTheme.colorScheme
  // Not a Material button: those reserve 48 dp of height, which would push the cover out on short
  // screens. The touch area still reaches past the pill into the free space around it.
  Box(
    modifier =
      modifier
        .widthIn(min = 48.dp)
        .clip(CircleShape)
        .background(if (isNormal) colors.surfaceContainerHigh else colors.secondaryContainer)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = spoken }
        .padding(horizontal = 12.dp, vertical = 2.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      modifier = Modifier.clearAndSetSemantics {},
      style = MaterialTheme.typography.labelLarge,
      color = if (isNormal) colors.onSurface else colors.onSecondaryContainer,
      maxLines = 1,
    )
  }
}

/** Average color of an image: it is scaled down to a single pixel. */
private fun averageColor(bitmap: Bitmap): Color =
  runCatching { Color(Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0)) }.getOrDefault(Color.Gray)

/** Large cover embedded in the file, requested from the system; null if it has none or the phone is older than Android 10. */
@Composable
private fun rememberArtwork(songId: Long?, customCover: String?): Bitmap? {
  val context = LocalContext.current
  val bitmap by
    produceState<Bitmap?>(initialValue = null, songId, customCover) {
      value =
        if (customCover != null) {
          withContext(Dispatchers.IO) { decodeCustomCover(context, customCover, 768) }
        } else if (songId == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
          null
        } else {
          withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.loadThumbnail(songUri(songId), Size(768, 768), null) }.getOrNull()
          }
        }
    }
  return bitmap
}

/** The cover, or a gradient specific to the album if there is none. */
@Composable
private fun Artwork(bitmap: Bitmap?, seed: String, modifier: Modifier = Modifier) {
  if (bitmap != null) {
    Image(
      bitmap = bitmap.asImageBitmap(),
      contentDescription = null,
      modifier = modifier.clip(RoundedCornerShape(16.dp)),
      contentScale = ContentScale.Crop,
    )
  } else {
    ArtPlaceholder(seed, modifier, corner = 16.dp, iconSize = 96.dp)
  }
}