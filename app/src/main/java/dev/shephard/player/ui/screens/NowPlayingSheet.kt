@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, androidx.compose.animation.ExperimentalAnimationApi::class, androidx.activity.ExperimentalActivityApi::class)

package dev.shephard.player.ui.screens


import androidx.compose.animation.AnimatedContent

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import dev.shephard.player.ui.miuix.ExperimentalMaterial3Api
import dev.shephard.player.ui.miuix.Icon
import dev.shephard.player.ui.miuix.MiuixAppTheme
import dev.shephard.player.ui.components.MiuixDrawer
import dev.shephard.player.ui.components.MiuixNowPlayingBackground
import dev.shephard.player.ui.components.MiuixDrawerDefaults
import dev.shephard.player.ui.components.QueueRemoveButton
import dev.shephard.player.ui.miuix.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import dev.shephard.player.data.AudioTrack
import dev.shephard.player.data.formattedDuration
import dev.shephard.player.player.PlayerViewModel
import dev.shephard.player.player.PreferencesManager
import dev.shephard.player.player.RepeatMode
import dev.shephard.player.ui.components.BouncyIconButton
import dev.shephard.player.ui.components.MinimalSeekBar
import dev.shephard.player.ui.components.MiuixPlayPauseButton
import dev.shephard.player.ui.components.bounceClick
import dev.shephard.player.ui.components.overScrollVertical
import dev.shephard.player.ui.i18n.LocalStrings
import dev.shephard.player.ui.navigation.LocalNowPlayingTransitionCoordinator
import dev.shephard.player.ui.navigation.NowPlayingTransitionElement
import dev.shephard.player.ui.navigation.NowPlayingCoverCornerRadius
import dev.shephard.player.ui.navigation.nowPlayingTransitionBackgroundVisibility
import dev.shephard.player.ui.navigation.nowPlayingTransitionTarget
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.json.JSONArray

