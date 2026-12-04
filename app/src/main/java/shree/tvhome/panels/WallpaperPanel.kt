// Important instructions:
// - Read smart modes and live scenes directly from LiveBackdrop (single source of truth).
// - Support focus live preview with click-to-commit and in-place photo control updates (zero panel rebuilds or removeAllViews).
package shree.tvhome.panels

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.LiveBackdrop
import shree.tvhome.core.Themes
import shree.tvhome.design.VectorGlyphDesign

object WallpaperPanel {
    // Builds smart modes, live scenes, persistent custom photo controls (toggled in-place), and zoom/pan pills.
    fun build(
        ctx: Context,
        panel: LinearLayout,
        settings: AppSettings,
        onLiveUpdate: () -> Unit,
        onPickNewImage: () -> Unit,
        onDone: () -> Unit
    ): PanelSurfaceKit.PanelLifecycle {
        panel.clipChildren = false
        panel.clipToPadding = false
        val gapH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.008f, minDp = 4, maxDp = 12, horizontal = true)
        val gapV = LayoutMetrics.dynamicSpace(ctx, ratio = 0.008f, minDp = 4, maxDp = 10, horizontal = false)
        val smartCardH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.080f, minDp = 52, maxDp = 68, horizontal = false)
        val sceneCardH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.074f, minDp = 48, maxDp = 64, horizontal = false)
        val pillH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.056f, minDp = 36, maxDp = 48, horizontal = false)

        var savedWallpaper = settings.prefs.getString(AppSettings.PREF_WALLPAPER, null)
        var savedMode = settings.liveWallpaperMode
        var currentHasCustom = savedWallpaper != null
        var currentSelectedMode = savedMode

        val selectableCards = ArrayList<Triple<String, LinearLayout, IntArray>>()
        val refreshSelectableCards = {
            selectableCards.forEach { (key, card, colors) ->
                val isSel = !currentHasCustom && currentSelectedMode == key
                card.background = cardBg(ctx, card.hasFocus(), isSel, colors, settings.accentColor)
                card.findViewWithTag<View>("sel_check")?.visibility = if (isSel) View.VISIBLE else View.GONE
                PanelSurfaceKit.markPreferredFocus(card, isSel)
            }
        }

        lateinit var pickCard: LinearLayout
        lateinit var photoControlsBox: LinearLayout
        lateinit var syncPhotoSection: () -> Unit

        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "SMART DYNAMIC MODES")
        LiveBackdrop.SMART_MODES.chunked(2).forEach { modePair ->
            val autoRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
            }
            modePair.forEachIndexed { idx, spec ->
                val badgeIcon = if (spec.key == LiveBackdrop.MODE_SMART) "sparkle" else "clock"
                val card = makeVisualCard(
                    ctx, settings, badgeIcon, spec.name, spec.subtitle,
                    spec.swatch,
                    !currentHasCustom && currentSelectedMode == spec.key,
                    onFocusPreview = {
                        settings.prefs.edit().remove(AppSettings.PREF_WALLPAPER).apply()
                        settings.liveWallpaperMode = spec.key
                        onLiveUpdate()
                    }
                ) {
                    savedWallpaper = null
                    savedMode = spec.key
                    currentHasCustom = false
                    currentSelectedMode = spec.key
                    settings.prefs.edit().remove(AppSettings.PREF_WALLPAPER).apply()
                    settings.liveWallpaperMode = spec.key
                    onLiveUpdate()
                    refreshSelectableCards()
                    syncPhotoSection()
                }
                selectableCards.add(Triple(spec.key, card, spec.swatch))
                autoRow.addView(
                    card,
                    LinearLayout.LayoutParams(0, smartCardH, 1f).apply {
                        if (idx < modePair.lastIndex) rightMargin = gapH
                    }
                )
            }
            panel.addView(autoRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })
        }

        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "LIVE CANVAS SCENES")
        LiveBackdrop.SCENES.chunked(2).forEach { scenePair ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
            }
            scenePair.forEachIndexed { idx, spec ->
                val sel = !currentHasCustom && currentSelectedMode == spec.key
                val glyph = when (spec.key) {
                    LiveBackdrop.MODE_MORNING -> "sparkle"
                    LiveBackdrop.MODE_PASTEL -> "bolt"
                    LiveBackdrop.MODE_SUNSET -> "sun"
                    LiveBackdrop.MODE_AQUA -> "tv"
                    LiveBackdrop.MODE_RAIN -> "wifi"
                    else -> "moon"
                }
                val card = makeVisualCard(
                    ctx, settings, glyph, spec.name,
                    spec.particleKind, spec.swatch, sel,
                    onFocusPreview = {
                        settings.prefs.edit().remove(AppSettings.PREF_WALLPAPER).apply()
                        settings.liveWallpaperMode = spec.key
                        onLiveUpdate()
                    }
                ) {
                    savedWallpaper = null
                    savedMode = spec.key
                    currentHasCustom = false
                    currentSelectedMode = spec.key
                    settings.prefs.edit().remove(AppSettings.PREF_WALLPAPER).apply()
                    settings.liveWallpaperMode = spec.key
                    onLiveUpdate()
                    refreshSelectableCards()
                    syncPhotoSection()
                }
                selectableCards.add(Triple(spec.key, card, spec.swatch))
                val p = LinearLayout.LayoutParams(0, sceneCardH, 1f).apply {
                    if (idx < scenePair.lastIndex) rightMargin = gapH
                }
                row.addView(card, p)
            }
            panel.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })
        }

        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "CUSTOM GALLERY PHOTO")
        val pickCardColors = intArrayOf(Color.argb(95, 58, 128, 225), Color.argb(65, 32, 62, 138))
        pickCard = makeVisualCard(
            ctx, settings, "image", "Choose Photo",
            settings.wpScaleMode,
            pickCardColors,
            currentHasCustom
        ) {
            onPickNewImage()
        }
        panel.addView(pickCard, LinearLayout.LayoutParams(-1, sceneCardH).apply { bottomMargin = gapV })

        // Persistent container for photo calibration controls, toggled cleanly in-place without rebuilding views.
        photoControlsBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            visibility = if (currentHasCustom) View.VISIBLE else View.GONE
        }

        val auraCardColors = intArrayOf(Color.argb(95, 42, 162, 225), Color.argb(55, 28, 52, 108))
        lateinit var auraCard: LinearLayout
        auraCard = makeVisualCard(
            ctx, settings, if (settings.photoWeatherAura) "sparkle" else "eye",
            "Weather Aura",
            if (settings.photoWeatherAura) "Active • Dynamic Sky" else "Paused",
            auraCardColors,
            settings.photoWeatherAura
        ) {
            settings.photoWeatherAura = !settings.photoWeatherAura
            onLiveUpdate()
            syncPhotoSection()
        }
        photoControlsBox.addView(auraCard, LinearLayout.LayoutParams(-1, sceneCardH).apply { bottomMargin = gapV })

        PanelSurfaceKit.addSectionHeader(ctx, photoControlsBox, settings, "PHOTO FIT & ZOOM")
        val fitFillPills = addPillRow(ctx, photoControlsBox, settings, pillH, gapH, listOf("Fit", "Fill")) { idx ->
            settings.wpScaleMode = if (idx == 0) "fit" else "width"
            onLiveUpdate()
            syncPhotoSection()
        }
        addPillRow(ctx, photoControlsBox, settings, pillH, gapH, listOf("Zoom -", "Reset", "Zoom +")) { idx ->
            var z = settings.wpZoom
            z = when (idx) {
                0 -> maxOf(1.0f, z - 0.1f)
                1 -> 1.08f
                else -> minOf(2.2f, z + 0.1f)
            }
            settings.wpZoom = z
            onLiveUpdate()
        }
        addPillRow(ctx, photoControlsBox, settings, pillH, gapH, listOf("◀", "▲", "▼", "▶")) { idx ->
            var ox = settings.wpOffsetX
            var oy = settings.wpOffsetY
            val step = LayoutMetrics.dynamicSpace(ctx, ratio = 0.02f, minDp = 16, maxDp = 32, horizontal = true)
            when (idx) {
                0 -> ox -= step
                1 -> oy -= step
                2 -> oy += step
                else -> ox += step
            }
            settings.wpOffsetX = ox
            settings.wpOffsetY = oy
            onLiveUpdate()
        }
        panel.addView(photoControlsBox, LinearLayout.LayoutParams(-1, -2))

        syncPhotoSection = {
            val customActive = currentHasCustom
            photoControlsBox.visibility = if (customActive) View.VISIBLE else View.GONE
            pickCard.findViewWithTag<TextView>("card_sub")?.text = settings.wpScaleMode
            pickCard.findViewWithTag<View>("sel_check")?.visibility = if (customActive) View.VISIBLE else View.GONE
            pickCard.background = cardBg(ctx, pickCard.hasFocus(), customActive, pickCardColors, settings.accentColor)

            val auraOn = settings.photoWeatherAura
            val auraStyle = PanelSurfaceKit.resolveIconBadgeStyle(if (auraOn) "sparkle" else "eye", settings.accentColor)
            auraCard.findViewWithTag<VectorGlyphDesign>("card_glyph")?.setIcon(auraStyle.glyphKey, auraStyle.primary, auraStyle.secondary)
            auraCard.findViewWithTag<TextView>("card_sub")?.text = if (auraOn) "Active • Dynamic Sky" else "Paused"
            auraCard.findViewWithTag<View>("sel_check")?.visibility = if (auraOn) View.VISIBLE else View.GONE
            auraCard.background = cardBg(ctx, auraCard.hasFocus(), auraOn, auraCardColors, settings.accentColor)

            val normalText = Themes.getPrimaryTextColor(settings.tileColor)
            val activeText = Themes.getActiveGlassTextColor(settings.tileColor, secondary = false)
            val scaleMode = settings.wpScaleMode
            fitFillPills.forEachIndexed { i, tv ->
                val sel = (i == 0 && scaleMode == "fit") || (i == 1 && scaleMode == "width")
                tv.tag = sel
                tv.background = pillBg(ctx, tv.hasFocus(), sel, settings.accentColor, settings.tileColor)
                tv.setTextColor(if (tv.hasFocus() || sel) activeText else normalText)
            }
        }
        syncPhotoSection()

        val activeCol = Themes.getActiveGlassTextColor(settings.tileColor, secondary = false)
        val donePill = TextView(ctx).apply {
            text = "✓  Apply & Back"
            textSize = 12.6f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(activeCol)
            Themes.applyCrispTextShadow(this, settings.tileColor)
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            background = pillBg(ctx, false, true, settings.accentColor, settings.tileColor)
            setOnFocusChangeListener { v, f ->
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.03f, 7f)
                v.background = pillBg(ctx, f, true, settings.accentColor, settings.tileColor)
            }
            setOnClickListener { onDone() }
        }
        panel.addView(donePill, LinearLayout.LayoutParams(-1, pillH).apply {
            topMargin = gapV
            bottomMargin = gapV * 3
        })

        val revertUncommittedIfNeeded = {
            val nowWp = settings.prefs.getString(AppSettings.PREF_WALLPAPER, null)
            if (nowWp != savedWallpaper || settings.liveWallpaperMode != savedMode) {
                if (savedWallpaper != null) {
                    settings.prefs.edit().putString(AppSettings.PREF_WALLPAPER, savedWallpaper).apply()
                } else {
                    settings.prefs.edit().remove(AppSettings.PREF_WALLPAPER).apply()
                }
                settings.liveWallpaperMode = savedMode
                onLiveUpdate()
            }
        }

        panel.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { revertUncommittedIfNeeded() }
        })

        return PanelSurfaceKit.PanelLifecycle(
            onActivated = {
                savedWallpaper = settings.prefs.getString(AppSettings.PREF_WALLPAPER, null)
                savedMode = settings.liveWallpaperMode
                currentHasCustom = savedWallpaper != null
                currentSelectedMode = savedMode
                refreshSelectableCards()
                syncPhotoSection()
            },
            onDeactivated = {
                revertUncommittedIfNeeded()
            },
            findPreferredFocus = {
                if (currentHasCustom) pickCard
                else selectableCards.find { it.first == currentSelectedMode }?.second
                    ?: selectableCards.firstOrNull()?.second
            }
        )
    }

    // Creates a gradient scene/mode card with colorful VectorGlyphDesign badge and click-to-commit support.
    private fun makeVisualCard(
        ctx: Context,
        settings: AppSettings,
        glyphKey: String,
        title: String,
        sub: String,
        gradColors: IntArray,
        selected: Boolean,
        onFocusPreview: (() -> Unit)? = null,
        onClick: () -> Unit
    ) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val padH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.009f, minDp = 8, maxDp = 12, horizontal = true)
        val padV = LayoutMetrics.dynamicSpace(ctx, ratio = 0.008f, minDp = 5, maxDp = 9, horizontal = false)
        setPadding(padH, padV, padH, padV)
        isFocusable = true
        isClickable = true
        background = cardBg(ctx, false, selected, gradColors, settings.accentColor)
        setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.03f, 7f)
            if (f) onFocusPreview?.invoke()
            v.background = cardBg(ctx, f, findViewWithTag<View>("sel_check")?.visibility == View.VISIBLE, gradColors, settings.accentColor)
        }
        setOnClickListener { onClick() }

        val badgeSize = LayoutMetrics.dynamicSpace(ctx, ratio = 0.025f, minDp = 24, maxDp = 30, horizontal = true)
        val glyphSize = (badgeSize * 0.56f).toInt().coerceAtLeast(LayoutMetrics.dp(ctx, 13))
        val badgeStyle = PanelSurfaceKit.resolveIconBadgeStyle(glyphKey, settings.accentColor)
        val iconBadge = FrameLayout(ctx).apply {
            background = PanelSurfaceKit.glassBadgeBg(ctx, badgeStyle.primary, badgeStyle.secondary, cornerRadiusDp = 7f)
            addView(
                VectorGlyphDesign(ctx, badgeStyle.glyphKey, badgeStyle.primary, badgeStyle.secondary).apply {
                    tag = "card_glyph"
                },
                FrameLayout.LayoutParams(glyphSize, glyphSize, Gravity.CENTER)
            )
        }
        addView(iconBadge, LinearLayout.LayoutParams(badgeSize, badgeSize).apply {
            rightMargin = LayoutMetrics.dp(ctx, 8)
        })

        val mid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        mid.addView(TextView(ctx).apply {
            text = title
            textSize = 11.6f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            Themes.applyImageTextShadow(this)
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        mid.addView(TextView(ctx).apply {
            tag = "card_sub"
            text = sub
            textSize = 10.0f
            setTextColor(Color.argb(242, 245, 250, 255))
            Themes.applyImageTextShadow(this)
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        addView(mid, LinearLayout.LayoutParams(0, -2, 1f))
        addView(TextView(ctx).apply {
            tag = "sel_check"
            text = "✓"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            Themes.applyImageTextShadow(this)
            visibility = if (selected) View.VISIBLE else View.GONE
        })
    }

    // Adds a horizontal row of proportional adjustment pills (Fit/Fill, Zoom, Pan) and returns the pill TextViews.
    private fun addPillRow(
        ctx: Context,
        panel: LinearLayout,
        settings: AppSettings,
        pillH: Int,
        gapH: Int,
        labels: List<String>,
        onClick: (Int) -> Unit
    ): List<TextView> {
        val gapV = LayoutMetrics.dynamicSpace(ctx, ratio = 0.008f, minDp = 4, maxDp = 10, horizontal = false)
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        val normalText = Themes.getPrimaryTextColor(settings.tileColor)
        val activeText = Themes.getActiveGlassTextColor(settings.tileColor, secondary = false)
        val created = ArrayList<TextView>(labels.size)
        labels.forEachIndexed { i, txt ->
            val pill = TextView(ctx).apply {
                tag = false
                text = txt
                textSize = 11.4f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(normalText)
                Themes.applyCrispTextShadow(this, settings.tileColor)
                gravity = Gravity.CENTER
                isFocusable = true
                isClickable = true
                background = pillBg(ctx, false, false, settings.accentColor, settings.tileColor)
                setOnFocusChangeListener { v, f ->
                    val sel = v.tag as? Boolean ?: false
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 6f)
                    v.background = pillBg(ctx, f, sel, settings.accentColor, settings.tileColor)
                    setTextColor(if (f || sel) activeText else normalText)
                }
                setOnClickListener { onClick(i) }
            }
            created.add(pill)
            row.addView(pill, LinearLayout.LayoutParams(0, pillH, 1f).apply {
                if (i < labels.lastIndex) rightMargin = gapH
            })
        }
        panel.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })
        return created
    }

    private fun cardBg(ctx: Context, focused: Boolean, selected: Boolean, colors: IntArray, accent: Int): PanelSurfaceKit.CrystalGlassDrawable {
        val topAlpha = if (focused || selected) 138 else 86
        val botAlpha = if (focused || selected) 98 else 56
        val tinted = if (colors.size >= 2) {
            colors.mapIndexed { idx, c ->
                val a = if (idx == 0) topAlpha else botAlpha
                LayoutMetrics.withAlpha(c, a)
            }.toIntArray()
        } else {
            val baseCol = colors.firstOrNull() ?: accent
            intArrayOf(LayoutMetrics.withAlpha(baseCol, topAlpha), LayoutMetrics.withAlpha(baseCol, botAlpha))
        }
        return PanelSurfaceKit.crystalGlassBg(
            ctx = ctx,
            fillColors = tinted,
            accent = accent,
            focused = focused || selected,
            cornerRadiusDp = 14f,
            rimTopAlpha = if (focused) 215 else if (selected) 168 else 108,
            rimBottomAlpha = if (focused) 92 else 34,
            strokeDp = if (focused) 1.45f else 0.95f
        )
    }

    private fun pillBg(ctx: Context, focused: Boolean, selected: Boolean, accent: Int, themeKey: String) =
        PanelSurfaceKit.glassCardBg(ctx, accent, focused || selected, themeKey)
}
