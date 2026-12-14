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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalFocusManager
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
import io.github.dfra.reproductor.data.FAVORITES_KEY
import io.github.dfra.reproductor.data.Library
import io.github.dfra.reproductor.data.MediaStoreSongRepository
import io.github.dfra.reproductor.data.PlaylistData
import io.github.dfra.reproductor.data.Song
import io.github.dfra.reproductor.data.SongGroup
import io.github.dfra.reproductor.data.SqlitePlaylistRepository
import io.github.dfra.reproductor.data.favoritesGroup
import io.github.dfra.reproductor.data.formatDuration
import io.github.dfra.reproductor.data.playlistGroup
import io.github.dfra.reproductor.data.playlistIdOf
import io.github.dfra.reproductor.data.resolveGroup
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
  val onGroupClick: (String) -> Unit = {},
  val onTabSelected: (LibraryTab) -> Unit = {},
  val onQueryChange: (String) -> Unit = {},
  val onBack: () -> Unit = {},
  val onPlayPause: () -> Unit = {},
  val onNext: () -> Unit = {},
  val onPrevious: () -> Unit = {},
  val onToggleFavorite: (Song) -> Unit = {},
  val onCreatePlaylist: (String, Song?) -> Unit = { _, _ -> },
  val onRenamePlaylist: (Long, String) -> Unit = { _, _ -> },
  val onDeletePlaylist: (Long) -> Unit = {},
  val onAddToPlaylist: (Long, Song) -> Unit = { _, _ -> },
  val onRemoveFromPlaylist: (Long, Song) -> Unit = { _, _ -> },
  val onMoveInPlaylist: (Long, Song, Int) -> Unit = { _, _, _ -> },
  val onOpenNowPlaying: () -> Unit = {},
  val onSeek: (Long) -> Unit = {},
  val onToggleShuffle: () -> Unit = {},
  val onCycleRepeat: () -> Unit = {},
  val onToggleFavoriteOfCurrent: () -> Unit = {},
  /** Posición dentro de la pista actual, leída en el momento. */
  val positionMs: () -> Long = { 0 },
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
      SqlitePlaylistRepository(appContext),
    )
  }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val browsing by viewModel.browsing.collectAsStateWithLifecycle()
  val playlists by viewModel.playlists.collectAsStateWithLifecycle()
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

  BackHandler(enabled = browsing.isNowPlayingOpen || browsing.openKey != null || browsing.query.isNotEmpty()) {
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
      onToggleFavorite = viewModel::onToggleFavorite,
      onCreatePlaylist = viewModel::onCreatePlaylist,
      onRenamePlaylist = viewModel::onRenamePlaylist,
      onDeletePlaylist = viewModel::onDeletePlaylist,
      onAddToPlaylist = viewModel::onAddToPlaylist,
      onRemoveFromPlaylist = viewModel::onRemoveFromPlaylist,
      onMoveInPlaylist = viewModel::onMoveInPlaylist,
      onOpenNowPlaying = viewModel::onOpenNowPlaying,
      onSeek = viewModel::onSeek,
      onToggleShuffle = viewModel::onToggleShuffle,
      onCycleRepeat = viewModel::onCycleRepeat,
      onToggleFavoriteOfCurrent = viewModel::onToggleFavoriteOfCurrent,
      positionMs = viewModel::currentPositionMs,
    )
  }

  MainScreen(
    uiState = uiState,
    permissionDenied = permissionDenied,
    onRequestPermission = { permissionLauncher.launch(audioPermission) },
    modifier = modifier,
    browsing = browsing,
    playlists = playlists,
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
  playlists: PlaylistData = PlaylistData(),
  playbackState: PlaybackState = PlaybackState(),
  actions: ScreenActions = ScreenActions(),
) {
  val library = (uiState as? MainScreenUiState.Success)?.library
  val openGroup =
    remember(browsing.openKey, library, playlists) {
      val key = browsing.openKey
      if (key == null || library == null) null else resolveGroup(key, library, playlists)
    }
  val openPlaylist =
    openGroup?.let { group -> playlists.playlists.firstOrNull { it.id == playlistIdOf(group.key) } }
  var dialog by remember { mutableStateOf<LibraryDialog?>(null) }
  val favorites = remember(playlists.favorites) { playlists.favorites.toSet() }
  val focusManager = LocalFocusManager.current

  if (browsing.isNowPlayingOpen && playbackState.currentSongId != null) {
    val currentPath =
      remember(library, playbackState.currentSongId) {
        library?.songs?.firstOrNull { it.id == playbackState.currentSongId }?.path
      }
    NowPlayingScreen(playbackState, isFavorite = currentPath in favorites, actions = actions, modifier = modifier)
    return
  }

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
        actions = {
          if (openPlaylist != null) {
            OverflowMenu { close ->
              DropdownMenuItem(
                text = { Text(stringResource(R.string.rename_playlist)) },
                onClick = { close(); dialog = LibraryDialog.Rename(openPlaylist) },
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.delete_playlist)) },
                onClick = { close(); dialog = LibraryDialog.Delete(openPlaylist) },
              )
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
        is MainScreenUiState.Success -> {
          val rows =
            SongRows(
              currentSongId = playbackState.currentSongId,
              favorites = favorites,
              playlistId = openPlaylist?.id,
              actions = actions,
              onDialog = { dialog = it },
            )
          if (uiState.library.songs.isEmpty()) {
            Centered { Text(stringResource(R.string.no_songs)) }
          } else if (openGroup != null) {
            if (openGroup.songs.isEmpty()) {
              Centered {
                Text(
                  text =
                    stringResource(
                      if (openGroup.key == FAVORITES_KEY) R.string.empty_favorites else R.string.empty_playlist
                    ),
                  textAlign = TextAlign.Center,
                )
              }
            } else {
              SongList(openGroup.songs, rows)
            }
          } else {
            LibraryContent(uiState.library, playlists, browsing, rows, actions) { dialog = it }
          }
        }
      }
    }
  }

  dialog?.let {
    LibraryDialogHost(
      dialog = it,
      playlists = playlists,
      actions = actions,
      onDialog = { next ->
        dialog = next
        // Al cerrarse un diálogo el foco caía en el buscador y abría el teclado.
        if (next == null) focusManager.clearFocus()
      },
    )
  }
}