@Composable
fun NowPlayingSheet(
playerViewModel: PlayerViewModel = viewModel(),
onDismiss: () -> Unit
) {
    val state by playerViewModel.uiState.collectAsState()
    val navigationDirection by playerViewModel.navigationDirection.collectAsState()
    val pendingCarouselIndex by playerViewModel.pendingCarouselIndex.collectAsState()
    val track = state.currentTrack
    val strings = LocalStrings.current
    val transitionCoordinator = LocalNowPlayingTransitionCoordinator.current
    val sheetContentAlpha = transitionCoordinator?.sheetContentAlpha ?: 1f

    var showQueue by remember { mutableStateOf(false) }
    var showPlaylists by remember { mutableStateOf(false) }
    val lyricsPagerState = rememberPagerState(pageCount = { 2 })

    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()
    var lyricsInteractionEpoch by remember(track?.id) { mutableIntStateOf(0) }
    val isLyricsMode = isLandscape || lyricsPagerState.currentPage == 1 || lyricsPagerState.targetPage == 1
    val controlsHidden = rememberLyricsControlsHidden(
        lyricsMode = isLyricsMode,
        isPlaying = state.isPlaying,
        trackId = track?.id,
        interactionEpoch = lyricsInteractionEpoch,
        isModalOpen = showQueue || showPlaylists,
    )
    val controlsVisible = !controlsHidden
    val onLyricsInteraction: () -> Unit = { lyricsInteractionEpoch++ }

    PredictiveBackHandler(enabled = !showQueue && !showPlaylists) { events ->
        if (lyricsPagerState.currentPage == 1) {
            // Back from lyrics returns to Now Playing instead of dismissing the player sheet.
            events.collect { }
            lyricsPagerState.animateScrollToPage(0)
        } else {
            val sharedClose = transitionCoordinator?.startInteractiveClosing() == true
            try {
                events.collect { event ->
                    if (sharedClose) {
                        transitionCoordinator?.updateInteractiveCloseProgress(event.progress)
                    }
                }
                onDismiss()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                if (sharedClose) transitionCoordinator?.cancelInteractiveClosing()
                throw cancelled
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = sheetContentAlpha },
    ) {
        Box(Modifier.fillMaxSize().nowPlayingTransitionBackgroundVisibility()) {
            MiuixNowPlayingBackground(
                track = track,
                isPlaying = state.isPlaying,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Box(Modifier.fillMaxSize()) {
            if (isLandscape) {
                MiuixLandscapeContent(
                    playerViewModel = playerViewModel,
                    state = state,
                    track = track,
                    navigationDirection = navigationDirection,
                    pendingCarouselIndex = pendingCarouselIndex,
                    strings = strings,
                    controlsVisible = controlsVisible,
                    onLyricsInteraction = onLyricsInteraction,
                    onDismiss = onDismiss,
                    onShowQueueChange = { showQueue = it },
                    onShowPlaylistsChange = { showPlaylists = it },
                )
            } else {
                MiuixPortraitNowPlayingContent(
                    playerViewModel = playerViewModel,
                    state = state,
                    navigationDirection = navigationDirection,
                    pendingCarouselIndex = pendingCarouselIndex,
                    strings = strings,
                    lyricsPagerState = lyricsPagerState,
                    controlsVisible = controlsVisible,
                    onLyricsInteraction = onLyricsInteraction,
                    onDismiss = onDismiss,
                    onShowQueueChange = { showQueue = it },
                    onShowPlaylistsChange = { showPlaylists = it },
                )
            }
        }

        if (showQueue) {
            QueueDrawer(playerViewModel = playerViewModel, useMiuix = true, onDismiss = { showQueue = false })
        }

        if (showPlaylists) {
            AddToPlaylistDrawer(track?.id ?: -1L, track, playerViewModel, { showPlaylists = false }, strings)
        }
    }
}


@Composable
private fun MiuixPortraitNowPlayingContent(
    playerViewModel: PlayerViewModel,
    state: dev.shephard.player.player.PlayerUiState,
    navigationDirection: Int,
    pendingCarouselIndex: Int?,
    strings: dev.shephard.player.ui.i18n.Strings,
    lyricsPagerState: androidx.compose.foundation.pager.PagerState,
    controlsVisible: Boolean,
    onLyricsInteraction: () -> Unit,
    onDismiss: () -> Unit,
    onShowQueueChange: (Boolean) -> Unit,
    onShowPlaylistsChange: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
    ) {
        MiuixNowPlayingHeader(
            state = state,
            strings = strings,
            onDismiss = onDismiss,
            onShowQueue = { onLyricsInteraction(); onShowQueueChange(true) },
        )
        MiuixNowPlayingPageTabs(
            currentPage = lyricsPagerState.currentPage,
            nowPlayingLabel = strings.nowPlaying,
            lyricsLabel = strings.lyrics,
            onPageSelected = { page ->
                onLyricsInteraction()
                scope.launch { lyricsPagerState.animateScrollToPage(page) }
            },
        )
        androidx.compose.foundation.pager.HorizontalPager(
            state = lyricsPagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            beyondViewportPageCount = 0,
        ) { page ->
            if (page == 0) {
                MiuixPortraitPlayerPage(
                    playerViewModel = playerViewModel,
                    state = state,
                    navigationDirection = navigationDirection,
                    pendingCarouselIndex = pendingCarouselIndex,
                    strings = strings,
                    controlsVisible = controlsVisible,
                    onLyricsInteraction = onLyricsInteraction,
                    onShowPlaylistsChange = onShowPlaylistsChange,
                    onShowLyrics = {
                        onLyricsInteraction()
                        scope.launch { lyricsPagerState.animateScrollToPage(1) }
                    },
                )
            } else {
                FullScreenLyricsExperience(
                    playerViewModel = playerViewModel,
                    useMiuix = true,
                    modifier = Modifier.fillMaxSize(),
                    contentTopInset = 6.dp,
                    contentBottomInset = 18.dp,
                    onUserInteraction = onLyricsInteraction,
                )
            }
        }
    }
}

@Composable
private fun MiuixLandscapeContent(
    playerViewModel: PlayerViewModel,
    state: dev.shephard.player.player.PlayerUiState,
    track: AudioTrack?,
    navigationDirection: Int,
    pendingCarouselIndex: Int?,
    strings: dev.shephard.player.ui.i18n.Strings,
    controlsVisible: Boolean,
    onLyricsInteraction: () -> Unit,
    onDismiss: () -> Unit,
    onShowQueueChange: (Boolean) -> Unit,
    onShowPlaylistsChange: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
    ) {
        MiuixNowPlayingHeader(
            state = state,
            strings = strings,
            onDismiss = onDismiss,
            onShowQueue = { onLyricsInteraction(); onShowQueueChange(true) },
        )
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiuixLandscapePlayerPane(
                playerViewModel = playerViewModel,
                state = state,
                track = track,
                navigationDirection = navigationDirection,
                pendingCarouselIndex = pendingCarouselIndex,
                strings = strings,
                controlsVisible = controlsVisible,
                onLyricsInteraction = onLyricsInteraction,
                onShowPlaylistsChange = onShowPlaylistsChange,
                modifier = Modifier.weight(0.56f).fillMaxHeight(),
            )
            Spacer(Modifier.width(14.dp))
            Box(
                modifier = Modifier
                    .weight(0.44f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color.Black.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                MiuixEmbeddedLyrics(
                    playerViewModel = playerViewModel,
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                    foreground = Color.White,
                    titleStyle = MiuixAppTheme.typography.titleMedium,
                    baseTextStyle = MiuixAppTheme.typography.bodyMedium,
                    navigationDirection = navigationDirection,
                    onUserInteraction = onLyricsInteraction,
                )
            }
        }
    }
}

@Composable
private fun MiuixPortraitPlayerPage(
    playerViewModel: PlayerViewModel,
    state: dev.shephard.player.player.PlayerUiState,
    navigationDirection: Int,
    pendingCarouselIndex: Int?,
    strings: dev.shephard.player.ui.i18n.Strings,
    controlsVisible: Boolean,
    onLyricsInteraction: () -> Unit,
    onShowPlaylistsChange: (Boolean) -> Unit,
    onShowLyrics: () -> Unit,
) {
    val track = state.currentTrack
    val trackId = track?.id ?: -1L
    val isLiked = trackId > 0L && trackId in state.likedSongIds
    val isRemixed by playerViewModel.isRemixed.collectAsState()
    val foreground = Color.White
    val accent = MiuixAppTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val artSide = minOf((maxWidth - 8.dp).coerceAtLeast(140.dp), 360.dp)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (state.queue.isNotEmpty()) {
                    dev.shephard.player.ui.components.AlbumCarousel(
                        queue = state.queue,
                        currentIndex = state.currentQueueIndex,
                        requestedIndex = pendingCarouselIndex,
                        isPlaying = state.isPlaying,
                        onSongSelected = playerViewModel::playQueueItemAbsolute,
                        modifier = Modifier.size(artSide),
                        placeholderColor = MiuixAppTheme.colorScheme.surfaceVariant,
                        placeholderContentColor = accent,
                        coverCornerRadius = NowPlayingCoverCornerRadius,
                        currentCoverModifier = Modifier.nowPlayingTransitionTarget(
                            NowPlayingTransitionElement.Cover,
                            cornerRadius = NowPlayingCoverCornerRadius,
                        ),
                    )
                } else {
                    Box(
                        modifier = Modifier.size(artSide)
                            .clip(RoundedCornerShape(NowPlayingCoverCornerRadius))
                            .background(MiuixAppTheme.colorScheme.surfaceVariant)
                            .nowPlayingTransitionTarget(NowPlayingTransitionElement.Cover, NowPlayingCoverCornerRadius),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.MusicNote, null, tint = accent, modifier = Modifier.size(56.dp))
                    }
                }
            }
        }

        androidx.compose.animation.AnimatedContent(
            targetState = track,
            modifier = Modifier.fillMaxWidth(),
            transitionSpec = { landscapeTrackTransition(navigationDirection) },
            label = "miuixGlowTrackMetadata",
        ) { current ->
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = current?.title.orEmpty(),
                    style = MiuixAppTheme.typography.titleLarge.copy(fontSize = 25.sp),
                    fontWeight = FontWeight.Bold,
                    color = foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().nowPlayingTransitionTarget(NowPlayingTransitionElement.Title),
                )
                Text(
                    text = current?.artist.orEmpty(),
                    style = MiuixAppTheme.typography.bodyLarge,
                    color = foreground.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().nowPlayingTransitionTarget(NowPlayingTransitionElement.Artist),
                )
                current?.album?.takeIf { it.isNotBlank() }?.let { album ->
                    Text(
                        text = album,
                        style = MiuixAppTheme.typography.bodySmall,
                        color = foreground.copy(alpha = 0.56f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }

        NowPlayingControlTier(controlsVisible, travelDistance = 54.dp, modifier = Modifier.fillMaxWidth()) {
            SeekBarRow(
                playerViewModel = playerViewModel,
                transitionModifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Progress),
                onInteraction = onLyricsInteraction,
            )
        }

        NowPlayingControlTier(controlsVisible, travelDistance = 112.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixRoundActionButton(
                    icon = Icons.Filled.SkipPrevious,
                    description = strings.previous,
                    size = 58.dp,
                    cornerRadius = 29.dp,
                    modifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Previous, 29.dp),
                    onClick = { onLyricsInteraction(); playerViewModel.skipToPrevious() },
                )
                Box(
                    modifier = Modifier.size(78.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .nowPlayingTransitionTarget(NowPlayingTransitionElement.PlayPause, 39.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixPlayPauseButton(
                        isPlaying = state.isPlaying,
                        onClick = { onLyricsInteraction(); playerViewModel.togglePlayPause() },
                        playDescription = strings.play,
                        pauseDescription = strings.pause,
                        tint = MiuixAppTheme.colorScheme.onPrimary,
                        buttonSize = 78.dp,
                        iconSize = 38.dp,
                    )
                }
                MiuixRoundActionButton(
                    icon = Icons.Filled.SkipNext,
                    description = strings.next,
                    size = 58.dp,
                    cornerRadius = 29.dp,
                    modifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Next, 29.dp),
                    onClick = { onLyricsInteraction(); playerViewModel.skipToNext() },
                )
            }
        }

        NowPlayingControlTier(controlsVisible, travelDistance = 70.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixRoundActionButton(
                    icon = Icons.Filled.Shuffle,
                    description = strings.shuffle,
                    selected = isRemixed,
                    onClick = { onLyricsInteraction(); playerViewModel.remixQueue() },
                )
                MiuixRoundActionButton(
                    icon = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    description = strings.repeat,
                    selected = state.repeatMode != RepeatMode.OFF,
                    onClick = { onLyricsInteraction(); playerViewModel.cycleRepeatMode() },
                )
                MiuixLikeActionButton(
                    liked = isLiked,
                    description = if (isLiked) strings.likedSongs else strings.addToPlaylist,
                    onClick = {
                        onLyricsInteraction()
                        if (trackId > 0L) playerViewModel.toggleLike(trackId)
                    },
                    onLongClick = {
                        onLyricsInteraction()
                        onShowPlaylistsChange(true)
                    },
                )
                MiuixRoundActionButton(
                    icon = Icons.Filled.MusicNote,
                    description = strings.lyrics,
                    onClick = onShowLyrics,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun MiuixLandscapePlayerPane(
    playerViewModel: PlayerViewModel,
    state: dev.shephard.player.player.PlayerUiState,
    track: AudioTrack?,
    navigationDirection: Int,
    pendingCarouselIndex: Int?,
    strings: dev.shephard.player.ui.i18n.Strings,
    controlsVisible: Boolean,
    onLyricsInteraction: () -> Unit,
    onShowPlaylistsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRemixed by playerViewModel.isRemixed.collectAsState()
    val trackId = track?.id ?: -1L
    val isLiked = trackId > 0L && trackId in state.likedSongIds
    val accent = MiuixAppTheme.colorScheme.primary

    Column(
        modifier = modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val artSide = minOf(180.dp, maxWidth * 0.44f, maxHeight * 0.52f).coerceAtLeast(96.dp)
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.queue.isNotEmpty()) {
                    dev.shephard.player.ui.components.AlbumCarousel(
                        queue = state.queue,
                        currentIndex = state.currentQueueIndex,
                        requestedIndex = pendingCarouselIndex,
                        isPlaying = state.isPlaying,
                        onSongSelected = playerViewModel::playQueueItemAbsolute,
                        modifier = Modifier.size(artSide),
                        placeholderColor = MiuixAppTheme.colorScheme.surfaceVariant,
                        placeholderContentColor = accent,
                        coverCornerRadius = NowPlayingCoverCornerRadius,
                        currentCoverModifier = Modifier.nowPlayingTransitionTarget(
                            NowPlayingTransitionElement.Cover,
                            cornerRadius = NowPlayingCoverCornerRadius,
                        ),
                    )
                } else {
                    Box(
                        Modifier.size(artSide).clip(RoundedCornerShape(NowPlayingCoverCornerRadius))
                            .background(MiuixAppTheme.colorScheme.surfaceVariant)
                            .nowPlayingTransitionTarget(NowPlayingTransitionElement.Cover, NowPlayingCoverCornerRadius),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.MusicNote, null, tint = accent, modifier = Modifier.size(42.dp)) }
                }
                Spacer(Modifier.width(14.dp))
                androidx.compose.animation.AnimatedContent(
                    targetState = track,
                    modifier = Modifier.weight(1f),
                    transitionSpec = { landscapeTrackTransition(navigationDirection) },
                    label = "miuixGlowLandscapeMetadata",
                ) { current ->
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = current?.title.orEmpty(),
                            style = MiuixAppTheme.typography.titleLarge.copy(fontSize = 22.sp),
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().nowPlayingTransitionTarget(NowPlayingTransitionElement.Title),
                        )
                        Text(
                            text = current?.artist.orEmpty(),
                            style = MiuixAppTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.74f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().nowPlayingTransitionTarget(NowPlayingTransitionElement.Artist),
                        )
                        current?.album?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MiuixAppTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        NowPlayingControlTier(controlsVisible, travelDistance = 42.dp, modifier = Modifier.fillMaxWidth()) {
            SeekBarRow(
                playerViewModel = playerViewModel,
                compact = true,
                transitionModifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Progress),
                onInteraction = onLyricsInteraction,
            )
        }
        NowPlayingControlTier(controlsVisible, travelDistance = 72.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixRoundActionButton(
                    icon = Icons.Filled.Shuffle,
                    description = strings.shuffle,
                    selected = isRemixed,
                    size = 42.dp,
                    cornerRadius = 16.dp,
                    onClick = { onLyricsInteraction(); playerViewModel.remixQueue() },
                )
                MiuixRoundActionButton(
                    icon = Icons.Filled.SkipPrevious,
                    description = strings.previous,
                    size = 48.dp,
                    cornerRadius = 18.dp,
                    modifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Previous, 18.dp),
                    onClick = { onLyricsInteraction(); playerViewModel.skipToPrevious() },
                )
                Box(
                    modifier = Modifier.size(60.dp).clip(RoundedCornerShape(22.dp)).background(accent)
                        .nowPlayingTransitionTarget(NowPlayingTransitionElement.PlayPause, 22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixPlayPauseButton(
                        isPlaying = state.isPlaying,
                        onClick = { onLyricsInteraction(); playerViewModel.togglePlayPause() },
                        playDescription = strings.play,
                        pauseDescription = strings.pause,
                        tint = MiuixAppTheme.colorScheme.onPrimary,
                        buttonSize = 60.dp,
                        iconSize = 30.dp,
                    )
                }
                MiuixRoundActionButton(
                    icon = Icons.Filled.SkipNext,
                    description = strings.next,
                    size = 48.dp,
                    cornerRadius = 18.dp,
                    modifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Next, 18.dp),
                    onClick = { onLyricsInteraction(); playerViewModel.skipToNext() },
                )
                MiuixRoundActionButton(
                    icon = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    description = strings.repeat,
                    selected = state.repeatMode != RepeatMode.OFF,
                    size = 42.dp,
                    cornerRadius = 16.dp,
                    onClick = { onLyricsInteraction(); playerViewModel.cycleRepeatMode() },
                )
            }
        }
        NowPlayingControlTier(controlsVisible, travelDistance = 48.dp, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                MiuixLikeActionButton(
                    liked = isLiked,
                    description = if (isLiked) strings.likedSongs else strings.addToPlaylist,
                    onClick = {
                        onLyricsInteraction()
                        if (trackId > 0L) playerViewModel.toggleLike(trackId)
                    },
                    onLongClick = { onLyricsInteraction(); onShowPlaylistsChange(true) },
                )
            }
        }
    }
}

