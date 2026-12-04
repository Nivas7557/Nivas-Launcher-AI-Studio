// Important instructions:
// - Define 6 curated mood presets with layered scenic mini previews and reusable helpers for inline Mood sub-menu strips.
// - Cache all preview shaders/paths outside onDraw for zero GC pressure and instant focus/click updates.

package shree.tvhome.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import shree.tvhome.core.db.UserPresetEntity

object MoodPresets {

    data class MoodPreset(
        val key: String,
        val glyph: String,
        val title: String,
        val subtitle: String,
        val tileTheme: String,
        val accentKey: String,
        val motionKey: String,
        val sceneKey: String
    )

    // Six curated mood presets harmonized with Themes, LiveBackdrop scenes, and multi-stop Accents.
    val PRESETS: List<MoodPreset> = listOf(
        MoodPreset("velvet_cinema", "sun", "Velvet Cinema", "Sunset • Silk", "sunset", "ember", "silk", LiveBackdrop.MODE_SUNSET),
        MoodPreset("aurora_zen", "sparkle", "Aurora Zen", "Emerald • Float", "emerald", "aurora", "levitate", LiveBackdrop.MODE_MORNING),
        MoodPreset("neon_cosmos", "bolt", "Neon Cosmos", "Cyber • Jelly", "cyber", "orchid", "jelly", LiveBackdrop.MODE_PASTEL),
        MoodPreset("abyssal_lagoon", "tv", "Abyssal Rays", "Ocean • 3D Flip", "ocean", "lagoon", "flip3d", LiveBackdrop.MODE_AQUA),
        MoodPreset("royal_eclipse", "moon", "Royal Eclipse", "Obsidian • Gold", "obsidian", "solar", "silk", LiveBackdrop.MODE_COSMOS),
        MoodPreset("crystal_monsoon", "wifi", "Crystal Mist", "Ice • Elastic", "crystal", "meadow", "elastic", LiveBackdrop.MODE_RAIN)
    )

    // Computes adaptive column count from actual side panel width so cards never cramp.
    fun computeDynamicColumns(ctx: Context, panelWidthPct: Int, minCardWidthDp: Int, maxCols: Int): Int {
        val screenW = ctx.resources.displayMetrics.widthPixels
        val panelPx = maxOf(LayoutMetrics.dp(ctx, Themes.PANEL_MIN_WIDTH_DP), (screenW * (panelWidthPct / 100f)).toInt())
        val usablePx = (panelPx * 0.88f).toInt()
        val minItemPx = LayoutMetrics.dp(ctx, minCardWidthDp).coerceAtLeast(1)
        return (usablePx / minItemPx).coerceIn(minOf(2, maxCols), maxCols)
    }

    // Returns the matched curated mood preset key or null when using a custom mix.
    fun findMatchingPreset(settings: AppSettings): MoodPreset? {
        return PRESETS.find { preset ->
            settings.tileColor == preset.tileTheme &&
                settings.accentName.equals(preset.accentKey, ignoreCase = true) &&
                settings.motionStyle == preset.motionKey &&
                settings.liveWallpaperMode == preset.sceneKey
        }
    }

    // Applies all visual tokens defined by a MoodPreset to AppSettings.
    fun applyPreset(settings: AppSettings, preset: MoodPreset) {
        val accentSpec = Themes.getAccentSpec(Themes.getAccentByName(preset.accentKey), preset.accentKey)
        settings.prefs.edit().remove(AppSettings.PREF_WALLPAPER).apply()
        settings.liveWallpaperMode = preset.sceneKey
        settings.motionStyle = preset.motionKey
        settings.accentName = accentSpec.label
        settings.accentColor = accentSpec.color
        settings.tileColor = preset.tileTheme
    }

    // Restores a full user-saved preset entity from native SQLite cache cleanly for offline switching.
    fun applyCustomEntity(settings: AppSettings, entity: UserPresetEntity) {
        val editor = settings.prefs.edit()
        if (!entity.customPhotoUri.isNullOrBlank()) {
            editor.putString(AppSettings.PREF_WALLPAPER, entity.customPhotoUri)
        } else {
            editor.remove(AppSettings.PREF_WALLPAPER)
        }
        editor.apply()
        settings.liveWallpaperMode = entity.sceneKey
        settings.motionStyle = entity.motionKey
        settings.accentName = entity.accentKey
        settings.accentColor = entity.accentColor
        settings.tileColor = entity.tileTheme
        settings.clockStyle = entity.clockStyle
        settings.tileSize = entity.tileSize
        settings.tileShape = entity.tileShape
        settings.nameplateMode = entity.nameplateMode
        settings.panelWidthPct = entity.panelWidthPct
    }

