// Important instructions:
// - Render single-row horizontal sub-menus with crisp proportional chips, mood mini-cards, and smooth horizontal centering.
// - Never reload or rebuild views on width change; support Left/Right movement and clean Up/Down parent exit.

package shree.tvhome.panels

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.MoodPresets
import shree.tvhome.core.Themes
import shree.tvhome.core.db.LauncherCacheRepository
import shree.tvhome.design.VectorGlyphDesign
import java.util.WeakHashMap

object InlineStyleSubMenus {

    // Stores Up/Down exit handlers per sub-menu without requiring XML resource IDs.
    private val exitHandlers = WeakHashMap<ViewGroup, (Int) -> Boolean>()

    fun registerExitHandler(subMenu: ViewGroup, handler: (Int) -> Boolean) {
        exitHandlers[subMenu] = handler
    }

    fun dispatchExit(subMenu: ViewGroup, direction: Int): Boolean {
        return exitHandlers[subMenu]?.invoke(direction) ?: false
    }

    // Creates a glass sub-menu box with a subtle Left/Right instruction label and single-row horizontal strip.
    fun createContainer(ctx: Context, settings: AppSettings): LinearLayout =
        LinearLayout(ctx).apply {
            tag = "inline_sub_menu"
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            clipChildren = false
            clipToPadding = false
            val padH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.008f, minDp = 6, maxDp = 10, horizontal = true)
            val padV = LayoutMetrics.dynamicSpace(ctx, ratio = 0.006f, minDp = 4, maxDp = 8, horizontal = false)
            setPadding(padH, padV, padH, padV)
            val syncContainerBg = {
                val panelCols = Themes.getGlassPanelColors(settings.tileColor, settings.accentColor, elevated = false)
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(LayoutMetrics.withAlpha(panelCols.first(), 168), LayoutMetrics.withAlpha(panelCols.last(), 138))
                ).apply {
                    cornerRadius = LayoutMetrics.dpF(ctx, 14f)
                    setStroke(LayoutMetrics.dp(ctx, 1), LayoutMetrics.withAlpha(settings.accentColor, 145))
                }
            }
            syncContainerBg()
            settings.addStyleListener(syncContainerBg)
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(syncContainerBg) }
            })
            addView(TextView(ctx).apply {
                text = "◄  Left / Right to preview • Click to apply • Up / Down to exit  ►"
                textSize = 7.6f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Themes.getSecondaryTextColor(settings.tileColor))
                setPadding(0, 0, 0, padV / 2)
            }, LinearLayout.LayoutParams(-1, -2))
        }

    // Builds a single horizontal row of proportional option chips (wraps smoothly to horizontal scroll when 4+ items exist).
    fun populateOptionChips(
        ctx: Context,
        box: LinearLayout,
        settings: AppSettings,
        options: List<Pair<String, String>>,
        optH: Int,
        gapH: Int,
        getCommitted: () -> String,
        getCurrent: () -> String,
        onPreview: (String) -> Unit,
        onCommit: (String) -> Unit
    ): () -> View? {
        val useEqualFill = options.size <= 3
        val hScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = useEqualFill
            clipChildren = false
            clipToPadding = false
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val minChipW = LayoutMetrics.dp(ctx, Themes.MIN_TEXT_CHIP_DP)
        val buttons = ArrayList<Pair<String, TextView>>()
        val refreshButtons = {
            val cur = getCurrent()
            buttons.forEach { (k, tv) ->
                val active = tv.hasFocus() || k == cur
                tv.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor)
                tv.setTextColor(
                    if (active) Themes.getAdaptiveTextColor(intArrayOf(settings.accentColor))
                    else Themes.getPrimaryTextColor(settings.tileColor)
                )
            }
        }

        options.forEachIndexed { idx, (key, label) ->
            val tv = TextView(ctx).apply {
                text = label
                textSize = 9.2f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                minWidth = minChipW
                val chipPad = LayoutMetrics.dynamicSpace(ctx, ratio = 0.010f, minDp = 8, maxDp = 14, horizontal = true)
                setPadding(chipPad, 0, chipPad, 0)
                isFocusable = true
                isClickable = true
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 4f)
                    if (f) {
                        hScroll.post {
                            hScroll.smoothScrollTo(maxOf(0, v.left - (hScroll.width - v.width) / 2), 0)
                        }
                        onPreview(key)
                    } else if (getCurrent() != getCommitted()) {
                        onPreview(getCommitted())
                    }
                    refreshButtons()
                }
                setOnClickListener {
                    onCommit(key)
                    refreshButtons()
                }
            }
            buttons.add(key to tv)
            val lp = if (useEqualFill) {
                LinearLayout.LayoutParams(0, optH, 1f)
            } else {
                LinearLayout.LayoutParams(-2, optH)
            }
            if (idx < options.lastIndex) lp.rightMargin = gapH
            row.addView(tv, lp)
        }
        hScroll.addView(row)
        box.addView(hScroll, LinearLayout.LayoutParams(-1, -2))
        refreshButtons()

        return {
            val savedKey = getCommitted()
            val target = buttons.find { it.first == savedKey }?.second ?: buttons.firstOrNull()?.second
            if (target != null) {
                hScroll.post {
                    hScroll.smoothScrollTo(maxOf(0, target.left - (hScroll.width - target.width) / 2), 0)
                }
            }
            target
        }
    }

    // Builds an inline horizontal scrollable sub-menu of Mood Presets + Save Current Look + offline SQLite custom presets.
    fun populateMoodPresets(
        ctx: Context,
        box: LinearLayout,
        settings: AppSettings,
        gapH: Int,
        getCommittedState: () -> Array<Any>,
        onCommitBaseline: () -> Unit,
        onRestoreBaseline: () -> Unit,
        onLiveRefresh: () -> Unit
    ): Pair<() -> Unit, () -> View?> {
        val cacheRepo = LauncherCacheRepository.getInstance(ctx)
        val hScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipChildren = false
            clipToPadding = false
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val cardW = LayoutMetrics.dynamicSpace(ctx, ratio = 0.115f, minDp = 104, maxDp = 136, horizontal = true)
        val previewH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.044f, minDp = 30, maxDp = 42, horizontal = false)
        val cardPadH = LayoutMetrics.dp(ctx, 7)
        val cardPadV = LayoutMetrics.dp(ctx, 6)
        val cards = ArrayList<Triple<String, LinearLayout, () -> Unit>>()

        lateinit var rebuildAllItems: () -> Unit
        rebuildAllItems = {
            row.removeAllViews()
            cards.clear()

            fun appendMoodCard(
                key: String,
                glyph: String,
                title: String,
                subtitle: String,
                tileTheme: String,
                accentKey: String,
                motionKey: String,
                sceneKey: String,
                onApply: () -> Unit,
                onLongClick: (() -> Boolean)? = null
            ) {
                val pAccent = Themes.getAccentByName(accentKey)
                val pAccentSpec = Themes.getAccentSpec(pAccent, accentKey)
                val pAccentSec = pAccentSpec.gradientColors.lastOrNull() ?: pAccent
                val previewArt = MoodPresets.createScenicPreviewView(ctx, sceneKey, accentKey)

                val badgeSz = LayoutMetrics.dp(ctx, 18)
                val glyphSz = LayoutMetrics.dp(ctx, 10)
                val badge = FrameLayout(ctx).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(LayoutMetrics.withAlpha(pAccent, 56))
                        setStroke(LayoutMetrics.dp(ctx, 1), LayoutMetrics.withAlpha(pAccent, 150))
                    }
                    addView(
                        VectorGlyphDesign(ctx, glyph, pAccent, pAccentSec),
                        FrameLayout.LayoutParams(glyphSz, glyphSz, Gravity.CENTER)
                    )
                }

                val titleTv = TextView(ctx).apply {
                    text = title
                    textSize = 9.0f
                    typeface = Typeface.DEFAULT_BOLD
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.END
                }
                val subTv = TextView(ctx).apply {
                    text = subtitle
                    textSize = 7.2f
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.END
                }
                val textCol = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(titleTv)
                    addView(subTv)
                }
                val metaRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(badge, LinearLayout.LayoutParams(badgeSz, badgeSz).apply { rightMargin = LayoutMetrics.dp(ctx, 5) })
                    addView(textCol, LinearLayout.LayoutParams(0, -2, 1f))
                }

                val card = LinearLayout(ctx).apply {
                    tag = "mood_chip_$key"
                    orientation = LinearLayout.VERTICAL
                    setPadding(cardPadH, cardPadV, cardPadH, cardPadV)
                    isFocusable = true
                    isClickable = true
                    addView(previewArt, LinearLayout.LayoutParams(-1, previewH).apply {
                        bottomMargin = LayoutMetrics.dp(ctx, 5)
                    })
                    addView(metaRow, LinearLayout.LayoutParams(-1, -2))
                }

                val syncVisual: () -> Unit = {
                    val isMatched = settings.tileColor == tileTheme &&
                        settings.accentName.equals(accentKey, ignoreCase = true) &&
                        settings.motionStyle == motionKey &&
                        settings.liveWallpaperMode == sceneKey
                    val active = card.hasFocus() || isMatched
                    card.background = PanelSurfaceKit.glassCardBg(
                        ctx,
                        if (active) pAccent else settings.accentColor,
                        active,
                        settings.tileColor
                    )
                    titleTv.setTextColor(
                        if (active) Themes.getAdaptiveTextColor(intArrayOf(pAccent), secondary = false)
                        else Themes.getPrimaryTextColor(settings.tileColor)
                    )
                    subTv.setTextColor(
                        if (active) Themes.getAdaptiveTextColor(intArrayOf(pAccent), secondary = true)
                        else Themes.getSecondaryTextColor(settings.tileColor)
                    )
                }
                syncVisual()

                card.setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 4f)
                    if (f) {
                        hScroll.post {
                            hScroll.smoothScrollTo(maxOf(0, v.left - (hScroll.width - v.width) / 2), 0)
                        }
                        settings.prefs.edit().remove(AppSettings.PREF_WALLPAPER).apply()
                        settings.liveWallpaperMode = sceneKey
                        settings.motionStyle = motionKey
                        settings.accentName = pAccentSpec.label
                        settings.accentColor = pAccentSpec.color
                        settings.tileColor = tileTheme
                        onLiveRefresh()
                    } else {
                        val baseline = getCommittedState()
                        val bTheme = baseline[0] as String
                        val bAccent = baseline[1] as Int
                        val bAccentName = baseline[2] as String
                        val bMotion = baseline[3] as String
                        val bScene = baseline[4] as String
                        if (settings.tileColor != bTheme ||
                            settings.accentColor != bAccent ||
                            settings.motionStyle != bMotion ||
                            settings.liveWallpaperMode != bScene
                        ) {
                            onRestoreBaseline()
                        }
                        if (bAccentName.isNotEmpty() && settings.accentName != bAccentName && settings.accentColor == bAccent) {
                            settings.accentName = bAccentName
                        }
                    }
                    syncVisual()
                }
                card.setOnClickListener {
                    onApply()
                    cards.forEach { it.third() }
                }
                if (onLongClick != null) {
                    card.setOnLongClickListener { onLongClick() }
                }

                cards.add(Triple(key, card, syncVisual))
                row.addView(card, LinearLayout.LayoutParams(cardW, -2).apply {
                    rightMargin = gapH
                })
            }

            MoodPresets.PRESETS.forEach { preset ->
                appendMoodCard(
                    key = preset.key,
                    glyph = preset.glyph,
                    title = preset.title,
                    subtitle = preset.subtitle,
                    tileTheme = preset.tileTheme,
                    accentKey = preset.accentKey,
                    motionKey = preset.motionKey,
                    sceneKey = preset.sceneKey,
                    onApply = {
                        MoodPresets.applyPreset(settings, preset)
                        cacheRepo.markPresetSelectedAsync(preset, settings)
                        onCommitBaseline()
                        onLiveRefresh()
                        Toast.makeText(ctx, "${preset.title} Mood Applied", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            // Compact inline "Save Current Look" tile inside the horizontal strip.
            val saveCard = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(cardPadH, cardPadV, cardPadH, cardPadV)
                isFocusable = true
                isClickable = true
            }
            val saveIcon = FrameLayout(ctx).apply {
                val sz = LayoutMetrics.dp(ctx, 26)
                val gSz = LayoutMetrics.dp(ctx, 14)
                val st = PanelSurfaceKit.resolveIconBadgeStyle("sparkle", settings.accentColor)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(LayoutMetrics.withAlpha(st.primary, 52))
                    setStroke(LayoutMetrics.dp(ctx, 1), LayoutMetrics.withAlpha(st.primary, 150))
                }
                addView(VectorGlyphDesign(ctx, "sparkle", st.primary, st.secondary), FrameLayout.LayoutParams(gSz, gSz, Gravity.CENTER))
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply { bottomMargin = LayoutMetrics.dp(ctx, 4) }
            }
            val saveTitle = TextView(ctx).apply {
                text = "+ Save Look"
                textSize = 9.0f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            val saveSub = TextView(ctx).apply {
                text = "Save Offline"
                textSize = 7.2f
                gravity = Gravity.CENTER
            }
            saveCard.addView(saveIcon)
            saveCard.addView(saveTitle)
            saveCard.addView(saveSub)

            val syncSaveVisual: () -> Unit = {
                val active = saveCard.hasFocus()
                saveCard.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor)
                saveTitle.setTextColor(
                    if (active) Themes.getAdaptiveTextColor(intArrayOf(settings.accentColor), false)
                    else Themes.getPrimaryTextColor(settings.tileColor)
                )
                saveSub.setTextColor(
                    if (active) Themes.getAdaptiveTextColor(intArrayOf(settings.accentColor), true)
                    else Themes.getSecondaryTextColor(settings.tileColor)
                )
            }
            syncSaveVisual()
            saveCard.setOnFocusChangeListener { v, f ->
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 4f)
                if (f) {
                    hScroll.post { hScroll.smoothScrollTo(maxOf(0, v.left - (hScroll.width - v.width) / 2), 0) }
                }
                syncSaveVisual()
            }
            saveCard.setOnClickListener {
                val themeLabel = Themes.getTheme(settings.tileColor).name
                cacheRepo.saveCurrentAsCustomPresetAsync("$themeLabel Custom", settings) { saved ->
                    Toast.makeText(ctx, "Saved ${saved.title} offline", Toast.LENGTH_SHORT).show()
                    rebuildAllItems()
                }
            }
            cards.add(Triple("_save_look", saveCard, syncSaveVisual))
            row.addView(saveCard, LinearLayout.LayoutParams(cardW, previewH + LayoutMetrics.dp(ctx, 30)).apply {
                rightMargin = gapH
            })

            cacheRepo.loadCustomPresetsAsync { savedList ->
                if (!row.isAttachedToWindow) return@loadCustomPresetsAsync
                savedList.take(4).forEach { entity ->
                    appendMoodCard(
                        key = entity.presetKey,
                        glyph = entity.glyphKey,
                        title = entity.title,
                        subtitle = "Offline • Hold=Del",
                        tileTheme = entity.tileTheme,
                        accentKey = entity.accentKey,
                        motionKey = entity.motionKey,
                        sceneKey = entity.sceneKey,
                        onApply = {
                            MoodPresets.applyCustomEntity(settings, entity)
                            cacheRepo.selectCustomPresetAsync(entity)
                            onCommitBaseline()
                            onLiveRefresh()
                            Toast.makeText(ctx, "${entity.title} Loaded", Toast.LENGTH_SHORT).show()
                        },
                        onLongClick = {
                            cacheRepo.deleteCustomPresetAsync(entity.presetKey) {
                                Toast.makeText(ctx, "Removed ${entity.title}", Toast.LENGTH_SHORT).show()
                                rebuildAllItems()
                            }
                            true
                        }
                    )
                }
            }
        }

        hScroll.addView(row)
        box.addView(hScroll, LinearLayout.LayoutParams(-1, -2))
        rebuildAllItems()

        val syncAll: () -> Unit = { cards.forEach { it.third() } }
        val findActive: () -> View? = {
            val matchedKey = MoodPresets.findMatchingPreset(settings)?.key
            val target = cards.find { it.first == matchedKey }?.second ?: cards.firstOrNull()?.second
            if (target != null) {
                hScroll.post { hScroll.smoothScrollTo(maxOf(0, target.left - (hScroll.width - target.width) / 2), 0) }
            }
            target
        }
        return syncAll to findActive
    }

    // Builds a single horizontal strip of pure circular gradient swatches with auto-focus target lookup.
    fun populateAccentSwatches(
        ctx: Context,
        box: LinearLayout,
        settings: AppSettings,
        optH: Int,
        gapH: Int,
        getCommittedColor: () -> Int,
        getCommittedName: () -> String,
        onCommit: (Int, String) -> Unit
    ): Pair<() -> Unit, () -> View?> {
        val hScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
        }
        val orbSize = optH
        val swatches = ArrayList<Pair<Int, View>>()
        val syncSwatches: () -> Unit = { swatches.forEach { (_, v) -> v.invalidate() } }

        Themes.ACCENTS.forEachIndexed { idx, spec ->
            val swatch = object : View(ctx) {
                private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
                private var lastW = 0
                private var lastH = 0

                override fun onDraw(canvas: Canvas) {
                    val cx = width / 2f
                    val cy = height / 2f
                    val r = minOf(cx, cy) - LayoutMetrics.dpF(context, 2.5f)
                    if (r <= 0f) return
                    if (lastW != width || lastH != height) {
                        lastW = width
                        lastH = height
                        fillPaint.shader = LinearGradient(
                            cx - r, cy - r, cx + r, cy + r,
                            spec.gradientColors, null, Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawCircle(cx, cy, r, fillPaint)
                    val active = hasFocus() || settings.accentColor == spec.color
                    ringPaint.strokeWidth = LayoutMetrics.dpF(context, if (active) 2.4f else 1f)
                    ringPaint.color = if (active) Color.WHITE else Color.argb(120, 255, 255, 255)
                    canvas.drawCircle(cx, cy, r, ringPaint)
                }
            }.apply {
                tag = "accent_${spec.key}"
                isFocusable = true
                isClickable = true
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.12f, 5f)
                    if (f) {
                        hScroll.post { hScroll.smoothScrollTo(maxOf(0, v.left - (hScroll.width - v.width) / 2), 0) }
                        settings.accentColor = spec.color
                        settings.accentName = spec.label
                    } else if (settings.accentColor != getCommittedColor()) {
                        settings.accentColor = getCommittedColor()
                        settings.accentName = getCommittedName()
                    }
                    syncSwatches()
                }
                setOnClickListener {
                    settings.accentColor = spec.color
                    settings.accentName = spec.label
                    onCommit(spec.color, spec.label)
                    syncSwatches()
                }
            }
            swatches.add(spec.color to swatch)
            row.addView(swatch, LinearLayout.LayoutParams(orbSize, orbSize).apply {
                if (idx < Themes.ACCENTS.lastIndex) rightMargin = gapH
            })
        }
        hScroll.addView(row)
        box.addView(hScroll, LinearLayout.LayoutParams(-1, -2))
        val findSaved: () -> View? = {
            val col = getCommittedColor()
            val target = swatches.find { it.first == col }?.second ?: swatches.firstOrNull()?.second
            if (target != null) {
                hScroll.post { hScroll.smoothScrollTo(maxOf(0, target.left - (hScroll.width - target.width) / 2), 0) }
            }
            target
        }
        return syncSwatches to findSaved
    }

    // Builds a single horizontal scrollable strip of motion styles so Left/Right scrolls smoothly across all styles.
    fun populateMotionOptions(
        ctx: Context,
        box: LinearLayout,
        hostDrawer: View,
        settings: AppSettings,
        optH: Int,
        gapH: Int,
        getCommittedMotion: () -> String,
        onCommit: (String) -> Unit
    ): Pair<() -> Unit, () -> View?> {
        val hScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipChildren = false
            clipToPadding = false
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val chipMinW = LayoutMetrics.dp(ctx, Themes.MIN_TEXT_CHIP_DP + 10)
        val buttons = ArrayList<Pair<String, TextView>>()
        val syncButtons: () -> Unit = {
            buttons.forEach { (key, btn) ->
                val active = btn.hasFocus() || settings.motionStyle == key
                btn.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor)
                btn.setTextColor(
                    if (active) Themes.getAdaptiveTextColor(intArrayOf(settings.accentColor))
                    else Themes.getPrimaryTextColor(settings.tileColor)
                )
            }
        }

        AnimationController.STYLES.forEachIndexed { idx, spec ->
            val btn = TextView(ctx).apply {
                tag = "motion_${spec.key}"
                text = spec.label
                textSize = 9.2f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isSingleLine = true
                minWidth = chipMinW
                val pad = LayoutMetrics.dynamicSpace(ctx, ratio = 0.01f, minDp = 8, maxDp = 14, horizontal = true)
                setPadding(pad, 0, pad, 0)
                isFocusable = true
                isClickable = true
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 3f)
                    if (f) {
                        hScroll.post { hScroll.smoothScrollTo(maxOf(0, v.left - (hScroll.width - v.width) / 2), 0) }
                        settings.motionStyle = spec.key
                    } else if (settings.motionStyle != getCommittedMotion()) {
                        settings.motionStyle = getCommittedMotion()
                    }
                    syncButtons()
                }
                setOnClickListener {
                    settings.motionStyle = spec.key
                    AnimationController.playDemoPreview(hostDrawer, spec.key)
                    onCommit(spec.key)
                    syncButtons()
                }
            }
            buttons.add(spec.key to btn)
            row.addView(btn, LinearLayout.LayoutParams(-2, optH).apply {
                if (idx < AnimationController.STYLES.lastIndex) rightMargin = gapH
            })
        }
        hScroll.addView(row)
        box.addView(hScroll, LinearLayout.LayoutParams(-1, -2))
        syncButtons()
        val findSaved: () -> View? = {
            val m = getCommittedMotion()
            val target = buttons.find { it.first == m }?.second ?: buttons.firstOrNull()?.second
            if (target != null) {
                hScroll.post { hScroll.smoothScrollTo(maxOf(0, target.left - (hScroll.width - target.width) / 2), 0) }
            }
            target
        }
        return syncButtons to findSaved
    }

    // Builds a single horizontal scrollable strip of pure glass palette orbs.
    fun populatePaletteOrbs(
        ctx: Context,
        box: LinearLayout,
        settings: AppSettings,
        optH: Int,
        gapH: Int,
        getCommittedTheme: () -> String,
        onCommit: (String) -> Unit
    ): Pair<() -> Unit, () -> View?> {
        val hScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val orbSize = optH
        val orbs = ArrayList<Pair<String, View>>()
        val syncOrbs: () -> Unit = { orbs.forEach { (_, v) -> v.invalidate() } }

        Themes.THEMES.forEachIndexed { idx, theme ->
            val orb = object : View(ctx) {
                private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
                private var lastW = 0
                private var lastH = 0

                override fun onDraw(canvas: Canvas) {
                    val cx = width / 2f
                    val cy = height / 2f
                    val r = minOf(cx, cy) - LayoutMetrics.dpF(context, 2.5f)
                    if (r <= 0f) return
                    if (lastW != width || lastH != height) {
                        lastW = width
                        lastH = height
                        fillPaint.shader = LinearGradient(
                            cx - r, cy - r, cx + r, cy + r,
                            theme.focusedColors, null, Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawCircle(cx, cy, r, fillPaint)
                    val active = hasFocus() || settings.tileColor == theme.key
                    ringPaint.strokeWidth = LayoutMetrics.dpF(context, if (active) 2.4f else 1f)
                    ringPaint.color = if (active) Color.WHITE else Color.argb(125, 255, 255, 255)
                    canvas.drawCircle(cx, cy, r, ringPaint)
                }
            }.apply {
                tag = "theme_${theme.key}"
                isFocusable = true
                isClickable = true
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.12f, 5f)
                    if (f) {
                        hScroll.post { hScroll.smoothScrollTo(maxOf(0, v.left - (hScroll.width - v.width) / 2), 0) }
                        settings.tileColor = theme.key
                    } else if (settings.tileColor != getCommittedTheme()) {
                        settings.tileColor = getCommittedTheme()
                    }
                    syncOrbs()
                }
                setOnClickListener {
                    settings.tileColor = theme.key
                    onCommit(theme.key)
                    syncOrbs()
                }
            }
            orbs.add(theme.key to orb)
            row.addView(orb, LinearLayout.LayoutParams(orbSize, orbSize).apply {
                if (idx < Themes.THEMES.lastIndex) rightMargin = gapH
            })
        }
        hScroll.addView(row)
        box.addView(hScroll, LinearLayout.LayoutParams(-1, -2))
        val findSaved: () -> View? = {
            val t = getCommittedTheme()
            val target = orbs.find { it.first == t }?.second ?: orbs.firstOrNull()?.second
            if (target != null) {
                hScroll.post { hScroll.smoothScrollTo(maxOf(0, target.left - (hScroll.width - target.width) / 2), 0) }
            }
            target
        }
        return syncOrbs to findSaved
    }
}