@Composable
private fun MiuixNowPlayingHeader(
    state: dev.shephard.player.player.PlayerUiState,
    strings: dev.shephard.player.ui.i18n.Strings,
    onDismiss: () -> Unit,
    onShowQueue: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BouncyIconButton(
            onClick = onDismiss,
            icon = Icons.Filled.KeyboardArrowDown,
            contentDescription = strings.close,
            tint = Color.White,
            backgroundColor = Color.White.copy(alpha = 0.12f),
            iconSize = 25.dp,
        )
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                strings.nowPlaying,
                style = MiuixAppTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
            )
            state.currentPlaylistName?.let { playlist ->
                Text(
                    playlist,
                    style = MiuixAppTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.66f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        BouncyIconButton(
            onClick = onShowQueue,
            icon = Icons.AutoMirrored.Filled.QueueMusic,
            contentDescription = strings.queue,
            tint = Color.White,
            backgroundColor = Color.White.copy(alpha = 0.12f),
            iconSize = 22.dp,
        )
    }
}

@Composable
private fun MiuixNowPlayingPageTabs(
    currentPage: Int,
    nowPlayingLabel: String,
    lyricsLabel: String,
    onPageSelected: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(nowPlayingLabel, lyricsLabel).forEachIndexed { page, label ->
            val selected = page == currentPage
            Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                    .background(if (selected) MiuixAppTheme.colorScheme.primary.copy(alpha = 0.70f) else Color.Transparent)
                    .clickable { onPageSelected(page) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MiuixAppTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MiuixRoundActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 50.dp,
    cornerRadius: androidx.compose.ui.unit.Dp = 24.dp,
    selected: Boolean = false,
) {
    val accent = MiuixAppTheme.colorScheme.primary
    Box(
        modifier = Modifier.size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (selected) accent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f))
            .then(modifier)
            .bounceClick(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White.copy(alpha = if (selected) 1f else 0.86f),
            modifier = Modifier.size(if (size < 48.dp) 20.dp else 23.dp),
        )
    }
}

