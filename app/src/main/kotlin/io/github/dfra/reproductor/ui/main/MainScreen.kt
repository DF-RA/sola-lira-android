package io.github.dfra.reproductor.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import io.github.dfra.reproductor.data.Library
import io.github.dfra.reproductor.data.MediaStoreSongRepository
import io.github.dfra.reproductor.data.Song
import io.github.dfra.reproductor.data.SongGroup
import io.github.dfra.reproductor.data.formatDuration
import io.github.dfra.reproductor.data.searchSongs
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

/** Lo que la pantalla puede pedir. */
internal class ScreenActions(
  val onSongClick: (Song, List<Song>) -> Unit = { _, _ -> },
  val onGroupClick: (SongGroup) -> Unit = {},
  val onTabSelected: (LibraryTab) -> Unit = {},
  val onQueryChange: (String) -> Unit = {},
  val onBack: () -> Unit = {},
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
  val browsing by viewModel.browsing.collectAsStateWithLifecycle()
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

  BackHandler(enabled = browsing.openGroup != null || browsing.query.isNotEmpty()) {
    viewModel.onBack()
  }

  val actions = remember(viewModel) {
    ScreenActions(
      onSongClick = viewModel::onSongClick,
      onGroupClick = viewModel::onGroupClick,
      onTabSelected = viewModel::onTabSelected,
      onQueryChange = viewModel::onQueryChange,
      onBack = viewModel::onBack,
      onPlayPause = viewModel::onPlayPauseClick,
      onNext = viewModel::onNextClick,
      onPrevious = viewModel::onPreviousClick,
    )
  }

  MainScreen(
    uiState = uiState,
    permissionDenied = permissionDenied,
    onRequestPermission = { permissionLauncher.launch(audioPermission) },
    modifier = modifier,
    browsing = browsing,
    playbackState = playbackState,
    actions = actions,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreen(
  uiState: MainScreenUiState,
  permissionDenied: Boolean,
  onRequestPermission: () -> Unit,
  modifier: Modifier = Modifier,
  browsing: Browsing = Browsing(),
  playbackState: PlaybackState = PlaybackState(),
  actions: ScreenActions = ScreenActions(),
) {
  val openGroup = browsing.openGroup
  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text =
              if (openGroup == null) stringResource(R.string.library_title) else groupTitle(openGroup),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          if (openGroup != null) {
            IconButton(onClick = actions.onBack) {
              Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
            }
          }
        },
      )
    },
    bottomBar = {
      if (playbackState.currentSongId != null) MiniPlayer(playbackState, actions)
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      when (uiState) {
        MainScreenUiState.NeedsPermission -> PermissionRequest(permissionDenied, onRequestPermission)
        MainScreenUiState.Loading -> Centered { CircularProgressIndicator() }
        is MainScreenUiState.Error ->
          Centered {
            Text(stringResource(R.string.load_error, uiState.throwable.message.orEmpty()))
          }
        is MainScreenUiState.Success ->
          if (uiState.library.songs.isEmpty()) {
            Centered { Text(stringResource(R.string.no_songs)) }
          } else if (openGroup != null) {
            SongList(openGroup.songs, playbackState.currentSongId, actions.onSongClick)
          } else {
            LibraryContent(uiState.library, browsing, playbackState.currentSongId, actions)
          }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryContent(
  library: Library,
  browsing: Browsing,
  currentSongId: Long?,
  actions: ScreenActions,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    OutlinedTextField(
      value = browsing.query,
      onValueChange = actions.onQueryChange,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
      singleLine = true,
      placeholder = { Text(stringResource(R.string.search_hint)) },
      trailingIcon = {
        if (browsing.query.isNotEmpty()) {
          IconButton(onClick = { actions.onQueryChange("") }) {
            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear_search))
          }
        }
      },
    )

    if (browsing.query.isNotBlank()) {
      val results = remember(library.songs, browsing.query) { searchSongs(library.songs, browsing.query) }
      if (results.isEmpty()) {
        Centered { Text(stringResource(R.string.no_results, browsing.query.trim())) }
      } else {
        SongList(results, currentSongId, actions.onSongClick)
      }
      return@Column
    }

    // Desplazable: cada pestaña mide lo que su texto, así ninguno se corta en pantallas angostas.
    PrimaryScrollableTabRow(selectedTabIndex = browsing.tab.ordinal, edgePadding = 8.dp) {
      LibraryTab.entries.forEach { tab ->
        Tab(
          selected = tab == browsing.tab,
          onClick = { actions.onTabSelected(tab) },
          text = { Text(stringResource(tab.labelRes), maxLines = 1) },
        )
      }
    }

    when (browsing.tab) {
      LibraryTab.SONGS -> SongList(library.songs, currentSongId, actions.onSongClick)
      LibraryTab.ALBUMS -> GroupList(library.albums, actions.onGroupClick)
      LibraryTab.ARTISTS -> GroupList(library.artists, actions.onGroupClick)
      LibraryTab.FOLDERS -> GroupList(library.folders, actions.onGroupClick)
    }
  }
}

