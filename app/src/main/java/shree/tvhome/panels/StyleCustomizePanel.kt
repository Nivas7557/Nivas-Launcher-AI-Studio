// Important instructions:
// - Render a clean priority-ordered 2-column Customization Studio with zero truncated labels and zero panel rebuild flashes.
// - Expand & collapse inline horizontal sub-menus smoothly with height+alpha animations, reverting uncommitted previews when dismissed.

package shree.tvhome.panels

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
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
import android.view.ViewGroup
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
import java.util.WeakHashMap

object StyleCustomizePanel {

    private fun isInside(targetView: View?, container: View): Boolean {
        var parent = targetView?.parent
        while (parent != null) {
            if (parent === container) return true
            parent = parent.parent
        }
        return false
    }

    // Builds the priority-ordered 2-column Customize Studio with smooth open/close inline sub-menus.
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

        val gapH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.007f, minDp = 6, maxDp = 10, horizontal = true)
        val gapV = LayoutMetrics.dynamicSpace(ctx, ratio = 0.007f, minDp = 5, maxDp = 8, horizontal = false)
        val tileH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.080f, minDp = 52, maxDp = 64, horizontal = false)
        val fullRowH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.060f, minDp = 40, maxDp = 48, horizontal = false)
        val optH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.048f, minDp = 32, maxDp = 38, horizontal = false)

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
        val subMenuAnimators = WeakHashMap<LinearLayout, ValueAnimator>()
        val subMenuTriggerArrows = WeakHashMap<LinearLayout, TextView>()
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

        // Animates any expanded inline sub-menu smoothly shut using height + alpha + slight lift.
        val collapseSubMenu: (LinearLayout, Boolean) -> Unit = { box, revert ->
            subMenuAnimators[box]?.cancel()
            box.animate().cancel()
            subMenuTriggerArrows[box]?.animate()?.rotation(0f)?.setDuration(180L)?.start()
            if (activeExpandedMenu === box) {
                activeExpandedMenu = null
                activeTriggerCard = null
            }
            if (box.visibility == View.VISIBLE) {
                if (revert) revertUncommittedIfNeeded()
                box.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                val startH = box.height.takeIf { it > 0 } ?: box.measuredHeight
                if (startH <= 0) {
                    box.visibility = View.GONE
                    box.layoutParams?.let { it.height = ViewGroup.LayoutParams.WRAP_CONTENT }
                    box.alpha = 1f
                    box.translationY = 0f
                } else {
                    val startAlpha = box.alpha.coerceIn(0f, 1f)
                    val anim = ValueAnimator.ofFloat(1f, 0f).apply {
                        duration = 200L
                        interpolator = LayoutMetrics.SILKY_EASE
                        var wasCancelled = false
                        addUpdateListener { va ->
                            val t = va.animatedValue as Float
                            box.layoutParams?.let { lp ->
                                lp.height = (startH * t).toInt()
                                box.layoutParams = lp
                            }
                            box.alpha = startAlpha * t
                            box.translationY = -LayoutMetrics.dpF(ctx, 4f) * (1f - t)
                        }
                        addListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationCancel(animation: Animator) {
                                wasCancelled = true
                            }
                            override fun onAnimationEnd(animation: Animator) {
                                subMenuAnimators.remove(box)
                                if (!wasCancelled) {
                                    box.visibility = View.GONE
                                    box.layoutParams?.let { lp ->
                                        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                                        box.layoutParams = lp
                                    }
                                    box.alpha = 1f
                                    box.translationY = 0f
                                }
                            }
                        })
                    }
                    subMenuAnimators[box] = anim
                    anim.start()
                }
            }
        }

        // Expands an inline sub-menu smoothly across both columns below the active pair row.
        val openSubMenuWithFocus: (LinearLayout, View, () -> View?) -> Unit = { targetBox, triggerView, findSavedOption ->
            val willOpen = targetBox.visibility != View.VISIBLE || subMenuAnimators[targetBox]?.isRunning == true && activeExpandedMenu !== targetBox
            subMenuContainers.forEach { box -> if (box !== targetBox) collapseSubMenu(box, true) }
            if (willOpen) {
                subMenuAnimators[targetBox]?.cancel()
                targetBox.animate().cancel()
                activeExpandedMenu = targetBox
                activeTriggerCard = triggerView
                targetBox.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                (triggerView.findViewWithTag<TextView>("card_arrow"))?.let { arrow ->
                    subMenuTriggerArrows[targetBox] = arrow
                    arrow.animate().rotation(180f).setDuration(200L).start()
                }

                val fallbackPanelW = (ctx.resources.displayMetrics.widthPixels * (settings.panelWidthPct / 100f)).toInt() - LayoutMetrics.dp(ctx, 32)
                val availW = (panel.width - panel.paddingLeft - panel.paddingRight).takeIf { it > 0 } ?: fallbackPanelW.coerceAtLeast(LayoutMetrics.dp(ctx, 220))
                targetBox.layoutParams?.let { lp ->
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                    targetBox.layoutParams = lp
                }
                targetBox.measure(
                    View.MeasureSpec.makeMeasureSpec(availW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                )
                val targetH = targetBox.measuredHeight.coerceAtLeast(LayoutMetrics.dp(ctx, 52))
                val startH = if (targetBox.visibility == View.VISIBLE && targetBox.height > 0) targetBox.height else 0

                targetBox.layoutParams?.let { lp ->
                    lp.height = startH
                    targetBox.layoutParams = lp
                }
                targetBox.alpha = if (startH > 0) targetBox.alpha else 0f
                targetBox.translationY = -LayoutMetrics.dpF(ctx, 4f)
                targetBox.visibility = View.VISIBLE

                val startFraction = if (targetH > 0) (startH.toFloat() / targetH).coerceIn(0f, 0.9f) else 0f
                val anim = ValueAnimator.ofFloat(startFraction, 1f).apply {
                    duration = 210L
                    interpolator = LayoutMetrics.SILKY_EASE
                    var wasCancelled = false
                    addUpdateListener { va ->
                        val t = va.animatedValue as Float
                        targetBox.layoutParams?.let { lp ->
                            lp.height = (targetH * t).toInt()
                            targetBox.layoutParams = lp
                        }
                        targetBox.alpha = t
                        targetBox.translationY = -LayoutMetrics.dpF(ctx, 4f) * (1f - t)
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationCancel(animation: Animator) {
                            wasCancelled = true
                        }
                        override fun onAnimationEnd(animation: Animator) {
                            subMenuAnimators.remove(targetBox)
                            if (!wasCancelled) {
                                targetBox.layoutParams?.let { lp ->
                                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                                    targetBox.layoutParams = lp
                                }
                                targetBox.alpha = 1f
                                targetBox.translationY = 0f
                            }
                        }
                    })
                }
                subMenuAnimators[targetBox] = anim
                anim.start()

                InlineStyleSubMenus.registerExitHandler(targetBox) { dir ->
                    if (dir == View.FOCUS_UP) {
                        collapseSubMenu(targetBox, true)
                        triggerView.requestFocus()
                        true
                    } else if (dir == View.FOCUS_DOWN) {
                        var candidate = FocusFinder.getInstance().findNextFocus(panel, triggerView, View.FOCUS_DOWN)
                        while (candidate != null && subMenuContainers.any { isInside(candidate, it) }) {
                            candidate = FocusFinder.getInstance().findNextFocus(panel, candidate, View.FOCUS_DOWN)
                        }
                        collapseSubMenu(targetBox, true)
                        if (candidate != null && candidate !== triggerView) {
                            candidate.requestFocus()
                        } else {
                            triggerView.requestFocus()
                        }
                        true
                    } else false
                }

                targetBox.post {
                    val parentScroll = panel.parent as? ScrollView
                    val rowHolder = triggerView.parent as? View ?: triggerView
                    if (parentScroll != null) {
                        val margin = LayoutMetrics.dp(ctx, 18)
                        val desiredBottom = rowHolder.bottom + gapV + targetH + margin
                        val visibleBottom = parentScroll.scrollY + parentScroll.height
                        if (desiredBottom > visibleBottom) {
                            parentScroll.smoothScrollTo(0, (desiredBottom - parentScroll.height).coerceAtLeast(0))
                        } else if (rowHolder.top < parentScroll.scrollY) {
                            parentScroll.smoothScrollTo(0, (rowHolder.top - margin).coerceAtLeast(0))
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

        fun addTwoColRow(leftCard: View, rightCard: View, bottomGap: Int = gapV): LinearLayout {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
                addView(leftCard, LinearLayout.LayoutParams(0, tileH, 1f).apply { rightMargin = gapH })
                addView(rightCard, LinearLayout.LayoutParams(0, tileH, 1f))
            }
            panel.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = bottomGap })
            return row
        }

        fun addSubMenuSlot(box: LinearLayout) {
            panel.addView(box, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })
        }

        // Priority 1: LOOK & ATMOSPHERE
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "LOOK & ATMOSPHERE")

        val moodSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var moodCard: LinearLayout
        lateinit var findSavedMood: () -> View?
        moodCard = makeCompactTile(
            ctx, settings, "mood", "Mood Presets",
            { MoodPresets.findMatchingPreset(settings)?.title ?: "${Themes.getTheme(settings.tileColor).name} Mix" },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(moodSubMenu, moodCard, findSavedMood) }.apply { tag = "customize_mood_btn" }

        val backdropCard = makeCompactTile(
            ctx, settings, "image", "Live Backdrop",
            {
                if (settings.prefs.getString(AppSettings.PREF_WALLPAPER, null) != null) {
                    "Custom Photo"
                } else {
                    LiveBackdrop.SCENES.find { it.key == settings.liveWallpaperMode }?.name
                        ?: LiveBackdrop.SMART_MODES.find { it.key == settings.liveWallpaperMode }?.name
                        ?: "Auto"
                }
            },
            isExpandable = false,
            syncRegistry = rowSyncCallbacks
        ) { v -> onOpenWallpaper((v.tag as? String) ?: PanelHub.TAG_WALLPAPER_TRIGGER) }
            .apply { tag = PanelHub.TAG_WALLPAPER_TRIGGER }

        addTwoColRow(moodCard, backdropCard)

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
        addSubMenuSlot(moodSubMenu)

        val paletteSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var paletteCard: LinearLayout
        lateinit var findSavedPalette: () -> View?
        paletteCard = makeCompactTile(
            ctx, settings, "palette", "Glass Theme",
            { Themes.getTheme(settings.tileColor).name },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(paletteSubMenu, paletteCard, findSavedPalette) }

        val accentSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var accentCard: LinearLayout
        lateinit var findSavedAccent: () -> View?
        accentCard = makeCompactTile(
            ctx, settings, "accent", "Accent Glow",
            { settings.accentName },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(accentSubMenu, accentCard, findSavedAccent) }

        addTwoColRow(paletteCard, accentCard)

        val (syncOrbs, paletteLookup) = InlineStyleSubMenus.populatePaletteOrbs(
            ctx, paletteSubMenu, settings, optH, gapH,
            getCommittedTheme = { savedTheme },
            onCommit = { key ->
                savedTheme = key
                collapseSubMenu(paletteSubMenu, false)
                paletteCard.requestFocus()
            }
        )
        findSavedPalette = paletteLookup
        addSubMenuSlot(paletteSubMenu)

        val (syncSwatches, accentLookup) = InlineStyleSubMenus.populateAccentSwatches(
            ctx, accentSubMenu, settings, optH, gapH,
            getCommittedColor = { savedAccent },
            onCommit = { col, lbl ->
                savedAccent = col; savedAccentName = lbl
                collapseSubMenu(accentSubMenu, false)
                accentCard.requestFocus()
            }
        )
        findSavedAccent = accentLookup
        addSubMenuSlot(accentSubMenu)

        // Priority 2: APP SHELF & STAGE
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "APP SHELF & STAGE")

        val sizeSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var sizeCard: LinearLayout
        lateinit var findSavedSize: () -> View?
        sizeCard = makeCompactTile(
            ctx, settings, "size", "Banner Size",
            { Themes.getTileSizeSpec(settings.tileSize).label },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(sizeSubMenu, sizeCard, findSavedSize) }

        val shapeSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var shapeCard: LinearLayout
        lateinit var findSavedShape: () -> View?
        shapeCard = makeCompactTile(
            ctx, settings, "shapes", "Banner Shape",
            { Themes.TILE_SHAPES.find { it.key == settings.tileShape }?.label ?: Themes.TILE_SHAPES.first().label },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(shapeSubMenu, shapeCard, findSavedShape) }

        addTwoColRow(sizeCard, shapeCard)

        findSavedSize = InlineStyleSubMenus.populateOptionChips(
            ctx, sizeSubMenu, settings, Themes.TILE_SIZES.map { it.key to it.label },
            optH = optH, gapH = gapH,
            getCommitted = { savedTileSize }, getCurrent = { settings.tileSize },
            onPreview = { settings.tileSize = it; onLiveRefresh() },
            onCommit = {
                savedTileSize = it; settings.tileSize = it; onLiveRefresh()
                collapseSubMenu(sizeSubMenu, false); sizeCard.requestFocus()
            }
        )
        addSubMenuSlot(sizeSubMenu)

        findSavedShape = InlineStyleSubMenus.populateOptionChips(
            ctx, shapeSubMenu, settings, Themes.TILE_SHAPES.map { spec -> spec.key to spec.label },
            optH = optH, gapH = gapH,
            getCommitted = { savedTileShape }, getCurrent = { settings.tileShape },
            onPreview = { settings.tileShape = it; onLiveRefresh() },
            onCommit = {
                savedTileShape = it; settings.tileShape = it; onLiveRefresh()
                collapseSubMenu(shapeSubMenu, false); shapeCard.requestFocus()
            }
        )
        addSubMenuSlot(shapeSubMenu)

        val nameplateSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var nameplateCard: LinearLayout
        lateinit var findSavedNameplate: () -> View?
        nameplateCard = makeCompactTile(
            ctx, settings, "tag", "App Names",
            { Themes.NAMEPLATE_MODES.find { it.key == settings.nameplateMode }?.label ?: Themes.NAMEPLATE_MODES.first().label },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(nameplateSubMenu, nameplateCard, findSavedNameplate) }

        val widthSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var widthCard: LinearLayout
        lateinit var findSavedWidth: () -> View?
        widthCard = makeCompactTile(
            ctx, settings, "panel", "Panel Width",
            { "${settings.panelWidthPct}%" },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(widthSubMenu, widthCard, findSavedWidth) }

        addTwoColRow(nameplateCard, widthCard)

        findSavedNameplate = InlineStyleSubMenus.populateOptionChips(
            ctx, nameplateSubMenu, settings, Themes.NAMEPLATE_MODES.map { it.key to it.label },
            optH = optH, gapH = gapH,
            getCommitted = { savedNameplate }, getCurrent = { settings.nameplateMode },
            onPreview = { settings.nameplateMode = it; onLiveRefresh() },
            onCommit = {
                savedNameplate = it; settings.nameplateMode = it; onLiveRefresh()
                collapseSubMenu(nameplateSubMenu, false); nameplateCard.requestFocus()
            }
        )
        addSubMenuSlot(nameplateSubMenu)

        findSavedWidth = InlineStyleSubMenus.populateOptionChips(
            ctx, widthSubMenu, settings, Themes.PANEL_WIDTH_OPTIONS.map { it.toString() to "$it%" },
            optH = optH, gapH = gapH,
            getCommitted = { savedPanelWidth.toString() }, getCurrent = { settings.panelWidthPct.toString() },
            onPreview = { settings.panelWidthPct = it.toIntOrNull() ?: savedPanelWidth; onLiveRefresh() },
            onCommit = {
                val v = it.toIntOrNull() ?: savedPanelWidth
                savedPanelWidth = v; settings.panelWidthPct = v; onLiveRefresh()
                collapseSubMenu(widthSubMenu, false); widthCard.requestFocus()
            }
        )
        addSubMenuSlot(widthSubMenu)

        // Priority 3: CLOCK, MOTION & PROFILE
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "CLOCK, MOTION & PROFILE")

        val clockCard = makeCompactTile(
            ctx, settings, "clock", "Clock Widget",
            { Themes.getClockStyle(settings.clockStyle).label },
            isExpandable = false,
            syncRegistry = rowSyncCallbacks
        ) { onOpenClockSettings() }.apply { tag = PanelHub.TAG_CLOCK_TRIGGER }

        val motionSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        lateinit var motionCard: LinearLayout
        lateinit var findSavedMotion: () -> View?
        motionCard = makeCompactTile(
            ctx, settings, "bolt", "Focus Motion",
            { AnimationController.getSpec(settings.motionStyle).label },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(motionSubMenu, motionCard, findSavedMotion) }

        addTwoColRow(clockCard, motionCard)

        val (syncMotion, motionLookup) = InlineStyleSubMenus.populateMotionOptions(
            ctx, motionSubMenu, settings, optH, gapH,
            getCommittedMotion = { savedMotion },
            onCommit = { key ->
                savedMotion = key
                collapseSubMenu(motionSubMenu, false)
                motionCard.requestFocus()
            }
        )
        findSavedMotion = motionLookup
        addSubMenuSlot(motionSubMenu)

        val profileCard = makeCompactTile(
            ctx, settings, "user", "Profile",
            { settings.userName.ifBlank { "TV" } },
            isExpandable = false,
            syncRegistry = rowSyncCallbacks
        ) { onEditProfile() }

        val greetingCard = makeCompactTile(
            ctx, settings, "sparkle", "Greeting",
            {
                settings.greetingPhrase.ifBlank {
                    Themes.GREETING_STYLES.find { it.key == settings.greetingStyle }?.label ?: "Auto"
                }
            },
            isExpandable = false,
            syncRegistry = rowSyncCallbacks
        ) {
            showGreetingDialog(ctx, settings, onLiveRefresh) {
                rowSyncCallbacks.forEach { it() }
            }
        }

        addTwoColRow(profileCard, greetingCard)

        val hiddenFullRow = makeFullActionRow(
            ctx, settings, "eye", "Hidden Apps",
            { "${settings.getHiddenApps().size} Hidden" },
            rowSyncCallbacks
        ) {
            onCloseDrawer()
            onOpenHidden()
        }
        panel.addView(hiddenFullRow, LinearLayout.LayoutParams(-1, fullRowH).apply { bottomMargin = gapV * 2 })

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
                subMenuAnimators.values.forEach { it.cancel() }
                subMenuAnimators.clear()
                revertUncommittedIfNeeded()
            }
        })
    }

    private fun resolveStudioBadge(icon: String, accent: Int): PanelSurfaceKit.IconBadgeStyle = when (icon) {
        "mood" -> PanelSurfaceKit.IconBadgeStyle("sparkle", Color.rgb(198, 118, 255), Color.rgb(72, 224, 248))
        "image" -> PanelSurfaceKit.IconBadgeStyle("image", Color.rgb(68, 232, 188), Color.rgb(88, 172, 255))
        "palette" -> PanelSurfaceKit.IconBadgeStyle("palette", Color.rgb(182, 128, 255), Color.rgb(255, 138, 198))
        "accent" -> PanelSurfaceKit.IconBadgeStyle("sun", Color.rgb(255, 118, 162), Color.rgb(255, 212, 88))
        "size" -> PanelSurfaceKit.IconBadgeStyle("grid", Color.rgb(72, 218, 255), Color.rgb(112, 245, 192))
        "shapes" -> PanelSurfaceKit.IconBadgeStyle("shapes", Color.rgb(255, 132, 188), Color.rgb(172, 98, 255))
        "tag" -> PanelSurfaceKit.IconBadgeStyle("tag", Color.rgb(255, 198, 72), Color.rgb(255, 112, 122))
        "panel" -> PanelSurfaceKit.IconBadgeStyle("panel", Color.rgb(188, 128, 255), Color.rgb(92, 198, 255))
        "clock" -> PanelSurfaceKit.IconBadgeStyle("clock", Color.rgb(188, 128, 255), Color.rgb(255, 118, 182))
        "bolt" -> PanelSurfaceKit.IconBadgeStyle("bolt", Color.rgb(92, 238, 198), Color.rgb(78, 168, 255))
        "user" -> PanelSurfaceKit.IconBadgeStyle("user", Color.rgb(78, 212, 255), Color.rgb(162, 128, 255))
        "sparkle" -> PanelSurfaceKit.IconBadgeStyle("sparkle", Color.rgb(255, 206, 72), Color.rgb(255, 118, 152))
        "eye" -> PanelSurfaceKit.IconBadgeStyle("eye", Color.rgb(255, 112, 168), Color.rgb(255, 182, 88))
        else -> PanelSurfaceKit.resolveIconBadgeStyle(icon, accent)
    }

    private fun makeBadgeView(ctx: Context, style: PanelSurfaceKit.IconBadgeStyle, sizeDp: Int = 24, glyphDp: Int = 14): FrameLayout {
        val bSize = LayoutMetrics.dp(ctx, sizeDp)
        val gSize = LayoutMetrics.dp(ctx, glyphDp)
        return FrameLayout(ctx).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    LayoutMetrics.withAlpha(style.primary, 68),
                    LayoutMetrics.withAlpha(style.secondary, 36)
                )
            ).apply {
                cornerRadius = LayoutMetrics.dpF(ctx, 8f)
                setStroke(LayoutMetrics.dp(ctx, 1), LayoutMetrics.withAlpha(style.primary, 150))
            }
            addView(
                VectorGlyphDesign(ctx, style.glyphKey, style.primary, style.secondary),
                FrameLayout.LayoutParams(gSize, gSize, Gravity.CENTER)
            )
        }
    }

    // Compact 2-column studio tile: top row holds badge + value pill + indicator; bottom row holds full crisp title.
    private fun makeCompactTile(
        ctx: Context,
        settings: AppSettings,
        icon: String,
        title: String,
        getValueLabel: () -> String,
        isExpandable: Boolean,
        syncRegistry: MutableList<() -> Unit>,
        onClick: (View) -> Unit
    ) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        val padH = LayoutMetrics.dynamicSpace(ctx, 0.008f, 8, 12, true)
        val padV = LayoutMetrics.dynamicSpace(ctx, 0.005f, 5, 8, false)
        setPadding(padH, padV, padH, padV)
        isFocusable = true
        isClickable = true

        val badgeStyle = resolveStudioBadge(icon, settings.accentColor)
        val badgeView = makeBadgeView(ctx, badgeStyle, sizeDp = 23, glyphDp = 13)

        val valPill = TextView(ctx).apply {
            text = getValueLabel()
            textSize = 7.8f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setPadding(LayoutMetrics.dp(ctx, 6), LayoutMetrics.dp(ctx, 2), LayoutMetrics.dp(ctx, 6), LayoutMetrics.dp(ctx, 2))
        }
        val arrowTv = TextView(ctx).apply {
            tag = "card_arrow"
            text = if (isExpandable) "▾" else "›"
            textSize = if (isExpandable) 10.5f else 12f
            typeface = Typeface.DEFAULT_BOLD
        }

        val topRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(badgeView, LinearLayout.LayoutParams(LayoutMetrics.dp(ctx, 23), LayoutMetrics.dp(ctx, 23)).apply {
                rightMargin = LayoutMetrics.dp(ctx, 5)
            })
            addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
            addView(valPill, LinearLayout.LayoutParams(-2, -2).apply {
                rightMargin = LayoutMetrics.dp(ctx, 4)
            })
            addView(arrowTv, LinearLayout.LayoutParams(-2, -2))
        }

        val titleTv = TextView(ctx).apply {
            text = title
            textSize = 9.8f
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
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
                setColor(LayoutMetrics.withAlpha(badgeStyle.primary, if (hasFocus()) 74 else 34))
                cornerRadius = LayoutMetrics.dpF(ctx, 999f)
            }
            arrowTv.setTextColor(if (hasFocus()) Color.WHITE else accentCol)
        }
        syncVisuals()
        syncRegistry.add(syncVisuals)
        setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.03f, 4f)
            syncVisuals()
        }
        setOnClickListener { v ->
            onClick(v)
            syncVisuals()
        }

        addView(topRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = LayoutMetrics.dp(ctx, 4) })
        addView(titleTv, LinearLayout.LayoutParams(-1, -2))
    }

    private fun makeFullActionRow(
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
        val padH = LayoutMetrics.dynamicSpace(ctx, 0.009f, 9, 12, true)
        val padV = LayoutMetrics.dynamicSpace(ctx, 0.005f, 4, 7, false)
        setPadding(padH, padV, padH, padV)
        isFocusable = true
        isClickable = true

        val badgeStyle = resolveStudioBadge(icon, settings.accentColor)
        val badgeView = makeBadgeView(ctx, badgeStyle, sizeDp = 24, glyphDp = 14).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutMetrics.dp(ctx, 24), LayoutMetrics.dp(ctx, 24)).apply {
                rightMargin = LayoutMetrics.dp(ctx, 9)
            }
        }
        val titleTv = TextView(ctx).apply {
            text = title
            textSize = 10.0f
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        val valPill = TextView(ctx).apply {
            text = getValueLabel()
            textSize = 8.2f
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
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
                setColor(LayoutMetrics.withAlpha(badgeStyle.primary, if (hasFocus()) 74 else 34))
                cornerRadius = LayoutMetrics.dpF(ctx, 999f)
            }
            arrowTv.setTextColor(if (hasFocus()) Color.WHITE else accentCol)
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
