package io.github.dfra.reproductor.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Una lista creada por el usuario. Guarda rutas de archivo, que sobreviven a un reescaneo. */
data class Playlist(val id: Long, val name: String, val paths: List<String>)

data class PlaylistData(
  /** Rutas de las favoritas, de la más reciente a la más antigua. */
  val favorites: List<String> = emptyList(),
  val playlists: List<Playlist> = emptyList(),
)

interface PlaylistRepository {
  suspend fun load(): PlaylistData

  suspend fun setFavorite(path: String, isFavorite: Boolean)

  /** Crea la lista y devuelve su id. */
  suspend fun createPlaylist(name: String): Long

  suspend fun renamePlaylist(id: Long, name: String)

  suspend fun deletePlaylist(id: Long)

  /** Añade al final; no hace nada si la canción ya está en la lista. */
  suspend fun addSong(playlistId: Long, path: String)

  suspend fun removeSong(playlistId: Long, path: String)

  /** Mueve la canción [delta] puestos (negativo sube); se queda en el borde si se pasa. */
  suspend fun moveSong(playlistId: Long, path: String, delta: Int)
}

const val FAVORITES_KEY = "favorites"

const val HIDDEN_KEY = "hidden"

const val DUPLICATES_KEY = "duplicates"

fun playlistKey(id: Long) = "playlist:$id"

/** Id de la lista que nombra [key], o null si la clave es de otra cosa. */
fun playlistIdOf(key: String): Long? = key.removePrefix("playlist:").takeIf { it != key }?.toLongOrNull()

/** Canciones de la biblioteca en el orden de [paths]; las rutas que ya no existen se saltan. */
private fun Library.songsAt(paths: List<String>): List<Song> {
  val byPath = songs.associateBy { it.path }
  return paths.mapNotNull { byPath[it] }
}

fun favoritesGroup(library: Library, data: PlaylistData): SongGroup =
  SongGroup(key = FAVORITES_KEY, title = null, songs = library.songsAt(data.favorites))

fun playlistGroup(library: Library, playlist: Playlist): SongGroup =
  SongGroup(key = playlistKey(playlist.id), title = playlist.name, songs = library.songsAt(playlist.paths))

/** El grupo que nombra [key] con su contenido actual; null si ya no existe. */
fun resolveGroup(key: String, library: Library, data: PlaylistData): SongGroup? =
  when {
    key == FAVORITES_KEY -> favoritesGroup(library, data)
    key.startsWith("playlist:") ->
      data.playlists.firstOrNull { playlistKey(it.id) == key }?.let { playlistGroup(library, it) }
    key.startsWith("album:") -> library.albums.firstOrNull { it.key == key }
    key.startsWith("artist:") -> library.artists.firstOrNull { it.key == key }
    key.startsWith("genre:") -> library.genres.firstOrNull { it.key == key }
    key == HIDDEN_KEY -> SongGroup(key = HIDDEN_KEY, title = null, songs = library.hidden)
    key == DUPLICATES_KEY -> SongGroup(key = DUPLICATES_KEY, title = null, songs = library.duplicates)
    else -> library.folders.firstOrNull { it.key == key }
  }

/** Nueva posición de un elemento al moverlo [delta] puestos dentro de una lista de [size]. */
internal fun movedIndex(index: Int, delta: Int, size: Int): Int = (index + delta).coerceIn(0, size - 1)

/** Listas y favoritas en una base SQLite propia, sin librerías añadidas. */
class SqlitePlaylistRepository(context: Context) : PlaylistRepository, MetadataRepository {
  private val helper =
    object : SQLiteOpenHelper(context.applicationContext, "listas.db", null, 2) {
      override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
      }

      override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE playlist (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
        db.execSQL(
          "CREATE TABLE playlist_song (" +
            "playlist_id INTEGER NOT NULL REFERENCES playlist(id) ON DELETE CASCADE, " +
            "path TEXT NOT NULL, position INTEGER NOT NULL, " +
            "PRIMARY KEY (playlist_id, path))"
        )
        db.execSQL("CREATE TABLE favorite (path TEXT PRIMARY KEY, added_at INTEGER NOT NULL)")
        createMetadata(db)
      }

