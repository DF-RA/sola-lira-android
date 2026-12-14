package io.github.dfra.reproductor.playback

import android.app.PendingIntent
import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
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
import io.github.dfra.reproductor.MainActivity

/**
 * Servicio que mantiene la reproducción con la app en segundo plano. Media3 se encarga de la
 * notificación, la pantalla de bloqueo y los botones de auriculares a través de la sesión.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService(), PlaybackExtras.Host {
  private var mediaSession: MediaSession? = null
  private lateinit var queueStore: QueueStore
  private lateinit var equalizerEngine: EqualizerEngine
  private val handler = Handler(Looper.getMainLooper())
  private val sleepTimerEnd = Runnable {
    mediaSession?.player?.pause()
    PlaybackExtras.publishSleepTimer(null)
  }
  /** Guarda la cola cuando cambia su contenido, la pista, los modos o se pausa. */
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

  override fun onCreate() {
    super.onCreate()
    queueStore = QueueStore(this)
    val player =
      ExoPlayer.Builder(this)
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build(),
          /* handleAudioFocus= */ true,
        )
        // Pausa al desconectar los auriculares.
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()

    restoreQueue(player)
    player.addListener(queueSaver)

    // El ecualizador del sistema se une a la sesión de audio del reproductor.
    equalizerEngine = EqualizerEngine(this)
    player.audioSessionId = Util.generateAudioSessionIdV21(this)
    equalizerEngine.attach(player.audioSessionId)
    PlaybackExtras.host = this
    val openApp =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    mediaSession =
      MediaSession.Builder(this, player)
        .setSessionActivity(openApp)
        // La notificación y la pantalla de bloqueo muestran la carátula elegida, si la hay.
        .setBitmapLoader(CoverBitmapLoader(CacheBitmapLoader(DataSourceBitmapLoader(this))))
        .setCallback(SessionCallback())
        .build()
  }

  /** Deja la última cola lista y en pausa, en la pista y el punto donde quedó. */
  private fun restoreQueue(player: Player) {
    val saved = queueStore.load() ?: return
    player.setMediaItems(saved.entries.map { it.toMediaItem() }, saved.index, saved.positionMs)
    player.shuffleModeEnabled = saved.isShuffleOn
    player.repeatMode = saved.repeatMode.toPlayerRepeatMode()
    player.prepare()
  }

  private fun saveQueue() {
    val player = mediaSession?.player ?: return
    // Una cola vacía no pisa la guardada: así sobrevive a un arranque en que nada sonó.
    player.snapshotQueue()?.let(queueStore::save)
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
    mediaSession

  /** Deslizar la app para cerrarla pausa la música y detiene el servicio: cerrar es cerrar. */
  override fun onTaskRemoved(rootIntent: Intent?) {
    mediaSession?.player?.pause()
    saveQueue()
    stopSelf()
  }

  override fun setEqualizerEnabled(isEnabled: Boolean) = equalizerEngine.setEnabled(isEnabled)

  override fun setBandLevel(band: Int, level: Int) = equalizerEngine.setBandLevel(band, level)

  override fun useEqualizerPreset(index: Int) = equalizerEngine.usePreset(index)

  /** Pausa la música a los [minutes] minutos; vuelve a empezar la cuenta si ya había un temporizador. */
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
      player.release()
      release()
    }
    mediaSession = null
    super.onDestroy()
  }

  /** Reconstruye la dirección de cada pista a partir de su id, que es el id de MediaStore. */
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

internal fun songUri(songId: Long): Uri =
  ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId)
