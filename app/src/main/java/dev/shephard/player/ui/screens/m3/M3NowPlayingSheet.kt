@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.activity.ExperimentalActivityApi::class)
// SPDX-License-Identifier: GPL-3.0-only
// Album-tinted Material 3 Now Playing sheet and expressive transport surface
package dev.shephard.player.ui.screens.m3



import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import dev.shephard.player.ui.components.M3BottomSheetWrapper
import dev.shephard.player.ui.components.m3.M3LibraryPill
import dev.shephard.player.ui.screens.NowPlayingControlTier
import dev.shephard.player.ui.screens.landscapeTrackTransition
import dev.shephard.player.ui.screens.rememberLyricsControlsHidden
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import dev.shephard.player.player.PlayerUiState
import dev.shephard.player.player.PlayerViewModel
import dev.shephard.player.player.PreferencesManager
import dev.shephard.player.player.RepeatMode
import dev.shephard.player.ui.i18n.LocalStrings
import dev.shephard.player.ui.navigation.LocalNowPlayingTransitionCoordinator
import dev.shephard.player.ui.navigation.NowPlayingTransitionElement
import dev.shephard.player.ui.navigation.NowPlayingCoverCornerRadius
import dev.shephard.player.ui.navigation.nowPlayingTransitionTarget
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M3NowPlayingSheet(
playerViewModel: PlayerViewModel = viewModel(),
onDismiss: () -> Unit
) {
    val state by playerViewModel.uiState.collectAsState()
    val baseScheme = MaterialTheme.colorScheme
    val accent by androidx.compose.animation.animateColorAsState(
    targetValue = Color(state.glowColorArgb),
    animationSpec = tween(620),
    label = "nowPlayingCoverAccent",
)
    val tintedSurface = lerp(baseScheme.surface, accent, 0.25f)
    val tintedSurfaceVariant = lerp(baseScheme.surfaceVariant, accent, 0.30f)
    val tintedSecondaryContainer = lerp(baseScheme.secondaryContainer, accent, 0.48f)
    val tintedPrimaryContainer = lerp(baseScheme.primaryContainer, accent, 0.42f)
    val tintedScheme = baseScheme.copy(
    primary = accent,
    onPrimary = contrastColorFor(accent),
    primaryContainer = tintedPrimaryContainer,
    onPrimaryContainer = contrastColorFor(tintedPrimaryContainer),
    secondary = accent,
    onSecondary = contrastColorFor(accent),
    secondaryContainer = tintedSecondaryContainer,
    onSecondaryContainer = contrastColorFor(tintedSecondaryContainer),
    surface = tintedSurface,
    onSurface = contrastColorFor(tintedSurface),
    surfaceVariant = tintedSurfaceVariant,
    onSurfaceVariant = contrastColorFor(tintedSurfaceVariant),
    surfaceContainerLowest = lerp(baseScheme.surfaceContainerLowest, accent, 0.10f),
    surfaceContainerLow = lerp(baseScheme.surfaceContainerLow, accent, 0.18f),
    surfaceContainer = lerp(baseScheme.surfaceContainer, accent, 0.28f),
    surfaceContainerHigh = lerp(baseScheme.surfaceContainerHigh, accent, 0.36f),
    surfaceContainerHighest = lerp(baseScheme.surfaceContainerHighest, accent, 0.42f),
    outline = lerp(baseScheme.outline, accent, 0.28f),
)
    MaterialTheme(colorScheme = tintedScheme) {
        M3NowPlayingSheetContent(
        playerViewModel = playerViewModel,
        state = state,
        onDismiss = onDismiss,
    )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun M3NowPlayingSheetContent(
playerViewModel: PlayerViewModel,
state: PlayerUiState,
onDismiss: () -> Unit,
) {
    val track = state.currentTrack
    val navigationDirection by playerViewModel.navigationDirection.collectAsState()
    val pendingCarouselIndex by playerViewModel.pendingCarouselIndex.collectAsState()
    val strings = LocalStrings.current
    val nowPlayingBackground = MaterialTheme.colorScheme.surface
    val transitionCoordinator = LocalNowPlayingTransitionCoordinator.current
    val sheetContentAlpha = transitionCoordinator?.sheetContentAlpha ?: 1f

    var showQueue by remember { mutableStateOf(false) }
    val lyricsPagerState = rememberPagerState(pageCount = { 2 })
    var showAddToPlaylist by remember { mutableStateOf(false) }
    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()
    var lyricsInteractionEpoch by remember(track?.id) { mutableIntStateOf(0) }
    val isLyricsMode = isLandscape || lyricsPagerState.currentPage == 1 || lyricsPagerState.targetPage == 1
    val controlsHidden = rememberLyricsControlsHidden(
        lyricsMode = isLyricsMode,
        isPlaying = state.isPlaying,
        trackId = track?.id,
        interactionEpoch = lyricsInteractionEpoch,
        isModalOpen = showQueue || showAddToPlaylist,
    )
    val controlsVisible = !controlsHidden
    val onLyricsInteraction: () -> Unit = { lyricsInteractionEpoch++ }

    PredictiveBackHandler(enabled = !showQueue && !showAddToPlaylist) { events ->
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
            .graphicsLayer { alpha = sheetContentAlpha }
            .then(
                if (transitionCoordinator?.isBackgroundOverlayActive == true) Modifier
                else Modifier.background(nowPlayingBackground),
            ),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (isLandscape) {
                M3LandscapeContent(
                    playerViewModel = playerViewModel,
                    state = state,
                    navigationDirection = navigationDirection,
                    pendingCarouselIndex = pendingCarouselIndex,
                    strings = strings,
                    controlsVisible = controlsVisible,
                    onLyricsInteraction = onLyricsInteraction,
                    onDismiss = onDismiss,
                    onShowQueueChange = { showQueue = it },
                    onShowAddToPlaylistChange = { showAddToPlaylist = it },
                )
            } else {
                M3PortraitNowPlayingContent(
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
                    onShowAddToPlaylistChange = { showAddToPlaylist = it },
                )
            }
        }
    }

    if (showQueue) {
        dev.shephard.player.ui.screens.QueueDrawer(playerViewModel = playerViewModel, useMiuix = false, onDismiss = { showQueue = false })
    }
    if (showAddToPlaylist && track != null) {
        M3AddToPlaylistDrawer(
            trackId = track.id,
            track = track,
            playerViewModel = playerViewModel,
            onDismiss = { showAddToPlaylist = false },
            strings = strings,
        )
    }

}


@Composable
private fun M3PortraitNowPlayingContent(
    playerViewModel: PlayerViewModel,
    state: PlayerUiState,
    navigationDirection: Int,
    pendingCarouselIndex: Int?,
    strings: dev.shephard.player.ui.i18n.Strings,
    lyricsPagerState: androidx.compose.foundation.pager.PagerState,
    controlsVisible: Boolean,
    onLyricsInteraction: () -> Unit,
    onDismiss: () -> Unit,
    onShowQueueChange: (Boolean) -> Unit,
    onShowAddToPlaylistChange: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        M3NowPlayingHeader(
            state = state,
            strings = strings,
            onDismiss = onDismiss,
            onShowQueue = { onLyricsInteraction(); onShowQueueChange(true) },
        )
        M3NowPlayingPageTabs(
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
                M3PortraitPlayerPage(
                    playerViewModel = playerViewModel,
                    state = state,
                    navigationDirection = navigationDirection,
                    pendingCarouselIndex = pendingCarouselIndex,
                    strings = strings,
                    controlsVisible = controlsVisible,
                    onLyricsInteraction = onLyricsInteraction,
                    onShowAddToPlaylistChange = onShowAddToPlaylistChange,
                    onShowLyrics = {
                        onLyricsInteraction()
                        scope.launch { lyricsPagerState.animateScrollToPage(1) }
                    },
                )
            } else {
                dev.shephard.player.ui.screens.FullScreenLyricsExperience(
                    playerViewModel = playerViewModel,
                    useMiuix = false,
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
private fun M3LandscapeContent(
    playerViewModel: PlayerViewModel,
    state: PlayerUiState,
    navigationDirection: Int,
    pendingCarouselIndex: Int?,
    strings: dev.shephard.player.ui.i18n.Strings,
    controlsVisible: Boolean,
    onLyricsInteraction: () -> Unit,
    onDismiss: () -> Unit,
    onShowQueueChange: (Boolean) -> Unit,
    onShowAddToPlaylistChange: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        M3NowPlayingHeader(
            state = state,
            strings = strings,
            onDismiss = onDismiss,
            onShowQueue = { onLyricsInteraction(); onShowQueueChange(true) },
        )
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            M3LandscapePlayerPane(
                playerViewModel = playerViewModel,
                state = state,
                navigationDirection = navigationDirection,
                pendingCarouselIndex = pendingCarouselIndex,
                strings = strings,
                controlsVisible = controlsVisible,
                onLyricsInteraction = onLyricsInteraction,
                onShowAddToPlaylistChange = onShowAddToPlaylistChange,
                modifier = Modifier.weight(0.56f).fillMaxHeight(),
            )
            Spacer(Modifier.width(14.dp))
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.weight(0.44f).fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                dev.shephard.player.ui.screens.MiuixEmbeddedLyrics(
                    playerViewModel = playerViewModel,
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                    foreground = MaterialTheme.colorScheme.onSurface,
                    titleStyle = MaterialTheme.typography.titleMedium,
                    baseTextStyle = MaterialTheme.typography.bodyMedium,
                    navigationDirection = navigationDirection,
                    useMiuixLyricsEffect = false,
                    onUserInteraction = onLyricsInteraction,
                )
            }
        }
    }
}

@Composable
private fun M3PortraitPlayerPage(
    playerViewModel: PlayerViewModel,
    state: PlayerUiState,
    navigationDirection: Int,
    pendingCarouselIndex: Int?,
    strings: dev.shephard.player.ui.i18n.Strings,
    controlsVisible: Boolean,
    onLyricsInteraction: () -> Unit,
    onShowAddToPlaylistChange: (Boolean) -> Unit,
    onShowLyrics: () -> Unit,
) {
    val track = state.currentTrack
    val trackId = track?.id ?: -1L
    val isLiked = trackId > 0L && trackId in state.likedSongIds
    val isRemixed by playerViewModel.isRemixed.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val artSide = minOf((maxWidth - 8.dp).coerceAtLeast(140.dp), 360.dp)
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (state.queue.isNotEmpty()) {
                    dev.shephard.player.ui.components.AlbumCarousel(
                        queue = state.queue,
                        currentIndex = state.currentQueueIndex,
                        requestedIndex = pendingCarouselIndex,
                        isPlaying = state.isPlaying,
                        onSongSelected = playerViewModel::playQueueItemAbsolute,
                        modifier = Modifier.size(artSide),
                        placeholderColor = MaterialTheme.colorScheme.secondaryContainer,
                        placeholderContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        coverCornerRadius = NowPlayingCoverCornerRadius,
                        currentCoverModifier = Modifier.nowPlayingTransitionTarget(
                            NowPlayingTransitionElement.Cover,
                            cornerRadius = NowPlayingCoverCornerRadius,
                        ),
                    )
                } else {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(artSide).clip(RoundedCornerShape(NowPlayingCoverCornerRadius))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .nowPlayingTransitionTarget(NowPlayingTransitionElement.Cover, NowPlayingCoverCornerRadius),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.MusicNote, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(56.dp))
                    }
                }
            }
        }

        androidx.compose.animation.AnimatedContent(
            targetState = track,
            modifier = Modifier.fillMaxWidth(),
            transitionSpec = { landscapeTrackTransition(navigationDirection) },
            label = "m3PixelTrackMetadata",
        ) { current ->
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = current?.title.orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().nowPlayingTransitionTarget(NowPlayingTransitionElement.Title),
                    )
                    Text(
                        text = current?.artist.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().nowPlayingTransitionTarget(NowPlayingTransitionElement.Artist),
                    )
                    current?.album?.takeIf { it.isNotBlank() }?.let { album ->
                        Text(
                            text = album,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.74f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                M3LyricsShortcut(onClick = onShowLyrics, description = strings.lyrics)
            }
        }

        M3NowPlayingProgressLineage(
            playerViewModel = playerViewModel,
            isPlaying = state.isPlaying,
            transitionModifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Progress),
            onInteraction = onLyricsInteraction,
        )

        NowPlayingControlTier(controlsVisible, travelDistance = 112.dp, modifier = Modifier.fillMaxWidth()) {
            dev.shephard.player.ui.components.m3.AnimatedPlaybackControls(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                isPlayingProvider = { state.isPlaying },
                onPrevious = { onLyricsInteraction(); playerViewModel.skipToPrevious() },
                onPlayPause = { onLyricsInteraction(); playerViewModel.togglePlayPause() },
                onNext = { onLyricsInteraction(); playerViewModel.skipToNext() },
                previousModifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Previous, 28.dp),
                playPauseModifier = Modifier.nowPlayingTransitionTarget(
                    NowPlayingTransitionElement.PlayPause,
                    32.dp,
                ),
                nextModifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Next, 28.dp),
                height = 84.dp,
                sideButtonCornerRadius = 28.dp,
                playPauseCornerPlaying = 32.dp,
                playPauseCornerPaused = 32.dp,
                pressAnimationSpec = tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                releaseDelay = 0L,
                colorOtherButtons = MaterialTheme.colorScheme.surfaceContainerHigh,
                colorPlayPause = MaterialTheme.colorScheme.primaryContainer,
                tintOtherIcons = MaterialTheme.colorScheme.onSurface,
                tintPlayPauseIcon = MaterialTheme.colorScheme.onPrimaryContainer,
                playPauseIconSize = 36.dp,
                iconSize = 30.dp,
            )
        }

        NowPlayingControlTier(controlsVisible, travelDistance = 64.dp, modifier = Modifier.fillMaxWidth()) {
            M3SecondaryPlayerControls(
                state = state,
                strings = strings,
                isRemixed = isRemixed,
                onShuffle = { onLyricsInteraction(); playerViewModel.remixQueue() },
                onRepeat = { onLyricsInteraction(); playerViewModel.cycleRepeatMode() },
                onLike = {
                    onLyricsInteraction()
                    if (trackId > 0L) playerViewModel.toggleLike(trackId)
                },
                onLikeLongClick = {
                    onLyricsInteraction()
                    onShowAddToPlaylistChange(true)
                },
            )
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun M3LandscapePlayerPane(
    playerViewModel: PlayerViewModel,
    state: PlayerUiState,
    navigationDirection: Int,
    pendingCarouselIndex: Int?,
    strings: dev.shephard.player.ui.i18n.Strings,
    controlsVisible: Boolean,
    onLyricsInteraction: () -> Unit,
    onShowAddToPlaylistChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack
    val trackId = track?.id ?: -1L
    val isLiked = trackId > 0L && trackId in state.likedSongIds
    val isRemixed by playerViewModel.isRemixed.collectAsState()

    Column(
        modifier = modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val artSide = minOf(184.dp, maxWidth * 0.44f, maxHeight * 0.52f).coerceAtLeast(96.dp)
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
                        placeholderColor = MaterialTheme.colorScheme.secondaryContainer,
                        placeholderContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        coverCornerRadius = NowPlayingCoverCornerRadius,
                        currentCoverModifier = Modifier.nowPlayingTransitionTarget(
                            NowPlayingTransitionElement.Cover,
                            cornerRadius = NowPlayingCoverCornerRadius,
                        ),
                    )
                } else {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(artSide).clip(RoundedCornerShape(NowPlayingCoverCornerRadius))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .nowPlayingTransitionTarget(NowPlayingTransitionElement.Cover, NowPlayingCoverCornerRadius),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.MusicNote, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(42.dp)) }
                }
                Spacer(Modifier.width(14.dp))
                androidx.compose.animation.AnimatedContent(
                    targetState = track,
                    modifier = Modifier.weight(1f),
                    transitionSpec = { landscapeTrackTransition(navigationDirection) },
                    label = "m3PixelLandscapeMetadata",
                ) { current ->
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = current?.title.orEmpty(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().nowPlayingTransitionTarget(NowPlayingTransitionElement.Title),
                        )
                        Text(
                            text = current?.artist.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().nowPlayingTransitionTarget(NowPlayingTransitionElement.Artist),
                        )
                        current?.album?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        M3NowPlayingProgressLineage(
            playerViewModel = playerViewModel,
            isPlaying = state.isPlaying,
            compact = true,
            transitionModifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Progress),
            onInteraction = onLyricsInteraction,
        )
        NowPlayingControlTier(controlsVisible, travelDistance = 72.dp, modifier = Modifier.fillMaxWidth()) {
            dev.shephard.player.ui.components.m3.AnimatedPlaybackControls(
                modifier = Modifier.fillMaxWidth(),
                isPlayingProvider = { state.isPlaying },
                onPrevious = { onLyricsInteraction(); playerViewModel.skipToPrevious() },
                onPlayPause = { onLyricsInteraction(); playerViewModel.togglePlayPause() },
                onNext = { onLyricsInteraction(); playerViewModel.skipToNext() },
                previousModifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Previous, 20.dp),
                playPauseModifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.PlayPause, 24.dp),
                nextModifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Next, 20.dp),
                height = 52.dp,
                sideButtonCornerRadius = 20.dp,
                playPauseCornerPlaying = 24.dp,
                playPauseCornerPaused = 24.dp,
                pressAnimationSpec = tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                releaseDelay = 0L,
                colorOtherButtons = MaterialTheme.colorScheme.surfaceContainerHigh,
                colorPlayPause = MaterialTheme.colorScheme.primaryContainer,
                tintOtherIcons = MaterialTheme.colorScheme.onSurface,
                tintPlayPauseIcon = MaterialTheme.colorScheme.onPrimaryContainer,
                playPauseIconSize = 25.dp,
                iconSize = 22.dp,
            )
        }
        NowPlayingControlTier(controlsVisible, travelDistance = 48.dp, modifier = Modifier.fillMaxWidth()) {
            M3SecondaryPlayerControls(
                state = state,
                strings = strings,
                isRemixed = isRemixed,
                onShuffle = { onLyricsInteraction(); playerViewModel.remixQueue() },
                onRepeat = { onLyricsInteraction(); playerViewModel.cycleRepeatMode() },
                onLike = {
                    onLyricsInteraction()
                    if (trackId > 0L) playerViewModel.toggleLike(trackId)
                },
                onLikeLongClick = {
                    onLyricsInteraction()
                    onShowAddToPlaylistChange(true)
                },
                compact = true,
            )
        }
    }
}

