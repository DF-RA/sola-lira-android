package io.github.df_ra.solalira.ui.main

import androidx.compose.foundation.focusable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.RadioButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.df_ra.solalira.ui.theme.AppPalette
import io.github.df_ra.solalira.ui.theme.ThemeSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.data.Playlist
import io.github.df_ra.solalira.data.PlaylistData
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.formatDuration
import io.github.df_ra.solalira.playback.DEFAULT_PLAYBACK_SPEED
import io.github.df_ra.solalira.playback.PLAYBACK_SPEEDS
import io.github.df_ra.solalira.playback.isSameSpeed
import kotlinx.coroutines.delay

/** The library dialogs; only one open at a time. */
internal sealed interface LibraryDialog {
  data class AddToPlaylist(val song: Song) : LibraryDialog

  /** [firstSong] goes into the newly created playlist. */
  data class NewPlaylist(val firstSong: Song?) : LibraryDialog

  data class Rename(val playlist: Playlist) : LibraryDialog

  data class Delete(val playlist: Playlist) : LibraryDialog

  /** Sets a genre on all the [songs] at once. */
  data class Genre(val songs: List<Song>) : LibraryDialog

  data class EditTags(val song: Song) : LibraryDialog

  data class Details(val song: Song) : LibraryDialog

  data object SleepTimer : LibraryDialog

  data object PlaybackSpeed : LibraryDialog

  data object Theme : LibraryDialog

  data object View : LibraryDialog
}

@Composable
internal fun LibraryDialogHost(
  dialog: LibraryDialog,
  playlists: PlaylistData,
  /** Genres that already exist in the library, to pick one without typing it. */
  genres: List<String>,
  sleepTimerEndsAt: Long?,
  playbackSpeed: Float,
  actions: ScreenActions,
  onDialog: (LibraryDialog?) -> Unit,
) {
  val dismiss = { onDialog(null) }
  when (dialog) {
    is LibraryDialog.AddToPlaylist ->
      AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.add_to_playlist_title)) },
        text = {
          Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            if (playlists.playlists.isEmpty()) Text(stringResource(R.string.no_playlists_yet))
            playlists.playlists.forEach { playlist ->
              PickRow(playlist.name) {
                actions.onAddToPlaylist(playlist.id, dialog.song)
                dismiss()
              }
            }
          }
        },
        confirmButton = {
          TextButton(onClick = { onDialog(LibraryDialog.NewPlaylist(dialog.song)) }) {
            Text(stringResource(R.string.new_playlist))
          }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
      )
    is LibraryDialog.NewPlaylist ->
      NameDialog(
        title = stringResource(R.string.new_playlist),
        label = stringResource(R.string.playlist_name),
        initialName = "",
        confirmLabel = stringResource(R.string.create),
        onConfirm = { actions.onCreatePlaylist(it, dialog.firstSong) },
        onDismiss = dismiss,
      )
    is LibraryDialog.Rename ->
      NameDialog(
        title = stringResource(R.string.rename_playlist),
        label = stringResource(R.string.playlist_name),
        initialName = dialog.playlist.name,
        confirmLabel = stringResource(R.string.save),
        onConfirm = { actions.onRenamePlaylist(dialog.playlist.id, it) },
        onDismiss = dismiss,
      )
    is LibraryDialog.Delete ->
      AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.delete_playlist)) },
        text = { Text(stringResource(R.string.delete_playlist_confirm, dialog.playlist.name)) },
        confirmButton = {
          TextButton(
            onClick = {
              actions.onDeletePlaylist(dialog.playlist.id)
              dismiss()
            }
          ) {
            Text(stringResource(R.string.delete))
          }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
      )
    is LibraryDialog.Genre -> GenreDialog(dialog.songs, genres, actions, dismiss)
    is LibraryDialog.EditTags -> TagEditorDialog(dialog.song, actions, dismiss)
    is LibraryDialog.Details -> DetailsDialog(dialog.song, dismiss)
    LibraryDialog.SleepTimer -> SleepTimerDialog(sleepTimerEndsAt, actions, dismiss)
    LibraryDialog.PlaybackSpeed -> PlaybackSpeedDialog(playbackSpeed, actions, dismiss)
    LibraryDialog.Theme -> ThemeDialog(dismiss)
    LibraryDialog.View -> ViewDialog(dismiss)
  }
}

@Composable
private fun PickRow(text: String, onClick: () -> Unit) {
  // At least 48 dp tall: the recommended touch target size.
  Box(
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick),
    contentAlignment = Alignment.CenterStart,
  ) {
    Text(text)
  }
}

