// SPDX-License-Identifier: GPL-3.0-only
package dev.shephard.player.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.ui.composed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.lerp
import dev.shephard.player.player.PlayerUiState
import dev.shephard.player.ui.components.MiuixNowPlayingBackground
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

internal enum class NowPlayingTransitionStyle { Miuix, M3 }

/** Keep the mini-player and full-screen cover corners identical throughout the shared morph. */
internal val NowPlayingCoverCornerRadius = 20.dp

internal enum class NowPlayingTransitionElement {
    Cover,
    Title,
    Artist,
    Progress,
    Previous,
    PlayPause,
    Next,
}

internal enum class TransitionPhase { Opening, Open, InteractiveClosing, Closing }

internal data class NowPlayingElementSource(
    val bounds: Rect,
    val cornerRadiusDp: Float,
    val content: @Composable BoxScope.(Float) -> Unit,
)

internal data class NowPlayingElementTarget(
    val bounds: Rect,
    val cornerRadiusDp: Float,
)

internal data class NowPlayingBackgroundSource(
    val bounds: Rect,
    val cornerRadiusDp: Float,
    val color: Color,
)

internal data class NowPlayingTransitionSession(
    val id: Int,
    val phase: TransitionPhase,
    val progress: Float,
    val style: NowPlayingTransitionStyle,
    val elements: Map<NowPlayingTransitionElement, NowPlayingElementSource>,
    val targets: Map<NowPlayingTransitionElement, NowPlayingElementTarget>,
    val background: NowPlayingBackgroundSource,
    val onFinished: (() -> Unit)? = null,
)

/** Coordinates a single app-level shared transition between the dock and Now Playing. */
@Stable
internal class NowPlayingTransitionCoordinator {
    private val sourceElements = mutableStateMapOf<NowPlayingTransitionElement, NowPlayingElementSource>()
    private val targetElements = mutableStateMapOf<NowPlayingTransitionElement, NowPlayingElementTarget>()
    private var backgroundSource by mutableStateOf<NowPlayingBackgroundSource?>(null)
    private var nextId by mutableIntStateOf(0)
    private var interactiveCloseStartProgress = 1f
    private var interactiveReturnPhase = TransitionPhase.Open

    var session by mutableStateOf<NowPlayingTransitionSession?>(null)
        private set

    var rootBounds by mutableStateOf<Rect?>(null)
        private set

    private var backgroundOverlayActive by mutableStateOf(false)
    val isBackgroundOverlayActive: Boolean get() = backgroundOverlayActive
    val sheetContentAlpha: Float
        get() = when (session?.phase) {
            TransitionPhase.Opening, TransitionPhase.InteractiveClosing, TransitionPhase.Closing ->
                session?.progress ?: 1f
            else -> 1f
        }
    val buttonFadeAlpha: Float
        get() = when (session?.phase) {
            TransitionPhase.Opening, TransitionPhase.InteractiveClosing, TransitionPhase.Closing ->
                session?.progress ?: 1f
            else -> 1f
        }

    fun registerElementSource(
        element: NowPlayingTransitionElement,
        bounds: Rect,
        cornerRadiusDp: Float,
        content: @Composable BoxScope.(Float) -> Unit,
    ) {
        if (bounds.width <= 0f || bounds.height <= 0f) return
        sourceElements[element] = NowPlayingElementSource(bounds, cornerRadiusDp, content)
    }

    fun registerElementTarget(
        element: NowPlayingTransitionElement,
        bounds: Rect,
        cornerRadiusDp: Float,
    ) {
        if (bounds.width <= 0f || bounds.height <= 0f) return
        val target = NowPlayingElementTarget(bounds, cornerRadiusDp)
        targetElements[element] = target
        val current = session
        if (current != null) {
            session = current.copy(targets = targetElements.toMap())
        }
    }

    fun registerBackgroundSource(bounds: Rect, cornerRadiusDp: Float, color: Color) {
        if (bounds.width <= 0f || bounds.height <= 0f) return
        backgroundSource = NowPlayingBackgroundSource(bounds, cornerRadiusDp, color)
    }

    fun updateRootBounds(bounds: Rect) {
        if (bounds.width > 0f && bounds.height > 0f) rootBounds = bounds
    }

