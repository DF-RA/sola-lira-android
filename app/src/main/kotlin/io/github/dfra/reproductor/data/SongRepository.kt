package io.github.dfra.reproductor.data

import android.content.ContentResolver
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface SongRepository {
  suspend fun loadSongs(): List<Song>
}

/** Lee la música del índice del sistema (MediaStore). Requiere el permiso de lectura de audio. */
class MediaStoreSongRepository(private val contentResolver: ContentResolver) : SongRepository {

  override suspend fun loadSongs(): List<Song> =
    withContext(Dispatchers.IO) {
      val collection =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
          MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
      val projection =
        arrayOf(
          MediaStore.Audio.Media._ID,
          MediaStore.Audio.Media.TITLE,
          MediaStore.Audio.Media.ARTIST,
          MediaStore.Audio.Media.ALBUM,
          MediaStore.Audio.Media.ALBUM_ID,
          MediaStore.Audio.Media.DURATION,
        )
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
          songs.ensureCapacity(cursor.count)
          while (cursor.moveToNext()) {
            songs +=
              Song(
                id = cursor.getLong(idCol),
                title = cursor.getString(titleCol).orEmpty(),
                artist = cursor.getString(artistCol).knownOrNull(),
                album = cursor.getString(albumCol).knownOrNull(),
                albumId = cursor.getLong(albumIdCol),
                durationMs = cursor.getLong(durationCol),
              )
          }
        }
      songs
    }

  /** MediaStore usa el texto `<unknown>` cuando el archivo no trae la etiqueta. */
  private fun String?.knownOrNull(): String? =
    this?.takeUnless { it.isBlank() || it == MediaStore.UNKNOWN_STRING }
}
