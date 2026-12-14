@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.activity.ExperimentalActivityApi::class)
// SPDX-License-Identifier: GPL-3.0-only
// LineageOS Twelve 1:1 - Now Playing Screen
package dev.shephard.player.ui.screens.m3



import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import dev.shephard.player.ui.components.M3BottomSheetWrapper
import dev.shephard.player.ui.components.NowPlayingPageIndicator
import dev.shephard.player.ui.components.m3.M3LibraryPill
import dev.shephard.player.ui.screens.NowPlayingControlTier
import dev.shephard.player.ui.screens.landscapeTrackTransition
import dev.shephard.player.ui.screens.portraitNowPlayingHeroLayout
import dev.shephard.player.ui.screens.rememberLyricsControlsHidden
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import dev.shephard.player.player.PlayerUiState
import dev.shephard.player.player.PlayerViewModel
import dev.shephard.player.player.PreferencesManager
import dev.shephard.player.ui.components.QueueRemoveButton
import dev.shephard.player.ui.components.BouncyIconButton
import dev.shephard.player.ui.components.bounceClick
import dev.shephard.player.player.RepeatMode
import dev.shephard.player.ui.i18n.LocalStrings
import dev.shephard.player.ui.navigation.LocalNowPlayingTransitionCoordinator
import dev.shephard.player.ui.navigation.NowPlayingTransitionElement
import dev.shephard.player.ui.navigation.NowPlayingCoverCornerRadius
import dev.shephard.player.ui.navigation.nowPlayingTransitionFade
import dev.shephard.player.ui.navigation.nowPlayingTransitionTarget
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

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
                    controlsVisible = controlsVisible,
                    onLyricsInteraction = onLyricsInteraction,
                    onShowQueueChange = { showQueue = it },
                    onShowAddToPlaylistChange = { showAddToPlaylist = it },
                    strings = strings,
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
    onShowQueueChange: (Boolean) -> Unit,
    onShowAddToPlaylistChange: (Boolean) -> Unit,
) {
    val track = state.currentTrack
    val isRemixed by playerViewModel.isRemixed.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    val lyricsProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (lyricsPagerState.targetPage == 1) 1f else 0f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 300f),
        label = "m3LyricsHeroMorph",
    )
    val lyricsBottomInset by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (controlsVisible) 244.dp else 16.dp,
        animationSpec = tween(420),
        label = "m3LyricsBottomInset",
    )

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        NowPlayingPageIndicator(
            currentPage = lyricsPagerState.currentPage,
            nowPlayingLabel = strings.nowPlaying,
            lyricsLabel = strings.lyrics,
            selectedColor = MaterialTheme.colorScheme.onSurface,
            unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
            onPageSelected = { selected ->
                onLyricsInteraction()
                coroutineScope.launch { lyricsPagerState.animateScrollToPage(selected) }
            },
        )

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val hero = portraitNowPlayingHeroLayout(maxWidth, maxHeight, lyricsProgress)

            HorizontalPager(
                state = lyricsPagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 0,
            ) {
                // Keep swipe-to-switch behavior while the lyric canvas itself fades in place.
                Box(Modifier.fillMaxSize())
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = lyricsPagerState.targetPage == 1,
                modifier = Modifier.fillMaxSize(),
                enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(280)),
                exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(220)),
            ) {
                dev.shephard.player.ui.screens.FullScreenLyricsExperience(
                    playerViewModel = playerViewModel,
                    useMiuix = false,
                    modifier = Modifier.fillMaxSize(),
                    contentTopInset = hero.lyricsContentTopInset,
                    contentBottomInset = lyricsBottomInset,
                    onUserInteraction = onLyricsInteraction,
                )
            }

            Box(
                modifier = Modifier
                    .offset(x = hero.artworkLeft, y = hero.artworkTop)
                    .size(hero.artworkSize)
                    .clip(RoundedCornerShape(NowPlayingCoverCornerRadius))
                    .clickable {
                        onLyricsInteraction()
                        coroutineScope.launch {
                            lyricsPagerState.animateScrollToPage(if (lyricsPagerState.targetPage == 1) 0 else 1)
                        }
                    },
            ) {
                if (state.queue.isNotEmpty()) {
                    dev.shephard.player.ui.components.AlbumCarousel(
                        queue = state.queue,
                        currentIndex = state.currentQueueIndex,
                        requestedIndex = pendingCarouselIndex,
                        isPlaying = state.isPlaying,
                        onSongSelected = playerViewModel::playQueueItemAbsolute,
                        modifier = Modifier.fillMaxSize(),
                        placeholderColor = MaterialTheme.colorScheme.secondaryContainer,
                        placeholderContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        coverCornerRadius = NowPlayingCoverCornerRadius,
                        currentCoverModifier = Modifier.nowPlayingTransitionTarget(
                            NowPlayingTransitionElement.Cover,
                            cornerRadius = NowPlayingCoverCornerRadius,
                        ),
                    )
                } else {
                    Box(
                        Modifier.fillMaxSize()
                            .clip(RoundedCornerShape(NowPlayingCoverCornerRadius))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .nowPlayingTransitionTarget(NowPlayingTransitionElement.Cover, NowPlayingCoverCornerRadius),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.MusicNote,
                            null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(64.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .offset(x = hero.metadataLeft, y = hero.metadataTop)
                    .width(hero.metadataWidth)
                    .height(hero.metadataHeight),
            ) {
                androidx.compose.animation.AnimatedContent(
                    targetState = track,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = { landscapeTrackTransition(navigationDirection) },
                    label = "m3PortraitTrackMetadata",
                ) { current ->
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.Start,
                    ) {
                        if (current != null) {
                            Text(
                                text = current.title,
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = (24f - 6f * lyricsProgress).sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                                    .nowPlayingTransitionTarget(NowPlayingTransitionElement.Title),
                            )
                            Text(
                                text = current.artist,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = (16f - 3f * lyricsProgress).sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                                    .nowPlayingTransitionTarget(NowPlayingTransitionElement.Artist),
                            )
                            if (current.album.isNotBlank()) {
                                Text(
                                    text = current.album,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = (14f - 2f * lyricsProgress).sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth().graphicsLayer {
                                        alpha = 1f - lyricsProgress
                                    },
                                )
                            }
                        }
                    }
                }
            }

            val trackId = track?.id ?: -1L
            val isLiked = trackId > 0 && state.likedSongIds.contains(trackId)
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                NowPlayingControlTier(controlsVisible, travelDistance = 52.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BouncyIconButton(
                            onClick = { onLyricsInteraction(); onShowQueueChange(true) },
                            modifier = Modifier.nowPlayingTransitionFade().size(44.dp),
                            icon = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = strings.queue,
                            tint = MaterialTheme.colorScheme.onSurface,
                            iconSize = 22.dp,
                        )
                        Box(
                            modifier = Modifier.nowPlayingTransitionFade().size(40.dp).combinedClickable(
                                onClick = {
                                    onLyricsInteraction()
                                    if (trackId > 0) playerViewModel.toggleLike(trackId)
                                },
                                onLongClick = {
                                    onLyricsInteraction()
                                    onShowAddToPlaylistChange(true)
                                },
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = strings.likedSongs,
                                tint = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                NowPlayingControlTier(controlsVisible, travelDistance = 220.dp, modifier = Modifier.fillMaxWidth()) {
                    M3NowPlayingProgressLineage(
                        playerViewModel = playerViewModel,
                        isPlaying = state.isPlaying,
                        transitionModifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Progress),
                        onInteraction = onLyricsInteraction,
                    )
                }

                NowPlayingControlTier(controlsVisible, travelDistance = 132.dp, modifier = Modifier.fillMaxWidth()) {
                    dev.shephard.player.ui.components.m3.AnimatedPlaybackControls(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                        isPlayingProvider = { state.isPlaying },
                        onPrevious = { onLyricsInteraction(); playerViewModel.skipToPrevious() },
                        onPlayPause = { onLyricsInteraction(); playerViewModel.togglePlayPause() },
                        onNext = { onLyricsInteraction(); playerViewModel.skipToNext() },
                        previousModifier = Modifier.nowPlayingTransitionTarget(
                            NowPlayingTransitionElement.Previous,
                            cornerRadius = 40.dp,
                        ),
                        playPauseModifier = Modifier.nowPlayingTransitionTarget(
                            NowPlayingTransitionElement.PlayPause,
                            cornerRadius = if (state.isPlaying) 26.dp else 60.dp,
                        ),
                        nextModifier = Modifier.nowPlayingTransitionTarget(
                            NowPlayingTransitionElement.Next,
                            cornerRadius = 40.dp,
                        ),
                        height = 80.dp,
                        pressAnimationSpec = tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                        releaseDelay = 0L,
                    )
                }

                NowPlayingControlTier(controlsVisible, travelDistance = 72.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        dev.shephard.player.ui.components.m3.M3PlaybackModeButton(
                            icon = Icons.Filled.Shuffle,
                            description = strings.remix,
                            active = isRemixed,
                            onClick = { onLyricsInteraction(); playerViewModel.remixQueue() },
                            modifier = Modifier.nowPlayingTransitionFade(),
                        )
                        dev.shephard.player.ui.components.m3.M3PlaybackModeButton(
                            icon = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                            description = strings.repeat,
                            active = state.repeatMode != RepeatMode.OFF,
                            onClick = { onLyricsInteraction(); playerViewModel.cycleRepeatMode() },
                            modifier = Modifier.nowPlayingTransitionFade(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun M3LandscapeContent(
    playerViewModel: PlayerViewModel,
    state: dev.shephard.player.player.PlayerUiState,
    navigationDirection: Int,
    pendingCarouselIndex: Int?,
    controlsVisible: Boolean,
    onLyricsInteraction: () -> Unit,
    onShowQueueChange: (Boolean) -> Unit,
    onShowAddToPlaylistChange: (Boolean) -> Unit,
    strings: dev.shephard.player.ui.i18n.Strings,
) {
    val configuration = LocalConfiguration.current
    val track = state.currentTrack
    Row(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) {
        BoxWithConstraints(
            modifier = Modifier.weight(0.5f).fillMaxHeight().padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            // Use the room exposed by the lyrics-mode control fade without crowding metadata.
            val controlsReserve by androidx.compose.animation.core.animateDpAsState(
                targetValue = if (controlsVisible) 230.dp else 132.dp,
                animationSpec = androidx.compose.animation.core.tween(360),
                label = "m3LandscapeControlsReserve",
            )
            val coverHeightLimit = (maxHeight - controlsReserve).coerceAtLeast(48.dp)
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Top,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
            Text(
                text = strings.nowPlaying,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                    val artHeight = minOf(maxWidth, coverHeightLimit, configuration.screenHeightDp.dp * .45f)
                if (state.queue.isNotEmpty()) {
                    dev.shephard.player.ui.components.AlbumCarousel(
                        queue = state.queue, currentIndex = state.currentQueueIndex,
                        requestedIndex = pendingCarouselIndex, isPlaying = state.isPlaying,
                        onSongSelected = playerViewModel::playQueueItemAbsolute,
                        modifier = Modifier.fillMaxWidth().height(artHeight),
                        placeholderColor = MaterialTheme.colorScheme.secondaryContainer,
                        placeholderContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        coverCornerRadius = NowPlayingCoverCornerRadius,
                        currentCoverModifier = Modifier.nowPlayingTransitionTarget(
                            NowPlayingTransitionElement.Cover,
                            cornerRadius = NowPlayingCoverCornerRadius,
                        ),
                    )
                } else {
                    Box(Modifier.fillMaxWidth().height(artHeight), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(artHeight).clip(RoundedCornerShape(NowPlayingCoverCornerRadius))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .nowPlayingTransitionTarget(NowPlayingTransitionElement.Cover, NowPlayingCoverCornerRadius),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.MusicNote, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(48.dp))
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    track?.title ?: "", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Title),
                )
                Text(
                    track?.artist ?: "", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Artist),
                )
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                val trackId = track?.id ?: -1L
                val isLiked = trackId > 0 && state.likedSongIds.contains(trackId)
                val isRemixed by playerViewModel.isRemixed.collectAsState()

                NowPlayingControlTier(controlsVisible, travelDistance = 48.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BouncyIconButton(
                            onClick = { onLyricsInteraction(); onShowQueueChange(true) },
                            modifier = Modifier.nowPlayingTransitionFade().size(44.dp),
                            icon = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = strings.queue,
                            tint = MaterialTheme.colorScheme.onSurface,
                            iconSize = 22.dp,
                        )
                        Box(
                            modifier = Modifier.nowPlayingTransitionFade().size(40.dp).combinedClickable(
                                onClick = {
                                    onLyricsInteraction()
                                    if (trackId > 0) playerViewModel.toggleLike(trackId)
                                },
                                onLongClick = {
                                    onLyricsInteraction()
                                    onShowAddToPlaylistChange(true)
                                },
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = strings.likedSongs,
                                tint = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                NowPlayingControlTier(controlsVisible, travelDistance = 200.dp, modifier = Modifier.fillMaxWidth()) {
                    M3NowPlayingProgressLineage(
                        playerViewModel = playerViewModel,
                        isPlaying = state.isPlaying,
                        compact = true,
                        transitionModifier = Modifier.nowPlayingTransitionTarget(NowPlayingTransitionElement.Progress),
                        onInteraction = onLyricsInteraction,
                    )
                }

                NowPlayingControlTier(controlsVisible, travelDistance = 120.dp, modifier = Modifier.fillMaxWidth()) {
                    // Keep landscape controls on the same expressive Material 3 components as portrait.
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        dev.shephard.player.ui.components.m3.M3PlaybackModeButton(
                            icon = Icons.Filled.Shuffle,
                            description = strings.remix,
                            active = isRemixed,
                            onClick = { onLyricsInteraction(); playerViewModel.remixQueue() },
                            modifier = Modifier.size(44.dp).nowPlayingTransitionFade(),
                        )
                        dev.shephard.player.ui.components.m3.AnimatedPlaybackControls(
                            modifier = Modifier.weight(1f),
                            isPlayingProvider = { state.isPlaying },
                            onPrevious = { onLyricsInteraction(); playerViewModel.skipToPrevious() },
                            onPlayPause = { onLyricsInteraction(); playerViewModel.togglePlayPause() },
                            onNext = { onLyricsInteraction(); playerViewModel.skipToNext() },
                            previousModifier = Modifier.nowPlayingTransitionTarget(
                                NowPlayingTransitionElement.Previous,
                                cornerRadius = 22.dp,
                            ),
                            playPauseModifier = Modifier.nowPlayingTransitionTarget(
                                NowPlayingTransitionElement.PlayPause,
                                cornerRadius = if (state.isPlaying) 26.dp else 60.dp,
                            ),
                            nextModifier = Modifier.nowPlayingTransitionTarget(
                                NowPlayingTransitionElement.Next,
                                cornerRadius = 22.dp,
                            ),
                            height = 44.dp,
                            pressAnimationSpec = androidx.compose.animation.core.tween(
                                240,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing,
                            ),
                            releaseDelay = 0L,
                            playPauseIconSize = 24.dp,
                            iconSize = 20.dp,
                        )
                        dev.shephard.player.ui.components.m3.M3PlaybackModeButton(
                            icon = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                            description = strings.repeat,
                            active = state.repeatMode != RepeatMode.OFF,
                            onClick = { onLyricsInteraction(); playerViewModel.cycleRepeatMode() },
                            modifier = Modifier.size(44.dp).nowPlayingTransitionFade(),
                        )
                    }
                }
            }
            }
        }
        Box(
            modifier = Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        )
        Box(
            modifier = Modifier.weight(0.5f).fillMaxHeight().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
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