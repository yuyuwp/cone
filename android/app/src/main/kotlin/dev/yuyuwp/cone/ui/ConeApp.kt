package dev.yuyuwp.cone.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import dev.yuyuwp.cone.data.Channel
import dev.yuyuwp.cone.ui.theme.ConeAsh
import dev.yuyuwp.cone.ui.theme.ConeHeader
import dev.yuyuwp.cone.ui.theme.ConeLine
import dev.yuyuwp.cone.ui.theme.ConeMuted
import dev.yuyuwp.cone.ui.theme.ConeOrange
import dev.yuyuwp.cone.ui.theme.ConeOrangeLight
import dev.yuyuwp.cone.ui.theme.ConeSidebar
import dev.yuyuwp.cone.ui.theme.ConeSignal
import dev.yuyuwp.cone.ui.theme.ConeStage
import kotlinx.coroutines.delay

@Composable
fun ConeApp(
    viewModel: ConeViewModel,
    isFullscreen: Boolean,
    isInPip: Boolean,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onImportFileClick: () -> Unit,
    onExportM3u: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val imageLoader = rememberConeImageLoader()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    var controlsVisible by remember { mutableStateOf(true) }
    LaunchedEffect(controlsVisible, state.playback.isPlaying, isFullscreen) {
        if (controlsVisible && state.playback.isPlaying && isFullscreen) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    // Picture-in-Picture or Fullscreen mode: show pure video stage (+ auto-hiding controls in fullscreen)
    if (isInPip || isFullscreen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            VideoStage(
                player = viewModel.playerManager.player,
                channel = state.selectedChannel,
                playback = state.playback,
                fitMode = state.prefs.fitMode,
                isFullscreen = isFullscreen,
                isInPip = isInPip,
                controlsVisible = controlsVisible,
                onStageTap = { controlsVisible = !controlsVisible },
                onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                onRetry = { viewModel.playerManager.retry() },
                modifier = Modifier.fillMaxSize(),
            )

            if (isFullscreen && !isInPip) {
                AnimatedVisibility(
                    visible = controlsVisible || !state.playback.isPlaying,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                    TransportBar(
                        playback = state.playback,
                        isFullscreen = true,
                        onPrevious = { viewModel.previousChannel() },
                        onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                        onNext = { viewModel.nextChannel() },
                        onSeekBack = { viewModel.playerManager.seekBy(-10_000L) },
                        onSeekForward = { viewModel.playerManager.seekBy(10_000L) },
                        onSeekTo = { viewModel.playerManager.seekTo(it) },
                        onJumpToLive = { viewModel.playerManager.jumpToLive() },
                        onToggleMute = { viewModel.playerManager.toggleMute() },
                        onToggleLoop = { viewModel.toggleLoop() },
                        onSelectQuality = { viewModel.selectQuality(it) },
                        onEnterPip = onEnterPip,
                        onToggleFullscreen = onToggleFullscreen,
                    )
                }
            }
        }
        return
    }

    Scaffold(
        containerColor = ConeStage,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = Color(0xFF303030),
                    contentColor = ConeSignal,
                    shape = RoundedCornerShape(9.dp),
                )
            }
        },
        topBar = {
            ConeTopBar(
                activeTab = state.activeTab,
                onSelectTab = { viewModel.selectTab(it) },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (state.activeTab) {
                AppTab.PLAYER -> PlayerScreen(
                    state = state,
                    imageLoader = imageLoader,
                    viewModel = viewModel,
                    controlsVisible = controlsVisible,
                    onStageTap = { controlsVisible = !controlsVisible },
                    onToggleFullscreen = onToggleFullscreen,
                    onEnterPip = onEnterPip,
                )

                AppTab.PLAYLISTS -> PlaylistsScreen(
                    playlists = state.playlists,
                    isImporting = state.isImporting,
                    onImportUrl = { url, name -> viewModel.importPlaylistFromUrl(url, name) },
                    onImportText = { text, name -> viewModel.importPlaylistFromText(text, name) },
                    onImportFileClick = onImportFileClick,
                    onAddSingleStream = { name, url, grp -> viewModel.addSingleStream(name, url, grp) },
                    onSelectPlaylist = { id ->
                        viewModel.setSelectedPlaylist(id)
                        viewModel.selectTab(AppTab.PLAYER)
                    },
                    onDeletePlaylist = { viewModel.deletePlaylist(it) },
                    onExportM3u = onExportM3u,
                )

                AppTab.SETTINGS -> SettingsScreen(
                    prefs = state.prefs,
                    onUpdatePrefs = { viewModel.updatePrefs(it) },
                )
            }
        }
    }
}

