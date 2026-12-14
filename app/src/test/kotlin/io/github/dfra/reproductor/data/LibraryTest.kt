package io.github.dfra.reproductor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {
  private fun song(
    id: Long,
    title: String,
    artist: String? = "Artista",
    album: String? = "Álbum",
    albumId: Long = 1,
    track: Int = 0,
    folder: String = "Music/Prueba",
  ) = Song(id, title, artist, album, albumId, 1_000, track, folder)

  @Test
  fun albums_orderSongsByTrackNotByTitle() {
    val albums =
      groupAlbums(listOf(song(1, "Zeta", track = 1001), song(2, "Alfa", track = 1002)))
    assertEquals(listOf("Zeta", "Alfa"), albums.single().songs.map { it.title })
  }

  @Test
  fun albums_withSeveralArtists_areMarkedAsVarious() {
    val compilation = groupAlbums(listOf(song(1, "A", artist = "Uno"), song(2, "B", artist = "Dos"))).single()
    assertTrue(compilation.isVariousArtists)
    assertNull(compilation.subtitle)

    val regular = groupAlbums(listOf(song(1, "A"), song(2, "B"))).single()
    assertFalse(regular.isVariousArtists)
    assertEquals("Artista", regular.subtitle)
  }

  @Test
  fun albums_withSameNameInDifferentFolders_stayApart() {
    val albums =
      groupAlbums(
        listOf(
          song(1, "A", album = "Grandes éxitos", albumId = 1, folder = "Music/Uno"),
          song(2, "B", album = "Grandes éxitos", albumId = 2, folder = "Music/Dos"),
        )
      )
    assertEquals(2, albums.size)
  }

  @Test
  fun albums_splitByTheSystemButInTheSameFolder_areMerged() {
    val albums =
      groupAlbums(
        listOf(
          song(1, "A", album = "Sketches", albumId = 1, track = 2),
          song(2, "B", album = "Sketches", albumId = 2, track = 1),
          song(3, "C", album = "sketches", albumId = 1, track = 3),
        )
      )
    assertEquals(listOf("B", "A", "C"), albums.single().songs.map { it.title })
  }

  @Test
  fun albums_withoutName_areNotMergedWithEachOther() {
    val albums = groupAlbums(listOf(song(1, "A", album = null, albumId = 1), song(2, "B", album = null, albumId = 2)))
    assertEquals(2, albums.size)
  }

  @Test
  fun artists_mergeNamesThatDifferOnlyInCaseOrAccents() {
    val artists = groupArtists(listOf(song(1, "A", artist = "Sebastián"), song(2, "B", artist = "sebastian")))
    assertEquals(2, artists.single().songs.size)
  }

  @Test
  fun groups_withoutName_goLast() {
    val artists = groupArtists(listOf(song(1, "A", artist = null), song(2, "B", artist = "Zeta")))
    assertEquals(listOf("Zeta", null), artists.map { it.title })
  }

  @Test
  fun folders_useLastSegmentAsTitleAndParentAsSubtitle() {
    val folders = groupFolders(listOf(song(1, "A", folder = "Music/Prueba/Jazz"), song(2, "B", folder = "")))
    assertEquals(listOf("Jazz", null), folders.map { it.title })
    assertEquals("Music/Prueba", folders.first().subtitle)
  }

  @Test
  fun genres_mergeCaseAndAccents_andUnknownGoesLast() {
    val songs =
      listOf(
        song(1, "A").copy(genre = "Rock"),
        song(2, "B").copy(genre = "rock"),
        song(3, "C").copy(genre = null),
        song(4, "D").copy(genre = "Jazz"),
      )
    val genres = groupGenres(songs)
    assertEquals(listOf("Jazz", "Rock", null), genres.map { it.title })
    assertEquals(2, genres[1].songs.size)
  }

  @Test
  fun duplicates_areSameTitleAndArtistWithAlmostTheSameLength() {
    val songs =
      listOf(
        Song(1, "Farther East", "Ras Amerlock", "Uno", 1, 323_387),
        Song(2, "farther east", "Ras Amerlock", "Dos", 2, 323_918),
        Song(3, "Farther East", "Otro artista", "Tres", 3, 323_387),
        Song(4, "Farther East", "Ras Amerlock", "En vivo", 4, 500_000),
      )
    assertEquals(listOf(1L, 2L), findDuplicates(songs).map { it.id })
  }

  @Test
  fun applyMetadata_overridesFields_andSeparatesHidden() {
    val songs = listOf(song(1, "A").copy(fileName = "a.mp3"), song(2, "B").copy(fileName = "b.mp3"))
    val data =
      MetadataData(
        mapOf(
          "Music/Prueba/a.mp3" to mapOf(MetaField.TITLE to "Nuevo", MetaField.GENRE to "Jazz"),
          "Music/Prueba/b.mp3" to mapOf(MetaField.HIDDEN to "1"),
        )
      )
    val applied = applyMetadata(songs, data)
    assertEquals("Nuevo", applied.visible.single().title)
    assertEquals("Jazz", applied.visible.single().genre)
    assertEquals("Artista", applied.visible.single().artist)
    assertEquals(listOf(2L), applied.hidden.map { it.id })
  }

  @Test
  fun overrideFor_keepsOnlyRealChanges() {
    assertNull(overrideFor("  ", "Rock"))
    assertNull(overrideFor(" Rock ", "Rock"))
    assertEquals("Jazz", overrideFor(" Jazz ", "Rock"))
    assertEquals("Jazz", overrideFor("Jazz", null))
  }

  @Test
  fun search_ignoresCaseAndAccents_andLooksAtArtistAndAlbum() {
    val songs =
      listOf(
        song(1, "Recórcholis"),
        song(2, "Otra", artist = "Sebastián Jordán"),
        song(3, "Tercera", album = "Canción del mar"),
        song(4, "Nada que ver", artist = null, album = null),
      )
    assertEquals(listOf(1L), searchSongs(songs, "RECORCH").map { it.id })
    assertEquals(listOf(2L), searchSongs(songs, "jordan").map { it.id })
    assertEquals(listOf(3L), searchSongs(songs, "cancion").map { it.id })
    assertEquals(songs, searchSongs(songs, "   "))
    assertTrue(searchSongs(songs, "inexistente").isEmpty())
  }
}
