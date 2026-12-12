// SPDX-License-Identifier: GPL-3.0-only
// LineageOS Twelve 1:1 + M3 padding/radius + bottom sheet menu
// Behaviour mirrors the MIUIX PlaylistDetailView: visible Play / Remix / Add tracks buttons,
// sort chips (custom, alphabetical, artist, time added), drag-to-reorder for custom order,
// shuffled order and no add button when opened from Home, and 220dp bottom space for the mini player.
package dev.shephard.player.ui.screens.m3

import dev.shephard.player.ui.components.m3.m3CardPress

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.shephard.player.data.AudioTrack
import dev.shephard.player.player.LibraryViewModel
import dev.shephard.player.player.PreferencesManager
import dev.shephard.player.ui.components.PlaylistCoverArt
import dev.shephard.player.ui.components.m3.rememberExpressiveTopBarState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import dev.shephard.player.ui.components.m3.M3SmallTopBar
import dev.shephard.player.ui.components.m3.m3ItemCardColors
import dev.shephard.player.ui.components.m3.M3LibraryPill
import dev.shephard.player.ui.components.m3.m3TopBarColors
import dev.shephard.player.ui.components.M3BottomSheetWrapper
import dev.shephard.player.ui.i18n.LocalStrings
import dev.shephard.player.ui.navigation.coverTransitionTarget
import dev.shephard.player.ui.navigation.coverTransitionReturnTarget
import dev.shephard.player.ui.navigation.playlistCoverTransitionKey
import dev.shephard.player.ui.i18n.Strings
import dev.shephard.player.ui.screens.LocalPlaylist
import dev.shephard.player.ui.screens.encodePlaylists
import dev.shephard.player.ui.screens.ensureLikedSongsPlaylist
import dev.shephard.player.ui.screens.parsePlaylists
import dev.shephard.player.ui.screens.resolvePlaylistTracks
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun M3PlaylistDetail(
    playlist: LocalPlaylist,
    allTracks: List<AudioTrack>,
    plTracks: List<AudioTrack>,
    strings: Strings,
    onBack: () -> Unit,
    onTrackClick: (List<AudioTrack>, Int) -> Unit,
    onPlayAll: () -> Unit,
    onPlayRemix: () -> Unit,
    onRemoveTrack: (Long) -> Unit,
    onTrackOptions: (AudioTrack) -> Unit,
    onReorder: (List<AudioTrack>) -> Unit = {},
    onChangeSort: (String) -> Unit = {},
    isHomeSimplified: Boolean = false,
    isAlbum: Boolean = false,
    isLoading: Boolean = false,
    coverTransitionKey: String? = null,
) {
    val context = LocalContext.current
    val prefs = remember { PreferencesManager(context) }
    val scope = rememberCoroutineScope()

    // Same rules as the MIUIX detail: system (liked songs) and Home playlists are read-only.
    val canEdit = !playlist.isSystem && !isHomeSimplified && !isAlbum
    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()
    val detailCoverCornerRadius = if (isAlbum) 24.dp else 8.dp

    var showAddTracks by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf(playlist.name) }
    var deleteConfirm by remember { mutableStateOf(false) }

    fun updateRaw(transform: (MutableList<LocalPlaylist>) -> Unit) {
        scope.launch {
            val currentJson = prefs.playlistsJson.first()
            val all = parsePlaylists(currentJson).toMutableList()
            transform(all)
            prefs.setPlaylistsJson(encodePlaylists(all))
        }
    }

    var pendingCoverCrop by remember { mutableStateOf<Uri?>(null) }
    val coverCropLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val output = pendingCoverCrop
        if (result.resultCode == android.app.Activity.RESULT_OK && output != null) {
            updateRaw { all ->
                val idx = all.indexOfFirst { it.name == playlist.name && it.createdAt == playlist.createdAt }
                if (idx >= 0) all[idx] = all[idx].copy(coverUri = output.toString())
            }
        }
        pendingCoverCrop = null
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) { }
            if (dev.shephard.player.player.ImagePersistence.isAnimatedCover(context, uri)) {
                scope.launch {
                    val persisted = dev.shephard.player.player.ImagePersistence.persistCover(context, uri)
                    if (persisted != null) {
                        updateRaw { all ->
                            val idx = all.indexOfFirst { it.name == playlist.name && it.createdAt == playlist.createdAt }
                            if (idx >= 0) all[idx] = all[idx].copy(coverUri = persisted.toString())
                        }
                    }
                }
            } else {
                val dir = java.io.File(context.filesDir, "persisted_covers").apply { mkdirs() }
                val file = java.io.File(dir, "playlist_cover_${System.currentTimeMillis()}.jpg")
                val outputUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                pendingCoverCrop = outputUri
                val cropIntent = Intent("com.android.camera.action.CROP").apply {
                    setDataAndType(uri, "image/*")
                    putExtra("crop", "true")
                    putExtra("scale", true)
                    putExtra("outputX", 512)
                    putExtra("outputY", 512)
                    putExtra("aspectX", 1)
                    putExtra("aspectY", 1)
                    putExtra(android.provider.MediaStore.EXTRA_OUTPUT, outputUri)
                    putExtra("outputFormat", android.graphics.Bitmap.CompressFormat.JPEG.toString())
                    putExtra("return-data", false)
                    putExtra("noFaceDetection", true)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    clipData = android.content.ClipData.newUri(context.contentResolver, "playlist_cover", uri)
                }
                val resolved = context.packageManager.queryIntentActivities(cropIntent, 0)
                for (info in resolved) {
                    val pkg = info.activityInfo?.packageName ?: continue
                    try {
                        context.grantUriPermission(pkg, outputUri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    } catch (_: SecurityException) { }
                }
                if (resolved.isNotEmpty()) {
                    coverCropLauncher.launch(cropIntent)
                } else {
                    scope.launch {
                        val persisted = dev.shephard.player.player.ImagePersistence.persistCover(context, uri)
                        if (persisted != null) {
                            updateRaw { all ->
                                val idx = all.indexOfFirst { it.name == playlist.name && it.createdAt == playlist.createdAt }
                                if (idx >= 0) all[idx] = all[idx].copy(coverUri = persisted.toString())
                            }
                        }
                    }
                }
            }
        }
    }

    // Home shows the tracks in a random order (as on MIUIX); the list itself is never reordered there.
    val shuffledTracks = remember(plTracks) { plTracks.shuffled() }
    val displayTracks = if (isHomeSimplified) shuffledTracks else plTracks

    // Drag-to-reorder state, kept in sync with the playlist order (same approach as the MIUIX detail).
    val reorderItems = remember { mutableStateListOf<AudioTrack>() }
    var dragInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var isReordering by remember { mutableStateOf(false) }
    var pendingCommittedOrder by remember { mutableStateOf<List<Long>?>(null) }

    LaunchedEffect(displayTracks, isReordering) {
        if (isReordering) return@LaunchedEffect
        val pending = pendingCommittedOrder
        if (pending != null) {
            if (displayTracks.map { it.id } == pending) pendingCommittedOrder = null
            return@LaunchedEffect
        }
        if (reorderItems.map { it.id } != displayTracks.map { it.id }) {
            reorderItems.clear()
            reorderItems.addAll(displayTracks)
        }
    }

    val listState = rememberLazyListState()
    // The header (cover, title, buttons, sort chips) is the only item before the tracks.
    val reorderHeaderItemCount = if (isLandscape) 0 else 1
    val reorderableState = rememberReorderableLazyListState(lazyListState = listState) { from, to ->
        val fromIdx = from.index - reorderHeaderItemCount
        val toIdx = to.index - reorderHeaderItemCount
        if (fromIdx in reorderItems.indices && toIdx in reorderItems.indices) {
            val currentDragInfo = dragInfo
            dragInfo = if (currentDragInfo == null) fromIdx to toIdx else currentDragInfo.first to toIdx
            reorderItems.add(toIdx, reorderItems.removeAt(fromIdx))
        }
    }
    LaunchedEffect(reorderableState.isAnyItemDragging) {
        isReordering = reorderableState.isAnyItemDragging
        if (reorderableState.isAnyItemDragging) pendingCommittedOrder = null
        if (!reorderableState.isAnyItemDragging) {
            dragInfo?.let { (from, to) ->
                dragInfo = null
                if (from != to && reorderItems.map { it.id } != displayTracks.map { it.id }) {
                    pendingCommittedOrder = reorderItems.map { it.id }
                    onReorder(reorderItems.toList())
                }
            }
        }
    }
    val customOrder = canEdit && playlist.sortMode == "custom"

    if (showAddTracks) {
        var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
        val existingIds = playlist.trackIds
        val candidates = allTracks.filter { it.id !in existingIds }
        AlertDialog(
            onDismissRequest = { showAddTracks = false },
            title = { Text(strings.addTracks) },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth().height(400.dp)) {
                    items(candidates, key = { it.id }) { track ->
                        val checked = track.id in selected
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = m3ItemCardColors(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .m3CardPress(
                                        shape = RoundedCornerShape(16.dp),
                                        onClick = { selected = if (checked) selected - track.id else selected + track.id },
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (track.albumArtUri != null) {
                                        AsyncImage(
                                            model = dev.shephard.player.ui.components.rememberStaticArtwork(track.albumArtUri),
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    } else {
                                        Icon(Icons.Filled.MusicNote, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on -> selected = if (on) selected + track.id else selected - track.id },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showAddTracks = false
                    if (selected.isNotEmpty()) {
                        updateRaw { all ->
                            val idx = all.indexOfFirst { it.name == playlist.name && it.createdAt == playlist.createdAt }
                            if (idx >= 0) all[idx] = all[idx].copy(trackIds = (all[idx].trackIds + selected).distinct())
                        }
                    }
                }) { Text(strings.done) }
            },
            dismissButton = { TextButton(onClick = { showAddTracks = false }) { Text(strings.cancel) } },
        )
    }

    if (renameDialog) dev.shephard.player.ui.screens.PlaylistDetailEditor(false, playlist, plTracks,
        onDismiss = { renameDialog = false },
        onSave = { newName ->
            renameDialog = false
            if (newName.isNotBlank() && newName != playlist.name) updateRaw { all ->
                val idx = all.indexOfFirst { it.name == playlist.name && it.createdAt == playlist.createdAt }
                if (idx >= 0) all[idx] = all[idx].copy(name = newName)
            }
        },
        onPickCover = { coverPicker.launch(arrayOf("image/*", "video/mp4")) },
        onRemoveCover = { updateRaw { all ->
            val idx = all.indexOfFirst { it.name == playlist.name && it.createdAt == playlist.createdAt }
            if (idx >= 0) all[idx] = all[idx].copy(coverUri = null)
        } })

    if (deleteConfirm) {
        AlertDialog(
            onDismissRequest = { deleteConfirm = false },
            title = { Text(strings.delete) },
            text = { Text(strings.removePlaylistConfirm, color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = {
                    deleteConfirm = false
                    scope.launch {
                        val all = parsePlaylists(prefs.playlistsJson.first()).toMutableList()
                        all.removeAll { it.name == playlist.name && it.createdAt == playlist.createdAt }
                        prefs.setPlaylistsJson(encodePlaylists(all))
                        onBack()
                    }
                }) { Text(strings.delete) }
            },
            dismissButton = { TextButton(onClick = { deleteConfirm = false }) { Text(strings.cancel) } },
        )
    }

    // Top-level submenu (like the settings submenus): the pager, dock and mini player stay
    // underneath by z-order, so no detail mini player is needed here.
    Box(modifier = Modifier.fillMaxSize()) {
    val m3TopBarState = rememberExpressiveTopBarState()
    val detailTitle = if (isAlbum) playlist.name else if (playlist.isSystem) strings.likedSongs else playlist.name
    var detailCoverBounds by remember { mutableStateOf<Rect?>(null) }
    var topBarBottom by remember { mutableStateOf(0f) }
    val collapsedCoverFraction = detailCoverBounds?.let { bounds ->
        ((topBarBottom - bounds.top) / bounds.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
    } ?: 0f
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(m3TopBarState.connection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            M3SmallTopBar(
                state = m3TopBarState,
                modifier = Modifier.onGloballyPositioned { topBarBottom = it.boundsInRoot().bottom },
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (collapsedCoverFraction > 0f) {
                            val thumbSize = 36.dp * collapsedCoverFraction
                            Box(
                                Modifier.size(thumbSize)
                                    .graphicsLayer { alpha = collapsedCoverFraction }
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .then(
                                        if (collapsedCoverFraction >= 0.8f) {
                                            Modifier.coverTransitionReturnTarget(coverTransitionKey, cornerRadius = 8.dp)
                                        } else Modifier
                                    ),
                            ) {
                                PlaylistCoverArt(
                                    coverUri = playlist.coverUri,
                                    tracks = plTracks,
                                    modifier = Modifier.fillMaxSize(),
                                    placeholderColor = MaterialTheme.colorScheme.secondaryContainer,
                                    placeholderIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fallback = {
                                        Icon(Icons.Filled.QueueMusic, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                    },
                                )
                            }
                            Spacer(Modifier.width(8.dp * collapsedCoverFraction))
                        }
                        Text(
                            text = detailTitle,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backContentDescription)
                    }
                },
                actions = {
                    dev.shephard.player.ui.screens.LibraryPopupButton(false, Icons.Filled.MoreVert, strings.libraryOptions,
                        MaterialTheme.colorScheme.onSurface,
                        listOf(Triple(strings.play, false, onPlayAll), Triple(strings.remix, false, onPlayRemix)) +
                            if (canEdit) listOf(
                                Triple(strings.editPlaylist, false, { renameText = playlist.name; renameDialog = true }),
                                Triple(strings.addTracks, false, { showAddTracks = true }),
                                Triple(strings.delete, false, { deleteConfirm = true })
                            ) else emptyList())
                },
                colors = m3TopBarColors(),
            )
        },
    ) { padding ->
        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding() + 8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                M3PlaylistLandscapeHeader(
                    playlist = playlist,
                    tracks = displayTracks,
                    strings = strings,
                    canEdit = canEdit,
                    isAlbum = isAlbum,
                    coverTransitionKey = coverTransitionKey,
                    onCoverBoundsChanged = { detailCoverBounds = it },
                    onPlayAll = onPlayAll,
                    onPlayRemix = onPlayRemix,
                    onAddTracks = { showAddTracks = true },
                    sortMode = playlist.sortMode,
                    onChangeSort = onChangeSort,
                    modifier = Modifier.weight(0.42f).fillMaxHeight(),
                )
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(0.58f).fillMaxHeight(),
                    contentPadding = PaddingValues(start = 8.dp, end = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (displayTracks.isEmpty()) {
                        item(key = if (isLoading) "loading" else "empty") {
                            if (isLoading) {
                                Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                                    dev.shephard.player.ui.components.RefreshLoadingIndicator(
                                        useMiuix = false,
                                        modifier = Modifier.size(96.dp),
                                    )
                                }
                            } else {
                                Text(
                                    text = if (playlist.isSystem) "No liked songs yet" else "No tracks yet. Tap \"${strings.addTracks}\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 16.dp),
                                )
                            }
                        }
                    } else if (customOrder) {
                        itemsIndexed(reorderItems, key = { _, track -> track.id }) { index, track ->
                            ReorderableItem(state = reorderableState, key = track.id) { isDragging ->
                                Box(modifier = Modifier.animateItem()) {
                                    M3PlaylistTrackRow(
                                        track = track,
                                        isDragged = isDragging,
                                        onClick = { onTrackClick(reorderItems.toList(), index) },
                                        onMore = { onTrackOptions(track) },
                                        dragHandleModifier = Modifier.draggableHandle(),
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(displayTracks, key = { _, track -> track.id }) { index, track ->
                            Box(modifier = Modifier.animateItem(
                                fadeInSpec = androidx.compose.animation.core.tween(250),
                                fadeOutSpec = androidx.compose.animation.core.tween(200),
                                placementSpec = androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 380f),
                            )) {
                                M3PlaylistTrackRow(
                                    track = track,
                                    onClick = { onTrackClick(displayTracks, index) },
                                    onMore = { onTrackOptions(track) },
                                )
                            }
                        }
                    }
                }
            }
        } else {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = 110.dp,
            ),
        ) {
            item(key = "header") {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(detailCoverCornerRadius))
                            .onGloballyPositioned { detailCoverBounds = it.boundsInRoot() }
                            .coverTransitionTarget(coverTransitionKey, cornerRadius = detailCoverCornerRadius),
                    ) {
                        PlaylistCoverArt(
                            coverUri = playlist.coverUri,
                            tracks = plTracks,
                            animateVideo = true,
                            placeholderColor = MaterialTheme.colorScheme.secondaryContainer,
                            placeholderIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            fallback = {
                                Icon(Icons.Filled.QueueMusic, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(64.dp))
                            }
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    if (isAlbum) {
                        Text(playlist.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        plTracks.firstOrNull()?.artist?.let { artist ->
                            Text(artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        text = "${plTracks.size} ${strings.trackCount}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        M3LibraryPill(
                            label = strings.play,
                            selected = true,
                            onClick = onPlayAll,
                            modifier = Modifier.weight(1f),
                            leadingIcon = Icons.Filled.PlayArrow,
                            enabled = displayTracks.isNotEmpty(),
                        )
                        M3LibraryPill(
                            label = strings.remix,
                            selected = false,
                            onClick = onPlayRemix,
                            modifier = Modifier.weight(1f),
                            leadingIcon = Icons.Filled.Shuffle,
                            enabled = displayTracks.isNotEmpty(),
                        )
                    }

                    if (canEdit) {
                        M3LibraryPill(
                            label = strings.addTracks,
                            selected = false,
                            onClick = { showAddTracks = true },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = Icons.Filled.Add,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf(
                                "custom" to strings.customOrder,
                                "alphabetical" to strings.alphabetical,
                                "artist" to strings.sortByArtist,
                                "timeAdded" to strings.timeAdded,
                            ).forEach { (mode, label) ->
                                M3LibraryPill(
                                    label = label,
                                    selected = playlist.sortMode == mode,
                                    onClick = { onChangeSort(mode) },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            if (displayTracks.isEmpty()) {
                item(key = if (isLoading) "loading" else "empty") {
                    if (isLoading) {
                        Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                            dev.shephard.player.ui.components.RefreshLoadingIndicator(
                                useMiuix = false,
                                modifier = Modifier.size(96.dp),
                            )
                        }
                    } else {
                        Text(
                            text = if (playlist.isSystem) "No liked songs yet" else "No tracks yet. Tap \"${strings.addTracks}\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                        )
                    }
                }
            } else if (customOrder) {
                itemsIndexed(reorderItems, key = { _, t -> t.id }) { i, t ->
                    ReorderableItem(state = reorderableState, key = t.id) { isDragging ->
                        Box(modifier = Modifier.animateItem()) {
                            M3PlaylistTrackRow(
                                track = t,
                                isDragged = isDragging,
                                onClick = { onTrackClick(reorderItems.toList(), i) },
                                onMore = { onTrackOptions(t) },
                                dragHandleModifier = Modifier.draggableHandle(),
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(displayTracks, key = { _, t -> t.id }) { i, t ->
                    Box(
                        modifier = Modifier.animateItem(
                            fadeInSpec = androidx.compose.animation.core.tween(250),
                            fadeOutSpec = androidx.compose.animation.core.tween(200),
                            placementSpec = androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 380f)
                        )
                    ) {
                        M3PlaylistTrackRow(
                            track = t,
                            onClick = { onTrackClick(displayTracks, i) },
                            onMore = { onTrackOptions(t) },
                        )
                    }
                }
            }
        }
        }
    }
    }


}

@Composable
private fun M3PlaylistLandscapeHeader(
    playlist: LocalPlaylist,
    tracks: List<AudioTrack>,
    strings: Strings,
    canEdit: Boolean,
    isAlbum: Boolean,
    coverTransitionKey: String? = null,
    onCoverBoundsChanged: (Rect) -> Unit = {},
    onPlayAll: () -> Unit,
    onPlayRemix: () -> Unit,
    onAddTracks: () -> Unit,
    sortMode: String,
    onChangeSort: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val detailCoverCornerRadius = if (isAlbum) 24.dp else 8.dp
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .padding(bottom = 100.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(0.78f).aspectRatio(1f)
                .clip(RoundedCornerShape(detailCoverCornerRadius))
                .onGloballyPositioned { onCoverBoundsChanged(it.boundsInRoot()) }
                .coverTransitionTarget(coverTransitionKey, cornerRadius = detailCoverCornerRadius),
        ) {
            PlaylistCoverArt(
                coverUri = playlist.coverUri,
                tracks = tracks,
                animateVideo = true,
                placeholderColor = MaterialTheme.colorScheme.secondaryContainer,
                placeholderIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                fallback = {
                    Icon(Icons.Filled.QueueMusic, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(56.dp))
                },
            )
        }
        Text(playlist.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (isAlbum) {
            tracks.firstOrNull()?.artist?.let { artist ->
                Text(artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("${tracks.size} ${strings.trackCount}", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            M3LibraryPill(
                label = strings.play,
                selected = true,
                onClick = onPlayAll,
                modifier = Modifier.weight(1f),
                leadingIcon = Icons.Filled.PlayArrow,
                enabled = tracks.isNotEmpty(),
            )
            M3LibraryPill(
                label = strings.remix,
                selected = false,
                onClick = onPlayRemix,
                modifier = Modifier.weight(1f),
                leadingIcon = Icons.Filled.Shuffle,
                enabled = tracks.isNotEmpty(),
            )
        }
        if (canEdit) {
            M3LibraryPill(
                label = strings.addTracks,
                selected = false,
                onClick = onAddTracks,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = Icons.Filled.Add,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "custom" to strings.customOrder,
                    "alphabetical" to strings.alphabetical,
                    "artist" to strings.sortByArtist,
                    "timeAdded" to strings.timeAdded,
                ).forEach { (mode, label) ->
                    M3LibraryPill(
                        label = label,
                        selected = sortMode == mode,
                        onClick = { onChangeSort(mode) },
                    )
                }
            }
        }
    }
}

/**
 * One track in a playlist. A non-null [dragHandleModifier] shows the drag handle used for custom order.
 */
@Composable
private fun M3PlaylistTrackRow(
    track: AudioTrack,
    onClick: () -> Unit,
    onMore: () -> Unit,
    isDragged: Boolean = false,
    dragHandleModifier: Modifier? = null,
) {
    val elevation by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (isDragged) 6.dp else 0.dp,
        label = "m3TrackElevation"
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .shadow(elevation, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = m3ItemCardColors()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .m3CardPress(
                    shape = RoundedCornerShape(20.dp),
                    onLongClick = onMore,
                    onClick = onClick,
                )
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                if (track.albumArtUri != null) {
                    AsyncImage(
                        model = dev.shephard.player.ui.components.rememberStaticArtwork(track.albumArtUri),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(Icons.Filled.MusicNote, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (dragHandleModifier != null) {
                Icon(
                    imageVector = Icons.Filled.DragHandle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(28.dp)
                        .then(dragHandleModifier)
                )
            }
        }
    }
}

/**
 * Playlist detail as a top-level submenu, exactly like the settings submenus: it is pushed as
 * [dev.shephard.player.ui.navigation.PlaylistDetailRoute] in NavGraph, so the pager, dock and
 * mini player stay underneath by z-order. Self-contained (loads its own playlists/tracks) like
 * the Miuix detail screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreenM3(
    index: Int,
    onBack: () -> Unit,
    coverTransitionKey: String = playlistCoverTransitionKey(index),
    onTrackClick: (List<AudioTrack>, Int, String?) -> Unit = { _, _, _ -> },
    onPlaylistRemixClick: (List<AudioTrack>, String?) -> Unit = { _, _ -> },
    libraryViewModel: LibraryViewModel = viewModel(),
    playerViewModel: dev.shephard.player.player.PlayerViewModel = viewModel(),
) {
    val context = LocalContext.current
    val prefs = remember { PreferencesManager(context) }
    val scope = rememberCoroutineScope()
    val strings = LocalStrings.current

    val tracks by libraryViewModel.tracks.collectAsState()
    LaunchedEffect(Unit) {
        if (tracks.isEmpty()) libraryViewModel.loadTracks()
    }
    val json by prefs.playlistsJson.collectAsState(initial = null as String?)
    val likedSongIdsJson by prefs.likedSongIds.collectAsState(initial = "[]")
    val likedIds = remember(likedSongIdsJson) {
        try {
            JSONArray(likedSongIdsJson).let { arr -> (0 until arr.length()).map { arr.getLong(it) } }
        } catch (_: Exception) { emptyList() }
    }
    val loadedJson = json ?: return
    val rawPlaylists = remember(loadedJson) { parsePlaylists(loadedJson) }
    val playlists = remember(rawPlaylists, strings) { ensureLikedSongsPlaylist(rawPlaylists, strings) }

    fun writePlaylists(all: List<LocalPlaylist>) {
        scope.launch { prefs.setPlaylistsJson(encodePlaylists(all)) }
    }

    var trackOptions by remember { mutableStateOf<AudioTrack?>(null) }
    var trackToEditInPlaylist by remember { mutableStateOf<AudioTrack?>(null) }
    val pl = playlists.getOrNull(index)
    if (pl == null) {
        // Playlist was deleted while the detail was open; close it like other submenus do.
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val plTracks = remember(pl, tracks, likedIds) { resolvePlaylistTracks(pl, tracks, likedIds) }
    fun sameRawPlaylist(p: LocalPlaylist) = p.name == pl.name && p.createdAt == pl.createdAt

    M3PlaylistDetail(
        playlist = pl,
        coverTransitionKey = coverTransitionKey,
        allTracks = tracks,
        plTracks = plTracks,
        strings = strings,
        onBack = onBack,
        onTrackClick = { list, i -> onTrackClick(list, i, if (pl.isSystem) strings.likedSongs else pl.name) },
        onPlayAll = { if (plTracks.isNotEmpty()) onTrackClick(plTracks, 0, if (pl.isSystem) strings.likedSongs else pl.name) },
        onPlayRemix = {
            if (plTracks.isNotEmpty()) {
                if (pl.isSystem) onPlaylistRemixClick(plTracks.shuffled(), strings.likedSongs)
                else onPlaylistRemixClick(plTracks.shuffled(), pl.name)
            }
        },
        onRemoveTrack = { trackId ->
            val newTrackIds = pl.trackIds - trackId
            val all = rawPlaylists.toMutableList()
            val rawIdx = all.indexOfFirst { it.name == pl.name && it.createdAt == pl.createdAt }
            if (rawIdx >= 0) {
                all[rawIdx] = all[rawIdx].copy(trackIds = newTrackIds)
                writePlaylists(all)
            }
        },
        onTrackOptions = { trackOptions = it },
        onReorder = { newOrder ->
            writePlaylists(rawPlaylists.map { p ->
                if (sameRawPlaylist(p)) p.copy(trackIds = newOrder.map { it.id }, sortMode = "custom") else p
            })
        },
        onChangeSort = { mode ->
            writePlaylists(rawPlaylists.map { p -> if (sameRawPlaylist(p)) p.copy(sortMode = mode) else p })
        },
    )
    trackOptions?.let { track ->
        dev.shephard.player.ui.screens.SongOptionsSheet(track, false, playerViewModel,
            onDismiss = { trackOptions = null }, onEdit = { trackOptions = null; trackToEditInPlaylist = track }, onDelete = null,
            onRemoveFromPlaylist = {
                trackOptions = null
                scope.launch {
                    if (pl.isSystem) prefs.updateLikedTrackId(track.id, "remove")
                    else prefs.updatePlaylistsJson { json ->
                        dev.shephard.player.ui.screens.updatePlaylistMembership(json, pl.name, pl.createdAt, listOf(track.id), "remove")
                    }
                }
            })
    }
    trackToEditInPlaylist?.let { track ->
        M3EditTrackDialogLineage(track, libraryViewModel, playerViewModel) { trackToEditInPlaylist = null }
    }

}
