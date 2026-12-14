// SPDX-License-Identifier: GPL-3.0-only
package dev.shephard.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.shephard.player.data.AudioTrack
import dev.shephard.player.player.PlayerUiState
import dev.shephard.player.ui.i18n.LocalStrings
import dev.shephard.player.ui.navigation.NowPlayingTransitionElement
import dev.shephard.player.ui.navigation.nowPlayingTransitionBackgroundSource
import dev.shephard.player.ui.navigation.nowPlayingTransitionSource
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text

private val MiniPlayerM3Height = 64.dp
private val MiniPlayerM3CornerRadius = 24.dp

/** Material 3 compact dock, adapted to the PixelPlayerOSS album-tinted mini-player layout. */
@Composable
fun M3MiniPlayer(
    state: PlayerUiState,
    onClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    enableNowPlayingTransition: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack ?: return
    val coverAccent by animateColorAsState(
        targetValue = Color(state.glowColorArgb),
        animationSpec = tween(520),
        label = "miniPlayerCoverAccent",
    )
    val miniSurface by animateColorAsState(
        targetValue = lerp(MaterialTheme.colorScheme.surfaceContainerHigh, coverAccent, 0.44f),
        animationSpec = tween(520),
        label = "miniPlayerCoverSurface",
    )
    val foreground = miniPlayerContrastColor(miniSurface)
    val accentForeground = miniPlayerContrastColor(coverAccent)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(MiniPlayerM3CornerRadius),
        color = miniSurface,
        tonalElevation = 2.dp,
        shadowElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .then(
                if (enableNowPlayingTransition) {
                    Modifier.nowPlayingTransitionBackgroundSource(
                        color = miniSurface,
                        cornerRadius = MiniPlayerM3CornerRadius,
                    )
                } else Modifier
            ),
    ) {
        MiniPlayerM3Row(
            track = track,
            isPlaying = state.isPlaying,
            accentColor = coverAccent,
            accentForeground = accentForeground,
            surfaceForeground = foreground,
            enableNowPlayingTransition = enableNowPlayingTransition,
            onPlayPauseClick = onPlayPauseClick,
            onNextClick = onNextClick,
            onPreviousClick = onPreviousClick,
        )
    }
}

