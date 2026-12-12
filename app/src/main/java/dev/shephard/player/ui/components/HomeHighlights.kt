package dev.shephard.player.ui.components

import dev.shephard.player.ui.components.m3.m3CardPress
import dev.shephard.player.ui.components.miuixWidgetClick

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.shephard.player.data.AudioTrack
import dev.shephard.player.data.ListenEvent
import dev.shephard.player.ui.i18n.LocalStrings
import dev.shephard.player.ui.miuix.MiuixAppTheme
import java.util.Calendar
import dev.shephard.player.player.PreferencesManager
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A local daily mix based on favourites, listening history and the current library. */
@Composable
fun rememberHomeMix(tracks: List<AudioTrack>, likedIds: List<Long>, history: List<ListenEvent>): List<AudioTrack> {
    val calendar = Calendar.getInstance()
    val day = calendar.get(Calendar.YEAR) * 1000 + calendar.get(Calendar.DAY_OF_YEAR)
    // Ranking sorts the whole library and can run while the pager is animating.
    // Keep the last result visible, and compute the new one off the UI thread.
    val mix by produceState(tracks.take(60), tracks, likedIds, history, day) {
        value = withContext(Dispatchers.Default) {
            dev.shephard.player.data.buildYourMix(tracks, likedIds.toSet(), history)
        }
    }
    return mix
}

/** Shuffle on a worker so opening Home does not copy a large library on the UI thread. */
@Composable
fun rememberFeaturedTracks(tracks: List<AudioTrack>, limit: Int): List<AudioTrack> {
    val featured by produceState(tracks.take(limit), tracks, limit) {
        value = withContext(Dispatchers.Default) { tracks.shuffled().take(limit) }
    }
    return featured
}

/** History matching/sorting must not run on the frame thread when a pager page is composed. */
@Composable
fun rememberRecentTracks(tracks: List<AudioTrack>, history: List<ListenEvent>, limit: Int): List<AudioTrack> {
    val recent by produceState(tracks.take(limit), tracks, history, limit) {
        value = withContext(Dispatchers.Default) {
            val byId = HashMap<Long, AudioTrack>(tracks.size)
            val byTitleArtist = HashMap<Pair<String, String>, AudioTrack>(tracks.size)
            tracks.forEach { track ->
                byId.putIfAbsent(track.id, track)
                byTitleArtist.putIfAbsent(track.title to track.artist, track)
            }
            val matched = history.sortedByDescending { it.timestampMs }
                .mapNotNull { event -> byId[event.trackId] ?: byTitleArtist[event.title to event.artist] }
                .distinctBy { it.id }
            if (matched.isNotEmpty()) matched.take(limit) else tracks.take(limit)
        }
    }
    return recent
}

/** Fewer recommendations than this are too repetitive to justify a dedicated daily-mix block. */
internal const val MIN_HOME_MIX_TRACKS = 5

