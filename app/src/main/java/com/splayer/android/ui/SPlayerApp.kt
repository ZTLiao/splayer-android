package com.splayer.android.ui

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.MiniPlayer
import com.splayer.android.ui.screens.AlbumScreen
import com.splayer.android.ui.screens.ArtistListScreen
import com.splayer.android.ui.screens.ArtistScreen
import com.splayer.android.ui.screens.CloudScreen
import com.splayer.android.ui.screens.CollectionScreen
import com.splayer.android.ui.screens.CommentsScreen
import com.splayer.android.ui.screens.DownloadsScreen
import com.splayer.android.ui.screens.ExploreScreen
import com.splayer.android.ui.screens.FmScreen
import com.splayer.android.ui.screens.LikesScreen
import com.splayer.android.ui.screens.MvListScreen
import com.splayer.android.ui.screens.NewAlbumsScreen
import com.splayer.android.ui.screens.NewSongsScreen
import com.splayer.android.ui.screens.RadioDetailScreen
import com.splayer.android.ui.screens.RadioScreen
import com.splayer.android.ui.screens.WikiScreen
import com.splayer.android.ui.screens.HomeScreen
import com.splayer.android.ui.screens.LocalPlaylistScreen
import com.splayer.android.ui.screens.LocalScreen
import com.splayer.android.ui.screens.LoginScreen
import com.splayer.android.ui.screens.LyricPosterScreen
import com.splayer.android.ui.screens.LyricScreen
import com.splayer.android.ui.screens.MineScreen
import com.splayer.android.ui.screens.MvScreen
import com.splayer.android.ui.screens.PlayerScreen
import com.splayer.android.ui.screens.PlaylistScreen
import com.splayer.android.ui.screens.ProAudioScreen
import com.splayer.android.ui.screens.SearchScreen
import com.splayer.android.ui.screens.SettingsScreen
import com.splayer.android.ui.screens.StreamingScreen
import com.splayer.android.ui.screens.StatsScreen
import com.splayer.android.ui.screens.SubsonicScreen
import com.splayer.android.ui.theme.SPlayerTheme
import com.splayer.android.util.tvFocusable

