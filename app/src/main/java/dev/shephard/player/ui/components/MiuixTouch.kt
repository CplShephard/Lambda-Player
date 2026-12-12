@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.shephard.player.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import top.yukonga.miuix.kmp.utils.SinkFeedback
import top.yukonga.miuix.kmp.utils.TiltFeedback
import top.yukonga.miuix.kmp.utils.pressable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Miuix tilt feedback with a clipped white press layer and optional long-press action. */
fun Modifier.miuixWidgetClick(
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") pressScale: Float = 0.94f,
    maxTiltDegrees: Float = 8f,
    shape: Shape = RectangleShape,
    onLongClick: (() -> Unit)? = null,
    /** Keep the 3D press indication through a route's shared-cover transition. */
    pressHoldDurationMs: Long = 0L,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    var lastPressPosition by remember { mutableStateOf(Offset.Zero) }
    val pressed by interactionSource.collectIsPressedAsState()
    if (pressHoldDurationMs > 0L) {
        androidx.compose.runtime.LaunchedEffect(interactionSource) {
            interactionSource.interactions.collect { interaction ->
                if (interaction is PressInteraction.Press) lastPressPosition = interaction.pressPosition
            }
        }
    }
    val overlayAlpha by animateFloatAsState(
        targetValue = if (enabled && pressed) 0.09f else 0f,
        animationSpec = tween(if (pressed) 85 else 150),
        label = "miuixWidgetPressedOverlay",
    )
    val tiltFeedback = remember(maxTiltDegrees) { TiltFeedback(tiltAmount = maxTiltDegrees) }

    val clickModifier = if (onLongClick == null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                if (pressHoldDurationMs > 0L) {
                    val heldPress = PressInteraction.Press(lastPressPosition)
                    interactionSource.tryEmit(heldPress)
                    scope.launch {
                        delay(pressHoldDurationMs)
                        interactionSource.emit(PressInteraction.Release(heldPress))
                    }
                }
                onClick()
            },
        )
    } else {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                if (pressHoldDurationMs > 0L) {
                    val heldPress = PressInteraction.Press(lastPressPosition)
                    interactionSource.tryEmit(heldPress)
                    scope.launch {
                        delay(pressHoldDurationMs)
                        interactionSource.emit(PressInteraction.Release(heldPress))
                    }
                }
                onClick()
            },
            onLongClick = onLongClick,
        )
    }

    this
        .pressable(
            interactionSource = interactionSource,
            indication = tiltFeedback,
            enabled = enabled,
            delay = null,
        )
        .then(clickModifier)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            onDrawWithContent {
                drawContent()
                if (overlayAlpha > 0f) {
                    drawOutline(outline, Color.White.copy(alpha = overlayAlpha))
                }
            }
        }
}

fun Modifier.miuixSinkClick(
    enabled: Boolean = true,
    sinkAmount: Float = 0.94f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val sinkFeedback = remember(sinkAmount) { SinkFeedback(sinkAmount = sinkAmount) }

    this
        .pressable(
            interactionSource = interactionSource,
            indication = sinkFeedback,
            enabled = enabled,
            delay = null
        )
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

fun Modifier.pressScaleClick(
    enabled: Boolean = true,
    pressScale: Float = 0.92f,
    onClick: () -> Unit
): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 650f
        ),
        label = "pressScaleClick"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled, onClick) {
            detectTapGestures(
                onPress = {
                    if (enabled) {
                        pressed = true
                        val released = tryAwaitRelease()
                        pressed = false
                        if (released) onClick()
                    }
                }
            )
        }
}