/** Pixel-inspired mix header and album-art preview, using Lambda's actual local queue. */
@Composable
fun HomeYourMix(
    tracks: List<AudioTrack>,
    useMiuix: Boolean,
    isLoading: Boolean = false,
    compact: Boolean = false,
    onRemix: (List<AudioTrack>) -> Unit,
    onPlay: (List<AudioTrack>, Int) -> Unit,
) {
    if (!isLoading && tracks.size < MIN_HOME_MIX_TRACKS) return

    val strings = LocalStrings.current
    val day = Calendar.getInstance().let { it.get(Calendar.YEAR) * 366 + it.get(Calendar.DAY_OF_YEAR) }
    val pattern = CollagePattern.entries[day % CollagePattern.entries.size]
    val surface = if (useMiuix) MiuixAppTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.secondaryContainer
    val ink = if (useMiuix) MiuixAppTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurface
    val accent = if (useMiuix) MiuixAppTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth()) {
        // Pixel's hero: a two-line title with a prominent shuffle button.
        Box(
            Modifier.fillMaxWidth()
                .height(if (compact) 152.dp else 220.dp)
                .padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 12.dp)
        ) {
            Column(Modifier.align(Alignment.TopStart).padding(top = 8.dp, start = 12.dp)) {
                Text(
                    strings.yourMixTitle,
                    fontWeight = FontWeight.Black,
                    fontSize = if (compact) 44.sp else 64.sp,
                    lineHeight = if (compact) 42.sp else 62.sp,
                    color = ink,
                )
                Text(
                    strings.yourMixSubtitle,
                    color = ink.copy(alpha = .7f),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val shuffleShape = RoundedCornerShape(if (compact) 22.dp else 28.dp)
            val shuffleModifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp)
                .size(if (compact) 56.dp else 72.dp)
                .then(
                    if (useMiuix) Modifier.miuixWidgetClick(
                        enabled = tracks.isNotEmpty(),
                        pressScale = 0.94f,
                        maxTiltDegrees = 7f,
                        shape = shuffleShape,
                    ) { onRemix(tracks) } else Modifier
                )
                .clip(shuffleShape)
                .background(if (tracks.isNotEmpty()) accent else surface)
                .then(if (useMiuix) Modifier else Modifier.clickable(enabled = tracks.isNotEmpty()) { onRemix(tracks) })
            Box(shuffleModifier, contentAlignment = Alignment.Center) {
                val shuffleTint = if (tracks.isNotEmpty()) Color.White else ink.copy(alpha = .45f)
                if (useMiuix) {
                    MiuixShuffleGlyph(color = shuffleTint, contentDescription = strings.shuffle, modifier = Modifier.size(36.dp))
                } else {
                    Icon(Icons.Filled.Shuffle, contentDescription = strings.shuffle, tint = shuffleTint, modifier = Modifier.size(36.dp))
                }
            }
        }
        when {
            isLoading -> {
                Box(
                    Modifier.fillMaxWidth().height(100.dp).padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(24.dp)).background(surface),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = accent,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp
                    )
                }
            }
            tracks.isEmpty() -> {
                Box(Modifier.fillMaxWidth().height(100.dp).padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(24.dp)).background(surface), contentAlignment = Alignment.Center) {
                    Text(strings.noSongsToPlay, color = ink.copy(alpha = .65f), modifier = Modifier.padding(16.dp))
                }
            }
            else -> {
                PixelMixCollage(tracks = tracks, surface = surface, accent = accent, pattern = pattern, useMiuix = useMiuix, compact = compact, onPlay = onPlay)
            }
        }
    }

}

@Composable
private fun MiuixShuffleGlyph(color: Color, contentDescription: String, modifier: Modifier = Modifier) {
    Canvas(modifier.semantics { this.contentDescription = contentDescription }) {
        val strokeWidth = 3.dp.toPx()
        val arrowLength = 6.dp.toPx()
        val left = strokeWidth
        val right = size.width - strokeWidth
        val top = size.height * 0.27f
        val bottom = size.height * 0.73f
        val center = size.width * 0.5f
        val crossGap = 2.dp.toPx()
        val lineStyle = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val upperPath = Path().apply {
            moveTo(left, top)
            lineTo(center - crossGap, top)
            lineTo(center + crossGap, bottom)
            lineTo(right, bottom)
        }
        val lowerPath = Path().apply {
            moveTo(left, bottom)
            lineTo(center - crossGap, bottom)
            lineTo(center + crossGap, top)
            lineTo(right, top)
        }
        drawPath(upperPath, color, style = lineStyle)
        drawPath(lowerPath, color, style = lineStyle)

        val bottomArrow = Path().apply {
            moveTo(right - arrowLength, bottom - arrowLength)
            lineTo(right, bottom)
            lineTo(right - arrowLength, bottom + arrowLength)
        }
        val topArrow = Path().apply {
            moveTo(right - arrowLength, top - arrowLength)
            lineTo(right, top)
            lineTo(right - arrowLength, top + arrowLength)
        }
        drawPath(bottomArrow, color, style = lineStyle)
        drawPath(topArrow, color, style = lineStyle)
    }
}

