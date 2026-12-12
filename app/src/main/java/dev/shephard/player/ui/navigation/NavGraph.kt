// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 InstallerX Revived contributors
package dev.shephard.player.ui.navigation

import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableStateOf
import dev.shephard.player.ui.components.LocalBottomOverlayHeight
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar as M3NavigationBar
import androidx.compose.material3.NavigationBarItem as M3NavigationBarItem
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigationevent.NavigationEventInfo
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.shephard.player.data.AudioTrack
import dev.shephard.player.player.PlayerViewModel
import dev.shephard.player.player.PreferencesManager
import dev.shephard.player.theme.PredictiveBackAnimation
import dev.shephard.player.theme.effectiveExitDirection
import dev.shephard.player.ui.animation.predictiveback.installerNavTransition
import dev.shephard.player.ui.components.swipeDownToStop
import dev.shephard.player.ui.components.MiniPlayer
import dev.shephard.player.ui.components.M3MiniPlayer
import dev.shephard.player.ui.glass.FloatingBottomBar
import dev.shephard.player.ui.glass.FloatingBottomBarDefaults
import dev.shephard.player.ui.glass.FloatingBottomBarMode
import dev.shephard.player.ui.glass.LocalBlurEnabled
import dev.shephard.player.ui.glass.LocalLiquidGlassEnabled
import dev.shephard.player.ui.glass.miuixBlurSurface
import dev.shephard.player.ui.glass.LocalContentBackdrop
import dev.shephard.player.ui.glass.isLiquidGlassSupported
import dev.shephard.player.ui.i18n.LocalStrings
import dev.shephard.player.ui.miuix.MiuixAppTheme
import dev.shephard.player.ui.screens.AboutSettingsScreen
import dev.shephard.player.ui.screens.m3.AboutSettingsScreenM3
import dev.shephard.player.ui.screens.HomeScreen
import dev.shephard.player.ui.screens.m3.HomeScreenM3
import dev.shephard.player.ui.screens.MusicScreen
import dev.shephard.player.ui.screens.m3.MusicScreenM3
import dev.shephard.player.ui.screens.PlayerSettingsScreen
import dev.shephard.player.ui.screens.m3.PlayerSettingsScreenM3
import dev.shephard.player.ui.screens.PlaylistDetailScreen
import dev.shephard.player.ui.screens.PlaylistScreen
import dev.shephard.player.ui.screens.m3.PlaylistDetailScreenM3
import dev.shephard.player.ui.screens.m3.PlaylistScreenM3
import dev.shephard.player.ui.screens.SettingsScreen
import dev.shephard.player.ui.screens.m3.SettingsScreenM3
import dev.shephard.player.ui.screens.StatsScreen
import dev.shephard.player.ui.screens.m3.StatsScreenM3
import dev.shephard.player.ui.screens.ThemeSettingsScreen
import dev.shephard.player.ui.screens.m3.ThemeSettingsScreenM3
import dev.shephard.player.ui.util.rememberDeviceCornerRadius
import top.yukonga.miuix.kmp.nav.core.NavCornerClipMode
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarDefaults
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur

data object MainRoute : NavKey
data object ThemeRoute : NavKey
data object PlayerRoute : NavKey
data object AboutRoute : NavKey
data object StatsRoute : NavKey

// Preserve a portrait-like card width on wide landscape viewports for both player styles.
private val LandscapeMiniPlayerMaxWidth = 400.dp

