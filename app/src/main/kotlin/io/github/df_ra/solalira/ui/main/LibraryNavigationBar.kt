package io.github.df_ra.solalira.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.data.NavLabels
import io.github.df_ra.solalira.data.MusicMenu

@Composable
internal fun LibraryTabItem(tab: LibraryTab, current: LibraryTab, actions: ScreenActions) {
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
internal fun LibraryNavigationBar(browsing: Browsing, labels: NavLabels, musicMenu: MusicMenu, actions: ScreenActions) {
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
