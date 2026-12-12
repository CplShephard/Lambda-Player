// SPDX-License-Identifier: GPL-3.0-only
// LineageOS Twelve 1:1 - Subpages with M3 padding/radius + solid background
package dev.shephard.player.ui.screens.m3

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import dev.shephard.player.ui.components.comradeEasterEggTrigger
import dev.shephard.player.ui.components.m3.rememberExpressiveTopBarState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import dev.shephard.player.ui.components.m3.M3SmallTopBar
import dev.shephard.player.ui.components.m3.DropDownMenuWidget
import dev.shephard.player.player.LyricsAutoSearchMode
import dev.shephard.player.player.VolumeNormalization
import dev.shephard.player.ui.screens.lyricsAutoSearchLabel
import dev.shephard.player.ui.screens.volumeNormalizationLabel
import dev.shephard.player.ui.components.m3.m3TopBarColors
import dev.shephard.player.ui.components.m3.M3LibraryPill
import dev.shephard.player.ui.components.m3.m3ItemCardColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.twotone.LinearScale
import androidx.compose.material.icons.twotone.SpeakerGroup
import androidx.compose.material.icons.twotone.SwapHoriz
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.shephard.player.R
import dev.shephard.player.data.ListenStatsCalculator
import dev.shephard.player.data.StatsPeriod
import dev.shephard.player.player.LibraryViewModel
import dev.shephard.player.player.PlayerViewModel
import dev.shephard.player.player.PreferencesManager
import dev.shephard.player.ui.components.m3.LineageListItem
import dev.shephard.player.ui.components.m3.LineageListItemWithThumbnail
import dev.shephard.player.ui.components.m3.LineageSectionHeader
import dev.shephard.player.ui.components.m3.SegmentedColumn
import dev.shephard.player.ui.components.m3.SwitchWidget
import dev.shephard.player.ui.screens.AppLicenses
import dev.shephard.player.ui.i18n.LocalStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.android.appiconloader.AppIconLoader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreenM3(
    playerViewModel: PlayerViewModel = viewModel(),
    onOpenThemeSettings: () -> Unit = {},
    onOpenPlayerSettings: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenStats: () -> Unit = {},
    hasMiniPlayer: Boolean = false,
) {
    val context = LocalContext.current
    val prefs = remember { PreferencesManager(context) }
    val strings = LocalStrings.current
    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()
    val listBottomPadding = dev.shephard.player.ui.components.bottomOverlayContentPadding(
        fallback = when {
            hasMiniPlayer && isLandscape -> 136.dp
            hasMiniPlayer -> 144.dp
            isLandscape -> 84.dp
            else -> 96.dp
        },
    )
    val totalMs by playerViewModel.totalListeningMsLive.collectAsState()

    val m3TopBarState = rememberExpressiveTopBarState()
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(m3TopBarState.connection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            M3SmallTopBar(
                state = m3TopBarState,
                title = { Text(strings.settings) },
                colors = m3TopBarColors(),
            )
        },
    ) { padding ->
        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxSize().padding(
                    top = padding.calculateTopPadding() + 4.dp,
                    start = 12.dp,
                    end = 12.dp,
                    bottom = padding.calculateBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = listBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LineageSectionHeader(title = strings.settings)
                    SettingsNavigationCardM3(strings.themeSettings, strings.themeSettingsSummary, Icons.Filled.ColorLens, onOpenThemeSettings, horizontalPadding = 0.dp, verticalPadding = 0.dp)
                    SettingsNavigationCardM3(strings.playbackSettings, strings.playbackSettingsSummary, Icons.Filled.Headphones, onOpenPlayerSettings, horizontalPadding = 0.dp, verticalPadding = 0.dp)
                }
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = listBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LineageSectionHeader(title = strings.aboutSectionTitle)
                    SettingsNavigationCardM3(strings.aboutLambdaPlayerTitle, strings.aboutLambdaPlayerSummary, Icons.Filled.Info, onOpenAbout, horizontalPadding = 0.dp, verticalPadding = 0.dp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + listBottomPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { LineageSectionHeader(title = strings.settings) }
                item { SettingsNavigationCardM3(strings.themeSettings, strings.themeSettingsSummary, Icons.Filled.ColorLens, onOpenThemeSettings) }
                item { SettingsNavigationCardM3(strings.playbackSettings, strings.playbackSettingsSummary, Icons.Filled.Headphones, onOpenPlayerSettings) }
                item { SettingsNavigationCardM3(strings.aboutLambdaPlayerTitle, strings.aboutLambdaPlayerSummary, Icons.Filled.Info, onOpenAbout) }
            }
        }
    }
}

