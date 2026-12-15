package io.github.df_ra.solalira.playback

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.df_ra.solalira.MainActivity
import io.github.df_ra.solalira.data.songUri

/**
 * Service that keeps playback going with the app in the background. Media3 takes care of the
 * notification, the lock screen and the headset buttons through the session.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService(), PlaybackExtras.Host {
  private var mediaSession: MediaSession? = null
  private lateinit var queueStore: QueueStore
  private lateinit var speedStore: PlaybackSpeedStore
  private lateinit var equalizerEngine: EqualizerEngine
  private val handler = Handler(Looper.getMainLooper())
  private val sleepTimerEnd = Runnable {
    mediaSession?.player?.pause()
    PlaybackExtras.publishSleepTimer(null)
  }
  /** Saves the queue when its content, the track or the modes change, or when it is paused. */
  private val queueSaver =
    object : Player.Listener {
      override fun onEvents(player: Player, events: Player.Events) {
        val isWorthSaving =
          events.containsAny(
            Player.EVENT_TIMELINE_CHANGED,
            Player.EVENT_MEDIA_ITEM_TRANSITION,
            Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
            Player.EVENT_REPEAT_MODE_CHANGED,
            Player.EVENT_IS_PLAYING_CHANGED,
          )
        if (isWorthSaving) saveQueue()
      }
    }

  /** Saves the speed whoever changes it: the app or another controller of the session. */
  private val speedSaver =
    object : Player.Listener {
      override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        speedStore.save(playbackParameters.speed)
      }
    }

  override fun onCreate() {
    super.onCreate()
    queueStore = QueueStore(this)
    speedStore = PlaybackSpeedStore(this)
    val player =
      ExoPlayer.Builder(this)
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build(),
          /* handleAudioFocus= */ true,
        )
        // Pauses when the headphones are unplugged.
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()

    restoreQueue(player)
    player.addListener(queueSaver)
    // Changes only the speed: the pitch stays at 1, so the music keeps its natural tone.
    player.setPlaybackSpeed(speedStore.load())
    player.addListener(speedSaver)

    // The system equalizer is attached to the player's audio session.
    equalizerEngine = EqualizerEngine(this)
    player.audioSessionId = Util.generateAudioSessionIdV21(this)
    equalizerEngine.attach(player.audioSessionId)
    PlaybackExtras.host = this
    mediaSession =
      MediaSession.Builder(this, player)
        .setSessionActivity(openAppIntent(this))
        // The notification and the lock screen show the chosen cover, if there is one.
        .setBitmapLoader(CoverBitmapLoader(CacheBitmapLoader(DataSourceBitmapLoader(this))))
        .setCallback(SessionCallback())
        .build()
  }

  /** Leaves the last queue ready and paused, at the track and position where it stopped. */
  private fun restoreQueue(player: Player) {
    val saved = queueStore.load() ?: return
    player.setMediaItems(saved.entries.map { it.toMediaItem() }, saved.index, saved.positionMs)
    player.shuffleModeEnabled = saved.isShuffleOn
    player.repeatMode = saved.repeatMode.toPlayerRepeatMode()
    player.prepare()
  }

  private fun saveQueue() {
    val player = mediaSession?.player ?: return
    // An empty queue does not overwrite the saved one: that way it survives a start where nothing played.
    player.snapshotQueue()?.let(queueStore::save)
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
    mediaSession

  /** Swiping the app away pauses the music and stops the service: closing means closing. */
  override fun onTaskRemoved(rootIntent: Intent?) {
    mediaSession?.player?.pause()
    saveQueue()
    stopSelf()
  }

  override fun setEqualizerEnabled(isEnabled: Boolean) = equalizerEngine.setEnabled(isEnabled)

  override fun setBandLevel(band: Int, level: Int) = equalizerEngine.setBandLevel(band, level)

  override fun useEqualizerPreset(index: Int) = equalizerEngine.usePreset(index)

  /** Pauses the music after [minutes] minutes; restarts the countdown if there was already a timer. */
  override fun startSleepTimer(minutes: Int) {
    handler.removeCallbacks(sleepTimerEnd)
    val delayMs = minutes.coerceAtLeast(1) * 60_000L
    handler.postDelayed(sleepTimerEnd, delayMs)
    PlaybackExtras.publishSleepTimer(System.currentTimeMillis() + delayMs)
  }

  override fun cancelSleepTimer() {
    handler.removeCallbacks(sleepTimerEnd)
    PlaybackExtras.publishSleepTimer(null)
  }

  override fun onDestroy() {
    cancelSleepTimer()
    PlaybackExtras.host = null
    equalizerEngine.release()
    PlaybackExtras.publish(null)
    saveQueue()
    mediaSession?.run {
      player.removeListener(queueSaver)
      player.removeListener(speedSaver)
      player.release()
      release()
    }
    mediaSession = null
    super.onDestroy()
  }

  /** Rebuilds the address of each track from its id, which is the MediaStore id. */
  private class SessionCallback : MediaSession.Callback {
    override fun onAddMediaItems(
      mediaSession: MediaSession,
      controller: MediaSession.ControllerInfo,
      mediaItems: MutableList<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> =
      Futures.immediateFuture(
        mediaItems.mapTo(ArrayList(mediaItems.size)) { item ->
          val id = item.mediaId.toLongOrNull()
          if (id == null) item else item.buildUpon().setUri(songUri(id)).build()
        }
      )
  }
}

/**
 * Opens the app as the launcher does when the icon is tapped: the system takes the open app back to
 * the front as it was, and starts it only if it is closed. As `MainActivity` is `singleTop`, a
 * second copy can only appear if another screen, such as the photo picker, is on top of it.
 */
internal fun openAppIntent(context: Context): PendingIntent =
  PendingIntent.getActivity(
    context,
    0,
    Intent(Intent.ACTION_MAIN)
      .addCategory(Intent.CATEGORY_LAUNCHER)
      .setComponent(ComponentName(context, MainActivity::class.java))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
  )
