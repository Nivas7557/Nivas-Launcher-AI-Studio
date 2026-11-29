// Important instructions:
// - Persist both curated mood presets and user-saved preset snapshots with full style metadata for offline recall.

package shree.tvhome.core.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_presets")
data class UserPresetEntity(
    @PrimaryKey val presetKey: String,
    val title: String,
    val subtitle: String,
    val glyphKey: String,
    val tileTheme: String,
    val accentKey: String,
    val accentColor: Int,
    val motionKey: String,
    val sceneKey: String,
    val clockStyle: String,
    val tileSize: String,
    val tileShape: String,
    val nameplateMode: String,
    val panelWidthPct: Int,
    val customPhotoUri: String?,
    val isCustom: Boolean,
    val isSelected: Boolean,
    val useCount: Int,
    val lastUsedAtMs: Long
)
