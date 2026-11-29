// Important instructions:
// - Zero-dependency native Android SQLiteOpenHelper with WAL journaling, parameterized '?' SQL queries, and bounded pruning.
// - Never interpolate untrusted strings into SQL; always bind parameters safely via ContentValues and selectionArgs.

package shree.tvhome.core.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class LauncherCacheDbHelper private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
        // Hard-cap WAL journal size at 64 KB so long-term launcher usage never accumulates disk bloat.
        try {
            db.rawQuery("PRAGMA journal_size_limit = 65536", null).close()
        } catch (_: Exception) {}
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TBL_BACKDROPS (
                cacheKey TEXT PRIMARY KEY NOT NULL,
                requestedMode TEXT NOT NULL,
                effectiveMode TEXT NOT NULL,
                renderStyle TEXT NOT NULL,
                skyColor0 INTEGER NOT NULL,
                skyColor1 INTEGER NOT NULL,
                skyColor2 INTEGER NOT NULL,
                primaryGlow0 INTEGER NOT NULL,
                primaryGlow1 INTEGER NOT NULL,
                primaryGlow2 INTEGER NOT NULL,
                secondaryGlow0 INTEGER NOT NULL,
                secondaryGlow1 INTEGER NOT NULL,
                secondaryGlow2 INTEGER NOT NULL,
                accentColor INTEGER NOT NULL,
                weatherCode INTEGER NOT NULL,
                customPhotoUri TEXT,
                wpScaleMode TEXT NOT NULL,
                wpZoom REAL NOT NULL,
                wpOffsetX INTEGER NOT NULL,
                wpOffsetY INTEGER NOT NULL,
                photoWeatherAura INTEGER NOT NULL,
                sampledWidth INTEGER NOT NULL,
                sampledHeight INTEGER NOT NULL,
                inSampleSize INTEGER NOT NULL,
                isActive INTEGER NOT NULL,
                updatedAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_backdrops_active_time ON $TBL_BACKDROPS (isActive, updatedAtMs)"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TBL_PRESETS (
                presetKey TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                subtitle TEXT NOT NULL,
                glyphKey TEXT NOT NULL,
                tileTheme TEXT NOT NULL,
                accentKey TEXT NOT NULL,
                accentColor INTEGER NOT NULL,
                motionKey TEXT NOT NULL,
                sceneKey TEXT NOT NULL,
                clockStyle TEXT NOT NULL,
                tileSize TEXT NOT NULL,
                tileShape TEXT NOT NULL,
                nameplateMode TEXT NOT NULL,
                panelWidthPct INTEGER NOT NULL,
                customPhotoUri TEXT,
                isCustom INTEGER NOT NULL,
                isSelected INTEGER NOT NULL,
                useCount INTEGER NOT NULL,
                lastUsedAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_presets_order ON $TBL_PRESETS (isCustom, isSelected, lastUsedAtMs)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TBL_BACKDROPS")
        db.execSQL("DROP TABLE IF EXISTS $TBL_PRESETS")
        onCreate(db)
    }

    fun getActiveBackdropConfig(): BackgroundConfigEntity? {
        readableDatabase.rawQuery(
            "SELECT * FROM $TBL_BACKDROPS WHERE isActive = 1 ORDER BY updatedAtMs DESC LIMIT 1",
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) readBackdrop(cursor) else null
        }
    }

    fun getBackdropConfigByKey(cacheKey: String): BackgroundConfigEntity? {
        readableDatabase.rawQuery(
            "SELECT * FROM $TBL_BACKDROPS WHERE cacheKey = ? LIMIT 1",
            arrayOf(cacheKey)
        ).use { cursor ->
            return if (cursor.moveToFirst()) readBackdrop(cursor) else null
        }
    }

    private var writeOpsSinceCheckpoint = 0

    fun saveActiveBackdropConfig(config: BackgroundConfigEntity, keepCount: Int = 8) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val clearValues = ContentValues(1).apply { put("isActive", 0) }
            db.update(TBL_BACKDROPS, clearValues, "isActive = ?", arrayOf("1"))

            db.insertWithOnConflict(
                TBL_BACKDROPS,
                null,
                toBackdropValues(config.copy(isActive = true)),
                SQLiteDatabase.CONFLICT_REPLACE
            )

            db.execSQL(
                "DELETE FROM $TBL_BACKDROPS WHERE cacheKey NOT IN (" +
                    "SELECT cacheKey FROM $TBL_BACKDROPS ORDER BY isActive DESC, updatedAtMs DESC LIMIT ?" +
                    ")",
                arrayOf(keepCount.coerceAtLeast(1).toString())
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (++writeOpsSinceCheckpoint >= 12) {
            writeOpsSinceCheckpoint = 0
            checkpointWal(db)
        }
    }

    fun getAllUserPresets(): List<UserPresetEntity> {
        val list = ArrayList<UserPresetEntity>()
        readableDatabase.rawQuery(
            "SELECT * FROM $TBL_PRESETS ORDER BY isCustom DESC, isSelected DESC, lastUsedAtMs DESC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(readPreset(cursor))
            }
        }
        return list
    }

    fun getSelectedPreset(): UserPresetEntity? {
        readableDatabase.rawQuery(
            "SELECT * FROM $TBL_PRESETS WHERE isSelected = 1 ORDER BY lastUsedAtMs DESC LIMIT 1",
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) readPreset(cursor) else null
        }
    }

    fun getPresetByKey(presetKey: String): UserPresetEntity? {
        readableDatabase.rawQuery(
            "SELECT * FROM $TBL_PRESETS WHERE presetKey = ? LIMIT 1",
            arrayOf(presetKey)
        ).use { cursor ->
            return if (cursor.moveToFirst()) readPreset(cursor) else null
        }
    }

    fun upsertPresets(presets: List<UserPresetEntity>) {
        if (presets.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (preset in presets) {
                db.insertWithOnConflict(
                    TBL_PRESETS,
                    null,
                    toPresetValues(preset),
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun markPresetSelected(preset: UserPresetEntity) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val clearValues = ContentValues(1).apply { put("isSelected", 0) }
            db.update(TBL_PRESETS, clearValues, "isSelected = ?", arrayOf("1"))

            val existing = getPresetByKey(preset.presetKey)
            val nextCount = (existing?.useCount ?: preset.useCount) + 1
            val updated = preset.copy(
                isSelected = true,
                useCount = nextCount,
                lastUsedAtMs = System.currentTimeMillis()
            )
            db.insertWithOnConflict(
                TBL_PRESETS,
                null,
                toPresetValues(updated),
                SQLiteDatabase.CONFLICT_REPLACE
            )
            if (updated.isCustom) {
                db.execSQL(
                    "DELETE FROM $TBL_PRESETS WHERE isCustom = 1 AND isSelected = 0 AND presetKey NOT IN (" +
                        "SELECT presetKey FROM $TBL_PRESETS WHERE isCustom = 1 ORDER BY isSelected DESC, lastUsedAtMs DESC LIMIT ?" +
                        ")",
                    arrayOf(MAX_CUSTOM_PRESETS.toString())
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun deleteCustomPresetByKey(presetKey: String) {
        writableDatabase.delete(
            TBL_PRESETS,
            "presetKey = ? AND isCustom = 1",
            arrayOf(presetKey)
        )
    }

    // Truncates WAL journal and vacuums free pages whenever database footprint exceeds maxBytes.
    fun compactStorage(context: Context, maxBytes: Long = 192L * 1024L) {
        try {
            val db = writableDatabase
            checkpointWal(db)
            val dbFile = context.getDatabasePath(DB_NAME)
            val walFile = java.io.File("${dbFile.path}-wal")
            val shmFile = java.io.File("${dbFile.path}-shm")
            val totalBytes = dbFile.length() + walFile.length() + shmFile.length()
            if (totalBytes > maxBytes) {
                db.execSQL("VACUUM")
                checkpointWal(db)
            }
        } catch (_: Exception) {}
    }

    private fun checkpointWal(db: SQLiteDatabase) {
        try {
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { }
        } catch (_: Exception) {}
    }

    private fun toBackdropValues(c: BackgroundConfigEntity): ContentValues = ContentValues(26).apply {
        put("cacheKey", c.cacheKey)
        put("requestedMode", c.requestedMode)
        put("effectiveMode", c.effectiveMode)
        put("renderStyle", c.renderStyle)
        put("skyColor0", c.skyColor0)
        put("skyColor1", c.skyColor1)
        put("skyColor2", c.skyColor2)
        put("primaryGlow0", c.primaryGlow0)
        put("primaryGlow1", c.primaryGlow1)
        put("primaryGlow2", c.primaryGlow2)
        put("secondaryGlow0", c.secondaryGlow0)
        put("secondaryGlow1", c.secondaryGlow1)
        put("secondaryGlow2", c.secondaryGlow2)
        put("accentColor", c.accentColor)
        put("weatherCode", c.weatherCode)
        put("customPhotoUri", c.customPhotoUri)
        put("wpScaleMode", c.wpScaleMode)
        put("wpZoom", c.wpZoom)
        put("wpOffsetX", c.wpOffsetX)
        put("wpOffsetY", c.wpOffsetY)
        put("photoWeatherAura", if (c.photoWeatherAura) 1 else 0)
        put("sampledWidth", c.sampledWidth)
        put("sampledHeight", c.sampledHeight)
        put("inSampleSize", c.inSampleSize)
        put("isActive", if (c.isActive) 1 else 0)
        put("updatedAtMs", c.updatedAtMs)
    }

    private fun readBackdrop(cursor: Cursor): BackgroundConfigEntity = BackgroundConfigEntity(
        cacheKey = cursor.getString(cursor.getColumnIndexOrThrow("cacheKey")),
        requestedMode = cursor.getString(cursor.getColumnIndexOrThrow("requestedMode")),
        effectiveMode = cursor.getString(cursor.getColumnIndexOrThrow("effectiveMode")),
        renderStyle = cursor.getString(cursor.getColumnIndexOrThrow("renderStyle")),
        skyColor0 = cursor.getInt(cursor.getColumnIndexOrThrow("skyColor0")),
        skyColor1 = cursor.getInt(cursor.getColumnIndexOrThrow("skyColor1")),
        skyColor2 = cursor.getInt(cursor.getColumnIndexOrThrow("skyColor2")),
        primaryGlow0 = cursor.getInt(cursor.getColumnIndexOrThrow("primaryGlow0")),
        primaryGlow1 = cursor.getInt(cursor.getColumnIndexOrThrow("primaryGlow1")),
        primaryGlow2 = cursor.getInt(cursor.getColumnIndexOrThrow("primaryGlow2")),
        secondaryGlow0 = cursor.getInt(cursor.getColumnIndexOrThrow("secondaryGlow0")),
        secondaryGlow1 = cursor.getInt(cursor.getColumnIndexOrThrow("secondaryGlow1")),
        secondaryGlow2 = cursor.getInt(cursor.getColumnIndexOrThrow("secondaryGlow2")),
        accentColor = cursor.getInt(cursor.getColumnIndexOrThrow("accentColor")),
        weatherCode = cursor.getInt(cursor.getColumnIndexOrThrow("weatherCode")),
        customPhotoUri = cursor.getString(cursor.getColumnIndexOrThrow("customPhotoUri")),
        wpScaleMode = cursor.getString(cursor.getColumnIndexOrThrow("wpScaleMode")),
        wpZoom = cursor.getFloat(cursor.getColumnIndexOrThrow("wpZoom")),
        wpOffsetX = cursor.getInt(cursor.getColumnIndexOrThrow("wpOffsetX")),
        wpOffsetY = cursor.getInt(cursor.getColumnIndexOrThrow("wpOffsetY")),
        photoWeatherAura = cursor.getInt(cursor.getColumnIndexOrThrow("photoWeatherAura")) != 0,
        sampledWidth = cursor.getInt(cursor.getColumnIndexOrThrow("sampledWidth")),
        sampledHeight = cursor.getInt(cursor.getColumnIndexOrThrow("sampledHeight")),
        inSampleSize = cursor.getInt(cursor.getColumnIndexOrThrow("inSampleSize")),
        isActive = cursor.getInt(cursor.getColumnIndexOrThrow("isActive")) != 0,
        updatedAtMs = cursor.getLong(cursor.getColumnIndexOrThrow("updatedAtMs"))
    )

    private fun toPresetValues(p: UserPresetEntity): ContentValues = ContentValues(19).apply {
        put("presetKey", p.presetKey)
        put("title", p.title)
        put("subtitle", p.subtitle)
        put("glyphKey", p.glyphKey)
        put("tileTheme", p.tileTheme)
        put("accentKey", p.accentKey)
        put("accentColor", p.accentColor)
        put("motionKey", p.motionKey)
        put("sceneKey", p.sceneKey)
        put("clockStyle", p.clockStyle)
        put("tileSize", p.tileSize)
        put("tileShape", p.tileShape)
        put("nameplateMode", p.nameplateMode)
        put("panelWidthPct", p.panelWidthPct)
        put("customPhotoUri", p.customPhotoUri)
        put("isCustom", if (p.isCustom) 1 else 0)
        put("isSelected", if (p.isSelected) 1 else 0)
        put("useCount", p.useCount)
        put("lastUsedAtMs", p.lastUsedAtMs)
    }

    private fun readPreset(cursor: Cursor): UserPresetEntity = UserPresetEntity(
        presetKey = cursor.getString(cursor.getColumnIndexOrThrow("presetKey")),
        title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
        subtitle = cursor.getString(cursor.getColumnIndexOrThrow("subtitle")),
        glyphKey = cursor.getString(cursor.getColumnIndexOrThrow("glyphKey")),
        tileTheme = cursor.getString(cursor.getColumnIndexOrThrow("tileTheme")),
        accentKey = cursor.getString(cursor.getColumnIndexOrThrow("accentKey")),
        accentColor = cursor.getInt(cursor.getColumnIndexOrThrow("accentColor")),
        motionKey = cursor.getString(cursor.getColumnIndexOrThrow("motionKey")),
        sceneKey = cursor.getString(cursor.getColumnIndexOrThrow("sceneKey")),
        clockStyle = cursor.getString(cursor.getColumnIndexOrThrow("clockStyle")),
        tileSize = cursor.getString(cursor.getColumnIndexOrThrow("tileSize")),
        tileShape = cursor.getString(cursor.getColumnIndexOrThrow("tileShape")),
        nameplateMode = cursor.getString(cursor.getColumnIndexOrThrow("nameplateMode")),
        panelWidthPct = cursor.getInt(cursor.getColumnIndexOrThrow("panelWidthPct")),
        customPhotoUri = cursor.getString(cursor.getColumnIndexOrThrow("customPhotoUri")),
        isCustom = cursor.getInt(cursor.getColumnIndexOrThrow("isCustom")) != 0,
        isSelected = cursor.getInt(cursor.getColumnIndexOrThrow("isSelected")) != 0,
        useCount = cursor.getInt(cursor.getColumnIndexOrThrow("useCount")),
        lastUsedAtMs = cursor.getLong(cursor.getColumnIndexOrThrow("lastUsedAtMs"))
    )

    companion object {
        private const val DB_NAME = "tvhome_cache.db"
        private const val DB_VERSION = 1
        private const val TBL_BACKDROPS = "backdrop_configs"
        private const val TBL_PRESETS = "user_presets"
        private const val MAX_CUSTOM_PRESETS = 20

        @Volatile
        private var instance: LauncherCacheDbHelper? = null

        fun getInstance(context: Context): LauncherCacheDbHelper {
            return instance ?: synchronized(this) {
                instance ?: LauncherCacheDbHelper(context.applicationContext).also { instance = it }
            }
        }
    }
}
