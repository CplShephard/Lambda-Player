package dev.shephard.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import dev.shephard.player.ui.miuix.Icon
import dev.shephard.player.ui.miuix.MiuixAppTheme
import dev.shephard.player.ui.miuix.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import dev.shephard.player.data.slideForwardInQueue
import dev.shephard.player.data.trackById
import dev.shephard.player.player.PlaybackProgress
import dev.shephard.player.player.PlayerUiState
import dev.shephard.player.ui.glass.LocalBlurEnabled
import dev.shephard.player.ui.glass.LocalContentBackdrop
import dev.shephard.player.ui.glass.LocalLiquidGlassEnabled
import dev.shephard.player.ui.glass.isLiquidGlassSupported
import dev.shephard.player.ui.glass.miuixBlurSurface
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import dev.shephard.player.ui.i18n.LocalStrings
import dev.shephard.player.ui.navigation.NowPlayingTransitionElement
import dev.shephard.player.ui.navigation.nowPlayingTransitionBackgroundSource
import dev.shephard.player.ui.navigation.nowPlayingTransitionSource

@Composable
fun MiniPlayer(
    state: PlayerUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    onClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit = {},
    onSeekPreview: (Long) -> Unit = {},
    onSeekCommit: (Long) -> Unit = {},
    /** Larger pop-up variant used inside playlist detail screens. */
    large: Boolean = false,
    enableNowPlayingTransition: Boolean = false,
    modifier: Modifier = Modifier
) {
    val track = state.currentTrack ?: return
    val context = LocalContext.current
    val prefs = remember(context) { dev.shephard.player.player.PreferencesManager(context) }
    val initialAppleFloating = remember { kotlinx.coroutines.runBlocking { prefs.useAppleFloatingBar.first() } }
    val isAppleFloatingEnabled by prefs.useAppleFloatingBar.collectAsState(initial = initialAppleFloating)

    val blurEnabled = LocalBlurEnabled.current
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current && isLiquidGlassSupported
    val contentBackdrop = LocalContentBackdrop.current
    val miniPlayerShape = RoundedCornerShape(14.dp)
    val artSize = if (large) 52.dp else 48.dp
    val buttonSize = if (large) 48.dp else 48.dp
    val iconSize = if (large) 28.dp else 28.dp
    // Deterministic theme detection: a light surface means a light theme, so the bar is black;
    // a dark surface means a dark theme, so the bar is white.
    val isLightSurface = MiuixAppTheme.colorScheme.surfaceVariant.luminance() > 0.5f
    val progressActive = if (isLightSurface) Color.Black else Color.White
    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()

    Column(
        modifier = modifier
            .fillMaxWidth()
            // 15dp (was 16dp) on each side: the pop-up is 2dp wider overall; large variant is wider still.
            .padding(horizontal = if (large) 8.dp else 15.dp, vertical = if (large) 10.dp else 6.dp)
    ) {
        val isFloatingBarOn = isAppleFloatingEnabled
        val blurActive = blurEnabled && contentBackdrop != null
        val solidColor = if (isFloatingBarOn) MiuixAppTheme.colorScheme.surfaceVariant else MiuixAppTheme.colorScheme.surface
        // Keep the mini-player's translucent tint aligned with whichever Miuix dock is active.
        // The floating dock uses surfaceContainer (.65 blur / .4 Liquid Glass); the standard
        // dock uses surface at .8. miuixBlurSurface applies a .6 multiplier in Glass mode.
        val blurTintColor = if (isFloatingBarOn) MiuixAppTheme.colorScheme.surfaceContainer else MiuixAppTheme.colorScheme.surface
        val blurTintAlpha = when {
            !isFloatingBarOn -> 0.8f
            liquidGlassEnabled -> 2f / 3f
            else -> 0.65f
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(miniPlayerShape)
                .then(
                    if (blurActive) {
                        Modifier.miuixBlurSurface(
                            backdrop = contentBackdrop,
                            shape = miniPlayerShape,
                            blurRadius = if (isFloatingBarOn) 28f else 25f,
                            tintAlpha = blurTintAlpha,
                            tintColor = blurTintColor,
                            fallbackColor = solidColor
                        )
                    } else {
                        Modifier.background(solidColor)
                    }
                )
                .then(
                    if (liquidGlassEnabled && blurActive) {
                        Modifier.border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.12f),
                            shape = miniPlayerShape,
                        )
                    } else Modifier
                )
                .then(
                    if (enableNowPlayingTransition) {
                        Modifier.nowPlayingTransitionBackgroundSource(
                            color = solidColor,
                            cornerRadius = 14.dp,
                        )
                    } else Modifier
                )
                .bounceClick(pressScale = 0.97f) { onClick() }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (large) 10.dp else 8.dp,
                        end = if (large) 10.dp else 8.dp,
                        top = if (large) 12.dp else 10.dp,
                        bottom = 16.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = track.id,
                    transitionSpec = {
                        val dir = if (slideForwardInQueue(state.queue, initialState, targetState))
                            AnimatedContentTransitionScope.SlideDirection.Left
                        else
                            AnimatedContentTransitionScope.SlideDirection.Right
                        (slideIntoContainer(dir, tween(300)) + fadeIn() + scaleIn(initialScale = 0.90f))
                            .togetherWith(slideOutOfContainer(dir, tween(300)) + fadeOut() + scaleOut(targetScale = 0.90f))
                    },
                    label = "miniArtAndInfo",
                    modifier = Modifier.weight(1f)
                ) { trackId ->
                    val displayTrack = state.queue.trackById(trackId) ?: track
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(artSize)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MiuixAppTheme.colorScheme.background)
                                .then(
                                    if (enableNowPlayingTransition) {
                                        Modifier.nowPlayingTransitionSource(
                                            element = NowPlayingTransitionElement.Cover,
                                            cornerRadius = 8.dp,
                                        ) { _ ->
                                            PlayerCoverTransitionSnapshot(
                                                track = displayTrack,
                                                placeholderColor = MiuixAppTheme.colorScheme.background,
                                                placeholderContentColor = MiuixAppTheme.colorScheme.primary,
                                                useMiuix = true,
                                            )
                                        }
                                    } else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            var artLoaded by remember(trackId) { mutableStateOf(false) }
                            AsyncImage(
                                model = displayTrack.albumArtUri,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(artSize)
                                    .clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop,
                                onState = { imageState ->
                                    artLoaded = imageState is AsyncImagePainter.State.Success
                                }
                            )
                            if (!artLoaded) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    tint = MiuixAppTheme.colorScheme.primary,
                                    modifier = Modifier.size(if (large) 26.dp else 24.dp)
                                )
                            }
                            SilentVideoCover(displayTrack.albumArtUri, Modifier.matchParentSize())
                        }
                        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(
                                text = displayTrack.title,
                                style = MiuixAppTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixAppTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (enableNowPlayingTransition) {
                                    Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.Title) { transitionProgress ->
                                        PlayerTextTransitionSnapshot(
                                            text = displayTrack.title,
                                            progress = transitionProgress,
                                            useMiuix = true,
                                            sourceFontSizeSp = MiuixAppTheme.typography.bodyLarge.fontSize.value,
                                            targetFontSizeSp = MiuixAppTheme.typography.titleLarge.fontSize.value,
                                            sourceColor = MiuixAppTheme.colorScheme.onBackground,
                                            targetColor = Color.White,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                } else Modifier,
                            )
                            Text(
                                text = displayTrack.artist,
                                style = MiuixAppTheme.typography.bodyMedium,
                                color = MiuixAppTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (enableNowPlayingTransition) {
                                    Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.Artist) { transitionProgress ->
                                        PlayerTextTransitionSnapshot(
                                            text = displayTrack.artist,
                                            progress = transitionProgress,
                                            useMiuix = true,
                                            sourceFontSizeSp = MiuixAppTheme.typography.bodyMedium.fontSize.value,
                                            targetFontSizeSp = MiuixAppTheme.typography.bodyMedium.fontSize.value,
                                            sourceColor = MiuixAppTheme.colorScheme.onSurfaceVariant,
                                            targetColor = Color.White.copy(alpha = 0.7f),
                                            fontWeight = FontWeight.Normal,
                                        )
                                    }
                                } else Modifier,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(buttonSize)
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (enableNowPlayingTransition) {
                                Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.Previous) { transitionProgress ->
                                    PlayerTransportTransitionSnapshot(
                                        element = TransportTransitionElement.Previous,
                                        isPlaying = state.isPlaying,
                                        progress = transitionProgress,
                                        useMiuix = true,
                                        sourceIconColor = MiuixAppTheme.colorScheme.onBackground,
                                        targetIconColor = Color.White,
                                        sourceIconSizeDp = iconSize.value,
                                        targetIconSizeDp = if (isLandscape) 22f else 36f,
                                        sourceCornerRadiusDp = 0f,
                                        targetCornerRadiusDp = 0f,
                                    )
                                }
                            } else Modifier
                        )
                        .bounceClick(pressScale = 0.92f) { onPreviousClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = androidx.compose.ui.res.painterResource(dev.shephard.player.R.drawable.ic_nowplaying_rewind),
                        contentDescription = LocalStrings.current.previous,
                        tint = MiuixAppTheme.colorScheme.onBackground,
                        modifier = Modifier.size(iconSize)
                    )
                }

                MiuixPlayPauseButton(
                    isPlaying = state.isPlaying,
                    onClick = onPlayPauseClick,
                    playDescription = LocalStrings.current.play,
                    pauseDescription = LocalStrings.current.pause,
                    tint = MiuixAppTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (enableNowPlayingTransition) {
                                Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.PlayPause) { transitionProgress ->
                                    PlayerTransportTransitionSnapshot(
                                        element = TransportTransitionElement.PlayPause,
                                        isPlaying = state.isPlaying,
                                        progress = transitionProgress,
                                        useMiuix = true,
                                        sourceIconColor = MiuixAppTheme.colorScheme.onBackground,
                                        targetIconColor = Color.White,
                                        sourceIconSizeDp = iconSize.value,
                                        targetIconSizeDp = if (isLandscape) 28f else 40f,
                                        sourceCornerRadiusDp = 0f,
                                        targetCornerRadiusDp = 0f,
                                    )
                                }
                            } else Modifier
                        ),
                    buttonSize = buttonSize,
                    iconSize = iconSize,
                    pressScale = 0.92f,
                )

                Box(
                    modifier = Modifier
                        .size(buttonSize)
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (enableNowPlayingTransition) {
                                Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.Next) { transitionProgress ->
                                    PlayerTransportTransitionSnapshot(
                                        element = TransportTransitionElement.Next,
                                        isPlaying = state.isPlaying,
                                        progress = transitionProgress,
                                        useMiuix = true,
                                        sourceIconColor = MiuixAppTheme.colorScheme.onBackground,
                                        targetIconColor = Color.White,
                                        sourceIconSizeDp = iconSize.value,
                                        targetIconSizeDp = if (isLandscape) 22f else 36f,
                                        sourceCornerRadiusDp = 0f,
                                        targetCornerRadiusDp = 0f,
                                    )
                                }
                            } else Modifier
                        )
                        .bounceClick(pressScale = 0.92f) { onNextClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = androidx.compose.ui.res.painterResource(dev.shephard.player.R.drawable.ic_nowplaying_fforward),
                        contentDescription = LocalStrings.current.next,
                        tint = MiuixAppTheme.colorScheme.onBackground,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }

            MiniPlayerProgressBar(
                progressFlow = progressFlow,
                isPlaying = state.isPlaying,
                activeColor = progressActive,
                inactiveColor = progressActive.copy(alpha = 0.25f),
                onSeekPreview = onSeekPreview,
                onSeekCommit = onSeekCommit,
                enableNowPlayingTransition = enableNowPlayingTransition,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // Give the seek bar the same short lower row as the M3 mini-player.
                    .height(16.dp)
                    // Keep the track inset from the card edge and slightly above its bottom.
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 4.dp)
            )
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    progressFlow: StateFlow<PlaybackProgress>,
    isPlaying: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    enableNowPlayingTransition: Boolean,
    modifier: Modifier = Modifier
) {
    val progress by progressFlow.collectAsState()
    val smooth = rememberSmoothProgressFraction(
        positionMs = progress.positionMs,
        durationMs = progress.durationMs,
        isPlaying = isPlaying,
    )
    val duration = progress.durationMs
    val progressModifier = if (enableNowPlayingTransition) {
        modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.Progress) { transitionProgress ->
            PlayerProgressTransitionSnapshot(
                fraction = smooth,
                progress = transitionProgress,
                useM3Wave = false,
                isPlaying = isPlaying,
                sourceActiveColor = activeColor,
                targetActiveColor = Color.White,
                sourceTrackColor = inactiveColor,
                targetTrackColor = Color.White.copy(alpha = 0.3f),
                sourceStrokeDp = 6f,
                targetStrokeDp = 6f,
            )
        }
    } else modifier
    MinimalSeekBar(
        progress = smooth,
        onSeekPreview = { fraction ->
            if (duration > 0L) onSeekPreview((fraction * duration).toLong())
        },
        onSeekFinished = { fraction ->
            if (duration > 0L) onSeekCommit((fraction * duration).toLong())
        },
        modifier = progressModifier,
        trackHeight = 6.dp,
        thumbRadius = 0.dp,
        activeColor = activeColor,
        inactiveColor = inactiveColor,
        seekEnabled = false,
    )
}
