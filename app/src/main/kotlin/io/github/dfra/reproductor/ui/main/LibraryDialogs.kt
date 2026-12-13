package io.github.dfra.reproductor.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.dfra.reproductor.R
import io.github.dfra.reproductor.data.Playlist
import io.github.dfra.reproductor.data.PlaylistData
import io.github.dfra.reproductor.data.Song

/** Los diálogos de la biblioteca; solo uno abierto a la vez. */
internal sealed interface LibraryDialog {
  data class AddToPlaylist(val song: Song) : LibraryDialog

  /** [firstSong] entra en la lista recién creada. */
  data class NewPlaylist(val firstSong: Song?) : LibraryDialog

  data class Rename(val playlist: Playlist) : LibraryDialog

  data class Delete(val playlist: Playlist) : LibraryDialog
}

@Composable
internal fun LibraryDialogHost(
  dialog: LibraryDialog,
  playlists: PlaylistData,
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
              Text(
                text = playlist.name,
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable {
                      actions.onAddToPlaylist(playlist.id, dialog.song)
                      dismiss()
                    }
                    .padding(vertical = 12.dp),
              )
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
        initialName = "",
        confirmLabel = stringResource(R.string.create),
        onConfirm = { actions.onCreatePlaylist(it, dialog.firstSong) },
        onDismiss = dismiss,
      )
    is LibraryDialog.Rename ->
      NameDialog(
        title = stringResource(R.string.rename_playlist),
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
  }
}

@Composable
private fun NameDialog(
  title: String,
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
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        singleLine = true,
        label = { Text(stringResource(R.string.playlist_name)) },
      )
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
