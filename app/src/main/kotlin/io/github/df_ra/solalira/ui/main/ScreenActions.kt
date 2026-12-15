package io.github.df_ra.solalira.ui.main

import android.graphics.Bitmap
import io.github.df_ra.solalira.data.AppPalette
import io.github.df_ra.solalira.data.ArtworkRequest
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.ViewOptions
import io.github.df_ra.solalira.playback.QueueEntry

/** Everything the screens can ask for. The default values do nothing (previews and tests). */
internal class ScreenActions(
  // Navigation
  val onGroupClick: (String) -> Unit = {},
  val onTabSelected: (LibraryTab) -> Unit = {},
  val onQueryChange: (String) -> Unit = {},
  val onBack: () -> Unit = {},
  val onOpenNowPlaying: () -> Unit = {},
  val onOpenOverlay: (Overlay) -> Unit = {},
  val onGoToAlbum: (Song) -> Unit = {},
  val onGoToArtist: (Song) -> Unit = {},
  // Playback
  val onSongClick: (Song, List<Song>) -> Unit = { _, _ -> },
  val onShuffleAll: (List<Song>) -> Unit = {},
  val onPlayNext: (Song) -> Unit = {},
  val onPlayPause: () -> Unit = {},
  val onNext: () -> Unit = {},
  val onPrevious: () -> Unit = {},
  val onSeek: (Long) -> Unit = {},
  val onToggleShuffle: () -> Unit = {},
  val onCycleRepeat: () -> Unit = {},
  val onPlaybackSpeed: (Float) -> Unit = {},
  /** Position within the current track, read on the spot. */
  val positionMs: () -> Long = { 0 },
  // Queue
  val queueSnapshot: () -> List<QueueEntry> = { emptyList() },
  val onPlayQueueItem: (Int) -> Unit = {},
  val onRemoveFromQueue: (Int) -> Unit = {},
  val onMoveInQueue: (Int, Int) -> Unit = { _, _ -> },
  // Equalizer and timer
  val onEqualizerEnabled: (Boolean) -> Unit = {},
  val onBandLevel: (Int, Int) -> Unit = { _, _ -> },
  val onEqualizerPreset: (Int) -> Unit = {},
  val onStartSleepTimer: (Int) -> Unit = {},
  val onCancelSleepTimer: () -> Unit = {},
  // Favorites and playlists
  val onToggleFavorite: (Song) -> Unit = {},
  val onToggleFavoriteOfCurrent: () -> Unit = {},
  val onCreatePlaylist: (String, Song?) -> Unit = { _, _ -> },
  val onRenamePlaylist: (Long, String) -> Unit = { _, _ -> },
  val onDeletePlaylist: (Long) -> Unit = {},
  val onAddToPlaylist: (Long, Song) -> Unit = { _, _ -> },
  val onRemoveFromPlaylist: (Long, Song) -> Unit = { _, _ -> },
  val onMoveInPlaylist: (Long, Song, Int) -> Unit = { _, _, _ -> },
  // Data stored per song
  val onSetGenre: (List<Song>, String) -> Unit = { _, _ -> },
  val onEditTags: (Song, TagEdit) -> Unit = { _, _ -> },
  val onHide: (List<Song>) -> Unit = {},
  /** Opens the photo picker to choose the cover of the album with that key. */
  val onPickCover: (String) -> Unit = {},
  val onRemoveCover: (List<Song>) -> Unit = {},
  val onUnhide: (Song) -> Unit = {},
  // Files
  val onShare: (Song) -> Unit = {},
  /** Asks the system to delete the file; Android shows its own confirmation. */
  val onDeleteFile: (Song) -> Unit = {},
  val onRescan: () -> Unit = {},
  // Covers
  /** The cover if it is already in memory. */
  val cachedArtwork: (ArtworkRequest) -> Bitmap? = { null },
  /** The cover, read if needed; null if there is none. */
  val loadArtwork: suspend (ArtworkRequest) -> Bitmap? = { null },
  // Settings
  val onSetPalette: (AppPalette) -> Unit = {},
  val onSetView: ((ViewOptions) -> ViewOptions) -> Unit = {},
  // Outside the app
  val onOpenPrivacyPolicy: () -> Unit = {},
)