@Composable
private fun M3NowPlayingHeader(
    state: PlayerUiState,
    strings: dev.shephard.player.ui.i18n.Strings,
    onDismiss: () -> Unit,
    onShowQueue: () -> Unit,
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = strings.close, tint = MaterialTheme.colorScheme.onSurface)
        }
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                strings.nowPlaying,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            state.currentPlaylistName?.let { playlist ->
                Text(
                    playlist,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        androidx.compose.material3.IconButton(
            onClick = onShowQueue,
            modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = strings.queue, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun M3NowPlayingPageTabs(
    currentPage: Int,
    nowPlayingLabel: String,
    lyricsLabel: String,
    onPageSelected: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(nowPlayingLabel, lyricsLabel).forEachIndexed { page, label ->
            val selected = page == currentPage
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable { onPageSelected(page) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun M3LyricsShortcut(onClick: () -> Unit, description: String) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier.size(50.dp).clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.MusicNote, contentDescription = description, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun M3SecondaryPlayerControls(
    state: PlayerUiState,
    strings: dev.shephard.player.ui.i18n.Strings,
    isRemixed: Boolean,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onLike: () -> Unit,
    onLikeLongClick: () -> Unit,
    compact: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 12.dp else 18.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dev.shephard.player.ui.components.m3.M3PlaybackModeButton(
            icon = Icons.Filled.Shuffle,
            description = strings.shuffle,
            active = isRemixed,
            onClick = onShuffle,
            modifier = Modifier.size(if (compact) 42.dp else 48.dp),
        )
        dev.shephard.player.ui.components.m3.M3PlaybackModeButton(
            icon = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
            description = strings.repeat,
            active = state.repeatMode != RepeatMode.OFF,
            onClick = onRepeat,
            modifier = Modifier.size(if (compact) 42.dp else 48.dp),
        )
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.size(if (compact) 42.dp else 48.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (state.currentTrack?.id?.let { it in state.likedSongIds } == true) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                .combinedClickable(onClick = onLike, onLongClick = onLikeLongClick),
            contentAlignment = Alignment.Center,
        ) {
            val liked = state.currentTrack?.id?.let { it in state.likedSongIds } == true
            Icon(
                imageVector = if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = if (liked) strings.likedSongs else strings.addToPlaylist,
                tint = if (liked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(if (compact) 21.dp else 23.dp),
            )
        }
    }
}


@Composable
internal fun M3NowPlayingProgressLineage(
    playerViewModel: PlayerViewModel,
    isPlaying: Boolean,
    compact: Boolean = false,
    transitionModifier: Modifier = Modifier,
    onInteraction: () -> Unit = {},
) {
    val progress by playerViewModel.progress.collectAsState()
    val smoothFraction = dev.shephard.player.ui.components.rememberSmoothProgressFraction(
        positionMs = progress.positionMs,
        durationMs = progress.durationMs,
        isPlaying = isPlaying,
    )
    var seekFraction by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(smoothFraction, progress.durationMs) {
        val held = seekFraction ?: return@LaunchedEffect
        if (kotlin.math.abs(held - smoothFraction) < 0.03f || kotlin.math.abs(held - smoothFraction) > 0.1f) {
            seekFraction = null
        }
    }

    val displayFraction = seekFraction ?: smoothFraction
    val horizontalInset = if (compact) 30.dp else 22.dp
    Column(modifier = Modifier.fillMaxWidth()) {
        dev.shephard.player.ui.components.m3.M3WavySlider(
            value = { seekFraction ?: smoothFraction },
            onValueChange = { fraction ->
                onInteraction()
                seekFraction = fraction
                if (progress.durationMs > 0L) {
                    playerViewModel.onSeekPreview((fraction * progress.durationMs).toLong())
                }
            },
            onValueCommit = { fraction ->
                onInteraction()
                seekFraction = fraction
                if (progress.durationMs > 0L) {
                    playerViewModel.onSeekCommit((fraction * progress.durationMs).toLong())
                }
            },
            modifier = Modifier.fillMaxWidth()
                .padding(horizontal = horizontalInset)
                .then(if (compact) Modifier.height(24.dp) else Modifier)
                .then(transitionModifier),
            enabled = progress.durationMs > 0L,
            isPlaying = isPlaying,
            activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
            thumbColor = MaterialTheme.colorScheme.primary,
            strokeWidth = if (compact) 4.dp else 5.dp,
            thumbRadius = if (compact) 6.dp else 8.dp,
            thumbLineHeightWhenInteracting = if (compact) 18.dp else 24.dp,
            semanticsLabel = LocalStrings.current.playbackPosition,
        )
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(horizontal = horizontalInset)
                .padding(top = if (compact) 0.dp else 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = m3FormatMillisLineage((displayFraction * progress.durationMs).toLong()),
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = m3FormatMillisLineage(progress.durationMs),
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun m3FormatMillisLineage(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60
    val s = totalSec % 60
    return "%d:%02d".format(m, s)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun M3AddToPlaylistDrawer(
trackId: Long,
track: dev.shephard.player.data.AudioTrack?,
playerViewModel: PlayerViewModel,
onDismiss: () -> Unit,
strings: dev.shephard.player.ui.i18n.Strings
) {
    val context = LocalContext.current
    val prefs = remember { dev.shephard.player.player.PreferencesManager(context) }
    val json by prefs.playlistsJson.collectAsState(initial = "[]")
    val playlists = remember(json) { dev.shephard.player.ui.screens.parsePlaylists(json) }
    val likedJson by prefs.likedSongIds.collectAsState(initial = "[]")
    val likedIds = remember(likedJson) {
        try { org.json.JSONArray(likedJson).let { arr -> (0 until arr.length()).map { arr.getLong(it) } } }
        catch (_: Exception) { emptyList() }
    }
    val isLiked = likedIds.contains(trackId)
    val visiblePlaylists = remember(playlists) { playlists.filterNot { it.isSystem } }
    val togglePlaylist: (dev.shephard.player.ui.screens.LocalPlaylist) -> Unit = { playlist ->
        playerViewModel.viewModelScope.launch {
            try {
                prefs.updatePlaylistsJson { json ->
                    dev.shephard.player.ui.screens.updatePlaylistMembership(json, playlist.name, playlist.createdAt, listOf(trackId), "toggle")
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                android.widget.Toast.makeText(context, strings.actionFailed, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    M3BottomSheetWrapper(
    onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(strings.addToPlaylist, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                item(key = "likedSongs") {
                    M3LibraryPill(
                        label = "${strings.likedSongs} · ${likedIds.size} ${strings.trackCount}",
                        selected = isLiked,
                        onClick = { playerViewModel.toggleLike(trackId) },
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = Icons.Filled.Favorite,
                    )
                }
                items(visiblePlaylists, key = { it.name + "_" + it.createdAt }) { pl ->
                    val contains = trackId in pl.trackIds
                    M3LibraryPill(
                        label = "${pl.name} · ${pl.trackIds.size} ${strings.trackCount}",
                        selected = contains,
                        onClick = { togglePlaylist(pl) },
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = if (contains) Icons.Filled.Favorite else Icons.AutoMirrored.Filled.QueueMusic,
                    )
                }
            }
        }
    }
}


private fun contrastColorFor(color: Color): Color =
if (color.luminance() >= 0.21f) Color(0xFF17131A) else Color.White

/** Easing Material 3 applies to predictive back progress (PredictiveBack.transform). */
private val M3PredictiveBackEasing = androidx.compose.animation.core.CubicBezierEasing(0.1f, 0.1f, 0f, 1f)