      override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createMetadata(db)
      }

      /** Una fila por canción y campo: admite campos nuevos sin cambiar la tabla. */
      private fun createMetadata(db: SQLiteDatabase) {
        db.execSQL(
          "CREATE TABLE metadata (path TEXT NOT NULL, field TEXT NOT NULL, value TEXT NOT NULL, " +
            "PRIMARY KEY (path, field))"
        )
      }
    }

  private suspend fun <T> io(block: (SQLiteDatabase) -> T): T =
    withContext(Dispatchers.IO) { block(helper.writableDatabase) }

  private fun SQLiteDatabase.strings(sql: String, vararg args: String): List<String> =
    rawQuery(sql, args).use { c -> List(c.count) { c.moveToNext(); c.getString(0) } }

  private fun SQLiteDatabase.pathsOf(playlistId: Long): List<String> =
    strings("SELECT path FROM playlist_song WHERE playlist_id = ? ORDER BY position", "$playlistId")

  override suspend fun load(): PlaylistData = io { db ->
    val playlists =
      db.rawQuery("SELECT id, name FROM playlist ORDER BY name COLLATE NOCASE", null).use { c ->
        List(c.count) {
          c.moveToNext()
          val id = c.getLong(0)
          Playlist(id, c.getString(1), db.pathsOf(id))
        }
      }
    PlaylistData(
      favorites = db.strings("SELECT path FROM favorite ORDER BY added_at DESC, path"),
      playlists = playlists,
    )
  }

  override suspend fun setFavorite(path: String, isFavorite: Boolean) = io { db ->
    if (isFavorite) {
      val row = ContentValues().apply { put("path", path); put("added_at", System.currentTimeMillis()) }
      db.insertWithOnConflict("favorite", null, row, SQLiteDatabase.CONFLICT_IGNORE)
    } else {
      db.delete("favorite", "path = ?", arrayOf(path))
    }
    Unit
  }

  override suspend fun createPlaylist(name: String): Long = io { db ->
    db.insertOrThrow("playlist", null, ContentValues().apply { put("name", name) })
  }

  override suspend fun renamePlaylist(id: Long, name: String) = io { db ->
    db.update("playlist", ContentValues().apply { put("name", name) }, "id = ?", arrayOf("$id"))
    Unit
  }

  override suspend fun deletePlaylist(id: Long) = io { db ->
    db.delete("playlist", "id = ?", arrayOf("$id"))
    Unit
  }

  override suspend fun addSong(playlistId: Long, path: String) = io { db ->
    val next =
      db.rawQuery("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_song WHERE playlist_id = ?", arrayOf("$playlistId"))
        .use { c -> c.moveToFirst(); c.getInt(0) }
    val row =
      ContentValues().apply {
        put("playlist_id", playlistId)
        put("path", path)
        put("position", next)
      }
    db.insertWithOnConflict("playlist_song", null, row, SQLiteDatabase.CONFLICT_IGNORE)
    Unit
  }

  override suspend fun removeSong(playlistId: Long, path: String) = io { db ->
    db.delete("playlist_song", "playlist_id = ? AND path = ?", arrayOf("$playlistId", path))
    Unit
  }

  override suspend fun moveSong(playlistId: Long, path: String, delta: Int) = io { db ->
    val paths = db.pathsOf(playlistId).toMutableList()
    val from = paths.indexOf(path)
    if (from < 0) return@io
    val to = movedIndex(from, delta, paths.size)
    if (to == from) return@io
    paths.add(to, paths.removeAt(from))
    db.beginTransaction()
    try {
      paths.forEachIndexed { position, p ->
        db.update(
          "playlist_song",
          ContentValues().apply { put("position", position) },
          "playlist_id = ? AND path = ?",
          arrayOf("$playlistId", p),
        )
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  override suspend fun loadMetadata(): MetadataData = io { db ->
    val byPath = HashMap<String, MutableMap<String, String>>()
    db.rawQuery("SELECT path, field, value FROM metadata", null).use { c ->
      while (c.moveToNext()) {
        byPath.getOrPut(c.getString(0)) { HashMap() }[c.getString(1)] = c.getString(2)
      }
    }
    MetadataData(byPath)
  }

  override suspend fun setField(paths: Collection<String>, field: String, value: String?) = io { db ->
    db.beginTransaction()
    try {
      for (path in paths) {
        if (value == null) {
          db.delete("metadata", "path = ? AND field = ?", arrayOf(path, field))
        } else {
          val row =
            ContentValues().apply {
              put("path", path)
              put("field", field)
              put("value", value)
            }
          db.insertWithOnConflict("metadata", null, row, SQLiteDatabase.CONFLICT_REPLACE)
        }
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }
}