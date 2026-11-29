// Important instructions:
// - Define 6 curated mood presets with layered scenic mini previews and adaptive column count based on side panel width.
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
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import shree.tvhome.core.db.LauncherCacheRepository
import shree.tvhome.core.db.UserPresetEntity
import shree.tvhome.design.VectorGlyphDesign
import shree.tvhome.panels.PanelSurfaceKit
import java.util.concurrent.CopyOnWriteArrayList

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
        MoodPreset("velvet_cinema", "sun", "Velvet Cinema", "Warm Sunset • Silk", "sunset", "ember", "silk", LiveBackdrop.MODE_SUNSET),
        MoodPreset("aurora_zen", "sparkle", "Aurora Zen", "Emerald • Levitate", "emerald", "aurora", "levitate", LiveBackdrop.MODE_MORNING),
        MoodPreset("neon_cosmos", "bolt", "Neon Cosmos", "Cyber • Jelly", "cyber", "orchid", "jelly", LiveBackdrop.MODE_PASTEL),
        MoodPreset("abyssal_lagoon", "tv", "Abyssal Rays", "Ocean • Flip 3D", "ocean", "lagoon", "flip3d", LiveBackdrop.MODE_AQUA),
        MoodPreset("royal_eclipse", "moon", "Royal Eclipse", "Obsidian • Solar", "obsidian", "solar", "silk", LiveBackdrop.MODE_COSMOS),
        MoodPreset("crystal_monsoon", "wifi", "Crystal Mist", "Frosted • Elastic", "crystal", "meadow", "elastic", LiveBackdrop.MODE_RAIN)
    )

    // Computes adaptive column count from actual side panel width so cards never cramp.
    fun computeDynamicColumns(ctx: Context, panelWidthPct: Int, minCardWidthDp: Int, maxCols: Int): Int {
        val screenW = ctx.resources.displayMetrics.widthPixels
        val panelPx = maxOf(LayoutMetrics.dp(ctx, Themes.PANEL_MIN_WIDTH_DP), (screenW * (panelWidthPct / 100f)).toInt())
        val usablePx = (panelPx * 0.88f).toInt()
        val minItemPx = LayoutMetrics.dp(ctx, minCardWidthDp).coerceAtLeast(1)
        return (usablePx / minItemPx).coerceIn(minOf(2, maxCols), maxCols)
    }

    // Builds an adaptive grid of scenic mood preset cards with live focus preview and commit persistence.
    fun buildPresetCards(
        ctx: Context,
        settings: AppSettings,
        onLiveRefresh: () -> Unit,
        onPresetCommitted: (MoodPreset) -> Unit = {}
    ): LinearLayout {
        val cacheRepo = LauncherCacheRepository.getInstance(ctx)
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        var committedTheme = settings.tileColor
        var committedAccent = settings.accentColor
        var committedAccentName = settings.accentName
        var committedMotion = settings.motionStyle
        var committedScene = settings.liveWallpaperMode

        val cardUpdaters = CopyOnWriteArrayList<() -> Unit>()
        val refreshAllCards: () -> Unit = {
            for (updater in cardUpdaters) updater()
        }
        settings.addStyleListener(refreshAllCards)

        val cols = computeDynamicColumns(ctx, settings.panelWidthPct, minCardWidthDp = 114, maxCols = 2)
        val hGap = LayoutMetrics.dynamicSpace(ctx, ratio = 0.008f, minDp = 5, maxDp = 12, horizontal = true)
        val vGap = LayoutMetrics.dynamicSpace(ctx, ratio = 0.008f, minDp = 5, maxDp = 10, horizontal = false)
        val cardPadH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.008f, minDp = 6, maxDp = 11, horizontal = true)
        val cardPadV = LayoutMetrics.dynamicSpace(ctx, ratio = 0.008f, minDp = 6, maxDp = 11, horizontal = false)
        val previewH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.052f, minDp = 32, maxDp = 46, horizontal = false)

        val rows = PRESETS.chunked(cols)
        rows.forEachIndexed { rowIdx, rowItems ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
            }

            rowItems.forEachIndexed { colIdx, preset ->
                val presetAccent = Themes.getAccentByName(preset.accentKey)
                val presetAccentSpec = Themes.getAccentSpec(presetAccent, preset.accentKey)
                val presetScene = LiveBackdrop.getScene(preset.sceneKey)
                val accentSec = presetAccentSpec.gradientColors.lastOrNull() ?: presetAccent

                val miniPreview = object : View(ctx) {
                    private val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG)
                    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(185, 255, 255, 255) }
                    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = LayoutMetrics.dpF(context, 1f)
                        color = Color.argb(110, 255, 255, 255)
                    }
                    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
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
                        cornerR = LayoutMetrics.dpF(context, 9f)
                        rect.set(0f, 0f, w, h)
                        clipPath.reset()
                        clipPath.addRoundRect(rect, cornerR, cornerR, Path.Direction.CW)

                        skyPaint.shader = LinearGradient(
                            0f, 0f, w, h,
                            presetScene.skyColors, null, Shader.TileMode.CLAMP
                        )
                        orbPaint.shader = RadialGradient(
                            w * 0.76f, h * 0.28f, w * 0.45f,
                            presetScene.primaryGlowColors, null, Shader.TileMode.CLAMP
                        )
                        wavePaint.shader = LinearGradient(
                            0f, h * 0.48f, w, h,
                            intArrayOf(
                                LayoutMetrics.withAlpha(presetAccentSpec.color, 130),
                                LayoutMetrics.withAlpha(accentSec, 95)
                            ),
                            null, Shader.TileMode.CLAMP
                        )
                        wavePath.reset()
                        wavePath.moveTo(0f, h * 0.64f)
                        wavePath.cubicTo(w * 0.30f, h * 0.42f, w * 0.68f, h * 0.80f, w, h * 0.56f)
                        wavePath.lineTo(w, h)
                        wavePath.lineTo(0f, h)
                        wavePath.close()

                        val barH = h * 0.22f
                        barRect.set(w * 0.14f, h - barH - LayoutMetrics.dpF(context, 3f), w * 0.86f, h - LayoutMetrics.dpF(context, 3f))
                        barPaint.shader = LinearGradient(
                            barRect.left, 0f, barRect.right, 0f,
                            presetAccentSpec.gradientColors, null, Shader.TileMode.CLAMP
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
                        canvas.drawCircle(w * 0.18f, h * 0.26f, LayoutMetrics.dpF(context, 1.4f), starPaint)
                        canvas.drawCircle(w * 0.34f, h * 0.18f, LayoutMetrics.dpF(context, 1.0f), starPaint)
                        canvas.drawCircle(w * 0.56f, h * 0.28f, LayoutMetrics.dpF(context, 1.3f), starPaint)
                        canvas.drawRoundRect(barRect, cornerR, cornerR, barPaint)
                        canvas.restoreToCount(save)

                        canvas.drawRoundRect(rect, cornerR, cornerR, rimPaint)
                        labelPaint.textSize = LayoutMetrics.dpF(context, 8.2f)
                        val ty = (h * 0.42f) - ((labelPaint.descent() + labelPaint.ascent()) / 2f)
                        canvas.drawText(presetScene.name, w / 2f, ty, labelPaint)
                    }
                }

                val badgeSize = LayoutMetrics.dp(ctx, 20)
                val glyphSize = LayoutMetrics.dp(ctx, 12)
                val glyphBadge = FrameLayout(ctx).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(LayoutMetrics.withAlpha(presetAccent, 56))
                        setStroke(LayoutMetrics.dp(ctx, 1), LayoutMetrics.withAlpha(presetAccent, 150))
                    }
                    addView(
                        VectorGlyphDesign(ctx, preset.glyph, presetAccent, accentSec),
                        FrameLayout.LayoutParams(glyphSize, glyphSize, Gravity.CENTER)
                    )
                }

                val titleTv = TextView(ctx).apply {
                    text = preset.title
                    textSize = 9.4f
                    typeface = Typeface.DEFAULT_BOLD
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.END
                }
                val subTv = TextView(ctx).apply {
                    text = preset.subtitle
                    textSize = 7.6f
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.END
                }
                val textCol = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(titleTv)
                    addView(subTv)
                }
                val footerRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(glyphBadge, LinearLayout.LayoutParams(badgeSize, badgeSize).apply { rightMargin = LayoutMetrics.dp(ctx, 6) })
                    addView(textCol, LinearLayout.LayoutParams(0, -2, 1f))
                }

                val card = LinearLayout(ctx).apply {
                    tag = "preset_${preset.key}"
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(cardPadH, cardPadV, cardPadH, cardPadV)
                    isFocusable = true
                    isClickable = true
                    addView(miniPreview, LinearLayout.LayoutParams(-1, previewH).apply {
                        bottomMargin = vGap / 2
                    })
                    addView(footerRow, LinearLayout.LayoutParams(-1, -2))
                }

                val isThisPresetActive = {
                    settings.tileColor == preset.tileTheme &&
                        settings.accentName.equals(preset.accentKey, ignoreCase = true) &&
                        settings.motionStyle == preset.motionKey &&
                        settings.liveWallpaperMode == preset.sceneKey
                }

                val syncCard: () -> Unit = {
                    val active = card.hasFocus() || isThisPresetActive()
                    card.background = PanelSurfaceKit.glassCardBg(
                        ctx,
                        if (active) presetAccent else settings.accentColor,
                        active,
                        settings.tileColor
                    )
                    val titleCol = if (active) {
                        Themes.getAdaptiveTextColor(intArrayOf(presetAccent), secondary = false)
                    } else {
                        Themes.getPrimaryTextColor(settings.tileColor)
                    }
                    val subCol = if (active) {
                        Themes.getAdaptiveTextColor(intArrayOf(presetAccent), secondary = true)
                    } else {
                        Themes.getSecondaryTextColor(settings.tileColor)
                    }
                    titleTv.setTextColor(titleCol)
                    subTv.setTextColor(subCol)
                    miniPreview.invalidate()
                }
                cardUpdaters.add(syncCard)
                syncCard()

                // Preview on focus; restore committed values if focus exits without clicking.
                card.setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 4f)
                    if (f) {
                        applyPreset(settings, preset)
                        onLiveRefresh()
                    } else if (
                        settings.liveWallpaperMode != committedScene ||
                        settings.tileColor != committedTheme ||
                        settings.accentColor != committedAccent ||
                        settings.motionStyle != committedMotion
                    ) {
                        settings.tileColor = committedTheme
                        settings.accentColor = committedAccent
                        settings.accentName = committedAccentName
                        settings.motionStyle = committedMotion
                        settings.liveWallpaperMode = committedScene
                        onLiveRefresh()
                    }
                    syncCard()
                }

                // Permanently apply all preset properties, record in Room cache, and sync every panel & trigger card.
                card.setOnClickListener {
                    applyPreset(settings, preset)
                    cacheRepo.markPresetSelectedAsync(preset, settings)
                    committedTheme = settings.tileColor
                    committedAccent = settings.accentColor
                    committedAccentName = settings.accentName
                    committedMotion = settings.motionStyle
                    committedScene = settings.liveWallpaperMode
                    onPresetCommitted(preset)
                    onLiveRefresh()
                    refreshAllCards()
                    Toast.makeText(ctx, "${preset.title} Mood Applied", Toast.LENGTH_SHORT).show()
                }

                card.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {}
                    override fun onViewDetachedFromWindow(v: View) {
                        cardUpdaters.remove(syncCard)
                        if (cardUpdaters.isEmpty()) settings.removeStyleListener(refreshAllCards)
                    }
                })
                row.addView(card, LinearLayout.LayoutParams(0, -2, 1f).apply {
                    if (colIdx < rowItems.lastIndex) rightMargin = hGap
                })
            }
            container.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                if (rowIdx < rows.lastIndex) bottomMargin = vGap
            })
        }

        // Cached Custom Presets strip & quick snapshot save action backed by Room SQLite.
        val customListContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        lateinit var reloadCustomPresets: () -> Unit
        reloadCustomPresets = {
            cacheRepo.loadCustomPresetsAsync { customPresets ->
                if (!container.isAttachedToWindow) return@loadCustomPresetsAsync
                customListContainer.removeAllViews()
                customPresets.take(4).forEach { entity ->
                    val actionRow = PanelSurfaceKit.makeActionRow(
                        ctx = ctx,
                        settings = settings,
                        icon = entity.glyphKey,
                        title = entity.title,
                        sub = "${entity.subtitle} • Saved Offline",
                        trailingText = if (cacheRepo.getSelectedPresetKeyFast() == entity.presetKey) "Active" else "Apply"
                    ) {
                        applyCustomEntity(settings, entity)
                        cacheRepo.selectCustomPresetAsync(entity)
                        committedTheme = settings.tileColor
                        committedAccent = settings.accentColor
                        committedAccentName = settings.accentName
                        committedMotion = settings.motionStyle
                        committedScene = settings.liveWallpaperMode
                        onPresetCommitted(
                            MoodPreset(
                                key = entity.presetKey,
                                glyph = entity.glyphKey,
                                title = entity.title,
                                subtitle = entity.subtitle,
                                tileTheme = entity.tileTheme,
                                accentKey = entity.accentKey,
                                motionKey = entity.motionKey,
                                sceneKey = entity.sceneKey
                            )
                        )
                        onLiveRefresh()
                        Toast.makeText(ctx, "${entity.title} Loaded", Toast.LENGTH_SHORT).show()
                    }
                    actionRow.setOnLongClickListener {
                        cacheRepo.deleteCustomPresetAsync(entity.presetKey) {
                            Toast.makeText(ctx, "Removed ${entity.title}", Toast.LENGTH_SHORT).show()
                            reloadCustomPresets()
                        }
                        true
                    }
                    customListContainer.addView(
                        actionRow,
                        LinearLayout.LayoutParams(-1, -2).apply { topMargin = vGap }
                    )
                }
            }
        }

        val saveLookRow = PanelSurfaceKit.makeActionRow(
            ctx = ctx,
            settings = settings,
            icon = "sparkle",
            title = "Save Current Look Offline",
            sub = "Cache backdrop, theme & clock preset in Room",
            trailingText = "Save"
        ) {
            val themeLabel = Themes.getTheme(settings.tileColor).name
            cacheRepo.saveCurrentAsCustomPresetAsync("$themeLabel Custom", settings) { saved ->
                Toast.makeText(ctx, "Saved ${saved.title} offline", Toast.LENGTH_SHORT).show()
                reloadCustomPresets()
            }
        }
        container.addView(saveLookRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = vGap })
        container.addView(customListContainer, LinearLayout.LayoutParams(-1, -2))
        container.post { reloadCustomPresets() }

        return container
    }

    // Applies all visual tokens defined by a MoodPreset to AppSettings.
    private fun applyPreset(settings: AppSettings, preset: MoodPreset) {
        val accentSpec = Themes.getAccentSpec(Themes.getAccentByName(preset.accentKey), preset.accentKey)
        settings.prefs.edit().remove(AppSettings.PREF_WALLPAPER).apply()
        settings.liveWallpaperMode = preset.sceneKey
        settings.motionStyle = preset.motionKey
        settings.accentName = accentSpec.label
        settings.accentColor = accentSpec.color
        settings.tileColor = preset.tileTheme
    }

    // Restores a full user-saved preset entity from Room cache cleanly for offline switching.
    private fun applyCustomEntity(settings: AppSettings, entity: UserPresetEntity) {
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
}
