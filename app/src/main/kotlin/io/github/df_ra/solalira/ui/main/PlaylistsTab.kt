package io.github.df_ra.solalira.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.df_ra.solalira.R

@Composable
internal fun PlaylistsTab(
  playlistSongs: List<PlaylistWithSongs>,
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
    items(playlistSongs, key = { it.playlist.id }) { (playlist, group) ->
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
    if (playlistSongs.isEmpty()) {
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
