// Important instructions:
// - Keep all SQLite operations strictly parameterized via Room annotations and bounded via automatic pruning.

package shree.tvhome.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface LauncherCacheDao {

    @Query("SELECT * FROM backdrop_configs WHERE isActive = 1 ORDER BY updatedAtMs DESC LIMIT 1")
    fun getActiveBackdropConfig(): BackgroundConfigEntity?

    @Query("SELECT * FROM backdrop_configs WHERE cacheKey = :cacheKey LIMIT 1")
    fun getBackdropConfigByKey(cacheKey: String): BackgroundConfigEntity?

    @Query("SELECT * FROM backdrop_configs ORDER BY isActive DESC, updatedAtMs DESC")
    fun getAllBackdropConfigs(): List<BackgroundConfigEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertBackdropConfig(config: BackgroundConfigEntity)

    @Query("UPDATE backdrop_configs SET isActive = 0 WHERE isActive = 1")
    fun clearActiveBackdropFlags()

    @Query(
        "DELETE FROM backdrop_configs WHERE cacheKey NOT IN (" +
            "SELECT cacheKey FROM backdrop_configs ORDER BY isActive DESC, updatedAtMs DESC LIMIT :keepCount" +
            ")"
    )
    fun trimOldBackdropConfigs(keepCount: Int)

    @Transaction
    fun saveActiveBackdropConfig(config: BackgroundConfigEntity, keepCount: Int = 16) {
        clearActiveBackdropFlags()
        upsertBackdropConfig(config.copy(isActive = true))
        trimOldBackdropConfigs(keepCount)
    }

    @Query("SELECT * FROM user_presets ORDER BY isCustom DESC, isSelected DESC, lastUsedAtMs DESC")
    fun getAllUserPresets(): List<UserPresetEntity>

    @Query("SELECT * FROM user_presets WHERE isSelected = 1 ORDER BY lastUsedAtMs DESC LIMIT 1")
    fun getSelectedPreset(): UserPresetEntity?

    @Query("SELECT * FROM user_presets WHERE presetKey = :presetKey LIMIT 1")
    fun getPresetByKey(presetKey: String): UserPresetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertPreset(preset: UserPresetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertPresets(presets: List<UserPresetEntity>)

    @Query("UPDATE user_presets SET isSelected = 0 WHERE isSelected = 1")
    fun clearSelectedPresets()

    @Query("DELETE FROM user_presets WHERE presetKey = :presetKey AND isCustom = 1")
    fun deleteCustomPresetByKey(presetKey: String)

    @Transaction
    fun markPresetSelected(preset: UserPresetEntity) {
        clearSelectedPresets()
        val existing = getPresetByKey(preset.presetKey)
        val nextCount = (existing?.useCount ?: preset.useCount) + 1
        upsertPreset(
            preset.copy(
                isSelected = true,
                useCount = nextCount,
                lastUsedAtMs = System.currentTimeMillis()
            )
        )
    }
}
