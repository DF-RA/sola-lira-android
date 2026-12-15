package io.github.df_ra.solalira.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

interface SongRepository {
  suspend fun loadSongs(): List<Song>

  /** Asks the system to index the music and downloads folders, and returns when it is done. */
  suspend fun rescan()
}

/** The address of a song in the system index; its id is the MediaStore id. */
internal fun songUri(songId: Long): Uri =
  ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId)

/** Reads the music from the system index (MediaStore). Requires the audio read permission. */
class MediaStoreSongRepository(context: Context) : SongRepository {
  private val appContext = context.applicationContext
  private val contentResolver = appContext.contentResolver

  override suspend fun rescan() {
    val folders =
      listOf(Environment.DIRECTORY_MUSIC, Environment.DIRECTORY_DOWNLOADS).map {
        Environment.getExternalStoragePublicDirectory(it).path
      }
    suspendCancellableCoroutine { continuation ->
      // The system reports each folder from one of its own threads.
      val pending = AtomicInteger(folders.size)
      MediaScannerConnection.scanFile(appContext, folders.toTypedArray(), null) { _, _ ->
        if (pending.decrementAndGet() == 0) continuation.resume(Unit)
      }
    }
  }

  override suspend fun loadSongs(): List<Song> =
    withContext(Dispatchers.IO) {
      val hasRelativePath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
      // The index delivers the genre as a column since Android 11.
      val hasGenre = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
      val collection =
        if (hasRelativePath) {
          MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
          MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
      // Since Android 10 the index gives the folder; before that, only the full file path.
      @Suppress("DEPRECATION")
      val pathColumn =
        if (hasRelativePath) MediaStore.Audio.Media.RELATIVE_PATH else MediaStore.Audio.Media.DATA
      val projection =
        arrayOf(
          MediaStore.Audio.Media._ID,
          MediaStore.Audio.Media.TITLE,
          MediaStore.Audio.Media.ARTIST,
          MediaStore.Audio.Media.ALBUM,
          MediaStore.Audio.Media.ALBUM_ID,
          MediaStore.Audio.Media.DURATION,
          MediaStore.Audio.Media.TRACK,
          MediaStore.Audio.Media.DISPLAY_NAME,
          MediaStore.Audio.Media.SIZE,
          MediaStore.Audio.Media.MIME_TYPE,
          pathColumn,
        ) + if (hasGenre) arrayOf(MediaStore.Audio.Media.GENRE) else emptyArray()
      val songs = ArrayList<Song>()
      contentResolver
        .query(
          collection,
          projection,
          "${MediaStore.Audio.Media.IS_MUSIC} != 0",
          null,
          "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )
        ?.use { cursor ->
          val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
          val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
          val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
          val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
          val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
          val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
          val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
          val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
          val pathCol = cursor.getColumnIndexOrThrow(pathColumn)
          val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
          val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
          val genreCol = if (hasGenre) cursor.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1
          songs.ensureCapacity(cursor.count)
          while (cursor.moveToNext()) {
            val path = cursor.getString(pathCol).orEmpty()
            songs +=
              Song(
                id = cursor.getLong(idCol),
                title = cursor.getString(titleCol).orEmpty(),
                artist = cursor.getString(artistCol).knownOrNull(),
                album = cursor.getString(albumCol).knownOrNull(),
                albumId = cursor.getLong(albumIdCol),
                durationMs = cursor.getLong(durationCol),
                track = cursor.getInt(trackCol),
                folder = if (hasRelativePath) path.trimEnd('/') else path.substringBeforeLast('/', ""),
                fileName = cursor.getString(nameCol).orEmpty(),
                genre = if (genreCol >= 0) cursor.getString(genreCol).knownOrNull() else null,
                sizeBytes = cursor.getLong(sizeCol),
                mimeType = cursor.getString(mimeCol),
              )
          }
        }
      songs
    }

  /** MediaStore uses the text `<unknown>` when the file does not carry the tag. */
  private fun String?.knownOrNull(): String? =
    this?.takeUnless { it.isBlank() || it == MediaStore.UNKNOWN_STRING }
}
