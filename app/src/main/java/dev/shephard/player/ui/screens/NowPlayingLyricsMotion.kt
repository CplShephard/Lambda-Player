// SPDX-License-Identifier: GPL-3.0-only
package dev.shephard.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Shared portrait geometry for the single artwork/title hero as it moves into lyrics mode. */
internal data class PortraitNowPlayingHeroLayout(
    val artworkLeft: Dp,
    val artworkTop: Dp,
    val artworkSize: Dp,
    val metadataLeft: Dp,
    val metadataTop: Dp,
    val metadataWidth: Dp,
    val metadataHeight: Dp,
    val lyricsContentTopInset: Dp,
)

internal fun portraitNowPlayingHeroLayout(
    maxWidth: Dp,
    maxHeight: Dp,
    lyricsProgress: Float,
): PortraitNowPlayingHeroLayout {
    val progress = lyricsProgress.coerceIn(0f, 1f)
    val compactArtworkSize = 76.dp
    val compactArtworkLeft = 16.dp
    val compactArtworkTop = 14.dp
    val metadataHeight = 64.dp

    // Leave a stable lane for metadata and the bottom transport stack on compact/tall screens.
    // The cover never collides with the seek bar on short portrait windows.
    val expandedArtworkSize = minOf(
        (maxWidth - 52.dp).coerceAtLeast(140.dp),
        350.dp,
        (maxHeight - 332.dp).coerceAtLeast(140.dp),
    )
    val expandedArtworkLeft = (maxWidth - expandedArtworkSize) / 2f
    val expandedArtworkTop = 18.dp

    val expandedMetadataLeft = 28.dp
    val expandedMetadataTop = expandedArtworkTop + expandedArtworkSize + 18.dp
    val expandedMetadataWidth = (maxWidth - 56.dp).coerceAtLeast(120.dp)
    val compactMetadataLeft = compactArtworkLeft + compactArtworkSize + 14.dp
    val compactMetadataTop = compactArtworkTop + (compactArtworkSize - metadataHeight) / 2f
    val compactMetadataWidth = (maxWidth - compactMetadataLeft - 20.dp).coerceAtLeast(100.dp)

    return PortraitNowPlayingHeroLayout(
        artworkLeft = lerpNowPlayingDp(expandedArtworkLeft, compactArtworkLeft, progress),
        artworkTop = lerpNowPlayingDp(expandedArtworkTop, compactArtworkTop, progress),
        artworkSize = lerpNowPlayingDp(expandedArtworkSize, compactArtworkSize, progress),
        metadataLeft = lerpNowPlayingDp(expandedMetadataLeft, compactMetadataLeft, progress),
        metadataTop = lerpNowPlayingDp(expandedMetadataTop, compactMetadataTop, progress),
        metadataWidth = lerpNowPlayingDp(expandedMetadataWidth, compactMetadataWidth, progress),
        metadataHeight = metadataHeight,
        lyricsContentTopInset = compactArtworkTop + compactArtworkSize + 20.dp,
    )
}

internal fun lerpNowPlayingDp(start: Dp, end: Dp, fraction: Float): Dp =
    start + (end - start) * fraction.coerceIn(0f, 1f)

/**
 * Lyrics mode leaves the transport visible initially, then gets out of the way while music plays.
 * A new interaction restarts the timer; pausing or opening a modal always restores the controls.
 */
@Composable
internal fun rememberLyricsControlsHidden(
    lyricsMode: Boolean,
    isPlaying: Boolean,
    trackId: Long?,
    interactionEpoch: Int,
    isModalOpen: Boolean,
): Boolean {
    var hidden by remember(trackId) { mutableStateOf(false) }

    LaunchedEffect(lyricsMode, isPlaying, trackId, interactionEpoch, isModalOpen) {
        if (!lyricsMode || !isPlaying || isModalOpen) {
            hidden = false
            return@LaunchedEffect
        }
        hidden = false
        delay(4_000L)
        hidden = true
    }

    return hidden
}

/** GlowMusic-inspired four-tier slide/fade for the transport stack, adapted to Compose. */
@Composable
internal fun NowPlayingControlTier(
    visible: Boolean,
    travelDistance: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(animationSpec = spring(dampingRatio = 1.16f, stiffness = 300f)) +
            slideInVertically(animationSpec = spring(dampingRatio = 1.16f, stiffness = 300f)) { height -> height / 3 },
        exit = fadeOut(animationSpec = spring(dampingRatio = 0.99f, stiffness = 986f)) +
            slideOutVertically(animationSpec = spring(dampingRatio = 0.99f, stiffness = 986f)) { height ->
                height + with(density) { travelDistance.roundToPx() }
            },
    ) {
        content()
    }
}
