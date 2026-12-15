package io.github.df_ra.solalira.ui.main

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.data.CoverOwner
import io.github.df_ra.solalira.data.GroupKind
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.ListDensity
import io.github.df_ra.solalira.data.formatDuration

/** What each song row needs to know about the context it is shown in. */
internal class SongRows(
  val currentSongId: Long?,
  val favorites: Set<String>,
  /** Kind of the open group, if the rows belong to one; it changes the menu options. */
  val kind: GroupKind?,
  /** Id of the open playlist, if the rows belong to one. */
  val playlistId: Long?,
  val density: ListDensity,
  val actions: ScreenActions,
  val onDialog: (LibraryDialog) -> Unit,
)

@Composable
internal fun SongList(songs: List<Song>, rows: SongRows) {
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
  val isRegularList = rows.kind != GroupKind.HIDDEN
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
            Thumbnail(song.id, CoverOwner.Album(song.albumId), seed = song.album ?: song.title, actions = actions, customCover = song.customCover)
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
  val playlistId = rows.playlistId
  if (rows.kind == GroupKind.HIDDEN) {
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
  if (rows.kind == GroupKind.DUPLICATES && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    MenuItem(R.string.delete_file) { close(); actions.onDeleteFile(song) }
  }
}
