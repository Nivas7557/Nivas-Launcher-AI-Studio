// Important instructions:
// - Render a clean priority-ordered 2-column Customization Studio with proportional heights (zero sliced rows or clipped frames).
// - Auto-focus saved option inside inline sub-menus as soon as laid out; LEFT/RIGHT previews live, OK commits+closes, DOWN moves to next Customize card.

package shree.tvhome.panels

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputType
import android.text.TextUtils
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
import shree.tvhome.design.AppsShelfDesign
import shree.tvhome.design.ContrastTextView
import shree.tvhome.design.VectorGlyphDesign
import java.util.WeakHashMap
import kotlin.math.roundToInt

object StyleCustomizePanel {

    private fun isInside(targetView: View?, container: View): Boolean {
        var parent = targetView?.parent
        while (parent != null) {
            if (parent === container) return true
            parent = parent.parent
        }
        return false
    }

    // Builds the priority-ordered 2-column Customize Studio with smooth open/close inline sub-menus and cached lifecycle hooks.
    fun build(
        ctx: Context,
        panel: LinearLayout,
        settings: AppSettings,
        onLiveRefresh: () -> Unit,
        onEditProfile: () -> Unit,
        onOpenWallpaper: (String) -> Unit,
        onOpenHidden: () -> Unit,
        onOpenClockSettings: () -> Unit,
        onCloseDrawer: () -> Unit
    ): PanelSurfaceKit.PanelLifecycle {
        panel.clipChildren = false
        panel.clipToPadding = false

        // Compute proportional heights from remaining Customize drawer height after 5% top/bottom gaps, TopHeaderBar, and drawer header.
        val screenH = ctx.resources.displayMetrics.heightPixels
        val bodyBudgetH = (screenH * 0.70f).roundToInt().coerceAtLeast(LayoutMetrics.dp(ctx, 300))
        val gapH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.007f, minDp = 5, maxDp = 9, horizontal = true)
        val gapV = (bodyBudgetH * 0.012f).roundToInt().coerceIn(LayoutMetrics.dp(ctx, 4), LayoutMetrics.dp(ctx, 7))
        val tileH = (bodyBudgetH * 0.122f).roundToInt().coerceIn(LayoutMetrics.dp(ctx, 50), LayoutMetrics.dp(ctx, 64))
        val optH = (bodyBudgetH * 0.096f).roundToInt().coerceIn(LayoutMetrics.dp(ctx, 36), LayoutMetrics.dp(ctx, 44))

        var baseline = settings.captureVisualSnapshot()

        val subMenuContainers = ArrayList<LinearLayout>()
        val subMenuAnimators = WeakHashMap<LinearLayout, ValueAnimator>()
        val subMenuTriggerArrows = WeakHashMap<LinearLayout, TextView>()
        val rowSyncCallbacks = ArrayList<() -> Unit>()
        var activeExpandedMenu: LinearLayout? = null
        var activeTriggerCard: View? = null

        val revertUncommittedIfNeeded: () -> Unit = {
            if (settings.restoreVisualSnapshot(baseline)) onLiveRefresh()
        }