@Composable
fun SPlayerApp(container: AppContainer) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "main"
    val snapshot by container.player.snapshot.collectAsState()
    val settings by container.settings.settings.collectAsState()
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    // 同步全局"正在播放"：任意列表都能标出当前曲目并呼吸，无需逐页传参
    LaunchedEffect(snapshot.song?.id, snapshot.song?.source, snapshot.isPlaying) {
        val song = snapshot.song
        com.splayer.android.ui.theme.MusicMood.update(
            song?.let { "${it.source}:${it.id}" },
            snapshot.isPlaying
        )
    }

    LaunchedEffect(snapshot.error) {
        snapshot.error?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }

    LaunchedEffect(Unit) {
        container.initialize()
        if (Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val fullScreen = route == "player" || route == "lyric" || route.startsWith("mv") || route == "login"
    val isMain = route == "main"

    SPlayerTheme(container) {
        Scaffold(
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
            bottomBar = {
                // bottomBar 由 Scaffold 计入 content 的窗口内边距。这里显式加
                // navigationBarsPadding，把迷你播放条抬到系统三键/手势条之上，
                // 避免「歌曲被系统导航栏覆盖」。主页面的底部导航在 MainTabs 内自行处理。
                if (!isMain && !fullScreen && snapshot.song != null) {
                    Column(Modifier.navigationBarsPadding()) {
                        MiniPlayer(
                            song = snapshot.song,
                            isPlaying = snapshot.isPlaying,
                            position = snapshot.position,
                            duration = snapshot.duration,
                            onOpen = { navController.navigate("player") },
                            onToggle = { container.player.toggle() },
                            onNext = { container.player.next() }
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                // 全局音乐氛围层：所有页面共享同一低频呼吸与冷暖平衡
                com.splayer.android.ui.theme.MusicAmbience(
                    enabled = settings.showSpectrum,
                    modifier = Modifier.fillMaxSize()
                )
                NavHost(
                    navController = navController,
                    startDestination = "main",
                    modifier = Modifier.fillMaxSize()
                ) {
                composable("main") {
                    MainTabs(container, navController)
                }
                composable("local") {
                    LocalScreen(container, onBack = { navController.popBackStack() })
                }
                composable("player") {
                    PlayerScreen(
                        container,
                        onBack = { navController.popBackStack() },
                        onOpenLyric = { navController.navigate("lyric") },
                        onOpenWiki = { navController.navigate("wiki") },
                        onOpenComments = { navController.navigate("comments/song/$it") },
                        onOpenMv = { navController.navigate("mv/$it") },
                        onOpenProAudio = { navController.navigate("proAudio") }
                    )
                }
                composable("proAudio") {
                    ProAudioScreen(container) { navController.popBackStack() }
                }
                composable("lyric") {
                    LyricScreen(
                        container,
                        onBack = { navController.popBackStack() },
                        onOpenPoster = { navController.navigate("lyricPoster") }
                    )
                }
                composable("lyricPoster") {
                    LyricPosterScreen(container) { navController.popBackStack() }
                }
                composable("search") {
                    SearchScreen(
                        container,
                        onBack = { navController.popBackStack() },
                        onOpenPlaylist = { navController.navigate("playlist/$it") },
                        onOpenAlbum = { navController.navigate("album/$it") },
                        onOpenArtist = { navController.navigate("artist/$it") },
                        onOpenMv = { navController.navigate("mv/$it") },
                        onOpenRadio = { navController.navigate("radioDetail/$it") }
                    )
                }
                composable("login") {
                    LoginScreen(container, onBack = { navController.popBackStack() }, onSuccess = { navController.popBackStack() })
                }
                composable("settings") {
                    SettingsScreen(
                        container,
                        onBack = { navController.popBackStack() },
                        onOpenSubsonic = { navController.navigate("subsonic") },
                        onOpenStreaming = { navController.navigate("streaming") }
                    )
                }
                composable("cloud") {
                    CloudScreen(container, onLogin = { navController.navigate("login") })
                }
                composable("subsonic") {
                    SubsonicScreen(container) { navController.popBackStack() }
                }
                composable("streaming") {
                    StreamingScreen(
                        container,
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate("settings") }
                    )
                }
                composable("artists") {
                    ArtistListScreen(container, onBack = { navController.popBackStack() }, onOpenArtist = { navController.navigate("artist/$it") })
                }
                composable("newalbums") {
                    NewAlbumsScreen(container, onBack = { navController.popBackStack() }, onOpenAlbum = { navController.navigate("album/$it") })
                }
                composable("newsongs") {
                    NewSongsScreen(container) { navController.popBackStack() }
                }
                composable("mvs") {
                    MvListScreen(container, onBack = { navController.popBackStack() }, onOpenMv = { navController.navigate("mv/$it") })
                }
                composable("radio") {
                    RadioScreen(container, onBack = { navController.popBackStack() }, onOpenRadio = { navController.navigate("radioDetail/$it") })
                }
                composable("radioDetail/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    RadioDetailScreen(container, entry.arguments?.getLong("id") ?: 0L) { navController.popBackStack() }
                }
                composable("likes") {
                    LikesScreen(
                        container,
                        onBack = { navController.popBackStack() },
                        onLogin = { navController.navigate("login") },
                        onOpenAlbum = { navController.navigate("album/$it") },
                        onOpenArtist = { navController.navigate("artist/$it") },
                        onOpenMv = { navController.navigate("mv/$it") },
                        onOpenRadio = { navController.navigate("radioDetail/$it") }
                    )
                }
                composable("wiki") {
                    WikiScreen(container) { navController.popBackStack() }
                }
                composable("fm") {
                    FmScreen(container) { navController.popBackStack() }
                }
                composable("downloads") {
                    DownloadsScreen(container) { navController.popBackStack() }
                }
                composable("stats") {
                    StatsScreen(container) { navController.popBackStack() }
                }
                composable("history") {
                    val history by container.playlists.data.collectAsState()
                    CollectionScreen(container, "最近播放", history.history.map { it.song }, onBack = { navController.popBackStack() })
                }
                composable("playlist/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    PlaylistScreen(
                        container,
                        entry.arguments?.getLong("id") ?: 0L,
                        onBack = { navController.popBackStack() },
                        onOpenArtist = { navController.navigate("artist/$it") },
                        onOpenComments = { navController.navigate("comments/playlist/$it") }
                    )
                }
                composable("localPlaylist/{id}") { entry ->
                    LocalPlaylistScreen(container, entry.arguments?.getString("id") ?: "") {
                        navController.popBackStack()
                    }
                }
                composable("album/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    AlbumScreen(container, entry.arguments?.getLong("id") ?: 0L, onBack = { navController.popBackStack() }, onOpenArtist = { navController.navigate("artist/$it") })
                }
                composable("artist/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    ArtistScreen(container, entry.arguments?.getLong("id") ?: 0L, onBack = { navController.popBackStack() }, onOpenAlbum = { navController.navigate("album/$it") }, onOpenMv = { navController.navigate("mv/$it") })
                }
                composable("comments/{type}/{id}", arguments = listOf(
                    navArgument("type") { type = NavType.StringType },
                    navArgument("id") { type = NavType.LongType }
                )) { entry ->
                    CommentsScreen(
                        container,
                        entry.arguments?.getString("type") ?: "song",
                        entry.arguments?.getLong("id") ?: 0L
                    ) { navController.popBackStack() }
                }
                composable("mv/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    MvScreen(container, entry.arguments?.getLong("id") ?: 0L) { navController.popBackStack() }
                }
                }
            }
        }
    }
}

private enum class MainTab(val label: String) { HOME("发现"), EXPLORE("音乐馆"), MINE("我的") }

@Composable
private fun MainTabs(container: AppContainer, navController: NavHostController) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snapshot by container.player.snapshot.collectAsState()
    Column(Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> HomeScreen(
                    container,
                    onOpenPlaylist = { navController.navigate("playlist/$it") },
                    onOpenSearch = { navController.navigate("search") },
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenLocal = { navController.navigate("local") }
                )
                1 -> ExploreScreen(
                    container,
                    onOpenPlaylist = { navController.navigate("playlist/$it") },
                    onOpenSearch = { navController.navigate("search") },
                    onOpenArtists = { navController.navigate("artists") },
                    onOpenNewAlbums = { navController.navigate("newalbums") },
                    onOpenNewSongs = { navController.navigate("newsongs") },
                    onOpenMvs = { navController.navigate("mvs") },
                    onOpenRadio = { navController.navigate("radio") }
                )
                2 -> MineScreen(
                    container,
                    onOpenCloud = { navController.navigate("cloud") },
                    onOpenLogin = { navController.navigate("login") },
                    onOpenLocalPlaylist = { navController.navigate("localPlaylist/$it") },
                    onOpenPlaylist = { navController.navigate("playlist/$it") },
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenSubsonic = { navController.navigate("subsonic") },
                    onOpenStreaming = { navController.navigate("streaming") },
                    onOpenHistory = { navController.navigate("history") },
                    onOpenDownloads = { navController.navigate("downloads") },
                    onOpenStats = { navController.navigate("stats") },
                    onOpenFm = { navController.navigate("fm") },
                    onOpenLikes = { navController.navigate("likes") },
                    onOpenLocal = { navController.navigate("local") }
                )
            }
        }
        if (snapshot.song != null) {
            MiniPlayer(
                song = snapshot.song,
                isPlaying = snapshot.isPlaying,
                position = snapshot.position,
                duration = snapshot.duration,
                onOpen = { navController.navigate("player") },
                onToggle = { container.player.toggle() },
                onNext = { container.player.next() }
            )
        }
        // Scaffold 已通过 contentPadding 施加系统栏 insets，此处再加 navigationBarsPadding
        // 会在导航栏下方留出一栏空白（三键导航栏之上多出一行），故不再重复施加。
        NavigationBar {
            NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, modifier = Modifier.tvFocusable(), icon = { Icon(Icons.Filled.Home, null) }, label = { Text(MainTab.HOME.label) })
            NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, modifier = Modifier.tvFocusable(), icon = { Icon(Icons.Filled.Explore, null) }, label = { Text(MainTab.EXPLORE.label) })
            NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, modifier = Modifier.tvFocusable(), icon = { Icon(Icons.Filled.Person, null) }, label = { Text(MainTab.MINE.label) })
        }
    }
}