    fun startOpening(style: NowPlayingTransitionStyle): Boolean {
        val background = backgroundSource ?: return false
        val elements = sourceElements.toMap()
        // Mini-player layouts may intentionally omit secondary controls such as previous or seek.
        // Keep the shared open morph anchored by the artwork and the primary playback controls.
        val requiredElements = setOf(
            NowPlayingTransitionElement.Cover,
            NowPlayingTransitionElement.Title,
            NowPlayingTransitionElement.Artist,
            NowPlayingTransitionElement.PlayPause,
        )
        if (!elements.keys.containsAll(requiredElements)) return false

        targetElements.clear()
        interactiveCloseStartProgress = 1f
        interactiveReturnPhase = TransitionPhase.Open
        backgroundOverlayActive = true
        session = NowPlayingTransitionSession(
            id = ++nextId,
            phase = TransitionPhase.Opening,
            progress = 0f,
            style = style,
            elements = elements,
            targets = emptyMap(),
            background = background,
        )
        return true
    }

    fun startInteractiveClosing(): Boolean {
        val current = session ?: return false
        if (current.phase == TransitionPhase.Closing) return false
        if (current.phase == TransitionPhase.InteractiveClosing) return true
        interactiveCloseStartProgress = current.progress.coerceIn(0f, 1f)
        interactiveReturnPhase = current.phase
        backgroundOverlayActive = true
        session = current.copy(
            phase = TransitionPhase.InteractiveClosing,
            elements = sourceElements.toMap().ifEmpty { current.elements },
            targets = targetElements.toMap().ifEmpty { current.targets },
            background = backgroundSource ?: current.background,
            onFinished = null,
        )
        return true
    }

    fun updateInteractiveCloseProgress(backProgress: Float) {
        val current = session?.takeIf { it.phase == TransitionPhase.InteractiveClosing } ?: return
        val openProgress = interactiveCloseStartProgress * (1f - backProgress.coerceIn(0f, 1f))
        session = current.copy(progress = openProgress)
    }

    fun cancelInteractiveClosing() {
        val current = session?.takeIf { it.phase == TransitionPhase.InteractiveClosing } ?: return
        session = current.copy(
            phase = interactiveReturnPhase,
            progress = interactiveCloseStartProgress,
            onFinished = null,
        )
        backgroundOverlayActive = interactiveReturnPhase != TransitionPhase.Open
    }

    fun startClosing(onFinished: () -> Unit): Boolean {
        val current = session ?: return false
        if (current.phase == TransitionPhase.Closing) {
            if (current.onFinished == null) session = current.copy(onFinished = onFinished)
            return true
        }
        backgroundOverlayActive = true
        session = current.copy(
            phase = TransitionPhase.Closing,
            elements = sourceElements.toMap().ifEmpty { current.elements },
            targets = targetElements.toMap().ifEmpty { current.targets },
            background = backgroundSource ?: current.background,
            onFinished = onFinished,
        )
        return true
    }

    fun targetsReady(id: Int): Boolean {
        val current = session?.takeIf { it.id == id } ?: return false
        return current.elements.keys.all { it in current.targets }
    }

    fun updateProgress(id: Int, value: Float) {
        val current = session ?: return
        if (current.id != id || current.phase == TransitionPhase.Open) return
        session = current.copy(progress = value.coerceIn(0f, 1f))
    }

    fun finishOpening(id: Int) {
        val current = session ?: return
        if (current.id != id || current.phase != TransitionPhase.Opening) return
        session = current.copy(phase = TransitionPhase.Open, progress = 1f)
        backgroundOverlayActive = false
    }

    fun finishClosing(id: Int) {
        val current = session ?: return
        if (current.id != id || current.phase != TransitionPhase.Closing) return
        val onFinished = current.onFinished
        session = null
        backgroundOverlayActive = false
        targetElements.clear()
        onFinished?.invoke()
    }

    fun shouldHideSource(element: NowPlayingTransitionElement): Boolean =
        session?.elements?.containsKey(element) == true

    fun shouldHideTarget(element: NowPlayingTransitionElement): Boolean {
        val current = session ?: return false
        return current.phase != TransitionPhase.Open && element in current.elements
    }

    fun shouldHideMiniBackground(): Boolean = session != null
}

