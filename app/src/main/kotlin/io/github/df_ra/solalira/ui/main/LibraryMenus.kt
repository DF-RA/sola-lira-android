package io.github.df_ra.solalira.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.data.DUPLICATES_KEY
import io.github.df_ra.solalira.data.GroupKind
import io.github.df_ra.solalira.data.HIDDEN_KEY
import io.github.df_ra.solalira.data.Library
import io.github.df_ra.solalira.data.SongGroup
import io.github.df_ra.solalira.playback.DEFAULT_PLAYBACK_SPEED
import io.github.df_ra.solalira.playback.isSameSpeed

@Composable
internal fun MenuItem(label: Int, enabled: Boolean = true, onClick: () -> Unit) {
  DropdownMenuItem(text = { Text(stringResource(label)) }, enabled = enabled, onClick = onClick)
}

/** Top bar menu in the library. */
@Composable
internal fun LibraryMenu(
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
internal fun PrivacyPolicyItem(actions: ScreenActions, close: () -> Unit) {
  MenuItem(R.string.privacy_policy) { close(); actions.onOpenPrivacyPolicy() }
}

/** Actions on all the songs of a group: shuffle, set genre, hide. */
@Composable
internal fun GroupMenu(group: SongGroup, actions: ScreenActions, close: () -> Unit, onDialog: (LibraryDialog) -> Unit) {
  if (group.songs.isEmpty()) return
  MenuItem(R.string.shuffle_group) { close(); actions.onShuffleAll(group.songs) }
  if (group.kind == GroupKind.ALBUM) {
    MenuItem(R.string.pick_cover) { close(); actions.onPickCover(group.key) }
    if (group.hasCustomCover) {
      MenuItem(R.string.remove_cover) { close(); actions.onRemoveCover(group.songs) }
    }
  }
  if (group.kind != GroupKind.HIDDEN) {
    MenuItem(R.string.assign_genre) { close(); onDialog(LibraryDialog.Genre(group)) }
    MenuItem(R.string.hide_group) { close(); actions.onHide(group.songs) }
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
