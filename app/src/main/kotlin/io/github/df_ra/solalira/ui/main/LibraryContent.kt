package io.github.df_ra.solalira.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.data.Library
import io.github.df_ra.solalira.data.SongGroup
import io.github.df_ra.solalira.data.ViewOptions
import io.github.df_ra.solalira.data.AlbumView
import io.github.df_ra.solalira.data.NavStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryContent(
  library: Library,
  favoriteSongs: SongGroup,
  playlistSongs: List<PlaylistWithSongs>,
  searchResults: SearchResults?,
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

    if (searchResults != null) {
      if (searchResults.songs.isEmpty()) {
        Centered { Text(stringResource(R.string.no_results, searchResults.query)) }
      } else {
        SongList(searchResults.songs, rows)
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
      LibraryTab.PLAYLISTS -> PlaylistsTab(playlistSongs, actions, onDialog)
      LibraryTab.FAVORITES -> {
        if (favoriteSongs.songs.isEmpty()) {
          Centered { Text(stringResource(emptyMessage(favoriteSongs.kind)), textAlign = TextAlign.Center) }
        } else {
          SongList(favoriteSongs.songs, rows)
        }
      }
    }
  }
}
