// Important instructions:
// - Render a clean priority-ordered full-width Customization Studio with zero truncated labels and zero panel rebuild flashes.
// - Expand inline horizontal sub-menus directly below each setting row, reverting uncommitted previews only when leaving/closing.

package shree.tvhome.panels

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.view.FocusFinder
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import shree.tvhome.PanelHub
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.LiveBackdrop
import shree.tvhome.core.MoodPresets
import shree.tvhome.core.Themes
import shree.tvhome.design.VectorGlyphDesign

object StyleCustomizePanel {

    private fun isInside(targetView: View?, container: View): Boolean {
        var parent = targetView?.parent
        while (parent != null) {
            if (parent === container) return true
            parent = parent.parent
        }
        return false
    }

    // Builds the priority-ordered Customize Studio with full-width rows, crisp value pills, and unclipped inline sub-menus.
    fun build(
        ctx: Context,
        panel: LinearLayout,
        settings: AppSettings,
        onLiveRefresh: () -> Unit,
        onRefreshPanel: () -> Unit,
        onEditProfile: () -> Unit,
        onOpenWallpaper: (String) -> Unit,
        onOpenHidden: () -> Unit,
        onOpenClockSettings: () -> Unit,
        onCloseDrawer: () -> Unit
    ) {
        panel.clipChildren = false
        panel.clipToPadding = false

        val gapH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.008f, minDp = 6, maxDp = 12, horizontal = true)
        val gapV = LayoutMetrics.dynamicSpace(ctx, ratio = 0.007f, minDp = 5, maxDp = 9, horizontal = false)
        val rowH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.064f, minDp = 42, maxDp = 52, horizontal = false)
        val optH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.048f, minDp = 32, maxDp = 40, horizontal = false)

        var savedAccent = settings.accentColor
        var savedAccentName = settings.accentName
        var savedTheme = settings.tileColor
        var savedMotion = settings.motionStyle
        var savedScene = settings.liveWallpaperMode
        var savedTileSize = settings.tileSize
        var savedTileShape = settings.tileShape
        var savedNameplate = settings.nameplateMode
        var savedPanelWidth = settings.panelWidthPct

        val subMenuContainers = ArrayList<LinearLayout>()
        val rowSyncCallbacks = ArrayList<() -> Unit>()
        var activeExpandedMenu: LinearLayout? = null
        var activeTriggerCard: View? = null

        val revertUncommittedIfNeeded = {
            var changed = false
            var layoutChanged = false
            settings.batchUpdate {
                if (settings.accentColor != savedAccent) { settings.accentColor = savedAccent; settings.accentName = savedAccentName; changed = true }
                if (settings.tileColor != savedTheme) { settings.tileColor = savedTheme; changed = true }
                if (settings.motionStyle != savedMotion) { settings.motionStyle = savedMotion; changed = true }
                if (settings.liveWallpaperMode != savedScene) { settings.liveWallpaperMode = savedScene; changed = true }
                if (settings.tileSize != savedTileSize) { settings.tileSize = savedTileSize; layoutChanged = true }
                if (settings.tileShape != savedTileShape) { settings.tileShape = savedTileShape; layoutChanged = true }
                if (settings.nameplateMode != savedNameplate) { settings.nameplateMode = savedNameplate; layoutChanged = true }
                if (settings.panelWidthPct != savedPanelWidth) { settings.panelWidthPct = savedPanelWidth; layoutChanged = true }
            }
            if (changed || layoutChanged) onLiveRefresh()
        }

        val collapseSubMenu: (LinearLayout, Boolean) -> Unit = { box, revert ->
            box.animate().cancel()
            if (box.visibility == View.VISIBLE) {
                box.visibility = View.GONE
                box.alpha = 1f
                box.translationY = 0f
                if (activeExpandedMenu === box) {
                    activeExpandedMenu = null
                    activeTriggerCard = null
                }
                if (revert) revertUncommittedIfNeeded()
            }
        }

        // Expands an inline sub-menu directly below its full-width row without rebuilding views.
        val openSubMenuWithFocus: (LinearLayout, View, () -> View?) -> Unit = { targetBox, triggerView, findSavedOption ->
            val willOpen = targetBox.visibility != View.VISIBLE
            subMenuContainers.forEach { box -> if (box !== targetBox) collapseSubMenu(box, true) }
            if (willOpen) {
                activeExpandedMenu = targetBox
                activeTriggerCard = triggerView
                targetBox.animate().cancel()
                targetBox.alpha = 0f
                targetBox.translationY = -LayoutMetrics.dpF(ctx, 4f)
                targetBox.visibility = View.VISIBLE
                targetBox.animate()
                    .alpha(1f).translationY(0f)
                    .setDuration(180L)
                    .setInterpolator(LayoutMetrics.SILKY_EASE)
                    .start()

                InlineStyleSubMenus.registerExitHandler(targetBox) { dir ->
                    if (dir == View.FOCUS_UP) {
                        collapseSubMenu(targetBox, true)
                        triggerView.requestFocus()
                        true
                    } else if (dir == View.FOCUS_DOWN) {
                        val nextDown = FocusFinder.getInstance().findNextFocus(panel, triggerView, View.FOCUS_DOWN)
                            ?.takeIf { !isInside(it, targetBox) && it !== triggerView }
                        collapseSubMenu(targetBox, true)
                        val resolved = nextDown ?: FocusFinder.getInstance().findNextFocus(panel, triggerView, View.FOCUS_DOWN)
                        if (resolved != null && resolved !== triggerView) {
                            resolved.requestFocus()
                        } else {
                            triggerView.requestFocus()
                        }
                        true
                    } else false
                }

                targetBox.post {
                    val parentScroll = panel.parent as? ScrollView
                    if (parentScroll != null) {
                        val margin = LayoutMetrics.dp(ctx, 18)
                        val desiredBottom = targetBox.bottom + margin
                        val visibleBottom = parentScroll.scrollY + parentScroll.height
                        if (desiredBottom > visibleBottom) {
                            parentScroll.smoothScrollTo(0, (desiredBottom - parentScroll.height).coerceAtLeast(0))
                        } else if (triggerView.top < parentScroll.scrollY) {
                            parentScroll.smoothScrollTo(0, (triggerView.top - margin).coerceAtLeast(0))
                        }
                    }
                    findSavedOption()?.requestFocus()
                }
            } else {
                collapseSubMenu(targetBox, true)
            }
        }

        val focusWatcher = ViewTreeObserver.OnGlobalFocusChangeListener { _, newFocus ->
            val openBox = activeExpandedMenu ?: return@OnGlobalFocusChangeListener
            if (newFocus != null && !isInside(newFocus, openBox) && newFocus !== activeTriggerCard) {
                collapseSubMenu(openBox, true)
            }
        }
        panel.viewTreeObserver.addOnGlobalFocusChangeListener(focusWatcher)

        fun addPriorityRow(row: View, bottomGap: Int = gapV) {
            panel.addView(row, LinearLayout.LayoutParams(-1, rowH).apply { bottomMargin = bottomGap })
        }

        // Priority 1: LOOK & ATMOSPHERE
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "LOOK & ATMOSPHERE")

        val moodSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var moodRow: LinearLayout
        lateinit var findSavedMood: () -> View?
        moodRow = makeExpandableRow(
            ctx, settings, "🎭", "Mood Presets",
            { MoodPresets.findMatchingPreset(settings)?.title ?: "${Themes.getTheme(settings.tileColor).name} Mix" },
            rowSyncCallbacks
        ) {
            openSubMenuWithFocus(moodSubMenu, moodRow, findSavedMood)
        }.apply { tag = "customize_mood_btn" }
        addPriorityRow(moodRow)

        val (syncMoodCards, moodLookup) = InlineStyleSubMenus.populateMoodPresets(
            ctx = ctx,
            box = moodSubMenu,
            settings = settings,
            gapH = gapH,
            onCommitBaseline = {
                savedTheme = settings.tileColor
                savedAccent = settings.accentColor
                savedAccentName = settings.accentName
                savedMotion = settings.motionStyle
                savedScene = settings.liveWallpaperMode
            },
            onLiveRefresh = onLiveRefresh
        )
        findSavedMood = moodLookup
        panel.addView(moodSubMenu, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })

        val wallpaperRow = makeActionRow(
            ctx, settings, "image", "Live Wallpaper & Backdrop",
            {
                if (settings.prefs.getString(AppSettings.PREF_WALLPAPER, null) != null) {
                    "Custom Photo"
                } else {
                    LiveBackdrop.SCENES.find { it.key == settings.liveWallpaperMode }?.name
                        ?: LiveBackdrop.SMART_MODES.find { it.key == settings.liveWallpaperMode }?.name
                        ?: "Auto"
                }
            },
            rowSyncCallbacks
        ) { v ->
            onOpenWallpaper((v.tag as? String) ?: PanelHub.TAG_WALLPAPER_TRIGGER)
        }.apply { tag = PanelHub.TAG_WALLPAPER_TRIGGER }
        addPriorityRow(wallpaperRow)

        val paletteSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var paletteRow: LinearLayout
        lateinit var findSavedPalette: () -> View?
        paletteRow = makeExpandableRow(
            ctx, settings, "🎨", "Glass Theme Palette", { Themes.getTheme(settings.tileColor).name }, rowSyncCallbacks
        ) { openSubMenuWithFocus(paletteSubMenu, paletteRow, findSavedPalette) }
        addPriorityRow(paletteRow)

        val (syncOrbs, paletteLookup) = InlineStyleSubMenus.populatePaletteOrbs(
            ctx, paletteSubMenu, settings, optH, gapH,
            getCommittedTheme = { savedTheme },
            onCommit = { key ->
                savedTheme = key
                collapseSubMenu(paletteSubMenu, false)
                paletteRow.requestFocus()
            }
        )
        findSavedPalette = paletteLookup
        panel.addView(paletteSubMenu, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })

        val accentSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var accentRow: LinearLayout
        lateinit var findSavedAccent: () -> View?
        accentRow = makeExpandableRow(
            ctx, settings, "🌈", "Accent Aura & Glow", { settings.accentName }, rowSyncCallbacks
        ) { openSubMenuWithFocus(accentSubMenu, accentRow, findSavedAccent) }
        addPriorityRow(accentRow)

        val (syncSwatches, accentLookup) = InlineStyleSubMenus.populateAccentSwatches(
            ctx, accentSubMenu, settings, optH, gapH,
            getCommittedColor = { savedAccent },
            onCommit = { col, lbl ->
                savedAccent = col; savedAccentName = lbl
                collapseSubMenu(accentSubMenu, false)
                accentRow.requestFocus()
            }
        )
        findSavedAccent = accentLookup
        panel.addView(accentSubMenu, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })

        // Priority 2: APP SHELF & BANNERS
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "APP SHELF & BANNERS")

        val sizeSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var sizeRow: LinearLayout
        lateinit var findSavedSize: () -> View?
        sizeRow = makeExpandableRow(
            ctx, settings, "📐", "Banner Size", { Themes.getTileSizeSpec(settings.tileSize).label }, rowSyncCallbacks
        ) { openSubMenuWithFocus(sizeSubMenu, sizeRow, findSavedSize) }
        addPriorityRow(sizeRow)

        findSavedSize = InlineStyleSubMenus.populateOptionChips(
            ctx, sizeSubMenu, settings, Themes.TILE_SIZES.map { it.key to it.label },
            optH = optH, gapH = gapH,
            getCommitted = { savedTileSize }, getCurrent = { settings.tileSize },
            onPreview = { settings.tileSize = it; onLiveRefresh() },
            onCommit = {
                savedTileSize = it; settings.tileSize = it; onLiveRefresh()
                collapseSubMenu(sizeSubMenu, false); sizeRow.requestFocus()
            }
        )
        panel.addView(sizeSubMenu, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })

        val shapeSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var shapeRow: LinearLayout
        lateinit var findSavedShape: () -> View?
        shapeRow = makeExpandableRow(
            ctx, settings, "❖", "Banner Shape",
            { Themes.TILE_SHAPES.find { it.key == settings.tileShape }?.label ?: Themes.TILE_SHAPES.first().label },
            rowSyncCallbacks
        ) { openSubMenuWithFocus(shapeSubMenu, shapeRow, findSavedShape) }
        addPriorityRow(shapeRow)

        findSavedShape = InlineStyleSubMenus.populateOptionChips(
            ctx, shapeSubMenu, settings, Themes.TILE_SHAPES.map { spec -> spec.key to spec.label },
            optH = optH, gapH = gapH,
            getCommitted = { savedTileShape }, getCurrent = { settings.tileShape },
            onPreview = { settings.tileShape = it; onLiveRefresh() },
            onCommit = {
                savedTileShape = it; settings.tileShape = it; onLiveRefresh()
                collapseSubMenu(shapeSubMenu, false); shapeRow.requestFocus()
            }
        )
        panel.addView(shapeSubMenu, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })

        val nameplateSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var nameplateRow: LinearLayout
        lateinit var findSavedNameplate: () -> View?
        nameplateRow = makeExpandableRow(
            ctx, settings, "🏷", "App Name Pills",
            { Themes.NAMEPLATE_MODES.find { it.key == settings.nameplateMode }?.label ?: Themes.NAMEPLATE_MODES.first().label },
            rowSyncCallbacks
        ) { openSubMenuWithFocus(nameplateSubMenu, nameplateRow, findSavedNameplate) }
        addPriorityRow(nameplateRow)

        findSavedNameplate = InlineStyleSubMenus.populateOptionChips(
            ctx, nameplateSubMenu, settings, Themes.NAMEPLATE_MODES.map { it.key to it.label },
            optH = optH, gapH = gapH,
            getCommitted = { savedNameplate }, getCurrent = { settings.nameplateMode },
            onPreview = { settings.nameplateMode = it; onLiveRefresh() },
            onCommit = {
                savedNameplate = it; settings.nameplateMode = it; onLiveRefresh()
                collapseSubMenu(nameplateSubMenu, false); nameplateRow.requestFocus()
            }
        )
        panel.addView(nameplateSubMenu, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })

        // Priority 3: CLOCK, MOTION & STAGE
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "CLOCK, MOTION & STAGE")

        addPriorityRow(
            makeActionRow(
                ctx, settings, "🕰️", "Clock & Weather Widget",
                { Themes.getClockStyle(settings.clockStyle).label },
                rowSyncCallbacks
            ) { onOpenClockSettings() }.apply { tag = PanelHub.TAG_CLOCK_TRIGGER }
        )

        val motionSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var motionRow: LinearLayout
        lateinit var findSavedMotion: () -> View?
        motionRow = makeExpandableRow(
            ctx, settings, "✨", "Focus Motion Style",
            { AnimationController.getSpec(settings.motionStyle).label },
            rowSyncCallbacks
        ) { openSubMenuWithFocus(motionSubMenu, motionRow, findSavedMotion) }
        addPriorityRow(motionRow)

        val (syncMotion, motionLookup) = InlineStyleSubMenus.populateMotionOptions(
            ctx, motionSubMenu, settings, optH, gapH,
            getCommittedMotion = { savedMotion },
            onCommit = { key ->
                savedMotion = key
                collapseSubMenu(motionSubMenu, false)
                motionRow.requestFocus()
            }
        )
        findSavedMotion = motionLookup
        panel.addView(motionSubMenu, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })

        val widthSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var widthRow: LinearLayout
        lateinit var findSavedWidth: () -> View?
        widthRow = makeExpandableRow(
            ctx, settings, "◫", "Side Panel Width", { "${settings.panelWidthPct}%" }, rowSyncCallbacks
        ) { openSubMenuWithFocus(widthSubMenu, widthRow, findSavedWidth) }
        addPriorityRow(widthRow)

        findSavedWidth = InlineStyleSubMenus.populateOptionChips(
            ctx, widthSubMenu, settings, Themes.PANEL_WIDTH_OPTIONS.map { it.toString() to "$it%" },
            optH = optH, gapH = gapH,
            getCommitted = { savedPanelWidth.toString() }, getCurrent = { settings.panelWidthPct.toString() },
            onPreview = { settings.panelWidthPct = it.toIntOrNull() ?: savedPanelWidth; onLiveRefresh() },
            onCommit = {
                val v = it.toIntOrNull() ?: savedPanelWidth
                savedPanelWidth = v; settings.panelWidthPct = v; onLiveRefresh()
                collapseSubMenu(widthSubMenu, false); widthRow.requestFocus()
            }
        )
        panel.addView(widthSubMenu, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })

        // Priority 4: PROFILE & UTILITIES
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "PROFILE & UTILITIES")

        addPriorityRow(
            makeActionRow(ctx, settings, "user", "Profile & Avatar", { settings.userName }, rowSyncCallbacks) { onEditProfile() }
        )

        addPriorityRow(
            makeActionRow(
                ctx, settings, "sparkle", "Header Greeting",
                {
                    settings.greetingPhrase.ifBlank {
                        Themes.GREETING_STYLES.find { it.key == settings.greetingStyle }?.label ?: "Auto Time"
                    }
                },
                rowSyncCallbacks
            ) {
                showGreetingDialog(ctx, settings, onLiveRefresh) {
                    rowSyncCallbacks.forEach { it() }
                }
            }
        )

        addPriorityRow(
            makeActionRow(
                ctx, settings, "eye", "Hidden Apps",
                { "${settings.getHiddenApps().size} Hidden" },
                rowSyncCallbacks
            ) {
                onCloseDrawer(); onOpenHidden()
            },
            bottomGap = gapV * 2
        )

        val unifiedStyleListener: () -> Unit = {
            rowSyncCallbacks.forEach { it() }
            syncMoodCards()
            syncMotion()
            syncSwatches()
            syncOrbs()
        }
        settings.addStyleListener(unifiedStyleListener)

        panel.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                panel.viewTreeObserver.removeOnGlobalFocusChangeListener(focusWatcher)
                settings.removeStyleListener(unifiedStyleListener)
                revertUncommittedIfNeeded()
            }
        })
    }

    private fun resolveStudioBadge(icon: String, accent: Int): PanelSurfaceKit.IconBadgeStyle = when (icon) {
        "user" -> PanelSurfaceKit.IconBadgeStyle("user", Color.rgb(78, 212, 255), Color.rgb(162, 128, 255))
        "eye" -> PanelSurfaceKit.IconBadgeStyle("eye", Color.rgb(255, 112, 168), Color.rgb(255, 182, 88))
        "sparkle" -> PanelSurfaceKit.IconBadgeStyle("sparkle", Color.rgb(255, 206, 72), Color.rgb(255, 118, 152))
        "image" -> PanelSurfaceKit.IconBadgeStyle("image", Color.rgb(68, 232, 188), Color.rgb(88, 172, 255))
        "🎭" -> PanelSurfaceKit.IconBadgeStyle("sparkle", Color.rgb(198, 118, 255), Color.rgb(72, 224, 248))
        "🕰️" -> PanelSurfaceKit.IconBadgeStyle("clock", Color.rgb(188, 128, 255), Color.rgb(255, 118, 182))
        "📐" -> PanelSurfaceKit.IconBadgeStyle("grid", Color.rgb(72, 218, 255), Color.rgb(112, 245, 192))
        "◫" -> PanelSurfaceKit.IconBadgeStyle("tv", Color.rgb(188, 128, 255), Color.rgb(92, 198, 255))
        "❖" -> PanelSurfaceKit.IconBadgeStyle("apps", Color.rgb(255, 132, 188), Color.rgb(172, 98, 255))
        "🏷" -> PanelSurfaceKit.IconBadgeStyle("pin", Color.rgb(255, 198, 72), Color.rgb(255, 112, 122))
        "🌈" -> PanelSurfaceKit.IconBadgeStyle("sun", Color.rgb(255, 118, 162), Color.rgb(255, 212, 88))
        "✨" -> PanelSurfaceKit.IconBadgeStyle("bolt", Color.rgb(92, 238, 198), Color.rgb(78, 168, 255))
        "🎨" -> PanelSurfaceKit.IconBadgeStyle("moon", Color.rgb(182, 128, 255), Color.rgb(255, 138, 198))
        else -> PanelSurfaceKit.resolveIconBadgeStyle(icon, accent)
    }

    private fun makeBadgeView(ctx: Context, style: PanelSurfaceKit.IconBadgeStyle): FrameLayout {
        val bSize = LayoutMetrics.dp(ctx, 26)
        val gSize = LayoutMetrics.dp(ctx, 15)
        return FrameLayout(ctx).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    LayoutMetrics.withAlpha(style.primary, 64),
                    LayoutMetrics.withAlpha(style.secondary, 34)
                )
            ).apply {
                cornerRadius = LayoutMetrics.dpF(ctx, 8f)
                setStroke(LayoutMetrics.dp(ctx, 1), LayoutMetrics.withAlpha(style.primary, 145))
            }
            addView(
                VectorGlyphDesign(ctx, style.glyphKey, style.primary, style.secondary),
                FrameLayout.LayoutParams(gSize, gSize, Gravity.CENTER)
            )
            layoutParams = LinearLayout.LayoutParams(bSize, bSize).apply {
                rightMargin = LayoutMetrics.dp(ctx, 10)
            }
        }
    }

    private fun makeExpandableRow(
        ctx: Context,
        settings: AppSettings,
        icon: String,
        title: String,
        getValueLabel: () -> String,
        syncRegistry: MutableList<() -> Unit>,
        onToggle: () -> Unit
    ) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val padH = LayoutMetrics.dynamicSpace(ctx, 0.010f, 10, 14, true)
        val padV = LayoutMetrics.dynamicSpace(ctx, 0.006f, 5, 8, false)
        setPadding(padH, padV, padH, padV)
        isFocusable = true
        isClickable = true

        val badgeStyle = resolveStudioBadge(icon, settings.accentColor)
        val badgeView = makeBadgeView(ctx, badgeStyle)
        val titleTv = TextView(ctx).apply {
            text = title
            textSize = 10.2f
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        val valPill = TextView(ctx).apply {
            text = getValueLabel()
            textSize = 8.4f
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = LayoutMetrics.dp(ctx, 108)
            setPadding(LayoutMetrics.dp(ctx, 8), LayoutMetrics.dp(ctx, 2), LayoutMetrics.dp(ctx, 8), LayoutMetrics.dp(ctx, 2))
        }
        val arrowTv = TextView(ctx).apply {
            text = "▾"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
        }

        val syncVisuals = {
            background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, hasFocus(), settings.tileColor)
            val surfaceColors = Themes.getTheme(settings.tileColor).normalColors
            val isLight = Themes.isLightSurface(surfaceColors)
            titleTv.setTextColor(Themes.getPrimaryTextColor(settings.tileColor))
            valPill.text = getValueLabel()
            val accentCol = if (isLight) Themes.getAdaptiveTextColor(surfaceColors, true) else badgeStyle.primary
            valPill.setTextColor(if (hasFocus()) Color.WHITE else accentCol)
            valPill.background = GradientDrawable().apply {
                setColor(LayoutMetrics.withAlpha(badgeStyle.primary, if (hasFocus()) 68 else 32))
                cornerRadius = LayoutMetrics.dpF(ctx, 999f)
            }
            arrowTv.setTextColor(accentCol)
        }
        syncVisuals()
        syncRegistry.add(syncVisuals)
        setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.025f, 4f)
            syncVisuals()
        }
        setOnClickListener {
            onToggle()
            syncVisuals()
        }
        addView(badgeView)
        addView(titleTv, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = LayoutMetrics.dp(ctx, 8) })
        addView(valPill, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = LayoutMetrics.dp(ctx, 7) })
        addView(arrowTv)
    }

    private fun makeActionRow(
        ctx: Context,
        settings: AppSettings,
        icon: String,
        title: String,
        getValueLabel: () -> String,
        syncRegistry: MutableList<() -> Unit>,
        onClick: (View) -> Unit
    ) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val padH = LayoutMetrics.dynamicSpace(ctx, 0.010f, 10, 14, true)
        val padV = LayoutMetrics.dynamicSpace(ctx, 0.006f, 5, 8, false)
        setPadding(padH, padV, padH, padV)
        isFocusable = true
        isClickable = true

        val badgeStyle = resolveStudioBadge(icon, settings.accentColor)
        val badgeView = makeBadgeView(ctx, badgeStyle)
        val titleTv = TextView(ctx).apply {
            text = title
            textSize = 10.2f
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        val valPill = TextView(ctx).apply {
            text = getValueLabel()
            textSize = 8.4f
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = LayoutMetrics.dp(ctx, 108)
            setPadding(LayoutMetrics.dp(ctx, 8), LayoutMetrics.dp(ctx, 2), LayoutMetrics.dp(ctx, 8), LayoutMetrics.dp(ctx, 2))
        }
        val arrowTv = TextView(ctx).apply {
            text = "›"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
        }

        val syncColors = {
            background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, hasFocus(), settings.tileColor)
            val surfaceColors = Themes.getTheme(settings.tileColor).normalColors
            val isLight = Themes.isLightSurface(surfaceColors)
            titleTv.setTextColor(Themes.getPrimaryTextColor(settings.tileColor))
            valPill.text = getValueLabel()
            val accentCol = if (isLight) Themes.getAdaptiveTextColor(surfaceColors, true) else badgeStyle.primary
            valPill.setTextColor(if (hasFocus()) Color.WHITE else accentCol)
            valPill.background = GradientDrawable().apply {
                setColor(LayoutMetrics.withAlpha(badgeStyle.primary, if (hasFocus()) 68 else 32))
                cornerRadius = LayoutMetrics.dpF(ctx, 999f)
            }
            arrowTv.setTextColor(accentCol)
        }
        syncColors()
        syncRegistry.add(syncColors)
        setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.025f, 4f)
            syncColors()
        }
        setOnClickListener { v -> onClick(v) }
        addView(badgeView)
        addView(titleTv, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = LayoutMetrics.dp(ctx, 8) })
        addView(valPill, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = LayoutMetrics.dp(ctx, 7) })
        addView(arrowTv)
    }

    // Opens the Greeting & Typography Studio dialog and refreshes rows cleanly in-place without rebuilding panel views.
    private fun showGreetingDialog(ctx: Context, settings: AppSettings, onLiveRefresh: () -> Unit, onRefreshSubtitles: () -> Unit) {
        val dialog = Dialog(ctx).apply { requestWindowFeature(Window.FEATURE_NO_TITLE) }
        val padH = LayoutMetrics.dynamicSpace(ctx, 0.022f, 16, 28, true)
        val padV = LayoutMetrics.dynamicSpace(ctx, 0.020f, 14, 22, false)
        val gap = LayoutMetrics.dynamicSpace(ctx, 0.010f, 6, 12, false)
        val primaryCol = Themes.getPrimaryTextColor(settings.tileColor)
        val secondaryCol = Themes.getSecondaryTextColor(settings.tileColor)
        val panelColors = Themes.getGlassPanelColors(settings.tileColor, settings.accentColor, elevated = true)

        var selectedStyle = settings.greetingStyle
        var selectedFont = settings.greetingFont

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                panelColors
            ).apply {
                cornerRadius = LayoutMetrics.dpF(ctx, 24f)
                setStroke(LayoutMetrics.dp(ctx, 1), LayoutMetrics.withAlpha(settings.accentColor, 175))
            }
        }

        box.addView(TextView(ctx).apply {
            text = "Greeting & Font Studio"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(primaryCol)
            setPadding(0, 0, 0, gap)
        })

        val previewTv = TextView(ctx).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(primaryCol)
            setPadding(padH, padV / 2, padH, padV / 2)
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    LayoutMetrics.blendWithAccent(panelColors.first(), settings.accentColor, 0.16f, 200),
                    LayoutMetrics.withAlpha(panelColors.last(), 185)
                )
            ).apply {
                cornerRadius = LayoutMetrics.dpF(ctx, 999f)
                setStroke(LayoutMetrics.dp(ctx, 1), settings.accentColor)
            }
        }
        box.addView(previewTv, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap })

        val input = EditText(ctx).apply {
            isSingleLine = true
            hint = "Custom prefix (e.g. Namaste, Welcome)"
            setText(settings.greetingPhrase)
            setTextColor(primaryCol)
            setHintTextColor(secondaryCol)
            setPadding(padH / 2, padV / 2, padH / 2, padV / 2)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            background = GradientDrawable().apply {
                setColor(LayoutMetrics.withAlpha(primaryCol, 28))
                cornerRadius = LayoutMetrics.dpF(ctx, 12f)
                setStroke(LayoutMetrics.dp(ctx, 1), settings.accentColor)
            }
        }

        val updateLivePreview = {
            val name = settings.userName.ifBlank { "TV" }
            val textOut = when (selectedStyle) {
                "minimal" -> "☀️  $name"
                "welcome" -> "✨  Welcome Back, $name"
                "custom" -> "🌙  ${input.text.toString().trim().ifBlank { "Hello" }}, $name"
                else -> "☀️  Good Morning, $name"
            }
            val fSpec = Themes.GREETING_FONTS.find { it.key == selectedFont } ?: Themes.GREETING_FONTS.first()
            previewTv.typeface = Typeface.create(fSpec.family, Typeface.BOLD)
            previewTv.text = textOut
            input.visibility = if (selectedStyle == "custom") View.VISIBLE else View.GONE
        }

        val styleRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val styleViews = ArrayList<TextView>()
        val chipPadH = LayoutMetrics.dp(ctx, 6)
        val chipPadV = LayoutMetrics.dp(ctx, 8)

        val activeChipText = Themes.getAdaptiveTextColor(intArrayOf(settings.accentColor), secondary = false)
        Themes.GREETING_STYLES.forEachIndexed { idx, spec ->
            val chip = TextView(ctx).apply {
                text = spec.label
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isFocusable = true; isClickable = true
                setPadding(chipPadH, chipPadV, chipPadH, chipPadV)
                setOnClickListener {
                    selectedStyle = spec.key
                    styleViews.forEachIndexed { i, v ->
                        val active = Themes.GREETING_STYLES[i].key == selectedStyle
                        v.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor)
                        v.setTextColor(if (active) activeChipText else primaryCol)
                    }
                    updateLivePreview()
                }
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 4f)
                }
            }
            val initActive = spec.key == selectedStyle
            chip.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, initActive, settings.tileColor)
            chip.setTextColor(if (initActive) activeChipText else primaryCol)
            styleViews.add(chip)
            styleRow.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (idx < Themes.GREETING_STYLES.lastIndex) rightMargin = gap / 2
            })
        }
        box.addView(styleRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap })

        val fontRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val fontViews = ArrayList<TextView>()
        Themes.GREETING_FONTS.forEachIndexed { idx, fSpec ->
            val chip = TextView(ctx).apply {
                text = fSpec.label
                textSize = 10f
                typeface = Typeface.create(fSpec.family, Typeface.BOLD)
                gravity = Gravity.CENTER
                isFocusable = true; isClickable = true
                setPadding(chipPadH, chipPadV, chipPadH, chipPadV)
                setOnClickListener {
                    selectedFont = fSpec.key
                    fontViews.forEachIndexed { i, v ->
                        val active = Themes.GREETING_FONTS[i].key == selectedFont
                        v.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor)
                        v.setTextColor(if (active) activeChipText else primaryCol)
                    }
                    updateLivePreview()
                }
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 4f)
                }
            }
            val initActive = fSpec.key == selectedFont
            chip.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, initActive, settings.tileColor)
            chip.setTextColor(if (initActive) activeChipText else primaryCol)
            fontViews.add(chip)
            fontRow.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (idx < Themes.GREETING_FONTS.lastIndex) rightMargin = gap / 2
            })
        }
        box.addView(fontRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap })
        box.addView(input, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap })
        updateLivePreview()

        val btnH = LayoutMetrics.dynamicSpace(ctx, 0.056f, 36, 48, false)
        val btnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(makeDialogBtn(ctx, settings, "Cancel", false) { dialog.dismiss() }, LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap })
        btnRow.addView(makeDialogBtn(ctx, settings, "✓ Apply", true) {
            settings.batchUpdate {
                settings.greetingStyle = selectedStyle
                settings.greetingFont = selectedFont
                settings.greetingPhrase = input.text.toString().trim()
            }
            onLiveRefresh()
            onRefreshSubtitles()
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, btnH, 1f))
        box.addView(btnRow, LinearLayout.LayoutParams(-1, -2))

        dialog.setContentView(box, LinearLayout.LayoutParams(LayoutMetrics.dynamicSpace(ctx, 0.36f, 280, 440, true), -2))
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
        }
        dialog.show()
    }

    private fun makeDialogBtn(ctx: Context, settings: AppSettings, label: String, highlight: Boolean, onClick: () -> Unit) = TextView(ctx).apply {
        val activeCol = Themes.getAdaptiveTextColor(intArrayOf(settings.accentColor), secondary = false)
        val normalCol = Themes.getPrimaryTextColor(settings.tileColor)
        text = label
        textSize = 10.5f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (highlight) activeCol else normalCol)
        gravity = Gravity.CENTER
        isFocusable = true
        isClickable = true
        background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, highlight, settings.tileColor)
        setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 4f)
            val active = f || highlight
            v.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor)
            setTextColor(if (active) activeCol else normalCol)
        }
        setOnClickListener { onClick() }
    }
}
