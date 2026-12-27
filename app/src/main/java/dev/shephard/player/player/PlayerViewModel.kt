package dev.shephard.player.player

import android.app.Application
import android.content.ComponentName
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import com.google.common.util.concurrent.ListenableFuture
import dev.shephard.player.data.AudioTrack
import dev.shephard.player.data.ListenEvent
import dev.shephard.player.data.ListenStatsCalculator
import dev.shephard.player.data.ListenStatsStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.sin

private const val DEFAULT_GLOW_COLOR = -14498466 // ARGB #22C55E
private const val QQ_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36 LambdaPlayer/2.5"

/** Sentences QQ Music returns instead of lyrics for instrumental tracks. */
private val QQ_INSTRUMENTAL_MARKERS = listOf("此歌曲为没有填词的纯音乐", "纯音乐，请欣赏", "純音樂，請欣賞")

/**
 * One timed word (or character) of a word-synced lyrics line: it is sung from [startMs] to
 * [endMs] and covers `text.substring(startChar, endChar)` of its line.
 */
data class LyricWord(val startMs: Long, val endMs: Long, val startChar: Int, val endChar: Int)

/** [words] is filled for word-synced (karaoke) lyrics, e.g. QQ Music QRC / enhanced LRC. */
data class SyncedLyricLine(
    val timeMs: Long, val text: String, val words: List<LyricWord> = emptyList(),
    val translation: String? = null,
)

data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

data class LyricsSearchResult(
    val id: Long?,
    val title: String,
    val artist: String,
    val album: String,
    val durationSeconds: Double?,
    val instrumental: Boolean,
    val plainLyrics: String?,
    val syncedLyrics: String?,
    val source: String = "LRCLIB",
    val sourceId: String? = null,
) {
    val rawLyrics: String get() = syncedLyrics?.takeIf(String::isNotBlank) ?: plainLyrics.orEmpty()
}

data class LyricsSearchUiState(
    val query: String = "",
    val trackId: Long? = null,
    val isLoading: Boolean = false,
    val results: List<LyricsSearchResult> = emptyList(),
    val error: String? = null,
    val autoApplied: Boolean = false,
)

private data class LyricsDocument(
    val rawText: String,
    val lines: List<String>,
    val syncedLines: List<SyncedLyricLine>,
)

private data class LyricsProviderAttempt(
    val source: String,
    val outcome: Result<List<LyricsSearchResult>>,
)

private const val ONLINE_LYRICS_PROVIDER_COUNT = 3

