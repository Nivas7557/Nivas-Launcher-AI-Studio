// Important instructions:
// - Store compact scalar backdrop parameters and sampled bitmap metadata in SQLite for offline restore and low RAM usage.
// - Never persist raw Shader or Bitmap objects directly in memory or database rows.

package shree.tvhome.core.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "backdrop_configs")
data class BackgroundConfigEntity(
    @PrimaryKey val cacheKey: String,
    val requestedMode: String,
    val effectiveMode: String,
    val renderStyle: String,
    val skyColor0: Int,
    val skyColor1: Int,
    val skyColor2: Int,
    val primaryGlow0: Int,
    val primaryGlow1: Int,
    val primaryGlow2: Int,
    val secondaryGlow0: Int,
    val secondaryGlow1: Int,
    val secondaryGlow2: Int,
    val accentColor: Int,
    val weatherCode: Int,
    val customPhotoUri: String?,
    val wpScaleMode: String,
    val wpZoom: Float,
    val wpOffsetX: Int,
    val wpOffsetY: Int,
    val photoWeatherAura: Boolean,
    val sampledWidth: Int,
    val sampledHeight: Int,
    val inSampleSize: Int,
    val isActive: Boolean,
    val updatedAtMs: Long
) {
    fun skyColorsArray(): IntArray = intArrayOf(skyColor0, skyColor1, skyColor2)

    fun primaryGlowArray(): IntArray = intArrayOf(primaryGlow0, primaryGlow1, primaryGlow2, 0)

    fun secondaryGlowArray(): IntArray = intArrayOf(secondaryGlow0, secondaryGlow1, secondaryGlow2, 0)
}
