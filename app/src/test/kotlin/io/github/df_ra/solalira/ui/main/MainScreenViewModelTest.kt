package io.github.df_ra.solalira.ui.main

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.df_ra.solalira.data.ArtworkRepository
import io.github.df_ra.solalira.data.ArtworkRequest
import io.github.df_ra.solalira.data.CoverOwner
import io.github.df_ra.solalira.data.FAVORITES_KEY
import io.github.df_ra.solalira.data.CoverStore
import io.github.df_ra.solalira.data.Library
import io.github.df_ra.solalira.data.MetaField
import io.github.df_ra.solalira.data.MetadataData
import io.github.df_ra.solalira.data.MetadataRepository
import io.github.df_ra.solalira.data.Playlist
import io.github.df_ra.solalira.data.PlaylistData
import io.github.df_ra.solalira.data.PlaylistRepository
import io.github.df_ra.solalira.data.Song
import io.github.df_ra.solalira.data.SongRepository
import io.github.df_ra.solalira.data.favoritesGroup
import io.github.df_ra.solalira.data.formatDuration
import io.github.df_ra.solalira.data.movedIndex
import io.github.df_ra.solalira.data.playlistGroup
import io.github.df_ra.solalira.data.playlistKey
import io.github.df_ra.solalira.data.resolveGroup
import io.github.df_ra.solalira.playback.PLAYBACK_SPEEDS
import io.github.df_ra.solalira.playback.PlaybackController
import io.github.df_ra.solalira.playback.PlaybackState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainScreenViewModelTest {
  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun viewModel(
    songs: FakeSongRepository = FakeSongRepository(),
    playback: FakePlayback = FakePlayback(),
    playlists: FakePlaylists = FakePlaylists(),
    metadata: FakeMetadata = FakeMetadata(),
    covers: FakeCovers = FakeCovers(),
    artwork: FakeArtwork = FakeArtwork(),
    savedState: SavedStateHandle = SavedStateHandle(),
  ) = MainScreenViewModel(songs, playback, playlists, metadata, artwork, savedState, covers)

  @Test
  fun uiState_startsWaitingForPermission() {
    assertEquals(MainScreenUiState.NeedsPermission, viewModel().uiState.value)
  }

  @Test
  fun loadSongs_showsClassifiedLibrary() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    assertEquals(MainScreenUiState.Success(Library.from(SAMPLE)), viewModel.uiState.value)
  }

  @Test
  fun loadSongs_reportsRepositoryFailure() = runTest {
    val viewModel = viewModel(songs = FakeSongRepository(fail = true))
    viewModel.loadSongs()
    assertTrue(viewModel.uiState.value is MainScreenUiState.Error)
  }

  @Test
  fun onSongClick_playsTheShownListFromThatSong() {
    val playback = FakePlayback()
    viewModel(playback = playback).onSongClick(SAMPLE[1], SAMPLE)
    assertEquals(SAMPLE, playback.queue)
    assertEquals(1, playback.startIndex)
  }

  @Test
  fun onSongClick_withSongOutsideTheList_doesNothing() {
    val playback = FakePlayback()
    viewModel(playback = playback).onSongClick(SAMPLE[1], SAMPLE.take(1))
    assertNull(playback.queue)
  }

  @Test
  fun onBack_closesOpenGroupFirst_thenClearsSearch() {
    val viewModel = viewModel()
    viewModel.onQueryChange("something")
    viewModel.onGroupClick(ALBUM_KEY)

    viewModel.onBack()
    assertNull(viewModel.browsing.value.openKey)
    assertEquals("something", viewModel.browsing.value.query)

    viewModel.onBack()
    assertEquals("", viewModel.browsing.value.query)
  }

  @Test
  fun onBack_closesNowPlayingBeforeAnythingElse() {
    val viewModel = viewModel()
    viewModel.onGroupClick(ALBUM_KEY)
    viewModel.onOpenNowPlaying()

    viewModel.onBack()

    assertNull(viewModel.browsing.value.overlay)
    assertEquals(ALBUM_KEY, viewModel.browsing.value.openKey)
  }

  @Test
  fun onTabSelected_closesOpenGroupAndSearch() {
    val viewModel = viewModel()
    viewModel.onQueryChange("something")
    viewModel.onGroupClick(ALBUM_KEY)

    viewModel.onTabSelected(LibraryTab.ARTISTS)

    assertEquals(Browsing(tab = LibraryTab.ARTISTS, musicTab = LibraryTab.ARTISTS), viewModel.browsing.value)
  }

  @Test
  fun musicView_isRememberedWhileVisitingOtherSections() {
    val viewModel = viewModel()
    viewModel.onTabSelected(LibraryTab.ALBUMS)
    viewModel.onTabSelected(LibraryTab.FAVORITES)

    assertEquals(LibraryTab.FAVORITES, viewModel.browsing.value.tab)
    assertEquals(LibraryTab.ALBUMS, viewModel.browsing.value.musicTab)
  }

  @Test
  fun sections_areTheMusicViewsFoldersPlaylistsAndFavorites_andTheAppOpensOnSongs() {
    assertEquals(MUSIC_TABS + listOf(LibraryTab.FOLDERS, LibraryTab.PLAYLISTS, LibraryTab.FAVORITES), LibraryTab.entries)
    assertEquals(LibraryTab.SONGS, viewModel().browsing.value.tab)
    assertEquals(LibraryTab.SONGS, viewModel().browsing.value.musicTab)
  }

  @Test
  fun onPlaybackSpeed_reachesThePlayer_andTheStateShowsWhatThePlayerUses() {
    val playback = FakePlayback()
    val viewModel = viewModel(playback = playback)
    assertEquals(1f, viewModel.playbackState.value.speed)

    viewModel.onPlaybackSpeed(1.25f)

    assertEquals(1.25f, playback.requestedSpeed)
    assertEquals(1.25f, viewModel.playbackState.value.speed)
  }

  @Test
  fun onBack_fromQueue_returnsToNowPlaying() {
    val viewModel = viewModel()
    viewModel.onOpenOverlay(Overlay.QUEUE)
    viewModel.onBack()
    assertEquals(Overlay.NOW_PLAYING, viewModel.browsing.value.overlay)
  }

  private fun MainScreenViewModel.library() = (uiState.value as MainScreenUiState.Success).library

  @Test
  fun onSetGenre_assignsToAllSongs_andEmptyGoesBackToTheFile() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    assertEquals(listOf(null), viewModel.library().genres.map { it.title })

    viewModel.onSetGenre(SAMPLE, "  Jazz ")
    assertEquals(listOf("Jazz"), viewModel.library().genres.map { it.title })
    assertEquals(2, viewModel.library().genres.single().songs.size)

    viewModel.onSetGenre(SAMPLE, "")
    assertEquals(listOf(null), viewModel.library().genres.map { it.title })
  }

  @Test
  fun onEditTags_showsTheEdit_andKeepsNothingWhenEqualToTheFile() = runTest {
    val metadata = FakeMetadata()
    val viewModel = viewModel(metadata = metadata)
    viewModel.loadSongs()

    viewModel.onEditTags(SAMPLE[1], TagEdit(title = "Other", artist = "Someone", album = "", genre = "Rock"))

    val edited = viewModel.library().songs.first { it.id == 2L }
    assertEquals("Someone", edited.artist)
    assertEquals("Rock", edited.genre)
    assertNull(edited.album)
    assertEquals(setOf(MetaField.ARTIST, MetaField.GENRE), metadata.saved["Music/b.mp3"]?.keys)
  }

  /** The photo picker opens for the album [groupKey] and returns [imageUri]. */
  private fun MainScreenViewModel.pickCover(groupKey: String, imageUri: String) {
    onPickCoverFor(groupKey)
    onCoverPicked(imageUri)
  }

  @Test
  fun onCoverPicked_appliesToEverySong_andReplacingOrRemovingDeletesTheOldFile() = runTest {
    val covers = FakeCovers()
    val playback = FakePlayback()
    val viewModel = viewModel(songs = FakeSongRepository(songs = ALBUM), covers = covers, playback = playback)
    viewModel.loadSongs()

    viewModel.pickCover(ALBUM_KEY, PHOTO)
    // The queue is told, so the notification changes its image.
    assertEquals(listOf("cover_1.jpg", "cover_1.jpg"), playback.refreshedWith?.map { it.customCover })
    assertEquals(listOf("cover_1.jpg", "cover_1.jpg"), viewModel.library().songs.map { it.customCover })
    assertEquals(setOf("cover_1.jpg"), covers.files)

    viewModel.pickCover(ALBUM_KEY, OTHER_PHOTO)
    assertEquals(setOf("cover_2.jpg"), covers.files)

    viewModel.onRemoveCover(ALBUM)
    assertTrue(viewModel.library().songs.all { it.customCover == null })
    assertTrue(covers.files.isEmpty())
  }

  @Test
  fun onCoverPicked_withAnUnreadableImage_changesNothing() = runTest {
    val covers = FakeCovers(isReadable = false)
    val viewModel = viewModel(covers = covers)
    viewModel.loadSongs()

    viewModel.pickCover(ALBUM_KEY, "content://photo/broken")

    assertTrue(viewModel.library().songs.all { it.customCover == null })
  }

  @Test
  fun onCoverPicked_afterAndroidRecreatesTheViewModel_stillAppliesThePhoto() = runTest {
    // What the saved state holds is what a new ViewModel starts from.
    val savedState = SavedStateHandle()
    val metadata = FakeMetadata()
    val first = viewModel(metadata = metadata, savedState = savedState)
    first.loadSongs()
    first.onPickCoverFor(ALBUM_KEY)

    val second = viewModel(metadata = metadata, savedState = savedState)
    second.loadSongs()
    second.onCoverPicked(PHOTO)

    assertEquals(listOf("cover_1.jpg", null), second.library().songs.map { it.customCover })
  }

  @Test
  fun onRescan_forgetsMissingCovers_reindexes_forgetsAgain_andReloads() = runTest {
    val calls = mutableListOf<String>()
    val viewModel = viewModel(songs = FakeSongRepository(calls = calls), artwork = FakeArtwork(calls = calls))

    viewModel.onRescan()

    assertEquals(listOf("forgetMissing", "rescan", "forgetMissing", "loadSongs"), calls)
    assertEquals(MainScreenUiState.Success(Library.from(SAMPLE)), viewModel.uiState.value)
  }

  @Test
  fun onRescan_calledAgainBeforeTheFirstEnds_bothEndWithTheMusicLoaded() = runTest {
    val calls = mutableListOf<String>()
    val reindexing = CompletableDeferred<Unit>()
    val viewModel = viewModel(songs = FakeSongRepository(calls = calls, reindexing = reindexing), artwork = FakeArtwork(calls = calls))

    viewModel.onRescan()
    viewModel.onRescan()
    assertEquals(listOf("forgetMissing", "rescan", "forgetMissing", "rescan"), calls)
    reindexing.complete(Unit)

    assertEquals(2, calls.count { it == "loadSongs" })
    assertEquals(MainScreenUiState.Success(Library.from(SAMPLE)), viewModel.uiState.value)
  }

  @Test
  fun onRescan_whenTheViewModelIsDestroyedMeanwhile_doesNotReload() = runTest {
    val calls = mutableListOf<String>()
    val reindexing = CompletableDeferred<Unit>()
    val store = ViewModelStore()
    val viewModel =
      ViewModelProvider(
          store,
          viewModelFactory {
            initializer {
              MainScreenViewModel(
                FakeSongRepository(calls = calls, reindexing = reindexing),
                FakePlayback(),
                FakePlaylists(),
                FakeMetadata(),
                FakeArtwork(calls = calls),
                SavedStateHandle(),
                FakeCovers(),
              )
            }
          },
        )[MainScreenViewModel::class.java]

    viewModel.onRescan()
    store.clear()
    reindexing.complete(Unit)

    assertEquals(listOf("forgetMissing", "rescan"), calls)
    assertEquals(MainScreenUiState.NeedsPermission, viewModel.uiState.value)
  }

  @Test
  fun cachedArtwork_andLoadArtwork_askTheRepository() = runTest {
    val artwork = FakeArtwork()
    val viewModel = viewModel(artwork = artwork)
    val request = ArtworkRequest(songId = 1, sizePx = 144, owner = CoverOwner.Album(10))

    viewModel.cachedArtwork(request)
    viewModel.loadArtwork(request)

    assertEquals(listOf(request), artwork.cachedAsked)
    assertEquals(listOf(request), artwork.loadAsked)
  }

  @Test
  fun openGroup_isNullAfterTheGroupIsClosed() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    viewModel.onGroupClick(ALBUM_KEY)
    assertEquals("Album", viewModel.openGroup.value?.group?.title)

    viewModel.onBack()

    assertNull(viewModel.openGroup.value)
  }

  @Test
  fun openGroup_isTheGroupWhenItExists() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()

    viewModel.onGroupClick(ALBUM_KEY)

    assertEquals(OpenGroup(viewModel.library().albums.single { it.key == ALBUM_KEY }), viewModel.openGroup.value)
    assertEquals(listOf(1L), viewModel.openGroup.value?.group?.songs?.map { it.id })
  }

  @Test
  fun openGroup_isNullBeforeTheLibraryLoads() = runTest {
    val viewModel = viewModel()

    viewModel.onGroupClick(ALBUM_KEY)

    assertNull(viewModel.openGroup.value)
    viewModel.loadSongs()
    assertEquals("Album", viewModel.openGroup.value?.group?.title)
  }

  @Test
  fun openGroup_isNullOnceItsOnlySongIsHidden() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    viewModel.onGroupClick(ALBUM_KEY)
    assertEquals(listOf(1L), viewModel.openGroup.value?.group?.songs?.map { it.id })

    viewModel.onHide(listOf(SAMPLE[0]))

    assertNull(viewModel.openGroup.value)
  }

  @Test
  fun openGroup_isNullOnceThePlaylistIsDeleted() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    viewModel.onCreatePlaylist("Trip", SAMPLE[0])
    val playlist = viewModel.playlists.value.playlists.single()
    viewModel.onGroupClick(playlistKey(playlist.id))
    assertEquals(OpenGroup(viewModel.openGroup.value!!.group, playlist), viewModel.openGroup.value)

    viewModel.onDeletePlaylist(playlist.id)

    assertNull(viewModel.openGroup.value)
  }

  @Test
  fun openGroup_ofAFolder_followsTheLibrary_whenASongIsHidden() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    viewModel.onGroupClick("folder:Music")
    assertEquals(2, viewModel.openGroup.value?.group?.songs?.size)

    viewModel.onHide(listOf(SAMPLE[0]))

    assertEquals(listOf(2L), viewModel.openGroup.value?.group?.songs?.map { it.id })
  }

  @Test
  fun searchResults_areNullAgain_whenTheTextIsCleared() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    viewModel.onQueryChange("sample")
    assertEquals(listOf(SAMPLE[0]), viewModel.searchResults.value?.songs)

    viewModel.onQueryChange("")

    assertNull(viewModel.searchResults.value)
  }

  @Test
  fun searchResults_areNullWithOnlySpaces() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    viewModel.onQueryChange("sample")
    assertEquals(listOf(SAMPLE[0]), viewModel.searchResults.value?.songs)

    viewModel.onQueryChange("   ")

    assertNull(viewModel.searchResults.value)
  }

  @Test
  fun searchResults_holdTheMatches_withTheTextWithoutItsSpaces() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()

    viewModel.onQueryChange(" sample ")

    assertEquals(SearchResults("sample", listOf(SAMPLE[0])), viewModel.searchResults.value)
  }

  @Test
  fun searchResults_areAnEmptyListWhenNothingMatches() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()

    viewModel.onQueryChange("zzzz")

    assertEquals(SearchResults("zzzz", emptyList()), viewModel.searchResults.value)
  }

  @Test
  fun searchResults_areNullBeforeTheLibraryLoads_whileTheQueryStaysInBrowsing() = runTest {
    val viewModel = viewModel()
    viewModel.onQueryChange("sample")
    assertNull(viewModel.searchResults.value)
    assertEquals("sample", viewModel.browsing.value.query)

    viewModel.loadSongs()
    assertEquals(listOf(SAMPLE[0]), viewModel.searchResults.value?.songs)
  }

  @Test
  fun favoriteSongs_andPlaylistSongs_holdTheirSongs_skippingFilesThatAreGone() = runTest {
    val playlists = FakePlaylists()
    playlists.setFavorite("Music/deleted.mp3", true)
    playlists.setFavorite("Music/b.mp3", true)
    val id = playlists.createPlaylist("Trip")
    playlists.addSong(id, "Music/a.mp3")
    playlists.addSong(id, "Music/deleted.mp3")
    val viewModel = viewModel(playlists = playlists)
    viewModel.loadSongs()

    assertEquals(listOf(2L), viewModel.favoriteSongs.value.songs.map { it.id })
    val trip = viewModel.playlistSongs.value.single()
    assertEquals("Trip", trip.playlist.name)
    assertEquals(listOf(1L), trip.group.songs.map { it.id })

    viewModel.onToggleFavorite(SAMPLE[0])
    assertEquals(listOf(1L, 2L), viewModel.favoriteSongs.value.songs.map { it.id })
  }

  @Test
  fun favoriteSongs_andPlaylistSongs_areEmptyBeforeTheLibraryLoads_andFilledAfter() = runTest {
    val viewModel = viewModel()
    viewModel.onToggleFavorite(SAMPLE[1])
    viewModel.onCreatePlaylist("Trip", SAMPLE[0])

    assertTrue(viewModel.favoriteSongs.value.songs.isEmpty())
    assertEquals(FAVORITES_KEY, viewModel.favoriteSongs.value.key)
    assertTrue(viewModel.playlistSongs.value.isEmpty())

    viewModel.loadSongs()
    assertEquals(listOf(2L), viewModel.favoriteSongs.value.songs.map { it.id })
    assertEquals(listOf(1L), viewModel.playlistSongs.value.single().group.songs.map { it.id })
  }

  @Test
  fun currentSong_isNullOnceNothingPlays() = runTest {
    val playback = FakePlayback()
    val viewModel = viewModel(playback = playback)
    viewModel.loadSongs()
    playback.state.value = PlaybackState(currentSongId = 1)
    assertEquals(SAMPLE[0], viewModel.currentSong.value?.song)

    playback.state.value = PlaybackState()

    assertNull(viewModel.currentSong.value)
  }

  @Test
  fun currentSong_isTheSongOfTheLibrary_withItsFavoriteMark() = runTest {
    val playback = FakePlayback()
    val viewModel = viewModel(playback = playback)
    viewModel.loadSongs()

    playback.state.value = PlaybackState(currentSongId = 2)
    assertEquals(CurrentSong(SAMPLE[1], isFavorite = false), viewModel.currentSong.value)

    viewModel.onToggleFavorite(SAMPLE[1])
    assertEquals(CurrentSong(SAMPLE[1], isFavorite = true), viewModel.currentSong.value)

    viewModel.onEditTags(SAMPLE[1], TagEdit(title = "Renamed", artist = "", album = "", genre = ""))
    assertEquals("Renamed", viewModel.currentSong.value?.song?.title)
  }

  @Test
  fun currentSong_isNullOnceTheSongIsGone() = runTest {
    val playback = FakePlayback()
    val viewModel = viewModel(playback = playback)
    viewModel.loadSongs()
    playback.state.value = PlaybackState(currentSongId = 2)
    assertEquals(SAMPLE[1], viewModel.currentSong.value?.song)

    viewModel.onHide(listOf(SAMPLE[1]))

    assertNull(viewModel.currentSong.value)
  }

  @Test
  fun onToggleFavoriteOfCurrent_togglesTheSongThatPlays() = runTest {
    val playback = FakePlayback()
    val viewModel = viewModel(playback = playback)
    viewModel.loadSongs()
    viewModel.onToggleFavoriteOfCurrent()
    assertTrue(viewModel.playlists.value.favorites.isEmpty())

    playback.state.value = PlaybackState(currentSongId = 1)
    viewModel.onToggleFavoriteOfCurrent()
    assertEquals(listOf("Music/a.mp3"), viewModel.playlists.value.favorites)
  }

  @Test
  fun onCoverPicked_whenCancelled_changesNothing_andForgetsTheAlbum() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()

    // Picking works: this is what a cancelled pick is compared with.
    viewModel.pickCover(OTHER_ALBUM_KEY, PHOTO)
    assertEquals(listOf(null, "cover_1.jpg"), viewModel.library().songs.map { it.customCover })

    viewModel.onPickCoverFor(ALBUM_KEY)
    viewModel.onCoverPicked(null)
    assertEquals(listOf(null, "cover_1.jpg"), viewModel.library().songs.map { it.customCover })

    // The album that was waiting is gone: a later photo has nowhere to go.
    viewModel.onCoverPicked(OTHER_PHOTO)
    assertEquals(listOf(null, "cover_1.jpg"), viewModel.library().songs.map { it.customCover })
  }

  @Test
  fun onCoverPicked_whileTheLibraryLoads_copiesThePhotoAtOnce_andAppliesItWhenThereIsALibrary() = runTest {
    val loading = CompletableDeferred<Unit>()
    val calls = mutableListOf<String>()
    val playback = FakePlayback(calls)
    val covers = FakeCovers(calls = calls)
    val viewModel = viewModel(songs = FakeSongRepository(loading = loading), playback = playback, covers = covers)
    viewModel.loadSongs()

    viewModel.pickCover(ALBUM_KEY, PHOTO)
    // The permission to read the photo does not wait for the library.
    assertEquals(setOf("cover_1.jpg"), covers.files)
    assertNull(playback.refreshedWith)

    loading.complete(Unit)

    assertEquals(listOf("cover_1.jpg", null), viewModel.library().songs.map { it.customCover })
    assertEquals(listOf("cover_1.jpg", null), playback.refreshedWith?.map { it.customCover })
    assertEquals(setOf("cover_1.jpg"), covers.files)
    assertEquals(listOf("refreshQueue", "sweep"), calls)
  }

  @Test
  fun onCoverPicked_replacingACover_whileTheLibraryLoads_refreshesTheQueueBeforeDeletingTheOldImage() = runTest {
    val calls = mutableListOf<String>()
    val covers = FakeCovers(calls = calls)
    val playback = FakePlayback(calls)
    val loading = CompletableDeferred<Unit>()
    val metadata = FakeMetadata()
    val viewModel = viewModel(playback = playback, covers = covers, metadata = metadata)
    viewModel.loadSongs()
    viewModel.pickCover(ALBUM_KEY, PHOTO)
    assertEquals(setOf("cover_1.jpg"), covers.files)

    // A new process: the library is loading again when the next photo arrives.
    val second = viewModel(songs = FakeSongRepository(loading = loading), playback = playback, covers = covers, metadata = metadata)
    second.loadSongs()
    calls.clear()
    second.pickCover(ALBUM_KEY, OTHER_PHOTO)
    assertEquals(setOf("cover_1.jpg", "cover_2.jpg"), covers.files)

    loading.complete(Unit)

    assertEquals(listOf("refreshQueue", "sweep"), calls)
    assertEquals(listOf("cover_2.jpg", null), playback.refreshedWith?.map { it.customCover })
    assertEquals(setOf("cover_2.jpg"), covers.files)
  }

  @Test
  fun onCoverPicked_forAnAlbumThatIsGone_changesNothing_andKeepsNoCopy() = runTest {
    val covers = FakeCovers()
    val playback = FakePlayback()
    val viewModel = viewModel(playback = playback, covers = covers)
    viewModel.loadSongs()

    viewModel.pickCover("album:99", PHOTO)

    assertTrue(viewModel.library().songs.all { it.customCover == null })
    assertTrue(covers.files.isEmpty())
    assertNull(playback.refreshedWith)
  }

  @Test
  fun onCoverPicked_whenTheLibraryCannotLoad_changesNothing_andKeepsNoCopy() = runTest {
    val covers = FakeCovers()
    val loading = CompletableDeferred<Unit>()
    val viewModel = viewModel(songs = FakeSongRepository(fail = true, loading = loading), covers = covers)
    viewModel.loadSongs()
    viewModel.pickCover(ALBUM_KEY, PHOTO)
    assertEquals(setOf("cover_1.jpg"), covers.files)

    loading.complete(Unit)

    assertTrue(viewModel.uiState.value is MainScreenUiState.Error)
    assertTrue(covers.files.isEmpty())
  }

  @Test
  fun onCoverPicked_twoPhotosInARow_endWithTheSecondOne_andNoStrayCopies() = runTest {
    val firstIsBeingCopied = CompletableDeferred<Unit>()
    val covers = FakeCovers(firstImport = firstIsBeingCopied)
    val viewModel = viewModel(covers = covers)
    viewModel.loadSongs()

    viewModel.pickCover(ALBUM_KEY, PHOTO)
    viewModel.pickCover(ALBUM_KEY, OTHER_PHOTO)
    firstIsBeingCopied.complete(Unit)

    assertEquals(listOf("cover_2.jpg", null), viewModel.library().songs.map { it.customCover })
    assertEquals(setOf("cover_2.jpg"), covers.files)
  }

  @Test
  fun onRemoveCover_whileTheLibraryLoads_refreshesTheQueueAndDeletesTheImageWhenItLoads() = runTest {
    val calls = mutableListOf<String>()
    val covers = FakeCovers(calls = calls)
    val playback = FakePlayback(calls)
    val metadata = FakeMetadata()
    val first = viewModel(playback = playback, covers = covers, metadata = metadata)
    first.loadSongs()
    first.pickCover(ALBUM_KEY, PHOTO)
    val loading = CompletableDeferred<Unit>()
    val second = viewModel(songs = FakeSongRepository(loading = loading), playback = playback, covers = covers, metadata = metadata)
    second.loadSongs()
    calls.clear()

    second.onRemoveCover(listOf(SAMPLE[0]))
    assertEquals(setOf("cover_1.jpg"), covers.files)

    loading.complete(Unit)

    assertEquals(listOf("refreshQueue", "sweep"), calls)
    assertTrue(second.library().songs.all { it.customCover == null })
    assertTrue(covers.files.isEmpty())
  }

  @Test
  fun onRemoveCover_whileTheLibraryLoads_andItFails_neitherRefreshesTheQueueNorDeletes() = runTest {
    val calls = mutableListOf<String>()
    val covers = FakeCovers(calls = calls)
    val playback = FakePlayback(calls)
    val metadata = FakeMetadata()
    val first = viewModel(playback = playback, covers = covers, metadata = metadata)
    first.loadSongs()
    first.pickCover(ALBUM_KEY, PHOTO)
    val loading = CompletableDeferred<Unit>()
    val second = viewModel(songs = FakeSongRepository(fail = true, loading = loading), playback = playback, covers = covers, metadata = metadata)
    second.loadSongs()
    calls.clear()

    second.onRemoveCover(listOf(SAMPLE[0]))
    loading.complete(Unit)

    assertTrue(second.uiState.value is MainScreenUiState.Error)
    // The queue may still point to the image that was removed: it stays.
    assertTrue(calls.isEmpty())
    assertEquals(setOf("cover_1.jpg"), covers.files)
  }

  @Test
  fun onRescan_whilePhotosAreApplied_endsWithTheCoverAndTheMusic() = runTest {
    val reindexing = CompletableDeferred<Unit>()
    val viewModel = viewModel(songs = FakeSongRepository(reindexing = reindexing))
    viewModel.loadSongs()
    viewModel.onRescan()

    viewModel.pickCover(ALBUM_KEY, PHOTO)
    reindexing.complete(Unit)

    assertEquals(listOf("cover_1.jpg", null), viewModel.library().songs.map { it.customCover })
  }

  @Test
  fun onCoverPicked_goesToTheExactAlbum_notToOneWhoseKeyStartsTheSame() = runTest {
    // "album:10" sorts before "album:1": a loose match would give the photo to the wrong album.
    val songs = listOf(song(1, "Zulu", albumId = 10, album = "Aaa Album"), song(2, "Yankee", albumId = 1, album = "Bbb Album"))
    val viewModel = viewModel(songs = FakeSongRepository(songs = songs))
    viewModel.loadSongs()
    assertEquals(listOf(ALBUM_KEY, "album:1"), viewModel.library().albums.map { it.key })

    viewModel.pickCover("album:1", PHOTO)

    assertEquals(mapOf(1L to null, 2L to "cover_1.jpg"), viewModel.library().songs.associate { it.id to it.customCover })
  }

  @Test
  fun onCoverPicked_beforeTheMusicIsLoaded_appliesWhenItLoads() = runTest {
    // After the process dies, the photo comes back before anything has been read.
    val covers = FakeCovers()
    val viewModel = viewModel(covers = covers)

    viewModel.pickCover(ALBUM_KEY, PHOTO)
    assertEquals(setOf("cover_1.jpg"), covers.files)
    viewModel.loadSongs()

    assertEquals(listOf("cover_1.jpg", null), viewModel.library().songs.map { it.customCover })
  }

  @Test
  fun onRemoveCover_ofOneAlbum_whileAnotherAlbumsPhotoIsBeingApplied_keepsTheNewCopy() = runTest {
    val copying = CompletableDeferred<Unit>()
    val covers = FakeCovers(firstImport = copying)
    val viewModel = viewModel(covers = covers)
    viewModel.loadSongs()

    viewModel.pickCover(ALBUM_KEY, PHOTO)
    viewModel.onRemoveCover(listOf(SAMPLE[1]))
    copying.complete(Unit)

    assertEquals(listOf("cover_1.jpg", null), viewModel.library().songs.map { it.customCover })
    assertEquals(setOf("cover_1.jpg"), covers.files)
  }

  @Test
  fun aViewModelWithOldData_doesNotDeleteTheCoverAnotherOnePut() = runTest {
    val covers = FakeCovers()
    val metadata = FakeMetadata()
    val old = viewModel(covers = covers, metadata = metadata)
    old.loadSongs()
    val current = viewModel(covers = covers, metadata = metadata)
    current.loadSongs()
    current.pickCover(ALBUM_KEY, PHOTO)
    assertEquals(setOf("cover_1.jpg"), covers.files)

    // The old one knows nothing of that cover; its own photo has no album left to go to.
    old.pickCover("album:99", OTHER_PHOTO)

    assertEquals(setOf("cover_1.jpg"), covers.files)
  }

  @Test
  fun aHiddenSong_isNotFoundBySearch_norShownInFavoritesOrPlaylists() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    viewModel.onToggleFavorite(SAMPLE[0])
    viewModel.onCreatePlaylist("Trip", SAMPLE[0])
    viewModel.onQueryChange("sample")
    assertEquals(listOf(SAMPLE[0]), viewModel.searchResults.value?.songs)
    assertEquals(listOf(1L), viewModel.favoriteSongs.value.songs.map { it.id })
    assertEquals(listOf(1L), viewModel.playlistSongs.value.single().group.songs.map { it.id })

    viewModel.onHide(listOf(SAMPLE[0]))

    assertTrue(viewModel.searchResults.value?.songs?.isEmpty() == true)
    assertTrue(viewModel.favoriteSongs.value.songs.isEmpty())
    assertTrue(viewModel.playlistSongs.value.single().group.songs.isEmpty())
  }

  @Test
  fun playlistSongs_followTheOrderOfCreation_andTheOpenPlaylistHasItsNameAndKey() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    viewModel.onCreatePlaylist("Trip", SAMPLE[0])
    viewModel.onCreatePlaylist("Home", SAMPLE[1])

    assertEquals(listOf("Trip", "Home"), viewModel.playlistSongs.value.map { it.playlist.name })

    val trip = viewModel.playlistSongs.value.first().playlist
    viewModel.onGroupClick(playlistKey(trip.id))
    assertEquals("Trip", viewModel.openGroup.value?.group?.title)
    assertEquals(playlistKey(trip.id), viewModel.openGroup.value?.group?.key)
    viewModel.onTabSelected(LibraryTab.FAVORITES)
    assertEquals(FAVORITES_KEY, viewModel.favoriteSongs.value.key)
  }

  @Test
  fun onCoverPicked_withNoAlbumWaiting_changesNothing() = runTest {
    val covers = FakeCovers()
    val viewModel = viewModel(covers = covers)
    viewModel.loadSongs()

    viewModel.onCoverPicked(PHOTO)
    assertTrue(viewModel.library().songs.all { it.customCover == null })
    assertTrue(covers.files.isEmpty())

    // Picking works: only the pick that had an album was imported.
    viewModel.pickCover(ALBUM_KEY, OTHER_PHOTO)
    assertEquals(setOf("cover_1.jpg"), covers.files)
  }

  @Test
  fun onHide_removesFromLibrary_andOnUnhideBringsBack() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()

    viewModel.onHide(listOf(SAMPLE[0]))
    assertEquals(listOf(2L), viewModel.library().songs.map { it.id })
    assertEquals(listOf(1L), viewModel.library().hidden.map { it.id })
    assertTrue(viewModel.library().albums.none { it.title == "Album" })

    viewModel.onUnhide(SAMPLE[0])
    assertEquals(2, viewModel.library().songs.size)
    assertTrue(viewModel.library().hidden.isEmpty())
  }

  @Test
  fun onGoToAlbum_andArtist_openTheGroupThatHoldsTheSong() = runTest {
    val viewModel = viewModel()
    viewModel.loadSongs()
    viewModel.onOpenNowPlaying()

    viewModel.onGoToAlbum(SAMPLE[0])
    assertEquals(ALBUM_KEY, viewModel.browsing.value.openKey)
    assertNull(viewModel.browsing.value.overlay)

    viewModel.onGoToArtist(SAMPLE[0])
    assertEquals("artist:artist", viewModel.browsing.value.openKey)
  }

  @Test
  fun onShuffleAll_turnsShuffleOn_andOnPlayNextQueuesTheSong() {
    val playback = FakePlayback()
    val viewModel = viewModel(playback = playback)

    viewModel.onShuffleAll(SAMPLE)
    assertEquals(SAMPLE, playback.queue)
    assertTrue(playback.isShuffled)
    assertTrue(playback.startIndex in SAMPLE.indices)

    viewModel.onPlayNext(SAMPLE[1])
    assertEquals(SAMPLE[1], playback.nextUp)
  }

  @Test
  fun onToggleFavorite_addsThenRemoves() = runTest {
    val viewModel = viewModel()
    viewModel.onToggleFavorite(SAMPLE[0])
    assertEquals(listOf("Music/a.mp3"), viewModel.playlists.value.favorites)
    viewModel.onToggleFavorite(SAMPLE[0])
    assertTrue(viewModel.playlists.value.favorites.isEmpty())
  }

  @Test
  fun onCreatePlaylist_trimsName_ignoresBlank_andCanStartWithASong() = runTest {
    val viewModel = viewModel()
    viewModel.onCreatePlaylist("   ")
    assertTrue(viewModel.playlists.value.playlists.isEmpty())

    viewModel.onCreatePlaylist("  Trip  ", SAMPLE[1])
    val created = viewModel.playlists.value.playlists.single()
    assertEquals("Trip", created.name)
    assertEquals(listOf("Music/b.mp3"), created.paths)
  }

  @Test
  fun onDeletePlaylist_closesItIfOpen() = runTest {
    val viewModel = viewModel()
    viewModel.onCreatePlaylist("Trip")
    val id = viewModel.playlists.value.playlists.single().id
    viewModel.onGroupClick(playlistKey(id))

    viewModel.onDeletePlaylist(id)

    assertNull(viewModel.browsing.value.openKey)
    assertTrue(viewModel.playlists.value.playlists.isEmpty())
  }

  @Test
  fun playlist_keepsOrder_movesAndRemovesSongs() = runTest {
    val viewModel = viewModel()
    viewModel.onCreatePlaylist("Trip")
    val id = viewModel.playlists.value.playlists.single().id
    viewModel.onAddToPlaylist(id, SAMPLE[0])
    viewModel.onAddToPlaylist(id, SAMPLE[1])
    viewModel.onAddToPlaylist(id, SAMPLE[0])
    assertEquals(listOf("Music/a.mp3", "Music/b.mp3"), viewModel.playlists.value.playlists.single().paths)

    viewModel.onMoveInPlaylist(id, SAMPLE[1], -1)
    assertEquals(listOf("Music/b.mp3", "Music/a.mp3"), viewModel.playlists.value.playlists.single().paths)

    viewModel.onRemoveFromPlaylist(id, SAMPLE[1])
    assertEquals(listOf("Music/a.mp3"), viewModel.playlists.value.playlists.single().paths)
  }

  @Test
  fun favoritesAndPlaylistGroups_followStoredOrder_andSkipFilesThatAreGone() {
    val library = Library.from(SAMPLE)
    val data =
      PlaylistData(
        favorites = listOf("Music/b.mp3", "Music/deleted.mp3"),
        playlists = listOf(Playlist(7, "Trip", listOf("Music/b.mp3", "Music/a.mp3"))),
      )
    assertEquals(listOf(2L), favoritesGroup(library, data.favorites).songs.map { it.id })
    assertEquals(listOf(2L, 1L), playlistGroup(library, data.playlists.single()).songs.map { it.id })
  }

  @Test
  fun resolveGroup_findsAnAlbumOrAFolderByItsKey_andNothingForAnUnknownOne() {
    val library = Library.from(SAMPLE)
    assertEquals("Album", resolveGroup(ALBUM_KEY, library)?.title)
    assertEquals(library.songs.toSet(), resolveGroup("folder:Music", library)?.songs?.toSet())
    assertNull(resolveGroup("folder:", library))
  }

  @Test
  fun movedIndex_staysAtTheEdges_andMovesByTheDelta() {
    assertEquals(0, movedIndex(0, -1, 3))
    assertEquals(2, movedIndex(2, 1, 3))
    assertEquals(1, movedIndex(0, 1, 3))
  }

  @Test
  fun labels_forEqualizerAndSpeed() {
    assertEquals("60 Hz", frequencyLabel(60, '.'))
    assertEquals("3.6 kHz", frequencyLabel(3600, '.'))
    assertEquals("3,6 kHz", frequencyLabel(3600, ','))
    assertEquals("14 kHz", frequencyLabel(14000, '.'))
    assertEquals("+3.0 dB", decibelLabel(300, '.'))
    assertEquals("+3,0 dB", decibelLabel(300, ','))
    assertEquals("0.0 dB", decibelLabel(0, '.'))
    assertEquals("−15.0 dB", decibelLabel(-1500, '.'))
    assertEquals(listOf("0.75×", "1×", "1.1×", "1.25×", "1.5×", "1.75×", "2×"), PLAYBACK_SPEEDS.map { speedLabel(it, '.') })
    assertEquals(listOf("0,75×", "1×", "1,1×", "1,25×", "1,5×", "1,75×", "2×"), PLAYBACK_SPEEDS.map { speedLabel(it, ',') })
    assertEquals("1.05×", speedLabel(1.05f, '.'))
    assertEquals("1.33×", speedLabel(1.3333f, '.'))
  }

  @Test
  fun formatDuration_minutesAndHours() {
    assertEquals("0:00", formatDuration(0))
    assertEquals("0:00", formatDuration(-5))
    assertEquals("3:35", formatDuration(215_000))
    assertEquals("0:59", formatDuration(59_499))
    assertEquals("1:00", formatDuration(59_500))
    assertEquals("1:02:05", formatDuration(3_725_000))
  }
}