@Composable
private fun SettingsNavigationCardM3(
    title: String,
    summary: String,
    icon: ImageVector,
    onClick: () -> Unit,
    horizontalPadding: Dp = 12.dp,
    verticalPadding: Dp = 0.dp,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = verticalPadding),
        shape = RoundedCornerShape(20.dp),
        colors = m3ItemCardColors(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSettingsScreenM3(
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel = viewModel(),
    libraryViewModel: LibraryViewModel = viewModel(),
    hasMiniPlayer: Boolean = false,
) {
    val context = LocalContext.current
    val prefs = remember { PreferencesManager(context) }
    val scope = rememberCoroutineScope()
    val strings = LocalStrings.current
    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()
    val bottomContentPadding = dev.shephard.player.ui.components.bottomOverlayContentPadding(
        fallback = when {
            hasMiniPlayer && isLandscape -> 136.dp
            hasMiniPlayer -> 144.dp
            isLandscape -> 84.dp
            else -> 96.dp
        },
    )
    val libraryTracks by libraryViewModel.tracks.collectAsState()
    val libraryHasScanned by libraryViewModel.hasScanned.collectAsState()
    var showCleanupDialog by remember { mutableStateOf(false) }
    var cleanupProgress by remember { mutableIntStateOf(0) }
    var cleanupRunning by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { libraryViewModel.ensureTracksLoaded() }
    val crossfade by prefs.crossfadeEnabled.collectAsState(initial = false)
    val gapless by prefs.gaplessEnabled.collectAsState(initial = true)
    val playWith by prefs.playWithOthers.collectAsState(initial = false)
    val lyricsAutoSearch by prefs.lyricsAutoSearchMode.collectAsState(initial = LyricsAutoSearchMode.OFF)
    val volumeNormalization by prefs.volumeNormalization.collectAsState(initial = VolumeNormalization.NONE)
    val carouselStyle by prefs.carouselStyle.collectAsState(initial = dev.shephard.player.player.CarouselStyle.NO_PEEK)

            val m3TopBarState = rememberExpressiveTopBarState()
            Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(m3TopBarState.connection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            M3SmallTopBar(
                state = m3TopBarState,
                title = { Text(strings.playbackSettings) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backContentDescription) }
                },
                colors = m3TopBarColors(),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + bottomContentPadding)
        ) {
            item {
                SegmentedColumn(title = strings.playbackSettings, columns = if (isLandscape) 2 else 1) {
                    item {
                        SwitchWidget(
                            icon = Icons.TwoTone.SwapHoriz,
                            title = strings.crossfade,
                            checked = crossfade,
                            onCheckedChange = { scope.launch { prefs.setCrossfadeEnabled(it) } }
                        )
                    }
                    item {
                        SwitchWidget(
                            icon = Icons.TwoTone.LinearScale,
                            title = strings.gapless,
                            checked = gapless,
                            onCheckedChange = { scope.launch { prefs.setGaplessEnabled(it) } }
                        )
                    }
                    item {
                        val modes = dev.shephard.player.player.CarouselStyle.visibleOptions
                        DropDownMenuWidget(
                            icon = Icons.Filled.MusicNote, title = strings.carouselTitle, description = strings.carouselDescription,
                            choice = modes.indexOf(carouselStyle).coerceAtLeast(0),
                            data = listOf(strings.carouselNoPeek, strings.carouselOnePeek),
                            onChoiceChange = { idx -> modes.getOrNull(idx)?.let { style -> scope.launch { prefs.setCarouselStyle(style) } } }
                        )
                    }
                    item {
                        val lyricsModes = LyricsAutoSearchMode.entries
                        DropDownMenuWidget(
                            icon = Icons.Filled.Subtitles,
                            title = strings.lyricsAutoSearchTitle,
                            description = strings.lyricsAutoSearchDescription,
                            choice = lyricsModes.indexOf(lyricsAutoSearch),
                            data = lyricsModes.map { lyricsAutoSearchLabel(it, strings) },
                            onChoiceChange = { idx -> scope.launch { prefs.setLyricsAutoSearchMode(lyricsModes[idx]) } }
                        )
                    }
                    item {
                        val normalizationModes = VolumeNormalization.entries
                        DropDownMenuWidget(
                            icon = Icons.Filled.GraphicEq,
                            title = strings.volumeNormalizationTitle,
                            description = strings.volumeNormalizationDescription,
                            choice = normalizationModes.indexOf(volumeNormalization),
                            data = normalizationModes.map { volumeNormalizationLabel(it, strings) },
                            onChoiceChange = { idx -> scope.launch { prefs.setVolumeNormalization(normalizationModes[idx]) } }
                        )
                    }
                    item {
                        SwitchWidget(
                            icon = Icons.TwoTone.SpeakerGroup,
                            title = strings.playWithOthers,
                            checked = playWith,
                            onCheckedChange = { scope.launch { prefs.setPlayWithOthers(it) } }
                        )
                    }
                }
            }
            item {
                OrphanCleanupCardM3(
                    strings = strings,
                    libraryReady = libraryHasScanned,
                    cleanupRunning = cleanupRunning,
                    onClean = {
                        cleanupProgress = 0
                        showCleanupDialog = true
                        cleanupRunning = true
                        scope.launch {
                            try {
                                val ids = libraryTracks.map { it.id.toString() }.toSet()
                                val stable = libraryTracks.map { dev.shephard.player.data.TrackFingerprint.stableKey(it) }.toSet()
                                val report = playerViewModel.scanAndCleanOrphanedData(ids, stable) { cleanupProgress = it.coerceIn(0, 100) }
                                kotlinx.coroutines.delay(400)
                                val message = if (report.totalRemoved == 0) {
                                    strings.orphanCleanupNoData
                                } else {
                                    strings.orphanCleanupComplete.format(report.totalRemoved)
                                }
                                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                android.widget.Toast.makeText(context, strings.actionFailed, android.widget.Toast.LENGTH_LONG).show()
                            } finally {
                                cleanupRunning = false
                                showCleanupDialog = false
                            }
                        }
                    },
                )
            }
        }
        if (showCleanupDialog) {
            AlertDialog(
                onDismissRequest = { showCleanupDialog = false },
                title = { Text(strings.orphanCleanupScanning.format(cleanupProgress)) },
                text = {
                    LinearProgressIndicator(
                        progress = { cleanupProgress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    TextButton(onClick = { showCleanupDialog = false }) { Text(strings.cancel) }
                },
            )
        }
    }
}

