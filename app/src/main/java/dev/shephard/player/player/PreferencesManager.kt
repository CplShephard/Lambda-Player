package dev.shephard.player.player

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.shephard.player.theme.PaletteStyle
import dev.shephard.player.theme.PredictiveBackAnimation
import dev.shephard.player.theme.ThemeColorSpec
import dev.shephard.player.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "lambda_player_prefs")

object PrefsKeys {
    val CROSSFADE_ENABLED = booleanPreferencesKey("crossfade_enabled")
    val GAPLESS_ENABLED = booleanPreferencesKey("gapless_enabled")
    val LYRICS_AUTO_SEARCH_MODE = stringPreferencesKey("lyrics_auto_search_mode")
    val LYRICS_ONLINE_OPENED_TRACK_IDS = stringPreferencesKey("lyrics_online_opened_track_ids")
    val VOLUME_NORMALIZATION = stringPreferencesKey("volume_normalization")
    val PLAY_WITH_OTHERS = booleanPreferencesKey("play_with_others")
    val TOTAL_LISTENING_MS = longPreferencesKey("total_listening_ms")
    val LANGUAGE = stringPreferencesKey("language")
    val ACCENT_COLOR = intPreferencesKey("accent_color")
    val PLAYLISTS_JSON = stringPreferencesKey("playlists_json")
    val CARD_ALPHA = floatPreferencesKey("card_alpha")
    val DARK_MODE = booleanPreferencesKey("dark_mode")
    val THEME_MODE = intPreferencesKey("theme_mode")
    val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
    val PLAYLISTS_LAYOUT = intPreferencesKey("playlists_layout")
    val MUSICS_LAYOUT = intPreferencesKey("musics_layout")
    val ALBUMS_LAYOUT = intPreferencesKey("albums_layout")
    val LIKED_SONG_IDS = stringPreferencesKey("liked_song_ids")
    val TRACK_OVERRIDES_JSON = stringPreferencesKey("track-overrides_json")
    val SONG_ARTWORK_REVISION = longPreferencesKey("song_artwork_revision")
    val LYRICS_JSON = stringPreferencesKey("lyrics_json")
    // The old key stores blur; retain it so existing preferences migrate without surprises.
    val LIQUID_GLASS_ENABLED = booleanPreferencesKey("liquid_glass_enabled")
    val LIQUID_GLASS_EFFECT = booleanPreferencesKey("liquid_glass_effect")
    val DYNAMIC_COLOR_BY_COVER = booleanPreferencesKey("dynamic_color_by_cover")
    val LISTEN_STATS_EVENTS_JSON = stringPreferencesKey("listen_stats_events_json")

    val USE_MIUIX = booleanPreferencesKey("use_miuix")
    val PALETTE_STYLE = stringPreferencesKey("palette_style")
    val COLOR_SPEC = stringPreferencesKey("color_spec")
    val USE_MIUIX_MONET = booleanPreferencesKey("use_miuix_monet")
    val MIUIX_GREEN_ACCENT = booleanPreferencesKey("miuix_green_accent")
    val USE_APPLE_FLOATING_BAR = booleanPreferencesKey("use_apple_floating_bar")
    val LAST_MAIN_PAGE = intPreferencesKey("last_main_page")
    val LIBRARY_NAV_MIGRATED = booleanPreferencesKey("library_nav_migrated")
    val LIBRARY_SELECTED_TAB = intPreferencesKey("library_selected_tab")
    val LIBRARY_SONG_SORT = intPreferencesKey("library_song_sort")
    val LIBRARY_SONG_SORT_DESC = booleanPreferencesKey("library_song_sort_desc")
    val LIBRARY_FOLDER_FILTER = stringPreferencesKey("library_folder_filter")
    val MIX_COLLAGE_PATTERN = stringPreferencesKey("mix_collage_pattern")
    val MIX_COLLAGE_AUTO_ROTATE = booleanPreferencesKey("mix_collage_auto_rotate")
    val PREDICTIVE_BACK_ANIMATION = stringPreferencesKey("predictive_back_animation")
    val PREDICTIVE_BACK_EXIT_DIRECTION = stringPreferencesKey("predictive_back_exit_direction")
    val M3_BLUR_BACKUP = intPreferencesKey("m3_blur_backup")
    val DYNAMIC_COLOR_BY_COVER_BACKUP = intPreferencesKey("dynamic_color_by_cover_backup")
    val M3_NAV_BAR_CORNER_RADIUS = intPreferencesKey("m3_nav_bar_corner_radius")
    val LYRICS_BACKGROUND_BLUR_ENABLED = booleanPreferencesKey("lyrics_background_blur_enabled")
    val LYRICS_BACKGROUND_BLUR_STRENGTH = floatPreferencesKey("lyrics_background_blur_strength")
    val LYRICS_AUTO_SCROLL_ENABLED = booleanPreferencesKey("lyrics_auto_scroll_enabled")
    val LYRICS_SHAKE_EFFECT_ENABLED = booleanPreferencesKey("lyrics_shake_effect_enabled")
    val LYRICS_SKIP_SEARCH_PROMPT = booleanPreferencesKey("lyrics_skip_search_prompt")
    val LYRICS_TRANSLATION_VISIBLE = booleanPreferencesKey("lyrics_translation_visible")
    val LYRICS_TRANSLATION_LANGUAGE = stringPreferencesKey("lyrics_translation_language")
    val CAROUSEL_STYLE = stringPreferencesKey("carousel_style")
    val STATS_TOP_COUNT = intPreferencesKey("stats_top_count")
    val LYRICS_SYNC_OFFSETS_JSON = stringPreferencesKey("lyrics_sync_offsets_json")
}

