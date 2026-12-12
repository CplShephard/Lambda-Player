// SPDX-License-Identifier: GPL-3.0-only
package dev.shephard.player.ui.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import top.yukonga.miuix.kmp.nav.core.LocalNavTransitionScope
import top.yukonga.miuix.kmp.nav.transition.NavTransitionScope
import kotlin.math.roundToInt

internal fun playlistCoverTransitionKey(index: Int): String = "playlist:$index"

internal fun albumCoverTransitionKey(albumId: Long, title: String, artist: String): String =
    if (albumId > 0L) "album:id:$albumId" else "album:name:${title.trim().lowercase()}|${artist.trim().lowercase()}"

internal enum class CoverTransitionDirection { Opening, Returning }

private data class CoverSource(
    val bounds: Rect,
    val cornerRadiusDp: Float,
    val content: @Composable BoxScope.(Float) -> Unit,
)

private data class CoverTarget(
    val bounds: Rect,
    val cornerRadiusDp: Float,
)

internal data class ActiveCoverTransition(
    val key: String,
    val id: Int,
    val direction: CoverTransitionDirection,
    val from: Rect,
    val to: Rect?,
    val fromCornerRadiusDp: Float,
    val toCornerRadiusDp: Float,
    val progress: Float,
    val content: @Composable BoxScope.(Float) -> Unit,
)

/**
 * App-level shared-element coordinator. Multiple elements can participate in the same route
 * transition (for example, a playlist cover and its Play button) without replacing each other.
 */
@Stable
internal class CoverTransitionCoordinator {
    private val sources = mutableStateMapOf<String, CoverSource>()
    private val targets = mutableStateMapOf<String, CoverTarget>()
    private val returnTargets = mutableStateMapOf<String, CoverTarget>()
    private val activeTransitions = mutableStateListOf<ActiveCoverTransition>()
    private val openedKeys = mutableSetOf<String>()
    val transitions: List<ActiveCoverTransition> get() = activeTransitions
    private var nextId by mutableIntStateOf(0)

    fun registerSource(
        key: String,
        bounds: Rect,
        cornerRadiusDp: Float,
        content: @Composable BoxScope.(Float) -> Unit,
    ) {
        // HorizontalPager keeps neighbouring pages composed for a smoother fling; clipped-away
        // covers must not replace the actually visible source for the same playlist/album key.
        if (bounds.width <= 0f || bounds.height <= 0f) return
        sources[key] = CoverSource(bounds, cornerRadiusDp, content)
        val index = activeTransitions.indexOfFirst {
            it.key == key && it.direction == CoverTransitionDirection.Returning
        }
        if (index >= 0) {
            val current = activeTransitions[index]
            activeTransitions[index] = current.copy(to = bounds, toCornerRadiusDp = cornerRadiusDp)
        }
    }

    fun registerTarget(key: String, bounds: Rect, cornerRadiusDp: Float) {
        if (bounds.width <= 0f || bounds.height <= 0f) return
        targets[key] = CoverTarget(bounds, cornerRadiusDp)
        val index = activeTransitions.indexOfFirst {
            it.key == key && it.direction == CoverTransitionDirection.Opening
        }
        if (index >= 0) {
            val current = activeTransitions[index]
            activeTransitions[index] = current.copy(to = bounds, toCornerRadiusDp = cornerRadiusDp)
        }
    }

    fun registerReturnTarget(key: String, bounds: Rect, cornerRadiusDp: Float) {
        if (bounds.width <= 0f || bounds.height <= 0f) {
            returnTargets.remove(key)
            return
        }
        returnTargets[key] = CoverTarget(bounds, cornerRadiusDp)
    }

    fun unregisterReturnTarget(key: String) {
        returnTargets.remove(key)
    }

    fun startOpening(key: String) {
        val source = sources[key] ?: return
        openedKeys += key
        // A destination from an earlier visit can have different bounds (for example, after
        // switching UI engines or rotating). Wait for this route's target to report its real
        // bounds instead of briefly flying the source cover to stale geometry.
        targets.remove(key)
        activeTransitions.removeAll { it.key == key }
        activeTransitions += ActiveCoverTransition(
            key = key,
            id = ++nextId,
            direction = CoverTransitionDirection.Opening,
            from = source.bounds,
            to = null,
            fromCornerRadiusDp = source.cornerRadiusDp,
            toCornerRadiusDp = source.cornerRadiusDp,
            progress = 0f,
            content = source.content,
        )
    }

