package io.github.df_ra.solalira.ui.main

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.data.DUPLICATES_KEY
import io.github.df_ra.solalira.data.FAVORITES_KEY
import io.github.df_ra.solalira.data.FileCoverStore
import io.github.df_ra.solalira.data.HIDDEN_KEY
import io.github.df_ra.solalira.data.Library
import io.github.df_ra.solalira.data.MediaStoreSongRepository
import io.github.df_ra.solalira.data.PlaylistData
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.SongGroup
import io.github.df_ra.solalira.data.SqlitePlaylistRepository
import io.github.df_ra.solalira.data.favoritesGroup
import io.github.df_ra.solalira.data.formatDuration
import io.github.df_ra.solalira.data.playlistGroup
import io.github.df_ra.solalira.data.playlistIdOf
import io.github.df_ra.solalira.data.resolveGroup
import io.github.df_ra.solalira.data.searchSongs
import io.github.df_ra.solalira.playback.DEFAULT_PLAYBACK_SPEED
import io.github.df_ra.solalira.playback.EqualizerState
import io.github.df_ra.solalira.playback.Media3PlaybackController
import io.github.df_ra.solalira.playback.PlaybackState
import io.github.df_ra.solalira.playback.isSameSpeed
import io.github.df_ra.solalira.playback.songUri
import io.github.df_ra.solalira.ui.theme.SolaLiraTheme
import kotlinx.coroutines.delay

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

/**
 * Asks the system to reindex the music and downloads folders, and reports when it is done.
 * It makes freshly copied files show up.
 */
private fun rescanMedia(context: Context, onDone: () -> Unit) {
  val folders =
    listOf(Environment.DIRECTORY_MUSIC, Environment.DIRECTORY_DOWNLOADS).map {
      Environment.getExternalStoragePublicDirectory(it).path
    }
  var pending = folders.size
  val mainExecutor = ContextCompat.getMainExecutor(context)
  MediaScannerConnection.scanFile(context.applicationContext, folders.toTypedArray(), null) { _, _ ->
    mainExecutor.execute {
      pending--
      if (pending == 0) onDone()
    }
  }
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
    val database = SqlitePlaylistRepository(appContext)
    MainScreenViewModel(
      MediaStoreSongRepository(appContext.contentResolver),
      Media3PlaybackController(appContext),
      database,
      database,
      FileCoverStore(appContext),
    )
  }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val browsing by viewModel.browsing.collectAsStateWithLifecycle()
  val playlists by viewModel.playlists.collectAsStateWithLifecycle()
  val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
  val equalizer by viewModel.equalizer.collectAsStateWithLifecycle()
  val sleepTimerEndsAt by viewModel.sleepTimerEndsAt.collectAsStateWithLifecycle()
  val view by ViewSettings.options.collectAsStateWithLifecycle()
  var permissionDenied by rememberSaveable { mutableStateOf(false) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      permissionDenied = !granted
      if (granted) viewModel.loadSongs()
    }

  // System photo picker: it needs no permissions. Remembers which album it was opened for.
  var coverTarget by remember { mutableStateOf<List<Song>>(emptyList()) }
  val coverPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null && coverTarget.isNotEmpty()) viewModel.onSetCover(coverTarget, uri.toString())
      coverTarget = emptyList()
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
      onPickCover = { songs ->
        coverTarget = songs
        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
      },
      onRemoveCover = viewModel::onRemoveCover,
      onUnhide = viewModel::onUnhide,
      onShare = { song -> shareSong(context, song) },
      onDeleteFile = { song ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          val request = MediaStore.createDeleteRequest(appContext.contentResolver, listOf(songUri(song.id)))
          deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        }
      },
      onRescan = {
        ArtCache.forgetMissing()
        rescanMedia(appContext) { viewModel.loadSongs() }
      },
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
    playbackState = playbackState,
    equalizer = equalizer,
    sleepTimerEndsAt = sleepTimerEndsAt,
    actions = actions,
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
  playbackState: PlaybackState = PlaybackState(),
  equalizer: EqualizerState? = null,
  sleepTimerEndsAt: Long? = null,
  actions: ScreenActions = ScreenActions(),
  view: ViewOptions = ViewOptions(),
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
  // Cover chosen for the song that is playing, if its album has one.
  val currentCover =
    remember(library, playbackState.currentSongId) {
      library?.songs?.firstOrNull { it.id == playbackState.currentSongId }?.customCover
    }

  // Before the overlays: the speed dialog also opens from the Now playing screen.
  dialog?.let {
    LibraryDialogHost(
      dialog = it,
      playlists = playlists,
      genres = remember(library) { library?.genres?.mapNotNull { group -> group.title }.orEmpty() },
      sleepTimerEndsAt = sleepTimerEndsAt,
      playbackSpeed = playbackState.speed,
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
        val currentPath =
          remember(library, playbackState.currentSongId) {
            library?.songs?.firstOrNull { it.id == playbackState.currentSongId }?.path
          }
        NowPlayingScreen(
          state = playbackState,
          isFavorite = currentPath in favorites,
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
                if (openGroup == null) stringResource(R.string.app_name) else groupTitle(openGroup),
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
                GroupMenu(openGroup, actions, close) { dialog = it }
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
              favorites = favorites,
              groupKey = openGroup?.key,
              density = view.density,
              actions = actions,
              onDialog = { dialog = it },
            )
          if (openGroup != null) {
            if (openGroup.songs.isEmpty()) {
              Centered { Text(stringResource(emptyMessage(openGroup.key)), textAlign = TextAlign.Center) }
            } else {
              SongList(openGroup.songs, rows)
            }
          } else if (uiState.library.songs.isEmpty() && uiState.library.hidden.isEmpty()) {
            Centered { Text(stringResource(R.string.no_songs)) }
          } else {
            LibraryContent(uiState.library, playlists, browsing, view, rows, actions) { dialog = it }
          }
        }
      }
    }
  }
}

