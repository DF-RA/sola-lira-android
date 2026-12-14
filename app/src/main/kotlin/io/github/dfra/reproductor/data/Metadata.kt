package io.github.dfra.reproductor.data

/** Fields the app can store per song, on top of what the file carries. */
object MetaField {
  const val TITLE = "title"
  const val ARTIST = "artist"
  const val ALBUM = "album"
  const val GENRE = "genre"

  /** File name of the cover chosen by the user (see CoverStore). */
  const val COVER = "cover"

  /** "1" when the song is hidden from the library. */
  const val HIDDEN = "hidden"
}

/** What the app stores for each song: file path → field → value. */
data class MetadataData(val byPath: Map<String, Map<String, String>> = emptyMap()) {
  fun isHidden(path: String): Boolean = byPath[path]?.get(MetaField.HIDDEN) == "1"
}

/**
 * General store of per-song data. It never touches the music files: whatever is edited lives
 * only in the app. Accepts new fields without changing the table.
 */
interface MetadataRepository {
  suspend fun loadMetadata(): MetadataData

  /** Stores [value] in [field] for each path; null deletes what was stored and falls back to the file's value. */
  suspend fun setField(paths: Collection<String>, field: String, value: String?)
}

/** Visible songs with the edits already applied, and the hidden ones apart. */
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
 * What to store when the user types [typed] in a field whose value in the file is [fromFile]:
 * nothing (null) if left empty or equal to the file, and the trimmed text otherwise.
 */
fun overrideFor(typed: String, fromFile: String?): String? {
  val clean = typed.trim()
  return if (clean.isEmpty() || clean == fromFile) null else clean
}
