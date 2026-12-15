package io.github.df_ra.solalira.data

import java.text.Normalizer

/** What a [SongGroup] groups. The screens decide by this, not by the text of the key. */
enum class GroupKind {
  ALBUM,
  ARTIST,
  GENRE,
  FOLDER,
  PLAYLIST,
  FAVORITES,
  HIDDEN,
  DUPLICATES,
}

/** A set of songs shown together: an album, an artist, a genre, a folder, a playlist or one of the lists the app builds. */
data class SongGroup(
  val key: String,
  val kind: GroupKind,
  /** Name to show; null when the file does not carry the tag. */
  val title: String?,
  /** Secondary detail: the artist of an album or the path of a folder. */
  val subtitle: String? = null,
  /** Album with more than one artist (a compilation). */
  val isVariousArtists: Boolean = false,
  val songs: List<Song>,
) {
  /** The song whose cover stands for the group. */
  val coverSong: Song? = songs.firstOrNull()

  /** True if the user chose a cover for the songs of the group. */
  val hasCustomCover: Boolean = songs.any { it.customCover != null }

  /** The genre all the songs share; null if they differ or have none. */
  val sharedGenre: String? by lazy { songs.map { it.genre }.distinct().singleOrNull() }
}

/** The music on the phone, already classified. Computed once on load. */
data class Library(
  val songs: List<Song>,
  val albums: List<SongGroup>,
  val artists: List<SongGroup>,
  val folders: List<SongGroup>,
  val genres: List<SongGroup> = emptyList(),
  /** Songs the user hid; they appear in none of the above. */
  val hidden: List<Song> = emptyList(),
  /** Duplicate songs, with each group of copies together. */
  val duplicates: List<Song> = emptyList(),
) {
  /** By path; built when first needed, once for each library. */
  val songsByPath: Map<String, Song> by lazy { songs.associateBy { it.path } }

  /** The names of the genres that have one; built when first needed. */
  val genreNames: List<String> by lazy { genres.mapNotNull { it.title } }

  companion object {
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
 * Groups by the system album id and also merges the groups with the same name that share a
 * folder: the index sometimes splits one album in two when its files carry different tags.
 * Two albums with the same name in different folders stay apart.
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
        kind = GroupKind.ALBUM,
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
        kind = GroupKind.ARTIST,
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
        kind = GroupKind.FOLDER,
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
        kind = GroupKind.GENRE,
        title = tracks.first().genre,
        songs = tracks.sortedWith(compareBy<Song>({ it.artist?.fold() }, { it.album?.fold() }).then(byTrack)),
      )
    }
    .sortedWith(byGroupTitle)

/**
 * Copies of the same song: same title and artist and almost the same duration (two seconds of
 * margin, because two encodings of the same track do not last exactly the same).
 */
internal fun findDuplicates(songs: List<Song>): List<Song> =
  songs
    .groupBy { Triple(it.title.fold(), it.artist?.fold(), it.durationMs / 2000) }
    .values
    .filter { it.size > 1 }
    .sortedBy { it.first().title.fold() }
    .flatten()

/** Songs whose title, artist or album contains [query], ignoring case and accents. */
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

/** Lowercase and without accents, to compare and sort text written in different ways. */
internal fun String.fold(): String =
  Normalizer.normalize(trim(), Normalizer.Form.NFD).replace(combiningMarks, "").lowercase()
