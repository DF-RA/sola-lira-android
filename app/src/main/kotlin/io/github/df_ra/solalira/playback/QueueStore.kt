package io.github.df_ra.solalira.playback

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.songUri
import org.json.JSONArray
import org.json.JSONObject

// Lazy: that way reading and writing the queue does not depend on Android classes and can be tested on the PC.
private val albumArtBase: Uri by lazy { Uri.parse("content://media/external/audio/albumart") }

/** The minimum of a track needed to rebuild the queue without reading the library. */
data class QueueEntry(
  val id: Long,
  val title: String,
  val artist: String?,
  val album: String?,
  val albumId: Long,
  /** Path of the cover chosen by the user for its album; null if it uses the one in the file. */
  val coverPath: String? = null,
)

/** The queue as it was left: which tracks, which one was playing, where it was and in which modes. */
data class SavedQueue(
  val entries: List<QueueEntry>,
  val index: Int,
  val positionMs: Long,
  val isShuffleOn: Boolean,
  val repeatMode: RepeatMode,
)

/** [coversDir] is the folder where the app stores the chosen covers. */
internal fun Song.toMediaItem(coversDir: java.io.File): MediaItem =
  QueueEntry(id, title, artist, album, albumId, customCover?.let { java.io.File(coversDir, it).path }).toMediaItem()

internal fun QueueEntry.toMediaItem(): MediaItem =
  MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(songUri(id))
    .setMediaMetadata(
      MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        // With a chosen cover, the image address changes: that way the player notices the change and
        // redraws the notification. (Extras alone do not count as a change.)
        .setArtworkUri(
          if (coverPath != null) Uri.fromFile(java.io.File(coverPath))
          else ContentUris.withAppendedId(albumArtBase, albumId)
        )
        // The album id travels in the extras so the queue can be saved from the service.
        .setExtras(
          android.os.Bundle().apply {
            putLong(EXTRA_ALBUM_ID, albumId)
            if (coverPath != null) putString(EXTRA_COVER_PATH, coverPath)
          }
        )
        .build()
    )
    .build()

private const val EXTRA_ALBUM_ID = "albumId"

/** Extra with the path of the chosen cover; the service reads it to draw the notification. */
internal const val EXTRA_COVER_PATH = "coverPath"

internal fun MediaItem.toQueueEntry(): QueueEntry? {
  val id = mediaId.toLongOrNull() ?: return null
  return QueueEntry(
    id = id,
    title = mediaMetadata.title?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString(),
    album = mediaMetadata.albumTitle?.toString(),
    albumId = mediaMetadata.extras?.getLong(EXTRA_ALBUM_ID) ?: 0,
    coverPath = mediaMetadata.extras?.getString(EXTRA_COVER_PATH),
  )
}

/** The player's current queue, or null if it is empty. */
internal fun Player.snapshotQueue(): SavedQueue? {
  val entries = (0 until mediaItemCount).mapNotNull { getMediaItemAt(it).toQueueEntry() }
  if (entries.isEmpty() || entries.size != mediaItemCount) return null
  return SavedQueue(
    entries = entries,
    index = currentMediaItemIndex.coerceIn(0, entries.lastIndex),
    positionMs = currentPosition.coerceAtLeast(0),
    isShuffleOn = shuffleModeEnabled,
    repeatMode = repeatMode.toRepeatMode(),
  )
}

internal fun SavedQueue.toJson(): String =
  JSONObject()
    .put("index", index)
    .put("positionMs", positionMs)
    .put("shuffle", isShuffleOn)
    .put("repeat", repeatMode.name)
    .put(
      "entries",
      JSONArray().apply {
        entries.forEach { e ->
          put(
            JSONObject()
              .put("id", e.id)
              .put("title", e.title)
              .put("artist", e.artist ?: JSONObject.NULL)
              .put("album", e.album ?: JSONObject.NULL)
              .put("albumId", e.albumId)
              .put("coverPath", e.coverPath ?: JSONObject.NULL)
          )
        }
      },
    )
    .toString()

/** Reads a saved queue; null if the text is unusable or the queue is empty. */
internal fun savedQueueFromJson(text: String): SavedQueue? =
  runCatching {
      val root = JSONObject(text)
      val array = root.getJSONArray("entries")
      val entries =
        List(array.length()) { i ->
          val o = array.getJSONObject(i)
          QueueEntry(
            id = o.getLong("id"),
            title = o.optString("title"),
            artist = if (o.isNull("artist")) null else o.getString("artist"),
            album = if (o.isNull("album")) null else o.getString("album"),
            albumId = o.optLong("albumId"),
            coverPath = if (o.isNull("coverPath")) null else o.getString("coverPath"),
          )
        }
      if (entries.isEmpty()) return null
      SavedQueue(
        entries = entries,
        index = root.optInt("index").coerceIn(0, entries.lastIndex),
        positionMs = root.optLong("positionMs").coerceAtLeast(0),
        isShuffleOn = root.optBoolean("shuffle"),
        repeatMode = RepeatMode.entries.firstOrNull { it.name == root.optString("repeat") } ?: RepeatMode.OFF,
      )
    }
    .getOrNull()

/** Saves the last queue in the app preferences to resume it when the app is reopened. */
class QueueStore(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences("queue", Context.MODE_PRIVATE)

  fun save(queue: SavedQueue?) {
    prefs.edit().apply { if (queue == null) remove(KEY) else putString(KEY, queue.toJson()) }.apply()
  }

  fun load(): SavedQueue? = prefs.getString(KEY, null)?.let(::savedQueueFromJson)

  private companion object {
    const val KEY = "last"
  }
}
