package io.github.df_ra.solalira.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {
  private fun song(
    id: Long,
    title: String,
    artist: String? = "Artist",
    album: String? = "Album",
    albumId: Long = 1,
    track: Int = 0,
    folder: String = "Music/Test",
  ) = Song(id, title, artist, album, albumId, 1_000, track, folder)

  @Test
  fun albums_orderSongsByTrackNotByTitle() {
    val albums =
      groupAlbums(listOf(song(1, "Zeta", track = 1001), song(2, "Alpha", track = 1002)))
    assertEquals(listOf("Zeta", "Alpha"), albums.single().songs.map { it.title })
  }

  @Test
  fun albums_withSeveralArtists_areMarkedAsVarious() {
    val compilation = groupAlbums(listOf(song(1, "A", artist = "One"), song(2, "B", artist = "Two"))).single()
    assertTrue(compilation.isVariousArtists)
    assertNull(compilation.subtitle)

    val regular = groupAlbums(listOf(song(1, "A"), song(2, "B"))).single()
    assertFalse(regular.isVariousArtists)
    assertEquals("Artist", regular.subtitle)
  }

  @Test
  fun albums_withSameNameInDifferentFolders_stayApart() {
    val albums =
      groupAlbums(
        listOf(
          song(1, "A", album = "Greatest Hits", albumId = 1, folder = "Music/One"),
          song(2, "B", album = "Greatest Hits", albumId = 2, folder = "Music/Two"),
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
    val folders = groupFolders(listOf(song(1, "A", folder = "Music/Test/Jazz"), song(2, "B", folder = "")))
    assertEquals(listOf("Jazz", null), folders.map { it.title })
    assertEquals("Music/Test", folders.first().subtitle)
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
        Song(1, "Farther East", "Ras Amerlock", "One", 1, 323_387),
        Song(2, "farther east", "Ras Amerlock", "Two", 2, 323_918),
        Song(3, "Farther East", "Another artist", "Three", 3, 323_387),
        Song(4, "Farther East", "Ras Amerlock", "Live", 4, 500_000),
      )
    assertEquals(listOf(1L, 2L), findDuplicates(songs).map { it.id })
  }

  @Test
  fun applyMetadata_overridesFields_andSeparatesHidden() {
    val songs = listOf(song(1, "A").copy(fileName = "a.mp3"), song(2, "B").copy(fileName = "b.mp3"))
    val data =
      MetadataData(
        mapOf(
          "Music/Test/a.mp3" to mapOf(MetaField.TITLE to "New", MetaField.GENRE to "Jazz"),
          "Music/Test/b.mp3" to mapOf(MetaField.HIDDEN to "1"),
        )
      )
    val applied = applyMetadata(songs, data)
    assertEquals("New", applied.visible.single().title)
    assertEquals("Jazz", applied.visible.single().genre)
    assertEquals("Artist", applied.visible.single().artist)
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
        song(2, "Another", artist = "Sebastián Jordán"),
        song(3, "Third", album = "Canción del mar"),
        song(4, "Unrelated", artist = null, album = null),
      )
    assertEquals(listOf(1L), searchSongs(songs, "RECORCH").map { it.id })
    assertEquals(listOf(2L), searchSongs(songs, "jordan").map { it.id })
    assertEquals(listOf(3L), searchSongs(songs, "cancion").map { it.id })
    assertEquals(songs, searchSongs(songs, "   "))
    assertTrue(searchSongs(songs, "nonexistent").isEmpty())
  }

  @Test
  fun library_findsSongsByPath() {
    val first = song(1, "One")
    val second = song(2, "Two", folder = "Music/Other")
    val library = Library.from(listOf(first, second))

    assertEquals(first, library.songsByPath[first.path])
    assertEquals(second, library.songsByPath[second.path])
  }

  @Test
  fun library_listsOnlyTheGenresThatHaveAName() {
    val library =
      Library.from(listOf(song(1, "One").copy(genre = "Jazz"), song(2, "Two").copy(genre = "Rock"), song(3, "Three")))

    assertEquals(listOf("Jazz", "Rock"), library.genreNames)
  }

  @Test
  fun everyGroupBuilder_putsTheKindOfItsGroup() {
    val one = song(1, "One").copy(genre = "Rock")
    val library = Library.from(listOf(one), hidden = listOf(song(2, "Two", folder = "Music/Other")))
    val data = PlaylistData(favorites = listOf(one.path), playlists = listOf(Playlist(3, "Trip", listOf(one.path))))

    assertEquals(GroupKind.ALBUM, library.albums.single().kind)
    assertEquals(GroupKind.ARTIST, library.artists.single().kind)
    assertEquals(GroupKind.GENRE, library.genres.single().kind)
    assertEquals(GroupKind.FOLDER, library.folders.single().kind)
    assertEquals(GroupKind.PLAYLIST, playlistGroup(library, data.playlists.single()).kind)
    assertEquals(GroupKind.FAVORITES, favoritesGroup(library, data.favorites).kind)
    assertEquals(GroupKind.HIDDEN, resolveGroup(HIDDEN_KEY, library)?.kind)
    assertEquals(GroupKind.DUPLICATES, resolveGroup(DUPLICATES_KEY, library)?.kind)
  }

  @Test
  fun resolveGroup_givesEachKindBackWithItsKey() {
    val library = Library.from(listOf(song(1, "One").copy(genre = "Rock")))
    val keys = listOf(library.albums, library.artists, library.genres, library.folders).map { it.single().key }

    assertEquals(
      listOf(GroupKind.ALBUM, GroupKind.ARTIST, GroupKind.GENRE, GroupKind.FOLDER),
      keys.map { resolveGroup(it, library)?.kind },
    )
  }

  @Test
  fun resolveGroup_findsNothingForTheFavoritesKey() {
    assertNull(resolveGroup(FAVORITES_KEY, Library.from(listOf(song(1, "One")))))
  }

  @Test
  fun group_usesItsFirstSongForItsCover() {
    val group = SongGroup(key = "a", kind = GroupKind.ALBUM, title = "A", songs = listOf(song(1, "One"), song(2, "Two")))

    assertEquals(1L, group.coverSong?.id)
    assertNull(SongGroup(key = "b", kind = GroupKind.ALBUM, title = "B", songs = emptyList()).coverSong)
  }

  @Test
  fun library_doesNotFindHiddenSongsByPath() {
    val shown = song(1, "One")
    val hidden = song(2, "Two", folder = "Music/Other")
    val library = Library.from(listOf(shown), hidden = listOf(hidden))

    assertNull(library.songsByPath[hidden.path])
    assertEquals(shown, library.songsByPath[shown.path])
  }

  @Test
  fun group_knowsIfAnySongHasAChosenCover() {
    val plain = SongGroup(key = "a", kind = GroupKind.ALBUM, title = "A", songs = listOf(song(1, "One")))
    val covered = SongGroup(key = "b", kind = GroupKind.ALBUM, title = "B", songs = listOf(song(1, "One"), song(2, "Two").copy(customCover = "c.jpg")))

    assertFalse(plain.hasCustomCover)
    assertTrue(covered.hasCustomCover)
  }

  @Test
  fun group_sharesAGenreOnlyIfAllSongsHaveTheSame() {
    fun group(vararg genres: String?) =
      SongGroup(key = "a", kind = GroupKind.GENRE, title = "A", songs = genres.mapIndexed { index, genre -> song(index + 1L, "S$index").copy(genre = genre) })

    assertEquals("Jazz", group("Jazz", "Jazz").sharedGenre)
    assertNull(group("Jazz", "Rock").sharedGenre)
    assertNull(group("Jazz", null).sharedGenre)
    assertNull(group(null, null).sharedGenre)
  }

  @Test
  fun playlistData_tellsIfAPathIsAFavorite() {
    val data = PlaylistData(favorites = listOf("Music/a.mp3", "Music/b.mp3"))

    assertTrue("Music/a.mp3" in data.favoritePaths)
    assertFalse("Music/c.mp3" in data.favoritePaths)
  }
}
