package io.github.df_ra.solalira.ui.main

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.data.AppPalette
import io.github.df_ra.solalira.data.Library
import io.github.df_ra.solalira.data.PlaylistData
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.SongGroup
import io.github.df_ra.solalira.data.ViewOptions
import io.github.df_ra.solalira.data.NavStyle
import io.github.df_ra.solalira.playback.EqualizerState
import io.github.df_ra.solalira.playback.PlaybackState
import io.github.df_ra.solalira.data.songUri
import io.github.df_ra.solalira.ui.theme.SolaLiraTheme

private val LOGO_HEIGHT = 28.dp

/** Width over height of ic_logo.xml: the 19x16 pixel grid of the icon. */
private const val LOGO_ASPECT_RATIO = 19f / 16f

/** From this system font scale on, rows switch to two lines instead of truncating the text. */
internal const val LARGE_TEXT_SCALE = 1.3f

/** Public page with the privacy policy; Google Play requires it to be reachable from inside the app. */
internal const val PRIVACY_POLICY_URL = "https://df-ra.github.io/sola-lira-android/privacy.html"

/** Permission to read audio: it was renamed in Android 13. */
private val audioPermission: String =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    Manifest.permission.READ_MEDIA_AUDIO
  } else {
    Manifest.permission.READ_EXTERNAL_STORAGE
  }