private const val PHOTO = "content://photo/1"

private const val OTHER_PHOTO = "content://photo/2"

/** A song of the sample with another id, title and album. */
private fun song(id: Long, title: String, albumId: Long, album: String) =
  Song(id, title, "Artist", album, albumId, 100_000, folder = "Music", fileName = "$title.mp3")

private const val ALBUM_KEY = "album:10"

private const val OTHER_ALBUM_KEY = "album:11"

/** Two songs of the same album. */
private val ALBUM =
  listOf(
    Song(1, "First", "Artist", "Album", 10, 100_000, folder = "Music", fileName = "a.mp3"),
    Song(3, "Third", "Artist", "Album", 10, 100_000, folder = "Music", fileName = "c.mp3"),
  )

private val SAMPLE =
  listOf(
    Song(1, "Sample", "Artist", "Album", 10, 215_000, folder = "Music", fileName = "a.mp3"),
    Song(2, "Other", null, null, 11, 100_000, folder = "Music", fileName = "b.mp3"),
  )

private class FakeSongRepository(
  private val fail: Boolean = false,
  private val calls: MutableList<String> = mutableListOf(),
  /** When given, the reindex waits for it. */
  private val reindexing: CompletableDeferred<Unit>? = null,
  /** When given, reading the music waits for it. */
  private val loading: CompletableDeferred<Unit>? = null,
  private val songs: List<Song> = SAMPLE,
) : SongRepository {
  override suspend fun loadSongs(): List<Song> {
    calls += "loadSongs"
    loading?.await()
    if (fail) throw IllegalStateException("no access")
    return songs
  }

  override suspend fun rescan() {
    calls += "rescan"
    reindexing?.await()
  }
}

