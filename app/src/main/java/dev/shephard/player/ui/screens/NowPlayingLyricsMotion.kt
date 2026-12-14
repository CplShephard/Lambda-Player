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
