package io.github.dfra.reproductor.data

import java.text.Normalizer

/** Un conjunto de canciones que se muestra junto: un álbum, un artista o una carpeta. */
data class SongGroup(
  val key: String,
  /** Nombre a mostrar; null cuando el archivo no trae la etiqueta. */
  val title: String?,
  /** Dato secundario: el artista de un álbum o la ruta de una carpeta. */
  val subtitle: String? = null,
  /** Álbum con más de un artista (un recopilatorio). */
  val isVariousArtists: Boolean = false,
  val songs: List<Song>,
)

/** La música del teléfono ya clasificada. Se calcula una vez al cargar. */
data class Library(
  val songs: List<Song>,
  val albums: List<SongGroup>,
  val artists: List<SongGroup>,
  val folders: List<SongGroup>,
  val genres: List<SongGroup> = emptyList(),
  /** Canciones que el usuario ocultó; no aparecen en nada de lo anterior. */
  val hidden: List<Song> = emptyList(),
  /** Canciones repetidas, con cada grupo de copias junto. */
  val duplicates: List<Song> = emptyList(),
) {
  companion object {
    val EMPTY = Library(emptyList(), emptyList(), emptyList(), emptyList())

    fun from(songs: List<Song>, hidden: List<Song> = emptyList()): Library =
      Library(
        songs = songs,
        albums = groupAlbums(songs),
        artists = groupArtists(songs),
        folders = groupFolders(songs),
        genres = groupGenres(songs),
        hidden = hidden,
        duplicates = findDuplicates(songs),
      )
  }
}

private val byTrack = compareBy<Song>({ it.track }, { it.title.fold() })

private val byGroupTitle = compareBy<SongGroup>({ it.title == null }, { it.title?.fold() })

/**
 * Agrupa por el id de álbum del sistema y además une los grupos con el mismo nombre que comparten
 * carpeta: el índice a veces parte un mismo álbum en dos cuando sus archivos traen etiquetas
 * distintas. Dos álbumes con el mismo nombre en carpetas distintas siguen separados.
 */
internal fun groupAlbums(songs: List<Song>): List<SongGroup> {
  val merged = LinkedHashMap<String, MutableList<Song>>()
  val keyByTitleAndFolder = HashMap<String, String>()
  for ((albumId, tracks) in songs.groupBy { it.albumId }) {
    val title = tracks.first().album?.fold()
    val places = if (title == null) emptyList() else tracks.map { "$title|${it.folder}" }.distinct()
    val key = places.firstNotNullOfOrNull { keyByTitleAndFolder[it] } ?: "album:$albumId"
    merged.getOrPut(key) { mutableListOf() } += tracks
    places.forEach { keyByTitleAndFolder.putIfAbsent(it, key) }
  }
  return merged
    .map { (key, tracks) ->
      val artists = tracks.map { it.artist }.distinct()
      SongGroup(
        key = key,
        title = tracks.first().album,
        subtitle = artists.singleOrNull(),
        isVariousArtists = artists.size > 1,
        songs = tracks.sortedWith(byTrack),
      )
    }
    .sortedWith(byGroupTitle)
}

internal fun groupArtists(songs: List<Song>): List<SongGroup> =
  songs
    .groupBy { it.artist?.fold() }
    .map { (foldedName, tracks) ->
      SongGroup(
        key = "artist:${foldedName.orEmpty()}",
        title = tracks.first().artist,
        songs = tracks.sortedWith(compareBy<Song> { it.album?.fold() }.then(byTrack)),
      )
    }
    .sortedWith(byGroupTitle)

internal fun groupFolders(songs: List<Song>): List<SongGroup> =
  songs
    .groupBy { it.folder }
    .map { (folder, tracks) ->
      SongGroup(
        key = "folder:$folder",
        title = folder.substringAfterLast('/').ifEmpty { null },
        subtitle = folder.substringBeforeLast('/', "").ifEmpty { null },
        songs = tracks.sortedBy { it.title.fold() },
      )
    }
    .sortedWith(byGroupTitle)

internal fun groupGenres(songs: List<Song>): List<SongGroup> =
  songs
    .groupBy { it.genre?.fold() }
    .map { (foldedName, tracks) ->
      SongGroup(
        key = "genre:${foldedName.orEmpty()}",
        title = tracks.first().genre,
        songs = tracks.sortedWith(compareBy<Song>({ it.artist?.fold() }, { it.album?.fold() }).then(byTrack)),
      )
    }
    .sortedWith(byGroupTitle)

/**
 * Copias de una misma canción: mismo título y artista y casi la misma duración (dos segundos de
 * margen, porque dos codificaciones del mismo tema no duran exactamente igual).
 */
internal fun findDuplicates(songs: List<Song>): List<Song> =
  songs
    .groupBy { Triple(it.title.fold(), it.artist?.fold(), it.durationMs / 2000) }
    .values
    .filter { it.size > 1 }
    .sortedBy { it.first().title.fold() }
    .flatten()

/** Canciones cuyo título, artista o álbum contiene [query], sin distinguir mayúsculas ni tildes. */
fun searchSongs(songs: List<Song>, query: String): List<Song> {
  val wanted = query.fold()
  if (wanted.isEmpty()) return songs
  return songs.filter { song ->
    song.title.fold().contains(wanted) ||
      song.artist?.fold()?.contains(wanted) == true ||
      song.album?.fold()?.contains(wanted) == true
  }
}

private val combiningMarks = Regex("\\p{Mn}+")

/** Minúsculas y sin tildes, para comparar y ordenar texto escrito de distintas formas. */
internal fun String.fold(): String =
  Normalizer.normalize(trim(), Normalizer.Form.NFD).replace(combiningMarks, "").lowercase()