/** Remembers what it was asked for; it has no covers. */
private class FakeArtwork(private val calls: MutableList<String> = mutableListOf()) : ArtworkRepository {
  val cachedAsked = mutableListOf<ArtworkRequest>()
  val loadAsked = mutableListOf<ArtworkRequest>()

  override fun cached(request: ArtworkRequest): Bitmap? {
    cachedAsked += request
    return null
  }

  override suspend fun load(request: ArtworkRequest): Bitmap? {
    loadAsked += request
    return null
  }

  override fun forgetMissing() {
    calls += "forgetMissing"
  }
}

private class FakePlayback(private val calls: MutableList<String> = mutableListOf()) : PlaybackController {
  override val state = MutableStateFlow(PlaybackState())
  var queue: List<Song>? = null
  var startIndex: Int = -1

  var isShuffled = false
  var nextUp: Song? = null

  override fun playSongs(songs: List<Song>, startIndex: Int, shuffle: Boolean) {
    queue = songs
    this.startIndex = startIndex
    isShuffled = shuffle
  }

  override fun playNext(song: Song) {
    nextUp = song
  }

  var refreshedWith: List<Song>? = null

  override fun refreshQueue(songs: List<Song>) {
    calls += "refreshQueue"
    refreshedWith = songs
  }

  override fun togglePlayPause() {}

