package io.github.dfra.reproductor.data

/** Campos que la app puede guardar por canción, encima de lo que trae el archivo. */
object MetaField {
  const val TITLE = "title"
  const val ARTIST = "artist"
  const val ALBUM = "album"
  const val GENRE = "genre"

  /** Nombre del archivo de la carátula elegida por el usuario (ver CoverStore). */
  const val COVER = "cover"

  /** "1" cuando la canción está oculta de la biblioteca. */
  const val HIDDEN = "hidden"
}

/** Lo guardado por la app para cada canción: ruta del archivo → campo → valor. */
data class MetadataData(val byPath: Map<String, Map<String, String>> = emptyMap()) {
  fun isHidden(path: String): Boolean = byPath[path]?.get(MetaField.HIDDEN) == "1"
}

/**
 * Registro general de datos por canción. Nunca toca los archivos de música: lo que se edita vive
 * solo en la app. Admite campos nuevos sin cambiar la tabla.
 */
interface MetadataRepository {
  suspend fun loadMetadata(): MetadataData

  /** Guarda [value] en [field] para cada ruta; null borra lo guardado y vuelve al dato del archivo. */
  suspend fun setField(paths: Collection<String>, field: String, value: String?)
}

/** Canciones visibles con lo editado ya aplicado, y aparte las ocultas. */
data class AppliedMetadata(val visible: List<Song>, val hidden: List<Song>)

fun applyMetadata(songs: List<Song>, data: MetadataData): AppliedMetadata {
  val visible = ArrayList<Song>(songs.size)
  val hidden = ArrayList<Song>()
  for (song in songs) {
    val saved = data.byPath[song.path]
    val shown =
      if (saved == null) {
        song
      } else {
        song.copy(
          title = saved[MetaField.TITLE] ?: song.title,
          artist = saved[MetaField.ARTIST] ?: song.artist,
          album = saved[MetaField.ALBUM] ?: song.album,
          genre = saved[MetaField.GENRE] ?: song.genre,
          customCover = saved[MetaField.COVER],
        )
      }
    if (saved?.get(MetaField.HIDDEN) == "1") hidden += shown else visible += shown
  }
  return AppliedMetadata(visible, hidden)
}

/**
 * Qué guardar cuando el usuario escribe [typed] en un campo cuyo valor en el archivo es [fromFile]:
 * nada (null) si lo dejó vacío o igual al archivo, y el texto limpio en otro caso.
 */
fun overrideFor(typed: String, fromFile: String?): String? {
  val clean = typed.trim()
  return if (clean.isEmpty() || clean == fromFile) null else clean
}