/** Playlist detail is a first-class submenu, exactly like the settings submenus above. */
data class PlaylistDetailRoute(val index: Int) : NavKey
data class AlbumDetailRoute(val albumId: Long, val title: String, val artist: String) : NavKey

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NavGraph(
    backStack: SnapshotStateList<NavKey>,
    playerViewModel: PlayerViewModel = viewModel(),
    modifier: Modifier = Modifier,
    hasMiniPlayer: Boolean = false,
    useMiuix: Boolean = true,
    preferences: PreferencesManager,
    mainPagerState: MainPagerState,
    onOpenNowPlaying: () -> Unit = {},
    onMiniPlayerBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    navigationDockBounds: androidx.compose.ui.geometry.Rect? = null,
    onNavigationDockBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    onTrackClick: (List<AudioTrack>, Int, String?) -> Unit = { _, _, _ -> },
    onPlaylistRemixClick: (List<AudioTrack>, String?) -> Unit = { _, _ -> }
) {
    val coverTransitionCoordinator = LocalCoverTransitionCoordinator.current
    val coverDetailFadeTransition = remember {
        navGraphicsTransition { scope -> alpha = navCoverDetailFade(scope) }
    }
    val predictiveBackAnimation by preferences.predictiveBackAnimation
        .collectAsState(initial = PredictiveBackAnimation.MIUIX)
    val predictiveBackExitDirection = effectiveExitDirection(predictiveBackAnimation)

    val transition = remember(predictiveBackAnimation, predictiveBackExitDirection) {
        installerNavTransition(
            animation = predictiveBackAnimation,
            exitDirection = predictiveBackExitDirection,
        )
    }
    val swipeBackDirection = when (LocalLayoutDirection.current) {
        LayoutDirection.Rtl -> NavSwipeDirection.RightToLeft
        else -> NavSwipeDirection.LeftToRight
    }
    // NONE animation removed: no predictive interception needed
    val interceptPredictiveBack = false

    val roundAllCorners = predictiveBackAnimation == PredictiveBackAnimation.AOSP ||
        predictiveBackAnimation == PredictiveBackAnimation.SCALE ||
        predictiveBackAnimation == PredictiveBackAnimation.CLASSIC
    // Classic uses solid black/white per theme (not transparent)
    val isDarkThemeForBackdrop = if (useMiuix) {
        MiuixAppTheme.colorScheme.background.luminance() < 0.5f
    } else {
        MaterialTheme.colorScheme.surface.luminance() < 0.5f
    }
    val backdropColor = when {
        predictiveBackAnimation == PredictiveBackAnimation.CLASSIC ->
            if (isDarkThemeForBackdrop) Color.Black else Color.White
        useMiuix -> MiuixAppTheme.colorScheme.background
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val navCornerRadius = rememberDeviceCornerRadius()
    val effects = remember(roundAllCorners, backdropColor, navCornerRadius) {
        NavDisplayEffects(
            enableCornerClip = true,
            cornerClipRadius = if (roundAllCorners && navCornerRadius <= 0.dp) 32.dp else navCornerRadius,
            cornerClipMode = if (roundAllCorners) NavCornerClipMode.All else NavCornerClipMode.Leading,
            dimAmount = 0.5f,
            backdropColor = backdropColor,
            blockInputDuringTransition = false,
        )
    }

    val lastPopTime = remember { mutableLongStateOf(0L) }

    fun pop() {
        val now = System.currentTimeMillis()
        if (now - lastPopTime.longValue < 100L) return
        if (backStack.size <= 1) return
        lastPopTime.longValue = now
        backStack.removeAt(backStack.lastIndex)
    }

    fun push(route: NavKey) {
        if (backStack.lastOrNull() == route) return
        backStack.add(route)
    }

    val overlayHeight = remember { mutableStateOf(0.dp) }
    val overlayDensity = LocalDensity.current
    val entryContent = remember(backStack, useMiuix, swipeBackDirection, interceptPredictiveBack, coverDetailFadeTransition) {
        val block: NavEntryBuilder.() -> Unit = {
            entry<MainRoute> {
                NavEntryBackHandler(interceptPredictiveBack, ::pop) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val contentBackdrop = LocalContentBackdrop.current
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (contentBackdrop != null) Modifier.layerBackdrop(contentBackdrop)
                                    else Modifier
                                )
                        ) {
                            HorizontalPager(
                                state = mainPagerState.pagerState,
                                beyondViewportPageCount = 1,
                            ) { page ->
                                Box(modifier = Modifier.fillMaxSize()) {
                                    when (page) {
                                        0 -> if (useMiuix) {
                                            HomeScreen(
                                                libraryViewModel = viewModel(),
                                                playerViewModel = playerViewModel,
                                                hasMiniPlayer = hasMiniPlayer,
                                                onTrackClick = onTrackClick,
                                                onOpenPlaylistDetail = { index ->
                                                    coverTransitionCoordinator?.startOpening(playlistCoverTransitionKey(index))
                                                    push(PlaylistDetailRoute(index))
                                                },
                                                onOpenStats = { push(StatsRoute) },
                                            )
                                        } else {
                                            HomeScreenM3(
                                                libraryViewModel = viewModel(),
                                                playerViewModel = playerViewModel,
                                                hasMiniPlayer = hasMiniPlayer,
                                                onTrackClick = onTrackClick,
                                                onOpenPlaylistDetail = { index ->
                                                    coverTransitionCoordinator?.startOpening(playlistCoverTransitionKey(index))
                                                    push(PlaylistDetailRoute(index))
                                                },
                                                onOpenStats = { push(StatsRoute) },
                                            )
                                        }
                                        1 -> dev.shephard.player.ui.screens.LibraryScreen(
                                            useMiuix = useMiuix,
                                            libraryViewModel = viewModel(),
                                            playerViewModel = playerViewModel,
                                            hasMiniPlayer = hasMiniPlayer,
                                            onTrackClick = onTrackClick,
                                            onPlaylistRemixClick = onPlaylistRemixClick,
                                            onOpenPlaylistDetail = { index ->
                                                coverTransitionCoordinator?.startOpening(playlistCoverTransitionKey(index))
                                                if (!useMiuix) coverTransitionCoordinator?.startOpening(playlistPlayTransitionKey(index))
                                                push(PlaylistDetailRoute(index))
                                            },
                                            onOpenAlbumDetail = { id, album, artist ->
                                                coverTransitionCoordinator?.startOpening(albumCoverTransitionKey(id, album, artist))
                                                push(AlbumDetailRoute(id, album, artist))
                                            },
                                        )
                                        2 -> if (useMiuix) {
                                            SettingsScreen(
                                                playerViewModel = playerViewModel,
                                                onOpenThemeSettings = { push(ThemeRoute) },
                                                onOpenPlayerSettings = { push(PlayerRoute) },
                                                onOpenAbout = { push(AboutRoute) },
                                                onOpenStats = { push(StatsRoute) },
                                                hasMiniPlayer = hasMiniPlayer,
                                            )
                                        } else {
                                            SettingsScreenM3(
                                                playerViewModel = playerViewModel,
                                                onOpenThemeSettings = { push(ThemeRoute) },
                                                onOpenPlayerSettings = { push(PlayerRoute) },
                                                onOpenAbout = { push(AboutRoute) },
                                                onOpenStats = { push(StatsRoute) },
                                                hasMiniPlayer = hasMiniPlayer,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = true,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .zIndex(1f),
                            enter = fadeIn(tween(200)) + slideInVertically(initialOffsetY = { it }),
                            exit = fadeOut(tween(150)) + slideOutVertically(targetOffsetY = { it })
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onSizeChanged { overlayHeight.value = with(overlayDensity) { it.height.toDp() } },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                MiniPlayerHost(
                                    playerViewModel = playerViewModel,
                                    useMiuix = useMiuix,
                                    onOpenNowPlaying = onOpenNowPlaying,
                                    onBoundsChanged = onMiniPlayerBoundsChanged,
                                    dockBounds = navigationDockBounds,
                                )
                                MainDock(
                                    preferences = preferences,
                                    useMiuix = useMiuix,
                                    selectedIndex = { mainPagerState.selectedPage },
                                    onSelected = { index -> mainPagerState.animateToPage(index) },
                                    onBoundsChanged = onNavigationDockBoundsChanged,
                                )
                            }
                        }
                    }
                }
            }
            entry<ThemeRoute>(swipeDismiss = swipeBackDirection) {
                NavEntryBackHandler(interceptPredictiveBack, ::pop) {
                    if (useMiuix) {
                        ThemeSettingsScreen(onBack = ::pop)
                    } else {
                        ThemeSettingsScreenM3(onBack = ::pop)
                    }
                }
            }
            entry<PlayerRoute>(swipeDismiss = swipeBackDirection) {
                NavEntryBackHandler(interceptPredictiveBack, ::pop) {
                    if (useMiuix) {
                        PlayerSettingsScreen(onBack = ::pop)
                    } else {
                        PlayerSettingsScreenM3(
                            onBack = ::pop,
                            playerViewModel = playerViewModel,
                            hasMiniPlayer = hasMiniPlayer,
                        )
                    }
                }
            }
            entry<AboutRoute>(swipeDismiss = swipeBackDirection) {
                NavEntryBackHandler(interceptPredictiveBack, ::pop) {
                    if (useMiuix) {
                        AboutSettingsScreen(onBack = ::pop)
                    } else {
                        AboutSettingsScreenM3(onBack = ::pop)
                    }
                }
            }
            entry<StatsRoute>(swipeDismiss = swipeBackDirection) {
                NavEntryBackHandler(interceptPredictiveBack, ::pop) {
                    if (useMiuix) {
                        StatsScreen(playerViewModel = playerViewModel, onBack = ::pop)
                    } else {
                        StatsScreenM3(playerViewModel = playerViewModel, onBack = ::pop)
                    }
                }
            }
            entry<AlbumDetailRoute>(transition = coverDetailFadeTransition, swipeDismiss = swipeBackDirection) { route ->
                NavEntryBackHandler(interceptPredictiveBack, ::pop) {
                    val coverKey = albumCoverTransitionKey(route.albumId, route.title, route.artist)
                    ObserveCoverTransitionBack(coverKey)
                    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()
                    val albumBackdrop = dev.shephard.player.ui.glass.rememberAppBlurBackdrop(LocalBlurEnabled.current)
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().then(if (albumBackdrop != null) Modifier.layerBackdrop(albumBackdrop) else Modifier)) {
                            dev.shephard.player.ui.screens.AlbumDetailScreen(
                                albumId = route.albumId, albumName = route.title, artist = route.artist,
                                useMiuix = useMiuix, player = playerViewModel, onBack = ::pop,
                                coverTransitionKey = coverKey,
                            )
                        }
                        Box(
                            Modifier
                                .align(if (isLandscape) Alignment.BottomStart else Alignment.BottomCenter)
                                .fillMaxWidth(if (isLandscape) 0.5f else 1f)
                        ) {
                            CompositionLocalProvider(LocalContentBackdrop provides albumBackdrop) {
                                MiniPlayerHost(
                                    playerViewModel = playerViewModel,
                                    useMiuix = useMiuix,
                                    onOpenNowPlaying = onOpenNowPlaying,
                                    onBoundsChanged = onMiniPlayerBoundsChanged,
                                    dockBounds = navigationDockBounds,
                                )
                            }
                        }
                    }
                }
            }
            entry<PlaylistDetailRoute>(transition = coverDetailFadeTransition, swipeDismiss = swipeBackDirection) { route ->
                NavEntryBackHandler(interceptPredictiveBack, ::pop) {
                    val coverKey = playlistCoverTransitionKey(route.index)
                    ObserveCoverTransitionBack(coverKey)
                    if (!useMiuix) ObserveCoverTransitionBack(playlistPlayTransitionKey(route.index))
                    val detailBackdrop = dev.shephard.player.ui.glass.rememberAppBlurBackdrop(LocalBlurEnabled.current)
                    Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().then(if (detailBackdrop != null) Modifier.layerBackdrop(detailBackdrop) else Modifier)) {
                    if (useMiuix) {
                        PlaylistDetailScreen(
                            playerViewModel = playerViewModel,
                            index = route.index,
                            onBack = ::pop,
                            coverTransitionKey = coverKey,
                            onTrackClick = onTrackClick,
                            onPlaylistRemixClick = onPlaylistRemixClick,
                        )
                    } else {
                        PlaylistDetailScreenM3(
                            playerViewModel = playerViewModel,
                            index = route.index,
                            onBack = ::pop,
                            coverTransitionKey = coverKey,
                            onTrackClick = onTrackClick,
                            onPlaylistRemixClick = onPlaylistRemixClick,
                        )
                    }
                    }
                    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()
                    Box(
                        Modifier
                            .align(if (isLandscape) Alignment.BottomStart else Alignment.BottomCenter)
                            .fillMaxWidth(if (isLandscape) 0.5f else 1f)
                    ) {
                        CompositionLocalProvider(LocalContentBackdrop provides detailBackdrop) {
                            MiniPlayerHost(
                                playerViewModel = playerViewModel,
                                useMiuix = useMiuix,
                                onOpenNowPlaying = onOpenNowPlaying,
                                onBoundsChanged = onMiniPlayerBoundsChanged,
                                dockBounds = navigationDockBounds,
                            )
                        }
                    }
                    }
                }
            }
        }
        block
    }

    CompositionLocalProvider(
        LocalBottomOverlayHeight provides overlayHeight,
    ) {
        Box(modifier = modifier) {
            key(useMiuix) {
                NavDisplay(
                    backStack = backStack,
                    modifier = Modifier.fillMaxSize(),
                    onBack = ::pop,
                    transition = transition,
                    effects = effects,
                    content = entryContent,
                )
            }
        }
    }
}