  override fun next() {}

  override fun previous() {}

  override fun seekTo(positionMs: Long) {}

  override fun toggleShuffle() {}

  override fun cycleRepeat() {}

  var requestedSpeed: Float? = null

  /** Like the real player: the state reports the speed once it is applied. */
  override fun setSpeed(speed: Float) {
    requestedSpeed = speed
    state.value = state.value.copy(speed = speed)
  }

  override fun currentPositionMs(): Long = 0

  override fun release() {}
}

/** In-memory playlists with the same rules as the real database. */
private class FakePlaylists : PlaylistRepository {
  private val favorites = mutableListOf<String>()
  private val lists = LinkedHashMap<Long, Pair<String, MutableList<String>>>()
  private var nextId = 1L

  override suspend fun load() =
    PlaylistData(favorites.toList(), lists.map { (id, v) -> Playlist(id, v.first, v.second.toList()) })

  override suspend fun setFavorite(path: String, isFavorite: Boolean) {
    favorites.remove(path)
    if (isFavorite) favorites.add(0, path)
  }

  override suspend fun createPlaylist(name: String): Long {
    lists[nextId] = name to mutableListOf()
    return nextId++
  }

  override suspend fun renamePlaylist(id: Long, name: String) {
    lists[id]?.let { lists[id] = name to it.second }
  }