private fun emptyMessage(groupKey: String): Int =
  when (groupKey) {
    FAVORITES_KEY -> R.string.empty_favorites
    HIDDEN_KEY -> R.string.empty_hidden
    DUPLICATES_KEY -> R.string.empty_duplicates
    else -> R.string.empty_playlist
  }

@Composable
private fun MenuItem(label: Int, enabled: Boolean = true, onClick: () -> Unit) {
  DropdownMenuItem(text = { Text(stringResource(label)) }, enabled = enabled, onClick = onClick)
}

/** Top bar menu in the library. */
@Composable
private fun LibraryMenu(
  library: Library,
  isSleepTimerOn: Boolean,
  playbackSpeed: Float,
  actions: ScreenActions,
  close: () -> Unit,
  onDialog: (LibraryDialog) -> Unit,
) {
  MenuItem(R.string.shuffle_all, enabled = library.songs.isNotEmpty()) { close(); actions.onShuffleAll(library.songs) }
  MenuItem(if (isSleepTimerOn) R.string.sleep_timer_on else R.string.sleep_timer) { close(); onDialog(LibraryDialog.SleepTimer) }
  DropdownMenuItem(
    text = {
      Text(
        if (isSameSpeed(playbackSpeed, DEFAULT_PLAYBACK_SPEED)) stringResource(R.string.playback_speed)
        else stringResource(R.string.playback_speed_value, speedLabel(playbackSpeed))
      )
    },
    onClick = { close(); onDialog(LibraryDialog.PlaybackSpeed) },
  )
  MenuItem(R.string.equalizer) { close(); actions.onOpenOverlay(Overlay.EQUALIZER) }
  MenuItem(R.string.rescan) { close(); actions.onRescan() }
  MenuItem(R.string.find_duplicates) { close(); actions.onGroupClick(DUPLICATES_KEY) }
  MenuItem(R.string.hidden_files) { close(); actions.onGroupClick(HIDDEN_KEY) }
  MenuItem(R.string.view_options) { close(); onDialog(LibraryDialog.View) }
  MenuItem(R.string.theme) { close(); onDialog(LibraryDialog.Theme) }
  PrivacyPolicyItem(actions, close)
}

@Composable
private fun PrivacyPolicyItem(actions: ScreenActions, close: () -> Unit) {
  MenuItem(R.string.privacy_policy) { close(); actions.onOpenPrivacyPolicy() }
}