object CarouselStyle {
    const val NO_PEEK = "no_peek"
    const val ONE_PEEK = "one_peek"
    const val TWO_PEEK = "two_peek"
    val all = listOf(NO_PEEK, ONE_PEEK, TWO_PEEK)
    val visibleOptions = listOf(NO_PEEK, ONE_PEEK)
}

object ThemeModePreference {
    const val LIGHT = 0
    const val AUTO = 1
    const val DARK = 2
}

object LayoutMode {
    const val LIST = 0
    const val GRID = 1
}

fun ThemeMode.toPreferenceInt(): Int = when (this) {
    ThemeMode.LIGHT -> ThemeModePreference.LIGHT
    ThemeMode.SYSTEM -> ThemeModePreference.AUTO
    ThemeMode.DARK -> ThemeModePreference.DARK
}

fun Int.toThemeMode(): ThemeMode = when (this) {
    ThemeModePreference.LIGHT -> ThemeMode.LIGHT
    ThemeModePreference.AUTO -> ThemeMode.SYSTEM
    else -> ThemeMode.DARK
}

class PreferencesManager(private val context: Context) {

    val crossfadeEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.CROSSFADE_ENABLED] ?: false
    }

    val gaplessEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.GAPLESS_ENABLED] ?: true
    }

    val lyricsAutoSearchMode: Flow<LyricsAutoSearchMode> = context.dataStore.data.map {
        LyricsAutoSearchMode.fromValueOrDefault(it[PrefsKeys.LYRICS_AUTO_SEARCH_MODE])
    }

    /** Comma-separated track ids whose lyrics were already opened once in ONLINE_FIRST mode. */
    val lyricsOnlineOpenedTrackIds: Flow<String> = context.dataStore.data.map {
        it[PrefsKeys.LYRICS_ONLINE_OPENED_TRACK_IDS].orEmpty()
    }

    val volumeNormalization: Flow<VolumeNormalization> = context.dataStore.data.map {
        VolumeNormalization.fromValueOrDefault(it[PrefsKeys.VOLUME_NORMALIZATION])
    }

    val playWithOthers: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.PLAY_WITH_OTHERS] ?: false
    }

    val totalListeningMs: Flow<Long> = context.dataStore.data.map {
        it[PrefsKeys.TOTAL_LISTENING_MS] ?: 0L
    }

    val language: Flow<String> = context.dataStore.data.map {
        it[PrefsKeys.LANGUAGE] ?: "en"
    }

    val accentColor: Flow<Int> = context.dataStore.data.map {
        it[PrefsKeys.ACCENT_COLOR] ?: 0xFF22C55E.toInt()
    }

    val playlistsJson: Flow<String> = context.dataStore.data.map {
        it[PrefsKeys.PLAYLISTS_JSON] ?: "[]"
    }

    val darkMode: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.DARK_MODE] ?: false
    }

    val themeMode: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[PrefsKeys.THEME_MODE] ?: if (prefs[PrefsKeys.DARK_MODE] == true) {
            ThemeModePreference.DARK
        } else {
            ThemeModePreference.LIGHT
        }
    }

    val dynamicColor: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.DYNAMIC_COLOR] ?: false
    }

    val dynamicColorByCover: Flow<Boolean> = context.dataStore.data.map {
        (it[PrefsKeys.DYNAMIC_COLOR_BY_COVER] ?: false) && !(it[PrefsKeys.DYNAMIC_COLOR] ?: false)
    }

    val useMiuix: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.USE_MIUIX] ?: true
    }

    val paletteStyle: Flow<PaletteStyle> = context.dataStore.data.map {
        PaletteStyle.fromValueOrDefault(it[PrefsKeys.PALETTE_STYLE] ?: "")
    }

    val colorSpec: Flow<ThemeColorSpec> = context.dataStore.data.map {
        ThemeColorSpec.fromValueOrDefault(it[PrefsKeys.COLOR_SPEC] ?: "")
    }

    val useMiuixMonet: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.USE_MIUIX_MONET] ?: false
    }

    val useAppleFloatingBar: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.USE_APPLE_FLOATING_BAR] ?: false
    }

    val predictiveBackAnimation: Flow<PredictiveBackAnimation> = context.dataStore.data.map {
        PredictiveBackAnimation.fromValueOrDefault(it[PrefsKeys.PREDICTIVE_BACK_ANIMATION] ?: "")
    }

    val lastMainPage: Flow<Int> = context.dataStore.data.map {
        it[PrefsKeys.LAST_MAIN_PAGE] ?: 0
    }

    val mixCollagePattern: Flow<String> = context.dataStore.data.map { it[PrefsKeys.MIX_COLLAGE_PATTERN] ?: "COSMIC_SWIRL" }
    val mixCollageAutoRotate: Flow<Boolean> = context.dataStore.data.map { it[PrefsKeys.MIX_COLLAGE_AUTO_ROTATE] ?: false }
    suspend fun setMixCollagePattern(value: String) { context.dataStore.edit { it[PrefsKeys.MIX_COLLAGE_PATTERN] = value } }
    suspend fun setMixCollageAutoRotate(value: Boolean) { context.dataStore.edit { it[PrefsKeys.MIX_COLLAGE_AUTO_ROTATE] = value } }

    val librarySongSort: Flow<Int> = context.dataStore.data.map { (it[PrefsKeys.LIBRARY_SONG_SORT] ?: 0).coerceIn(0, 4) }
    val librarySortDescending: Flow<Boolean> = context.dataStore.data.map { it[PrefsKeys.LIBRARY_SONG_SORT_DESC] ?: false }
    val libraryFolderFilter: Flow<String> = context.dataStore.data.map { it[PrefsKeys.LIBRARY_FOLDER_FILTER] ?: "" }
    suspend fun setLibrarySongSort(value: Int) { context.dataStore.edit { it[PrefsKeys.LIBRARY_SONG_SORT] = value.coerceIn(0, 4) } }
    suspend fun setLibrarySortDescending(value: Boolean) { context.dataStore.edit { it[PrefsKeys.LIBRARY_SONG_SORT_DESC] = value } }
    suspend fun setLibraryFolderFilter(value: String) { context.dataStore.edit { it[PrefsKeys.LIBRARY_FOLDER_FILTER] = value } }

    val librarySelectedTab: Flow<Int> = context.dataStore.data.map { (it[PrefsKeys.LIBRARY_SELECTED_TAB] ?: 0).coerceIn(0, 6) }

    suspend fun setLibrarySelectedTab(index: Int) {
        context.dataStore.edit { it[PrefsKeys.LIBRARY_SELECTED_TAB] = index.coerceIn(0, 6) }
    }

    suspend fun migrateLibraryNavigation() {
        context.dataStore.edit { preferences ->
            if (preferences[PrefsKeys.LIBRARY_NAV_MIGRATED] != true) {
                when (preferences[PrefsKeys.LAST_MAIN_PAGE] ?: 0) {
                    2 -> { preferences[PrefsKeys.LAST_MAIN_PAGE] = 1; preferences[PrefsKeys.LIBRARY_SELECTED_TAB] = 3 }
                    3 -> preferences[PrefsKeys.LAST_MAIN_PAGE] = 2
                }
                preferences[PrefsKeys.LIBRARY_NAV_MIGRATED] = true
            }
        }
    }

    suspend fun setLastMainPage(index: Int) {
        context.dataStore.edit { it[PrefsKeys.LAST_MAIN_PAGE] = index }
    }

    val seedColor: Flow<Int> = accentColor

    val themeModeEnum: Flow<ThemeMode> = themeMode.map { it.toThemeMode() }

    val liquidGlassEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.LIQUID_GLASS_ENABLED] ?: false
    }

    val playlistsLayout: Flow<Int> = context.dataStore.data.map {
        it[PrefsKeys.PLAYLISTS_LAYOUT] ?: LayoutMode.LIST
    }

    val musicsLayout: Flow<Int> = context.dataStore.data.map {
        it[PrefsKeys.MUSICS_LAYOUT] ?: LayoutMode.LIST
    }

    val albumsLayout: Flow<Int> = context.dataStore.data.map { it[PrefsKeys.ALBUMS_LAYOUT] ?: LayoutMode.LIST }

    val m3NavBarCornerRadius: Flow<Int> = context.dataStore.data.map {
        (it[PrefsKeys.M3_NAV_BAR_CORNER_RADIUS] ?: 24).coerceIn(0, 64)
    }

    val liquidGlassEffect: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.LIQUID_GLASS_EFFECT] ?: false
    }

    val lyricsBackgroundBlurEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.LYRICS_BACKGROUND_BLUR_ENABLED] ?: true
    }

    val lyricsBackgroundBlurStrength: Flow<Float> = context.dataStore.data.map {
        (it[PrefsKeys.LYRICS_BACKGROUND_BLUR_STRENGTH] ?: 36f).coerceIn(0f, 64f)
    }

    val lyricsAutoScrollEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.LYRICS_AUTO_SCROLL_ENABLED] ?: true
    }

    val lyricsShakeEffectEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.LYRICS_SHAKE_EFFECT_ENABLED] ?: true
    }

    val carouselStyle: Flow<String> = context.dataStore.data.map {
        it[PrefsKeys.CAROUSEL_STYLE]?.takeIf { style -> style in CarouselStyle.all } ?: CarouselStyle.NO_PEEK
    }

    val lyricsSkipSearchPrompt: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.LYRICS_SKIP_SEARCH_PROMPT] ?: false
    }

    val lyricsTranslationVisible: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.LYRICS_TRANSLATION_VISIBLE] ?: true
    }

    val lyricsTranslationLanguage: Flow<String> = context.dataStore.data.map {
        it[PrefsKeys.LYRICS_TRANSLATION_LANGUAGE] ?: "off"
    }

    val lyricsSyncOffsetsJson: Flow<String> = context.dataStore.data.map {
        it[PrefsKeys.LYRICS_SYNC_OFFSETS_JSON] ?: "{}"
    }

    val statsTopCount: Flow<Int> = context.dataStore.data.map {
        (it[PrefsKeys.STATS_TOP_COUNT] ?: 10).coerceIn(10, 30)
    }

    val likedSongIds: Flow<String> = context.dataStore.data.map {
        it[PrefsKeys.LIKED_SONG_IDS] ?: "[]"
    }

    val songArtworkRevision: Flow<Long> = context.dataStore.data.map { it[PrefsKeys.SONG_ARTWORK_REVISION] ?: 0L }

    suspend fun refreshSongArtworkRevision() {
        context.dataStore.edit { preferences ->
            preferences[PrefsKeys.SONG_ARTWORK_REVISION] = (preferences[PrefsKeys.SONG_ARTWORK_REVISION] ?: 0L) + 1L
        }
    }

    val trackOverridesJson: Flow<String> = context.dataStore.data.map {
        it[PrefsKeys.TRACK_OVERRIDES_JSON] ?: "{}"
    }

    val lyricsJson: Flow<String> = context.dataStore.data.map {
        it[PrefsKeys.LYRICS_JSON] ?: "{}"
    }

    val cardAlpha: Flow<Float> = context.dataStore.data.map {
        it[PrefsKeys.CARD_ALPHA] ?: 0.85f
    }

    suspend fun setCrossfadeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PrefsKeys.CROSSFADE_ENABLED] = enabled }
    }

    suspend fun setGaplessEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PrefsKeys.GAPLESS_ENABLED] = enabled }
    }

    suspend fun setLyricsAutoSearchMode(mode: LyricsAutoSearchMode) {
        context.dataStore.edit { it[PrefsKeys.LYRICS_AUTO_SEARCH_MODE] = mode.value }
    }

    suspend fun addLyricsOnlineOpenedTrackId(trackId: Long) {
        context.dataStore.edit { prefs ->
            val ids = prefs[PrefsKeys.LYRICS_ONLINE_OPENED_TRACK_IDS].orEmpty()
                .split(',')
                .filter { it.isNotBlank() }
                .toMutableSet()
            ids.add(trackId.toString())
            prefs[PrefsKeys.LYRICS_ONLINE_OPENED_TRACK_IDS] = ids.joinToString(",")
        }
    }

    suspend fun setVolumeNormalization(mode: VolumeNormalization) {
        context.dataStore.edit { it[PrefsKeys.VOLUME_NORMALIZATION] = mode.value }
    }

    suspend fun setPlayWithOthers(enabled: Boolean) {
        context.dataStore.edit { it[PrefsKeys.PLAY_WITH_OTHERS] = enabled }
    }

    suspend fun addListeningTime(deltaMs: Long) {
        context.dataStore.edit { prefs ->
            val current = prefs[PrefsKeys.TOTAL_LISTENING_MS] ?: 0L
            prefs[PrefsKeys.TOTAL_LISTENING_MS] = current + deltaMs
        }
    }

    suspend fun setLanguage(code: String) {
        context.dataStore.edit { it[PrefsKeys.LANGUAGE] = code }
    }

    suspend fun setAccentColor(argb: Int) {
        context.dataStore.edit { it[PrefsKeys.ACCENT_COLOR] = argb }
    }

    /**
     * One-time cleanup for the removed custom wallpaper feature: drops its two stored
     * preferences and deletes the cropped/copied wallpaper images from app storage.
     */
    suspend fun clearRemovedWallpaperData() {
        val legacyUri = stringPreferencesKey("wallpaper_uri")
        val legacyBrightness = floatPreferencesKey("wallpaper_brightness")
        context.dataStore.edit {
            it.remove(legacyUri)
            it.remove(legacyBrightness)
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            java.io.File(context.filesDir, "persisted_wallpaper").deleteRecursively()
        }
    }

    suspend fun updateLikedTrackId(trackId: Long, mode: String) {
        context.dataStore.edit { preferences ->
            val array = org.json.JSONArray(preferences[PrefsKeys.LIKED_SONG_IDS] ?: "[]")
            val ids = LinkedHashSet<Long>()
            for (i in 0 until array.length()) ids.add(array.getLong(i))
            when (mode) {
                "toggle" -> if (!ids.add(trackId)) ids.remove(trackId)
                "remove" -> ids.remove(trackId)
                else -> ids.add(trackId)
            }
            val result = org.json.JSONArray(); ids.forEach { result.put(it) }
            preferences[PrefsKeys.LIKED_SONG_IDS] = result.toString()
        }
    }

    suspend fun addLikedTrackIds(ids: Collection<Long>) {
        context.dataStore.edit { preferences ->
            val array = org.json.JSONArray(preferences[PrefsKeys.LIKED_SONG_IDS] ?: "[]")
            val merged = LinkedHashSet<Long>()
            for (i in 0 until array.length()) merged.add(array.getLong(i))
            merged.addAll(ids)
            val result = org.json.JSONArray()
            merged.forEach { result.put(it) }
            preferences[PrefsKeys.LIKED_SONG_IDS] = result.toString()
        }
    }

    suspend fun updatePlaylistsJson(transform: (String) -> String) {
        context.dataStore.edit { preferences ->
            preferences[PrefsKeys.PLAYLISTS_JSON] = transform(preferences[PrefsKeys.PLAYLISTS_JSON] ?: "[]")
        }
    }

    suspend fun setPlaylistsJson(json: String) {
        try { context.dataStore.edit { it[PrefsKeys.PLAYLISTS_JSON] = json } } catch (e: OutOfMemoryError) {} catch (e: Exception) {}
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit {
            it[PrefsKeys.DARK_MODE] = enabled
            it[PrefsKeys.THEME_MODE] = if (enabled) ThemeModePreference.DARK else ThemeModePreference.LIGHT
        }
    }

    suspend fun setThemeMode(mode: Int) {
        val safeMode = when (mode) {
            ThemeModePreference.AUTO -> ThemeModePreference.AUTO
            ThemeModePreference.DARK -> ThemeModePreference.DARK
            else -> ThemeModePreference.LIGHT
        }
        context.dataStore.edit {
            it[PrefsKeys.THEME_MODE] = safeMode
            it[PrefsKeys.DARK_MODE] = safeMode == ThemeModePreference.DARK
        }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit {
            it[PrefsKeys.DYNAMIC_COLOR] = enabled
            if (enabled) it[PrefsKeys.DYNAMIC_COLOR_BY_COVER] = false
        }
    }

    suspend fun setDynamicColorByCover(enabled: Boolean) {
        context.dataStore.edit {
            it[PrefsKeys.DYNAMIC_COLOR_BY_COVER] = enabled
            if (enabled) it[PrefsKeys.DYNAMIC_COLOR] = false
        }
    }

    suspend fun setUseMiuix(useMiuix: Boolean) {
        context.dataStore.edit { prefs ->
            val currentBlur = prefs[PrefsKeys.LIQUID_GLASS_ENABLED] ?: false
            if (!useMiuix) {
                // Switching to Material 3: blur is disabled automatically, but
                // the previous state is backed up so returning to Miuix restores it.
                if (currentBlur) {
                    prefs[PrefsKeys.M3_BLUR_BACKUP] = 1
                } else if (prefs[PrefsKeys.M3_BLUR_BACKUP] == null) {
                    prefs[PrefsKeys.M3_BLUR_BACKUP] = 0
                }
                prefs[PrefsKeys.LIQUID_GLASS_ENABLED] = false
                // Restore dynamic-color-by-cover if it was backed up when leaving Miuix with custom colors off.
                val coverBackup = prefs[PrefsKeys.DYNAMIC_COLOR_BY_COVER_BACKUP]
                if (coverBackup != null) {
                    prefs[PrefsKeys.DYNAMIC_COLOR_BY_COVER] = coverBackup == 1
                    prefs.remove(PrefsKeys.DYNAMIC_COLOR_BY_COVER_BACKUP)
                }
            } else {
                // A cover-based palette is incompatible with Miuix while custom colors are off.
                // Make the transition atomic so the switch and the rendered theme agree.
                // Backup like blur so we can restore when custom colors are re-enabled or user returns to Material.
                if (!(prefs[PrefsKeys.USE_MIUIX_MONET] ?: false)) {
                    val currentCover = prefs[PrefsKeys.DYNAMIC_COLOR_BY_COVER] ?: false
                    if (currentCover) {
                        prefs[PrefsKeys.DYNAMIC_COLOR_BY_COVER_BACKUP] = 1
                    }
                    prefs[PrefsKeys.DYNAMIC_COLOR_BY_COVER] = false
                } else {
                    val coverBackup = prefs[PrefsKeys.DYNAMIC_COLOR_BY_COVER_BACKUP]
                    if (coverBackup != null) {
                        prefs[PrefsKeys.DYNAMIC_COLOR_BY_COVER] = coverBackup == 1
                        prefs.remove(PrefsKeys.DYNAMIC_COLOR_BY_COVER_BACKUP)
                    }
                }
                // Switching back to Miuix: restore the blur backup if one exists,
                // then forget it.
                val backup = prefs[PrefsKeys.M3_BLUR_BACKUP]
                if (backup != null) {
                    prefs[PrefsKeys.LIQUID_GLASS_ENABLED] = backup == 1
                }
                prefs.remove(PrefsKeys.M3_BLUR_BACKUP)
            }
            prefs[PrefsKeys.USE_MIUIX] = useMiuix
        }
    }

    suspend fun setPredictiveBackAnimation(animation: PredictiveBackAnimation) {
        context.dataStore.edit {
            it[PrefsKeys.PREDICTIVE_BACK_ANIMATION] = animation.value
            // The exit direction picker was removed; drop any value an older version stored.
            it.remove(PrefsKeys.PREDICTIVE_BACK_EXIT_DIRECTION)
        }
    }

    suspend fun setPaletteStyle(style: PaletteStyle) {
        context.dataStore.edit { it[PrefsKeys.PALETTE_STYLE] = style.name }
    }

    suspend fun setColorSpec(spec: ThemeColorSpec) {
        context.dataStore.edit { it[PrefsKeys.COLOR_SPEC] = spec.name }
    }

    /** Green instead of the stock blue Miuix accent (only used while Miuix custom colors are off). */
    val miuixGreenAccent: Flow<Boolean> = context.dataStore.data.map {
        it[PrefsKeys.MIUIX_GREEN_ACCENT] ?: false
    }

    suspend fun setMiuixGreenAccent(enabled: Boolean) {
        context.dataStore.edit { it[PrefsKeys.MIUIX_GREEN_ACCENT] = enabled }
    }

    suspend fun setUseMiuixMonet(use: Boolean) {
        context.dataStore.edit {
            it[PrefsKeys.USE_MIUIX_MONET] = use
            if (!use && (it[PrefsKeys.USE_MIUIX] ?: true)) {
                val currentCover = it[PrefsKeys.DYNAMIC_COLOR_BY_COVER] ?: false
                if (currentCover) {
                    it[PrefsKeys.DYNAMIC_COLOR_BY_COVER_BACKUP] = 1
                }
                it[PrefsKeys.DYNAMIC_COLOR_BY_COVER] = false
            } else if (use) {
                val backup = it[PrefsKeys.DYNAMIC_COLOR_BY_COVER_BACKUP]
                if (backup != null) {
                    it[PrefsKeys.DYNAMIC_COLOR_BY_COVER] = backup == 1
                    it.remove(PrefsKeys.DYNAMIC_COLOR_BY_COVER_BACKUP)
                }
            }
        }
    }

    suspend fun setUseAppleFloatingBar(use: Boolean) {
        context.dataStore.edit { it[PrefsKeys.USE_APPLE_FLOATING_BAR] = use }
    }

    suspend fun setSeedColor(argb: Int) {
        context.dataStore.edit { it[PrefsKeys.ACCENT_COLOR] = argb }
    }

    suspend fun setLiquidGlassEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PrefsKeys.LIQUID_GLASS_ENABLED] = enabled }
    }

    suspend fun setPlaylistsLayout(mode: Int) {
        context.dataStore.edit { it[PrefsKeys.PLAYLISTS_LAYOUT] = mode }
    }

    suspend fun setMusicsLayout(mode: Int) {
        context.dataStore.edit { it[PrefsKeys.MUSICS_LAYOUT] = mode }
    }

    suspend fun setAlbumsLayout(mode: Int) {
        context.dataStore.edit { it[PrefsKeys.ALBUMS_LAYOUT] = mode }
    }

    suspend fun setM3NavBarCornerRadius(radius: Int) {
        context.dataStore.edit { it[PrefsKeys.M3_NAV_BAR_CORNER_RADIUS] = radius.coerceIn(0, 64) }
    }

    suspend fun setLiquidGlassEffect(enabled: Boolean) {
        context.dataStore.edit { it[PrefsKeys.LIQUID_GLASS_EFFECT] = enabled }
    }

    suspend fun setLyricsBackgroundBlurEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PrefsKeys.LYRICS_BACKGROUND_BLUR_ENABLED] = enabled }
    }

    suspend fun setLyricsBackgroundBlurStrength(strength: Float) {
        context.dataStore.edit { it[PrefsKeys.LYRICS_BACKGROUND_BLUR_STRENGTH] = strength.coerceIn(0f, 64f) }
    }

    suspend fun setLyricsAutoScrollEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PrefsKeys.LYRICS_AUTO_SCROLL_ENABLED] = enabled }
    }

    suspend fun setLyricsShakeEffectEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PrefsKeys.LYRICS_SHAKE_EFFECT_ENABLED] = enabled }
    }

    suspend fun setCarouselStyle(style: String) {
        if (style in CarouselStyle.all) context.dataStore.edit { it[PrefsKeys.CAROUSEL_STYLE] = style }
    }

    suspend fun setLyricsSkipSearchPrompt(skip: Boolean) {
        context.dataStore.edit { it[PrefsKeys.LYRICS_SKIP_SEARCH_PROMPT] = skip }
    }

    suspend fun setLyricsTranslationVisible(visible: Boolean) {
        context.dataStore.edit { it[PrefsKeys.LYRICS_TRANSLATION_VISIBLE] = visible }
    }

    suspend fun setLyricsTranslationLanguage(language: String) {
        context.dataStore.edit { it[PrefsKeys.LYRICS_TRANSLATION_LANGUAGE] = language }
    }

    suspend fun setLyricsSyncOffsetsJson(json: String) {
        try { context.dataStore.edit { it[PrefsKeys.LYRICS_SYNC_OFFSETS_JSON] = json } } catch (e: OutOfMemoryError) {} catch (e: Exception) {}
    }

    suspend fun setStatsTopCount(count: Int) {
        context.dataStore.edit { it[PrefsKeys.STATS_TOP_COUNT] = count.coerceIn(10, 30) }
    }

    suspend fun setLikedSongIds(json: String) {
        try { context.dataStore.edit { it[PrefsKeys.LIKED_SONG_IDS] = json } } catch (e: OutOfMemoryError) {} catch (e: Exception) {}
    }

    suspend fun setTrackOverridesJson(json: String) {
        try { context.dataStore.edit { it[PrefsKeys.TRACK_OVERRIDES_JSON] = json } } catch (e: OutOfMemoryError) {} catch (e: Exception) {}
    }

    /** Merge one edit atomically instead of overwriting edits made by another screen. */
    suspend fun updateTrackOverride(trackId: Long, overrideData: TrackOverride) {
        context.dataStore.edit { preferences ->
            // Fail rather than replacing malformed stored data with an empty object.
            val all = org.json.JSONObject(preferences[PrefsKeys.TRACK_OVERRIDES_JSON] ?: "{}")
            val entry = all.optJSONObject(trackId.toString()) ?: org.json.JSONObject()
            fun putOrRemove(key: String, value: String?) {
                if (value == null) entry.remove(key) else entry.put(key, value)
            }
            putOrRemove("title", overrideData.title)
            putOrRemove("artist", overrideData.artist)
            putOrRemove("album", overrideData.album)
            putOrRemove("coverUri", overrideData.coverUri)
            putOrRemove("genre", overrideData.genre)
            putOrRemove("sourcePath", overrideData.sourcePath)
            if (overrideData.sourceDateAdded == null) entry.remove("sourceDateAdded")
            else entry.put("sourceDateAdded", overrideData.sourceDateAdded)
            all.put(trackId.toString(), entry)
            preferences[PrefsKeys.TRACK_OVERRIDES_JSON] = all.toString()
        }
    }

    suspend fun setLyricsJson(json: String) {
        try { context.dataStore.edit { it[PrefsKeys.LYRICS_JSON] = json } } catch (e: OutOfMemoryError) {} catch (e: Exception) {}
    }

    suspend fun setCardAlpha(value: Float) {
        context.dataStore.edit { it[PrefsKeys.CARD_ALPHA] = value.coerceIn(0f, 1f) }
    }

    val listenStatsEventsJson: Flow<String> = context.dataStore.data.map {
        it[PrefsKeys.LISTEN_STATS_EVENTS_JSON] ?: "[]"
    }

    suspend fun setListenStatsEventsJson(json: String) {
        // Guard: DataStore cannot safely hold > ~1.5MB string — file storage is used instead.
        // This setter is kept for migration only and will truncate if called with huge payload.
        val safeJson = if (json.length > 1_800_000) {
            // keep tail to preserve recent events
            try {
                val tail = json.takeLast(1_800_000)
                val aligned = tail.substringAfter('{', "")
                if (aligned.isEmpty()) "[]" else "[{" + aligned
            } catch (_: Exception) { "[]" }
        } else json
        try {
            context.dataStore.edit { it[PrefsKeys.LISTEN_STATS_EVENTS_JSON] = safeJson }
        } catch (e: OutOfMemoryError) {
            // Best effort: clear the key to unblock future writes
            try { context.dataStore.edit { it.remove(PrefsKeys.LISTEN_STATS_EVENTS_JSON) } } catch (_: Exception) {}
        } catch (e: Exception) {}
    }

    suspend fun clearListenStatsEventsJson() {
        try {
            context.dataStore.edit { it.remove(PrefsKeys.LISTEN_STATS_EVENTS_JSON) }
        } catch (e: OutOfMemoryError) {
            // If even removal OOMs, try to delete the preferences file directly (last resort)
            try {
                val prefsFile = java.io.File(context.filesDir, "datastore/lambda_player_prefs.preferences_pb")
                if (prefsFile.exists() && prefsFile.length() > 10_000_000) {
                    // don't delete blindly — just clear via file storage already done
                }
            } catch (_: Exception) {}
        } catch (e: Exception) {}
    }

}