        // Animates any expanded inline sub-menu smoothly shut using height + alpha + slight lift, reverting uncommitted preview cleanly at animation end.
        val collapseSubMenu: (LinearLayout, Boolean, Boolean) -> Unit = { box, revert, immediateRevert ->
            subMenuAnimators[box]?.cancel()
            box.animate().cancel()
            subMenuTriggerArrows[box]?.animate()?.rotation(0f)?.setDuration(180L)?.start()
            if (activeExpandedMenu === box) {
                activeExpandedMenu = null
                activeTriggerCard = null
            }
            if (box.visibility == View.VISIBLE) {
                if (revert && immediateRevert) revertUncommittedIfNeeded()
                box.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                val startH = box.height.takeIf { it > 0 } ?: box.measuredHeight
                if (startH <= 0) {
                    box.visibility = View.GONE
                    box.layoutParams?.let { it.height = ViewGroup.LayoutParams.WRAP_CONTENT }
                    box.alpha = 1f
                    box.translationY = 0f
                    if (revert && !immediateRevert) revertUncommittedIfNeeded()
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
                                    if (revert && !immediateRevert) revertUncommittedIfNeeded()
                                }
                            }
                        })
                    }
                    subMenuAnimators[box] = anim
                    anim.start()
                }
            } else if (revert && immediateRevert) {
                revertUncommittedIfNeeded()
            }
        }

        // Ensures the parent ScrollView smoothly reveals an opened sub-menu and focuses the saved option as soon as laid out with non-zero bounds.
        val focusSubMenuWhenReady: (LinearLayout, View, Int, () -> View?) -> Unit = { targetBox, triggerView, targetH, findSavedOption ->
            var focusedOnce = false
            val ensureParentScrollAndFocus: () -> Boolean = {
                if (focusedOnce || activeExpandedMenu !== targetBox || targetBox.visibility != View.VISIBLE) {
                    true
                } else {
                    val opt = findSavedOption()
                    if (opt != null && opt.isAttachedToWindow && opt.width > 0 && opt.height > 0 && targetBox.height >= LayoutMetrics.dp(ctx, 16)) {
                        focusedOnce = true
                        val parentScroll = panel.parent as? ScrollView
                        val rowHolder = triggerView.parent as? View ?: triggerView
                        if (parentScroll != null && parentScroll.height > 0) {
                            val margin = LayoutMetrics.dp(ctx, 16)
                            val desiredBottom = rowHolder.bottom + gapV + targetH + margin
                            val visibleBottom = parentScroll.scrollY + parentScroll.height
                            if (desiredBottom > visibleBottom) {
                                parentScroll.smoothScrollTo(0, (desiredBottom - parentScroll.height).coerceAtLeast(0))
                            } else if (rowHolder.top < parentScroll.scrollY) {
                                parentScroll.smoothScrollTo(0, (rowHolder.top - margin).coerceAtLeast(0))
                            }
                        }
                        opt.requestFocus()
                        true
                    } else {
                        false
                    }
                }
            }

            if (!ensureParentScrollAndFocus()) {
                val layoutListener = object : View.OnLayoutChangeListener {
                    override fun onLayoutChange(
                        v: View?, left: Int, top: Int, right: Int, bottom: Int,
                        oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int
                    ) {
                        if (ensureParentScrollAndFocus()) {
                            targetBox.removeOnLayoutChangeListener(this)
                        }
                    }
                }
                targetBox.addOnLayoutChangeListener(layoutListener)
                targetBox.post {
                    if (ensureParentScrollAndFocus()) {
                        targetBox.removeOnLayoutChangeListener(layoutListener)
                    }
                }
            }
        }

        // Expands an inline sub-menu smoothly across both columns below the active pair row with deterministic UP/DOWN exit navigation.
        val openSubMenuWithFocus: (LinearLayout, View, () -> View?, View) -> Unit = { targetBox, triggerView, findSavedOption, nextDownTarget ->
            val isAlreadyOpen = targetBox.visibility == View.VISIBLE && activeExpandedMenu === targetBox
            subMenuContainers.forEach { box ->
                if (box !== targetBox) collapseSubMenu(box, true, true)
            }
            if (!isAlreadyOpen) {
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
                val availW = (panel.width - panel.paddingLeft - panel.paddingRight).takeIf { it > 0 }
                    ?: fallbackPanelW.coerceAtLeast(LayoutMetrics.dp(ctx, 200))
                targetBox.layoutParams?.let { lp ->
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                    targetBox.layoutParams = lp
                }
                targetBox.measure(
                    View.MeasureSpec.makeMeasureSpec(availW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                )
                val targetH = targetBox.measuredHeight.coerceAtLeast(LayoutMetrics.dp(ctx, 52))
                // Start with tall enough bounds so child chips lay out immediately on frame 1 for seamless auto-focus.
                val startH = if (targetBox.visibility == View.VISIBLE && targetBox.height > 0) {
                    targetBox.height
                } else {
                    maxOf(LayoutMetrics.dp(ctx, 44), (targetH * 0.45f).toInt()).coerceAtMost(targetH)
                }

                targetBox.layoutParams?.let { lp ->
                    lp.height = startH
                    targetBox.layoutParams = lp
                }
                targetBox.alpha = if (targetBox.visibility == View.VISIBLE) targetBox.alpha else 0.15f
                targetBox.translationY = -LayoutMetrics.dpF(ctx, 4f)
                targetBox.visibility = View.VISIBLE

                val startFraction = (startH.toFloat() / targetH).coerceIn(0.05f, 0.9f)
                val anim = ValueAnimator.ofFloat(startFraction, 1f).apply {
                    duration = 210L
                    interpolator = LayoutMetrics.SILKY_EASE
                    var wasCancelled = false
                    addUpdateListener { va ->
                        val t = va.animatedValue as Float
                        targetBox.layoutParams?.let { lp ->
                            lp.height = maxOf(LayoutMetrics.dp(ctx, 18), (targetH * t).toInt())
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
                    when (dir) {
                        View.FOCUS_UP -> {
                            collapseSubMenu(targetBox, true, false)
                            triggerView.requestFocus()
                            true
                        }
                        View.FOCUS_DOWN -> {
                            collapseSubMenu(targetBox, true, false)
                            nextDownTarget.requestFocus()
                            true
                        }
                        else -> false
                    }
                }

                focusSubMenuWhenReady(targetBox, triggerView, targetH, findSavedOption)
            } else {
                collapseSubMenu(targetBox, true, false)
            }
        }

        val focusWatcher = ViewTreeObserver.OnGlobalFocusChangeListener { _, newFocus ->
            val openBox = activeExpandedMenu ?: return@OnGlobalFocusChangeListener
            if (newFocus != null && !isInside(newFocus, openBox) && newFocus !== activeTriggerCard) {
                collapseSubMenu(openBox, true, false)
            }
        }
        panel.viewTreeObserver.addOnGlobalFocusChangeListener(focusWatcher)

        fun addTwoColRow(leftCard: View, rightCard: View, bottomGap: Int = gapV): LinearLayout {
            leftCard.minimumHeight = tileH
            rightCard.minimumHeight = tileH
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
                addView(leftCard, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = gapH })
                addView(rightCard, LinearLayout.LayoutParams(0, -2, 1f))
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
        val paletteSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        val accentSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        val sizeSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        val shapeSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        val nameplateSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        val widthSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        val focusPosSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        val appsPathSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }
        val motionSubMenu = InlineStyleSubMenus.createContainer(ctx, settings).also { subMenuContainers.add(it) }

        lateinit var moodCard: LinearLayout
        lateinit var backdropCard: LinearLayout
        lateinit var paletteCard: LinearLayout
        lateinit var accentCard: LinearLayout
        lateinit var sizeCard: LinearLayout
        lateinit var shapeCard: LinearLayout
        lateinit var nameplateCard: LinearLayout
        lateinit var widthCard: LinearLayout
        lateinit var focusPosCard: LinearLayout
        lateinit var appsPathCard: LinearLayout
        lateinit var hiddenCard: LinearLayout
        lateinit var clockCard: LinearLayout
        lateinit var motionCard: LinearLayout
        lateinit var profileCard: LinearLayout
        lateinit var greetingCard: LinearLayout

        lateinit var findSavedMood: () -> View?
        lateinit var findSavedPalette: () -> View?
        lateinit var findSavedAccent: () -> View?
        lateinit var findSavedSize: () -> View?
        lateinit var findSavedShape: () -> View?
        lateinit var findSavedNameplate: () -> View?
        lateinit var findSavedWidth: () -> View?
        lateinit var findSavedFocusPos: () -> View?
        lateinit var findSavedAppsPath: () -> View?
        lateinit var findSavedMotion: () -> View?

        moodCard = makeCompactTile(
            ctx, settings, "mood", "Mood Presets",
            { MoodPresets.findMatchingPreset(settings)?.title ?: "${Themes.getTheme(settings.tileColor).name} Mix" },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(moodSubMenu, moodCard, findSavedMood, paletteCard) }.apply { tag = "customize_mood_btn" }

        backdropCard = makeCompactTile(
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
                baseline = settings.captureVisualSnapshot()
            },
            onLiveRefresh = onLiveRefresh,
            onCommitClose = {
                collapseSubMenu(moodSubMenu, false, false)
                moodCard.requestFocus()
            }
        )
        findSavedMood = moodLookup
        addSubMenuSlot(moodSubMenu)

        paletteCard = makeCompactTile(
            ctx, settings, "palette", "Glass Theme",
            { Themes.getTheme(settings.tileColor).name },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(paletteSubMenu, paletteCard, findSavedPalette, sizeCard) }

        accentCard = makeCompactTile(
            ctx, settings, "accent", "Accent Glow",
            { settings.accentName },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(accentSubMenu, accentCard, findSavedAccent, shapeCard) }

        addTwoColRow(paletteCard, accentCard)

        val (syncOrbs, paletteLookup) = InlineStyleSubMenus.populatePaletteOrbs(
            ctx, paletteSubMenu, settings, optH, gapH,
            getCommittedTheme = { baseline.tileColor },
            onLiveRefresh = onLiveRefresh,
            onCommit = { key ->
                baseline.tileColor = key
                collapseSubMenu(paletteSubMenu, false, false)
                paletteCard.requestFocus()
            }
        )
        findSavedPalette = paletteLookup
        addSubMenuSlot(paletteSubMenu)

        val (syncSwatches, accentLookup) = InlineStyleSubMenus.populateAccentSwatches(
            ctx, accentSubMenu, settings, optH, gapH,
            getCommittedColor = { baseline.accentColor },
            onLiveRefresh = onLiveRefresh,
            onCommit = { col, lbl ->
                baseline.accentColor = col
                baseline.accentName = lbl
                collapseSubMenu(accentSubMenu, false, false)
                accentCard.requestFocus()
            }
        )
        findSavedAccent = accentLookup
        addSubMenuSlot(accentSubMenu)

        // Priority 2: APP SHELF & STAGE
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "APP SHELF & STAGE")

        sizeCard = makeCompactTile(
            ctx, settings, "size", "Banner Size",
            { Themes.getTileSizeSpec(settings.tileSize).label },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(sizeSubMenu, sizeCard, findSavedSize, nameplateCard) }

        shapeCard = makeCompactTile(
            ctx, settings, "shapes", "Banner Shape",
            { Themes.TILE_SHAPES.find { it.key == settings.tileShape }?.label ?: Themes.TILE_SHAPES.first().label },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(shapeSubMenu, shapeCard, findSavedShape, widthCard) }

        addTwoColRow(sizeCard, shapeCard)

        findSavedSize = InlineStyleSubMenus.populateOptionChips(
            ctx, sizeSubMenu, settings, Themes.TILE_SIZES.map { it.key to it.label },
            optH = optH, gapH = gapH,
            getCommitted = { baseline.tileSize }, getCurrent = { settings.tileSize },
            onPreview = { settings.tileSize = it; onLiveRefresh() },
            onCommit = {
                baseline.tileSize = it; settings.tileSize = it; onLiveRefresh()
                collapseSubMenu(sizeSubMenu, false, false); sizeCard.requestFocus()
            }
        )
        addSubMenuSlot(sizeSubMenu)

        findSavedShape = InlineStyleSubMenus.populateOptionChips(
            ctx, shapeSubMenu, settings, Themes.TILE_SHAPES.map { spec -> spec.key to spec.label },
            optH = optH, gapH = gapH,
            getCommitted = { baseline.tileShape }, getCurrent = { settings.tileShape },
            onPreview = { settings.tileShape = it; onLiveRefresh() },
            onCommit = {
                baseline.tileShape = it; settings.tileShape = it; onLiveRefresh()
                collapseSubMenu(shapeSubMenu, false, false); shapeCard.requestFocus()
            }
        )
        addSubMenuSlot(shapeSubMenu)

        nameplateCard = makeCompactTile(
            ctx, settings, "tag", "App Names",
            { Themes.NAMEPLATE_MODES.find { it.key == settings.nameplateMode }?.label ?: Themes.NAMEPLATE_MODES.first().label },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(nameplateSubMenu, nameplateCard, findSavedNameplate, focusPosCard) }

        widthCard = makeCompactTile(
            ctx, settings, "panel", "Panel Width",
            { "${settings.panelWidthPct}%" },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(widthSubMenu, widthCard, findSavedWidth, appsPathCard) }

        addTwoColRow(nameplateCard, widthCard)

        findSavedNameplate = InlineStyleSubMenus.populateOptionChips(
            ctx, nameplateSubMenu, settings, Themes.NAMEPLATE_MODES.map { it.key to it.label },
            optH = optH, gapH = gapH,
            getCommitted = { baseline.nameplateMode }, getCurrent = { settings.nameplateMode },
            onPreview = { settings.nameplateMode = it; onLiveRefresh() },
            onCommit = {
                baseline.nameplateMode = it; settings.nameplateMode = it; onLiveRefresh()
                collapseSubMenu(nameplateSubMenu, false, false); nameplateCard.requestFocus()
            }
        )
        addSubMenuSlot(nameplateSubMenu)

        findSavedWidth = InlineStyleSubMenus.populateOptionChips(
            ctx, widthSubMenu, settings, Themes.PANEL_WIDTH_OPTIONS.map { it.toString() to "$it%" },
            optH = optH, gapH = gapH,
            getCommitted = { baseline.panelWidthPct.toString() }, getCurrent = { settings.panelWidthPct.toString() },
            onPreview = { settings.panelWidthPct = it.toIntOrNull() ?: baseline.panelWidthPct; onLiveRefresh() },
            onCommit = {
                val v = it.toIntOrNull() ?: baseline.panelWidthPct
                baseline.panelWidthPct = v; settings.panelWidthPct = v; onLiveRefresh()
                collapseSubMenu(widthSubMenu, false, false); widthCard.requestFocus()
            }
        )
        addSubMenuSlot(widthSubMenu)

        focusPosCard = makeCompactTile(
            ctx, settings, "focus_cell", "Focus Cell",
            {
                val cols = AppsShelfDesign.getCurrentColumnCount(ctx, settings)
                Themes.getFocusPositionSpec(settings.focusPosition).dynamicShortBadge(cols)
            },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(focusPosSubMenu, focusPosCard, findSavedFocusPos, hiddenCard) }

        appsPathCard = makeCompactTile(
            ctx, settings, "path", "Apps Path",
            { Themes.getAppsPathSpec(settings.appsPathMode).label },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(appsPathSubMenu, appsPathCard, findSavedAppsPath, hiddenCard) }

        addTwoColRow(focusPosCard, appsPathCard)

        findSavedFocusPos = InlineStyleSubMenus.populateOptionChips(
            ctx, focusPosSubMenu, settings,
            Themes.FOCUS_CELL_POSITIONS.map { it.key to it.label },
            optH = optH, gapH = gapH,
            getCommitted = { baseline.focusPosition }, getCurrent = { settings.focusPosition },
            onPreview = { settings.focusPosition = it; onLiveRefresh() },
            onCommit = {
                baseline.focusPosition = it; settings.focusPosition = it; onLiveRefresh()
                collapseSubMenu(focusPosSubMenu, false, false); focusPosCard.requestFocus()
            },
            getDynamicLabel = { key ->
                val cols = AppsShelfDesign.getCurrentColumnCount(ctx, settings)
                Themes.getFocusPositionSpec(key).dynamicLabel(cols)
            },
            syncRegistry = rowSyncCallbacks
        )
        addSubMenuSlot(focusPosSubMenu)

        findSavedAppsPath = InlineStyleSubMenus.populateOptionChips(
            ctx, appsPathSubMenu, settings,
            Themes.APPS_PATH_MODES.map { it.key to it.label },
            optH = optH, gapH = gapH,
            getCommitted = { baseline.appsPathMode }, getCurrent = { settings.appsPathMode },
            onPreview = { settings.appsPathMode = it; onLiveRefresh() },
            onCommit = {
                baseline.appsPathMode = it; settings.appsPathMode = it; onLiveRefresh()
                collapseSubMenu(appsPathSubMenu, false, false); appsPathCard.requestFocus()
            }
        )
        addSubMenuSlot(appsPathSubMenu)

        PanelSurfaceKit.addGlossyPillSlider(
            ctx = ctx,
            parent = panel,
            settings = settings,
            icon = "text_scale",
            title = "Text Scaling",
            initialPct = settings.textScalePct,
            minPct = Themes.TEXT_SCALE_RANGE.first,
            maxPct = Themes.TEXT_SCALE_RANGE.last,
            stepPct = Themes.TEXT_SCALE_STEP
        ) { pct ->
            settings.textScalePct = pct
            onLiveRefresh()
        }

        hiddenCard = makeCompactTile(
            ctx, settings, "eye", "Hidden Apps",
            { "${settings.getHiddenApps().size} Hidden" },
            isExpandable = false,
            syncRegistry = rowSyncCallbacks
        ) {
            onCloseDrawer()
            onOpenHidden()
        }
        hiddenCard.minimumHeight = tileH
        panel.addView(hiddenCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })

        // Priority 3: CLOCK, MOTION & PROFILE
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "CLOCK, MOTION & PROFILE")

        clockCard = makeCompactTile(
            ctx, settings, "clock", "Clock Widget",
            { Themes.getClockStyle(settings.clockStyle).label },
            isExpandable = false,
            syncRegistry = rowSyncCallbacks
        ) { onOpenClockSettings() }.apply { tag = PanelHub.TAG_CLOCK_TRIGGER }

        motionCard = makeCompactTile(
            ctx, settings, "bolt", "Focus Motion",
            { AnimationController.getSpec(settings.motionStyle).label },
            isExpandable = true,
            syncRegistry = rowSyncCallbacks
        ) { openSubMenuWithFocus(motionSubMenu, motionCard, findSavedMotion, greetingCard) }

        addTwoColRow(clockCard, motionCard)

        val (syncMotion, motionLookup) = InlineStyleSubMenus.populateMotionOptions(
            ctx, motionSubMenu, settings, optH, gapH,
            getCommittedMotion = { baseline.motionStyle },
            onLiveRefresh = onLiveRefresh,
            onCommit = { key ->
                baseline.motionStyle = key
                collapseSubMenu(motionSubMenu, false, false)
                motionCard.requestFocus()
            }
        )
        findSavedMotion = motionLookup
        addSubMenuSlot(motionSubMenu)

        profileCard = makeCompactTile(
            ctx, settings, "user", "Profile",
            { settings.userName.ifBlank { "TV" } },
            isExpandable = false,
            syncRegistry = rowSyncCallbacks
        ) { onEditProfile() }

        greetingCard = makeCompactTile(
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

        return PanelSurfaceKit.PanelLifecycle(
            onActivated = {
                // Keep snapshot baseline synced with committed external subpanel updates (e.g. Wallpaper / Clock subpanels).
                baseline = settings.captureVisualSnapshot()
                unifiedStyleListener()
            },
            onDeactivated = {
                val openBox = activeExpandedMenu
                if (openBox != null) collapseSubMenu(openBox, true, true)
            },
            findPreferredFocus = { moodCard }
        )
    }

    private fun resolveStudioBadge(icon: String, accent: Int): PanelSurfaceKit.IconBadgeStyle = when (icon) {
        "mood" -> PanelSurfaceKit.IconBadgeStyle("sparkle", Color.rgb(220, 234, 255), Color.rgb(124, 198, 248))
        "image" -> PanelSurfaceKit.IconBadgeStyle("image", Color.rgb(152, 214, 252), Color.rgb(198, 182, 248))
        "palette" -> PanelSurfaceKit.IconBadgeStyle("palette", Color.rgb(198, 182, 248), Color.rgb(236, 178, 206))
        "accent" -> PanelSurfaceKit.IconBadgeStyle("sun", Color.rgb(235, 204, 128), Color.rgb(154, 198, 245))
        "size" -> PanelSurfaceKit.IconBadgeStyle("grid", Color.rgb(138, 218, 248), Color.rgb(128, 224, 198))
        "shapes" -> PanelSurfaceKit.IconBadgeStyle("shapes", Color.rgb(218, 192, 248), Color.rgb(148, 188, 245))
        "tag" -> PanelSurfaceKit.IconBadgeStyle("tag", Color.rgb(242, 208, 132), Color.rgb(218, 172, 146))
        "panel" -> PanelSurfaceKit.IconBadgeStyle("panel", Color.rgb(188, 208, 248), Color.rgb(128, 198, 248))
        "focus_cell" -> PanelSurfaceKit.IconBadgeStyle("tv", Color.rgb(188, 214, 248), Color.rgb(128, 178, 245))
        "path" -> PanelSurfaceKit.IconBadgeStyle("path", Color.rgb(138, 224, 192), Color.rgb(134, 196, 248))
        "clock" -> PanelSurfaceKit.IconBadgeStyle("clock", Color.rgb(206, 222, 248), Color.rgb(148, 188, 245))
        "bolt" -> PanelSurfaceKit.IconBadgeStyle("bolt", Color.rgb(245, 208, 124), Color.rgb(138, 202, 255))
        "user" -> PanelSurfaceKit.IconBadgeStyle("user", Color.rgb(152, 214, 252), Color.rgb(182, 186, 248))
        "sparkle" -> PanelSurfaceKit.IconBadgeStyle("sun", Color.rgb(235, 204, 128), Color.rgb(218, 232, 255))
        "eye" -> PanelSurfaceKit.IconBadgeStyle("eye", Color.rgb(232, 178, 192), Color.rgb(235, 204, 128))
        else -> PanelSurfaceKit.resolveIconBadgeStyle(icon, accent)
    }

    private fun makeBadgeView(ctx: Context, style: PanelSurfaceKit.IconBadgeStyle, glyphDp: Int = 13): FrameLayout {
        val gSize = LayoutMetrics.dp(ctx, glyphDp)
        return FrameLayout(ctx).apply {
            background = PanelSurfaceKit.glassBadgeBg(ctx, style.primary, style.secondary, cornerRadiusDp = 7f)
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
        val padH = LayoutMetrics.dynamicSpace(ctx, 0.008f, 7, 11, true)
        val padV = LayoutMetrics.dynamicSpace(ctx, 0.004f, 4, 6, false)
        setPadding(padH, padV, padH, padV)
        isFocusable = true
        isClickable = true

        val badgeStyle = resolveStudioBadge(icon, settings.accentColor)
        val badgeView = makeBadgeView(ctx, badgeStyle, glyphDp = 12)

        val valPill = ContrastTextView(ctx).apply {
            text = getValueLabel()
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setPadding(LayoutMetrics.dp(ctx, 5), LayoutMetrics.dp(ctx, 2), LayoutMetrics.dp(ctx, 5), LayoutMetrics.dp(ctx, 2))
        }
        val valPillWrap = FrameLayout(ctx).apply {
            addView(valPill, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL))
        }
        val arrowTv = ContrastTextView(ctx).apply {
            tag = "card_arrow"
            text = if (isExpandable) "▾" else "›"
            LayoutMetrics.applyDynamicTextSize(
                this,
                if (isExpandable) LayoutMetrics.TypeRole.CAPTION else LayoutMetrics.TypeRole.BODY
            )
            typeface = Typeface.DEFAULT_BOLD
        }

        val topRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(badgeView, LinearLayout.LayoutParams(LayoutMetrics.dp(ctx, 19), LayoutMetrics.dp(ctx, 19)).apply {
                rightMargin = LayoutMetrics.dp(ctx, 4)
            })
            addView(valPillWrap, LinearLayout.LayoutParams(0, -2, 1f).apply {
                rightMargin = LayoutMetrics.dp(ctx, 3)
            })
            addView(arrowTv, LinearLayout.LayoutParams(-2, -2))
        }

        val titleTv = ContrastTextView(ctx).apply {
            text = title
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }

        val syncVisuals = {
            val focused = hasFocus()
            val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
            val cardCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, focused, settings.tileColor)
            val titleCol = Themes.getAdaptiveTextColor(cardCols, secondary = false, accentColor = settings.accentColor, backdropOverride = drawerBackdrop)
            background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, focused, settings.tileColor)
            titleTv.setTextColor(titleCol)
            valPill.text = getValueLabel()
            val pillFillCols = intArrayOf(
                LayoutMetrics.withAlpha(badgeStyle.primary, if (focused) 82 else 42),
                LayoutMetrics.withAlpha(badgeStyle.secondary, if (focused) 46 else 22)
            )
            val pillCol = if (focused) titleCol else Themes.getAdaptiveHighlightTextColor(pillFillCols, badgeStyle.primary, backdropOverride = drawerBackdrop)
            val arrowCol = if (focused) titleCol else Themes.getAdaptiveHighlightTextColor(cardCols, badgeStyle.primary, backdropOverride = drawerBackdrop)
            valPill.setTextColor(pillCol)
            valPill.background = PanelSurfaceKit.crystalGlassBg(
                ctx = ctx,
                fillColors = pillFillCols,
                accent = badgeStyle.primary,
                focused = focused,
                cornerRadiusDp = 999f,
                strokeDp = if (focused) 0.9f else 0.65f,
                sheenTopAlpha = if (focused) 48 else 26,
                diagonalSheenAlpha = 8
            )
            arrowTv.setTextColor(arrowCol)
            Themes.applySurfaceTextShadow(titleTv, cardCols, backdropOverride = drawerBackdrop)
            Themes.applySurfaceTextShadow(valPill, pillFillCols, backdropOverride = drawerBackdrop)
            Themes.applySurfaceTextShadow(arrowTv, cardCols, backdropOverride = drawerBackdrop)
        }
        syncVisuals()
        syncRegistry.add(syncVisuals)
        setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.035f, 7f)
            syncVisuals()
        }
        setOnClickListener { v ->
            onClick(v)
            syncVisuals()
        }

        addView(topRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = LayoutMetrics.dp(ctx, 2) })
        addView(titleTv, LinearLayout.LayoutParams(-1, -2))
    }

    // Opens the Greeting & Typography Studio dialog and refreshes rows cleanly in-place without rebuilding panel views.
    private fun showGreetingDialog(ctx: Context, settings: AppSettings, onLiveRefresh: () -> Unit, onRefreshSubtitles: () -> Unit) {
        val dialog = Dialog(ctx).apply { requestWindowFeature(Window.FEATURE_NO_TITLE) }
        val padH = LayoutMetrics.dynamicSpace(ctx, 0.022f, 16, 28, true)
        val padV = LayoutMetrics.dynamicSpace(ctx, 0.020f, 14, 22, false)
        val gap = LayoutMetrics.dynamicSpace(ctx, 0.010f, 6, 12, false)
        val dialogBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
        val primaryCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
        val secondaryCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true, secondary = true)

        var selectedStyle = settings.greetingStyle
        var selectedFont = settings.greetingFont

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
            background = PanelSurfaceKit.glassContainerBg(
                ctx = ctx,
                themeKey = settings.tileColor,
                accent = settings.accentColor,
                cornerRadiusDp = 24f,
                elevated = true,
                dialogStrong = true
            )
        }

        box.addView(ContrastTextView(ctx).apply {
            text = "Greeting & Font Studio"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.HEADING)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(primaryCol)
            Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true, strong = true)
            setPadding(0, 0, 0, gap)
        })

        val previewCardCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, active = true, themeKey = settings.tileColor)
        val previewTv = ContrastTextView(ctx).apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.SUBTITLE)
            gravity = Gravity.CENTER
            setTextColor(Themes.getAdaptiveTextColor(previewCardCols, secondary = false, accentColor = settings.accentColor, backdropOverride = dialogBackdrop))
            Themes.applySurfaceTextShadow(this, previewCardCols, strong = true, backdropOverride = dialogBackdrop)
            setPadding(padH, padV / 2, padH, padV / 2)
            background = PanelSurfaceKit.glassPillBg(ctx, settings.accentColor, focused = true, themeKey = settings.tileColor)
        }
        box.addView(previewTv, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap })

        val input = EditText(ctx).apply {
            isSingleLine = true
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
            hint = "Custom prefix (e.g. Namaste, Welcome)"
            setText(settings.greetingPhrase)
            setTextColor(primaryCol)
            setHintTextColor(secondaryCol)
            Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
            setPadding(padH / 2, padV / 2, padH / 2, padV / 2)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            background = PanelSurfaceKit.glassInputBg(ctx, settings.tileColor, settings.accentColor, cornerRadiusDp = 12f)
        }

        val updateLivePreview = {
            val name = settings.userName.ifBlank { "TV" }
            val textOut = when (selectedStyle) {
                "minimal" -> name
                "welcome" -> "Welcome Back, $name"
                "custom" -> "${input.text.toString().trim().ifBlank { "Hello" }}, $name"
                else -> "Good Morning, $name"
            }
            val fSpec = Themes.GREETING_FONTS.find { it.key == selectedFont } ?: Themes.GREETING_FONTS.first()
            previewTv.typeface = Typeface.create(fSpec.family, Typeface.BOLD)
            previewTv.text = textOut
            input.visibility = if (selectedStyle == "custom") View.VISIBLE else View.GONE
        }

        val styleRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val styleViews = ArrayList<ContrastTextView>()
        val chipPadH = LayoutMetrics.dp(ctx, 6)
        val chipPadV = LayoutMetrics.dp(ctx, 8)
        val idleChipCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, active = false, themeKey = settings.tileColor)
        val activeChipCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, active = true, themeKey = settings.tileColor)
        val idleChipText = Themes.getAdaptiveTextColor(idleChipCols, secondary = false, accentColor = settings.accentColor, backdropOverride = dialogBackdrop)
        val activeChipText = Themes.getAdaptiveTextColor(activeChipCols, secondary = false, accentColor = settings.accentColor, backdropOverride = dialogBackdrop)

        val syncChipVisual = { v: ContrastTextView, selected: Boolean ->
            val focused = v.hasFocus()
            val active = focused || selected
            val surfCols = if (active) activeChipCols else idleChipCols
            v.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor, focused = focused)
            v.setTextColor(if (active) activeChipText else idleChipText)
            Themes.applySurfaceTextShadow(v, surfCols, backdropOverride = dialogBackdrop)
        }

        Themes.GREETING_STYLES.forEachIndexed { idx, spec ->
            val chip = ContrastTextView(ctx).apply {
                text = spec.label
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isFocusable = true; isClickable = true
                setPadding(chipPadH, chipPadV, chipPadH, chipPadV)
                setOnClickListener {
                    selectedStyle = spec.key
                    styleViews.forEachIndexed { i, v ->
                        syncChipVisual(v, Themes.GREETING_STYLES[i].key == selectedStyle)
                    }
                    updateLivePreview()
                }
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 6f)
                    syncChipVisual(this, spec.key == selectedStyle)
                }
            }
            syncChipVisual(chip, spec.key == selectedStyle)
            styleViews.add(chip)
            styleRow.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (idx < Themes.GREETING_STYLES.lastIndex) rightMargin = gap / 2
            })
        }
        box.addView(styleRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap })

        val fontRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val fontViews = ArrayList<ContrastTextView>()
        Themes.GREETING_FONTS.forEachIndexed { idx, fSpec ->
            val chip = ContrastTextView(ctx).apply {
                text = fSpec.label
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
                typeface = Typeface.create(fSpec.family, Typeface.BOLD)
                gravity = Gravity.CENTER
                isFocusable = true; isClickable = true
                setPadding(chipPadH, chipPadV, chipPadH, chipPadV)
                setOnClickListener {
                    selectedFont = fSpec.key
                    fontViews.forEachIndexed { i, v ->
                        syncChipVisual(v, Themes.GREETING_FONTS[i].key == selectedFont)
                    }
                    updateLivePreview()
                }
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 6f)
                    syncChipVisual(this, fSpec.key == selectedFont)
                }
            }
            syncChipVisual(chip, fSpec.key == selectedFont)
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
        btnRow.addView(makeDialogBtn(ctx, settings, "Cancel", false, dialogBackdrop) { dialog.dismiss() }, LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap })
        btnRow.addView(makeDialogBtn(ctx, settings, "✓ Apply", true, dialogBackdrop) {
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

    private fun makeDialogBtn(
        ctx: Context,
        settings: AppSettings,
        label: String,
        highlight: Boolean,
        dialogBackdrop: IntArray,
        onClick: () -> Unit
    ) = ContrastTextView(ctx).apply {
        val idleCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, false, settings.tileColor)
        val activeCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, true, settings.tileColor)
        val normalCol = Themes.getAdaptiveTextColor(idleCols, secondary = false, accentColor = settings.accentColor, backdropOverride = dialogBackdrop)
        val activeCol = Themes.getAdaptiveTextColor(activeCols, secondary = false, accentColor = settings.accentColor, backdropOverride = dialogBackdrop)
        text = label
        LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        isFocusable = true
        isClickable = true
        val applyBtnState = { focused: Boolean ->
            val active = focused || highlight
            val surfCols = if (active) activeCols else idleCols
            background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor, focused = focused)
            setTextColor(if (active) activeCol else normalCol)
            Themes.applySurfaceTextShadow(this, surfCols, backdropOverride = dialogBackdrop)
        }
        applyBtnState(false)
        setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 6f)
            applyBtnState(f)
        }
        setOnClickListener { onClick() }
    }
}
