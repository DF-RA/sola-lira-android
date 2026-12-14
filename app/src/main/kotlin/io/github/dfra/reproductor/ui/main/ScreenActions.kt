package io.github.dfra.reproductor.ui.main

import io.github.dfra.reproductor.data.Song
import io.github.dfra.reproductor.playback.QueueEntry

/** Todo lo que las pantallas pueden pedir. Los valores por defecto no hacen nada (vistas previas y pruebas). */
internal class ScreenActions(
  // Navegación
  val onGroupClick: (String) -> Unit = {},
  val onTabSelected: (LibraryTab) -> Unit = {},
  val onQueryChange: (String) -> Unit = {},
  val onBack: () -> Unit = {},
  val onOpenNowPlaying: () -> Unit = {},
  val onOpenOverlay: (Overlay) -> Unit = {},
  val onGoToAlbum: (Song) -> Unit = {},
  val onGoToArtist: (Song) -> Unit = {},
  // Reproducción
  val onSongClick: (Song, List<Song>) -> Unit = { _, _ -> },
  val onShuffleAll: (List<Song>) -> Unit = {},
  val onPlayNext: (Song) -> Unit = {},
  val onPlayPause: () -> Unit = {},
  val onNext: () -> Unit = {},
  val onPrevious: () -> Unit = {},
  val onSeek: (Long) -> Unit = {},
  val onToggleShuffle: () -> Unit = {},
  val onCycleRepeat: () -> Unit = {},
  /** Posición dentro de la pista actual, leída en el momento. */
  val positionMs: () -> Long = { 0 },
  // Cola
  val queueSnapshot: () -> List<QueueEntry> = { emptyList() },
  val onPlayQueueItem: (Int) -> Unit = {},
  val onRemoveFromQueue: (Int) -> Unit = {},
  val onMoveInQueue: (Int, Int) -> Unit = { _, _ -> },
  // Ecualizador y temporizador
  val onEqualizerEnabled: (Boolean) -> Unit = {},
  val onBandLevel: (Int, Int) -> Unit = { _, _ -> },
  val onEqualizerPreset: (Int) -> Unit = {},
  val onStartSleepTimer: (Int) -> Unit = {},
  val onCancelSleepTimer: () -> Unit = {},
  // Favoritas y listas
  val onToggleFavorite: (Song) -> Unit = {},
  val onToggleFavoriteOfCurrent: () -> Unit = {},
  val onCreatePlaylist: (String, Song?) -> Unit = { _, _ -> },
  val onRenamePlaylist: (Long, String) -> Unit = { _, _ -> },
  val onDeletePlaylist: (Long) -> Unit = {},
  val onAddToPlaylist: (Long, Song) -> Unit = { _, _ -> },
  val onRemoveFromPlaylist: (Long, Song) -> Unit = { _, _ -> },
  val onMoveInPlaylist: (Long, Song, Int) -> Unit = { _, _, _ -> },
  // Datos guardados por canción
  val onSetGenre: (List<Song>, String) -> Unit = { _, _ -> },
  val onEditTags: (Song, TagEdit) -> Unit = { _, _ -> },
  val onHide: (List<Song>) -> Unit = {},
  /** Abre el selector de fotos para elegir la carátula de esas canciones (un álbum). */
  val onPickCover: (List<Song>) -> Unit = {},
  val onRemoveCover: (List<Song>) -> Unit = {},
  val onUnhide: (Song) -> Unit = {},
  // Archivos
  val onShare: (Song) -> Unit = {},
  /** Pide al sistema borrar el archivo; Android muestra su propia confirmación. */
  val onDeleteFile: (Song) -> Unit = {},
  val onRescan: () -> Unit = {},
)
