// SPDX-License-Identifier: GPL-3.0-only
package dev.shephard.player.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf

/** Swipe the mini player down to close the playback session, optionally collapsing it into the dock. */
fun Modifier.swipeDownToStop(
    targetBounds: Rect? = null,
    resetKey: Any? = Unit,
    onStop: () -> Unit,
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val currentOnStop by rememberUpdatedState(onStop)
    val currentTargetBounds by rememberUpdatedState(targetBounds)
    var offset by remember { mutableFloatStateOf(0f) }
    var collapseProgress by remember { mutableFloatStateOf(0f) }
    var sourceBounds by remember { mutableStateOf<Rect?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(resetKey) {
        if (resetKey == true) {
            job?.cancel()
            job = null
            offset = 0f
            collapseProgress = 0f
        }
    }

    fun animateBack() {
        job?.cancel()
        job = scope.launch {
            animate(offset, 0f, animationSpec = tween(180, easing = FastOutSlowInEasing)) { value, _ ->
                offset = value
                collapseProgress = 0f
            }
            job = null
        }
    }

    this
        .onGloballyPositioned { coordinates ->
            val measured = coordinates.boundsInRoot()
            if (job == null && offset == 0f && collapseProgress == 0f && sourceBounds != measured) {
                sourceBounds = measured
            }
        }
        .graphicsLayer {
            val from = sourceBounds
            val to = currentTargetBounds
            val p = collapseProgress.coerceIn(0f, 1f)
            if (p > 0f && from != null && to != null && from.width > 0f && from.height > 0f) {
                // Land near the center of the dock rather than continuing straight down. The
                // smaller endpoint reads as the player tucking itself into the navigation dock.
                val targetWidth = minOf(from.width * 0.62f, to.width * 0.62f)
                val targetHeight = minOf(from.height * 0.66f, to.height * 0.82f)
                val targetScaleX = (targetWidth / from.width).coerceIn(0.42f, 0.78f)
                val targetScaleY = (targetHeight / from.height).coerceIn(0.42f, 0.82f)
                translationX = (to.center.x - from.center.x) * p
                translationY = offset + (to.center.y - from.center.y - offset) * p
                scaleX = 1f + (targetScaleX - 1f) * p
                scaleY = 1f + (targetScaleY - 1f) * p
                alpha = 1f - 0.16f * p
            } else if (p > 0f) {
                translationY = offset + size.height * p
                scaleX = 1f - 0.08f * p
                scaleY = 1f - 0.08f * p
                alpha = 1f - (0.25f + offset / (size.height.coerceAtLeast(1f) * 2f)).coerceIn(0f, .8f) * p
            } else {
                translationY = offset
                alpha = 1f - (offset / (size.height.coerceAtLeast(1f) * 2f)).coerceIn(0f, .65f)
            }
        }
        .pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = {
                    job?.cancel()
                    job = null
                    collapseProgress = 0f
                },
                onDragCancel = { animateBack() },
                onDragEnd = {
                    if (offset >= 56.dp.toPx()) {
                        job?.cancel()
                        job = scope.launch {
                            if (currentTargetBounds != null && sourceBounds != null) {
                                animate(
                                    initialValue = 0f,
                                    targetValue = 1f,
                                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                                ) { value, _ -> collapseProgress = value }
                            } else {
                                animate(
                                    initialValue = 0f,
                                    targetValue = 1f,
                                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                                ) { value, _ -> collapseProgress = value }
                            }
                            currentOnStop()
                        }
                    } else {
                        animateBack()
                    }
                },
                onVerticalDrag = { change, dragAmount ->
                    if (dragAmount > 0 || offset > 0) {
                        change.consume()
                        offset = (offset + dragAmount).coerceAtLeast(0f)
                    }
                },
            )
        }
}
