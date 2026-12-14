package io.github.dfra.reproductor.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.dfra.reproductor.data.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RepeatMode {
  OFF,
  ALL,
  ONE;

  /** El modo que sigue al pulsar el botón: apagado, toda la cola, una canción. */
  fun next(): RepeatMode = entries[(ordinal + 1) % entries.size]
}

/** Lo que la interfaz necesita saber de la reproducción. */
data class PlaybackState(
  val currentSongId: Long? = null,
  val title: String = "",
  val artist: String? = null,
  val album: String? = null,
  /** Duración de la pista actual; 0 mientras no se conoce. */
  val durationMs: Long = 0,
  val isPlaying: Boolean = false,
  val hasNext: Boolean = false,
  val hasPrevious: Boolean = false,
  val isShuffleOn: Boolean = false,
  val repeatMode: RepeatMode = RepeatMode.OFF,
)

interface PlaybackController {
  val state: StateFlow<PlaybackState>

  /** Reemplaza la cola por [songs] y empieza a sonar desde [startIndex]. */
  fun playSongs(songs: List<Song>, startIndex: Int)

  fun togglePlayPause()

  fun next()

  fun previous()

  fun seekTo(positionMs: Long)

  fun toggleShuffle()

  fun cycleRepeat()

  /** Posición dentro de la pista actual. Cambia sin avisar: quien la muestra la consulta. */
  fun currentPositionMs(): Long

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

  override fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs.coerceAtLeast(0)) }

  override fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }

  override fun cycleRepeat() = withController {
    it.repeatMode = it.repeatMode.toRepeatMode().next().toPlayerRepeatMode()
  }

  override fun currentPositionMs(): Long = controller?.currentPosition?.coerceAtLeast(0) ?: 0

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

internal fun Int.toRepeatMode(): RepeatMode =
  when (this) {
    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
    else -> RepeatMode.OFF
  }

internal fun RepeatMode.toPlayerRepeatMode(): Int =
  when (this) {
    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
  }

private fun Player.toPlaybackState(): PlaybackState {
  val item = currentMediaItem
  return PlaybackState(
    currentSongId = item?.mediaId?.toLongOrNull(),
    title = item?.mediaMetadata?.title?.toString().orEmpty(),
    artist = item?.mediaMetadata?.artist?.toString(),
    album = item?.mediaMetadata?.albumTitle?.toString(),
    durationMs = duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0,
    isPlaying = isPlaying,
    hasNext = hasNextMediaItem(),
    hasPrevious = hasPreviousMediaItem(),
    isShuffleOn = shuffleModeEnabled,
    repeatMode = repeatMode.toRepeatMode(),
  )
}
