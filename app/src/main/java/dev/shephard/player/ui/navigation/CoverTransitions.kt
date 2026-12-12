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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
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
    val content: @Composable BoxScope.() -> Unit,
)

internal data class ActiveCoverTransition(
    val key: String,
    val id: Int,
    val direction: CoverTransitionDirection,
    val from: Rect,
    val to: Rect?,
    val progress: Float,
    val content: @Composable BoxScope.() -> Unit,
)

/**
 * Small app-level shared-cover coordinator. The pinned Miuix navigation artifact predates its
 * route-bound source API, so keep the actual cover in one window-space overlay while the detail
 * route fades in/out. The navigation entry itself still drives predictive-back progress.
 */
@Stable
internal class CoverTransitionCoordinator {
    private val sources = mutableStateMapOf<String, CoverSource>()
    private val targets = mutableStateMapOf<String, Rect>()
    var active: ActiveCoverTransition? by mutableStateOf(null)
        private set
    private var nextId by mutableIntStateOf(0)

    fun registerSource(key: String, bounds: Rect, content: @Composable BoxScope.() -> Unit) {
        // HorizontalPager keeps neighbouring pages composed for a smoother fling; clipped-away
        // covers must not replace the actually visible source for the same playlist/album key.
        if (bounds.width <= 0f || bounds.height <= 0f) return
        sources[key] = CoverSource(bounds, content)
        val current = active
        if (current?.key == key && current.direction == CoverTransitionDirection.Returning) {
            active = current.copy(to = bounds)
        }
    }

    fun registerTarget(key: String, bounds: Rect) {
        if (bounds.width <= 0f || bounds.height <= 0f) return
        targets[key] = bounds
        val current = active
        if (current?.key == key && current.direction == CoverTransitionDirection.Opening) {
            active = current.copy(to = bounds)
        }
    }

    fun startOpening(key: String) {
        val source = sources[key] ?: return
        active = ActiveCoverTransition(
            key = key,
            id = ++nextId,
            direction = CoverTransitionDirection.Opening,
            from = source.bounds,
            to = null,
            progress = 0f,
            content = source.content,
        )
    }

    fun startReturning(key: String, progress: Float) {
        val source = sources[key] ?: return
        val target = targets[key] ?: return
        val current = active
        if (current?.key == key && current.direction == CoverTransitionDirection.Returning) {
            updateReturning(key, progress)
            return
        }
        active = ActiveCoverTransition(
            key = key,
            id = ++nextId,
            direction = CoverTransitionDirection.Returning,
            from = target,
            to = source.bounds,
            progress = progress.coerceIn(0f, 1f),
            content = source.content,
        )
    }

    fun updateReturning(key: String, progress: Float) {
        val current = active ?: return
        if (current.key != key || current.direction != CoverTransitionDirection.Returning) return
        val latestSource = sources[key]?.bounds ?: current.to
        active = current.copy(to = latestSource, progress = progress.coerceIn(0f, 1f))
    }

    fun updateOpening(id: Int, progress: Float) {
        val current = active ?: return
        if (current.id != id || current.direction != CoverTransitionDirection.Opening) return
        active = current.copy(progress = progress.coerceIn(0f, 1f))
    }

    fun finishOpening(id: Int) {
        if (active?.id == id && active?.direction == CoverTransitionDirection.Opening) active = null
    }

    fun finishReturning(key: String) {
        if (active?.key == key && active?.direction == CoverTransitionDirection.Returning) active = null
    }

    fun isHidden(key: String): Boolean = active?.key == key
}

internal val LocalCoverTransitionCoordinator = compositionLocalOf<CoverTransitionCoordinator?> { null }

@Composable
internal fun Modifier.coverTransitionSource(
    key: String,
    content: @Composable BoxScope.() -> Unit,
): Modifier {
    val coordinator = LocalCoverTransitionCoordinator.current ?: return this
    return this
        .onGloballyPositioned { coordinator.registerSource(key, it.boundsInWindow(clipBounds = true), content) }
        .graphicsLayer { alpha = if (coordinator.isHidden(key)) 0f else 1f }
}

@Composable
internal fun Modifier.coverTransitionTarget(key: String?): Modifier {
    if (key == null) return this
    val coordinator = LocalCoverTransitionCoordinator.current ?: return this
    return this
        .onGloballyPositioned { coordinator.registerTarget(key, it.boundsInWindow(clipBounds = true)) }
        .graphicsLayer { alpha = if (coordinator.isHidden(key)) 0f else 1f }
}

@Composable
internal fun ObserveCoverTransitionBack(key: String) {
    val coordinator = LocalCoverTransitionCoordinator.current ?: return
    val scope = LocalNavTransitionScope.current

    LaunchedEffect(coordinator, scope, key) {
        snapshotFlow { scope.relativeDepth to scope.isRunning }.collect { (depth, running) ->
            // A popped top entry moves from relativeDepth 0 toward -1 while it exits.
            val returnProgress = (-depth).coerceIn(0f, 1f)
            if (depth < -0.001f) {
                coordinator.startReturning(key, returnProgress)
            } else if (!running && depth >= -0.001f) {
                // A predictive gesture was cancelled: the detail has returned to rest, so let its
                // own cover show again instead of leaving a duplicate floating overlay behind.
                coordinator.finishReturning(key)
            }
        }
    }
    DisposableEffect(coordinator, key) {
        onDispose { coordinator.finishReturning(key) }
    }
}

@Composable
internal fun CoverTransitionOverlay(
    coordinator: CoverTransitionCoordinator,
    modifier: Modifier = Modifier,
) {
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val transition = coordinator.active
    val opening = transition?.direction == CoverTransitionDirection.Opening
    val openingTarget by animateFloatAsState(
        targetValue = if (opening && transition?.to != null) 1f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "sharedCoverOpen",
    )

    if (transition != null && opening) {
        val transitionId = transition.id
        LaunchedEffect(transitionId, transition.to) {
            if (transition.to != null) {
                delay(380L)
                coordinator.finishOpening(transitionId)
            } else {
                delay(1400L)
                coordinator.finishOpening(transitionId)
            }
        }
        LaunchedEffect(transitionId, openingTarget) {
            coordinator.updateOpening(transitionId, openingTarget)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.localToWindow(Offset.Zero) },
    ) {
        val current = coordinator.active ?: return@Box
        val target = current.to ?: current.from
        val progress = if (current.direction == CoverTransitionDirection.Opening) current.progress else current.progress
        val left = current.from.left + (target.left - current.from.left) * progress - rootOrigin.x
        val top = current.from.top + (target.top - current.from.top) * progress - rootOrigin.y
        val width = (current.from.width + (target.width - current.from.width) * progress).coerceAtLeast(1f)
        val height = (current.from.height + (target.height - current.from.height) * progress).coerceAtLeast(1f)
        val density = LocalDensity.current
        val cornerRadius = (18f - 6f * progress).coerceAtLeast(8f)
        Box(
            modifier = Modifier
                .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                .size(with(density) { width.toDp() }, with(density) { height.toDp() })
                .clip(RoundedCornerShape(cornerRadius.dp)),
        ) {
            current.content.invoke(this)
        }
    }
}

/** A route-level fade: entering and leaving pages both use the same depth-driven curve. */
internal fun navCoverDetailFade(scope: NavTransitionScope): Float =
    (1f - kotlin.math.abs(scope.relativeDepth)).coerceIn(0f, 1f)