    fun startReturning(key: String, progress: Float) {
        val source = sources[key] ?: return
        val target = returnTargets[key] ?: targets[key] ?: return
        val index = activeTransitions.indexOfFirst {
            it.key == key && it.direction == CoverTransitionDirection.Returning
        }
        if (index >= 0) {
            updateReturning(key, progress)
            return
        }
        activeTransitions.removeAll { it.key == key }
        activeTransitions += ActiveCoverTransition(
            key = key,
            id = ++nextId,
            direction = CoverTransitionDirection.Returning,
            from = target.bounds,
            to = source.bounds,
            fromCornerRadiusDp = target.cornerRadiusDp,
            toCornerRadiusDp = source.cornerRadiusDp,
            progress = progress.coerceIn(0f, 1f),
            content = source.content,
        )
    }

    fun updateReturning(key: String, progress: Float) {
        val index = activeTransitions.indexOfFirst {
            it.key == key && it.direction == CoverTransitionDirection.Returning
        }
        if (index < 0) return
        val current = activeTransitions[index]
        val latestSource = sources[key]
        activeTransitions[index] = current.copy(
            to = latestSource?.bounds ?: current.to,
            toCornerRadiusDp = latestSource?.cornerRadiusDp ?: current.toCornerRadiusDp,
            progress = progress.coerceIn(0f, 1f),
        )
    }

    fun updateOpening(id: Int, progress: Float) {
        val index = activeTransitions.indexOfFirst {
            it.id == id && it.direction == CoverTransitionDirection.Opening
        }
        if (index < 0) return
        activeTransitions[index] = activeTransitions[index].copy(progress = progress.coerceIn(0f, 1f))
    }

    fun finishOpening(id: Int) {
        activeTransitions.removeAll {
            it.id == id && it.direction == CoverTransitionDirection.Opening
        }
    }

    fun finishReturning(key: String) {
        activeTransitions.removeAll {
            it.key == key && it.direction == CoverTransitionDirection.Returning
        }
    }

    fun finishRoute(key: String) {
        openedKeys.remove(key)
        returnTargets.remove(key)
        activeTransitions.removeAll { it.key == key }
    }

    fun hasOpened(key: String): Boolean = key in openedKeys

    fun isHidden(key: String): Boolean = activeTransitions.any { it.key == key }
}

internal val LocalCoverTransitionCoordinator = compositionLocalOf<CoverTransitionCoordinator?> { null }