  override suspend fun deletePlaylist(id: Long) {
    lists.remove(id)
  }

  override suspend fun addSong(playlistId: Long, path: String) {
    lists[playlistId]?.second?.let { if (path !in it) it += path }
  }

  override suspend fun removeSong(playlistId: Long, path: String) {
    lists[playlistId]?.second?.remove(path)
  }

  override suspend fun moveSong(playlistId: Long, path: String, delta: Int) {
    val paths = lists[playlistId]?.second ?: return
    val from = paths.indexOf(path)
    if (from < 0) return
    paths.add(movedIndex(from, delta, paths.size), paths.removeAt(from))
  }
}

/** In-memory per-song data, with the same rules as the real database. */
private class FakeMetadata : MetadataRepository {
  val saved = HashMap<String, MutableMap<String, String>>()

  override suspend fun loadMetadata() = MetadataData(saved.mapValues { it.value.toMap() })

  override suspend fun setField(paths: Collection<String>, field: String, value: String?) {
    for (path in paths) {
      if (value == null) {
        saved[path]?.remove(field)
        if (saved[path]?.isEmpty() == true) saved.remove(path)
      } else {
        saved.getOrPut(path) { HashMap() }[field] = value
      }
    }
  }
}

/** In-memory covers: each import creates a new "file", like the real one. */
private class FakeCovers(
  private val isReadable: Boolean = true,
  private val calls: MutableList<String> = mutableListOf(),
  /** When given, the first copy of a photo waits for it. */
  private var firstImport: CompletableDeferred<Unit>? = null,
) : CoverStore {
  val files = mutableSetOf<String>()
  private var count = 0

  override suspend fun importCover(imageUri: String): String? {
    if (!isReadable) return null
    val name = "cover_${++count}.jpg"
    // The file is written before the import returns, as the real one does.
    files += name
    firstImport?.let { gate ->
      firstImport = null
      gate.await()
    }
    return name
  }

  override suspend fun sweep(inUse: Set<String>) {
    calls += "sweep"
    files.retainAll(inUse)
  }
}
