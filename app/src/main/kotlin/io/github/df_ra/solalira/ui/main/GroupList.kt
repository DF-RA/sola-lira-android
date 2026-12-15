package io.github.df_ra.solalira.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.data.CoverOwner
import io.github.df_ra.solalira.data.GroupKind
import io.github.df_ra.solalira.data.SongGroup

internal fun emptyMessage(kind: GroupKind): Int =
  when (kind) {
    GroupKind.FAVORITES -> R.string.empty_favorites
    GroupKind.HIDDEN -> R.string.empty_hidden
    GroupKind.DUPLICATES -> R.string.empty_duplicates
    // Albums, artists, genres and folders exist because they have songs; only a playlist can be empty.
    GroupKind.ALBUM,
    GroupKind.ARTIST,
    GroupKind.GENRE,
    GroupKind.FOLDER,
    GroupKind.PLAYLIST -> R.string.empty_playlist
  }

/** Name of a group, with the text that matches its type when it has none of its own. */
@Composable
internal fun groupTitle(group: SongGroup): String =
  group.title
    ?: stringResource(
      when (group.kind) {
        GroupKind.FAVORITES -> R.string.favorites
        GroupKind.HIDDEN -> R.string.hidden_files
        GroupKind.DUPLICATES -> R.string.duplicates
        GroupKind.ALBUM -> R.string.unknown_album
        GroupKind.ARTIST -> R.string.unknown_artist
        GroupKind.GENRE -> R.string.unknown_genre
        // A playlist always has a name, so this branch is only for the folders.
        GroupKind.FOLDER,
        GroupKind.PLAYLIST -> R.string.unknown_folder
      }
    )

@Composable
internal fun GroupRow(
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
internal fun GroupList(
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
          group.kind == GroupKind.ALBUM -> group.subtitle ?: stringResource(R.string.unknown_artist)
          else -> group.subtitle
        }
      val first = group.coverSong
      GroupRow(
        title = groupTitle(group),
        detail = detail,
        songCount = group.songs.size,
        onClick = { actions.onGroupClick(group.key) },
        leading =
          when {
            showArt && first != null ->
              ({ Thumbnail(first.id, CoverOwner.Album(first.albumId), seed = first.album ?: first.title, actions = actions, customCover = first.customCover) })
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
internal fun GroupGrid(groups: List<SongGroup>, actions: ScreenActions, onDialog: (LibraryDialog) -> Unit) {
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
      val first = group.coverSong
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
            actions = actions,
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