@Composable
private fun ConeTopBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ConeHeader)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.clickable { onSelectTab(AppTab.PLAYER) },
            ) {
                ConeMark(size = 24.dp)
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = ConeSignal, fontWeight = FontWeight.SemiBold)) {
                            append("cone")
                        }
                        withStyle(SpanStyle(color = ConeOrange, fontWeight = FontWeight.Bold)) {
                            append(".")
                        }
                    },
                    fontSize = 20.sp,
                    letterSpacing = (-0.8).sp,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopNavItem("Player", Icons.Rounded.LiveTv, activeTab == AppTab.PLAYER) {
                    onSelectTab(AppTab.PLAYER)
                }
                TopNavItem("Playlists", Icons.Rounded.Folder, activeTab == AppTab.PLAYLISTS) {
                    onSelectTab(AppTab.PLAYLISTS)
                }
                TopNavItem("Settings", Icons.Rounded.Settings, activeTab == AppTab.SETTINGS) {
                    onSelectTab(AppTab.SETTINGS)
                }
            }
        }
        HorizontalDivider(color = ConeLine)
    }
}

@Composable
private fun TopNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) ConeOrange.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) ConeOrange else ConeAsh,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            color = if (selected) ConeSignal else ConeAsh,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun PlayerScreen(
    state: ConeUiState,
    imageLoader: ImageLoader,
    viewModel: ConeViewModel,
    controlsVisible: Boolean,
    onStageTap: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ConeStage),
    ) {
        val isTwoPane = maxWidth >= 680.dp || (maxWidth > maxHeight && maxWidth >= 540.dp)

        if (isTwoPane) {
            // Tablet / Foldable / Landscape phone: side-by-side split layout (just like Cone web)
            val sidebarWidth = (maxWidth * 0.34f).coerceIn(250.dp, 340.dp)
            val playerPaneWidth = (maxWidth - sidebarWidth - 1.dp).coerceAtLeast(240.dp)
            val ideal16x9 = playerPaneWidth * 9f / 16f
            val maxStageHeight = (maxHeight - 132.dp).coerceAtLeast(180.dp)
            val stageHeight = minOf(ideal16x9, maxStageHeight)

            Row(modifier = Modifier.fillMaxSize()) {
                // Left sidebar: full-height scrollable channel browser
                ChannelBrowserList(
                    state = state,
                    imageLoader = imageLoader,
                    viewModel = viewModel,
                    includeNowPlayingHeader = false,
                    modifier = Modifier
                        .width(sidebarWidth)
                        .fillMaxHeight()
                        .background(ConeSidebar),
                )

                VerticalDivider(thickness = 1.dp, color = ConeLine)

                // Right stage: scrollable video + transport + now playing
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(ConeStage)
                        .verticalScroll(rememberScrollState()),
                ) {
                    VideoStage(
                        player = viewModel.playerManager.player,
                        channel = state.selectedChannel,
                        playback = state.playback,
                        fitMode = state.prefs.fitMode,
                        isFullscreen = false,
                        isInPip = false,
                        controlsVisible = controlsVisible,
                        onStageTap = onStageTap,
                        onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                        onRetry = { viewModel.playerManager.retry() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(stageHeight),
                    )

                    TransportBar(
                        playback = state.playback,
                        isFullscreen = false,
                        onPrevious = { viewModel.previousChannel() },
                        onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                        onNext = { viewModel.nextChannel() },
                        onSeekBack = { viewModel.playerManager.seekBy(-10_000L) },
                        onSeekForward = { viewModel.playerManager.seekBy(10_000L) },
                        onSeekTo = { viewModel.playerManager.seekTo(it) },
                        onJumpToLive = { viewModel.playerManager.jumpToLive() },
                        onToggleMute = { viewModel.playerManager.toggleMute() },
                        onToggleLoop = { viewModel.toggleLoop() },
                        onSelectQuality = { viewModel.selectQuality(it) },
                        onEnterPip = onEnterPip,
                        onToggleFullscreen = onToggleFullscreen,
                    )

                    state.selectedChannel?.let { current ->
                        NowPlayingBar(
                            channel = current,
                            state = state,
                            imageLoader = imageLoader,
                            onToggleFavorite = { viewModel.toggleFavorite(current.id) },
                        )
                    }
                }
            }
        } else {
            // Portrait phone: pinned player + transport (capped height), single scrollable list below
            val ideal16x9 = maxWidth * 9f / 16f
            val stageHeight = minOf(ideal16x9, (maxHeight * 0.36f).coerceAtLeast(170.dp))

            Column(modifier = Modifier.fillMaxSize()) {
                VideoStage(
                    player = viewModel.playerManager.player,
                    channel = state.selectedChannel,
                    playback = state.playback,
                    fitMode = state.prefs.fitMode,
                    isFullscreen = false,
                    isInPip = false,
                    controlsVisible = controlsVisible,
                    onStageTap = onStageTap,
                    onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                    onRetry = { viewModel.playerManager.retry() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(stageHeight),
                )

                TransportBar(
                    playback = state.playback,
                    isFullscreen = false,
                    onPrevious = { viewModel.previousChannel() },
                    onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                    onNext = { viewModel.nextChannel() },
                    onSeekBack = { viewModel.playerManager.seekBy(-10_000L) },
                    onSeekForward = { viewModel.playerManager.seekBy(10_000L) },
                    onSeekTo = { viewModel.playerManager.seekTo(it) },
                    onJumpToLive = { viewModel.playerManager.jumpToLive() },
                    onToggleMute = { viewModel.playerManager.toggleMute() },
                    onToggleLoop = { viewModel.toggleLoop() },
                    onSelectQuality = { viewModel.selectQuality(it) },
                    onEnterPip = onEnterPip,
                    onToggleFullscreen = onToggleFullscreen,
                )

                HorizontalDivider(color = ConeLine)

                // Everything below the transport bar scrolls together as one smooth list!
                ChannelBrowserList(
                    state = state,
                    imageLoader = imageLoader,
                    viewModel = viewModel,
                    includeNowPlayingHeader = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(ConeSidebar),
                )
            }
        }
    }
}