/** Actions on all the songs of a group: shuffle, set genre, hide. */
@Composable
private fun GroupMenu(group: SongGroup, actions: ScreenActions, close: () -> Unit, onDialog: (LibraryDialog) -> Unit) {
  if (group.songs.isEmpty()) return
  MenuItem(R.string.shuffle_group) { close(); actions.onShuffleAll(group.songs) }
  if (group.key.startsWith("album:")) {
    MenuItem(R.string.pick_cover) { close(); actions.onPickCover(group.songs) }
    if (group.songs.any { it.customCover != null }) {
      MenuItem(R.string.remove_cover) { close(); actions.onRemoveCover(group.songs) }
    }
  }
  if (group.key != HIDDEN_KEY) {
    MenuItem(R.string.assign_genre) { close(); onDialog(LibraryDialog.Genre(group.songs)) }
    MenuItem(R.string.hide_group) { close(); actions.onHide(group.songs) }
  }
}

/** What each song row needs to know about the context it is shown in. */
internal class SongRows(
  val currentSongId: Long?,
  val favorites: Set<String>,
  /** Key of the open group, if the rows belong to one; it changes the menu options. */
  val groupKey: String?,
  val density: ListDensity,
  val actions: ScreenActions,
  val onDialog: (LibraryDialog) -> Unit,
) {
  /** The same rows, shown inside the group [key]. */
  fun inGroup(key: String) = SongRows(currentSongId, favorites, key, density, actions, onDialog)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryContent(
  library: Library,
  playlists: PlaylistData,
  browsing: Browsing,
  view: ViewOptions,
  rows: SongRows,
  actions: ScreenActions,
  onDialog: (LibraryDialog) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    TextField(
      value = browsing.query,
      onValueChange = actions.onQueryChange,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
      singleLine = true,
      shape = CircleShape,
      colors =
        TextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          focusedIndicatorColor = Color.Transparent,
          unfocusedIndicatorColor = Color.Transparent,
        ),
      placeholder = {
        val isLargeText = LocalDensity.current.fontScale >= LARGE_TEXT_SCALE
        Text(
          text = stringResource(if (isLargeText) R.string.search_hint_short else R.string.search_hint),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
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

    if (view.nav == NavStyle.TABS) {
      // Scrollable: each tab is as wide as its text, so none is cut off on narrow screens.
      PrimaryScrollableTabRow(selectedTabIndex = browsing.tab.ordinal, edgePadding = 8.dp) {
        LibraryTab.entries.forEach { tab -> LibraryTabItem(tab, browsing.tab, actions) }
      }
    }

    when (browsing.tab) {
      LibraryTab.SONGS -> SongList(library.songs, rows)
      LibraryTab.ALBUMS ->
        if (view.albums == AlbumView.GRID) {
          GroupGrid(library.albums, actions, onDialog)
        } else {
          GroupList(library.albums, actions, onDialog, showArt = true)
        }
      LibraryTab.ARTISTS -> GroupList(library.artists, actions, onDialog, icon = R.drawable.ic_person)
      LibraryTab.GENRES -> GroupList(library.genres, actions, onDialog, icon = R.drawable.ic_label)
      LibraryTab.FOLDERS -> GroupList(library.folders, actions, onDialog, icon = R.drawable.ic_folder)
      LibraryTab.PLAYLISTS -> PlaylistsTab(library, playlists, actions, onDialog)
      LibraryTab.FAVORITES -> {
        val favorites = remember(library, playlists.favorites) { favoritesGroup(library, playlists) }
        if (favorites.songs.isEmpty()) {
          Centered { Text(stringResource(R.string.empty_favorites), textAlign = TextAlign.Center) }
        } else {
          SongList(favorites.songs, rows.inGroup(FAVORITES_KEY))
        }
      }
    }
  }
}

@Composable
private fun LibraryTabItem(tab: LibraryTab, current: LibraryTab, actions: ScreenActions) {
  Tab(
    selected = tab == current,
    onClick = { actions.onTabSelected(tab) },
    text = { Text(stringResource(tab.labelRes), maxLines = 1) },
    // The active tab stands out by color and by the line; the others use a neutral tone.
    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

private val LibraryTab.iconRes: Int
  get() =
    when (this) {
      LibraryTab.SONGS -> R.drawable.ic_music_note
      LibraryTab.ALBUMS -> R.drawable.ic_album
      LibraryTab.ARTISTS -> R.drawable.ic_person
      LibraryTab.GENRES -> R.drawable.ic_label
      LibraryTab.FOLDERS -> R.drawable.ic_explore
      LibraryTab.PLAYLISTS -> R.drawable.ic_queue_music
      LibraryTab.FAVORITES -> R.drawable.ic_favorite
    }

/**
 * Main navigation at the bottom of the screen, within thumb reach. Four sections: Explore
 * (folders), the music, Playlists and Favorites. The music one holds the four ways of viewing
 * it; tapping it while already in it opens, upwards, the menu to switch between them.
 */
@Composable
private fun LibraryNavigationBar(browsing: Browsing, labels: NavLabels, musicMenu: MusicMenu, actions: ScreenActions) {
  var isMusicMenuOpen by remember { mutableStateOf(false) }
  val isInMusic = browsing.tab in MUSIC_TABS
  NavigationBar {
    NavItem(LibraryTab.FOLDERS, R.string.nav_explore, browsing.tab == LibraryTab.FOLDERS, labels) {
      actions.onTabSelected(LibraryTab.FOLDERS)
    }
    // The music: goes to the last view used; if you are already in it, opens the views menu.
    NavItem(
      tab = browsing.musicTab,
      label = browsing.musicTab.labelRes,
      isSelected = isInMusic,
      labels = labels,
      onClickLabel = R.string.change_music_view,
      hasMenu = true,
      menu = {
        DropdownMenu(expanded = isMusicMenuOpen, onDismissRequest = { isMusicMenuOpen = false }) {
          // Bottom to top, from the smallest unit to the one that groups the most: song, album, artist, genre.
          MUSIC_TABS.asReversed().forEach { tab ->
            DropdownMenuItem(
              text = { Text(stringResource(tab.labelRes)) },
              leadingIcon = { Icon(painterResource(tab.iconRes), contentDescription = null) },
              trailingIcon = {
                if (tab == browsing.tab) Icon(painterResource(R.drawable.ic_check), stringResource(R.string.selected))
              },
              onClick = {
                isMusicMenuOpen = false
                actions.onTabSelected(tab)
              },
            )
          }
        }
      },
    ) {
      // Goes to the music (to the last view used) and, depending on the chosen option, opens the views menu.
      if (!isInMusic) actions.onTabSelected(browsing.musicTab)
      if (isInMusic || musicMenu == MusicMenu.ON_TAP) isMusicMenuOpen = true
    }
    NavItem(LibraryTab.PLAYLISTS, R.string.tab_playlists, browsing.tab == LibraryTab.PLAYLISTS, labels) {
      actions.onTabSelected(LibraryTab.PLAYLISTS)
    }
    NavItem(LibraryTab.FAVORITES, R.string.favorites, browsing.tab == LibraryTab.FAVORITES, labels) {
      actions.onTabSelected(LibraryTab.FAVORITES)
    }
  }
}

/** A section of the bar. With no visible name, the icon keeps it for the screen reader. */
@Composable
private fun RowScope.NavItem(
  tab: LibraryTab,
  label: Int,
  isSelected: Boolean,
  labels: NavLabels,
  onClickLabel: Int? = null,
  /** Draws an arrow next to the icon: it signals that this section opens options. */
  hasMenu: Boolean = false,
  menu: (@Composable () -> Unit)? = null,
  onClick: () -> Unit,
) {
  val name = stringResource(label)
  val clickLabel = onClickLabel?.let { stringResource(it) }
  NavigationBarItem(
    selected = isSelected,
    onClick = onClick,
    modifier = if (clickLabel != null) Modifier.semantics { onClick(label = clickLabel, action = null) } else Modifier,
    icon = {
      Box {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(painterResource(tab.iconRes), contentDescription = if (labels == NavLabels.NONE) name else null)
          if (hasMenu) {
            Icon(painterResource(R.drawable.ic_expand_less), contentDescription = null, modifier = Modifier.size(18.dp))
          }
        }
        // The menu is anchored to the icon; since it sits at the bottom, it opens upwards.
        menu?.invoke()
      }
    },
    label =
      if (labels == NavLabels.NONE) {
        null
      } else {
        { Text(text = name, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
      },
    alwaysShowLabel = labels == NavLabels.ALWAYS,
  )
}
private val LibraryTab.labelRes: Int
  get() =
    when (this) {
      LibraryTab.SONGS -> R.string.tab_songs
      LibraryTab.ALBUMS -> R.string.tab_albums
      LibraryTab.ARTISTS -> R.string.tab_artists
      LibraryTab.GENRES -> R.string.tab_genres
      LibraryTab.FOLDERS -> R.string.tab_folders
      LibraryTab.PLAYLISTS -> R.string.tab_playlists
      LibraryTab.FAVORITES -> R.string.favorites
    }

/** Name of a group, with the text that matches its type when it has none of its own. */
@Composable
private fun groupTitle(group: SongGroup): String =
  group.title
    ?: stringResource(
      when {
        group.key == FAVORITES_KEY -> R.string.favorites
        group.key == HIDDEN_KEY -> R.string.hidden_files
        group.key == DUPLICATES_KEY -> R.string.duplicates
        group.key.startsWith("album:") -> R.string.unknown_album
        group.key.startsWith("artist:") -> R.string.unknown_artist
        group.key.startsWith("genre:") -> R.string.unknown_genre
        else -> R.string.unknown_folder
      }
    )

@Composable
private fun SongList(songs: List<Song>, rows: SongRows) {
  LazyColumn(modifier = Modifier.fillMaxSize()) {
    items(songs, key = { it.id }) { song -> SongRow(song, songs, rows) }
  }
}

/** Duration spoken in words, for the screen reader: "4 minutes and 15 seconds". */
@Composable
internal fun spokenDuration(durationMs: Long): String {
  val totalSeconds = ((durationMs.coerceAtLeast(0) + 500) / 1000).toInt()
  val minutes = totalSeconds / 60
  val seconds = totalSeconds % 60
  return stringResource(
    R.string.duration_spoken,
    pluralStringResource(R.plurals.minutes, minutes, minutes),
    pluralStringResource(R.plurals.seconds, seconds, seconds),
  )
}

/** Mark over the cover of the song that is playing: an icon, so it does not rely on the title color alone. */
@Composable
private fun NowPlayingBadge() {
  Box(
    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.5f)),
    contentAlignment = Alignment.Center,
  ) {
    Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(24.dp), tint = Color.White)
  }
}

@Composable
private fun SongRow(song: Song, shownSongs: List<Song>, rows: SongRows) {
  val artist = song.artist ?: stringResource(R.string.unknown_artist)
  val album = song.album ?: stringResource(R.string.unknown_album)
  val isCurrent = song.id == rows.currentSongId
  val isFavorite = song.path in rows.favorites
  val actions = rows.actions
  // With large text the text takes two lines and the duration drops to the second one, instead of being cut off.
  val isLargeText = LocalDensity.current.fontScale >= LARGE_TEXT_SCALE
  val textLines = if (isLargeText) 2 else 1
  // Compact: a single line without cover. With large text it is ignored, so the text is not cut off.
  val isCompact = rows.density == ListDensity.COMPACT && !isLargeText
  val duration = formatDuration(song.durationMs)
  val detailsSpoken = "$artist, $album, ${spokenDuration(song.durationMs)}"
  val playLabel = stringResource(R.string.play)
  val nowPlaying = stringResource(R.string.now_playing)
  val favoriteLabel = stringResource(if (isFavorite) R.string.remove_favorite else R.string.add_favorite)
  val playNextLabel = stringResource(R.string.play_next)
  val addToPlaylistLabel = stringResource(R.string.add_to_playlist_title)
  val isRegularList = rows.groupKey != HIDDEN_KEY
  ListItem(
    modifier =
      Modifier.clickable(onClickLabel = playLabel) { actions.onSongClick(song, shownSongs) }
        .semantics {
          if (isCurrent) stateDescription = nowPlaying
          // Direct actions for the screen reader, without having to find the three-dot menu.
          if (isRegularList) {
            customActions =
              listOf(
                CustomAccessibilityAction(favoriteLabel) { actions.onToggleFavorite(song); true },
                CustomAccessibilityAction(playNextLabel) { actions.onPlayNext(song); true },
                CustomAccessibilityAction(addToPlaylistLabel) { rows.onDialog(LibraryDialog.AddToPlaylist(song)); true },
              )
          }
        },
    leadingContent =
      if (isCompact) {
        null
      } else {
        {
          Box(contentAlignment = Alignment.Center) {
            Thumbnail(song.id, song.albumId, seed = song.album ?: song.title, customCover = song.customCover)
            if (isCurrent) NowPlayingBadge()
          }
        }
      },
    headlineContent = {
      val titleColor = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
      if (isCompact) {
        // Everything on one line: "playing" and favorite marks, title, and artist in a secondary tone.
        val secondary = MaterialTheme.colorScheme.onSurfaceVariant
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (isCurrent) {
            Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.padding(end = 4.dp).size(16.dp), tint = titleColor)
          }
          if (isFavorite) {
            Icon(
              painter = painterResource(R.drawable.ic_favorite),
              contentDescription = stringResource(R.string.favorite_mark),
              modifier = Modifier.padding(end = 4.dp).size(14.dp),
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          Text(
            text =
              buildAnnotatedString {
                withStyle(SpanStyle(color = titleColor, fontWeight = if (isCurrent) FontWeight.SemiBold else null)) { append(song.title) }
                withStyle(SpanStyle(color = secondary)) { append("  ·  $artist") }
              },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { contentDescription = "${song.title}, $detailsSpoken" },
          )
        }
      } else {
        Text(
          text = song.title,
          maxLines = textLines,
          overflow = TextOverflow.Ellipsis,
          color = titleColor,
          fontWeight = if (isCurrent) FontWeight.SemiBold else null,
        )
      }
    },
    supportingContent = if (isCompact) null else ({
      // The favorite mark goes next to the artist: that way it takes no width from the title.
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (isFavorite) {
          Icon(
            painter = painterResource(R.drawable.ic_favorite),
            contentDescription = stringResource(R.string.favorite_mark),
            modifier = Modifier.padding(end = 4.dp).size(14.dp),
            tint = MaterialTheme.colorScheme.primary,
          )
        }
        Text(
          text = if (isLargeText) "$artist · $album · $duration" else "$artist · $album",
          maxLines = textLines,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.semantics { contentDescription = detailsSpoken },
        )
      }
    }),
    trailingContent = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (!isLargeText) {
          Text(
            text = duration,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // It is already spoken in words on the artist line.
            modifier = Modifier.clearAndSetSemantics {},
          )
        }
        OverflowMenu { close -> SongMenu(song, isFavorite, rows, close) }
      }
    },
  )
}
/** Options of a song; they vary with the list it is shown in. */
@Composable
private fun SongMenu(song: Song, isFavorite: Boolean, rows: SongRows, close: () -> Unit) {
  val actions = rows.actions
  val playlistId = rows.groupKey?.let(::playlistIdOf)
  if (rows.groupKey == HIDDEN_KEY) {
    MenuItem(R.string.unhide) { close(); actions.onUnhide(song) }
    MenuItem(R.string.details) { close(); rows.onDialog(LibraryDialog.Details(song)) }
    return
  }
  MenuItem(R.string.play_next) { close(); actions.onPlayNext(song) }
  MenuItem(if (isFavorite) R.string.remove_favorite else R.string.add_favorite) { close(); actions.onToggleFavorite(song) }
  MenuItem(R.string.add_to_playlist) { close(); rows.onDialog(LibraryDialog.AddToPlaylist(song)) }
  if (playlistId != null) {
    MenuItem(R.string.move_up) { close(); actions.onMoveInPlaylist(playlistId, song, -1) }
    MenuItem(R.string.move_down) { close(); actions.onMoveInPlaylist(playlistId, song, 1) }
    MenuItem(R.string.remove_from_playlist) { close(); actions.onRemoveFromPlaylist(playlistId, song) }
  }
  MenuItem(R.string.go_to_album) { close(); actions.onGoToAlbum(song) }
  MenuItem(R.string.go_to_artist) { close(); actions.onGoToArtist(song) }
  MenuItem(R.string.edit_tags) { close(); rows.onDialog(LibraryDialog.EditTags(song)) }
  MenuItem(R.string.details) { close(); rows.onDialog(LibraryDialog.Details(song)) }
  MenuItem(R.string.share) { close(); actions.onShare(song) }
  MenuItem(R.string.hide) { close(); actions.onHide(listOf(song)) }
  if (rows.groupKey == DUPLICATES_KEY && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    MenuItem(R.string.delete_file) { close(); actions.onDeleteFile(song) }
  }
}

