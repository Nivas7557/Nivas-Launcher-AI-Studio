// Important instructions:
// - Render single-row horizontal sub-menus with dynamic 2-column preset width, generous unclipped focus padding, batched live previews, and smooth horizontal centering.
// - Never strobe/revert between adjacent sibling focus moves or shake the parent drawer on click.

package shree.tvhome.panels

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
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
import shree.tvhome.design.ContrastTextView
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

    private fun createScrollStrip(ctx: Context, fillViewport: Boolean = false): HorizontalScrollView =
        HorizontalScrollView(ctx).apply {
            isFocusable = false
            isFocusableInTouchMode = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = fillViewport
            clipChildren = false
            clipToPadding = false
            val hPad = LayoutMetrics.dynamicSpace(ctx, ratio = 0.008f, minDp = 8, maxDp = 12, horizontal = true)
            val vPad = LayoutMetrics.dynamicSpace(ctx, ratio = 0.010f, minDp = 7, maxDp = 10, horizontal = false)
            setPadding(hPad, vPad, hPad, vPad)
        }

    private fun centerChildInStrip(hScroll: HorizontalScrollView, target: View, smooth: Boolean) {
        val applyScroll = {
            if (target.isAttachedToWindow && hScroll.width > 0 && target.width > 0) {
                val destX = maxOf(0, target.left - (hScroll.width - target.width) / 2)
                if (smooth) hScroll.smoothScrollTo(destX, 0) else hScroll.scrollTo(destX, 0)
            }
        }
        if (hScroll.width > 0 && target.width > 0) applyScroll() else hScroll.post { applyScroll() }
    }

    // Creates a frosted sub-menu box with crisp Left/Right instructions and strictly clipped rounded frame.
    fun createContainer(ctx: Context, settings: AppSettings): LinearLayout =
        LinearLayout(ctx).apply {
            tag = "inline_sub_menu"
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            clipChildren = true
            clipToPadding = true
            val radiusPx = LayoutMetrics.dpF(ctx, 14f)
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                }
            }
            clipToOutline = true
            val padH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.005f, minDp = 4, maxDp = 6, horizontal = true)
            val padV = LayoutMetrics.dynamicSpace(ctx, ratio = 0.005f, minDp = 5, maxDp = 7, horizontal = false)
            setPadding(padH, padV, padH, padV)

            val hintTv = ContrastTextView(ctx).apply {
                text = "◄  Left/Right preview • OK save • Up/Down close  ►"
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setPadding(LayoutMetrics.dp(ctx, 6), 0, LayoutMetrics.dp(ctx, 6), LayoutMetrics.dp(ctx, 2))
            }

            val syncContainerBg = {
                val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
                val subCols = Themes.getGlassPanelColors(settings.tileColor, settings.accentColor, elevated = false)
                background = PanelSurfaceKit.glassContainerBg(
                    ctx = ctx,
                    themeKey = settings.tileColor,
                    accent = settings.accentColor,
                    cornerRadiusDp = 14f,
                    elevated = false
                )
                hintTv.setTextColor(Themes.getAdaptiveTextColor(subCols, secondary = true, accentColor = settings.accentColor, backdropOverride = drawerBackdrop))
                Themes.applySurfaceTextShadow(hintTv, subCols, backdropOverride = drawerBackdrop)
            }
            syncContainerBg()
            settings.addStyleListener(syncContainerBg)
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(syncContainerBg) }
            })
            addView(hintTv, LinearLayout.LayoutParams(-1, -2))
        }

    // Builds a single horizontal row of proportional option chips without horizontal clipping.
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
        onCommit: (String) -> Unit,
        getDynamicLabel: ((String) -> String)? = null,
        syncRegistry: MutableList<() -> Unit>? = null
    ): () -> View? {
        val useEqualFill = options.size <= 3
        val hScroll = createScrollStrip(ctx, fillViewport = useEqualFill)
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val minChipW = LayoutMetrics.dp(ctx, Themes.MIN_TEXT_CHIP_DP + 6)
        val buttons = ArrayList<Pair<String, ContrastTextView>>()
        val refreshButtons = {
            val cur = getCurrent()
            val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
            val idleCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, active = false, themeKey = settings.tileColor)
            val activeCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, active = true, themeKey = settings.tileColor)
            val idleText = Themes.getAdaptiveTextColor(idleCols, secondary = false, accentColor = settings.accentColor, backdropOverride = drawerBackdrop)
            val activeText = Themes.getAdaptiveTextColor(activeCols, secondary = false, accentColor = settings.accentColor, backdropOverride = drawerBackdrop)
            buttons.forEach { (k, tv) ->
                getDynamicLabel?.let { tv.text = it(k) }
                val active = tv.hasFocus() || k == cur
                val cardCols = if (active) activeCols else idleCols
                tv.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor)
                tv.setTextColor(if (active) activeText else idleText)
                Themes.applySurfaceTextShadow(tv, cardCols, backdropOverride = drawerBackdrop)
            }
        }

        options.forEachIndexed { idx, (key, label) ->
            val tv = ContrastTextView(ctx).apply {
                text = getDynamicLabel?.invoke(key) ?: label
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                minWidth = minChipW
                val chipPad = LayoutMetrics.dynamicSpace(ctx, ratio = 0.011f, minDp = 10, maxDp = 16, horizontal = true)
                setPadding(chipPad, 0, chipPad, 0)
                isFocusable = true
                isClickable = true
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.05f, 6f)
                    if (f) {
                        centerChildInStrip(hScroll, v, smooth = true)
                        if (getCurrent() != key) onPreview(key)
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
        syncRegistry?.add(refreshButtons)

        return {
            val savedKey = getCommitted()
            val target = buttons.find { it.first == savedKey }?.second ?: buttons.firstOrNull()?.second
            if (target != null) centerChildInStrip(hScroll, target, smooth = false)
            target
        }
    }

    // Builds an inline horizontal scrollable sub-menu of Mood Presets (exact 2-card fit) + Save Current Look + offline SQLite presets.
    fun populateMoodPresets(
        ctx: Context,
        box: LinearLayout,
        settings: AppSettings,
        gapH: Int,
        onCommitBaseline: () -> Unit,
        onLiveRefresh: () -> Unit,
        onCommitClose: () -> Unit
    ): Pair<() -> Unit, () -> View?> {
        val cacheRepo = LauncherCacheRepository.getInstance(ctx)
        val hScroll = createScrollStrip(ctx, fillViewport = false)
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val cardGap = maxOf(gapH, hScroll.paddingRight)
        val screenW = ctx.resources.displayMetrics.widthPixels
        val drawerMinW = LayoutMetrics.dp(ctx, Themes.PANEL_MIN_WIDTH_DP)
        val estDrawerW = maxOf(drawerMinW, (screenW * (settings.panelWidthPct / 100f)).toInt())
        val drawerPadH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.014f, minDp = 10, maxDp = 20, horizontal = true)
        val boxPadH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.005f, minDp = 4, maxDp = 6, horizontal = true)
        val estInnerW = (estDrawerW - drawerPadH * 3 - boxPadH * 2 - hScroll.paddingLeft - hScroll.paddingRight)
            .coerceAtLeast(LayoutMetrics.dp(ctx, 150))
        var cardW = ((estInnerW - cardGap) / 2).coerceAtLeast(LayoutMetrics.dp(ctx, 72))

        data class MoodCardEntry(
            val key: String,
            val tileTheme: String,
            val accentKey: String,
            val motionKey: String,
            val sceneKey: String,
            val view: LinearLayout,
            val sync: () -> Unit
        )

        val previewH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.036f, minDp = 24, maxDp = 34, horizontal = false)
        val cardPadH = LayoutMetrics.dp(ctx, 6)
        val cardPadV = LayoutMetrics.dp(ctx, 5)
        val cards = ArrayList<MoodCardEntry>()

        hScroll.addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
            val innerW = (right - left) - hScroll.paddingLeft - hScroll.paddingRight
            if (innerW > cardGap * 2) {
                val nextW = ((innerW - cardGap) / 2).coerceAtLeast(LayoutMetrics.dp(ctx, 72))
                if (nextW != cardW) {
                    cardW = nextW
                    for (i in 0 until row.childCount) {
                        val child = row.getChildAt(i)
                        val lp = child.layoutParams
                        if (lp != null && lp.width != cardW) {
                            lp.width = cardW
                            child.layoutParams = lp
                        }
                    }
                    row.requestLayout()
                }
            }
        }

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
                background = PanelSurfaceKit.glassBadgeBg(ctx, pAccent, pAccentSec, cornerRadiusDp = 999f, isOval = true)
                addView(
                    VectorGlyphDesign(ctx, glyph, pAccent, pAccentSec),
                    FrameLayout.LayoutParams(glyphSz, glyphSz, Gravity.CENTER)
                )
            }

            val titleTv = ContrastTextView(ctx).apply {
                text = title
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
                typeface = Typeface.DEFAULT_BOLD
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            }
            val subTv = ContrastTextView(ctx).apply {
                text = subtitle
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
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
                    bottomMargin = LayoutMetrics.dp(ctx, 4)
                })
                addView(metaRow, LinearLayout.LayoutParams(-1, -2))
            }

            val syncVisual: () -> Unit = {
                val isMatched = settings.tileColor == tileTheme &&
                    settings.accentName.equals(accentKey, ignoreCase = true) &&
                    settings.motionStyle == motionKey &&
                    settings.liveWallpaperMode == sceneKey
                val active = card.hasFocus() || isMatched
                val effAccent = if (active) pAccent else settings.accentColor
                val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
                val cardCols = PanelSurfaceKit.glassCardFillColors(effAccent, active, settings.tileColor)
                card.background = PanelSurfaceKit.glassCardBg(ctx, effAccent, active, settings.tileColor)
                titleTv.setTextColor(Themes.getAdaptiveTextColor(cardCols, secondary = false, accentColor = effAccent, backdropOverride = drawerBackdrop))
                subTv.setTextColor(Themes.getAdaptiveTextColor(cardCols, secondary = true, accentColor = effAccent, backdropOverride = drawerBackdrop))
                Themes.applySurfaceTextShadow(titleTv, cardCols, backdropOverride = drawerBackdrop)
                Themes.applySurfaceTextShadow(subTv, cardCols, backdropOverride = drawerBackdrop)
            }
            syncVisual()

            card.setOnFocusChangeListener { v, f ->
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 6f)
                if (f) {
                    centerChildInStrip(hScroll, v, smooth = true)
                    // Batch all 5 visual writes so styleListeners fire cleanly once without flashing!
                    val needsChange = settings.tileColor != tileTheme ||
                        settings.accentColor != pAccentSpec.color ||
                        settings.motionStyle != motionKey ||
                        settings.liveWallpaperMode != sceneKey
                    if (needsChange) {
                        settings.batchUpdate {
                            settings.prefs.edit().remove(AppSettings.PREF_WALLPAPER).apply()
                            settings.liveWallpaperMode = sceneKey
                            settings.motionStyle = motionKey
                            settings.accentName = pAccentSpec.label
                            settings.accentColor = pAccentSpec.color
                            settings.tileColor = tileTheme
                        }
                        onLiveRefresh()
                    }
                }
                syncVisual()
            }
            card.setOnClickListener {
                onApply()
                cards.forEach { it.sync() }
                onCommitClose()
            }
            if (onLongClick != null) {
                card.setOnLongClickListener { onLongClick() }
            }

            cards.add(MoodCardEntry(key, tileTheme, accentKey, motionKey, sceneKey, card, syncVisual))
            val lp = LinearLayout.LayoutParams(cardW, -2).apply { rightMargin = gapH }
            row.addView(card, lp)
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
                    settings.batchUpdate { MoodPresets.applyPreset(settings, preset) }
                    cacheRepo.markPresetSelectedAsync(preset, settings)
                    onCommitBaseline()
                    onLiveRefresh()
                }
            )
        }

        // Compact inline "Save Current Look" card appended smoothly without destroying the row.
        val saveCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(cardPadH, cardPadV, cardPadH, cardPadV)
            isFocusable = true
            isClickable = true
        }
        val saveIcon = FrameLayout(ctx).apply {
            val sz = LayoutMetrics.dp(ctx, 24)
            val gSz = LayoutMetrics.dp(ctx, 13)
            val st = PanelSurfaceKit.resolveIconBadgeStyle("sparkle", settings.accentColor)
            background = PanelSurfaceKit.glassBadgeBg(ctx, st.primary, st.secondary, cornerRadiusDp = 999f, isOval = true)
            addView(VectorGlyphDesign(ctx, "sparkle", st.primary, st.secondary), FrameLayout.LayoutParams(gSz, gSz, Gravity.CENTER))
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply { bottomMargin = LayoutMetrics.dp(ctx, 3) }
        }
        val saveTitle = ContrastTextView(ctx).apply {
            text = "+ Save Look"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val saveSub = ContrastTextView(ctx).apply {
            text = "Save Offline"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
            gravity = Gravity.CENTER
        }
        saveCard.addView(saveIcon)
        saveCard.addView(saveTitle)
        saveCard.addView(saveSub)

        val syncSaveVisual: () -> Unit = {
            val active = saveCard.hasFocus()
            val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
            val cardCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, active, settings.tileColor)
            saveCard.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor)
            saveTitle.setTextColor(Themes.getAdaptiveTextColor(cardCols, secondary = false, accentColor = settings.accentColor, backdropOverride = drawerBackdrop))
            saveSub.setTextColor(Themes.getAdaptiveTextColor(cardCols, secondary = true, accentColor = settings.accentColor, backdropOverride = drawerBackdrop))
            Themes.applySurfaceTextShadow(saveTitle, cardCols, backdropOverride = drawerBackdrop)
            Themes.applySurfaceTextShadow(saveSub, cardCols, backdropOverride = drawerBackdrop)
        }
        syncSaveVisual()
        saveCard.setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 6f)
            if (f) centerChildInStrip(hScroll, v, smooth = true)
            syncSaveVisual()
        }
        val bindCustomCard: (shree.tvhome.core.db.UserPresetEntity) -> Unit = { entity ->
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
                    settings.batchUpdate { MoodPresets.applyCustomEntity(settings, entity) }
                    cacheRepo.selectCustomPresetAsync(entity)
                    onCommitBaseline()
                    onLiveRefresh()
                },
                onLongClick = {
                    cacheRepo.deleteCustomPresetAsync(entity.presetKey) {
                        val entry = cards.find { it.key == entity.presetKey }
                        if (entry != null) {
                            row.removeView(entry.view)
                            cards.remove(entry)
                        }
                        Toast.makeText(ctx, "Removed ${entity.title}", Toast.LENGTH_SHORT).show()
                    }
                    true
                }
            )
        }
        saveCard.setOnClickListener {
            val themeLabel = Themes.getTheme(settings.tileColor).name
            cacheRepo.saveCurrentAsCustomPresetAsync("$themeLabel Mix", settings) { saved ->
                bindCustomCard(saved)
                Toast.makeText(ctx, "Saved ${saved.title} offline", Toast.LENGTH_SHORT).show()
            }
        }
        cards.add(MoodCardEntry("_save_look", "", "", "", "", saveCard, syncSaveVisual))
        row.addView(saveCard, LinearLayout.LayoutParams(cardW, previewH + LayoutMetrics.dp(ctx, 44)))

        cacheRepo.loadCustomPresetsAsync { savedList ->
            if (!row.isAttachedToWindow) return@loadCustomPresetsAsync
            savedList.take(4).forEach { bindCustomCard(it) }
        }

        hScroll.addView(row)
        box.addView(hScroll, LinearLayout.LayoutParams(-1, -2))

        val syncAll: () -> Unit = { cards.forEach { it.sync() } }
        val findActive: () -> View? = {
            val matchedEntry = cards.find { e ->
                e.key != "_save_look" &&
                    settings.tileColor == e.tileTheme &&
                    settings.accentName.equals(e.accentKey, ignoreCase = true) &&
                    settings.motionStyle == e.motionKey &&
                    settings.liveWallpaperMode == e.sceneKey
            }
            val target = matchedEntry?.view ?: saveCard
            centerChildInStrip(hScroll, target, smooth = false)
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
        onLiveRefresh: () -> Unit,
        onCommit: (Int, String) -> Unit
    ): Pair<() -> Unit, () -> View?> {
        val hScroll = createScrollStrip(ctx, fillViewport = true)
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
        }
        val orbSize = minOf(optH, LayoutMetrics.dp(ctx, 32))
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
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.10f, 6f)
                    if (f) {
                        centerChildInStrip(hScroll, v, smooth = true)
                        if (settings.accentColor != spec.color) {
                            settings.batchUpdate {
                                settings.accentName = spec.label
                                settings.accentColor = spec.color
                            }
                            onLiveRefresh()
                        }
                    }
                    syncSwatches()
                }
                setOnClickListener {
                    settings.batchUpdate {
                        settings.accentName = spec.label
                        settings.accentColor = spec.color
                    }
                    onLiveRefresh()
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
            if (target != null) centerChildInStrip(hScroll, target, smooth = false)
            target
        }
        return syncSwatches to findSaved
    }

    // Builds a single horizontal scrollable strip of motion styles without shaking or clipping.
    fun populateMotionOptions(
        ctx: Context,
        box: LinearLayout,
        settings: AppSettings,
        optH: Int,
        gapH: Int,
        getCommittedMotion: () -> String,
        onLiveRefresh: () -> Unit,
        onCommit: (String) -> Unit
    ): Pair<() -> Unit, () -> View?> {
        val hScroll = createScrollStrip(ctx, fillViewport = false)
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val chipMinW = LayoutMetrics.dp(ctx, Themes.MIN_TEXT_CHIP_DP + 14)
        val buttons = ArrayList<Pair<String, ContrastTextView>>()
        val syncButtons: () -> Unit = {
            val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
            val idleCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, false, settings.tileColor)
            val activeCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, true, settings.tileColor)
            val idleText = Themes.getAdaptiveTextColor(idleCols, secondary = false, accentColor = settings.accentColor, backdropOverride = drawerBackdrop)
            val activeText = Themes.getAdaptiveTextColor(activeCols, secondary = false, accentColor = settings.accentColor, backdropOverride = drawerBackdrop)
            buttons.forEach { (key, btn) ->
                val active = btn.hasFocus() || settings.motionStyle == key
                val cardCols = if (active) activeCols else idleCols
                btn.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor)
                btn.setTextColor(if (active) activeText else idleText)
                Themes.applySurfaceTextShadow(btn, cardCols, backdropOverride = drawerBackdrop)
            }
        }

        AnimationController.STYLES.forEachIndexed { idx, spec ->
            val btn = ContrastTextView(ctx).apply {
                tag = "motion_${spec.key}"
                text = spec.label
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isSingleLine = true
                minWidth = chipMinW
                val pad = LayoutMetrics.dynamicSpace(ctx, ratio = 0.011f, minDp = 10, maxDp = 16, horizontal = true)
                setPadding(pad, 0, pad, 0)
                isFocusable = true
                isClickable = true
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.05f, 6f)
                    if (f) {
                        centerChildInStrip(hScroll, v, smooth = true)
                        if (settings.motionStyle != spec.key) {
                            settings.motionStyle = spec.key
                            onLiveRefresh()
                        }
                    }
                    syncButtons()
                }
                setOnClickListener {
                    settings.motionStyle = spec.key
                    onLiveRefresh()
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
            if (target != null) centerChildInStrip(hScroll, target, smooth = false)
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
        onLiveRefresh: () -> Unit,
        onCommit: (String) -> Unit
    ): Pair<() -> Unit, () -> View?> {
        val hScroll = createScrollStrip(ctx, fillViewport = false)
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val orbSize = minOf(optH, LayoutMetrics.dp(ctx, 32))
        val orbs = ArrayList<Pair<String, View>>()
        val syncOrbs: () -> Unit = { orbs.forEach { (_, v) -> v.invalidate() } }

        Themes.THEMES.forEachIndexed { idx, theme ->
            val orb = object : View(ctx) {
                private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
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
                            Themes.getSwatchColors(theme.key), null, Shader.TileMode.CLAMP
                        )
                        sheenPaint.shader = LinearGradient(
                            0f, cy - r, 0f, cy + r * 0.1f,
                            intArrayOf(Color.argb(95, 255, 255, 255), Color.TRANSPARENT),
                            null, Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawCircle(cx, cy, r, fillPaint)
                    canvas.drawCircle(cx, cy, r, sheenPaint)
                    val active = hasFocus() || settings.tileColor == theme.key
                    ringPaint.strokeWidth = LayoutMetrics.dpF(context, if (active) 2.2f else 1f)
                    ringPaint.color = if (active) Color.WHITE else Color.argb(125, 255, 255, 255)
                    canvas.drawCircle(cx, cy, r, ringPaint)
                }
            }.apply {
                tag = "theme_${theme.key}"
                isFocusable = true
                isClickable = true
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.10f, 6f)
                    if (f) {
                        centerChildInStrip(hScroll, v, smooth = true)
                        if (settings.tileColor != theme.key) {
                            settings.tileColor = theme.key
                            onLiveRefresh()
                        }
                    }
                    syncOrbs()
                }
                setOnClickListener {
                    settings.tileColor = theme.key
                    onLiveRefresh()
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
            if (target != null) centerChildInStrip(hScroll, target, smooth = false)
            target
        }
        return syncOrbs to findSaved
    }
}