    // Creates a lightweight zero-allocation scenic preview view for any scene + accent pair.
    fun createScenicPreviewView(
        ctx: Context,
        sceneKey: String,
        accentKey: String,
        overlayTitle: String = ""
    ): View {
        val accentColor = Themes.getAccentByName(accentKey)
        val accentSpec = Themes.getAccentSpec(accentColor, accentKey)
        val scene = LiveBackdrop.getScene(sceneKey)
        val accentSec = accentSpec.gradientColors.lastOrNull() ?: accentColor

        return object : View(ctx) {
            private val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 255, 255, 255) }
            private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = LayoutMetrics.dpF(context, 1f)
                color = Color.argb(120, 255, 255, 255)
            }
            private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            private val rect = RectF()
            private val barRect = RectF()
            private val wavePath = Path()
            private val clipPath = Path()
            private var cornerR = 0f
            private var cachedW = -1f
            private var cachedH = -1f

            private fun ensureCachedArt(w: Float, h: Float) {
                if (w == cachedW && h == cachedH) return
                cachedW = w
                cachedH = h
                cornerR = LayoutMetrics.dpF(context, 8f)
                rect.set(0f, 0f, w, h)
                clipPath.reset()
                clipPath.addRoundRect(rect, cornerR, cornerR, Path.Direction.CW)

                skyPaint.shader = LinearGradient(0f, 0f, w, h, scene.skyColors, null, Shader.TileMode.CLAMP)
                orbPaint.shader = RadialGradient(
                    w * 0.74f, h * 0.28f, maxOf(w, h) * 0.45f,
                    scene.primaryGlowColors, null, Shader.TileMode.CLAMP
                )
                wavePaint.shader = LinearGradient(
                    0f, h * 0.48f, w, h,
                    intArrayOf(
                        LayoutMetrics.withAlpha(accentSpec.color, 138),
                        LayoutMetrics.withAlpha(accentSec, 102)
                    ),
                    null, Shader.TileMode.CLAMP
                )
                wavePath.reset()
                wavePath.moveTo(0f, h * 0.65f)
                wavePath.cubicTo(w * 0.30f, h * 0.40f, w * 0.68f, h * 0.82f, w, h * 0.56f)
                wavePath.lineTo(w, h)
                wavePath.lineTo(0f, h)
                wavePath.close()

                val barH = h * 0.20f
                barRect.set(w * 0.16f, h - barH - LayoutMetrics.dpF(context, 3f), w * 0.84f, h - LayoutMetrics.dpF(context, 3f))
                barPaint.shader = LinearGradient(
                    barRect.left, 0f, barRect.right, 0f,
                    accentSpec.gradientColors, null, Shader.TileMode.CLAMP
                )
            }

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 0f || h <= 0f) return
                ensureCachedArt(w, h)

                val save = canvas.save()
                canvas.clipPath(clipPath)
                canvas.drawRect(rect, skyPaint)
                canvas.drawRect(rect, orbPaint)
                canvas.drawPath(wavePath, wavePaint)
                canvas.drawCircle(w * 0.18f, h * 0.26f, LayoutMetrics.dpF(context, 1.3f), starPaint)
                canvas.drawCircle(w * 0.36f, h * 0.19f, LayoutMetrics.dpF(context, 1.0f), starPaint)
                canvas.drawCircle(w * 0.56f, h * 0.28f, LayoutMetrics.dpF(context, 1.2f), starPaint)
                canvas.drawRoundRect(barRect, cornerR, cornerR, barPaint)
                canvas.restoreToCount(save)

                canvas.drawRoundRect(rect, cornerR, cornerR, rimPaint)
                if (overlayTitle.isNotEmpty()) {
                    val fontPx = LayoutMetrics.fontPx(context, LayoutMetrics.TypeRole.MICRO)
                    val textCol = Themes.getAdaptiveTextColor(scene.skyColors, secondary = false, accentColor = accentColor, backdropOverride = scene.skyColors)
                    val haloCol = Themes.getContrastHaloColor(null, textCol, scene.skyColors)
                    labelPaint.textSize = fontPx
                    labelPaint.color = textCol
                    haloPaint.textSize = fontPx
                    haloPaint.color = haloCol
                    haloPaint.strokeWidth = LayoutMetrics.dpF(context, 2.6f)
                    val ty = (h * 0.42f) - ((labelPaint.descent() + labelPaint.ascent()) / 2f)
                    canvas.drawText(overlayTitle, w / 2f, ty, haloPaint)
                    canvas.drawText(overlayTitle, w / 2f, ty, labelPaint)
                }
            }
        }
    }
}