/** Lo que cada fila de canción necesita saber del contexto en que se muestra. */
internal class SongRows(
  val currentSongId: Long?,
  val favorites: Set<String>,
  /** Lista abierta, si las filas pertenecen a una; habilita quitar y reordenar. */
  val playlistId: Long?,
  val actions: ScreenActions,
  val onDialog: (LibraryDialog) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryContent(
  library: Library,
  playlists: PlaylistData,
  browsing: Browsing,
  rows: SongRows,
  actions: ScreenActions,
  onDialog: (LibraryDialog) -> Unit,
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
        SongList(results, rows)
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
      LibraryTab.SONGS -> SongList(library.songs, rows)
      LibraryTab.ALBUMS -> GroupList(library.albums, actions.onGroupClick)
      LibraryTab.ARTISTS -> GroupList(library.artists, actions.onGroupClick)
      LibraryTab.FOLDERS -> GroupList(library.folders, actions.onGroupClick)
      LibraryTab.PLAYLISTS -> PlaylistsTab(library, playlists, actions.onGroupClick, onDialog)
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
      LibraryTab.PLAYLISTS -> R.string.tab_playlists
    }

/** Nombre de un grupo, con el texto que corresponde a su tipo cuando no trae uno propio. */
@Composable
private fun groupTitle(group: SongGroup): String =
  group.title
    ?: stringResource(
      when {
        group.key == FAVORITES_KEY -> R.string.favorites
        group.key.startsWith("album:") -> R.string.unknown_album
        group.key.startsWith("artist:") -> R.string.unknown_artist
        else -> R.string.unknown_folder
      }
    )

@Composable
private fun SongList(songs: List<Song>, rows: SongRows) {
  LazyColumn(modifier = Modifier.fillMaxSize()) {
    items(songs, key = { it.id }) { song -> SongRow(song, songs, rows) }
  }
}

@Composable
private fun SongRow(song: Song, shownSongs: List<Song>, rows: SongRows) {
  val artist = song.artist ?: stringResource(R.string.unknown_artist)
  val album = song.album ?: stringResource(R.string.unknown_album)
  val isCurrent = song.id == rows.currentSongId
  val isFavorite = song.path in rows.favorites
  val actions = rows.actions
  ListItem(
    modifier = Modifier.clickable { actions.onSongClick(song, shownSongs) },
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
    trailingContent = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (isFavorite) {
          Icon(
            painter = painterResource(R.drawable.ic_favorite),
            contentDescription = stringResource(R.string.favorite_mark),
            modifier = Modifier.padding(end = 8.dp).size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
          )
        }
        Text(formatDuration(song.durationMs))
        OverflowMenu { close ->
          DropdownMenuItem(
            text = {
              Text(stringResource(if (isFavorite) R.string.remove_favorite else R.string.add_favorite))
            },
            onClick = { close(); actions.onToggleFavorite(song) },
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.add_to_playlist)) },
            onClick = { close(); rows.onDialog(LibraryDialog.AddToPlaylist(song)) },
          )
          val playlistId = rows.playlistId
          if (playlistId != null) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.move_up)) },
              onClick = { close(); actions.onMoveInPlaylist(playlistId, song, -1) },
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.move_down)) },
              onClick = { close(); actions.onMoveInPlaylist(playlistId, song, 1) },
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.remove_from_playlist)) },
              onClick = { close(); actions.onRemoveFromPlaylist(playlistId, song) },
            )
          }
        }
      }
    },
  )
}

