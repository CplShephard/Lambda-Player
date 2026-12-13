// SPDX-License-Identifier: GPL-3.0-only
package dev.shephard.player.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.shephard.player.data.AudioTrack
import dev.shephard.player.player.ImagePersistence
import dev.shephard.player.ui.miuix.MiuixAppTheme

/** The Miuix player backdrop: saturated, softly blurred album art under a dark readability wash. */
@Composable
internal fun MiuixNowPlayingBackground(
    track: AudioTrack?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val artUri = track?.albumArtUri
    val isAnimatedCover = remember(context, artUri) {
        artUri?.let { ImagePersistence.isAnimatedCover(context, it) } ?: false
    }
    val darkOverlayAlpha by animateFloatAsState(
        targetValue = if (isPlaying) 0.35f else 0.68f,
        animationSpec = tween(400),
        label = "miuixNowPlayingBackdropDim",
    )

    Box(modifier.fillMaxSize()) {
        if (isAnimatedCover) {
            Box(Modifier.fillMaxSize().background(MiuixAppTheme.colorScheme.background))
        } else {
            Crossfade(
                targetState = artUri,
                animationSpec = tween(durationMillis = 420),
                label = "miuixNowPlayingAlbumArtBackdrop",
            ) { currentUri ->
                if (currentUri != null) {
                    AsyncImage(
                        model = currentUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { scaleX = 1.08f; scaleY = 1.08f }
                            .blur(radius = 32.dp),
                        colorFilter = ColorFilter.colorMatrix(
                            ColorMatrix().apply { setToSaturation(1.25f) },
                        ),
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MiuixAppTheme.colorScheme.surfaceVariant),
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = darkOverlayAlpha)),
        )
    }
}