@Composable
internal fun Modifier.coverTransitionSource(
    key: String,
    cornerRadius: Dp = 18.dp,
    transitionContent: (@Composable BoxScope.(Float) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
): Modifier {
    val coordinator = LocalCoverTransitionCoordinator.current ?: return this
    val overlayContent: @Composable BoxScope.(Float) -> Unit = { progress ->
        if (transitionContent != null) transitionContent.invoke(this, progress)
        else content.invoke(this)
    }
    return this
        .onGloballyPositioned {
            coordinator.registerSource(
                key = key,
                bounds = it.boundsInWindow(clipBounds = true),
                cornerRadiusDp = cornerRadius.value,
                content = overlayContent,
            )
        }
        .graphicsLayer { alpha = if (coordinator.isHidden(key)) 0f else 1f }
}

@Composable
internal fun Modifier.coverTransitionTarget(key: String?, cornerRadius: Dp = 12.dp): Modifier {
    if (key == null) return this
    val coordinator = LocalCoverTransitionCoordinator.current ?: return this
    return this
        .onGloballyPositioned {
            coordinator.registerTarget(key, it.boundsInWindow(clipBounds = true), cornerRadius.value)
        }
        .graphicsLayer { alpha = if (coordinator.isHidden(key)) 0f else 1f }
}

/** A secondary detail-page target used only when returning from a collapsed cover thumbnail. */
@Composable
internal fun Modifier.coverTransitionReturnTarget(key: String?, cornerRadius: Dp = 8.dp): Modifier {
    if (key == null) return this
    val coordinator = LocalCoverTransitionCoordinator.current ?: return this
    DisposableEffect(coordinator, key) {
        onDispose { coordinator.unregisterReturnTarget(key) }
    }
    return this
        .onGloballyPositioned {
            coordinator.registerReturnTarget(key, it.boundsInWindow(clipBounds = true), cornerRadius.value)
        }
        .graphicsLayer { alpha = if (coordinator.isHidden(key)) 0f else 1f }
}

@Composable
internal fun ObserveCoverTransitionBack(key: String) {
    val coordinator = LocalCoverTransitionCoordinator.current ?: return
    if (!coordinator.hasOpened(key)) return
    val scope = LocalNavTransitionScope.current

    LaunchedEffect(coordinator, scope, key) {
        snapshotFlow { scope.relativeDepth to scope.isRunning }.collect { (depth, running) ->
            // A popped top entry moves from relativeDepth 0 toward -1 while it exits.
            val returnProgress = (-depth).coerceIn(0f, 1f)
            if (depth < -0.001f) {
                coordinator.startReturning(key, returnProgress)
            } else if (!running && depth >= -0.001f) {
                // A predictive gesture was cancelled: the detail has returned to rest, so let its
                // own shared element show again instead of leaving a duplicate floating overlay.
                coordinator.finishReturning(key)
            }
        }
    }
    DisposableEffect(coordinator, key) {
        onDispose { coordinator.finishRoute(key) }
    }
}

@Composable
internal fun CoverTransitionOverlay(
    coordinator: CoverTransitionCoordinator,
    modifier: Modifier = Modifier,
) {
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val transitions = coordinator.transitions

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.localToWindow(Offset.Zero) },
    ) {
        transitions.forEach { current ->
            key(current.id) {
                CoverTransitionOverlayItem(coordinator, current, rootOrigin)
            }
        }
    }
}

@Composable
private fun CoverTransitionOverlayItem(
    coordinator: CoverTransitionCoordinator,
    current: ActiveCoverTransition,
    rootOrigin: Offset,
) {
    val opening = current.direction == CoverTransitionDirection.Opening
    val openingProgress by animateFloatAsState(
        targetValue = if (opening && current.to != null) 1f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "sharedElementOpen-${current.id}",
    )

    if (opening) {
        LaunchedEffect(current.id, current.to) {
            delay(if (current.to != null) 380L else 1400L)
            coordinator.finishOpening(current.id)
        }
        LaunchedEffect(current.id, openingProgress) {
            coordinator.updateOpening(current.id, openingProgress)
        }
    }

    val target = current.to ?: current.from
    val progress = current.progress.coerceIn(0f, 1f)
    val left = current.from.left + (target.left - current.from.left) * progress - rootOrigin.x
    val top = current.from.top + (target.top - current.from.top) * progress - rootOrigin.y
    val width = (current.from.width + (target.width - current.from.width) * progress).coerceAtLeast(1f)
    val height = (current.from.height + (target.height - current.from.height) * progress).coerceAtLeast(1f)
    val cornerRadius = (
        current.fromCornerRadiusDp +
            (current.toCornerRadiusDp - current.fromCornerRadiusDp) * progress
        ).coerceAtLeast(0f)
    val density = LocalDensity.current

    val contentProgress = if (opening) progress else 1f - progress
    Box(
        modifier = Modifier
            .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
            .size(with(density) { width.toDp() }, with(density) { height.toDp() })
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius.dp)),
    ) {
        current.content.invoke(this, contentProgress)
    }
}

/** Keep detail content hidden while the shared cover travels, then reveal it in the last part of the route transition. */
internal fun navCoverDetailFade(scope: NavTransitionScope): Float {
    val transitionProgress = (1f - kotlin.math.abs(scope.relativeDepth)).coerceIn(0f, 1f)
    val fadeStart = 0.74f
    val reveal = ((transitionProgress - fadeStart) / (1f - fadeStart)).coerceIn(0f, 1f)
    return androidx.compose.animation.core.FastOutSlowInEasing.transform(reveal)
}