@Composable
private fun NameDialog(
  title: String,
  label: String,
  initialName: String,
  confirmLabel: String,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf(initialName) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text(label) })
    },
    confirmButton = {
      TextButton(
        enabled = name.isNotBlank(),
        onClick = {
          onConfirm(name)
          onDismiss()
        },
      ) {
        Text(confirmLabel)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}

/** Type a genre or pick an existing one, for one song or for all the songs of a group. */
@Composable
private fun GenreDialog(songs: List<Song>, genres: List<String>, actions: ScreenActions, onDismiss: () -> Unit) {
  val shared = songs.map { it.genre }.distinct().singleOrNull().orEmpty()
  var genre by remember { mutableStateOf(shared) }
  val apply = { value: String ->
    actions.onSetGenre(songs, value)
    onDismiss()
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.assign_genre_title)) },
    text = {
      Column {
        Text(
          text = pluralStringResource(R.plurals.genre_applies_to, songs.size, songs.size),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = genre,
          onValueChange = { genre = it },
          singleLine = true,
          label = { Text(stringResource(R.string.genre)) },
          modifier = Modifier.padding(top = 8.dp),
        )
        Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
          genres.forEach { existing -> PickRow(existing) { apply(existing) } }
        }
      }
    },
    confirmButton = { TextButton(onClick = { apply(genre) }) { Text(stringResource(R.string.save)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}

/** Fixes title, artist, album and genre. It is saved in the app; the file is not modified. */
@Composable
private fun TagEditorDialog(song: Song, actions: ScreenActions, onDismiss: () -> Unit) {
  var title by remember { mutableStateOf(song.title) }
  var artist by remember { mutableStateOf(song.artist.orEmpty()) }
  var album by remember { mutableStateOf(song.album.orEmpty()) }
  var genre by remember { mutableStateOf(song.genre.orEmpty()) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.edit_tags_title)) },
    text = {
      // Focusable so that it takes the initial focus: on Android 8 and 9 the first field would get it,
      // and the keyboard would open over the other fields and the buttons.
      Column(
        modifier = Modifier.focusable().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(title, { title = it }, singleLine = true, label = { Text(stringResource(R.string.tag_title)) })
        OutlinedTextField(artist, { artist = it }, singleLine = true, label = { Text(stringResource(R.string.tag_artist)) })
        OutlinedTextField(album, { album = it }, singleLine = true, label = { Text(stringResource(R.string.tag_album)) })
        OutlinedTextField(genre, { genre = it }, singleLine = true, label = { Text(stringResource(R.string.genre)) })
        Text(
          text = stringResource(R.string.edit_tags_note),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          actions.onEditTags(song, TagEdit(title, artist, album, genre))
          onDismiss()
        }
      ) {
        Text(stringResource(R.string.save))
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}

internal fun formatSize(bytes: Long): String =
  if (bytes >= 1024 * 1024) "%.1f MB".format(bytes / (1024.0 * 1024.0)) else "%d KB".format(bytes / 1024)

/** Approximate quality in kbps from the size and the duration; null if either is missing. */
internal fun bitrateKbps(sizeBytes: Long, durationMs: Long): Long? =
  if (sizeBytes <= 0 || durationMs <= 0) null else sizeBytes * 8 / durationMs

@Composable
private fun DetailsDialog(song: Song, onDismiss: () -> Unit) {
  val unknown = stringResource(R.string.unknown_value)
  val rows =
    listOf(
      R.string.tag_title to song.title,
      R.string.tag_artist to (song.artist ?: unknown),
      R.string.tag_album to (song.album ?: unknown),
      R.string.genre to (song.genre ?: unknown),
      R.string.detail_duration to formatDuration(song.durationMs),
      R.string.detail_format to (song.mimeType ?: song.fileName.substringAfterLast('.', unknown)),
      R.string.detail_size to if (song.sizeBytes > 0) formatSize(song.sizeBytes) else unknown,
      R.string.detail_bitrate to (bitrateKbps(song.sizeBytes, song.durationMs)?.let { "$it kbps" } ?: unknown),
      R.string.detail_path to song.path,
    )
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.details)) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        rows.forEach { (label, value) ->
          Column {
            Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value)
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
  )
}

private val SLEEP_OPTIONS_MINUTES = listOf(15, 30, 45, 60, 90)

@Composable
private fun SleepTimerDialog(endsAt: Long?, actions: ScreenActions, onDismiss: () -> Unit) {
  var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(endsAt) {
    while (endsAt != null) {
      now = System.currentTimeMillis()
      delay(1000)
    }
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.sleep_timer)) },
    text = {
      Column {
        if (endsAt != null) {
          Text(stringResource(R.string.sleep_timer_active, formatDuration((endsAt - now).coerceAtLeast(0))))
        } else {
          Text(stringResource(R.string.sleep_timer_hint))
        }
        SLEEP_OPTIONS_MINUTES.forEach { minutes ->
          PickRow(pluralStringResource(R.plurals.minutes, minutes, minutes)) {
            actions.onStartSleepTimer(minutes)
            onDismiss()
          }
        }
      }
    },
    confirmButton = {
      if (endsAt != null) {
        TextButton(
          onClick = {
            actions.onCancelSleepTimer()
            onDismiss()
          }
        ) {
          Text(stringResource(R.string.sleep_timer_cancel))
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
  )
}

/** The offered speeds with the current one marked; tapping one applies it and closes. */
@Composable
private fun PlaybackSpeedDialog(current: Float, actions: ScreenActions, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.playback_speed)) },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        PLAYBACK_SPEEDS.forEach { speed ->
          val isSelected = isSameSpeed(speed, current)
          val label = speedLabel(speed)
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .selectable(
                  selected = isSelected,
                  role = Role.RadioButton,
                  onClick = {
                    actions.onPlaybackSpeed(speed)
                    onDismiss()
                  },
                ),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(selected = isSelected, onClick = null)
            Text(
              text = if (speed == DEFAULT_PLAYBACK_SPEED) stringResource(R.string.playback_speed_normal, label) else label,
              modifier = Modifier.padding(start = 12.dp),
            )
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
  )
}

