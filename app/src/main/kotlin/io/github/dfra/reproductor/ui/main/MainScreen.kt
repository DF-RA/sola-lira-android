package io.github.dfra.reproductor.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import io.github.dfra.reproductor.R
import io.github.dfra.reproductor.data.MediaStoreSongRepository
import io.github.dfra.reproductor.data.Song
import io.github.dfra.reproductor.data.formatDuration
import io.github.dfra.reproductor.playback.Media3PlaybackController
import io.github.dfra.reproductor.playback.PlaybackState
import io.github.dfra.reproductor.ui.theme.ReproductorTheme

/** Permiso para leer audio: cambió de nombre en Android 13. */
private val audioPermission: String =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    Manifest.permission.READ_MEDIA_AUDIO
  } else {
    Manifest.permission.READ_EXTERNAL_STORAGE
  }

/** Acciones de reproducción que la pantalla puede pedir. */
internal class PlaybackActions(
  val onSongClick: (Song) -> Unit = {},
  val onPlayPause: () -> Unit = {},
  val onNext: () -> Unit = {},
  val onPrevious: () -> Unit = {},
)

@Suppress("UNUSED_PARAMETER")
@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val appContext = context.applicationContext
  val viewModel: MainScreenViewModel = viewModel {
    MainScreenViewModel(
      MediaStoreSongRepository(appContext.contentResolver),
      Media3PlaybackController(appContext),
    )
  }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
  var permissionDenied by rememberSaveable { mutableStateOf(false) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      permissionDenied = !granted
      if (granted) viewModel.loadSongs()
    }

  LaunchedEffect(Unit) {
    val granted =
      ContextCompat.checkSelfPermission(context, audioPermission) ==
        PackageManager.PERMISSION_GRANTED
    if (granted && uiState is MainScreenUiState.NeedsPermission) viewModel.loadSongs()
  }

  MainScreen(
    uiState = uiState,
    playbackState = playbackState,
    permissionDenied = permissionDenied,
    onRequestPermission = { permissionLauncher.launch(audioPermission) },
    actions =
      PlaybackActions(
        onSongClick = viewModel::onSongClick,
        onPlayPause = viewModel::onPlayPauseClick,
        onNext = viewModel::onNextClick,
        onPrevious = viewModel::onPreviousClick,
      ),
    modifier = modifier,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreen(
  uiState: MainScreenUiState,
  permissionDenied: Boolean,
  onRequestPermission: () -> Unit,
  modifier: Modifier = Modifier,
  playbackState: PlaybackState = PlaybackState(),
  actions: PlaybackActions = PlaybackActions(),
) {
  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(stringResource(R.string.songs_title))
            if (uiState is MainScreenUiState.Success) {
              Text(
                text =
                  pluralStringResource(
                    R.plurals.song_count,
                    uiState.songs.size,
                    uiState.songs.size,
                  ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      )
    },
    bottomBar = {
      if (playbackState.currentSongId != null) MiniPlayer(playbackState, actions)
    },
  ) { innerPadding ->
    when (uiState) {
      MainScreenUiState.NeedsPermission ->
        PermissionRequest(permissionDenied, onRequestPermission, innerPadding)
      MainScreenUiState.Loading ->
        CenteredBox(innerPadding) { CircularProgressIndicator() }
      is MainScreenUiState.Error ->
        CenteredBox(innerPadding) {
          Text(stringResource(R.string.load_error, uiState.throwable.message.orEmpty()))
        }
      is MainScreenUiState.Success ->
        if (uiState.songs.isEmpty()) {
          CenteredBox(innerPadding) { Text(stringResource(R.string.no_songs)) }
        } else {
          SongList(
            songs = uiState.songs,
            currentSongId = playbackState.currentSongId,
            onSongClick = actions.onSongClick,
            contentPadding = innerPadding,
          )
        }
    }
  }
}

@Composable
private fun SongList(
  songs: List<Song>,
  currentSongId: Long?,
  onSongClick: (Song) -> Unit,
  contentPadding: PaddingValues,
) {
  LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = contentPadding) {
    items(songs, key = { it.id }) { song ->
      SongRow(song, isCurrent = song.id == currentSongId, onClick = { onSongClick(song) })
    }
  }
}

@Composable
private fun SongRow(song: Song, isCurrent: Boolean, onClick: () -> Unit) {
  val artist = song.artist ?: stringResource(R.string.unknown_artist)
  val album = song.album ?: stringResource(R.string.unknown_album)
  ListItem(
    modifier = Modifier.clickable(onClick = onClick),
    headlineContent = {
      Text(
        text = song.title,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        fontWeight = if (isCurrent) FontWeight.SemiBold else null,
      )
    },
    supportingContent = {
      Text("$artist · $album", maxLines = 1, overflow = TextOverflow.Ellipsis)
    },
    trailingContent = { Text(formatDuration(song.durationMs)) },
  )
}

/** Barra inferior con la canción actual y los controles básicos. */
@Composable
private fun MiniPlayer(state: PlaybackState, actions: PlaybackActions) {
  Surface(tonalElevation = 3.dp) {
    Row(
      modifier =
        Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f).padding(vertical = 10.dp)) {
        Text(
          text = state.title,
          maxLines = 1,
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
      IconButton(onClick = actions.onPrevious) {
        Icon(painterResource(R.drawable.ic_skip_previous), stringResource(R.string.previous))
      }
      IconButton(onClick = actions.onPlayPause) {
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

@Composable
private fun PermissionRequest(
  denied: Boolean,
  onRequestPermission: () -> Unit,
  contentPadding: PaddingValues,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(contentPadding).padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text =
        stringResource(
          if (denied) R.string.permission_denied else R.string.permission_rationale
        ),
      textAlign = TextAlign.Center,
    )
    Button(onClick = onRequestPermission) { Text(stringResource(R.string.permission_button)) }
  }
}

@Composable
private fun CenteredBox(contentPadding: PaddingValues, content: @Composable () -> Unit) {
  Box(
    modifier = Modifier.fillMaxSize().padding(contentPadding).padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    content()
  }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun MainScreenPreview() {
  ReproductorTheme {
    MainScreen(
      uiState =
        MainScreenUiState.Success(
          listOf(
            Song(1, "Primera canción", "Artista", "Álbum", 1, 215_000),
            Song(2, "Segunda canción", null, null, 2, 3_725_000),
          )
        ),
      permissionDenied = false,
      onRequestPermission = {},
      playbackState =
        PlaybackState(currentSongId = 1, title = "Primera canción", artist = "Artista", isPlaying = true, hasNext = true),
    )
  }
}
