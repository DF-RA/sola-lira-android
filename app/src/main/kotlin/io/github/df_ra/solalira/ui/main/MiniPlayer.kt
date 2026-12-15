package io.github.df_ra.solalira.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.playback.PlaybackState
import kotlinx.coroutines.delay

/** Bottom bar with the current song: cover, progress and controls. Tapping the text opens the full screen. */
@Composable
internal fun MiniPlayer(
  state: PlaybackState,
  actions: ScreenActions,
  applyNavigationPadding: Boolean = true,
  customCover: String? = null,
) {
  var progress by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(state.currentSongId, state.isPlaying, state.durationMs) {
    do {
      progress = if (state.durationMs > 0) (actions.positionMs().toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
      delay(1000)
    } while (state.isPlaying)
  }
  val isLargeText = LocalDensity.current.fontScale >= LARGE_TEXT_SCALE
  Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    Column(modifier = if (applyNavigationPadding) Modifier.navigationBarsPadding() else Modifier) {
      LinearProgressIndicator(
        progress = { progress },
        // Progress is already announced by the Now playing screen; here it is only a visual ornament.
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        drawStopIndicator = {},
      )
      Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
          modifier =
            Modifier.weight(1f)
              .clickable(onClickLabel = stringResource(R.string.open_now_playing), onClick = actions.onOpenNowPlaying)
              .padding(vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // The negative key avoids clashing with a real album id in the cover cache.
          state.currentSongId?.let {
            Thumbnail(songId = it, albumId = -it - 1, seed = state.album ?: state.title, actions = actions, customCover = customCover)
          }
          Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(
              text = state.title,
              maxLines = if (isLargeText) 2 else 1,
              overflow = TextOverflow.Ellipsis,
              style = MaterialTheme.typography.bodyLarge,
            )
            Text(
              text = state.artist ?: stringResource(R.string.unknown_artist),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        // With large text the space is left to the title; "previous" is still on the full screen.
        if (!isLargeText) {
          IconButton(onClick = actions.onPrevious) {
            Icon(painterResource(R.drawable.ic_skip_previous), stringResource(R.string.previous))
          }
        }
        FilledIconButton(onClick = actions.onPlayPause) {
          if (state.isPlaying) {
            Icon(painterResource(R.drawable.ic_pause), stringResource(R.string.pause))
          } else {
            Icon(painterResource(R.drawable.ic_play), stringResource(R.string.play))
          }
        }
        IconButton(onClick = actions.onNext, enabled = state.hasNext) {
          Icon(painterResource(R.drawable.ic_skip_next), stringResource(R.string.next))
        }
      }
    }
  }
}