internal val LocalNowPlayingTransitionCoordinator =
    androidx.compose.runtime.compositionLocalOf<NowPlayingTransitionCoordinator?> { null }

@Composable
internal fun Modifier.nowPlayingTransitionSource(
    element: NowPlayingTransitionElement,
    cornerRadius: Dp = 0.dp,
    content: @Composable BoxScope.(Float) -> Unit,
): Modifier = composed {
    val coordinator = LocalNowPlayingTransitionCoordinator.current ?: return@composed this
    var measuredBounds by remember(coordinator, element) { mutableStateOf<Rect?>(null) }
    val latestContent by rememberUpdatedState(content)
    val cornerRadiusDp = cornerRadius.value

    SideEffect {
        measuredBounds?.let { bounds ->
            coordinator.registerElementSource(element, bounds, cornerRadiusDp, latestContent)
        }
    }

    this
        .onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow(clipBounds = true)
            measuredBounds = bounds
            coordinator.registerElementSource(element, bounds, cornerRadiusDp, latestContent)
        }
        .graphicsLayer {
            alpha = if (coordinator.shouldHideSource(element)) 0f else 1f
        }
}

@Composable
internal fun Modifier.nowPlayingTransitionTarget(
    element: NowPlayingTransitionElement,
    cornerRadius: Dp = 0.dp,
): Modifier {
    val coordinator = LocalNowPlayingTransitionCoordinator.current ?: return this
    return this
        .onGloballyPositioned { coordinates ->
            coordinator.registerElementTarget(
                element = element,
                bounds = coordinates.boundsInWindow(clipBounds = true),
                cornerRadiusDp = cornerRadius.value,
            )
        }
        .graphicsLayer {
            alpha = if (coordinator.shouldHideTarget(element)) 0f else 1f
        }
}

@Composable
internal fun Modifier.nowPlayingTransitionBackgroundSource(
    color: Color,
    cornerRadius: Dp,
): Modifier = composed {
    val coordinator = LocalNowPlayingTransitionCoordinator.current ?: return@composed this
    var measuredBounds by remember(coordinator) { mutableStateOf<Rect?>(null) }
    val latestColor by rememberUpdatedState(color)
    val cornerRadiusDp = cornerRadius.value

    SideEffect {
        measuredBounds?.let { bounds ->
            coordinator.registerBackgroundSource(bounds, cornerRadiusDp, latestColor)
        }
    }

    this
        .onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow(clipBounds = true)
            measuredBounds = bounds
            coordinator.registerBackgroundSource(bounds, cornerRadiusDp, latestColor)
        }
        .graphicsLayer {
            alpha = if (coordinator.shouldHideMiniBackground()) 0f else 1f
        }
}

@Composable
internal fun Modifier.nowPlayingTransitionFade(): Modifier {
    val coordinator = LocalNowPlayingTransitionCoordinator.current ?: return this
    return graphicsLayer { alpha = coordinator.buttonFadeAlpha }
}

@Composable
internal fun Modifier.nowPlayingTransitionBackgroundVisibility(): Modifier {
    val coordinator = LocalNowPlayingTransitionCoordinator.current ?: return this
    return graphicsLayer { alpha = if (coordinator.isBackgroundOverlayActive) 0f else 1f }
}

@Composable
internal fun NowPlayingTransitionDriver(coordinator: NowPlayingTransitionCoordinator) {
    val session = coordinator.session ?: return
    LaunchedEffect(session.id, session.phase) {
        when (session.phase) {
            TransitionPhase.Opening -> {
                withTimeoutOrNull(900L) {
                    snapshotFlow { coordinator.targetsReady(session.id) }.first { it }
                }
                val animation = Animatable(coordinator.session?.progress ?: 0f)
                animation.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(420, easing = FastOutSlowInEasing),
                ) {
                    coordinator.updateProgress(session.id, value)
                }
                coordinator.finishOpening(session.id)
            }

            TransitionPhase.Closing -> {
                val animation = Animatable(coordinator.session?.progress ?: 1f)
                animation.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(420, easing = FastOutSlowInEasing),
                ) {
                    coordinator.updateProgress(session.id, value)
                }
                coordinator.finishClosing(session.id)
            }

            TransitionPhase.InteractiveClosing, TransitionPhase.Open -> Unit
        }
    }
}