@Composable
private fun MainDock(
    preferences: PreferencesManager,
    useMiuix: Boolean,
    selectedIndex: () -> Int,
    onSelected: (Int) -> Unit,
    onBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit,
) {
    val initialAppleStyle = remember { kotlinx.coroutines.runBlocking { preferences.useAppleFloatingBar.first() } }
    val appleStyle by preferences.useAppleFloatingBar.collectAsState(initial = initialAppleStyle)
    Box(
        modifier = Modifier.fillMaxWidth().onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) },
    ) {
        when {
            appleStyle && useMiuix -> AppleFloatingDock(
                useMiuix = true,
                selectedIndex = selectedIndex,
                onSelected = onSelected,
            )
            !useMiuix -> M3NavigationDock(preferences = preferences, selectedIndex = selectedIndex, onSelected = onSelected)
            else -> MiuixNavigationDock(selectedIndex = selectedIndex, onSelected = onSelected)
        }
    }
}

@Composable
private fun M3NavigationDock(
    preferences: PreferencesManager,
    selectedIndex: () -> Int,
    onSelected: (Int) -> Unit,
) {
    val strings = LocalStrings.current
    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()
    val initialCorner = androidx.compose.runtime.remember { kotlinx.coroutines.runBlocking { preferences.m3NavBarCornerRadius.first() } }
    val cornerRadius by preferences.m3NavBarCornerRadius.collectAsState(initial = initialCorner)
    val insets = WindowInsets.safeDrawing.only(
        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
    )
    M3NavigationBar(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isLandscape) Modifier.height(68.dp) else Modifier)
            .clip(RoundedCornerShape(topStart = cornerRadius.dp, topEnd = cornerRadius.dp)),
        windowInsets = insets,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        bottomNavDestinations.forEachIndexed { index, dest ->
            val label = when (dest) {
                Destination.Home -> strings.home
                Destination.Library -> strings.library
                Destination.Settings -> strings.settings
            }
            M3NavigationBarItem(
                selected = selectedIndex() == index,
                onClick = { onSelected(index) },
                colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                ),
                icon = {
                    M3Icon(
                        imageVector = if (selectedIndex() == index) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = label,
                        modifier = Modifier,
                    )
                },
                label = {
                    M3Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                alwaysShowLabel = !isLandscape,
            )
        }
    }
}

