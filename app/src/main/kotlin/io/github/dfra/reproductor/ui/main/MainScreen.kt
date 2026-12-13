package io.github.dfra.reproductor.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import io.github.dfra.reproductor.ui.theme.ReproductorTheme

/** Permiso para leer audio: cambió de nombre en Android 13. */
private val audioPermission: String =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    Manifest.permission.READ_MEDIA_AUDIO
  } else {
    Manifest.permission.READ_EXTERNAL_STORAGE
  }

@Suppress("UNUSED_PARAMETER")
@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val appContext = context.applicationContext
  val viewModel: MainScreenViewModel = viewModel {
    MainScreenViewModel(MediaStoreSongRepository(appContext.contentResolver))
  }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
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
    permissionDenied = permissionDenied,
    onRequestPermission = { permissionLauncher.launch(audioPermission) },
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
          SongList(uiState.songs, innerPadding)
        }
    }
  }
}

@Composable
private fun SongList(songs: List<Song>, contentPadding: PaddingValues) {
  LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = contentPadding) {
    items(songs, key = { it.id }) { song -> SongRow(song) }
  }
}

@Composable
private fun SongRow(song: Song) {
  val artist = song.artist ?: stringResource(R.string.unknown_artist)
  val album = song.album ?: stringResource(R.string.unknown_album)
  ListItem(
    headlineContent = { Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    supportingContent = {
      Text("$artist · $album", maxLines = 1, overflow = TextOverflow.Ellipsis)
    },
    trailingContent = { Text(formatDuration(song.durationMs)) },
  )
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
    )
  }
}