/** Opens the Android share sheet with the song file. */
private fun shareSong(context: Context, song: Song) {
  val send =
    Intent(Intent.ACTION_SEND)
      .setType(song.mimeType ?: "audio/*")
      .putExtra(Intent.EXTRA_STREAM, songUri(song.id))
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
  runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

/** Opens the privacy policy in the browser. On a phone with no browser nothing happens. */
private fun openPrivacyPolicy(context: Context) {
  runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL))) }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit,
  settings: SettingsViewModel,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val viewModel: MainScreenViewModel = viewModel(factory = mainScreenViewModelFactory(context))
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val browsing by viewModel.browsing.collectAsStateWithLifecycle()
  val playlists by viewModel.playlists.collectAsStateWithLifecycle()
  val openGroup by viewModel.openGroup.collectAsStateWithLifecycle()
  val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
  val favoriteSongs by viewModel.favoriteSongs.collectAsStateWithLifecycle()
  val playlistSongs by viewModel.playlistSongs.collectAsStateWithLifecycle()
  val currentSong by viewModel.currentSong.collectAsStateWithLifecycle()
  val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
  val equalizer by viewModel.equalizer.collectAsStateWithLifecycle()
  val sleepTimerEndsAt by viewModel.sleepTimerEndsAt.collectAsStateWithLifecycle()
  val palette by settings.palette.collectAsStateWithLifecycle()
  val view by settings.view.collectAsStateWithLifecycle()
  var permissionDenied by rememberSaveable { mutableStateOf(false) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      permissionDenied = !granted
      if (granted) viewModel.loadSongs()
    }

  // System photo picker: it needs no permissions.
  val coverPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      viewModel.onCoverPicked(uri?.toString())
    }

  // The system shows its own confirmation before deleting a file.
  val deleteLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
      if (result.resultCode == Activity.RESULT_OK) viewModel.loadSongs()
    }

  LaunchedEffect(Unit) {
    val granted =
      ContextCompat.checkSelfPermission(context, audioPermission) ==
        PackageManager.PERMISSION_GRANTED
    if (granted && uiState is MainScreenUiState.NeedsPermission) viewModel.loadSongs()
  }

  BackHandler(enabled = browsing.overlay != null || browsing.openKey != null || browsing.query.isNotEmpty()) {
    viewModel.onBack()
  }

  val actions = remember(viewModel) {
    ScreenActions(
      onGroupClick = viewModel::onGroupClick,
      onTabSelected = viewModel::onTabSelected,
      onQueryChange = viewModel::onQueryChange,
      onBack = viewModel::onBack,
      onOpenNowPlaying = viewModel::onOpenNowPlaying,
      onOpenOverlay = viewModel::onOpenOverlay,
      onGoToAlbum = viewModel::onGoToAlbum,
      onGoToArtist = viewModel::onGoToArtist,
      onSongClick = viewModel::onSongClick,
      onShuffleAll = viewModel::onShuffleAll,
      onPlayNext = viewModel::onPlayNext,
      onPlayPause = viewModel::onPlayPauseClick,
      onNext = viewModel::onNextClick,
      onPrevious = viewModel::onPreviousClick,
      onSeek = viewModel::onSeek,
      onToggleShuffle = viewModel::onToggleShuffle,
      onCycleRepeat = viewModel::onCycleRepeat,
      onPlaybackSpeed = viewModel::onPlaybackSpeed,
      positionMs = viewModel::currentPositionMs,
      queueSnapshot = viewModel::queueSnapshot,
      onPlayQueueItem = viewModel::onPlayQueueItem,
      onRemoveFromQueue = viewModel::onRemoveFromQueue,
      onMoveInQueue = viewModel::onMoveInQueue,
      onEqualizerEnabled = viewModel::onEqualizerEnabled,
      onBandLevel = viewModel::onBandLevel,
      onEqualizerPreset = viewModel::onEqualizerPreset,
      onStartSleepTimer = viewModel::onStartSleepTimer,
      onCancelSleepTimer = viewModel::onCancelSleepTimer,
      onToggleFavorite = viewModel::onToggleFavorite,
      onToggleFavoriteOfCurrent = viewModel::onToggleFavoriteOfCurrent,
      onCreatePlaylist = viewModel::onCreatePlaylist,
      onRenamePlaylist = viewModel::onRenamePlaylist,
      onDeletePlaylist = viewModel::onDeletePlaylist,
      onAddToPlaylist = viewModel::onAddToPlaylist,
      onRemoveFromPlaylist = viewModel::onRemoveFromPlaylist,
      onMoveInPlaylist = viewModel::onMoveInPlaylist,
      onSetGenre = viewModel::onSetGenre,
      onEditTags = viewModel::onEditTags,
      onHide = viewModel::onHide,
      onPickCover = { groupKey ->
        viewModel.onPickCoverFor(groupKey)
        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
      },
      onRemoveCover = viewModel::onRemoveCover,
      onUnhide = viewModel::onUnhide,
      onShare = { song -> shareSong(context, song) },
      onDeleteFile = { song ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(songUri(song.id)))
          deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        }
      },
      onRescan = viewModel::onRescan,
      cachedArtwork = viewModel::cachedArtwork,
      loadArtwork = viewModel::loadArtwork,
      onSetPalette = settings::onPaletteChange,
      onSetView = settings::onViewChange,
      onOpenPrivacyPolicy = { openPrivacyPolicy(context) },
    )
  }

  MainScreen(
    uiState = uiState,
    permissionDenied = permissionDenied,
    onRequestPermission = { permissionLauncher.launch(audioPermission) },
    modifier = modifier,
    browsing = browsing,
    playlists = playlists,
    openGroup = openGroup,
    searchResults = searchResults,
    favoriteSongs = favoriteSongs,
    playlistSongs = playlistSongs,
    currentSong = currentSong,
    playbackState = playbackState,
    equalizer = equalizer,
    sleepTimerEndsAt = sleepTimerEndsAt,
    actions = actions,
    palette = palette,
    view = view,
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
  /** The open album, artist, folder, playlist...; null on the sections. */
  openGroup: OpenGroup? = null,
  /** What the search found; null when nothing is being searched. */
  searchResults: SearchResults? = null,
  favoriteSongs: SongGroup = NO_FAVORITES,
  playlistSongs: List<PlaylistWithSongs> = emptyList(),
  currentSong: CurrentSong? = null,
  playbackState: PlaybackState = PlaybackState(),
  equalizer: EqualizerState? = null,
  sleepTimerEndsAt: Long? = null,
  actions: ScreenActions = ScreenActions(),
  palette: AppPalette = AppPalette.entries.first(),
  view: ViewOptions = ViewOptions(),
) {
  val library = (uiState as? MainScreenUiState.Success)?.library
  var dialog by remember { mutableStateOf<LibraryDialog?>(null) }
  val focusManager = LocalFocusManager.current
  // Cover chosen for the song that is playing, if its album has one.
  val currentCover = currentSong?.song?.customCover

  // Before the overlays: the speed dialog also opens from the Now playing screen.
  dialog?.let {
    LibraryDialogHost(
      dialog = it,
      playlists = playlists,
      genres = library?.genreNames.orEmpty(),
      sleepTimerEndsAt = sleepTimerEndsAt,
      playbackSpeed = playbackState.speed,
      palette = palette,
      view = view,
      actions = actions,
      onDialog = { next ->
        dialog = next
        // When a dialog closed, focus landed on the search field and opened the keyboard.
        if (next == null) focusManager.clearFocus()
      },
    )
  }

  when (browsing.overlay) {
    Overlay.NOW_PLAYING ->
      if (playbackState.currentSongId != null) {
        NowPlayingScreen(
          state = playbackState,
          isFavorite = currentSong?.isFavorite == true,
          actions = actions,
          modifier = modifier,
          customCover = currentCover,
          onSpeedClick = { dialog = LibraryDialog.PlaybackSpeed },
        )
        return
      }
    Overlay.QUEUE -> {
      QueueScreen(playbackState, actions, modifier)
      return
    }
    Overlay.EQUALIZER -> {
      EqualizerScreen(equalizer, actions, modifier)
      return
    }
    null -> Unit
  }

  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(
        title = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            // The logo only goes with the app name on the library root, never next to the back arrow of a group.
            if (openGroup == null) {
              Image(
                painter = painterResource(R.drawable.ic_logo),
                contentDescription = null,
                modifier = Modifier.height(LOGO_HEIGHT).aspectRatio(LOGO_ASPECT_RATIO),
              )
              Spacer(Modifier.width(12.dp))
            }
            Text(
              text =
                if (openGroup == null) stringResource(R.string.app_name) else groupTitle(openGroup.group),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              // Heading: the screen reader can jump straight to it.
              modifier = Modifier.semantics { heading() },
            )
          }
        },
        navigationIcon = {
          if (openGroup != null) {
            IconButton(onClick = actions.onBack) {
              Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
            }
          }
        },
        actions = {
          if (library == null) {
            // The policy can be read before granting the permission, and while loading or after an error.
            OverflowMenu { close -> PrivacyPolicyItem(actions, close) }
          } else {
            OverflowMenu { close ->
              if (openGroup == null) {
                LibraryMenu(library, sleepTimerEndsAt != null, playbackState.speed, actions, close) { dialog = it }
              } else {
                GroupMenu(openGroup.group, actions, close) { dialog = it }
                val openPlaylist = openGroup.playlist
                if (openPlaylist != null) {
                  MenuItem(R.string.rename_playlist) { close(); dialog = LibraryDialog.Rename(openPlaylist) }
                  MenuItem(R.string.delete_playlist) { close(); dialog = LibraryDialog.Delete(openPlaylist) }
                }
              }
            }
          }
        },
      )
    },
    bottomBar = {
      // The section bar goes at the very bottom; the current song, right above it.
      val showNavigation = view.nav == NavStyle.BOTTOM_BAR && library != null
      Column {
        if (playbackState.currentSongId != null) {
          MiniPlayer(playbackState, actions, applyNavigationPadding = !showNavigation, customCover = currentCover)
        }
        if (showNavigation) LibraryNavigationBar(browsing, view.navLabels, view.musicMenu, actions)
      }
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
              favorites = playlists.favoritePaths,
              groupKey = openGroup?.group?.key,
              playlistId = openGroup?.playlist?.id,
              density = view.density,
              actions = actions,
              onDialog = { dialog = it },
            )
          if (openGroup != null) {
            if (openGroup.group.songs.isEmpty()) {
              Centered { Text(stringResource(emptyMessage(openGroup.group.key)), textAlign = TextAlign.Center) }
            } else {
              SongList(openGroup.group.songs, rows)
            }
          } else if (uiState.library.songs.isEmpty() && uiState.library.hidden.isEmpty()) {
            Centered { Text(stringResource(R.string.no_songs)) }
          } else {
            LibraryContent(uiState.library, favoriteSongs, playlistSongs, searchResults, browsing, view, rows, actions) { dialog = it }
          }
        }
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
internal fun Centered(content: @Composable () -> Unit) {
  Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
    content()
  }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun MainScreenPreview() {
  SolaLiraTheme {
    MainScreen(
      uiState =
        MainScreenUiState.Success(
          Library.from(
            listOf(
              Song(1, "First song", "Artist", "Album", 1, 215_000, fileName = "a.mp3"),
              Song(2, "Second song", null, null, 2, 3_725_000, fileName = "b.mp3"),
            )
          )
        ),
      permissionDenied = false,
      onRequestPermission = {},
      playlists = PlaylistData(favorites = listOf("a.mp3")),
      playbackState =
        PlaybackState(currentSongId = 1, title = "First song", artist = "Artist", isPlaying = true, hasNext = true),
    )
  }
}