/** Botón de tres puntos con su menú; [items] recibe la función que lo cierra. */
@Composable
internal fun OverflowMenu(items: @Composable (close: () -> Unit) -> Unit) {
  var isOpen by remember { mutableStateOf(false) }
  Box {
    IconButton(onClick = { isOpen = true }) {
      Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.more_options))
    }
    DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
      items { isOpen = false }
    }
  }
}

@Composable
private fun GroupRow(title: String, detail: String?, songCount: Int, onClick: () -> Unit, icon: Int? = null) {
  val count = pluralStringResource(R.plurals.song_count, songCount, songCount)
  ListItem(
    modifier = Modifier.clickable(onClick = onClick),
    leadingContent = icon?.let { { Icon(painterResource(it), contentDescription = null) } },
    headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    supportingContent = {
      Text(
        text = if (detail == null) count else "$detail · $count",
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
  )
}

@Composable
private fun GroupList(groups: List<SongGroup>, onGroupClick: (String) -> Unit) {
  LazyColumn(modifier = Modifier.fillMaxSize()) {
    items(groups, key = { it.key }) { group ->
      val detail =
        when {
          group.isVariousArtists -> stringResource(R.string.various_artists)
          group.key.startsWith("album:") -> group.subtitle ?: stringResource(R.string.unknown_artist)
          else -> group.subtitle
        }
      GroupRow(groupTitle(group), detail, group.songs.size, onClick = { onGroupClick(group.key) })
    }
  }
}

@Composable
private fun PlaylistsTab(
  library: Library,
  playlists: PlaylistData,
  onGroupClick: (String) -> Unit,
  onDialog: (LibraryDialog) -> Unit,
) {
  val favorites = remember(library, playlists.favorites) { favoritesGroup(library, playlists) }
  val groups = remember(library, playlists.playlists) { playlists.playlists.map { playlistGroup(library, it) } }
  LazyColumn(modifier = Modifier.fillMaxSize()) {
    item(key = "new") {
      ListItem(
        modifier = Modifier.clickable { onDialog(LibraryDialog.NewPlaylist(firstSong = null)) },
        leadingContent = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
        headlineContent = { Text(stringResource(R.string.new_playlist)) },
      )
    }
    item(key = FAVORITES_KEY) {
      GroupRow(
        title = stringResource(R.string.favorites),
        detail = null,
        songCount = favorites.songs.size,
        onClick = { onGroupClick(FAVORITES_KEY) },
        icon = R.drawable.ic_favorite,
      )
    }
    items(groups, key = { it.key }) { group ->
      GroupRow(groupTitle(group), detail = null, songCount = group.songs.size, onClick = { onGroupClick(group.key) })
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
      Column(
        modifier = Modifier.weight(1f).clickable(onClick = actions.onOpenNowPlaying).padding(vertical = 10.dp)
      ) {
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
              Song(1, "Primera canción", "Artista", "Álbum", 1, 215_000, fileName = "a.mp3"),
              Song(2, "Segunda canción", null, null, 2, 3_725_000, fileName = "b.mp3"),
            )
          )
        ),
      permissionDenied = false,
      onRequestPermission = {},
      playlists = PlaylistData(favorites = listOf("a.mp3")),
      playbackState =
        PlaybackState(currentSongId = 1, title = "Primera canción", artist = "Artista", isPlaying = true, hasNext = true),
    )
  }
}