/** PixelPlayerOSS collage positions, using Lambda's artwork. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PixelMixCollage(
    tracks: List<AudioTrack>,
    surface: Color,
    accent: Color,
    pattern: CollagePattern,
    useMiuix: Boolean,
    compact: Boolean,
    onPlay: (List<AudioTrack>, Int) -> Unit,
) {
    @Composable
    fun Tile(index: Int, width: Dp, height: Dp, modifier: Modifier, shape: Shape, rotation: Float) {
        val track = tracks.getOrNull(index) ?: return
        val interactionModifier = if (useMiuix) {
            Modifier.miuixWidgetClick(pressScale = 0.94f, maxTiltDegrees = 7f, shape = shape) { onPlay(tracks, index) }
        } else {
            Modifier.m3CardPress(shape = shape, overlayColor = Color.White) { onPlay(tracks, index) }
        }
        Box(
            modifier = modifier.size(minOf(width, height))
                .graphicsLayer { rotationZ = rotation }
                .then(interactionModifier)
                .clip(shape)
                .background(surface),
            contentAlignment = Alignment.Center,
        ) {
            if (useMiuix) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(accent.copy(alpha = .20f)))
            } else {
                Icon(Icons.Filled.MusicNote, null, tint = accent.copy(alpha = .5f), modifier = Modifier.size(32.dp))
            }
            AsyncImage(model = dev.shephard.player.ui.components.rememberStaticArtwork(track.albumArtUri), contentDescription = track.title,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .height(if (compact) 248.dp else 400.dp)
            .padding(if (compact) 8.dp else 14.dp)
    ) {
        val h = maxHeight
        // Grow only the artwork collage: the landscape hero is intentionally compact, but its
        // tiles can use the available height more aggressively than the portrait layout.
        val tileScale = if (compact) 1.25f else 1.10f
        val base = minOf((if (compact) 184.dp else 300.dp) * tileScale, h)
        val configs = remember(pattern, base, h, useMiuix) { buildCollageConfigs(pattern, base, h, useMiuix) }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(h * .6f)) {
                configs.take(3).forEachIndexed { index, cfg ->
                    Tile(index, cfg.width, cfg.height, Modifier.align(cfg.align).offset(cfg.offsetX, cfg.offsetY), cfg.shape, cfg.rot)
                }
            }
            Box(Modifier.fillMaxWidth().height(h * .4f)) {
                configs.drop(3).forEachIndexed { index, cfg ->
                    Tile(index + 3, cfg.width, cfg.height, Modifier.align(cfg.align).offset(cfg.offsetX, cfg.offsetY), cfg.shape, cfg.rot)
                }
            }
        }
    }
}

/** Live listening total, linked to the existing statistics page. */
@Composable
fun HomeListeningTime(totalMs: Long, useMiuix: Boolean, onClick: () -> Unit, compact: Boolean = false) {
    val strings = LocalStrings.current
    val accent = if (useMiuix) MiuixAppTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
    val surface = if (useMiuix) MiuixAppTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer
    val ink = if (useMiuix) MiuixAppTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onPrimaryContainer
    val totalSeconds = (totalMs.coerceAtLeast(0L) / 1000L)
    val totalHours = totalSeconds / 3600L
    val time = if (totalHours > 0L) {
        "${totalHours}${strings.hourShort} ${((totalSeconds / 60L) % 60L).toString().padStart(2, '0')}${strings.minuteShort}"
    } else {
        "${totalSeconds / 60L}${strings.minuteShort} ${(totalSeconds % 60L).toString().padStart(2, '0')}${strings.secondShort}"
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(surface, accent.copy(alpha = .24f))))
            .then(if (useMiuix) Modifier.miuixWidgetClick(pressScale = 0.94f, maxTiltDegrees = 7f, shape = RoundedCornerShape(26.dp), onClick = onClick)
                else Modifier.m3CardPress(shape = RoundedCornerShape(26.dp), overlayColor = Color.White, pressScale = 0.97f, onClick = onClick))
            .padding(if (compact) 12.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(if (compact) 40.dp else 50.dp).clip(CircleShape).background(accent.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Headphones, null, tint = accent, modifier = Modifier.size(if (compact) 21.dp else 25.dp))
        }
        Spacer(Modifier.width(if (compact) 10.dp else 14.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.totalListeningTime, color = ink.copy(alpha = .72f), style = MaterialTheme.typography.labelLarge, maxLines = 2)
            Text(
                time,
                color = ink,
                fontSize = if (compact) 21.sp else 25.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Filled.AutoAwesome, null, tint = accent, modifier = Modifier.size(if (compact) 20.dp else 23.dp))
    }
}