@Composable
private fun NowPlayingBar(
    channel: Channel,
    state: ConeUiState,
    imageLoader: ImageLoader,
    onToggleFavorite: () -> Unit,
) {
    val isFav = channel.id in state.favorites
    Column(modifier = Modifier.fillMaxWidth().background(ConeStage)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChannelAvatar(channel = channel, imageLoader = imageLoader, size = 36.dp, accent = true)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = ConeSignal,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildList {
                    add(channel.group)
                    if (!channel.credit.isNullOrBlank()) add(channel.credit)
                    add(
                        when {
                            state.playback.errorMessage != null -> "Error"
                            state.playback.isBuffering -> "Buffering…"
                            state.playback.isPlaying && state.playback.isLive -> "Playing live"
                            state.playback.isPlaying -> "Playing"
                            else -> "Ready"
                        },
                    )
                }.joinToString(" · ")
                Text(
                    text = meta,
                    color = ConeAsh,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (isFav) "Remove favorite" else "Add favorite",
                    tint = if (isFav) ConeOrange else ConeAsh,
                )
            }
        }
        HorizontalDivider(color = ConeLine)
    }
}

@Composable
private fun ChannelBrowserList(
    state: ConeUiState,
    imageLoader: ImageLoader,
    viewModel: ConeViewModel,
    includeNowPlayingHeader: Boolean,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 20.dp),
    ) {
        if (includeNowPlayingHeader) {
            state.selectedChannel?.let { current ->
                item(key = "now-playing") {
                    NowPlayingBar(
                        channel = current,
                        state = state,
                        imageLoader = imageLoader,
                        onToggleFavorite = { viewModel.toggleFavorite(current.id) },
                    )
                }
            }
        }

        item(key = "browser-controls") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = { viewModel.setSearchQuery(it) },
                    placeholder = { Text("Find a channel…", color = ConeMuted, fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = ConeMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setSearchQuery("") }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = ConeAsh, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFF191919),
                        unfocusedContainerColor = Color(0xFF191919),
                        focusedBorderColor = ConeOrange,
                        unfocusedBorderColor = ConeLine,
                        focusedTextColor = ConeSignal,
                        unfocusedTextColor = ConeSignal,
                        cursorColor = ConeOrange,
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                // Playlist selector chips when user has imported multiple playlists
                if (state.playlists.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CategoryChip("All playlists", state.selectedPlaylistId == "all") {
                            viewModel.setSelectedPlaylist("all")
                        }
                        state.playlists.forEach { pl ->
                            CategoryChip(pl.name, state.selectedPlaylistId == pl.id) {
                                viewModel.setSelectedPlaylist(pl.id)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF151515))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SegmentButton("All (${state.allChannels.size})", state.filter == ChannelFilter.ALL, Modifier.weight(1f)) {
                        viewModel.setFilter(ChannelFilter.ALL)
                    }
                    SegmentButton("Favorites (${state.favorites.size})", state.filter == ChannelFilter.FAVORITES, Modifier.weight(1f)) {
                        viewModel.setFilter(ChannelFilter.FAVORITES)
                    }
                    SegmentButton("Recent", state.filter == ChannelFilter.RECENT, Modifier.weight(1f)) {
                        viewModel.setFilter(ChannelFilter.RECENT)
                    }
                }

                if (state.categories.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CategoryChip("All", state.selectedCategory == "all") {
                            viewModel.setSelectedCategory("all")
                        }
                        state.categories.forEach { cat ->
                            CategoryChip(cat, state.selectedCategory == cat) {
                                viewModel.setSelectedCategory(cat)
                            }
                        }
                    }
                }
            }
        }

        if (state.filteredChannels.isEmpty()) {
            item(key = "empty-channels") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No channels match", color = ConeSignal, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(4.dp))
                        Text("Try clearing your search or switching filters.", color = ConeAsh, fontSize = 11.sp)
                    }
                }
            }
        } else {
            items(state.filteredChannels, key = { it.id }) { channel ->
                val selected = channel.id == state.selectedChannel?.id
                val fav = channel.id in state.favorites
                Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)) {
                    ChannelRow(
                        channel = channel,
                        imageLoader = imageLoader,
                        selected = selected,
                        favorite = fav,
                        onClick = { viewModel.selectChannel(channel, autoPlay = true) },
                        onToggleFavorite = { viewModel.toggleFavorite(channel.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) ConeOrange.copy(alpha = 0.16f) else Color(0xFF232323))
            .border(1.dp, if (selected) ConeOrange.copy(alpha = 0.45f) else ConeLine, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = if (selected) ConeOrangeLight else ConeAsh,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun ChannelRow(
    channel: Channel,
    imageLoader: ImageLoader,
    selected: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val bg = if (selected) ConeOrange.copy(alpha = 0.09f) else Color.Transparent
    val border = if (selected) ConeOrange.copy(alpha = 0.28f) else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(ConeOrange),
            )
            Spacer(Modifier.width(7.dp))
        }

        ChannelAvatar(channel = channel, imageLoader = imageLoader, size = 38.dp, accent = selected)
        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channel.name,
                color = if (selected) ConeOrangeLight else ConeSignal,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            val tag = when {
                channel.demo && channel.live -> "Live"
                channel.demo -> "Demo"
                channel.isHls -> "HLS"
                else -> "Stream"
            }
            Text(
                text = "${channel.group} · $tag",
                color = ConeMuted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = if (favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = if (favorite) "Unfavorite" else "Favorite",
                tint = if (favorite) ConeOrange else Color(0xFF555555),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