private val AppPalette.labelRes: Int
  get() =
    when (this) {
      AppPalette.VIOLET -> R.string.theme_violet
      AppPalette.CORAL -> R.string.theme_coral
      AppPalette.EMERALD -> R.string.theme_emerald
      AppPalette.OCEAN -> R.string.theme_ocean
      AppPalette.AMBER -> R.string.theme_amber
    }

/** Choose the app color. Each option has a name and a swatch: it does not rely on color alone. */
@Composable
private fun ThemeDialog(onDismiss: () -> Unit) {
  val context = LocalContext.current
  val current by ThemeSettings.palette.collectAsStateWithLifecycle()
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.theme)) },
    text = {
      Column {
        Text(
          text = stringResource(R.string.theme_note),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AppPalette.entries.forEach { palette ->
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .selectable(
                  selected = palette == current,
                  role = Role.RadioButton,
                  onClick = { ThemeSettings.set(context, palette) },
                ),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(selected = palette == current, onClick = null)
            Box(modifier = Modifier.padding(start = 12.dp).size(24.dp).clip(CircleShape).background(palette.seed))
            Text(stringResource(palette.labelRes), modifier = Modifier.padding(start = 12.dp))
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
  )
}

/** An option with a name and a line explaining what changes. */
@Composable
private fun OptionRow(label: Int, description: Int, isSelected: Boolean, onClick: () -> Unit) {
  Row(
    modifier =
      Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    RadioButton(selected = isSelected, onClick = null)
    Column(modifier = Modifier.padding(start = 12.dp)) {
      Text(stringResource(label))
      Text(
        text = stringResource(description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun OptionGroupTitle(label: Int) {
  Text(
    text = stringResource(label),
    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
  )
}

/** Choose how the library looks. Each change is applied at once, behind the dialog. */
@Composable
private fun ViewDialog(onDismiss: () -> Unit) {
  val context = LocalContext.current
  val options by ViewSettings.options.collectAsStateWithLifecycle()
  val set = { changed: ViewOptions -> ViewSettings.set(context, changed) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.view_title)) },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        OptionGroupTitle(R.string.view_nav)
        OptionRow(R.string.view_nav_bottom, R.string.view_nav_bottom_note, options.nav == NavStyle.BOTTOM_BAR) {
          set(options.copy(nav = NavStyle.BOTTOM_BAR))
        }
        OptionRow(R.string.view_nav_tabs, R.string.view_nav_tabs_note, options.nav == NavStyle.TABS) {
          set(options.copy(nav = NavStyle.TABS))
        }
        OptionGroupTitle(R.string.view_music_menu)
        OptionRow(R.string.view_music_menu_tap, R.string.view_music_menu_tap_note, options.musicMenu == MusicMenu.ON_TAP) {
          set(options.copy(musicMenu = MusicMenu.ON_TAP))
        }
        OptionRow(R.string.view_music_menu_second, R.string.view_music_menu_second_note, options.musicMenu == MusicMenu.ON_SECOND_TAP) {
          set(options.copy(musicMenu = MusicMenu.ON_SECOND_TAP))
        }
        OptionGroupTitle(R.string.view_labels)
        OptionRow(R.string.view_labels_selected, R.string.view_labels_selected_note, options.navLabels == NavLabels.SELECTED) {
          set(options.copy(navLabels = NavLabels.SELECTED))
        }
        OptionRow(R.string.view_labels_always, R.string.view_labels_always_note, options.navLabels == NavLabels.ALWAYS) {
          set(options.copy(navLabels = NavLabels.ALWAYS))
        }
        OptionRow(R.string.view_labels_none, R.string.view_labels_none_note, options.navLabels == NavLabels.NONE) {
          set(options.copy(navLabels = NavLabels.NONE))
        }
        OptionGroupTitle(R.string.view_density)
        OptionRow(R.string.view_comfortable, R.string.view_comfortable_note, options.density == ListDensity.COMFORTABLE) {
          set(options.copy(density = ListDensity.COMFORTABLE))
        }
        OptionRow(R.string.view_compact, R.string.view_compact_note, options.density == ListDensity.COMPACT) {
          set(options.copy(density = ListDensity.COMPACT))
        }
        OptionGroupTitle(R.string.view_albums)
        OptionRow(R.string.view_grid, R.string.view_grid_note, options.albums == AlbumView.GRID) {
          set(options.copy(albums = AlbumView.GRID))
        }
        OptionRow(R.string.view_list, R.string.view_list_note, options.albums == AlbumView.LIST) {
          set(options.copy(albums = AlbumView.LIST))
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
  )
}