@Composable
private fun MiniPlayerM3Row(
    track: AudioTrack,
    isPlaying: Boolean,
    accentColor: Color,
    accentForeground: Color,
    surfaceForeground: Color,
    enableNowPlayingTransition: Boolean,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
) {
    val targetSurface = lerp(MaterialTheme.colorScheme.surface, accentColor, 0.25f)
    val targetSurfaceVariant = lerp(MaterialTheme.colorScheme.surfaceVariant, accentColor, 0.30f)
    val targetTextColor = miniPlayerContrastColor(targetSurface)
    val targetArtistColor = miniPlayerContrastColor(targetSurfaceVariant)
    val targetControlContainer = lerp(MaterialTheme.colorScheme.secondaryContainer, accentColor, 0.48f)
    val targetControlForeground = miniPlayerContrastColor(targetControlContainer)
    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(MiniPlayerM3Height)
            .padding(start = 10.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(lerp(MaterialTheme.colorScheme.surfaceContainerHighest, accentColor, 0.30f))
                .then(
                    if (enableNowPlayingTransition) {
                        Modifier.nowPlayingTransitionSource(
                            element = NowPlayingTransitionElement.Cover,
                            cornerRadius = 22.dp,
                        ) { _ ->
                            PlayerCoverTransitionSnapshot(
                                track = track,
                                placeholderColor = lerp(MaterialTheme.colorScheme.surfaceContainerHighest, accentColor, 0.30f),
                                placeholderContentColor = accentForeground,
                                useMiuix = false,
                            )
                        }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (track.albumArtUri != null) {
                androidx.compose.runtime.key(track.id) {
                    AsyncImage(
                        model = track.albumArtUri,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = accentForeground,
                    modifier = Modifier.size(20.dp),
                )
            }
            SilentVideoCover(track.albumArtUri, Modifier.matchParentSize())
        }

        Spacer(Modifier.width(12.dp))

        androidx.compose.foundation.layout.Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                ),
                color = surfaceForeground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (enableNowPlayingTransition) {
                    Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.Title) { progress ->
                        PlayerTextTransitionSnapshot(
                            text = track.title,
                            progress = progress,
                            useMiuix = false,
                            sourceFontSizeSp = 15f,
                            targetFontSizeSp = MaterialTheme.typography.titleLarge.fontSize.value,
                            sourceColor = surfaceForeground,
                            targetColor = targetTextColor,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                } else Modifier,
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = surfaceForeground.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (enableNowPlayingTransition) {
                    Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.Artist) { progress ->
                        PlayerTextTransitionSnapshot(
                            text = track.artist,
                            progress = progress,
                            useMiuix = false,
                            sourceFontSizeSp = 13f,
                            targetFontSizeSp = MaterialTheme.typography.bodyMedium.fontSize.value,
                            sourceColor = surfaceForeground.copy(alpha = 0.72f),
                            targetColor = targetArtistColor,
                            fontWeight = FontWeight.Normal,
                        )
                    }
                } else Modifier,
            )
        }

        Spacer(Modifier.width(8.dp))
        MiniPlayerM3CircleButton(
            size = 36.dp,
            containerColor = accentForeground.copy(alpha = 0.92f),
            contentColor = accentColor,
            onClick = onPreviousClick,
            modifier = if (enableNowPlayingTransition) {
                Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.Previous, cornerRadius = 18.dp) { progress ->
                    PlayerTransportTransitionSnapshot(
                        element = TransportTransitionElement.Previous,
                        isPlaying = isPlaying,
                        progress = progress,
                        useMiuix = false,
                        sourceIconColor = accentColor,
                        targetIconColor = targetControlForeground,
                        sourceContainerColor = accentForeground.copy(alpha = 0.92f),
                        targetContainerColor = targetControlContainer,
                        sourceIconSizeDp = 22f,
                        targetIconSizeDp = if (isLandscape) 20f else 32f,
                        sourceCornerRadiusDp = 18f,
                        targetCornerRadiusDp = if (isLandscape) 22f else 40f,
                    )
                }
            } else Modifier,
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = LocalStrings.current.previous,
                modifier = Modifier.size(22.dp),
            )
        }

        Spacer(Modifier.width(8.dp))
        MiniPlayerM3CircleButton(
            size = 36.dp,
            containerColor = accentColor,
            contentColor = accentForeground,
            onClick = onPlayPauseClick,
            modifier = if (enableNowPlayingTransition) {
                Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.PlayPause, cornerRadius = 18.dp) { progress ->
                    PlayerTransportTransitionSnapshot(
                        element = TransportTransitionElement.PlayPause,
                        isPlaying = isPlaying,
                        progress = progress,
                        useMiuix = false,
                        sourceIconColor = accentForeground,
                        targetIconColor = miniPlayerContrastColor(accentColor),
                        sourceContainerColor = accentColor,
                        targetContainerColor = accentColor,
                        sourceIconSizeDp = 22f,
                        targetIconSizeDp = if (isLandscape) 24f else 36f,
                        sourceCornerRadiusDp = 18f,
                        targetCornerRadiusDp = if (isPlaying) 26f else 60f,
                    )
                }
            } else Modifier,
        ) {
            AnimatedContent(
                targetState = isPlaying,
                transitionSpec = {
                    fadeIn(animationSpec = tween(150)).togetherWith(fadeOut(animationSpec = tween(100)))
                },
                label = "miniM3PlayPauseIcon",
            ) { playing ->
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playing) LocalStrings.current.pause else LocalStrings.current.play,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Spacer(Modifier.width(8.dp))
        MiniPlayerM3CircleButton(
            size = 36.dp,
            containerColor = accentForeground.copy(alpha = 0.92f),
            contentColor = accentColor,
            onClick = onNextClick,
            modifier = if (enableNowPlayingTransition) {
                Modifier.nowPlayingTransitionSource(NowPlayingTransitionElement.Next, cornerRadius = 18.dp) { progress ->
                    PlayerTransportTransitionSnapshot(
                        element = TransportTransitionElement.Next,
                        isPlaying = isPlaying,
                        progress = progress,
                        useMiuix = false,
                        sourceIconColor = accentColor,
                        targetIconColor = targetControlForeground,
                        sourceContainerColor = accentForeground.copy(alpha = 0.92f),
                        targetContainerColor = targetControlContainer,
                        sourceIconSizeDp = 22f,
                        targetIconSizeDp = if (isLandscape) 20f else 32f,
                        sourceCornerRadiusDp = 18f,
                        targetCornerRadiusDp = if (isLandscape) 22f else 40f,
                    )
                }
            } else Modifier,
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = LocalStrings.current.next,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun MiniPlayerM3CircleButton(
    size: androidx.compose.ui.unit.Dp,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
            .then(modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

private fun miniPlayerContrastColor(color: Color): Color =
    if (color.luminance() >= 0.56f) Color(0xFF17131A) else Color.White
