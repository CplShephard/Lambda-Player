// SPDX-License-Identifier: GPL-3.0-only
package dev.shephard.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import dev.shephard.player.data.slideForwardInQueue
import dev.shephard.player.data.trackById
import dev.shephard.player.player.PlayerUiState
import dev.shephard.player.ui.glass.LocalBlurEnabled
import dev.shephard.player.ui.glass.LocalContentBackdrop
import dev.shephard.player.ui.glass.LocalLiquidGlassEnabled
import dev.shephard.player.ui.glass.isLiquidGlassSupported
import dev.shephard.player.ui.glass.miuixBlurSurface
import dev.shephard.player.ui.i18n.LocalStrings
import dev.shephard.player.ui.miuix.Icon
import dev.shephard.player.ui.miuix.MiuixAppTheme
import dev.shephard.player.ui.miuix.Text
import dev.shephard.player.ui.navigation.NowPlayingTransitionElement
import dev.shephard.player.ui.navigation.nowPlayingTransitionBackgroundSource
import dev.shephard.player.ui.navigation.nowPlayingTransitionSource

/** Compact GlowMusic-style glass dock. The cover/title area opens the full player. */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    onClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    /** Larger pop-up variant used inside playlist detail screens. */
    large: Boolean = false,
    enableNowPlayingTransition: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack ?: return
    val blurEnabled = LocalBlurEnabled.current
    val glassEnabled = LocalLiquidGlassEnabled.current && isLiquidGlassSupported
    val backdrop = LocalContentBackdrop.current
    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()
    val shape = RoundedCornerShape(32.dp)
    val artSize = if (large) 38.dp else 32.dp
    val buttonSize = if (large) 40.dp else 36.dp
    val iconSize = if (large) 20.dp else 18.dp
    val surfaceColor = MiuixAppTheme.colorScheme.surface
    val titleColor = MiuixAppTheme.colorScheme.onBackground
    val artistColor = MiuixAppTheme.colorScheme.onSurfaceVariant
    val controlColor = if (MiuixAppTheme.colorScheme.surfaceVariant.luminance() > 0.5f) {
        Color.Black.copy(alpha = 0.82f)
    } else {
        Color.White.copy(alpha = 0.88f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (large) 8.dp else 15.dp, vertical = if (large) 8.dp else 5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (large) 58.dp else 52.dp)
                .clip(shape)
                .then(
                    if (blurEnabled && backdrop != null) {
                        Modifier.miuixBlurSurface(
                            backdrop = backdrop,
                            shape = shape,
                            blurRadius = if (glassEnabled) 30f else 24f,
                            tintAlpha = if (glassEnabled) 0.52f else 0.78f,
                            tintColor = surfaceColor,
                            fallbackColor = surfaceColor,
                        )
                    } else {
                        Modifier.background(surfaceColor)
                    },
                )
                .then(
                    if (enableNowPlayingTransition) {
                        Modifier.nowPlayingTransitionBackgroundSource(
                            color = surfaceColor,
                            cornerRadius = 32.dp,
                        )
                    } else Modifier
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedContent(
                    targetState = track.id,
                    transitionSpec = {
                        val direction = if (slideForwardInQueue(state.queue, initialState, targetState)) {
                            AnimatedContentTransitionScope.SlideDirection.Left
                        } else {
                            AnimatedContentTransitionScope.SlideDirection.Right
                        }
                        (slideIntoContainer(direction, tween(260)) + fadeIn(tween(180)) + scaleIn(initialScale = 0.94f))
                            .togetherWith(slideOutOfContainer(direction, tween(220)) + fadeOut(tween(140)) + scaleOut(targetScale = 0.94f))
                    },
                    label = "glowMiniArtworkAndMetadata",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .bounceClick(pressScale = 0.98f, onClick = onClick),
                ) { trackId ->
                    val displayTrack = state.queue.trackById(trackId) ?: track
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(artSize)
                                .clip(RoundedCornerShape(7.dp))
                                .background(MiuixAppTheme.colorScheme.background)
                                .then(
                                    if (enableNowPlayingTransition) {
                                        Modifier.nowPlayingTransitionSource(
                                            element = NowPlayingTransitionElement.Cover,
                                            cornerRadius = 7.dp,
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
                            contentAlignment = Alignment.Center,
                        ) {
                            var artLoaded by remember(trackId) { mutableStateOf(false) }
                            AsyncImage(
                                model = displayTrack.albumArtUri,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(artSize)
                                    .clip(RoundedCornerShape(7.dp)),
                                contentScale = ContentScale.Crop,
                                onState = { artLoaded = it is AsyncImagePainter.State.Success },
                            )
                            if (!artLoaded) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    tint = MiuixAppTheme.colorScheme.primary,
                                    modifier = Modifier.size(if (large) 22.dp else 19.dp),
                                )
                            }
                            SilentVideoCover(displayTrack.albumArtUri, Modifier.matchParentSize())
                        }

                        Column(
                            modifier = Modifier.padding(start = 10.dp, end = 8.dp),
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = displayTrack.title,
                                style = MiuixAppTheme.typography.bodyLarge.copy(fontSize = if (large) 15.sp else 14.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (enableNowPlayingTransition) {
                                    Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.Title) { progress ->
                                        PlayerTextTransitionSnapshot(
                                            text = displayTrack.title,
                                            progress = progress,
                                            useMiuix = true,
                                            sourceFontSizeSp = if (large) 15f else 14f,
                                            targetFontSizeSp = MiuixAppTheme.typography.titleLarge.fontSize.value,
                                            sourceColor = titleColor,
                                            targetColor = Color.White,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                } else Modifier,
                            )
                            Text(
                                text = displayTrack.artist,
                                style = MiuixAppTheme.typography.bodyMedium.copy(fontSize = if (large) 12.sp else 11.sp),
                                color = artistColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (enableNowPlayingTransition) {
                                    Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.Artist) { progress ->
                                        PlayerTextTransitionSnapshot(
                                            text = displayTrack.artist,
                                            progress = progress,
                                            useMiuix = true,
                                            sourceFontSizeSp = if (large) 12f else 11f,
                                            targetFontSizeSp = MiuixAppTheme.typography.bodyMedium.fontSize.value,
                                            sourceColor = artistColor,
                                            targetColor = Color.White.copy(alpha = 0.7f),
                                            fontWeight = FontWeight.Normal,
                                        )
                                    }
                                } else Modifier,
                            )
                        }
                    }
                }

                MiuixPlayPauseButton(
                    isPlaying = state.isPlaying,
                    onClick = onPlayPauseClick,
                    playDescription = LocalStrings.current.play,
                    pauseDescription = LocalStrings.current.pause,
                    tint = controlColor,
                    modifier = Modifier
                        .size(buttonSize)
                        .clip(RoundedCornerShape(50))
                        .then(
                            if (enableNowPlayingTransition) {
                                Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.PlayPause) { progress ->
                                    PlayerTransportTransitionSnapshot(
                                        element = TransportTransitionElement.PlayPause,
                                        isPlaying = state.isPlaying,
                                        progress = progress,
                                        useMiuix = true,
                                        sourceIconColor = controlColor,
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
                    pressScale = 0.94f,
                )

                BouncyIconButton(
                    onClick = onNextClick,
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .size(buttonSize)
                        .then(
                            if (enableNowPlayingTransition) {
                                Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.Next) { progress ->
                                    PlayerTransportTransitionSnapshot(
                                        element = TransportTransitionElement.Next,
                                        isPlaying = state.isPlaying,
                                        progress = progress,
                                        useMiuix = true,
                                        sourceIconColor = controlColor,
                                        targetIconColor = Color.White,
                                        sourceIconSizeDp = iconSize.value,
                                        targetIconSizeDp = if (isLandscape) 22f else 36f,
                                        sourceCornerRadiusDp = 0f,
                                        targetCornerRadiusDp = 0f,
                                    )
                                }
                            } else Modifier
                        ),
                    painter = androidx.compose.ui.res.painterResource(dev.shephard.player.R.drawable.ic_nowplaying_fforward),
                    contentDescription = LocalStrings.current.next,
                    tint = controlColor,
                    iconSize = iconSize,
                )
            }
        }
    }
}
