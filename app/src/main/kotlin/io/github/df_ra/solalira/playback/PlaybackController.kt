package io.github.df_ra.solalira.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.coversDir
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RepeatMode {
  OFF,
  ALL,
  ONE;

  /** The mode that follows when the button is pressed: off, whole queue, one song. */
  fun next(): RepeatMode = entries[(ordinal + 1) % entries.size]
}

/** What the UI needs to know about playback. */
data class PlaybackState(
  val currentSongId: Long? = null,
  val title: String = "",
  val artist: String? = null,
  val album: String? = null,
  /** Duration of the current track; 0 while unknown. */
  val durationMs: Long = 0,
  val isPlaying: Boolean = false,
  val hasNext: Boolean = false,
  val hasPrevious: Boolean = false,
  val isShuffleOn: Boolean = false,
  val repeatMode: RepeatMode = RepeatMode.OFF,
  /** Speed the player is really using; 1 is normal. */
  val speed: Float = DEFAULT_PLAYBACK_SPEED,
  /** Position of the current track within the queue, and the queue size. */
  val currentIndex: Int = 0,
  val queueSize: Int = 0,
  /** Changes every time the queue content or order changes, to know when to reread it. */
  val queueVersion: Int = 0,
)

interface PlaybackController {
  val state: StateFlow<PlaybackState>

  /** Replaces the queue with [songs] and starts playing from [startIndex]; [shuffle] turns shuffle on. */
  fun playSongs(songs: List<Song>, startIndex: Int, shuffle: Boolean = false)

  /** Inserts [song] in the queue right after the current track, without interrupting playback. */
  fun playNext(song: Song) = Unit

  /**
   * Updates in the queue the data of [songs] that changed (for example their cover), without
   * interrupting playback.
   */
  fun refreshQueue(songs: List<Song>) = Unit

  /** The queue as it is right now. */
  fun queueSnapshot(): List<QueueEntry> = emptyList()

  fun playQueueItem(index: Int) = Unit

  fun removeFromQueue(index: Int) = Unit

  fun moveInQueue(from: Int, to: Int) = Unit

  val equalizer: StateFlow<EqualizerState?>
    get() = PlaybackExtras.equalizer

  fun setEqualizerEnabled(isEnabled: Boolean) = Unit

  fun setBandLevel(band: Int, level: Int) = Unit

  fun useEqualizerPreset(index: Int) = Unit

  val sleepTimerEndsAt: StateFlow<Long?>
    get() = PlaybackExtras.sleepTimerEndsAt

  fun startSleepTimer(minutes: Int) = Unit

  fun cancelSleepTimer() = Unit

  fun togglePlayPause()

  fun next()

  fun previous()

  fun seekTo(positionMs: Long)

  fun toggleShuffle()

  fun cycleRepeat()

  /** Changes the speed of the whole queue without altering the pitch. */
  fun setSpeed(speed: Float) = Unit

  /** Position within the current track. It changes without notice: whoever shows it polls it. */
  fun currentPositionMs(): Long

  fun release()
}

/** Controls the [PlaybackService] through its media session. */
class Media3PlaybackController(context: Context) : PlaybackController {
  private val _state = MutableStateFlow(PlaybackState())
  override val state: StateFlow<PlaybackState> = _state.asStateFlow()

  private val controllerFuture: ListenableFuture<MediaController>
  private var controller: MediaController? = null
  private var pending: ((MediaController) -> Unit)? = null
  private var queueVersion = 0
  private val coversDir = coversDir(context)

  private val listener =
    object : Player.Listener {
      override fun onEvents(player: Player, events: Player.Events) {
        if (events.contains(Player.EVENT_TIMELINE_CHANGED)) queueVersion++
        _state.value = player.toPlaybackState(queueVersion)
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
        _state.value = connected.toPlaybackState(queueVersion)
        pending?.invoke(connected)
        pending = null
      },
      ContextCompat.getMainExecutor(appContext),
    )
  }

  override fun playSongs(songs: List<Song>, startIndex: Int, shuffle: Boolean) {
    if (songs.isEmpty()) return
    val items = songs.map { it.toMediaItem(coversDir) }
    withController {
      if (shuffle) it.shuffleModeEnabled = true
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

  override fun setSpeed(speed: Float) = withController { it.setPlaybackSpeed(speed) }

  override fun currentPositionMs(): Long = controller?.currentPosition?.coerceAtLeast(0) ?: 0

  override fun playNext(song: Song) = withController {
    if (it.mediaItemCount == 0) {
      it.setMediaItems(listOf(song.toMediaItem(coversDir)), 0, 0L)
      it.prepare()
      it.play()
    } else {
      // If it is already in the queue it is moved instead of duplicated.
      val mediaId = song.id.toString()
      val existing = (0 until it.mediaItemCount).firstOrNull { i -> it.getMediaItemAt(i).mediaId == mediaId }
      val current = it.currentMediaItemIndex
      when {
        existing == null -> it.addMediaItem(current + 1, song.toMediaItem(coversDir))
        existing == current -> Unit
        // When a track before the current one is taken out, the current one moves back one place.
        existing < current -> it.moveMediaItem(existing, current)
        else -> it.moveMediaItem(existing, current + 1)
      }
    }
  }

  override fun refreshQueue(songs: List<Song>) = withController {
    val byId = songs.associateBy { song -> song.id.toString() }
    for (index in 0 until it.mediaItemCount) {
      val queued = it.getMediaItemAt(index)
      val fresh = byId[queued.mediaId]?.toMediaItem(coversDir) ?: continue
      // The track is only touched if something that is shown really changed.
      if (fresh.toQueueEntry() != queued.toQueueEntry()) it.replaceMediaItem(index, fresh)
    }
  }

  override fun queueSnapshot(): List<QueueEntry> {
    val current = controller ?: return emptyList()
    return (0 until current.mediaItemCount).mapNotNull { current.getMediaItemAt(it).toQueueEntry() }
  }

  override fun playQueueItem(index: Int) = withController {
    if (index in 0 until it.mediaItemCount) {
      it.seekTo(index, 0L)
      it.play()
    }
  }

  override fun removeFromQueue(index: Int) = withController {
    if (index in 0 until it.mediaItemCount) it.removeMediaItem(index)
  }

  override fun moveInQueue(from: Int, to: Int) = withController {
    val last = it.mediaItemCount - 1
    if (from in 0..last) it.moveMediaItem(from, to.coerceIn(0, last))
  }

  override fun setEqualizerEnabled(isEnabled: Boolean) {
    PlaybackExtras.setEqualizerEnabled(isEnabled)
  }

  override fun setBandLevel(band: Int, level: Int) {
    PlaybackExtras.setBandLevel(band, level)
  }

  override fun useEqualizerPreset(index: Int) {
    PlaybackExtras.useEqualizerPreset(index)
  }

  override fun startSleepTimer(minutes: Int) {
    PlaybackExtras.startSleepTimer(minutes)
  }

  override fun cancelSleepTimer() {
    PlaybackExtras.cancelSleepTimer()
  }

  override fun release() {
    pending = null
    controller?.removeListener(listener)
    controller = null
    MediaController.releaseFuture(controllerFuture)
  }

  /** Runs the action now, or on connection if the session is not ready yet. */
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

private fun Player.toPlaybackState(queueVersion: Int): PlaybackState {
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
    speed = playbackParameters.speed,
    currentIndex = currentMediaItemIndex,
    queueSize = mediaItemCount,
    queueVersion = queueVersion,
  )
}