@Composable
internal fun NowPlayingTransitionBackground(
    coordinator: NowPlayingTransitionCoordinator,
    useMiuix: Boolean,
    state: PlayerUiState,
    modifier: Modifier = Modifier,
) {
    val session = coordinator.session
    val rootBounds = coordinator.rootBounds
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                coordinator.updateRootBounds(coordinates.boundsInWindow())
            },
    ) {
        if (session != null && session.phase != TransitionPhase.Open && rootBounds != null) {
            val progress = session.progress.coerceIn(0f, 1f)
            val frame = interpolateRect(session.background.bounds, rootBounds, progress)
            val corner = lerpFloat(session.background.cornerRadiusDp, 0f, progress).coerceAtLeast(0f)
            val left = frame.left - rootBounds.left
            val top = frame.top - rootBounds.top
            val width = frame.width.coerceAtLeast(1f)
            val height = frame.height.coerceAtLeast(1f)

            Box(
                modifier = Modifier
                    .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                    .size(with(density) { width.toDp() }, with(density) { height.toDp() })
                    .clip(RoundedCornerShape(corner.dp)),
            ) {
                if (useMiuix) {
                    Box(Modifier.fillMaxSize().background(session.background.color))
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress }) {
                        MiuixNowPlayingBackground(
                            track = state.currentTrack,
                            isPlaying = state.isPlaying,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    val accent = Color(state.glowColorArgb)
                    val targetColor = lerp(androidx.compose.material3.MaterialTheme.colorScheme.surface, accent, 0.25f)
                    Box(Modifier.fillMaxSize().background(lerp(session.background.color, targetColor, progress)))
                }
            }
        }
    }
}

@Composable
internal fun NowPlayingTransitionElements(
    coordinator: NowPlayingTransitionCoordinator,
    modifier: Modifier = Modifier,
) {
    val session = coordinator.session
    val rootBounds = coordinator.rootBounds
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                coordinator.updateRootBounds(coordinates.boundsInWindow())
            },
    ) {
        if (session != null && session.phase != TransitionPhase.Open && rootBounds != null) {
            val progress = session.progress.coerceIn(0f, 1f)
            session.elements.forEach { (element, source) ->
                val target = session.targets[element]
                val targetBounds = target?.bounds ?: source.bounds
                val frame = if (element == NowPlayingTransitionElement.Progress) {
                    // Progress bars move and widen between layouts, but keep their lane height;
                    // stretching the tiny mini-player lane made the wave and flat Miuix track
                    // look vertically inflated during the shared transition.
                    val centerY = lerpFloat(source.bounds.center.y, targetBounds.center.y, progress)
                    val laneHeight = maxOf(source.bounds.height, with(density) { 12.dp.toPx() })
                    Rect(
                        left = lerpFloat(source.bounds.left, targetBounds.left, progress),
                        top = centerY - laneHeight / 2f,
                        right = lerpFloat(source.bounds.right, targetBounds.right, progress),
                        bottom = centerY + laneHeight / 2f,
                    )
                } else {
                    interpolateRect(source.bounds, targetBounds, progress)
                }
                val targetCornerRadius = target?.cornerRadiusDp ?: source.cornerRadiusDp
                val cornerRadius = if (element == NowPlayingTransitionElement.Cover) {
                    source.cornerRadiusDp
                } else {
                    lerpFloat(source.cornerRadiusDp, targetCornerRadius, progress).coerceAtLeast(0f)
                }

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (frame.left - rootBounds.left).roundToInt(),
                                (frame.top - rootBounds.top).roundToInt(),
                            )
                        }
                        .size(
                            with(density) { frame.width.coerceAtLeast(1f).toDp() },
                            with(density) { frame.height.coerceAtLeast(1f).toDp() },
                        )
                        .clip(RoundedCornerShape(cornerRadius.dp)),
                ) {
                    source.content.invoke(this, progress)
                }
            }
        }
    }
}

private fun lerpFloat(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

private fun interpolateRect(from: Rect, to: Rect, progress: Float): Rect = Rect(
    left = lerpFloat(from.left, to.left, progress),
    top = lerpFloat(from.top, to.top, progress),
    right = lerpFloat(from.right, to.right, progress),
    bottom = lerpFloat(from.bottom, to.bottom, progress),
)