@Composable
private fun MiuixLikeActionButton(
    liked: Boolean,
    description: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Box(
        modifier = Modifier.size(50.dp).clip(RoundedCornerShape(18.dp))
            .background(if (liked) MiuixAppTheme.colorScheme.primary.copy(alpha = 0.46f) else Color.White.copy(alpha = 0.12f))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = description,
            tint = if (liked) Color.White else Color.White.copy(alpha = 0.86f),
            modifier = Modifier.size(22.dp),
        )
    }
}


@Composable
internal fun MiuixEmbeddedLyrics(
    playerViewModel: PlayerViewModel,
    state: dev.shephard.player.player.PlayerUiState,
    modifier: Modifier = Modifier,
    foreground: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.White,
    titleStyle: androidx.compose.ui.text.TextStyle? = null,
    baseTextStyle: androidx.compose.ui.text.TextStyle? = null,
    navigationDirection: Int = 1,
    useMiuixLyricsEffect: Boolean = true,
    onUserInteraction: () -> Unit = {},
) {
    // Animate the complete lyrics snapshot by track id. Lyrics/loading updates for the same track
    // replace its content in place, while track changes reuse Now Playing's directional transition.
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        transitionSpec = { landscapeTrackTransition(navigationDirection) },
        contentKey = { it.currentTrack?.id },
        label = "landscapeLyricsTrackTransition",
    ) { lyricsState ->
        MiuixEmbeddedLyricsContent(
            playerViewModel = playerViewModel,
            state = lyricsState,
            modifier = Modifier.fillMaxSize(),
            foreground = foreground,
            titleStyle = titleStyle,
            baseTextStyle = baseTextStyle,
            useMiuixLyricsEffect = useMiuixLyricsEffect,
            onUserInteraction = onUserInteraction,
        )
    }
}