@Composable
private fun MiuixNavigationDock(
    selectedIndex: () -> Int,
    onSelected: (Int) -> Unit,
) {
    val blurOn = LocalBlurEnabled.current
    val backdrop = LocalContentBackdrop.current
    val blurActive = blurOn && backdrop != null
    val barColor = if (blurActive) Color.Transparent else MiuixAppTheme.colorScheme.surface
    val strings = LocalStrings.current
    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()
    val density = LocalDensity.current
    var dockHeight by remember { androidx.compose.runtime.mutableStateOf(0.dp) }
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Reduced blur for the half-dock bottom dim (as per spec: from half-dock to bottom, reduced effect)
    val reducedBlurModifier = if (blurActive && backdrop != null) {
        Modifier.miuixBlurSurface(
            backdrop = backdrop,
            shape = RectangleShape,
            blurRadius = 12f,
            tintAlpha = 0.45f,
            fallbackColor = MiuixAppTheme.colorScheme.surface.copy(alpha = 0.92f)
        )
    } else Modifier.background(barColor.copy(alpha = 0.96f))

    Box(modifier = Modifier.fillMaxWidth()) {
        // Fixed dim from half-dock height to screen bottom with reduced blur effect
        // This reuses the topBar blur recipe but with half the dock as anchor
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(dockHeight / 2 + bottomInset)
                .align(Alignment.BottomCenter)
                .then(reducedBlurModifier)
        )
        Box(
            modifier = Modifier
                .onSizeChanged { dockHeight = with(density) { it.height.toDp() } }
                .then(
                    if (blurActive && backdrop != null) {
                        Modifier.miuixBlurSurface(backdrop = backdrop, shape = RectangleShape, blurRadius = 25f, tintAlpha = .8f,
                            fallbackColor = MiuixAppTheme.colorScheme.surface)
                    } else Modifier
                )
                .background(barColor)
        ) {
            NavigationBar(color = barColor) {
                bottomNavDestinations.forEachIndexed { index, dest ->
                    val isSelected = selectedIndex() == index
                    val label = when (dest) {
                        Destination.Home -> strings.home
                        Destination.Library -> strings.library
                        Destination.Settings -> strings.settings
                    }
                    val labelColor = if (isSelected) {
                        MiuixAppTheme.colorScheme.primary
                    } else {
                        top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceContainer.copy(
                            alpha = NavigationBarDefaults.UnselectedAlpha,
                        )
                    }
                    val iconColor = if (isSelected) MiuixAppTheme.colorScheme.primary else labelColor
                    Column(
                        modifier = Modifier
                            .height(NavigationBarDefaults.ItemHeight)
                            .weight(1f)
                            .selectable(
                                selected = isSelected,
                                onClick = { onSelected(index) },
                                role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Top,
                    ) {
                        if (isLandscape && !isSelected) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                dev.shephard.player.ui.miuix.Icon(
                                    imageVector = dest.unselectedIcon,
                                    contentDescription = label,
                                    modifier = Modifier.size(NavigationBarDefaults.IconSize),
                                    tint = iconColor,
                                )
                            }
                        } else {
                            dev.shephard.player.ui.miuix.Icon(
                                imageVector = if (!isLandscape || isSelected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = null,
                                modifier = Modifier.padding(top = NavigationBarDefaults.IconTopPadding)
                                    .size(NavigationBarDefaults.IconSize),
                                tint = iconColor,
                            )
                            dev.shephard.player.ui.miuix.Text(
                                text = label,
                                fontSize = NavigationBarDefaults.LabelFontSize,
                                fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                color = labelColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(bottom = NavigationBarDefaults.BottomPadding),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleFloatingDock(
    useMiuix: Boolean,
    selectedIndex: () -> Int,
    onSelected: (Int) -> Unit,
) {
    val blurOn = LocalBlurEnabled.current
    val glassOn = LocalLiquidGlassEnabled.current
    val contentBackdrop = LocalContentBackdrop.current
    val effectiveBackdrop: top.yukonga.miuix.kmp.blur.Backdrop = when {
        contentBackdrop != null -> contentBackdrop
        else -> rememberLayerBackdrop()
    }
    val mode = when {
        useMiuix && blurOn && glassOn && isLiquidGlassSupported -> FloatingBottomBarMode.LiquidGlass
        useMiuix && blurOn -> FloatingBottomBarMode.Blur
        else -> FloatingBottomBarMode.None
    }
    val strings = LocalStrings.current
    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()
    val contentColor = if (useMiuix) MiuixAppTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.onSurface
    val barColors = if (useMiuix) {
        FloatingBottomBarDefaults.colors(contentColor = contentColor)
    } else {
        FloatingBottomBarDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            indicatorColor = MaterialTheme.colorScheme.primary,
            contentColor = contentColor,
        )
    }
    val labelOf: (Destination) -> String = { dest ->
        when (dest) {
            Destination.Home -> strings.home
            Destination.Library -> strings.library
            Destination.Settings -> strings.settings
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(
                bottom = 12.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            ),
        contentAlignment = Alignment.Center
    ) {
    FloatingBottomBar(
        items = bottomNavDestinations,
        selectedIndex = selectedIndex,
        onSelected = onSelected,
        backdrop = effectiveBackdrop,
        mode = mode,
        colors = barColors,
        iconContent = { dest, index ->
            val icon = if ((useMiuix && !isLandscape) || index == selectedIndex()) dest.selectedIcon else dest.unselectedIcon
            if (useMiuix) {
                dev.shephard.player.ui.miuix.Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier,
                )
            } else {
                M3Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier,
                )
            }
        },
        labelContent = { dest, index ->
            if (!isLandscape || index == selectedIndex()) {
                if (useMiuix) {
                    dev.shephard.player.ui.miuix.Text(
                        text = labelOf(dest),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Visible,
                    )
                } else {
                    M3Text(
                        text = labelOf(dest),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                    )
                }
            }
        },
    )
    }
}

@Composable
private fun MiniPlayerHost(
    playerViewModel: PlayerViewModel,
    useMiuix: Boolean,
    onOpenNowPlaying: () -> Unit,
    onBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit,
    dockBounds: androidx.compose.ui.geometry.Rect?,
) {
    val visible by remember(playerViewModel) {
        playerViewModel.uiState
            .map { it.currentTrack != null }
            .distinctUntilChanged()
    }.collectAsState(
        initial = playerViewModel.uiState.value.currentTrack != null
    )
    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()

    AnimatedVisibility(
        visible = visible,
        modifier = Modifier
            .then(
                if (isLandscape) Modifier.widthIn(max = LandscapeMiniPlayerMaxWidth)
                else Modifier.fillMaxWidth()
            )
            .swipeDownToStop(
            targetBounds = dockBounds,
            resetKey = visible,
            onStop = { playerViewModel.closePlayer() },
        ),
        enter = fadeIn(tween(200)) + slideInVertically(
            initialOffsetY = { it / 2 },
            animationSpec = androidx.compose.animation.core.spring(0.85f, 300f)
        ),
        exit = fadeOut(tween(150)) + slideOutVertically(targetOffsetY = { it / 2 })
    ) {
        val playerState by playerViewModel.uiState.collectAsState()
        if (useMiuix) {
            MiniPlayer(
                state = playerState,
                progressFlow = playerViewModel.progress,
                onClick = onOpenNowPlaying,
                onPlayPauseClick = { playerViewModel.togglePlayPause() },
                onNextClick = { playerViewModel.skipToNext() },
                onPreviousClick = { playerViewModel.skipToPrevious() },
                onSeekPreview = playerViewModel::onSeekPreview,
                onSeekCommit = playerViewModel::onSeekCommit,
                onBoundsChanged = onBoundsChanged,
            )
        } else {
            M3MiniPlayer(
                state = playerState,
                progressFlow = playerViewModel.progress,
                onClick = onOpenNowPlaying,
                onPlayPauseClick = { playerViewModel.togglePlayPause() },
                onNextClick = { playerViewModel.skipToNext() },
                onPreviousClick = { playerViewModel.skipToPrevious() },
                onSeekPreview = playerViewModel::onSeekPreview,
                onSeekCommit = playerViewModel::onSeekCommit,
                onBoundsChanged = onBoundsChanged,
            )
        }
    }
}

@Composable
internal fun NavEntryBackHandler(
    interceptPredictiveBack: Boolean,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val navigationEventState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = navigationEventState,
        isBackEnabled = interceptPredictiveBack,
        onBackCompleted = onBack,
    )
    content()
}