private val LibraryTab.labelRes: Int
  get() =
    when (this) {
      LibraryTab.SONGS -> R.string.tab_songs
      LibraryTab.ALBUMS -> R.string.tab_albums
      LibraryTab.ARTISTS -> R.string.tab_artists
      LibraryTab.FOLDERS -> R.string.tab_folders
    }

/** Nombre de un grupo, con el texto de "desconocido" que corresponde a su tipo. */
@Composable
private fun groupTitle(group: SongGroup): String =
  group.title
    ?: stringResource(
      when {
        group.key.startsWith("album:") -> R.string.unknown_album
        group.key.startsWith("artist:") -> R.string.unknown_artist
        else -> R.string.unknown_folder
      }
    )

@Composable
private fun SongList(songs: List<Song>, currentSongId: Long?, onSongClick: (Song, List<Song>) -> Unit) {
  LazyColumn(modifier = Modifier.fillMaxSize()) {
    items(songs, key = { it.id }) { song ->
      SongRow(song, isCurrent = song.id == currentSongId, onClick = { onSongClick(song, songs) })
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

@Composable
private fun GroupList(groups: List<SongGroup>, onGroupClick: (SongGroup) -> Unit) {
  LazyColumn(modifier = Modifier.fillMaxSize()) {
    items(groups, key = { it.key }) { group ->
      val count = pluralStringResource(R.plurals.song_count, group.songs.size, group.songs.size)
      val detail =
        when {
          group.isVariousArtists -> stringResource(R.string.various_artists)
          group.key.startsWith("album:") -> group.subtitle ?: stringResource(R.string.unknown_artist)
          else -> group.subtitle
        }
      ListItem(
        modifier = Modifier.clickable { onGroupClick(group) },
        headlineContent = { Text(groupTitle(group), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
          Text(
            text = if (detail == null) count else "$detail · $count",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
      )
    }
  }
}

/** Barra inferior con la canción actual y los controles básicos. */
@Composable
private fun MiniPlayer(state: PlaybackState, actions: ScreenActions) {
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
private fun PermissionRequest(denied: Boolean, onRequestPermission: () -> Unit) {
  Column(
    modifier = Modifier.fillMaxSize().padding(24.dp),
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
private fun Centered(content: @Composable () -> Unit) {
  Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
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
          Library.from(
            listOf(
              Song(1, "Primera canción", "Artista", "Álbum", 1, 215_000),
              Song(2, "Segunda canción", null, null, 2, 3_725_000),
            )
          )
        ),
      permissionDenied = false,
      onRequestPermission = {},
      playbackState =
        PlaybackState(currentSongId = 1, title = "Primera canción", artist = "Artista", isPlaying = true, hasNext = true),
    )
  }
}
