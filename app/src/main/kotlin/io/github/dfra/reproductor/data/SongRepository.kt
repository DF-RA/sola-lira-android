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
      val hasRelativePath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
      // El índice entrega el género como columna desde Android 11.
      val hasGenre = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
      val collection =
        if (hasRelativePath) {
          MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
          MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
      // Desde Android 10 el índice da la carpeta; antes solo la ruta completa del archivo.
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

  /** MediaStore usa el texto `<unknown>` cuando el archivo no trae la etiqueta. */
  private fun String?.knownOrNull(): String? =
    this?.takeUnless { it.isBlank() || it == MediaStore.UNKNOWN_STRING }
}
