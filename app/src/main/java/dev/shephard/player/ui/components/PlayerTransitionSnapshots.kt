// SPDX-License-Identifier: GPL-3.0-only
package dev.shephard.player.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import dev.shephard.player.R
import dev.shephard.player.data.AudioTrack
import dev.shephard.player.ui.miuix.Icon as MiuixIcon
import dev.shephard.player.ui.miuix.Text as MiuixText
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun PlayerCoverTransitionSnapshot(
    track: AudioTrack,
    placeholderColor: Color,
    placeholderContentColor: Color,
    useMiuix: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(placeholderColor),
        contentAlignment = Alignment.Center,
    ) {
        if (track.albumArtUri == null) {
            if (useMiuix) {
                MiuixIcon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = placeholderContentColor,
                    modifier = Modifier.fillMaxSize(0.55f),
                )
            } else {
                androidx.compose.material3.Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = placeholderContentColor,
                    modifier = Modifier.fillMaxSize(0.55f),
                )
            }
        }
        AsyncImage(
            model = track.albumArtUri,
            contentDescription = track.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
    }
}

@Composable
internal fun PlayerTextTransitionSnapshot(
    text: String,
    progress: Float,
    useMiuix: Boolean,
    sourceFontSizeSp: Float,
    targetFontSizeSp: Float,
    sourceColor: Color,
    targetColor: Color,
    fontWeight: FontWeight,
    alignToCenter: Boolean = true,
) {
    val fontSize = lerpFloat(sourceFontSizeSp, targetFontSizeSp, progress).sp
    val color = lerp(sourceColor, targetColor, progress)
    Box(Modifier.fillMaxSize()) {
        val startAlpha = if (alignToCenter) 1f - progress else 1f
        val centerAlpha = if (alignToCenter) progress else 0f
        if (useMiuix) {
            MiuixText(
                text = text,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = startAlpha },
                color = color,
                fontSize = fontSize,
                fontWeight = fontWeight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Left,
            )
            if (alignToCenter) {
                MiuixText(
                    text = text,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = centerAlpha },
                    color = color,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            androidx.compose.material3.Text(
                text = text,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = startAlpha },
                color = color,
                fontSize = fontSize,
                fontWeight = fontWeight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Left,
            )
            if (alignToCenter) {
                androidx.compose.material3.Text(
                    text = text,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = centerAlpha },
                    color = color,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun PlayerProgressTransitionSnapshot(
    fraction: Float,
    progress: Float,
    useM3Wave: Boolean,
    isPlaying: Boolean,
    sourceActiveColor: Color,
    targetActiveColor: Color,
    sourceTrackColor: Color,
    targetTrackColor: Color,
    sourceStrokeDp: Float,
    targetStrokeDp: Float,
    sourceEdgeInsetDp: Float = 0f,
    targetEdgeInsetDp: Float = 0f,
) {
    val activeColor = lerp(sourceActiveColor, targetActiveColor, progress)
    val trackColor = lerp(sourceTrackColor, targetTrackColor, progress)
    val strokeDp = lerpFloat(sourceStrokeDp, targetStrokeDp, progress)
    Canvas(Modifier.fillMaxSize()) {
        val centerY = size.height / 2f
        val minimumCapInset = if (useM3Wave) strokeDp.dp.toPx() / 2f else 0f
        val requestedInset = lerpFloat(sourceEdgeInsetDp, targetEdgeInsetDp, progress).dp.toPx()
        val edgeInset = maxOf(minimumCapInset, requestedInset).coerceAtMost(size.width / 2f)
        val startX = edgeInset
        val endX = (size.width - edgeInset).coerceAtLeast(startX)
        val trackStroke = Stroke(width = strokeDp.dp.toPx(), cap = StrokeCap.Round)
        drawLine(trackColor, androidx.compose.ui.geometry.Offset(startX, centerY), androidx.compose.ui.geometry.Offset(endX, centerY), strokeWidth = trackStroke.width, cap = StrokeCap.Round)
        val activeEndX = startX + (endX - startX) * fraction.coerceIn(0f, 1f)
        if (activeEndX <= startX) return@Canvas

        if (!useM3Wave || !isPlaying) {
            drawLine(activeColor, androidx.compose.ui.geometry.Offset(startX, centerY), androidx.compose.ui.geometry.Offset(activeEndX, centerY), strokeWidth = trackStroke.width, cap = StrokeCap.Round)
        } else {
            // Keep the expressive wave's scale independent of the bar's animated frame size.
            val amplitude = minOf(3.dp.toPx(), strokeDp.dp.toPx() * 0.65f)
            val wavelength = 40.dp.toPx()
            val path = Path().apply {
                moveTo(startX, centerY)
                val segments = 48
                for (step in 1..segments) {
                    val x = startX + (activeEndX - startX) * step / segments
                    val phase = x / wavelength * 2f * PI.toFloat()
                    lineTo(x, centerY + sin(phase) * amplitude)
                }
            }
            drawPath(path, activeColor, style = trackStroke)
        }
    }
}

@Composable
internal fun PlayerTransportTransitionSnapshot(
    element: TransportTransitionElement,
    isPlaying: Boolean,
    progress: Float,
    useMiuix: Boolean,
    sourceIconColor: Color,
    targetIconColor: Color,
    sourceContainerColor: Color = Color.Transparent,
    targetContainerColor: Color = Color.Transparent,
    sourceIconSizeDp: Float,
    targetIconSizeDp: Float,
    sourceCornerRadiusDp: Float,
    targetCornerRadiusDp: Float,
) {
    val iconColor = lerp(sourceIconColor, targetIconColor, progress)
    val containerColor = lerp(sourceContainerColor, targetContainerColor, progress)
    val cornerRadius = lerpFloat(sourceCornerRadiusDp, targetCornerRadiusDp, progress)
    val iconSize = lerpFloat(sourceIconSizeDp, targetIconSizeDp, progress).dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (useMiuix) Modifier
                else Modifier
                    .clip(if (element == TransportTransitionElement.PlayPause) RoundedCornerShape(cornerRadius.dp) else CircleShape)
                    .background(containerColor),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (useMiuix) {
            val drawable = when (element) {
                TransportTransitionElement.Previous -> R.drawable.ic_nowplaying_rewind
                TransportTransitionElement.PlayPause -> if (isPlaying) R.drawable.ic_nowplaying_pause else R.drawable.ic_nowplaying_play
                TransportTransitionElement.Next -> R.drawable.ic_nowplaying_fforward
            }
            MiuixIcon(
                painter = painterResource(drawable),
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(iconSize),
            )
        } else {
            val image = when (element) {
                TransportTransitionElement.Previous -> Icons.Rounded.SkipPrevious
                TransportTransitionElement.PlayPause -> if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
                TransportTransitionElement.Next -> Icons.Rounded.SkipNext
            }
            androidx.compose.material3.Icon(
                imageVector = image,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

internal enum class TransportTransitionElement { Previous, PlayPause, Next }

private fun lerpFloat(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction
