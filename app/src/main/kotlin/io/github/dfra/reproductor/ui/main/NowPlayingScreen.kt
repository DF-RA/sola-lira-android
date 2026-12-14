package io.github.dfra.reproductor.ui.main

import android.graphics.Bitmap
import android.os.Build
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dfra.reproductor.R
import io.github.dfra.reproductor.data.formatDuration
import io.github.dfra.reproductor.playback.PlaybackState
import io.github.dfra.reproductor.playback.RepeatMode
import io.github.dfra.reproductor.playback.songUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Pantalla completa de la canción que suena: carátula, avance y todos los controles. */
@Composable
internal fun NowPlayingScreen(
  state: PlaybackState,
  isFavorite: Boolean,
  actions: ScreenActions,
  modifier: Modifier = Modifier,
) {
  Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(
      modifier = Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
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

      Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Artwork(state.currentSongId, modifier = Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = false))
      }

      Text(
        text = state.title,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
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
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Progress(state, actions)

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

/** Botón de un modo (aleatorio, repetir): relleno cuando está activo, solo el icono cuando no. */
@Composable
private fun ToggleIcon(icon: Int, description: Int, isOn: Boolean, onClick: () -> Unit) {
  // Activo: fondo relleno además del color, para que el estado no dependa solo del tono.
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

/** Barra de avance: se actualiza sola mientras suena y permite saltar arrastrando. */
@Composable
private fun Progress(state: PlaybackState, actions: ScreenActions) {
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
    Slider(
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
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(formatDuration(shownMs), style = MaterialTheme.typography.bodySmall)
      Text(formatDuration(duration), style = MaterialTheme.typography.bodySmall)
    }
    Spacer(Modifier.height(8.dp))
  }
}

/** Carátula incrustada en el archivo, pedida al sistema; un icono si no tiene o no se puede leer. */
@Composable
private fun Artwork(songId: Long?, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val bitmap by
    produceState<Bitmap?>(initialValue = null, songId) {
      value =
        if (songId == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
          null
        } else {
          withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.loadThumbnail(songUri(songId), Size(768, 768), null) }.getOrNull()
          }
        }
    }
  val shape = RoundedCornerShape(16.dp)
  val current = bitmap
  if (current != null) {
    Image(
      bitmap = current.asImageBitmap(),
      contentDescription = null,
      modifier = modifier.clip(shape),
      contentScale = ContentScale.Crop,
    )
  } else {
    Surface(modifier = modifier, shape = shape, color = MaterialTheme.colorScheme.surfaceVariant) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          painter = painterResource(R.drawable.ic_music_note),
          contentDescription = null,
          modifier = Modifier.size(96.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