/** Three-dot button with its menu; [items] receives the function that closes it. */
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
private fun GroupRow(
  title: String,
  detail: String?,
  songCount: Int,
  onClick: () -> Unit,
  leading: (@Composable () -> Unit)? = null,
  menu: (@Composable (close: () -> Unit) -> Unit)? = null,
) {
  val count = pluralStringResource(R.plurals.song_count, songCount, songCount)
  ListItem(
    modifier = Modifier.clickable(onClickLabel = stringResource(R.string.open), onClick = onClick),
    leadingContent = leading,
    headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    supportingContent = {
      // The count never shrinks: when space runs out, the detail before it is the one cut short.
      Row {
        if (detail != null) {
          Text(detail, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(" · ", maxLines = 1)
        }
        Text(count, maxLines = 1, softWrap = false)
      }
    },
    trailingContent = menu?.let { { OverflowMenu(it) } },
  )
}

@Composable
private fun GroupList(
  groups: List<SongGroup>,
  actions: ScreenActions,
  onDialog: (LibraryDialog) -> Unit,
  showArt: Boolean = false,
  /** Row icon when no cover is shown. */
  icon: Int? = null,
) {
  LazyColumn(modifier = Modifier.fillMaxSize()) {
    items(groups, key = { it.key }) { group ->
      val detail =
        when {
          group.isVariousArtists -> stringResource(R.string.various_artists)
          group.key.startsWith("album:") -> group.subtitle ?: stringResource(R.string.unknown_artist)
          else -> group.subtitle
        }
      val first = group.songs.firstOrNull()
      GroupRow(
        title = groupTitle(group),
        detail = detail,
        songCount = group.songs.size,
        onClick = { actions.onGroupClick(group.key) },
        leading =
          when {
            showArt && first != null ->
              ({ Thumbnail(first.id, first.albumId, seed = first.album ?: first.title, customCover = first.customCover) })
            icon != null -> ({ GroupIcon(icon) })
            else -> null
          },
        menu = { close -> GroupMenu(group, actions, close, onDialog) },
      )
    }
  }
}

/** Albums as a grid of covers: the image is what tells them apart at a glance. */
@Composable
private fun GroupGrid(groups: List<SongGroup>, actions: ScreenActions, onDialog: (LibraryDialog) -> Unit) {
  val openLabel = stringResource(R.string.open)
  LazyVerticalGrid(
    // 136 dp: a 320 dp wide screen fits two columns instead of one giant cover.
    columns = GridCells.Adaptive(minSize = 136.dp),
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    gridItems(groups, key = { it.key }) { group ->
      val first = group.songs.firstOrNull()
      val detail =
        if (group.isVariousArtists) stringResource(R.string.various_artists)
        else group.subtitle ?: stringResource(R.string.unknown_artist)
      Column(
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = openLabel) { actions.onGroupClick(group.key) }
      ) {
        if (first != null) {
          Cover(
            songId = first.id,
            albumId = first.albumId,
            seed = first.album ?: first.title,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            customCover = first.customCover,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f).padding(start = 4.dp, top = 6.dp, bottom = 6.dp)) {
            Text(groupTitle(group), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(
              text = detail,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          OverflowMenu { close -> GroupMenu(group, actions, close, onDialog) }
        }
      }
    }
  }
}

@Composable
private fun PlaylistsTab(
  library: Library,
  playlists: PlaylistData,
  actions: ScreenActions,
  onDialog: (LibraryDialog) -> Unit,
) {
  LazyColumn(modifier = Modifier.fillMaxSize()) {
    item(key = "new") {
      ListItem(
        modifier = Modifier.clickable { onDialog(LibraryDialog.NewPlaylist(firstSong = null)) },
        leadingContent = { GroupIcon(R.drawable.ic_add) },
        headlineContent = { Text(stringResource(R.string.new_playlist)) },
      )
    }
    items(playlists.playlists, key = { it.id }) { playlist ->
      val group = remember(library, playlist) { playlistGroup(library, playlist) }
      GroupRow(
        title = playlist.name,
        detail = null,
        songCount = group.songs.size,
        onClick = { actions.onGroupClick(group.key) },
        leading = { GroupIcon(R.drawable.ic_queue_music) },
        // Rename and delete without having to open the playlist.
        menu = { close ->
          if (group.songs.isNotEmpty()) MenuItem(R.string.shuffle_group) { close(); actions.onShuffleAll(group.songs) }
          MenuItem(R.string.rename_playlist) { close(); onDialog(LibraryDialog.Rename(playlist)) }
          MenuItem(R.string.delete_playlist) { close(); onDialog(LibraryDialog.Delete(playlist)) }
        },
      )
    }
    if (playlists.playlists.isEmpty()) {
      item(key = "empty") {
        Text(
          text = stringResource(R.string.no_playlists_yet),
          modifier = Modifier.fillMaxWidth().padding(24.dp),
          textAlign = TextAlign.Center,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
/** Bottom bar with the current song: cover, progress and controls. Tapping the text opens the full screen. */
@Composable
private fun MiniPlayer(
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
            Thumbnail(songId = it, albumId = -it - 1, seed = state.album ?: state.title, customCover = customCover)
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