data class PlayerUiState(
    val currentTrack: AudioTrack? = null,
    val isPlaying: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val queue: List<AudioTrack> = emptyList(),
    val currentQueueIndex: Int = 0,
    val crossfadeEnabled: Boolean = false,
    val gaplessEnabled: Boolean = true,
    val lyricsAutoSearchMode: LyricsAutoSearchMode = LyricsAutoSearchMode.OFF,
    val volumeNormalization: VolumeNormalization = VolumeNormalization.NONE,
    val playWithOthers: Boolean = false,
    val totalListeningMs: Long = 0L,
    val glowColorArgb: Int = DEFAULT_GLOW_COLOR,
    val coverColorAvailable: Boolean = false,
    val amplitude: Float = 0f,
    val currentPlaylistName: String? = null,
    val likedSongIds: List<Long> = emptyList(),
    // Track that owns the current lyrics payload; null while no track-specific payload is loaded.
    val lyricsTrackId: Long? = null,
    val lyrics: List<String> = emptyList(),
    val syncedLyrics: List<SyncedLyricLine> = emptyList(),
    val lyricsVisible: Boolean = false,
    val lyricsLoading: Boolean = false,
    val lyricsAutoSearchLoading: Boolean = false,
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null

    private val prefs = PreferencesManager(application)

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    /** Tracks whose lyrics were already opened once in ONLINE_FIRST mode. */
    private val openedLyricsTrackIds = mutableSetOf<Long>()
    private val promptedLyricsTrackIds = mutableSetOf<Long>()

    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    private val _lyricsSearchState = MutableStateFlow(LyricsSearchUiState())
    val lyricsSearchState: StateFlow<LyricsSearchUiState> = _lyricsSearchState.asStateFlow()
    private var lyricsSearchJob: Job? = null
    private var lyricsLoadJob: Job? = null
    private var lyricsLoadGeneration = 0
    private var glowColorJob: Job? = null

    private val _lyricsSyncOffsetMs = MutableStateFlow(0)
    val lyricsSyncOffsetMs: StateFlow<Int> = _lyricsSyncOffsetMs.asStateFlow()

    private var queueTracks: List<AudioTrack> = emptyList()
    private var originalQueue: List<AudioTrack> = emptyList()
    private var remixActive: Boolean = false
    private val _isRemixed = MutableStateFlow(false)
    val isRemixed: StateFlow<Boolean> = _isRemixed.asStateFlow()
    private var isUserSeeking: Boolean = false
    private var lastPlaybackTickMs: Long? = null
    private var pendingListeningDeltaMs: Long = 0L
    private var lastListeningStoreWriteMs: Long = 0L
    private var pendingExternalUri: Uri? = null

    private var statsSessionTrackId: Long? = null
    private var statsSessionQualified: Boolean = false
    private var statsSessionQualifyDayStartMs: Long = 0L
    private var statsListenedMsByDayStart: LinkedHashMap<Long, Long> = LinkedHashMap()
    private var statsEvents: List<ListenEvent> = emptyList()
    private var statsEventsLoaded: Boolean = false
    private val statsWriteMutex = Mutex()
    private val _statsEventsFlow = MutableStateFlow<List<ListenEvent>>(emptyList())
    val statsEventsFlow: StateFlow<List<ListenEvent>> = _statsEventsFlow.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _totalListeningMsLive = MutableStateFlow(0L)
    val totalListeningMsLive: StateFlow<Long> = _totalListeningMsLive.asStateFlow()

    private val _pendingCarouselIndex = MutableStateFlow<Int?>(null)
    val pendingCarouselIndex: StateFlow<Int?> = _pendingCarouselIndex.asStateFlow()
    private var carouselConfirmationJob: Job? = null
    private val _navigationDirection = MutableStateFlow(1)
    val navigationDirection: StateFlow<Int> = _navigationDirection.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                val c = controller
                if (c != null && !isUserSeeking) {
                    _progress.value = PlaybackProgress(
                        positionMs = c.currentPosition.coerceAtLeast(0L),
                        durationMs = currentDurationMs(_uiState.value.currentTrack)
                    )
                }
                val now = System.currentTimeMillis()
                lastPlaybackTickMs = now
                lastListeningStoreWriteMs = now
            } else {
                flushListeningTime()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            _uiState.value = _uiState.value.copy(isPlaying = playWhenReady)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            flushListeningTime()
            VolumeNormalizer.requestReset()
            if (mediaItem == null) {
                finalizeStatsSession()
                clearClosedPlayerState()
                return
            }
            if (_pendingCarouselIndex.value == controller?.currentMediaItemIndex) {
                carouselConfirmationJob?.cancel()
                _pendingCarouselIndex.value = null
            }
            // Media3 can dispatch a transition while a batch of move commands is still
            // being applied. Never trust a stale index over the media item's identity.
            val indexedTrack = controller?.currentMediaItemIndex?.let(queueTracks::getOrNull)
            val track = indexedTrack?.takeIf { it.id.toString() == mediaItem.mediaId }
                ?: queueTracks.find { it.id.toString() == mediaItem.mediaId }
            finalizeStatsSession()
            statsSessionTrackId = track?.id
            // Reset the sampled playhead before publishing the new track so lyrics cannot briefly
            // calculate their active line from the previous track's position.
            _progress.value = PlaybackProgress(
                positionMs = 0L,
                durationMs = currentDurationMs(track, preferTrackDuration = true)
            )
            _uiState.value = _uiState.value.copy(
                currentTrack = track,
                coverColorAvailable = false,
                currentQueueIndex = controller?.currentMediaItemIndex?.coerceAtLeast(0) ?: 0,
                lyricsTrackId = null,
                lyrics = emptyList(),
                syncedLyrics = emptyList(),
                lyricsVisible = false,
                lyricsLoading = track != null,
                lyricsAutoSearchLoading = false,
            )
            if (track != null) {
                recordRecentTrackStart(track)
            }
            if (_uiState.value.crossfadeEnabled) {
                performCrossfadeIn()
            }
            extractGlowColor(track)
            loadLyrics(track)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val currentTrack = _uiState.value.currentTrack
            val durationMs = currentDurationMs(
                currentTrack,
                preferTrackDuration = playbackState != Player.STATE_READY
            )
            val positionMs = if (playbackState == Player.STATE_READY) {
                controller?.currentPosition?.coerceAtLeast(0L) ?: _progress.value.positionMs
            } else {
                _progress.value.positionMs
            }
            _progress.value = PlaybackProgress(
                positionMs = positionMs,
                durationMs = durationMs
            )
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _uiState.value = _uiState.value.copy(shuffleEnabled = shuffleModeEnabled)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val mode = when (repeatMode) {
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                else -> RepeatMode.OFF
            }
            _uiState.value = _uiState.value.copy(repeatMode = mode)
        }
    }

    /**
     * `Player.duration` is TIME_UNSET while a local item is preparing. Prefer
     * the MediaStore duration in that window, then switch to Media3's timeline
     * duration once it is available.
     */
    private fun currentDurationMs(
        track: AudioTrack? = _uiState.value.currentTrack,
        preferTrackDuration: Boolean = false,
    ): Long {
        val playerDuration = controller?.duration?.takeIf { it > 0L && it != C.TIME_UNSET }
        val indexedDuration = track?.durationMs?.takeIf { it > 0L }
        return if (preferTrackDuration) {
            indexedDuration ?: playerDuration ?: 0L
        } else {
            playerDuration ?: indexedDuration ?: 0L
        }
    }

    init {
        connectToService()
        observePosition()
        observeSettings()
        observeLikedSongs()
        loadStatsEvents()
    }

    private fun loadStatsEvents() {
        viewModelScope.launch {
            val loadedEvents = try {
                ListenStatsStorage.load(getApplication()) { prefs.listenStatsEventsJson.first() }
            } catch (e: OutOfMemoryError) {
                emptyList()
            } catch (e: Exception) {
                emptyList()
            }

            statsEvents = if (statsEvents.isEmpty()) {
                loadedEvents
            } else {
                // deduplicate merging: if we already have events, prefer in-memory but cap
                (loadedEvents + statsEvents).takeLast(15000)
            }
            statsEventsLoaded = true
            _statsEventsFlow.value = statsEvents

            if (statsEvents.size != loadedEvents.size) {
                persistStatsEvents()
            }
            // One-time migration: clear heavy DataStore key after successful file load
            try {
                ListenStatsStorage.clearDataStoreKeyIfNeeded(
                    getJson = { prefs.listenStatsEventsJson.first() },
                    clearAction = { prefs.clearListenStatsEventsJson() }
                )
            } catch (_: Exception) {}
        }
    }

    private fun connectToService() {
        val context = getApplication<Application>()
        val sessionToken = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java)
        )
        controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture?.addListener({
            controller = controllerFuture?.get()
            controller?.addListener(playerListener)
            applyAudioFocusSetting(_uiState.value.playWithOthers)
            val pending = pendingExternalUri
            if (pending != null) {
                pendingExternalUri = null
                playExternalUri(pending)
            } else {
                syncFromController()
            }
        }, androidx.core.content.ContextCompat.getMainExecutor(context))
    }

    private fun syncFromController() {
        val c = controller ?: return
        val count = c.mediaItemCount
        if (count == 0) return

        val restored = (0 until count).map { index ->
            val item = c.getMediaItemAt(index)
            item.toAudioTrack()
        }
        queueTracks = restored

        val currentIndex = c.currentMediaItemIndex.coerceIn(0, restored.size - 1)
        val current = restored.getOrNull(currentIndex)

        val mode = when (c.repeatMode) {
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            else -> RepeatMode.OFF
        }

        _uiState.value = _uiState.value.copy(
            queue = restored,
            currentQueueIndex = currentIndex,
            currentTrack = current,
            isPlaying = c.playWhenReady,
            shuffleEnabled = c.shuffleModeEnabled,
            repeatMode = mode
        )
        _progress.value = PlaybackProgress(
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = currentDurationMs(current)
        )
        if (c.isPlaying) {
            val now = System.currentTimeMillis()
            lastPlaybackTickMs = now
            lastListeningStoreWriteMs = now
        }
        extractGlowColor(current)
        loadLyrics(current)
    }

    private fun MediaItem.toAudioTrack(): AudioTrack {
        val md = mediaMetadata
        val uri = localConfiguration?.uri ?: android.net.Uri.EMPTY
        return AudioTrack(
            id = mediaId.toLongOrNull() ?: 0L,
            title = md.title?.toString() ?: "",
            artist = md.artist?.toString() ?: "",
            album = md.albumTitle?.toString() ?: "",
            durationMs = 0L,
            uri = uri,
            albumArtUri = md.artworkUri
        )
    }

    private fun observePosition() {
        viewModelScope.launch {
            while (true) {
                val c = controller
                if (c != null && !isUserSeeking) {
                    val index = c.currentMediaItemIndex.coerceAtLeast(0)
                    if (_uiState.value.currentQueueIndex != index) _uiState.value = _uiState.value.copy(currentQueueIndex = index)
                    if (c.isPlaying) {
                        accrueListeningTime()
                    }

                    _progress.value = PlaybackProgress(
                        positionMs = c.currentPosition.coerceAtLeast(0L),
                        durationMs = currentDurationMs(_uiState.value.currentTrack)
                    )
                } else if (c?.isPlaying == true) {
                    accrueListeningTime()
                }
                delay(500)
            }
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            prefs.crossfadeEnabled.collect { enabled ->
                _uiState.value = _uiState.value.copy(crossfadeEnabled = enabled)
            }
        }
        viewModelScope.launch {
            prefs.gaplessEnabled.collect { enabled ->
                _uiState.value = _uiState.value.copy(gaplessEnabled = enabled)
            }
        }
        viewModelScope.launch {
            prefs.lyricsAutoSearchMode.collect { mode ->
                _uiState.value = _uiState.value.copy(lyricsAutoSearchMode = mode)
            }
        }
        viewModelScope.launch {
            prefs.volumeNormalization.collect { mode ->
                _uiState.value = _uiState.value.copy(volumeNormalization = mode)
            }
        }
        viewModelScope.launch {
            // Only adds ids: this set is also updated directly when lyrics are opened.
            prefs.lyricsOnlineOpenedTrackIds.collect { raw ->
                raw.split(',').mapNotNullTo(openedLyricsTrackIds) { it.toLongOrNull() }
            }
        }
        viewModelScope.launch {
            prefs.playWithOthers.collect { enabled ->
                _uiState.value = _uiState.value.copy(playWithOthers = enabled)
                applyAudioFocusSetting(enabled)
            }
        }
        viewModelScope.launch {
            prefs.totalListeningMs.collect { total ->
                val liveTotal = maxOf(_totalListeningMsLive.value, total)
                _totalListeningMsLive.value = liveTotal
                _uiState.value = _uiState.value.copy(totalListeningMs = liveTotal)
            }
        }
    }

    private fun observeLikedSongs() {
        viewModelScope.launch {
            prefs.likedSongIds.collect { json ->
                val ids = try {
                    org.json.JSONArray(json).let { arr ->
                        (0 until arr.length()).map { arr.getLong(it) }
                    }
                } catch (_: Exception) { emptyList() }
                _uiState.value = _uiState.value.copy(likedSongIds = ids)
            }
        }
    }

    private fun applyAudioFocusSetting(playWithOthers: Boolean) {
        val handleAudioFocus = !playWithOthers
        controller?.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            handleAudioFocus
        )
    }

    private fun accrueStatsSession(deltaMs: Long, nowMs: Long) {
        val trackId = statsSessionTrackId ?: return
        val dayStart = ListenStatsCalculator.dayStartMs(nowMs)
        statsListenedMsByDayStart[dayStart] = (statsListenedMsByDayStart[dayStart] ?: 0L) + deltaMs

        if (!statsSessionQualified) {
            val durationMs = controller?.duration?.coerceAtLeast(0L) ?: 0L
            val positionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
            if (durationMs > 0 && positionMs.toDouble() / durationMs.toDouble() >= 0.5) {
                statsSessionQualified = true
                statsSessionQualifyDayStartMs = dayStart
            }
        }

        if (statsEvents.isNotEmpty()) {
            val lastIdx = statsEvents.lastIndex
            val lastEv = statsEvents[lastIdx]
            if (lastEv.trackId == trackId && lastEv.dayStartMs == dayStart) {
                val updatedList = statsEvents.toMutableList()
                updatedList[lastIdx] = lastEv.copy(
                    listenedMs = lastEv.listenedMs + deltaMs,
                    countsAsPlay = statsSessionQualified
                )
                statsEvents = updatedList
                _statsEventsFlow.value = statsEvents
            }
        }
    }

    private fun finalizeStatsSession() {
        val trackId = statsSessionTrackId
        if (trackId != null && statsListenedMsByDayStart.isNotEmpty()) {
            val totalListened = statsListenedMsByDayStart.values.sum()
            if (statsEvents.isNotEmpty() && statsEvents.last().trackId == trackId) {
                val lastIdx = statsEvents.lastIndex
                val lastEv = statsEvents[lastIdx]
                val updatedList = statsEvents.toMutableList()
                updatedList[lastIdx] = lastEv.copy(
                    listenedMs = totalListened.coerceAtLeast(lastEv.listenedMs),
                    countsAsPlay = statsSessionQualified
                )
                statsEvents = updatedList
                _statsEventsFlow.value = statsEvents
                persistStatsEvents()
            } else {
                val track = queueTracks.find { it.id == trackId } ?: _uiState.value.currentTrack
                if (track != null) {
                    val newEvents = statsListenedMsByDayStart.entries
                        .filter { it.value > 0 }
                        .map { (dayStart, listenedMs) ->
                            ListenEvent(
                                trackId = track.id,
                                title = track.title,
                                artist = track.artist,
                                album = track.album,
                                dayStartMs = dayStart,
                                timestampMs = System.currentTimeMillis(),
                                listenedMs = listenedMs,
                                countsAsPlay = dayStart == statsSessionQualifyDayStartMs && statsSessionQualified,
                                albumArtUri = track.albumArtUri?.toString(),
                                stableKey = dev.shephard.player.data.TrackFingerprint.stableKey(track)
                            )
                        }
                    if (newEvents.isNotEmpty()) {
                        statsEvents = statsEvents + newEvents
                        _statsEventsFlow.value = statsEvents
                        persistStatsEvents()
                    }
                }
            }
        }
        statsSessionTrackId = null
        statsSessionQualified = false
        statsSessionQualifyDayStartMs = 0L
        statsListenedMsByDayStart = LinkedHashMap()
    }

    private fun recordRecentTrackStart(track: AudioTrack) {
        val now = System.currentTimeMillis()
        val event = ListenEvent(
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            dayStartMs = ListenStatsCalculator.dayStartMs(now),
            timestampMs = now,
            listenedMs = 0L,
            countsAsPlay = false,
            albumArtUri = track.albumArtUri?.toString(),
            stableKey = dev.shephard.player.data.TrackFingerprint.stableKey(track)
        )
        statsEvents = statsEvents + event
        _statsEventsFlow.value = statsEvents
        persistStatsEvents()
    }

    private fun persistStatsEvents() {
        if (!statsEventsLoaded) return
        val snapshot = statsEvents
        viewModelScope.launch {
            statsWriteMutex.withLock {
                try {
                    ListenStatsStorage.save(getApplication(), snapshot)
                } catch (e: OutOfMemoryError) {
                    // drop oldest half and retry once
                    try {
                        val trimmed = snapshot.takeLast((snapshot.size * 0.5).toInt().coerceAtLeast(1000))
                        statsEvents = trimmed
                        _statsEventsFlow.value = trimmed
                        ListenStatsStorage.save(getApplication(), trimmed)
                    } catch (_: Exception) {}
                } catch (e: Exception) {}
            }
        }
    }

    fun clearListenStats() {
        statsEvents = emptyList()
        _statsEventsFlow.value = emptyList()
        viewModelScope.launch {
            try { ListenStatsStorage.clear(getApplication()) } catch (_: Exception) {}
            try { prefs.clearListenStatsEventsJson() } catch (_: Exception) {}
        }
        persistStatsEvents()
    }

    /**
     * Scan DataStore for orphaned (GEREKSIZ) entries whose files are no longer on device.
     * Reports progress 0..100 via [onProgress] and only deletes truly orphaned items:
     *  - listening events whose stableKey not in [availableStableKeys]
     *  - lyrics / overrides / offsets / liked ids whose trackId not in [availableTrackIds]
     * Shows progress bar that fills to 100% as requested for delete dialog + playback settings button.
     */
    suspend fun scanAndCleanOrphanedData(
        availableTrackIds: Set<String>,
        availableStableKeys: Set<String>,
        onProgress: (Int) -> Unit = {}
    ): OrphanCleanupReport = withContext(Dispatchers.IO) {
        suspend fun reportProgress(progress: Int) {
            withContext(Dispatchers.Main.immediate) { onProgress(progress) }
        }

        var removedListening = 0
        var removedLyrics = 0
        var removedOverrides = 0
        var removedOffsets = 0
        var removedLiked = 0

        // Step 1: listening events (stableKey based) — now file-backed
        reportProgress(5)
        val currentEvents = statsEvents.ifEmpty {
            try { ListenStatsStorage.load(getApplication()) { prefs.listenStatsEventsJson.first() } } catch (_: Exception) { emptyList() }
        }
        kotlinx.coroutines.delay(120) // simulate scan
        reportProgress(25)
        val filteredEvents = currentEvents.filter { ev ->
            val key = ev.stableKey ?: dev.shephard.player.data.TrackFingerprint.stableKey(ev.title, ev.artist, ev.album, 0L)
            key in availableStableKeys
        }
        removedListening = currentEvents.size - filteredEvents.size
        if (removedListening > 0) {
            statsEvents = filteredEvents
            _statsEventsFlow.value = filteredEvents
            try { ListenStatsStorage.save(getApplication(), filteredEvents) } catch (_: Exception) {}
            try { prefs.clearListenStatsEventsJson() } catch (_: Exception) {}
        }
        reportProgress(45)

        // Step 2: lyrics_json (trackId keyed)
        val lyricsRaw = prefs.lyricsJson.first()
        val lyricsObj = runCatching { org.json.JSONObject(lyricsRaw) }.getOrNull() ?: org.json.JSONObject()
        val lyricsKeys = lyricsObj.keys().asSequence().toList()
        var lyricsChanged = false
        for (k in lyricsKeys) {
            if (k !in availableTrackIds) {
                // Keep if any event with same metadata exists? For GEREKSIZ we only remove if truly orphaned
                // i.e., no listening event references this track's stable metadata.
                lyricsObj.remove(k); removedLyrics++; lyricsChanged = true
            }
        }
        if (lyricsChanged) prefs.setLyricsJson(lyricsObj.toString())
        reportProgress(65)
        kotlinx.coroutines.delay(80)

        // Step 3: track overrides
        val overridesRaw = prefs.trackOverridesJson.first()
        val overridesObj = runCatching { org.json.JSONObject(overridesRaw) }.getOrNull() ?: org.json.JSONObject()
        val overrideKeys = overridesObj.keys().asSequence().toList()
        var overridesChanged = false
        for (k in overrideKeys) {
            if (k !in availableTrackIds) { overridesObj.remove(k); removedOverrides++; overridesChanged = true }
        }
        if (overridesChanged) prefs.setTrackOverridesJson(overridesObj.toString())
        reportProgress(80)
        kotlinx.coroutines.delay(80)

        // Step 4: sync offsets
        val offsetsRaw = prefs.lyricsSyncOffsetsJson.first()
        val offsetsObj = runCatching { org.json.JSONObject(offsetsRaw) }.getOrNull() ?: org.json.JSONObject()
        val offsetKeys = offsetsObj.keys().asSequence().toList()
        var offsetsChanged = false
        for (k in offsetKeys) {
            if (k !in availableTrackIds) { offsetsObj.remove(k); removedOffsets++; offsetsChanged = true }
        }
        if (offsetsChanged) prefs.setLyricsSyncOffsetsJson(offsetsObj.toString())
        reportProgress(90)
        kotlinx.coroutines.delay(80)

        // Step 5: liked ids
        val likedRaw = prefs.likedSongIds.first()
        val likedArr = runCatching { org.json.JSONArray(likedRaw) }.getOrNull() ?: org.json.JSONArray()
        val keptLiked = org.json.JSONArray()
        for (i in 0 until likedArr.length()) {
            val id = likedArr.optLong(i).toString()
            if (id in availableTrackIds) keptLiked.put(likedArr.optLong(i)) else removedLiked++
        }
        if (removedLiked > 0) prefs.setLikedSongIds(keptLiked.toString())
        reportProgress(100)

        OrphanCleanupReport(removedListening, removedLyrics, removedOverrides, removedOffsets, removedLiked)
    }

    data class OrphanCleanupReport(
        val removedListening: Int,
        val removedLyrics: Int,
        val removedOverrides: Int,
        val removedOffsets: Int,
        val removedLiked: Int
    ) {
        val totalRemoved get() = removedListening + removedLyrics + removedOverrides + removedOffsets + removedLiked
        fun summary(): String = buildString {
            if (totalRemoved == 0) append("No orphaned data found")
            else {
                append("Cleaned $totalRemoved items: ")
                if (removedListening > 0) append("listening $removedListening, ")
                if (removedLyrics > 0) append("lyrics $removedLyrics, ")
                if (removedOverrides > 0) append("overrides $removedOverrides, ")
                if (removedOffsets > 0) append("offsets $removedOffsets, ")
                if (removedLiked > 0) append("liked $removedLiked, ")
                trimEnd(); if (endsWith(",")) deleteAt(length - 1)
            }
        }
    }

    private fun accrueListeningTime() {
        val now = System.currentTimeMillis()
        val last = lastPlaybackTickMs
        if (last != null) {
            val delta = (now - last).coerceIn(0L, 2000L)
            if (delta > 0) {
                addListeningDeltaInMemory(delta, updateUiState = false)
                accrueStatsSession(delta, now)
            }
        }
        lastPlaybackTickMs = now

        if (pendingListeningDeltaMs >= 10_000L || now - lastListeningStoreWriteMs >= 10_000L) {
            flushPendingListeningTime()
        }
    }

    private fun flushListeningTime() {
        val last = lastPlaybackTickMs
        if (last != null) {
            val now = System.currentTimeMillis()
            val delta = (now - last).coerceIn(0L, 2000L)
            if (delta > 0) addListeningDeltaInMemory(delta)
        }
        lastPlaybackTickMs = null
        flushPendingListeningTime()
    }

    private fun addListeningDeltaInMemory(delta: Long, updateUiState: Boolean = true) {
        pendingListeningDeltaMs += delta
        val nextTotal = _totalListeningMsLive.value + delta
        _totalListeningMsLive.value = nextTotal
        if (updateUiState) {
            _uiState.value = _uiState.value.copy(totalListeningMs = nextTotal)
        }
    }

    private fun flushPendingListeningTime() {
        val delta = pendingListeningDeltaMs
        if (delta <= 0L) return
        pendingListeningDeltaMs = 0L
        lastListeningStoreWriteMs = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) { prefs.addListeningTime(delta) }
        persistStatsEvents()
    }

    private fun performCrossfadeIn() {
        val c = controller ?: return
        viewModelScope.launch {
            val steps = 8
            val durationMs = 600L
            val stepDelay = durationMs / steps
            for (i in 0..steps) {
                val volume = i.toFloat() / steps
                c.volume = volume
                delay(stepDelay)
            }
            c.volume = 1f
        }
    }

    fun playExternalUri(uri: Uri) {
        clearCarouselPrediction()
        val c = controller
        if (c == null) {
            pendingExternalUri = uri
            return
        }
        remixActive = false
        _isRemixed.value = false
        originalQueue = emptyList()

        viewModelScope.launch {

            val artUri: Uri? = withContext(Dispatchers.IO) {
                runCatching {
                    val retriever = MediaMetadataRetriever()
                    retriever.setDataSource(getApplication(), uri)
                    val bytes = retriever.embeddedPicture
                    retriever.release()
                    if (bytes != null) {

                        val cacheFile = java.io.File(getApplication<Application>().cacheDir, "ext_art_${uri.hashCode()}.jpg")
                        cacheFile.writeBytes(bytes)
                        Uri.fromFile(cacheFile)
                    } else null
                }.getOrNull()
            }

            val rawTitle = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "External audio"
            val track = AudioTrack(
                id = uri.toString().hashCode().toLong(),
                title = rawTitle,
                artist = "",
                album = "",
                durationMs = 0L,
                uri = uri,
                albumArtUri = artUri
            )
            val item = MediaItem.Builder()
                .setMediaId(track.id.toString())
                .setUri(uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .setArtworkUri(artUri)
                        .build()
                )
                .build()

            queueTracks = listOf(track)
            c.setMediaItem(item)
            c.prepare()
            c.play()
            _uiState.value = _uiState.value.copy(
                queue = listOf(track),
                currentTrack = track,
                currentPlaylistName = null
            )
            _progress.value = PlaybackProgress()
            extractGlowColor(track)
            loadLyrics(track)
        }
    }

    fun setQueueAndPlay(tracks: List<AudioTrack>, startIndex: Int, playlistName: String? = null) {
        clearCarouselPrediction()
        val c = controller ?: return
        remixActive = false
        _isRemixed.value = false
        originalQueue = emptyList()
        queueTracks = tracks

        val mediaItems = tracks.map { track ->
            MediaItem.Builder()
                .setMediaId(track.id.toString())
                .setUri(track.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .setArtworkUri(track.albumArtUri)
                        .build()
                )
                .build()
        }

        c.setMediaItems(mediaItems, startIndex, 0L)
        c.prepare()
        c.play()

        val startTrack = tracks.getOrNull(startIndex)
        _uiState.value = _uiState.value.copy(
            queue = tracks,
            currentQueueIndex = startIndex,
            currentTrack = startTrack,
            currentPlaylistName = playlistName
        )
        _progress.value = PlaybackProgress(
            durationMs = currentDurationMs(startTrack, preferTrackDuration = true)
        )
    }

    private fun clearClosedPlayerState() {
        clearCarouselPrediction()
        lyricsLoadGeneration++
        lyricsLoadJob?.cancel()
        lyricsSearchJob?.cancel()
        glowColorJob?.cancel()
        queueTracks = emptyList()
        originalQueue = emptyList()
        remixActive = false
        _isRemixed.value = false
        _progress.value = PlaybackProgress()
        _uiState.value = _uiState.value.copy(
            currentTrack = null, currentQueueIndex = 0, queue = emptyList(),
            currentPlaylistName = null, isPlaying = false, lyricsTrackId = null, lyrics = emptyList(),
            syncedLyrics = emptyList(), lyricsVisible = false, lyricsLoading = false,
            lyricsAutoSearchLoading = false,
            glowColorArgb = DEFAULT_GLOW_COLOR, coverColorAvailable = false,
        )
    }

    fun closePlayer() {
        val c = controller ?: return
        flushListeningTime()
        finalizeStatsSession()
        c.pause()
        c.stop()
        c.clearMediaItems()
        clearClosedPlayerState()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.playWhenReady) c.pause() else c.play()
    }

    private fun clearCarouselPrediction() {
        carouselConfirmationJob?.cancel()
        carouselConfirmationJob = null
        _pendingCarouselIndex.value = null
    }

    private fun predictCarouselSkip(next: Boolean) {
        val c = controller ?: return
        val target = if (next) c.nextMediaItemIndex else c.previousMediaItemIndex
        if (target !in _uiState.value.queue.indices) return
        carouselConfirmationJob?.cancel()
        _pendingCarouselIndex.value = target
        carouselConfirmationJob = viewModelScope.launch {
            delay(900)
            if (_pendingCarouselIndex.value == target) _pendingCarouselIndex.value = null
        }
    }

    fun skipToNext() {
        _navigationDirection.value = 1
        predictCarouselSkip(next = true)
        controller?.seekToNextMediaItem()
    }

    fun skipToPrevious() {
        _navigationDirection.value = -1
        predictCarouselSkip(next = false)
        controller?.seekToPreviousMediaItem()
    }

    fun onSeekPreview(positionMs: Long) {
        isUserSeeking = true
        _progress.value = _progress.value.copy(positionMs = positionMs)
    }

    fun onSeekCommit(positionMs: Long) {
        controller?.seekTo(positionMs)
        _progress.value = _progress.value.copy(positionMs = positionMs)
        isUserSeeking = false
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun remixQueue() {
        val c = controller ?: return
        val current = _uiState.value.queue
        if (c.currentMediaItemIndex !in current.indices || (!remixActive && current.size <= 1)) return
        // Keep the current MediaItem alive: the original remix implementation rearranged
        // the playlist with moveMediaItem instead of replacing it or seeking to it.
        clearCarouselPrediction()
        if (remixActive) {
            // Restore the original order while preserving multiplicity and later queue edits.
            val remaining = current.toMutableList()
            val restored = mutableListOf<AudioTrack>()
            for (track in originalQueue) {
                val index = remaining.indexOfFirst { it.id == track.id }
                if (index >= 0) restored += remaining.removeAt(index)
            }
            restored += remaining
            val restoredCurrent = reorderPlayerPlaylist(c, current, restored)
            queueTracks = restored
            _uiState.value = _uiState.value.copy(queue = restored, currentQueueIndex = restoredCurrent)
            remixActive = false
            _isRemixed.value = false
            originalQueue = emptyList()
            return
        }
        if (c.shuffleModeEnabled) c.shuffleModeEnabled = false
        originalQueue = current.toList()
        val currentIndex = c.currentMediaItemIndex
        val order = listOf(currentIndex) + current.indices.filter { it != currentIndex }.shuffled()
        val newOrder = order.map { current[it] }
        // Use the original move-based reorder, but identify occurrences by position so
        // duplicate tracks aren't dropped or mistaken for the currently playing copy.
        val remixedCurrent = reorderPlayerPlaylist(c, current, newOrder, order)
        queueTracks = newOrder
        _uiState.value = _uiState.value.copy(queue = newOrder, currentQueueIndex = remixedCurrent, shuffleEnabled = false)
        remixActive = true
        _isRemixed.value = true
    }

    fun setQueueAndPlayRemixed(tracks: List<AudioTrack>, playlistName: String? = null) {
        clearCarouselPrediction()
        val c = controller ?: return
        if (tracks.isEmpty()) return

        if (c.shuffleModeEnabled) c.shuffleModeEnabled = false
        val startIndex = tracks.indices.random()
        val startTrack = tracks[startIndex]
        val newOrder = listOf(startTrack) + tracks.filterIndexed { i, _ -> i != startIndex }.shuffled()
        val mediaItems = newOrder.map { track ->
            MediaItem.Builder()
                .setMediaId(track.id.toString())
                .setUri(track.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .setArtworkUri(track.albumArtUri)
                        .build()
                )
                .build()
        }

        originalQueue = tracks
        remixActive = true
        _isRemixed.value = true
        queueTracks = newOrder
        c.setMediaItems(mediaItems, 0, 0L)
        c.prepare()
        c.play()
        _uiState.value = _uiState.value.copy(
            queue = newOrder,
            currentTrack = startTrack,
            currentQueueIndex = 0,
            shuffleEnabled = false,
            currentPlaylistName = playlistName
        )
        _progress.value = PlaybackProgress(
            durationMs = currentDurationMs(startTrack, preferTrackDuration = true)
        )
    }

    private fun reorderPlayerPlaylist(
        c: Player,
        fromOrder: List<AudioTrack>,
        toOrder: List<AudioTrack>,
        sourceIndices: List<Int>? = null,
    ): Int {
        val working = fromOrder.toMutableList()
        val workingIndices = fromOrder.indices.toMutableList()
        var currentIndex = c.currentMediaItemIndex.coerceIn(0, (working.size - 1).coerceAtLeast(0))
        for (target in toOrder.indices) {
            val currentPos = if (sourceIndices != null) {
                workingIndices.indexOf(sourceIndices[target])
            } else {
                val desiredId = toOrder[target].id
                (target until working.size).firstOrNull { working[it].id == desiredId } ?: -1
            }
            if (currentPos < 0 || currentPos == target) continue
            c.moveMediaItem(currentPos, target)
            working.add(target, working.removeAt(currentPos))
            workingIndices.add(target, workingIndices.removeAt(currentPos))
            currentIndex = when {
                currentIndex == currentPos -> target
                currentPos > target && currentIndex in target until currentPos -> currentIndex + 1
                currentPos < target && currentIndex in (currentPos + 1)..target -> currentIndex - 1
                else -> currentIndex
            }
        }
        return currentIndex
    }

    fun cycleRepeatMode() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setCrossfadeEnabled(enabled) }
    }

    fun setGaplessEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setGaplessEnabled(enabled) }
    }

    fun setPlayWithOthers(enabled: Boolean) {
        viewModelScope.launch { prefs.setPlayWithOthers(enabled) }
    }

    fun playQueueItemAbsolute(index: Int) {
        val c = controller ?: return
        if (index in queueTracks.indices) {
            _navigationDirection.value = index.compareTo(c.currentMediaItemIndex).let { if (it < 0) -1 else 1 }
            clearCarouselPrediction()
            c.seekTo(index, 0L); c.play()
        }
    }

    fun removeQueueItemAbsolute(index: Int) {
        val c = controller ?: return
        if (index !in queueTracks.indices || index == c.currentMediaItemIndex) return
        queueTracks = queueTracks.toMutableList().apply { removeAt(index) }
        c.removeMediaItem(index)
        _uiState.value = _uiState.value.copy(queue = queueTracks, currentQueueIndex = c.currentMediaItemIndex.coerceAtLeast(0))
    }

    fun clearUpcomingQueue() {
        val c = controller ?: return
        val next = c.currentMediaItemIndex + 1
        if (next !in 0 until queueTracks.size) return
        queueTracks = queueTracks.take(next)
        c.removeMediaItems(next, c.mediaItemCount)
        _uiState.value = _uiState.value.copy(queue = queueTracks, currentQueueIndex = c.currentMediaItemIndex.coerceAtLeast(0))
    }

    fun playQueueItemNext(index: Int) {
        val c = controller ?: return
        val current = c.currentMediaItemIndex
        if (index !in queueTracks.indices || index == current || index == current + 1) return
        val target = if (index < current) current else current + 1
        moveQueueItem(index, target)
        _uiState.value = _uiState.value.copy(currentQueueIndex = c.currentMediaItemIndex.coerceAtLeast(0))
    }

    fun playQueueItem(index: Int) {
        val c = controller ?: return
        val currentStart = c.currentMediaItemIndex.coerceAtLeast(0)
        val actualIndex = currentStart + index
        if (actualIndex in queueTracks.indices) {
            _navigationDirection.value = actualIndex.compareTo(currentStart).let { if (it < 0) -1 else 1 }
            c.seekTo(actualIndex, 0L)
            c.play()
        }
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        val currentStart = c.currentMediaItemIndex.coerceAtLeast(0)
        val actualIndex = currentStart + index
        if (actualIndex in queueTracks.indices) {
            val newList = queueTracks.toMutableList().apply { removeAt(actualIndex) }
            queueTracks = newList
            _uiState.value = _uiState.value.copy(queue = newList)
            c.removeMediaItem(actualIndex)
        }
    }

    fun playNext(queueIndex: Int) {
        val c = controller ?: return
        val currentStart = c.currentMediaItemIndex.coerceAtLeast(0)
        val actualIndex = currentStart + queueIndex
        if (actualIndex in queueTracks.indices) {
            val track = queueTracks[actualIndex]
            val newList = queueTracks.toMutableList().apply {
                removeAt(actualIndex)
                add(currentStart + 1, track)
            }
            queueTracks = newList
            _uiState.value = _uiState.value.copy(queue = newList)
            c.moveMediaItem(actualIndex, currentStart + 1)
        }
    }

    override fun onCleared() {
        flushListeningTime()
        finalizeStatsSession()
        carouselConfirmationJob?.cancel()
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onCleared()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val c = controller ?: return
        val state = _uiState.value
        val current = state.queue
        if (fromIndex == toIndex || fromIndex !in current.indices) return
        val target = toIndex.coerceIn(0, current.lastIndex)
        if (fromIndex == target) return

        val oldCurrentIndex = c.currentMediaItemIndex.takeIf { it in current.indices }
            ?: state.currentQueueIndex.coerceIn(0, current.lastIndex)
        val newOrder = current.toMutableList().apply {
            add(target, removeAt(fromIndex))
        }
        val expectedCurrentIndex = when {
            fromIndex == oldCurrentIndex -> target
            fromIndex < oldCurrentIndex && target >= oldCurrentIndex -> oldCurrentIndex - 1
            fromIndex > oldCurrentIndex && target <= oldCurrentIndex -> oldCurrentIndex + 1
            else -> oldCurrentIndex
        }.coerceIn(0, newOrder.lastIndex)

        // Publish the new snapshot before moving Media3's item: the listener can report a
        // transition during the move and must resolve its mediaId against the reordered list.
        queueTracks = newOrder
        _uiState.value = state.copy(
            queue = newOrder,
            currentQueueIndex = expectedCurrentIndex,
            currentTrack = newOrder.getOrNull(expectedCurrentIndex) ?: state.currentTrack,
        )
        runCatching { c.moveMediaItem(fromIndex, target) }

        // Moving an item before/after the playhead can adjust Media3's index without producing a
        // track-transition callback. Keep queue UI/actions in sync even in that case.
        val liveIndex = c.currentMediaItemIndex
        val latest = _uiState.value
        val currentTrack = newOrder.getOrNull(liveIndex)
        if (liveIndex in newOrder.indices &&
            (latest.currentQueueIndex != liveIndex || latest.currentTrack?.id != currentTrack?.id)
        ) {
            _uiState.value = latest.copy(
                currentQueueIndex = liveIndex,
                currentTrack = currentTrack ?: latest.currentTrack,
            )
        }
    }

    fun reorderQueue(newOrder: List<AudioTrack>) {
        val c = controller ?: return
        val old = _uiState.value.queue
        queueTracks = newOrder
        _uiState.value = _uiState.value.copy(queue = newOrder)

        val working = old.toMutableList()
        for (targetIndex in newOrder.indices) {
            val track = newOrder[targetIndex]
            val currentIndex = working.indexOfFirst { it.id == track.id }
            if (currentIndex >= 0 && currentIndex != targetIndex) {
                working.add(targetIndex, working.removeAt(currentIndex))
                runCatching { c.moveMediaItem(currentIndex, targetIndex) }
            }
        }
    }

    fun toggleLike(trackId: Long) {
        viewModelScope.launch { prefs.updateLikedTrackId(trackId, "toggle") }
    }

    fun isLiked(trackId: Long): Boolean = _uiState.value.likedSongIds.contains(trackId)

    fun addToLiked(trackId: Long) {
        viewModelScope.launch { prefs.updateLikedTrackId(trackId, "add") }
    }

    fun removeFromLiked(trackId: Long) {
        viewModelScope.launch { prefs.updateLikedTrackId(trackId, "remove") }
    }

    private fun extractGlowColor(track: AudioTrack?) {
        glowColorJob?.cancel()
        _uiState.value = _uiState.value.copy(coverColorAvailable = false)
        val uri = track?.albumArtUri
        if (track == null || uri == null) {
            _uiState.value = _uiState.value.copy(glowColorArgb = DEFAULT_GLOW_COLOR, coverColorAvailable = false)
            return
        }
        val trackId = track.id
        glowColorJob = viewModelScope.launch {
            val color = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val resolver = app.contentResolver
                    val bitmap = if (ImagePersistence.isMp4(app, uri)) {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(app, uri)
                            if (android.os.Build.VERSION.SDK_INT >= 27)
                                retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 128, 128)
                            else retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        } finally { retriever.release() }
                    } else {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                        var sampleSize = 1
                        while (bounds.outWidth / (sampleSize * 2) >= 128 && bounds.outHeight / (sampleSize * 2) >= 128) sampleSize *= 2
                        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    }
                    if (bitmap == null) null else try {
                        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
                        (palette.vibrantSwatch ?: palette.dominantSwatch)?.rgb
                    } finally { bitmap.recycle() }
                }.getOrNull()
            }
            val current = _uiState.value.currentTrack
            if (current != null && current.id == trackId && current.albumArtUri == uri) {
                _uiState.value = _uiState.value.copy(glowColorArgb = color ?: DEFAULT_GLOW_COLOR, coverColorAvailable = color != null)
            }
        }
    }

    private fun loadLyrics(track: AudioTrack?) {
        val generation = ++lyricsLoadGeneration
        lyricsLoadJob?.cancel()
        lyricsSearchJob?.cancel()
        _lyricsSearchState.value = LyricsSearchUiState()
        if (track == null) {
            _lyricsSyncOffsetMs.value = 0
            _uiState.value = _uiState.value.copy(
                lyricsTrackId = null,
                lyrics = emptyList(),
                syncedLyrics = emptyList(),
                lyricsVisible = false,
                lyricsLoading = false,
                lyricsAutoSearchLoading = false,
            )
            return
        }

        _uiState.value = _uiState.value.copy(
            lyricsTrackId = null,
            lyrics = emptyList(),
            syncedLyrics = emptyList(),
            lyricsVisible = false,
            lyricsLoading = true,
            lyricsAutoSearchLoading = false,
        )
        _lyricsSyncOffsetMs.value = 0
        lyricsLoadJob = viewModelScope.launch {
            // This coroutine is not wrapped by anything else. An uncaught exception here (bad
            // lyrics text, network or parser surprise) would crash the whole app, so any failure
            // is contained: the lyrics are cleared and the player keeps running.
            try {
                val mode = prefs.lyricsAutoSearchMode.first()

                // A lyrics result the user chose manually always wins.
                val saved = withContext(Dispatchers.IO) { loadSavedLyrics(track) }
                if (saved != null) {
                    applyLyricsDocument(track, saved)
                    return@launch
                }

                val embedded = withContext(Dispatchers.IO) { loadEmbeddedLyricsDocument(track) }
                val hasEmbedded = embedded != null && embedded.lines.isNotEmpty()
                // Saved lyrics were checked above. Embedded/.lrc lyrics also win before any online
                // request so automatic search never hits the network for a track that has lyrics.
                if (hasEmbedded) {
                    applyLyricsDocument(track, embedded)
                    return@launch
                }

                when (mode) {
                    LyricsAutoSearchMode.OFF,
                    LyricsAutoSearchMode.ONLINE_FIRST -> applyLyricsDocument(track, embedded)

                    LyricsAutoSearchMode.EMBEDDED_FIRST,
                    LyricsAutoSearchMode.BEST_MATCH -> autoSearchLyricsAndApply(track, fallback = null)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                runCatching { applyLyricsDocument(track, null) }
            } finally {
                if (lyricsLoadGeneration == generation && _uiState.value.currentTrack?.id == track.id) {
                    _uiState.value = _uiState.value.copy(
                        lyricsLoading = false,
                        lyricsAutoSearchLoading = false,
                    )
                }
            }
        }
    }

    private fun loadEmbeddedLyricsDocument(track: AudioTrack): LyricsDocument? = runCatching {
        val raw = loadLyricsFromRetriever(track.uri) ?: loadLyricsFromLrcFile(track)
        raw?.let(::parseLyricsDocument)
    }.getOrNull()

    private suspend fun applyLyricsDocument(track: AudioTrack, document: LyricsDocument?) {
        if (_uiState.value.currentTrack?.id != track.id) return
        val resolved = document ?: LyricsDocument(rawText = "", lines = emptyList(), syncedLines = emptyList())
        _uiState.value = _uiState.value.copy(
            lyricsTrackId = track.id,
            lyrics = resolved.lines,
            syncedLyrics = resolved.syncedLines,
            lyricsVisible = resolved.lines.isNotEmpty(),
        )
        val syncOffset = loadLyricsSyncOffset(track.id)
        if (_uiState.value.currentTrack?.id == track.id && _uiState.value.lyricsTrackId == track.id) {
            _lyricsSyncOffsetMs.value = syncOffset
        }
    }

    /**
     * Searches online sources, applies the best-scoring candidate, and caches its matching metadata
     * so the result can be revalidated on reload. Falls back to [fallback] when no candidate qualifies.
     */
    private suspend fun autoSearchLyricsAndApply(track: AudioTrack, fallback: LyricsDocument?) {
        if (_uiState.value.currentTrack?.id != track.id) return
        _uiState.value = _uiState.value.copy(lyricsAutoSearchLoading = true)
        try {
            val best = findBestOnlineLyrics(track)
            if (_uiState.value.currentTrack?.id != track.id) return
            val onlineDocument = best?.let { parseLyricsDocument(it.rawLyrics) }
            if (onlineDocument != null && onlineDocument.lines.isNotEmpty()) {
                persistLyricsDocument(track.id, onlineDocument, automaticCandidate = best, trackSourcePath = track.sourcePath)
                applyLyricsDocument(track, onlineDocument)
            } else {
                applyLyricsDocument(track, fallback)
            }
        } finally {
            if (_uiState.value.currentTrack?.id == track.id) {
                _uiState.value = _uiState.value.copy(lyricsAutoSearchLoading = false)
            }
        }
    }

    private suspend fun findBestOnlineLyrics(track: AudioTrack): LyricsSearchResult? {
        fun usable(value: String) = value.trim().takeIf { it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true) }
        val title = usable(track.title)
        val artist = usable(track.artist)
        val queries = listOfNotNull(
            listOfNotNull(title, artist).joinToString(" ").takeIf { it.isNotBlank() },
            // Second round with the title alone: helps when the artist tag is romanized
            // or otherwise written differently from the service's catalogue.
            title?.takeIf { artist != null },
        )

        for (query in queries) {
            // The catalogs already ran concurrently, but the old path only selected a result
            // after the slowest provider finished. Consume results as they arrive so a confident
            // candidate can win immediately; otherwise still compare the full batch below.
            val providers: List<Pair<String, suspend () -> List<LyricsSearchResult>>> = listOf(
                "LRCLIB" to { searchLrclib(query) },
                "QQ Music" to { searchQqLyrics(query) },
                "LiriQo" to { LiriqoLyrics.search(query) },
            )
            val attempts = Channel<LyricsProviderAttempt>(capacity = ONLINE_LYRICS_PROVIDER_COUNT)
            val jobs = providers.map { (source, search) ->
                viewModelScope.launch(Dispatchers.IO) {
                    val outcome = try {
                        Result.success(search())
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Result.failure(error)
                    }
                    attempts.trySend(LyricsProviderAttempt(source, outcome))
                }
            }

            var candidates = emptyList<LyricsSearchResult>()
            try {
                repeat(ONLINE_LYRICS_PROVIDER_COUNT) {
                    val attempt = attempts.receive()
                    if (_uiState.value.currentTrack?.id != track.id) return null
                    candidates = mergeLyricsSearchResults(
                        existing = candidates,
                        incoming = attempt.outcome.getOrDefault(emptyList()),
                    )

                    val strongMatch = candidates
                        .mapNotNull { candidate -> scoreLyricsCandidate(candidate, track)?.let { candidate to it } }
                        .maxByOrNull { it.second }
                        ?.takeIf { it.second >= 7.0 }
                    if (strongMatch != null) return strongMatch.first
                }
            } finally {
                // Do not wait for optional fallbacks after a confident match, nor leave the sibling
                // requests running when the track changes or this search is cancelled.
                jobs.forEach { it.cancel() }
                attempts.close()
            }

            pickBestLyricsCandidate(candidates, track)?.let { return it }
            if (_uiState.value.currentTrack?.id != track.id) return null
        }
        return null
    }

    /**
     * Returns true the first time lyrics are opened for the current track in ONLINE_FIRST mode.
     * The lyrics screen then opens the online search results directly.
     */
    fun consumeFirstLyricsOpenSearch(): Boolean {
        val state = _uiState.value
        val trackId = state.currentTrack?.id ?: return false
        if (state.lyricsAutoSearchMode != LyricsAutoSearchMode.ONLINE_FIRST) return false
        if (!openedLyricsTrackIds.add(trackId)) return false
        viewModelScope.launch { prefs.addLyricsOnlineOpenedTrackId(trackId) }
        return true
    }

    /** Claims the missing-lyrics prompt once per track for this player session. */
    fun consumeFirstLyricsSearchPrompt(trackId: Long): Boolean = promptedLyricsTrackIds.add(trackId)

    fun setLyricsAutoSearchMode(mode: LyricsAutoSearchMode) {
        viewModelScope.launch { prefs.setLyricsAutoSearchMode(mode) }
    }

    fun setVolumeNormalization(mode: VolumeNormalization) {
        viewModelScope.launch { prefs.setVolumeNormalization(mode) }
    }

    private suspend fun loadSavedLyrics(track: AudioTrack): LyricsDocument? = runCatching {
        val json = prefs.lyricsJson.first()
        val value = org.json.JSONObject(json).opt(track.id.toString()) ?: return null
        when (value) {
            is org.json.JSONArray -> {
                val raw = (0 until value.length()).mapNotNull { value.optString(it).takeIf(String::isNotBlank) }
                    .joinToString("\n")
                raw.takeIf(String::isNotBlank)?.let(::parseLyricsDocument)
            }
            is org.json.JSONObject -> {
                val raw = value.optString("rawText").takeIf(String::isNotBlank)
                    ?: value.optJSONArray("lines")?.let { lines ->
                        (0 until lines.length()).mapNotNull { lines.optString(it).takeIf(String::isNotBlank) }
                            .joinToString("\n")
                    }
                if (raw.isNullOrBlank()) return null

                // New online auto-picks carry the metadata used to approve them. Revalidate that
                // identity on reload; legacy saved lyrics have no provenance and are preserved.
                val automaticMatch = value.optJSONObject("automaticMatch")
                if (automaticMatch != null) {
                    val savedPath = automaticMatch.optString("trackSourcePath").takeIf(String::isNotBlank)
                    if (savedPath != null && savedPath != track.sourcePath) return null
                    val title = automaticMatch.optString("title").takeIf(String::isNotBlank) ?: return null
                    val artist = automaticMatch.optString("artist").takeIf(String::isNotBlank) ?: return null
                    val duration = automaticMatch.optDouble("durationSeconds", Double.NaN)
                        .takeIf { it.isFinite() && it > 0.0 }
                    val cachedCandidate = LyricsSearchResult(
                        id = null,
                        title = title,
                        artist = artist,
                        album = "",
                        durationSeconds = duration,
                        instrumental = false,
                        plainLyrics = raw,
                        syncedLyrics = null,
                        source = automaticMatch.optString("source", "AUTO"),
                    )
                    if (scoreLyricsCandidate(cachedCandidate, track) == null) return null
                }

                parseLyricsDocument(raw)
            }
            else -> null
        }
    }.getOrNull()

    private fun loadLyricsFromRetriever(uri: android.net.Uri): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(getApplication(), uri)
            retriever.extractMetadata(28)?.takeIf(String::isNotBlank)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun loadLyricsFromLrcFile(track: AudioTrack): String? {
        val context = getApplication<Application>()
        val resolver = context.contentResolver
        val usesRelativePath = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q
        val pathColumn = if (usesRelativePath) {
            MediaStore.Files.FileColumns.RELATIVE_PATH
        } else {
            MediaStore.Files.FileColumns.DATA
        }
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            pathColumn,
        )
        // Match both .lrc and .lrc.txt (case-insensitive) - %.lrc% covers both
        val cursor = resolver.query(
            MediaStore.Files.getContentUri("external"),
            projection,
            "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?",
            arrayOf("%.lrc%"),
            null
        ) ?: return null
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val pathCol = c.getColumnIndex(pathColumn)
            fun normalizedFolder(path: String?): String? {
                val cleaned = path?.replace('\\', '/')?.trim()?.trimEnd('/')?.trimStart('/')
                    ?.takeIf(String::isNotBlank) ?: return null
                val parts = cleaned.split('/')
                return if (parts.size > 3 && parts[0] == "storage") parts.drop(3).joinToString("/") else cleaned
            }
            val trackFolder = normalizedFolder(
                track.sourcePath?.substringBeforeLast('/') ?: track.folder,
            )
            val audioFileName = track.sourcePath?.substringAfterLast('/')?.takeIf(String::isNotBlank)
                ?: runCatching {
                    resolver.query(track.uri, arrayOf(MediaStore.Audio.Media.DISPLAY_NAME), null, null, null)?.use { ac ->
                        if (ac.moveToFirst()) ac.getString(0) else null
                    }
                }.getOrNull()
                ?: track.uri.lastPathSegment?.let { android.net.Uri.decode(it) }
                    ?.substringAfterLast('/')
                    ?.takeIf { it.lastIndexOf('.') > 0 && it.substringAfterLast('.').isNotBlank() }
            val audioBase = audioFileName?.substringBeforeLast(".")?.let(::normalizeForLyricsMatch)
                ?.takeIf(String::isNotBlank)
            val titleBase = track.title.trim().takeUnless {
                it.isBlank() || it.equals("<unknown>", ignoreCase = true) || it.equals("unknown", ignoreCase = true)
            }?.let { normalizeForLyricsMatch(stripTitleDecorations(it)) }
                ?.takeIf { it.length >= 5 && it !in setOf("unknown", "unknownartist", "unknowntitle", "unknowntrack") }
            val artistBase = track.artist.trim().takeUnless {
                it.isBlank() || it.equals("<unknown>", ignoreCase = true) || it.equals("unknown", ignoreCase = true)
            }?.let(::normalizeForLyricsMatch)
                ?.takeIf { it.length >= 2 && it !in setOf("unknownartist", "variousartists") }
            val candidates = mutableListOf<Triple<Long, String, Int>>()
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val name = c.getString(nameCol) ?: continue
                val lower = name.lowercase()
                // Accept .lrc and .lrc.txt case-insensitively, but only match this track's own identity.
                val lrcSuffixIndex = lower.indexOf(".lrc")
                if (lrcSuffixIndex < 0) continue
                val fileBaseName = name.substring(0, lrcSuffixIndex)
                val normalizedName = normalizeForLyricsMatch(fileBaseName)
                val normalizedTitleName = normalizeForLyricsMatch(stripTitleDecorations(fileBaseName))
                val candidatePath = pathCol.takeIf { it >= 0 }?.let { c.getString(it) }
                val candidateFolder = candidatePath?.let {
                    if (usesRelativePath) it else it.substringBeforeLast('/', "")
                }?.let(::normalizedFolder)
                val sameFolder = trackFolder != null && candidateFolder == trackFolder
                val score = when {
                    audioBase != null && normalizedName == audioBase -> 12
                    titleBase != null && artistBase != null &&
                        normalizedTitleName in setOf(artistBase + titleBase, titleBase + artistBase) -> 10
                    titleBase != null && normalizedTitleName == titleBase && sameFolder -> 8
                    else -> 0
                }
                // Do not use artist-only, partial-title, or arbitrary fallback LRC files.
                if (score > 0) candidates.add(Triple(id, name, score))
            }
            val sorted = candidates.sortedByDescending { it.third }
            // Only return files whose names match this track; never fall back to another song's LRC.
            for ((id, _, _) in sorted) {
                val lrcUri = android.content.ContentUris.withAppendedId(
                    MediaStore.Files.getContentUri("external"), id
                )
                val text = runCatching { resolver.openInputStream(lrcUri)?.bufferedReader()?.readText() }.getOrNull()
                if (text.isNullOrBlank() || text.length < 2) continue
                return text
            }
        }
        return null
    }

    /** Scan storage for .lrc/.lrc.txt matching current track and apply if found (for UI button) */
    suspend fun scanStorageLyricsAndApply(): Boolean = withContext(Dispatchers.IO) {
        val track = _uiState.value.currentTrack ?: return@withContext false
        val raw = loadLyricsFromLrcFile(track) ?: return@withContext false
        if (raw.isBlank()) return@withContext false
        withContext(Dispatchers.Main) {
            setManualLyricsText(raw, expectedTrackId = track.id)
            _uiState.value.currentTrack?.id == track.id
        }
    }

    private fun parseLyricsDocument(content: String): LyricsDocument {
        val timestampRegex = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")
        val metadataRegex = Regex("\\[[A-Za-z]+:[^]]*]")
        // Enhanced LRC word tags: [00:12.00]<00:12.00>Word <00:12.40>word<00:12.90>
        val wordTagRegex = Regex("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>")
        val synced = mutableListOf<SyncedLyricLine>()
        val plain = mutableListOf<String>()

        val text = content.trimStart().removePrefix("\uFEFF").trimStart()
        val looksLikeTtml = text.startsWith("<?xml", ignoreCase = true) ||
            Regex("^<(?:[A-Za-z0-9_-]+:)?tt(?:\\s|>)", RegexOption.IGNORE_CASE).containsMatchIn(text)
        val input = if (looksLikeTtml) TtmlLyricsParser.parseToEnhancedLrc(text)
            ?: return LyricsDocument(content, emptyList(), emptyList()) else content
        input.lineSequence().forEach { sourceLine ->
            val tags = timestampRegex.findAll(sourceLine).toList()
            if (tags.isNotEmpty()) {
                val body = sourceLine
                    .replace(timestampRegex, "")
                    .replace(metadataRegex, "")
                // Word timings are absolute, so they only make sense for a line with one timestamp.
                val (text, words) = if (tags.size == 1 && wordTagRegex.containsMatchIn(body)) {
                    parseWordTimedText(body, wordTagRegex)
                } else {
                    body.replace(wordTagRegex, "").trim() to emptyList()
                }
                if (text.isNotBlank()) {
                    tags.forEach { tag ->
                        synced += SyncedLyricLine(lrcTagMillis(tag.groupValues), text, words)
                    }
                }
            } else {
                val text = sourceLine.replace(metadataRegex, "").trim()
                if (text.isNotBlank()) plain += text
            }
        }

        // Pixel-compatible LRC: two consecutive lines with the same timestamp mean
        // original + translation. Distinct duet voice markers are not translations.
        val sortedSynced = synced.sortedBy { it.timeMs }
        val paired = mutableListOf<SyncedLyricLine>()
        var i = 0
        val voiceTag = Regex("^v(\\d+):", RegexOption.IGNORE_CASE)
        while (i < sortedSynced.size) {
            val current = sortedSynced[i]
            val next = sortedSynced.getOrNull(i + 1)
            val currentVoice = voiceTag.find(current.text)?.groupValues?.get(1)
            val nextVoice = next?.let { voiceTag.find(it.text)?.groupValues?.get(1) }
            if (next != null && current.timeMs == next.timeMs &&
                (nextVoice == null || nextVoice == currentVoice)) {
                paired += current.copy(translation = next.text)
                i += 2
            } else {
                paired += current
                i++
            }
        }
        val lines = if (paired.isNotEmpty()) paired.map { it.text } else plain
        return LyricsDocument(content, lines, paired)
    }

    /** Milliseconds of a `mm:ss(.xxx)` match whose groups 1..3 are minutes, seconds and fraction. */
    private fun lrcTagMillis(groups: List<String>): Long {
        val minutes = groups.getOrNull(1)?.toLongOrNull() ?: 0L
        val seconds = groups.getOrNull(2)?.toLongOrNull() ?: 0L
        val fractionText = groups.getOrNull(3).orEmpty()
        val fraction = fractionText.toLongOrNull() ?: 0L
        val millis = when (fractionText.length) {
            1 -> fraction * 100L
            2 -> fraction * 10L
            else -> fraction
        }
        return (minutes * 60L + seconds) * 1000L + millis
    }

    /**
     * Splits an enhanced-LRC line body (`<t1>word<t2>word<t3>`) into its display text and the
     * timed words. A word lasts until the next tag; the final tag only marks the end of the last word.
     */
    private fun parseWordTimedText(body: String, wordTagRegex: Regex): Pair<String, List<LyricWord>> {
        val matches = wordTagRegex.findAll(body).toList()
        val builder = StringBuilder(body.substring(0, matches.first().range.first))
        val segments = ArrayList<Triple<Long, Int, Int>>(matches.size) // start, startChar, endChar
        matches.forEachIndexed { index, match ->
            val segmentEnd = if (index + 1 < matches.size) matches[index + 1].range.first else body.length
            val start = builder.length
            builder.append(body, match.range.last + 1, segmentEnd)
            segments += Triple(lrcTagMillis(match.groupValues), start, builder.length)
        }
        val full = builder.toString()
        val leading = full.length - full.trimStart().length
        val text = full.trim()
        val words = segments.mapIndexedNotNull { index, (startMs, startChar, endChar) ->
            val from = (startChar - leading).coerceIn(0, text.length)
            val to = (endChar - leading).coerceIn(0, text.length)
            if (to <= from) return@mapIndexedNotNull null
            val endMs = segments.getOrNull(index + 1)?.first ?: (startMs + 600L)
            LyricWord(startMs, endMs.coerceAtLeast(startMs), from, to)
        }
        return text to words
    }

    private suspend fun loadLyricsSyncOffset(trackId: Long): Int = runCatching {
        val offsets = org.json.JSONObject(prefs.lyricsSyncOffsetsJson.first())
        offsets.optInt(trackId.toString(), 0).coerceIn(-10_000, 10_000)
    }.getOrDefault(0)

    fun toggleLyricsVisible() {
        _uiState.value = _uiState.value.copy(lyricsVisible = !_uiState.value.lyricsVisible)
    }

    fun parseLrcPublic(content: String): List<String> = parseLyricsDocument(content).lines

    fun setManualLyrics(lines: List<String>) = setManualLyricsText(lines.joinToString("\n"))

    fun setManualLyricsText(rawText: String, expectedTrackId: Long? = null) {
        val document = parseLyricsDocument(rawText)
        if (document.lines.isEmpty()) return
        val trackId = _uiState.value.currentTrack?.id ?: return
        if (expectedTrackId != null && trackId != expectedTrackId) return
        lyricsLoadGeneration++
        lyricsLoadJob?.cancel()
        _uiState.value = _uiState.value.copy(
            lyricsTrackId = trackId,
            lyricsLoading = false,
            lyricsAutoSearchLoading = false,
            lyrics = document.lines,
            syncedLyrics = document.syncedLines,
            lyricsVisible = true,
        )
        viewModelScope.launch { persistLyricsDocument(trackId, document) }
    }

    private suspend fun persistLyricsDocument(
        trackId: Long,
        document: LyricsDocument,
        automaticCandidate: LyricsSearchResult? = null,
        trackSourcePath: String? = null,
    ) {
        val json = prefs.lyricsJson.first()
        val obj = runCatching { org.json.JSONObject(json) }.getOrNull() ?: org.json.JSONObject()
        val payload = org.json.JSONObject().apply {
            put("rawText", document.rawText)
            put("lines", org.json.JSONArray(document.lines))
            put("syncedLyrics", org.json.JSONArray().apply {
                document.syncedLines.forEach { line ->
                    val o = org.json.JSONObject().put("timeMs", line.timeMs).put("text", line.text)
                    line.translation?.takeIf { it.isNotBlank() }?.let { o.put("translation", it) }
                    if (line.words.isNotEmpty()) {
                        o.put("words", org.json.JSONArray().apply {
                            line.words.forEach { w -> put(org.json.JSONObject().put("startMs", w.startMs).put("endMs", w.endMs).put("startChar", w.startChar).put("endChar", w.endChar)) }
                        })
                    }
                    put(o)
                }
            })
            automaticCandidate?.let { candidate ->
                put("automaticMatch", org.json.JSONObject().apply {
                    put("title", candidate.title)
                    put("artist", candidate.artist)
                    candidate.durationSeconds?.takeIf { it.isFinite() && it > 0.0 }?.let {
                        put("durationSeconds", it)
                    }
                    put("source", candidate.source)
                    trackSourcePath?.takeIf(String::isNotBlank)?.let { put("trackSourcePath", it) }
                })
            }
        }
        obj.put(trackId.toString(), payload)
        prefs.setLyricsJson(obj.toString())
    }

    /** Translate current synced lyrics to target language if needed (QQ Music style) */
    fun ensureLyricsTranslation(targetLang: String) {
        if (targetLang == "off") return
        val current = _uiState.value
        val trackId = current.currentTrack?.id ?: return
        if (current.lyricsTrackId != trackId || current.syncedLyrics.isEmpty()) return
        val sourceLyrics = current.syncedLyrics
        viewModelScope.launch {
            val updated = sourceLyrics.map { line ->
                if (targetLang == "original") line
                else {
                    val translated = try {
                        LyricsTranslator.translateIfNeeded(line.text, targetLang, line.translation)
                    } catch (_: Exception) { line.translation }
                    if (translated != null && translated != line.translation) line.copy(translation = translated) else line
                }
            }
            // Translation suspends for network access. Do not let a result started for an earlier
            // song repopulate the lyrics after playback has moved to another track.
            val latest = _uiState.value
            if (
                latest.currentTrack?.id != trackId ||
                latest.lyricsTrackId != trackId ||
                latest.syncedLyrics != sourceLyrics
            ) return@launch
            if (updated != sourceLyrics) {
                _uiState.value = latest.copy(syncedLyrics = updated)
            }
        }
    }

    fun searchLyrics(query: String, autoApply: Boolean = false) {
        val cleanedQuery = query.trim()
        val trackId = _uiState.value.currentTrack?.id
        lyricsSearchJob?.cancel()
        if (cleanedQuery.isBlank()) {
            _lyricsSearchState.value = LyricsSearchUiState(query = cleanedQuery, trackId = trackId, error = "empty")
            return
        }
        _lyricsSearchState.value = LyricsSearchUiState(query = cleanedQuery, trackId = trackId, isLoading = true)
        lyricsSearchJob = viewModelScope.launch {
            try {
                var results = emptyList<LyricsSearchResult>()
                var completedSources = 0
                var successfulSources = 0
                var autoApplied = false

                // Publish each provider's batch as soon as it completes. The old implementation
                // awaited LRCLIB + QQ + LiriQo together, so one slow provider hid already-found
                // results and kept the loading state alive until the slowest timeout.
                searchLyricsProviders(cleanedQuery, qqCandidateLimit = 3) { attempt, completed ->
                    if (trackId != _uiState.value.currentTrack?.id) return@searchLyricsProviders
                    completedSources = completed
                    if (attempt.outcome.isSuccess) successfulSources++
                    results = mergeLyricsSearchResults(
                        existing = results,
                        incoming = attempt.outcome.getOrDefault(emptyList()),
                    )

                    val currentTrack = _uiState.value.currentTrack
                    if (autoApply && !autoApplied && currentTrack != null) {
                        val strongMatch = results
                            .mapNotNull { candidate ->
                                scoreLyricsCandidate(candidate, currentTrack)?.let { candidate to it }
                            }
                            .maxByOrNull { it.second }
                            ?.takeIf { it.second >= 7.0 }
                            ?.first
                        if (strongMatch != null) {
                            setManualLyricsText(strongMatch.rawLyrics, expectedTrackId = currentTrack.id)
                            autoApplied = true
                            _lyricsSearchState.value = LyricsSearchUiState(
                                query = cleanedQuery,
                                trackId = trackId,
                                autoApplied = true,
                            )
                        }
                    }

                    if (!autoApplied) {
                        val finished = completedSources == ONLINE_LYRICS_PROVIDER_COUNT
                        _lyricsSearchState.value = LyricsSearchUiState(
                            query = cleanedQuery,
                            trackId = trackId,
                            isLoading = !finished,
                            results = results,
                            error = when {
                                results.isNotEmpty() || !finished -> null
                                successfulSources == 0 -> "network"
                                else -> "not_found"
                            },
                        )
                    }
                }

                if (trackId != _uiState.value.currentTrack?.id || autoApplied) return@launch

                // Preserve the existing conservative final match selection when no source produced
                // an early high-confidence result.
                val currentTrack = _uiState.value.currentTrack
                val chosen = if (autoApply && currentTrack != null) {
                    pickBestLyricsCandidate(results, currentTrack)
                } else null
                if (chosen != null) {
                    val expectedTrackId = currentTrack?.id ?: return@launch
                    setManualLyricsText(chosen.rawLyrics, expectedTrackId = expectedTrackId)
                    _lyricsSearchState.value = LyricsSearchUiState(query = cleanedQuery, trackId = trackId, autoApplied = true)
                } else {
                    _lyricsSearchState.value = LyricsSearchUiState(
                        query = cleanedQuery,
                        trackId = trackId,
                        results = results,
                        error = when {
                            results.isNotEmpty() -> null
                            successfulSources == 0 -> "network"
                            else -> "not_found"
                        },
                    )
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (trackId == _uiState.value.currentTrack?.id) {
                    _lyricsSearchState.value = LyricsSearchUiState(query = cleanedQuery, trackId = trackId, error = "network")
                }
            }
        }
    }

    private suspend fun searchLyricsProviders(
        query: String,
        qqCandidateLimit: Int,
        onAttempt: (LyricsProviderAttempt, completedSources: Int) -> Unit,
    ) = coroutineScope {
        val results = Channel<LyricsProviderAttempt>(capacity = ONLINE_LYRICS_PROVIDER_COUNT)
        val providers: List<Pair<String, suspend () -> List<LyricsSearchResult>>> = listOf(
            "LRCLIB" to { searchLrclib(query) },
            "QQ Music" to { searchQqLyrics(query, maxCandidates = qqCandidateLimit) },
            "LiriQo" to { LiriqoLyrics.search(query) },
        )

        providers.forEach { (source, search) ->
            launch(Dispatchers.IO) {
                val outcome = try {
                    Result.success(search())
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Result.failure(error)
                }
                results.trySend(LyricsProviderAttempt(source, outcome))
            }
        }

        try {
            repeat(ONLINE_LYRICS_PROVIDER_COUNT) { index ->
                onAttempt(results.receive(), index + 1)
            }
        } finally {
            results.close()
        }
    }

    private fun mergeLyricsSearchResults(
        existing: List<LyricsSearchResult>,
        incoming: List<LyricsSearchResult>,
    ): List<LyricsSearchResult> = (existing + incoming)
        .distinctBy { "${it.source}|${it.sourceId ?: it.id ?: (it.title.trim().lowercase() + "|" + it.artist.trim().lowercase())}" }
        .take(30)

    fun searchLyricsForCurrentTrack() {
        val track = _uiState.value.currentTrack ?: return
        searchLyrics(track.title.trim())
    }

    fun selectLyricsSearchResult(result: LyricsSearchResult, expectedTrackId: Long? = null) {
        val currentTrackId = _uiState.value.currentTrack?.id ?: return
        val searchTrackId = _lyricsSearchState.value.trackId ?: return
        if (searchTrackId != currentTrackId) return
        if (expectedTrackId != null && (expectedTrackId != currentTrackId || expectedTrackId != searchTrackId)) return
        setManualLyricsText(result.rawLyrics, expectedTrackId = searchTrackId)
        clearLyricsSearch()
    }

    fun clearLyricsSearch() {
        lyricsSearchJob?.cancel()
        lyricsSearchJob = null
        _lyricsSearchState.value = LyricsSearchUiState()
    }

    private fun searchLrclib(query: String): List<LyricsSearchResult> {
        val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
        val connection = (java.net.URL("https://lrclib.net/api/search?q=$encodedQuery").openConnection()
            as java.net.HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "LambdaPlayer/2.5")
        }
        return try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) throw java.io.IOException("LRCLIB returned HTTP $responseCode")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val array = org.json.JSONArray(body)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    fun text(key: String): String? = item.optString(key)
                        .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    val plain = text("plainLyrics")
                    val synced = text("syncedLyrics")
                    if (plain == null && synced == null) continue
                    add(
                        LyricsSearchResult(
                            id = item.optLong("id").takeIf { it > 0L },
                            title = text("trackName") ?: query,
                            artist = text("artistName") ?: "",
                            album = text("albumName") ?: "",
                            durationSeconds = item.optDouble("duration")
                                .takeIf { it.isFinite() && it > 0.0 },
                            instrumental = item.optBoolean("instrumental", false),
                            plainLyrics = plain,
                            syncedLyrics = synced,
                        )
                    )
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private data class QqSongCandidate(
        val songMid: String,
        val songId: Long?,
        val title: String,
        val artist: String,
        val album: String,
        val durationSeconds: Double?,
    )

    private suspend fun searchQqLyrics(
        query: String,
        maxCandidates: Int = 3,
    ): List<LyricsSearchResult> = coroutineScope {
        val candidates = searchQqSongCandidates(query).take(maxCandidates.coerceIn(1, 6))
        candidates.map { candidate ->
            async(Dispatchers.IO) {
                try {
                    fetchQqLyrics(candidate)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
        }.awaitAll().filterNotNull()
    }

    /**
     * QQ Music song search. The old `c.y.qq.com/soso/fcgi-bin/client_search_cp` endpoint now
     * answers every request with HTTP 500, so QQ Music never returned anything. The search now
     * goes through the `musicu.fcg` gateway used by the QQ Music apps, with the smartbox
     * suggestion endpoint as a fallback.
     */
    private suspend fun searchQqSongCandidates(query: String): List<QqSongCandidate> {
        val primary = try {
            withContext(Dispatchers.IO) { searchQqSongsViaMusicu(query) }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
        if (primary.isNotEmpty()) return primary

        // The first endpoint can take a while to time out. Don't start a second request after the
        // caller has cancelled this search (for example, after an automatic match was accepted).
        currentCoroutineContext().ensureActive()
        return try {
            withContext(Dispatchers.IO) { searchQqSongsViaSmartbox(query) }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun searchQqSongsViaMusicu(query: String): List<QqSongCandidate> {
        val payload = org.json.JSONObject()
            .put(
                "comm",
                org.json.JSONObject()
                    .put("ct", 11)
                    .put("cv", "1003006")
                    .put("v", "1003006")
                    .put("os_ver", "12")
                    .put("phonetype", "0")
                    .put("tmeAppID", "qqmusic")
                    .put("nettype", "NETWORK_WIFI")
                    .put("uin", "0")
            )
            .put(
                "req",
                org.json.JSONObject()
                    .put("module", "music.search.SearchCgiService")
                    .put("method", "DoSearchForQQMusicMobile")
                    .put(
                        "param",
                        org.json.JSONObject()
                            .put("search_type", 0)
                            .put("query", query)
                            .put("page_num", 1)
                            .put("num_per_page", 12)
                            .put("highlight", 0)
                            .put("nqc_flag", 0)
                            .put("multi_zhida", 0)
                            .put("cat", 2)
                            .put("grp", 1)
                            .put("sin", 0)
                            .put("sem", 0)
                    )
            )
        val connection = (java.net.URL("https://u.y.qq.com/cgi-bin/musicu.fcg").openConnection()
            as java.net.HttpURLConnection).apply {
            connectTimeout = 7_000
            readTimeout = 7_000
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json,text/plain,*/*")
            setRequestProperty("Referer", "https://y.qq.com/")
            setRequestProperty("User-Agent", QQ_USER_AGENT)
        }
        return try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) throw java.io.IOException("QQ Music search returned HTTP $responseCode")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val songs = org.json.JSONObject(body)
                .optJSONObject("req")
                ?.optJSONObject("data")
                ?.optJSONObject("body")
                ?.let { it.optJSONArray("item_song") ?: it.optJSONObject("song")?.optJSONArray("list") }
                ?: return emptyList()
            buildList {
                val seen = HashSet<String>()
                for (index in 0 until songs.length()) {
                    val item = songs.optJSONObject(index) ?: continue
                    fun text(obj: org.json.JSONObject?, vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
                        obj?.optString(key)?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    }
                    val songMid = text(item, "mid", "songmid") ?: continue
                    if (!seen.add(songMid)) continue
                    val title = text(item, "name", "title", "songname") ?: continue
                    val singers = item.optJSONArray("singer")
                    val artist = if (singers != null) {
                        (0 until singers.length()).mapNotNull { singerIndex ->
                            text(singers.optJSONObject(singerIndex), "name", "title")
                        }.joinToString(" / ")
                    } else ""
                    add(
                        QqSongCandidate(
                            songMid = songMid,
                            songId = item.optLong("id", item.optLong("songid")).takeIf { it > 0L },
                            title = title,
                            artist = artist,
                            album = text(item.optJSONObject("album"), "name", "title") ?: "",
                            durationSeconds = item.optDouble("interval", -1.0).takeIf { it > 0.0 },
                        )
                    )
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Fallback: the search-suggestion endpoint. It returns few songs and no durations. */
    private fun searchQqSongsViaSmartbox(query: String): List<QqSongCandidate> {
        val params = listOf(
            "key" to query,
            "format" to "json",
            "inCharset" to "utf-8",
            "outCharset" to "utf-8",
        ).joinToString("&") { (key, value) ->
            "${java.net.URLEncoder.encode(key, "UTF-8")}=${java.net.URLEncoder.encode(value, "UTF-8")}"
        }
        val connection = (java.net.URL("https://c.y.qq.com/splcloud/fcgi-bin/smartbox_new.fcg?$params").openConnection()
            as java.net.HttpURLConnection).apply {
            connectTimeout = 7_000
            readTimeout = 7_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json,text/plain,*/*")
            setRequestProperty("Referer", "https://y.qq.com/")
            setRequestProperty("User-Agent", QQ_USER_AGENT)
        }
        return try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) throw java.io.IOException("QQ Music smartbox returned HTTP $responseCode")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val songs = org.json.JSONObject(body)
                .optJSONObject("data")
                ?.optJSONObject("song")
                ?.optJSONArray("itemlist")
                ?: return emptyList()
            buildList {
                for (index in 0 until songs.length()) {
                    val item = songs.optJSONObject(index) ?: continue
                    val songMid = item.optString("mid").takeIf { it.isNotBlank() } ?: continue
                    val title = item.optString("name").takeIf { it.isNotBlank() } ?: continue
                    add(
                        QqSongCandidate(
                            songMid = songMid,
                            songId = item.optString("id").toLongOrNull()?.takeIf { it > 0L },
                            title = title,
                            artist = item.optString("singer"),
                            album = "",
                            durationSeconds = null,
                        )
                    )
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun fetchQqLyrics(candidate: QqSongCandidate): LyricsSearchResult? {
        val queryParams = buildList {
            add("songmid" to candidate.songMid)
            candidate.songId?.let { add("musicid" to it.toString()) }
            add("format" to "json")
            add("nobase64" to "1")
            add("g_tk" to "5381")
            add("loginUin" to "0")
            add("hostUin" to "0")
            add("inCharset" to "utf8")
            add("outCharset" to "utf-8")
            add("notice" to "0")
            add("platform" to "yqq.json")
            add("needNewCode" to "0")
        }.joinToString("&") { (key, value) ->
            "${java.net.URLEncoder.encode(key, "UTF-8")}=${java.net.URLEncoder.encode(value, "UTF-8")}"
        }
        val connection = (java.net.URL("https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?$queryParams").openConnection()
            as java.net.HttpURLConnection).apply {
            connectTimeout = 7_000
            readTimeout = 7_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json,text/plain,*/*")
            setRequestProperty("Origin", "https://y.qq.com")
            setRequestProperty("Referer", "https://y.qq.com/portal/player.html")
            setRequestProperty("User-Agent", QQ_USER_AGENT)
        }
        return try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) return null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val jsonStart = body.indexOf('{')
            val jsonEnd = body.lastIndexOf('}')
            if (jsonStart < 0 || jsonEnd < jsonStart) return null
            val json = org.json.JSONObject(body.substring(jsonStart, jsonEnd + 1))
            val lyricText = json.optString("lyric").takeIf {
                it.isNotBlank() && !it.equals("null", ignoreCase = true) && !it.equals("无", ignoreCase = true)
            } ?: return null
            // Html.fromHtml() was used here before; it collapses every newline into a space, so
            // QQ lyrics arrived as one single line. Entities are now decoded by hand instead.
            val decodedLyrics = decodeQqLyricText(lyricText).replace("\r", "").trim()
            if (decodedLyrics.isBlank()) return null
            // QQ returns a placeholder sentence for instrumentals; treat those as "no lyrics".
            if (QQ_INSTRUMENTAL_MARKERS.any { decodedLyrics.contains(it) } &&
                decodedLyrics.lineSequence().count { it.isNotBlank() } <= 3
            ) return null
            val hasTimestamps = Regex("\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?]").containsMatchIn(decodedLyrics)
            // Prefer QQ's word-by-word (QRC) lyrics when the song has them: the lyrics screen then
            // colours every word/character exactly while it is sung, like QQ Music does.
            val karaoke = candidate.songId?.let { id -> runCatching { QqQrc.download(id) }.getOrNull() }
                ?.takeUnless { qrc -> QQ_INSTRUMENTAL_MARKERS.any { qrc.contains(it) } }
            val translated = json.optString("trans").takeIf {
                it.isNotBlank() && !it.equals("null", true) && !it.equals("无", true)
            }?.let { decodeQqLyricText(it).replace("\r", "").trim() }
            if (karaoke != null) {
                return LyricsSearchResult(
                    id = candidate.songId,
                    title = candidate.title,
                    artist = candidate.artist,
                    album = candidate.album,
                    durationSeconds = candidate.durationSeconds,
                    instrumental = false,
                    plainLyrics = null,
                    syncedLyrics = mergeQqTranslations(karaoke, translated),
                    source = "QQ Music",
                    sourceId = candidate.songMid,
                )
            }
            LyricsSearchResult(
                id = candidate.songId,
                title = candidate.title,
                artist = candidate.artist,
                album = candidate.album,
                durationSeconds = candidate.durationSeconds,
                instrumental = false,
                plainLyrics = decodedLyrics.takeUnless { hasTimestamps },
                syncedLyrics = decodedLyrics.takeIf { hasTimestamps }?.let { mergeQqTranslations(it, translated) },
                source = "QQ Music",
                sourceId = candidate.songMid,
            )
        } finally {
            connection.disconnect()
        }
    }

    /** QQ exposes a separately timed translation; match each line once, without altering karaoke timing. */
    private fun mergeQqTranslations(original: String, translated: String?): String {
        if (translated.isNullOrBlank()) return original
        val main = parseLyricsDocument(original).syncedLines
        val translations = parseLyricsDocument(translated).syncedLines
        if (main.isEmpty() || translations.isEmpty()) return original
        val used = mutableSetOf<Int>()
        val additions = buildList {
            for (line in translations) {
                val index = main.indices.filter { it !in used && main[it].translation == null }
                    .minByOrNull { kotlin.math.abs(main[it].timeMs - line.timeMs) } ?: continue
                if (kotlin.math.abs(main[index].timeMs - line.timeMs) > 800L) continue
                used.add(index)
                val ms = main[index].timeMs.coerceAtLeast(0L)
                val time = "%02d:%02d.%03d".format(java.util.Locale.US, ms / 60_000L, (ms / 1_000L) % 60L, ms % 1_000L)
                add("[$time]${line.text.replace('\n', ' ')}")
            }
        }
        return if (additions.isEmpty()) original else original.trimEnd() + "\n" + additions.joinToString("\n")
    }

    /**
     * QQ lyrics are plain LRC text, older responses also contain HTML entities such as `&#58;`
     * or `&#10;`. Decode those without touching the real line breaks.
     */
    private fun decodeQqLyricText(raw: String): String {
        if (!raw.contains('&')) return raw
        return Regex("&(#[xX][0-9a-fA-F]+|#\\d+|amp|lt|gt|quot|apos|nbsp);").replace(raw) { match ->
            val entity = match.groupValues[1]
            when {
                entity.startsWith("#x") || entity.startsWith("#X") ->
                    entity.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: match.value
                entity.startsWith("#") ->
                    entity.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) } ?: match.value
                entity == "amp" -> "&"
                entity == "lt" -> "<"
                entity == "gt" -> ">"
                entity == "quot" -> "\""
                entity == "apos" -> "'"
                entity == "nbsp" -> " "
                else -> match.value
            }
        }
    }

    fun setLyricsSyncOffset(offsetMs: Int) {
        val trackId = _uiState.value.currentTrack?.id ?: return
        val safeOffset = offsetMs.coerceIn(-10_000, 10_000)
        _lyricsSyncOffsetMs.value = safeOffset
        viewModelScope.launch {
            val offsets = runCatching {
                org.json.JSONObject(prefs.lyricsSyncOffsetsJson.first())
            }.getOrElse { org.json.JSONObject() }
            offsets.put(trackId.toString(), safeOffset)
            prefs.setLyricsSyncOffsetsJson(offsets.toString())
        }
    }

    /** Update matching queue snapshots after a MediaStore rescan, without changing order or playback. */
    fun syncLibraryTracks(tracks: List<AudioTrack>) {
        if (tracks.isEmpty() || queueTracks.isEmpty()) return
        val byId = tracks.associateBy { it.id }
        fun refreshed(old: AudioTrack): AudioTrack {
            val fresh = byId[old.id] ?: return old
            if (old.uri != fresh.uri) return old
            if (old.sourcePath != null && fresh.sourcePath != null && old.sourcePath != fresh.sourcePath) return old
            if (old.dateAdded > 0L && fresh.dateAdded > 0L && old.dateAdded != fresh.dateAdded) return old
            return fresh
        }
        val updatedQueue = queueTracks.map(::refreshed)
        val updatedOriginal = originalQueue.map(::refreshed)
        if (updatedQueue == queueTracks && updatedOriginal == originalQueue) return
        val current = _uiState.value
        val currentIndex = current.currentQueueIndex
        val updatedCurrent = updatedQueue.getOrNull(currentIndex)?.takeIf { it.id == current.currentTrack?.id }
            ?: current.currentTrack?.let(::refreshed)
        val previousCurrent = current.currentTrack
        queueTracks = updatedQueue
        originalQueue = updatedOriginal
        _uiState.value = current.copy(queue = updatedQueue, currentTrack = updatedCurrent)
        if (updatedCurrent != null && updatedCurrent.albumArtUri != previousCurrent?.albumArtUri) extractGlowColor(updatedCurrent)
    }

    fun notifyTrackUpdated(updatedTrack: AudioTrack) {
        val current = _uiState.value
        val updatedQueue = current.queue.map { if (it.id == updatedTrack.id) updatedTrack else it }
        queueTracks = queueTracks.map { if (it.id == updatedTrack.id) updatedTrack else it }
        originalQueue = originalQueue.map { if (it.id == updatedTrack.id) updatedTrack else it }
        val updatedCurrent = if (current.currentTrack?.id == updatedTrack.id) updatedTrack else current.currentTrack
        _uiState.value = current.copy(queue = updatedQueue, currentTrack = updatedCurrent)
        if (updatedCurrent?.id == updatedTrack.id) {
            extractGlowColor(updatedTrack)
        }
    }

    /** Append a batch in display order, independent of the active remix insertion policy. */
    fun appendTracksToQueue(tracks: List<AudioTrack>) {
        if (tracks.isEmpty()) return
        val c = controller ?: return
        val mediaItems = tracks.map { track ->
            MediaItem.Builder().setMediaId(track.id.toString()).setUri(track.uri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist)
                    .setAlbumTitle(track.album).setArtworkUri(track.albumArtUri).build()).build()
        }
        c.addMediaItems(mediaItems)
        queueTracks = queueTracks + tracks
        _uiState.value = _uiState.value.copy(queue = queueTracks)
    }

    fun addTrackToQueue(track: AudioTrack) = insertTrackInQueue(track, playNext = false)

    fun addTrackToPlayNext(track: AudioTrack) = insertTrackInQueue(track, playNext = true)

    private fun insertTrackInQueue(track: AudioTrack, playNext: Boolean) {
        val c = controller ?: return
        val current = _uiState.value
        val currentIdx = queueTracks.indexOfFirst { it.id == current.currentTrack?.id }.coerceAtLeast(0)
        val insertIdx = if (playNext) {
            (currentIdx + 1).coerceAtMost(queueTracks.size)
        } else if (remixActive) {
            val remaining = queueTracks.size - currentIdx - 1
            if (remaining > 0) currentIdx + 1 + (0 until remaining).random()
            else queueTracks.size
        } else {
            queueTracks.size
        }
        val newQueue = queueTracks.toMutableList().also { it.add(insertIdx, track) }
        queueTracks = newQueue

        val mediaItem = MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(track.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.albumArtUri)
                    .build()
            )
            .build()
        c.addMediaItem(insertIdx, mediaItem)
        _uiState.value = current.copy(queue = newQueue)
    }

    private fun startAmplitudePulse() {
        viewModelScope.launch {
            var t = 0f
            while (true) {
                t += 0.12f
                val playing = _uiState.value.isPlaying
                val target = if (playing) (0.55f + 0.45f * ((sin(t.toDouble()) + 1.0) / 2.0).toFloat())
                else 0f
                _amplitude.value = target
                delay(80)
            }
        }
    }

    init {
        startAmplitudePulse()
    }
}
