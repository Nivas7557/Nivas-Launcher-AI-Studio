// Important instructions:
// - Perform all native SQLite reads/writes off the main thread while keeping bounded LruCache mirrors for zero-lag UI draws.
// - Cache dynamic background configurations, bitmap sampling bounds, and user-selected presets for offline startup and low RAM.

package shree.tvhome.core.db

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LiveBackdrop
import shree.tvhome.core.MoodPresets
import shree.tvhome.core.Themes
import java.util.concurrent.Executors

class LauncherCacheRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val dao = LauncherCacheDbHelper.getInstance(appContext)
    private val dbExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    // Tightly bounded in-memory caches avoid repeated SQLite hits during animations and reclaim trivially on low memory.
    private val backdropMemoryCache = LruCache<String, BackgroundConfigEntity>(6)
    private val presetMemoryCache = LruCache<String, UserPresetEntity>(12)

    @Volatile
    private var activeBackdropSnapshot: BackgroundConfigEntity? = null

    @Volatile
    private var activePresetKeySnapshot: String? = null

    // Generates a deterministic cache key for backdrop shader/photo configurations.
    fun buildBackdropKey(requestedMode: String, effectiveMode: String, accentColor: Int, customUri: String?): String {
        return if (!customUri.isNullOrBlank()) {
            "photo_${customUri.hashCode()}"
        } else {
            "${requestedMode}_${effectiveMode}_$accentColor"
        }
    }

    // Returns cached backdrop configuration synchronously from the bounded RAM LRU if warm.
    fun getCachedBackdropFast(cacheKey: String): BackgroundConfigEntity? {
        return backdropMemoryCache.get(cacheKey)
            ?: activeBackdropSnapshot?.takeIf { it.cacheKey == cacheKey }
    }

    // Returns the most recently cached active backdrop config for offline fallback without blocking UI.
    fun getActiveBackdropFast(): BackgroundConfigEntity? = activeBackdropSnapshot

    // Returns the active selected preset key if loaded in RAM.
    fun getSelectedPresetKeyFast(): String? = activePresetKeySnapshot

    // Warms bounded memory caches from Room off the main thread and hydrates missing offline preferences.
    fun warmUpAsync(settings: AppSettings, onHydrated: (() -> Unit)? = null) {
        dbExecutor.execute {
            try {
                seedBuiltInPresetsIfNeeded()

                val activeBg = dao.getActiveBackdropConfig()
                if (activeBg != null) {
                    activeBackdropSnapshot = activeBg
                    backdropMemoryCache.put(activeBg.cacheKey, activeBg)
                    hydrateSettingsFromOfflineCache(settings, activeBg)
                }

                val presets = dao.getAllUserPresets()
                for (p in presets.take(12)) {
                    presetMemoryCache.put(p.presetKey, p)
                    if (p.isSelected) activePresetKeySnapshot = p.presetKey
                }

                val selectedPreset = dao.getSelectedPreset()
                if (selectedPreset != null) {
                    activePresetKeySnapshot = selectedPreset.presetKey
                }

                runStorageHygieneInternal()

                if (onHydrated != null) {
                    mainHandler.post { onHydrated() }
                }
            } catch (_: Exception) {
                // Keep launcher resilient if SQLite storage is busy or restricted.
            }
        }
    }

    // Saves the resolved dynamic background configuration in RAM cache and Room SQLite asynchronously.
    fun cacheBackdropConfigAsync(config: BackgroundConfigEntity) {
        activeBackdropSnapshot = config
        backdropMemoryCache.put(config.cacheKey, config)
        dbExecutor.execute {
            try {
                dao.saveActiveBackdropConfig(config, keepCount = 16)
            } catch (_: Exception) {}
        }
    }

    // Updates cached sampled dimensions and inSampleSize for a gallery wallpaper URI so repeat loads avoid full bounds passes.
    fun updatePhotoSampleCacheAsync(
        uri: String,
        sampleSize: Int,
        sampledWidth: Int,
        sampledHeight: Int,
        settings: AppSettings
    ) {
        val key = buildBackdropKey("photo", "photo", settings.accentColor, uri)
        val now = System.currentTimeMillis()
        val existing = getCachedBackdropFast(key) ?: activeBackdropSnapshot
        val updated = (existing ?: BackgroundConfigEntity(
            cacheKey = key,
            requestedMode = "photo",
            effectiveMode = "photo",
            renderStyle = "photo",
            skyColor0 = 0,
            skyColor1 = 0,
            skyColor2 = 0,
            primaryGlow0 = 0,
            primaryGlow1 = 0,
            primaryGlow2 = 0,
            secondaryGlow0 = 0,
            secondaryGlow1 = 0,
            secondaryGlow2 = 0,
            accentColor = settings.accentColor,
            weatherCode = settings.cachedWeatherCode,
            customPhotoUri = uri,
            wpScaleMode = settings.wpScaleMode,
            wpZoom = settings.wpZoom,
            wpOffsetX = settings.wpOffsetX,
            wpOffsetY = settings.wpOffsetY,
            photoWeatherAura = settings.photoWeatherAura,
            sampledWidth = sampledWidth,
            sampledHeight = sampledHeight,
            inSampleSize = sampleSize,
            isActive = true,
            updatedAtMs = now
        )).copy(
            cacheKey = key,
            customPhotoUri = uri,
            wpScaleMode = settings.wpScaleMode,
            wpZoom = settings.wpZoom,
            wpOffsetX = settings.wpOffsetX,
            wpOffsetY = settings.wpOffsetY,
            photoWeatherAura = settings.photoWeatherAura,
            sampledWidth = sampledWidth,
            sampledHeight = sampledHeight,
            inSampleSize = sampleSize,
            isActive = true,
            updatedAtMs = now
        )
        cacheBackdropConfigAsync(updated)
    }

    // Records a curated or custom user preset selection cleanly in Room and memory cache.
    fun markPresetSelectedAsync(preset: MoodPresets.MoodPreset, settings: AppSettings) {
        val accentVal = Themes.getAccentByName(preset.accentKey)
        val entity = UserPresetEntity(
            presetKey = preset.key,
            title = preset.title,
            subtitle = preset.subtitle,
            glyphKey = preset.glyph,
            tileTheme = preset.tileTheme,
            accentKey = preset.accentKey,
            accentColor = accentVal,
            motionKey = preset.motionKey,
            sceneKey = preset.sceneKey,
            clockStyle = settings.clockStyle,
            tileSize = settings.tileSize,
            tileShape = settings.tileShape,
            nameplateMode = settings.nameplateMode,
            panelWidthPct = settings.panelWidthPct,
            customPhotoUri = null,
            isCustom = false,
            isSelected = true,
            useCount = (presetMemoryCache.get(preset.key)?.useCount ?: 0) + 1,
            lastUsedAtMs = System.currentTimeMillis()
        )
        activePresetKeySnapshot = entity.presetKey
        presetMemoryCache.put(entity.presetKey, entity)
        dbExecutor.execute {
            try {
                dao.markPresetSelected(entity)
            } catch (_: Exception) {}
        }
    }

    // Captures the user's current look (theme, accent, motion, backdrop, clock, layout) as a reusable offline preset in Room.
    fun saveCurrentAsCustomPresetAsync(
        title: String,
        settings: AppSettings,
        onSaved: (UserPresetEntity) -> Unit
    ) {
        dbExecutor.execute {
            try {
                val now = System.currentTimeMillis()
                val key = "custom_$now"
                val wpUri = settings.prefs.getString(AppSettings.PREF_WALLPAPER, null)
                val sceneName = if (wpUri != null) "Photo" else LiveBackdrop.getScene(settings.liveWallpaperMode).name
                val themeName = Themes.getTheme(settings.tileColor).name
                val entity = UserPresetEntity(
                    presetKey = key,
                    title = title.trim().ifBlank { "$themeName Look" },
                    subtitle = "$themeName • $sceneName",
                    glyphKey = "sparkle",
                    tileTheme = settings.tileColor,
                    accentKey = settings.accentName,
                    accentColor = settings.accentColor,
                    motionKey = settings.motionStyle,
                    sceneKey = settings.liveWallpaperMode,
                    clockStyle = settings.clockStyle,
                    tileSize = settings.tileSize,
                    tileShape = settings.tileShape,
                    nameplateMode = settings.nameplateMode,
                    panelWidthPct = settings.panelWidthPct,
                    customPhotoUri = wpUri,
                    isCustom = true,
                    isSelected = true,
                    useCount = 1,
                    lastUsedAtMs = now
                )
                dao.markPresetSelected(entity)
                activePresetKeySnapshot = entity.presetKey
                presetMemoryCache.put(entity.presetKey, entity)
                mainHandler.post { onSaved(entity) }
            } catch (_: Exception) {}
        }
    }

    // Marks an existing custom UserPresetEntity as selected and updates its usage count.
    fun selectCustomPresetAsync(entity: UserPresetEntity) {
        val updated = entity.copy(
            isSelected = true,
            useCount = entity.useCount + 1,
            lastUsedAtMs = System.currentTimeMillis()
        )
        activePresetKeySnapshot = updated.presetKey
        presetMemoryCache.put(updated.presetKey, updated)
        dbExecutor.execute {
            try {
                dao.markPresetSelected(updated)
            } catch (_: Exception) {}
        }
    }

    // Deletes a user-created custom preset from Room and the bounded memory cache.
    fun deleteCustomPresetAsync(presetKey: String, onDeleted: () -> Unit) {
        presetMemoryCache.remove(presetKey)
        if (activePresetKeySnapshot == presetKey) activePresetKeySnapshot = null
        dbExecutor.execute {
            try {
                dao.deleteCustomPresetByKey(presetKey)
                mainHandler.post { onDeleted() }
            } catch (_: Exception) {}
        }
    }

    // Loads user-created custom presets asynchronously for the MoodPresets drawer section.
    fun loadCustomPresetsAsync(onLoaded: (List<UserPresetEntity>) -> Unit) {
        dbExecutor.execute {
            val custom = try {
                dao.getAllUserPresets().filter { it.isCustom }
            } catch (_: Exception) {
                emptyList()
            }
            mainHandler.post { onLoaded(custom) }
        }
    }

    // Releases RAM caches immediately on memory pressure and truncates SQLite WAL offline.
    fun trimMemory() {
        backdropMemoryCache.evictAll()
        presetMemoryCache.evictAll()
        dbExecutor.execute {
            dao.compactStorage(appContext)
        }
    }

    // Sweeps stale cache files and compacts SQLite storage so app data+cache stays < 1 MB over years of use.
    private fun runStorageHygieneInternal() {
        val now = System.currentTimeMillis()
        val maxAgeMs = 3L * 24L * 60L * 60L * 1000L
        pruneCacheDir(appContext.cacheDir, now, maxAgeMs, maxBytes = 128L * 1024L)
        appContext.externalCacheDir?.let { ext ->
            pruneCacheDir(ext, now, maxAgeMs, maxBytes = 128L * 1024L)
        }
        dao.compactStorage(appContext)
    }

    private fun pruneCacheDir(dir: java.io.File?, nowMs: Long, maxAgeMs: Long, maxBytes: Long) {
        if (dir == null || !dir.exists() || !dir.isDirectory) return
        val files = dir.listFiles() ?: return
        var totalSize = 0L
        val survivors = ArrayList<java.io.File>(files.size)
        for (f in files) {
            if (nowMs - f.lastModified() > maxAgeMs) {
                f.deleteRecursively()
            } else {
                val len = if (f.isDirectory) dirSize(f) else f.length()
                totalSize += len
                survivors.add(f)
            }
        }
        if (totalSize > maxBytes) {
            survivors.sortBy { it.lastModified() }
            for (f in survivors) {
                if (totalSize <= maxBytes) break
                val len = if (f.isDirectory) dirSize(f) else f.length()
                if (f.deleteRecursively()) totalSize -= len
            }
        }
    }

    private fun dirSize(dir: java.io.File): Long {
        var sum = 0L
        dir.listFiles()?.forEach { f ->
            sum += if (f.isDirectory) dirSize(f) else f.length()
        }
        return sum
    }

    private fun seedBuiltInPresetsIfNeeded() {
        val existing = dao.getAllUserPresets()
        if (existing.isNotEmpty()) return
        val now = System.currentTimeMillis()
        val seeded = MoodPresets.PRESETS.mapIndexed { idx, p ->
            val accentVal = Themes.getAccentByName(p.accentKey)
            UserPresetEntity(
                presetKey = p.key,
                title = p.title,
                subtitle = p.subtitle,
                glyphKey = p.glyph,
                tileTheme = p.tileTheme,
                accentKey = p.accentKey,
                accentColor = accentVal,
                motionKey = p.motionKey,
                sceneKey = p.sceneKey,
                clockStyle = Themes.CLOCK_STYLES.first().key,
                tileSize = Themes.getTileSizeSpec("medium").key,
                tileShape = Themes.TILE_SHAPES.first().key,
                nameplateMode = Themes.NAMEPLATE_MODES.first().key,
                panelWidthPct = Themes.PANEL_WIDTH_OPTIONS.getOrElse(1) { Themes.PANEL_WIDTH_OPTIONS.first() },
                customPhotoUri = null,
                isCustom = false,
                isSelected = false,
                useCount = 0,
                lastUsedAtMs = now - idx * 1000L
            )
        }
        dao.upsertPresets(seeded)
    }

    private fun hydrateSettingsFromOfflineCache(settings: AppSettings, activeBg: BackgroundConfigEntity) {
        val prefs = settings.prefs
        if (!prefs.contains(AppSettings.PREF_CACHED_WEATHER_CODE) && activeBg.weatherCode != 0) {
            settings.cachedWeatherCode = activeBg.weatherCode
        }
        if (!prefs.contains(AppSettings.PREF_LIVE_WP_MODE) && activeBg.requestedMode != "photo") {
            settings.liveWallpaperMode = activeBg.requestedMode
        }
        if (!prefs.contains(AppSettings.PREF_WALLPAPER) && !activeBg.customPhotoUri.isNullOrBlank()) {
            prefs.edit()
                .putString(AppSettings.PREF_WALLPAPER, activeBg.customPhotoUri)
                .putString(AppSettings.PREF_WP_SCALE_MODE, activeBg.wpScaleMode)
                .putFloat(AppSettings.PREF_WP_ZOOM, activeBg.wpZoom)
                .putInt(AppSettings.PREF_WP_OFFSET_X, activeBg.wpOffsetX)
                .putInt(AppSettings.PREF_WP_OFFSET_Y, activeBg.wpOffsetY)
                .apply()
        }
    }

    companion object {
        @Volatile
        private var instance: LauncherCacheRepository? = null

        fun getInstance(context: Context): LauncherCacheRepository {
            return instance ?: synchronized(this) {
                instance ?: LauncherCacheRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