@Composable
private fun OrphanCleanupCardM3(
    strings: dev.shephard.player.ui.i18n.Strings,
    libraryReady: Boolean,
    cleanupRunning: Boolean,
    onClean: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        LineageSectionHeader(title = strings.orphanCleanupSection)
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            shape = RoundedCornerShape(20.dp),
            colors = m3ItemCardColors(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = strings.orphanCleanupTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = strings.orphanCleanupDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onClean,
                    enabled = libraryReady && !cleanupRunning,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(strings.orphanCleanupAction)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutSettingsScreenM3(onBack: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val strings = LocalStrings.current
    val isLandscape = dev.shephard.player.ui.util.isLandscapeWindow()
    var showLicenses by remember { mutableStateOf(false) }
    if (showLicenses) LicensesDialogM3(onDismiss = { showLicenses = false })
    var showComradeEasterEgg by remember { mutableStateOf(false) }
    if (showComradeEasterEgg) {
        dev.shephard.player.ui.components.ComradeEasterEggDialog(useMiuix = false, onDismiss = { showComradeEasterEgg = false })
    }
    val density = LocalDensity.current
    val versionName = remember {
        try { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() } catch (_: Exception) { "" }
    }
    var appIconBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                val sizePx = with(density) { 88.dp.roundToPx() }
                val shrink = context.applicationInfo.loadIcon(context.packageManager) is android.graphics.drawable.AdaptiveIconDrawable
                val loader = AppIconLoader(sizePx, shrink, context)
                appIconBitmap = loader.loadIcon(context.applicationInfo, false)
            } catch (_: Exception) { appIconBitmap = null }
        }
    }

    val m3TopBarState = rememberExpressiveTopBarState()
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(m3TopBarState.connection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            M3SmallTopBar(
                state = m3TopBarState,
                title = { Text(strings.aboutSectionTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backContentDescription)
                    }
                },
                colors = m3TopBarColors(),
            )
        },
    ) { padding ->
        val openGithub: () -> Unit = { uriHandler.openUri("https://github.com/CplShephard") }
        val openSource: () -> Unit = { uriHandler.openUri("https://github.com/CplShephard/Lambda-Player") }
        val openLicenses: () -> Unit = { showLicenses = true }
        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AboutProjectIdentityM3(
                    appIconBitmap = appIconBitmap,
                    appName = strings.appName,
                    versionText = "${strings.version} $versionName",
                    onEasterEgg = { showComradeEasterEgg = true },
                    landscape = true,
                    modifier = Modifier.weight(0.9f).fillMaxHeight(),
                )
                Column(
                    modifier = Modifier.weight(1.1f).fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                ) {
                    AboutLinkCardsM3(
                        strings = strings,
                        onGithub = openGithub,
                        onSource = openSource,
                        onLicenses = openLicenses,
                    )
                }
            }
        } else {
            // Keep the existing portrait stack and scrolling behavior intact.
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(padding).padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AboutProjectIdentityM3(
                    appIconBitmap = appIconBitmap,
                    appName = strings.appName,
                    versionText = "${strings.version} $versionName",
                    onEasterEgg = { showComradeEasterEgg = true },
                    landscape = false,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(28.dp))
                AboutLinkCardsM3(
                    strings = strings,
                    onGithub = openGithub,
                    onSource = openSource,
                    onLicenses = openLicenses,
                )
            }
        }
    }
}

