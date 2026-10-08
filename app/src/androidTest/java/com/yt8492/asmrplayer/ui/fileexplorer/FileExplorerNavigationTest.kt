package com.yt8492.asmrplayer.ui.fileexplorer

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelStore
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yt8492.asmrplayer.data.model.BrowsableDirectory
import com.yt8492.asmrplayer.data.model.FileExplorerContent
import com.yt8492.asmrplayer.data.model.Playlist
import com.yt8492.asmrplayer.data.model.PlaylistTrack
import com.yt8492.asmrplayer.data.model.Track
import com.yt8492.asmrplayer.data.repository.AddTrackResult
import com.yt8492.asmrplayer.data.repository.AddTracksResult
import com.yt8492.asmrplayer.data.repository.FileExplorerRepository
import com.yt8492.asmrplayer.data.repository.PlaylistRepository
import com.yt8492.asmrplayer.data.repository.TrackRepository
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FileExplorerNavigationTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val store = ViewModelStore()
    private lateinit var viewModel: FileExplorerViewModel
    private val track = Track(
        id = 1,
        title = "階層内の音声",
        artist = "",
        durationMs = 1_000,
        fileSizeBytes = 100,
        trackNumber = 1,
        uri = Uri.EMPTY,
    )

    @After
    fun tearDown() {
        composeRule.runOnIdle { store.clear() }
    }

    @Test
    fun タブ再選択後もプレイヤーの戻る操作で直前の階層を保持する() {
        showExplorer()
        openNestedDirectory()
        resetToRoot()
        openNestedDirectory()

        openPlayer()
        composeRule.onNodeWithText("プレイヤーから戻る").performClick()
        assertNestedDirectory()

        // 処理済み要求の再実行だけを防ぎ、次のタブ再選択は引き続き処理する。
        resetToRoot()
        openNestedDirectory()
        openPlayer()
        composeRule.onNodeWithText("プレイヤーから戻る").performClick()
        assertNestedDirectory()

        composeRule.onNodeWithContentDescription("戻る").performClick()
        assertPath("Music/")
        composeRule.onNodeWithText("作品フォルダ").assertIsDisplayed()
    }

    @Test
    fun タブ再選択後もシステムの戻る操作で直前の階層を保持する() {
        showExplorer()
        openNestedDirectory()
        resetToRoot()
        openNestedDirectory()

        openPlayer()
        pressBack()
        assertNestedDirectory()

        pressBack()
        assertPath("Music/")
        composeRule.onNodeWithText("作品フォルダ").assertIsDisplayed()
    }

    @Test
    fun タブを再選択していない場合もプレイヤーから直前の階層へ戻る() {
        showExplorer()
        openNestedDirectory()
        openPlayer()

        composeRule.onNodeWithText("プレイヤーから戻る").performClick()
        assertNestedDirectory()
    }

    private fun showExplorer() {
        val files = object : FileExplorerRepository {
            override suspend fun getContent(directoryPath: String) = when (directoryPath) {
                "" -> content("", null, listOf(BrowsableDirectory("Music/", "登録フォルダ", 1)))
                "Music/" -> content("Music/", "", listOf(BrowsableDirectory("Music/Album/", "作品フォルダ", 1)))
                "Music/Album/" -> content("Music/Album/", "Music/", tracks = listOf(track))
                else -> error("想定外のフォルダ: $directoryPath")
            }

            override suspend fun scanDirectory(directoryPath: String) = true
        }
        val tracks = object : TrackRepository {
            override suspend fun getTracks(trackIds: List<Long>) = listOf(track).filter { it.id in trackIds }
            override suspend fun getTracksInDirectory(directoryPath: String) = listOf(track)
        }
        viewModel = FileExplorerViewModel(files, EmptyPlaylists(), tracks)
        store.put("files", viewModel)
        composeRule.setContent {
            MaterialTheme {
                val navController = rememberNavController()
                var resetRequestKey by remember { mutableIntStateOf(0) }
                // 実際のNavHostで画面を破棄・再表示し、戻った際の要求再実行を検証する。
                NavHost(navController = navController, startDestination = "files") {
                    composable("files") {
                        FileExplorerRoute(
                            viewModel = viewModel,
                            resetRequestKey = resetRequestKey,
                            bottomBar = {
                                TextButton(onClick = { resetRequestKey += 1 }) {
                                    Text("ファイルタブ再選択")
                                }
                            },
                            onTrackClick = { path, _, selectedTracks, index ->
                                assertEquals("Music/Album/", path)
                                assertEquals(track, selectedTracks[index])
                                navController.navigate("player")
                            },
                        )
                    }
                    composable("player") {
                        TextButton(onClick = { navController.popBackStack() }) {
                            Text("プレイヤーから戻る")
                        }
                    }
                }
            }
        }
        composeRule.onNodeWithText("登録フォルダ").assertIsDisplayed()
    }

    private fun openNestedDirectory() {
        composeRule.onNodeWithText("登録フォルダ").performClick()
        composeRule.onNodeWithText("作品フォルダ").performClick()
        assertNestedDirectory()
    }

    private fun openPlayer() {
        composeRule.onNodeWithText(track.title).performClick()
        composeRule.onNodeWithText("プレイヤーから戻る").assertIsDisplayed()
    }

    private fun resetToRoot() {
        composeRule.onNodeWithText("ファイルタブ再選択").performClick()
        assertPath("")
        composeRule.onNodeWithText("登録フォルダ").assertIsDisplayed()
    }

    private fun assertNestedDirectory() {
        assertPath("Music/Album/")
        composeRule.onNodeWithText(track.title).assertIsDisplayed()
    }

    private fun assertPath(path: String) {
        composeRule.runOnIdle {
            assertEquals(path, viewModel.uiState.value.currentPath)
        }
    }

    private fun content(
        path: String,
        parent: String?,
        directories: List<BrowsableDirectory> = emptyList(),
        tracks: List<Track> = emptyList(),
    ) = FileExplorerContent(
        currentPath = path,
        parentPath = parent,
        directories = directories,
        tracks = tracks,
        images = emptyList(),
    )

    private class EmptyPlaylists : PlaylistRepository {
        override fun observePlaylists() = flowOf(emptyList<Playlist>())
        override fun observePlaylistTracks(playlistId: Long) = flowOf(emptyList<PlaylistTrack>())
        override suspend fun getPlaylist(playlistId: Long): Playlist? = null
        override suspend fun getPlaylistTracks(playlistId: Long) = emptyList<PlaylistTrack>()
        override suspend fun getTrackIds(playlistId: Long) = emptyList<Long>()
        override suspend fun createPlaylist(name: String) = 1L
        override suspend fun renamePlaylist(playlistId: Long, name: String) = Unit
        override suspend fun deletePlaylist(playlistId: Long) = Unit
        override suspend fun addTrack(playlistId: Long, trackId: Long) = AddTrackResult.Added
        override suspend fun addTracks(playlistId: Long, trackIds: List<Long>) = AddTracksResult(trackIds.size, 0)
        override suspend fun removeTrack(playlistId: Long, playlistTrackId: Long) = Unit
        override suspend fun replaceTrackOrder(playlistId: Long, playlistTrackIds: List<Long>) = Unit
    }
}