@Composable
private fun MiuixEmbeddedLyricsContent(
    playerViewModel: PlayerViewModel,
    state: dev.shephard.player.player.PlayerUiState,
    modifier: Modifier,
    foreground: androidx.compose.ui.graphics.Color,
    titleStyle: androidx.compose.ui.text.TextStyle?,
    baseTextStyle: androidx.compose.ui.text.TextStyle?,
    useMiuixLyricsEffect: Boolean,
    onUserInteraction: () -> Unit,
) {
    // Yatay mod artık dikeyle birebir aynı animasyonlar — kart kaldırıldı, dik çizgi ile bölünmüş
    val progress by playerViewModel.progress.collectAsState()
    val syncOffsetMs by playerViewModel.lyricsSyncOffsetMs.collectAsState()
    val synced = state.syncedLyrics
    val plain = state.lyrics
    val textStyle = baseTextStyle ?: MiuixAppTheme.typography.bodyMedium
    val primary = MiuixAppTheme.colorScheme.primary
    val isPlaying = state.isPlaying
    // Miuix keeps the supplied white foreground over its Now Playing ambient artwork.
    val fg = foreground
    val lyricsListState = rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    var positionedInitialActiveLine by remember(state.currentTrack?.id) { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember(context) { dev.shephard.player.player.PreferencesManager(context) }
    val blurEnabled by preferences.lyricsBackgroundBlurEnabled.collectAsState(initial = true)
    LaunchedEffect(lyricsListState) {
        lyricsListState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) onUserInteraction()
        }
    }

    val hasWordSync = remember(synced) { synced.any { it.words.isNotEmpty() } }
    val smoothPositionMs = rememberSmoothLyricsPosition(
        positionMs = progress.positionMs,
        isPlaying = isPlaying,
        enabled = synced.isNotEmpty(),
        frameAccurate = hasWordSync,
        trackId = state.currentTrack?.id,
    )
    val activeIndex by remember(synced, syncOffsetMs) {
        androidx.compose.runtime.derivedStateOf {
            if (synced.isEmpty()) -1 else {
                var low = 0
                var high = synced.lastIndex
                val pos = smoothPositionMs.longValue - syncOffsetMs
                while (low <= high) {
                    val mid = (low + high).ushr(1)
                    if (synced[mid].timeMs <= pos) low = mid + 1 else high = mid - 1
                }
                high
            }
        }
    }
    LaunchedEffect(state.currentTrack?.id, activeIndex) {
        if (synced.isNotEmpty() && activeIndex >= 0) {
            try {
                // Lyrics may arrive before the lazy list has completed its first measure. Wait for
                // its viewport so the initial active line can be positioned immediately, not after
                // a stale/zero-height scroll attempt.
                while (lyricsListState.layoutInfo.viewportSize.height == 0) {
                    androidx.compose.runtime.withFrameNanos { }
                }
                val layoutInfo = lyricsListState.layoutInfo
                val viewportHeight = layoutInfo.viewportSize.height
                val targetIndex = activeIndex.coerceIn(synced.indices)
                val visible = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
                val itemHeight = visible?.size ?: run {
                    val textWidthPx = (layoutInfo.viewportSize.width - with(density) { (LyricLineHorizontalPadding * 2).toPx() }).toInt().coerceAtLeast(1)
                    textMeasurer.measure(
                        text = synced[targetIndex].text,
                        style = lyricLineLayoutStyle(textStyle, enlarge = true),
                        constraints = androidx.compose.ui.unit.Constraints(maxWidth = textWidthPx),
                    ).size.height + with(density) { (LyricLineVerticalPadding * 2).toPx() }.toInt()
                }
                val desiredOffset = viewportHeight * LyricAnchorFraction - itemHeight / 2f - layoutInfo.beforeContentPadding
                if (!positionedInitialActiveLine) {
                    lyricsListState.scrollToItem(index = targetIndex, scrollOffset = -desiredOffset.toInt())
                    positionedInitialActiveLine = true
                } else if (visible != null) {
                    lyricsListState.animateScrollBy(visible.offset - desiredOffset, animationSpec = androidx.compose.animation.core.tween(LyricMoveDurationMs, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                } else {
                    lyricsListState.animateScrollToItem(index = targetIndex, scrollOffset = -desiredOffset.toInt())
                }
            } catch (_: Exception) {}
        }
    }

    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onUserInteraction,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = dev.shephard.player.ui.i18n.LocalStrings.current.lyrics,
            style = (titleStyle ?: MiuixAppTheme.typography.titleMedium),
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (synced.isNotEmpty()) {
                LazyColumn(
                    state = lyricsListState,
                    modifier = Modifier.fillMaxSize().padding(top = 4.dp),
                    contentPadding = PaddingValues(top = 28.dp, bottom = 26.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    itemsIndexed(synced, key = { index, line -> "${line.timeMs}_$index" }) { index, line ->
                        val isActive = index == activeIndex
                        val distance = if (activeIndex < 0) 0 else kotlin.math.abs(index - activeIndex)
                        val lineBlur = if (useMiuixLyricsEffect && blurEnabled && activeIndex >= 0) kotlin.math.min(10f, distance * (MiuixLyricBlurStrength / 24f)).dp else 0.dp
                        val lyricPositionMs = smoothPositionMs.longValue - syncOffsetMs
                        val wordTimingStarted = line.words.firstOrNull()?.let { lyricPositionMs >= it.startMs } ?: true
                        val scaleLineActive = isActive && wordTimingStarted
                        val activeAmount by androidx.compose.animation.core.animateFloatAsState(targetValue = if (scaleLineActive) 1f else 0f, animationSpec = androidx.compose.animation.core.tween(LyricMoveDurationMs, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "lyricLineSizeH")
                        val animatedBlur by androidx.compose.animation.core.animateDpAsState(targetValue = lineBlur, animationSpec = androidx.compose.animation.core.tween(LyricMoveDurationMs), label = "lyricLineBlurH")
                        val fg = foreground
                        val karaoke = isActive && line.words.isNotEmpty()
                        val targetColor = when {
                            karaoke -> fg.copy(alpha = 0.45f)
                            isActive -> fg
                            useMiuixLyricsEffect && index < activeIndex && line.words.isNotEmpty() && distance <= 2 -> fg.copy(alpha = 0.90f)
                            useMiuixLyricsEffect && distance > 3 -> fg.copy(alpha = 0.40f)
                            useMiuixLyricsEffect -> fg.copy(alpha = 0.72f)
                            else -> fg
                        }
                        val targetFadeAlpha = if (!useMiuixLyricsEffect && blurEnabled && activeIndex >= 0 && !isActive) {
                            when {
                                index < activeIndex && line.words.isNotEmpty() && distance <= 2 -> 0.90f
                                distance > 3 -> 0.40f
                                else -> 0.72f
                            }
                        } else 1f
                        val animatedFadeAlpha by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = targetFadeAlpha,
                            animationSpec = androidx.compose.animation.core.tween(LyricMoveDurationMs),
                            label = "lyricLineFadeH",
                        )
                        val animatedColor by androidx.compose.animation.animateColorAsState(targetValue = targetColor, animationSpec = androidx.compose.animation.core.tween(LyricMoveDurationMs), label = "lyricLineColorH")
                        val lineSlideOffset by androidx.compose.animation.core.animateDpAsState(targetValue = if (isActive) 0.dp else if (distance == 1) 4.dp else 0.dp, animationSpec = androidx.compose.animation.core.tween(380, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "lineSlideH")
                        androidx.compose.foundation.layout.Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable {
                                onUserInteraction()
                                playerViewModel.seekTo((line.timeMs + syncOffsetMs).coerceAtLeast(0))
                            }.graphicsLayer {
                                val scale = LyricInactiveScale + (1f - LyricInactiveScale) * activeAmount
                                scaleX = scale; scaleY = scale
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                                translationY += lineSlideOffset.toPx() * (if (index < activeIndex) -1f else 1f)
                                alpha = animatedFadeAlpha
                            }.then(if (useMiuixLyricsEffect) Modifier.blur(animatedBlur) else Modifier)
                                .padding(horizontal = LyricLineHorizontalPadding, vertical = LyricLineVerticalPadding),
                        ) {
                            androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxWidth()) {
                                SyncedLyricText(
                                    text = line.text,
                                    modifier = Modifier.fillMaxWidth(),
                                    style = lyricLineLayoutStyle(textStyle, enlarge = true).copy(color = animatedColor),
                                    karaokeLine = if (karaoke) line else null,
                                    positionMs = smoothPositionMs.longValue - syncOffsetMs,
                                    karaokeColor = fg,
                                )
                            }
                            if (!line.translation.isNullOrBlank()) {
                                SyncedLyricText(
                                    text = line.translation,
                                    modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
                                    style = textStyle.copy(
                                        color = animatedColor.copy(alpha = animatedColor.alpha * .78f),
                                        fontSize = 20.sp,
                                        lineHeight = 28.sp,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Left,
                                    ),
                                    karaokeLine = null,
                                    positionMs = smoothPositionMs.longValue - syncOffsetMs,
                                    karaokeColor = fg,
                                )
                            }
                        }
                    }
                }
            } else if (plain.isNotEmpty()) {
                LazyColumn(state = lyricsListState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(plain.size) { idx -> Text(text = plain[idx], style = textStyle.copy(color = fg.copy(alpha = 0.82f), fontSize = 18.sp, lineHeight = 26.sp), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
                }
            } else if (state.lyricsLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.layout.Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        dev.shephard.player.ui.components.RefreshLoadingIndicator(
                            useMiuix = true,
                            modifier = Modifier.size(72.dp),
                        )
                        if (state.lyricsAutoSearchLoading) {
                            Text(
                                dev.shephard.player.ui.i18n.LocalStrings.current.lyricsSearching,
                                color = fg.copy(alpha = 0.75f),
                                style = textStyle,
                            )
                        }
                    }
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = primary.copy(alpha = 0.75f),
                            modifier = Modifier.size(40.dp),
                        )
                        Text(
                            dev.shephard.player.ui.i18n.LocalStrings.current.noLyricsFound,
                            color = fg.copy(alpha = 0.55f),
                            style = textStyle,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeekBarRow(
    playerViewModel: PlayerViewModel,
    compact: Boolean = false,
    transitionModifier: Modifier = Modifier,
    onInteraction: () -> Unit = {},
) {
    val progress by playerViewModel.progress.collectAsState()
    val state by playerViewModel.uiState.collectAsState()
    val smoothFraction = dev.shephard.player.ui.components.rememberSmoothProgressFraction(
    positionMs = progress.positionMs,
    durationMs = progress.durationMs,
    isPlaying = state.isPlaying
)
    var seekFraction by remember { mutableStateOf<Float?>(null) }
    androidx.compose.runtime.LaunchedEffect(smoothFraction, progress.durationMs) {
        val held = seekFraction ?: return@LaunchedEffect
        if (kotlin.math.abs(held - smoothFraction) < 0.03f || kotlin.math.abs(held - smoothFraction) > 0.1f) {
            seekFraction = null
        }
    }
    val horizontalInset = if (compact) 28.dp else 22.dp
    Column(modifier = Modifier.fillMaxWidth()) {
        MinimalSeekBar(
        progress = seekFraction ?: smoothFraction,
        onSeekPreview = { fraction ->
            onInteraction()
            seekFraction = fraction
            if (progress.durationMs > 0) playerViewModel.onSeekPreview((fraction * progress.durationMs).toLong())
        },
        onSeekFinished = { fraction ->
            onInteraction()
            seekFraction = fraction
            if (progress.durationMs > 0) playerViewModel.onSeekCommit((fraction * progress.durationMs).toLong())
        },
        modifier = Modifier.padding(horizontal = horizontalInset).then(transitionModifier),
        trackHeight = if (compact) 4.dp else 6.dp,
        expandOnPress = true,
        activeColor = Color.White,
        inactiveColor = Color.White.copy(alpha = 0.3f)
    )
        Row(
        modifier = Modifier.fillMaxWidth().padding(top = if (compact) 0.dp else 6.dp, start = horizontalInset, end = horizontalInset),
        horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
            formatMillis(if (seekFraction != null) (seekFraction!! * progress.durationMs).toLong() else progress.positionMs),
            style = if (compact) MiuixAppTheme.typography.labelSmall else MiuixAppTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.75f)
        )
            Text(
            formatMillis(progress.durationMs),
            style = if (compact) MiuixAppTheme.typography.labelSmall else MiuixAppTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.75f)
        )
        }
    }
}

@Composable
internal fun AddToPlaylistDrawer(
trackId: Long,
track: AudioTrack?,
playerViewModel: PlayerViewModel,
onDismiss: () -> Unit,
strings: dev.shephard.player.ui.i18n.Strings
) {
    val context = LocalContext.current
    val prefs = remember { PreferencesManager(context) }
    val json by prefs.playlistsJson.collectAsState(initial = "[]")
    val playlists = remember(json) { parsePlaylists(json) }
    val likedJson by prefs.likedSongIds.collectAsState(initial = "[]")
    val likedIds = remember(likedJson) {
        try { org.json.JSONArray(likedJson).let { arr -> (0 until arr.length()).map { arr.getLong(it) } } }
        catch (_: Exception) { emptyList() }
    }
    val isLiked = likedIds.contains(trackId)
    val visiblePlaylists = remember(playlists) { playlists.filterNot { it.isSystem } }
    val togglePlaylist: (LocalPlaylist) -> Unit = { playlist ->
        playerViewModel.viewModelScope.launch {
            try {
                prefs.updatePlaylistsJson { json ->
                    updatePlaylistMembership(json, playlist.name, playlist.createdAt, listOf(trackId), "toggle")
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                android.widget.Toast.makeText(context, strings.actionFailed, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    MiuixDrawer(
    onDismissRequest = onDismiss,
    ) {
        val card = dev.shephard.player.ui.components.miuixDrawerCardColor()
        Column(
        modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp)
        .fillMaxHeight(0.62f)
        ) {
            Text(strings.addToPlaylist, style = MiuixAppTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            LazyColumn(
            modifier = Modifier
            .weight(1f)
            .overScrollVertical(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {

                item {
                    Row(
                    modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(card)
                    .clickable { playerViewModel.toggleLike(trackId) }
                    .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))
                        .background(MiuixAppTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Favorite, null, tint = MiuixAppTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.likedSongs, fontWeight = FontWeight.SemiBold)
                            Text("${likedIds.size} ${strings.trackCount}", style = MiuixAppTheme.typography.bodySmall, color = MiuixAppTheme.colorScheme.onSurfaceVariant)
                        }
                        Box(
                        modifier = Modifier.size(32.dp).clip(CircleShape)
                        .background(if (isLiked) MiuixAppTheme.colorScheme.primary.copy(alpha = 0.18f) else MiuixAppTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center
                        ) {
                            Icon(
                            imageVector = if (isLiked) Icons.Filled.Check else Icons.Filled.Add,
                            contentDescription = null,
                            tint = if (isLiked) MiuixAppTheme.colorScheme.primary else MiuixAppTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        }
                    }
                }

                itemsIndexed(visiblePlaylists) { _, pl ->
                    val containsTrack = pl.trackIds.contains(trackId)
                    Row(
                    modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(card)
                    .clickable { togglePlaylist(pl) }
                    .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pl.name, fontWeight = FontWeight.SemiBold)
                            Text("${pl.trackIds.size} ${strings.trackCount}", style = MiuixAppTheme.typography.bodySmall, color = MiuixAppTheme.colorScheme.onSurfaceVariant)
                        }
                        Box(
                        modifier = Modifier.size(32.dp).clip(CircleShape)
                        .background(if (containsTrack) MiuixAppTheme.colorScheme.primary.copy(alpha = 0.18f) else MiuixAppTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center
                        ) {
                            Icon(
                            imageVector = if (containsTrack) Icons.Filled.Check else Icons.Filled.Add,
                            contentDescription = null,
                            tint = if (containsTrack) MiuixAppTheme.colorScheme.primary else MiuixAppTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun QueueList(
queue: List<AudioTrack>,
currentTrackId: Long?,
onMove: (from: Int, to: Int) -> Unit,
onPlay: (index: Int) -> Unit,
onPlayNext: (index: Int) -> Unit = {},
onRemove: (index: Int) -> Unit,
strings: dev.shephard.player.ui.i18n.Strings
) {
    val currentStartIndex = remember(queue, currentTrackId) {
        queue.indexOfFirst { it.id == currentTrackId }.coerceAtLeast(0)
    }

    val items = remember { mutableStateListOf<AudioTrack>() }
    LaunchedEffect(queue, currentStartIndex) {
        if (items.map { it.id } != queue.drop(currentStartIndex).map { it.id }) {
            items.clear()
            items.addAll(queue.drop(currentStartIndex))
        }
    }

    val listState = rememberLazyListState()
    var dragInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val reorderableState = rememberReorderableLazyListState(
    lazyListState = listState
    ) { from, to ->
        val currentDragInfo = dragInfo
        dragInfo = if (currentDragInfo == null) {
            from.index to to.index
        } else {
            currentDragInfo.first to to.index
        }
        items.add(to.index, items.removeAt(from.index))
    }
    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging) {
            dragInfo?.let { (from, to) ->
                dragInfo = null
                if (from == to) return@LaunchedEffect
                val fromInQueue = from + currentStartIndex
                val toInQueue = to + currentStartIndex
                if (fromInQueue != toInQueue) onMove(fromInQueue, toInQueue)
            }
        }
    }

    Column(
    modifier = Modifier
    .fillMaxWidth()
    .fillMaxHeight(0.66f)
    .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
        text = strings.queue,
        style = MiuixAppTheme.typography.titleMedium,
        color = MiuixAppTheme.colorScheme.onBackground,
        modifier = Modifier.padding(bottom = 8.dp)
    )
        LazyColumn(
        state = listState,
        modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
        .overScrollVertical(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            itemsIndexed(items, key = { _, t -> t.id }) { index, track ->
                ReorderableItem(
                state = reorderableState,
                key = track.id
                ) { isDragging ->
                    QueueTrackItem(
                    track = track,
                    isPlaying = track.id == currentTrackId,
                    isDragged = isDragging,
                    onPlay = { onPlay(index) },
                    onPlayNext = { onPlayNext(index) },
                    onRemove = { onRemove(index) },
                    dragHandleModifier = Modifier.draggableHandle()
                )
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun QueueTrackItem(
track: AudioTrack,
isPlaying: Boolean,
isDragged: Boolean,
onPlay: () -> Unit,
onPlayNext: () -> Unit,
onRemove: () -> Unit,
dragHandleModifier: Modifier,
) {
    val strings = LocalStrings.current
    val duration = remember(track.id) { track.formattedDuration() }
    val rowShape = RoundedCornerShape(12.dp)
    // Cards sit on the drawer's surfaceContainer, so tint them darker than it (they used to be
    // the same colour and vanished). Opaque colours only: no elevation shadow while dragging —
    // a shadow behind a translucent card showed through below it and looked like a lagging
    // second item. The dragged card just takes a stronger accent tint (pressed look).
    val drawerColor = MiuixDrawerDefaults.backgroundColor()
    val cardColor = Color.Black.copy(alpha = if (drawerColor.luminance() < 0.5f) 0.28f else 0.06f)
    .compositeOver(drawerColor)
    val accent = MiuixAppTheme.colorScheme.primary
    val rowColor by androidx.compose.animation.animateColorAsState(
    targetValue = when {
        isDragged -> accent.copy(alpha = 0.24f).compositeOver(cardColor)
        isPlaying -> accent.copy(alpha = 0.12f).compositeOver(cardColor)
        else -> cardColor
    },
    label = "queueItemColor"
)
    Row(
    modifier = Modifier
    .fillMaxWidth()
    .height(64.dp)
    .clip(rowShape)
    .background(rowColor, rowShape)
    .clickable { onPlay() }
    .padding(vertical = 6.dp, horizontal = 8.dp),
    verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
        modifier = Modifier
        .size(44.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(MiuixAppTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
        ) {
            var loaded by remember { mutableStateOf(false) }
            AsyncImage(
            model = dev.shephard.player.ui.components.rememberStaticArtwork(track.albumArtUri),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Crop,
            onSuccess = { loaded = true }
        )
            if (!loaded) {
                Icon(Icons.Filled.MusicNote, null, tint = MiuixAppTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
            track.title,
            color = if (isPlaying) MiuixAppTheme.colorScheme.primary else MiuixAppTheme.colorScheme.onBackground,
            style = MiuixAppTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
            Text(
            track.artist,
            color = MiuixAppTheme.colorScheme.onSurfaceVariant,
            style = MiuixAppTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        }
        Text(duration, style = MiuixAppTheme.typography.labelSmall, color = MiuixAppTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        // Red trash button left of drag handle: first tap asks "Confirm?", second tap removes.
        if (!isPlaying) {
            QueueRemoveButton(
            trackId = track.id,
            contentDescription = strings.removeFromQueue,
            confirmLabel = strings.queueRemoveConfirm,
            color = Color(0xFFE53935),
            labelStyle = MiuixAppTheme.typography.labelSmall,
            onRemove = onRemove,
        )
            Icon(
            imageVector = Icons.Filled.DragHandle,
            contentDescription = strings.reorder,
            tint = MiuixAppTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp).then(dragHandleModifier)
        )
        }
    }
}

internal fun formatMillis(ms: Long): String {
    val totalSec = ms / 1000
    val m = totalSec / 60
    val s = totalSec % 60
    return "%d:%02d".format(m, s)
}

private fun cleanTitle(title: String): String =
title.trim()
.replace(Regex("\\s*\\(feat\\.?[^)]*\\)", RegexOption.IGNORE_CASE), "")
.replace(Regex("\\s*\\[feat\\.?[^]]*]", RegexOption.IGNORE_CASE), "")
.replace(Regex("\\s*\\(ft\\.?[^)]*\\)", RegexOption.IGNORE_CASE), "")
.replace(Regex("\\s*-\\s*(official|lyrics?|video|audio|remaster.*|live.*)$", RegexOption.IGNORE_CASE), "")
.trim()

private fun httpGet(urlStr: String, timeoutMs: Int = 8000): String? = try {
    val conn = java.net.URL(urlStr).openConnection() as java.net.HttpURLConnection
    conn.connectTimeout = timeoutMs
    conn.readTimeout = timeoutMs
    conn.setRequestProperty("Accept", "application/json")
    conn.setRequestProperty("User-Agent", "LambdaPlayer/2.5")
    if (conn.responseCode == 200) conn.inputStream.bufferedReader().readText() else null
} catch (_: Exception) { null }

private fun fetchFromLrclib(artist: String, title: String): List<String>? {
    val enc = { s: String -> java.net.URLEncoder.encode(s, "UTF-8") }

    val body = httpGet("https://lrclib.net/api/get?artist_name=${enc(artist)}&track_name=${enc(title)}")
    ?: httpGet("https://lrclib.net/api/get?artist_name=${enc(artist)}&track_name=${enc(cleanTitle(title))}")
    ?: return null
    val json = runCatching { org.json.JSONObject(body) }.getOrNull() ?: return null
    val plain = json.optString("plainLyrics")
    if (plain.isNotBlank()) return plain.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
    val synced = json.optString("syncedLyrics")
    if (synced.isNotBlank()) return synced.lines().mapNotNull { line ->
        line.replace(Regex("^\\[\\d+:\\d+\\.\\d+]\\s*"), "").trim().ifBlank { null }
    }
    return null
}

private fun fetchFromLrclibSearch(artist: String, title: String): List<String>? {
    val enc = { s: String -> java.net.URLEncoder.encode(s, "UTF-8") }
    val cleanT = cleanTitle(title)
    val body = httpGet("https://lrclib.net/api/search?artist_name=${enc(artist)}&track_name=${enc(cleanT)}")
    ?: return null
    val arr = runCatching { org.json.JSONArray(body) }.getOrNull() ?: return null
    if (arr.length() == 0) return null
    val best = arr.getJSONObject(0)
    val plain = best.optString("plainLyrics")
    if (plain.isNotBlank()) return plain.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
    val synced = best.optString("syncedLyrics")
    if (synced.isNotBlank()) return synced.lines().mapNotNull { line ->
        line.replace(Regex("^\\[\\d+:\\d+\\.\\d+]\\s*"), "").trim().ifBlank { null }
    }
    return null
}

private fun fetchFromLyricsOvh(artist: String, title: String): List<String>? {
    val enc = { s: String -> java.net.URLEncoder.encode(s, "UTF-8") }
    val body = httpGet("https://api.lyrics.ovh/v1/${enc(artist)}/${enc(cleanTitle(title))}")
    ?: return null
    val json = runCatching { org.json.JSONObject(body) }.getOrNull() ?: return null
    val lyrics = json.optString("lyrics")
    return lyrics.takeIf { it.isNotBlank() }
    ?.lines()?.map { it.trimEnd() }?.filter { it.isNotBlank() }
}

private fun fetchLyricsFromApi(artist: String, title: String): List<String>? =
fetchFromLrclib(artist, title)
?: fetchFromLrclibSearch(artist, title)
?: fetchFromLyricsOvh(artist, title)