@Composable
private fun AboutProjectIdentityM3(
    appIconBitmap: android.graphics.Bitmap?,
    appName: String,
    versionText: String,
    onEasterEgg: () -> Unit,
    landscape: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (landscape) Arrangement.Center else Arrangement.Top,
    ) {
        if (!landscape) Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier.size(88.dp).clip(RoundedCornerShape(16.dp)).comradeEasterEggTrigger(onEasterEgg),
            contentAlignment = Alignment.Center,
        ) {
            if (appIconBitmap != null) {
                Image(
                    bitmap = appIconBitmap.asImageBitmap(),
                    contentDescription = appName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_preview),
                    contentDescription = appName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            appName,
            style = if (landscape) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            versionText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun AboutLinkCardsM3(
    strings: dev.shephard.player.ui.i18n.Strings,
    onGithub: () -> Unit,
    onSource: () -> Unit,
    onLicenses: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        LineageSectionHeader(title = strings.aboutSectionTitle, modifier = Modifier.fillMaxWidth())
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            shape = RoundedCornerShape(20.dp),
            colors = m3ItemCardColors(),
        ) {
            LineageListItem(
                headline = strings.github,
                supporting = "CplShephard",
                leadingContent = { Icon(Icons.Filled.Code, null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                onClick = onGithub,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            shape = RoundedCornerShape(20.dp),
            colors = m3ItemCardColors(),
        ) {
            LineageListItem(
                headline = strings.sourceCode,
                supporting = "github.com/CplShephard/Lambda-Player",
                leadingContent = { Icon(Icons.Filled.Info, null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                onClick = onSource,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            shape = RoundedCornerShape(20.dp),
            colors = m3ItemCardColors(),
        ) {
            LineageListItem(
                headline = strings.licensesTitle,
                supporting = strings.licensesSummary,
                leadingContent = { Icon(Icons.Filled.Description, null) },
                onClick = onLicenses,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.animation.ExperimentalAnimationApi::class)
@Composable
fun StatsScreenM3(
    playerViewModel: PlayerViewModel = viewModel(),
    libraryViewModel: LibraryViewModel = viewModel(),
    onBack: () -> Unit,
) {
    val strings = LocalStrings.current
    val allEvents by playerViewModel.statsEventsFlow.collectAsState()
    val tracks by libraryViewModel.tracks.collectAsState()
    var selectedPeriod by remember { mutableStateOf(StatsPeriod.Today) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { dev.shephard.player.player.PreferencesManager(context) }
    val topCount by prefs.statsTopCount.collectAsState(initial = 10)
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val snapshot = remember(allEvents, selectedPeriod) {
        val periodEvents = ListenStatsCalculator.filterEventsForPeriod(allEvents, selectedPeriod)
        ListenStatsCalculator.buildSnapshot(periodEvents)
    }

            val m3TopBarState = rememberExpressiveTopBarState()
            Scaffold(
            modifier = Modifier.fillMaxSize().nestedScroll(m3TopBarState.connection),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                M3SmallTopBar(
                    state = m3TopBarState,
                    title = { Text(strings.statsTitle) },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backContentDescription) } },
                    actions = {
                        androidx.compose.foundation.layout.Box {
                            var expanded by remember { androidx.compose.runtime.mutableStateOf(false) }
                            IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Top count") }
                            androidx.compose.material3.DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                listOf(10, 20, 30).forEach { count ->
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text("Top $count") },
                                        onClick = { expanded = false; scope.launch { prefs.setStatsTopCount(count) } },
                                        leadingIcon = if (topCount == count) ({ Icon(Icons.Filled.Check, null) }) else null
                                    )
                                }
                            }
                        }
                    },
                    colors = m3TopBarColors(),
                )
            },
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 72.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "summary") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Sliding animation like Miuix for Today/ThisMonth filters
            androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxWidth()) {
                val periods = listOf(StatsPeriod.Today to strings.statsPeriodToday, StatsPeriod.ThisWeek to strings.statsPeriodThisWeek, StatsPeriod.ThisMonth to strings.statsPeriodThisMonth, StatsPeriod.AllTime to strings.statsPeriodAllTime)
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 16.dp)
                ) {
                    items(periods.size) { idx ->
                        val (period, label) = periods[idx]
                        androidx.compose.foundation.layout.Box(modifier = Modifier.animateItem(
                            fadeInSpec = androidx.compose.animation.core.tween(250),
                            fadeOutSpec = androidx.compose.animation.core.tween(200),
                            placementSpec = androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 380f)
                        )) {
                            M3LibraryPill(
                                label = label,
                                selected = period == selectedPeriod,
                                onClick = { selectedPeriod = period },
                            )
                        }
                    }
                }
            }

            Text(formatListeningTimeM3Lineage(snapshot.summary.totalListenedMs, strings), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Top $topCount", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    }
                }
                if (snapshot.trackEntries.isEmpty()) {
                    item(key = "empty") {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(strings.statsEmptyTitle, style = MaterialTheme.typography.titleMedium)
                    Text(strings.statsEmptySubtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                    }
                } else {
                    item(key = "top_title") {
                        Text(strings.statsTopTracks, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    itemsIndexed(snapshot.trackEntries.take(topCount), key = { _, entry -> entry.trackId to entry.title }) { index, entry ->
                        val track = remember(entry.trackId, tracks) {
                            tracks.firstOrNull { it.id == entry.trackId }
                                ?: tracks.firstOrNull { it.title == entry.title && it.artist == entry.artistName }
                        }
                        val coverUri = track?.albumArtUri ?: entry.albumArtUri
                        val displayTitle = track?.title?.takeIf { it.isNotBlank() } ?: entry.title
                        val displayArtist = track?.artist?.takeIf { it.isNotBlank() } ?: entry.artistName
                        Card(modifier = Modifier.fillMaxWidth().animateItem().padding(vertical = 2.dp),
                            shape = RoundedCornerShape(20.dp), colors = m3ItemCardColors()) {
                            LineageListItemWithThumbnail(headline = "${index + 1}. $displayTitle",
                                supporting = "$displayArtist • ${formatListeningTimeM3Lineage(entry.listenedMs, strings)}",
                                thumbnailModel = coverUri, placeholderIcon = Icons.Filled.MusicNote)
                        }
                    }
                }
            }
        }
}

private fun formatListeningTimeM3Lineage(ms: Long, strings: dev.shephard.player.ui.i18n.Strings): String {
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return buildString {
        if (h > 0) append("${h}h ")
        if (m > 0 || h > 0) append("${m}m ")
        append("${s}s")
    }
}

@Composable
private fun LicensesDialogM3(onDismiss: () -> Unit) {
    val strings = LocalStrings.current
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.licensesTitle) },
        text = {
            LazyColumn {
                items(AppLicenses) { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { uriHandler.openUri(entry.url) }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Text(entry.name, style = MaterialTheme.typography.titleSmall)
                        Text(entry.license, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        Text(entry.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(strings.close) } },
    )
}
