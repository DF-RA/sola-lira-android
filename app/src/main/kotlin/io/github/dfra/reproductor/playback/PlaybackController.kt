package io.github.dfra.reproductor.playback

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.dfra.reproductor.data.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Lo que la interfaz necesita saber de la reproducción. */
data class PlaybackState(
  val currentSongId: Long? = null,
  val title: String = "",
  val artist: String? = null,
  val isPlaying: Boolean = false,
  val hasNext: Boolean = false,
  val hasPrevious: Boolean = false,
)

interface PlaybackController {
  val state: StateFlow<PlaybackState>

  /** Reemplaza la cola por [songs] y empieza a sonar desde [startIndex]. */
  fun playSongs(songs: List<Song>, startIndex: Int)

  fun togglePlayPause()

  fun next()

  fun previous()

  fun release()
}

/** Controla el [PlaybackService] a través de su sesión multimedia. */
class Media3PlaybackController(context: Context) : PlaybackController {
  private val _state = MutableStateFlow(PlaybackState())
  override val state: StateFlow<PlaybackState> = _state.asStateFlow()

  private val controllerFuture: ListenableFuture<MediaController>
  private var controller: MediaController? = null
  private var pending: ((MediaController) -> Unit)? = null

  private val listener =
    object : Player.Listener {
      override fun onEvents(player: Player, events: Player.Events) {
        _state.value = player.toPlaybackState()
      }
    }

  init {
    val appContext = context.applicationContext
    val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
    controllerFuture = MediaController.Builder(appContext, token).buildAsync()
    controllerFuture.addListener(
      {
        val connected = runCatching { controllerFuture.get() }.getOrNull() ?: return@addListener
        controller = connected
        connected.addListener(listener)
        _state.value = connected.toPlaybackState()
        pending?.invoke(connected)
        pending = null
      },
      ContextCompat.getMainExecutor(appContext),
    )
  }

  override fun playSongs(songs: List<Song>, startIndex: Int) {
    if (songs.isEmpty()) return
    val items = songs.map { it.toMediaItem() }
    withController {
      it.setMediaItems(items, startIndex.coerceIn(0, items.lastIndex), 0L)
      it.prepare()
      it.play()
    }
  }

  override fun togglePlayPause() = withController {
    if (it.isPlaying) {
      it.pause()
    } else {
      if (it.playbackState == Player.STATE_IDLE) it.prepare()
      if (it.playbackState == Player.STATE_ENDED) it.seekToDefaultPosition()
      it.play()
    }
  }

  override fun next() = withController { it.seekToNextMediaItem() }

  override fun previous() = withController { it.seekToPrevious() }

  override fun release() {
    pending = null
    controller?.removeListener(listener)
    controller = null
    MediaController.releaseFuture(controllerFuture)
  }

  /** Ejecuta la acción ya, o al conectar si la sesión aún no está lista. */
  private fun withController(action: (MediaController) -> Unit) {
    val current = controller
    if (current != null) action(current) else pending = action
  }
}

private fun Player.toPlaybackState(): PlaybackState {
  val item = currentMediaItem
  return PlaybackState(
    currentSongId = item?.mediaId?.toLongOrNull(),
    title = item?.mediaMetadata?.title?.toString().orEmpty(),
    artist = item?.mediaMetadata?.artist?.toString(),
    isPlaying = isPlaying,
    hasNext = hasNextMediaItem(),
    hasPrevious = hasPreviousMediaItem(),
  )
}

private val albumArtBase: Uri = Uri.parse("content://media/external/audio/albumart")

private fun Song.toMediaItem(): MediaItem =
  MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(songUri(id))
    .setMediaMetadata(
      MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setArtworkUri(ContentUris.withAppendedId(albumArtBase, albumId))
        .build()
    )
    .build()
