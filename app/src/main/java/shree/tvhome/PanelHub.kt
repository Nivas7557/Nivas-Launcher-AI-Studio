// Important instructions:
// - Coordinate drawer panels and live visual updates using persistent cached panels (zero removeAllViews or view recreations).
// - Preserve per-panel D-Pad focus state across subpanel transitions and derive drawer spacing from LayoutMetrics.

package shree.tvhome

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import shree.tvhome.design.AppsShelfDesign
import shree.tvhome.design.ContrastTextView
import shree.tvhome.design.VectorGlyphDesign
import shree.tvhome.panels.AlertsPowerPanel
import shree.tvhome.panels.AvatarEditorPanel
import shree.tvhome.panels.ClockWidgetPanel
import shree.tvhome.panels.PanelSurfaceKit
import shree.tvhome.panels.PictureAudioPanel
import shree.tvhome.panels.QuickControlsPanel
import shree.tvhome.panels.StyleCustomizePanel
import shree.tvhome.panels.WallpaperPanel
import shree.tvhome.panels.WifiPanel
import java.lang.ref.WeakReference

class PanelHub(
    private val context: Context,
    private val drawerLayout: LinearLayout,
    private val scrim: View,
    private val mainPage: View,
    private val settings: AppSettings,
    private val onLiveRefresh: () -> Unit,
    private val onWallpaperRefresh: () -> Unit,
    private val onPickWallpaper: () -> Unit,
    private val onPickProfilePic: () -> Unit,
    private val onOpenHiddenRibbon: () -> Unit
) {

    companion object {
        const val MODE_CUSTOMIZE = "customize"
        const val MODE_QUICK = "quick"
        const val MODE_WIFI = "wifi"
        const val MODE_ALERTS = "alerts"
        const val MODE_POWER = "power"
        const val MODE_WALLPAPER_EDIT = "wp_edit"
        const val MODE_CLOCK_WIDGET = "clock_widget_settings"
        const val MODE_SUB_INPUTS = "sub_inputs"
        const val MODE_SUB_PICTURE = "sub_picture"
        const val MODE_SUB_SOUND = "sub_sound"
        const val MODE_SUB_BLUETOOTH = "sub_bluetooth"
        const val MODE_SUB_STORAGE = "sub_storage"

        const val TAG_WALLPAPER_TRIGGER = "customize_wallpaper_btn"
        const val TAG_CLOCK_TRIGGER = "customize_clock_btn"
    }

    private data class PanelSpec(
        val mode: String,
        val icon: String,
        val title: String,
        val navTag: String,
        val render: (LinearLayout) -> PanelSurfaceKit.PanelLifecycle
    )

    private class CachedPanel(
        val scrollView: ScrollView,
        val panel: LinearLayout,
        val lifecycle: PanelSurfaceKit.PanelLifecycle,
        var lastFocusedView: WeakReference<View>? = null
    )

    private var returnFocusTagInDrawer: String? = null
    private val panelCache = HashMap<String, CachedPanel>()

    private var chromeBuilt = false
    private lateinit var backCrumb: TextView
    private lateinit var headerBadge: FrameLayout
    private lateinit var headerGlyph: VectorGlyphDesign
    private lateinit var headerTitleTv: TextView
    private lateinit var closeX: TextView
    private lateinit var dividerView: View
    private lateinit var contentFrame: FrameLayout
    private var activeBackTarget = MODE_CUSTOMIZE

    private val panelRegistry: List<PanelSpec> by lazy {
        listOf(
            PanelSpec(MODE_QUICK, "⚙  ", "Quick Settings", "nav_quick") { panel ->
                QuickControlsPanel.build(context, panel, settings) { target -> open(target) }
                PanelSurfaceKit.PanelLifecycle()
            },
            PanelSpec(MODE_CUSTOMIZE, "✦  ", "Customize Launcher", "nav_customize") { panel ->
                StyleCustomizePanel.build(
                    context, panel, settings, onLiveRefresh,
                    ::showProfileEditDialog,
                    onOpenWallpaper = { triggerTag ->
                        returnFocusTagInDrawer = triggerTag
                        open(MODE_WALLPAPER_EDIT)
                    },
                    onOpenHidden = onOpenHiddenRibbon,
                    onOpenClockSettings = {
                        returnFocusTagInDrawer = TAG_CLOCK_TRIGGER
                        open(MODE_CLOCK_WIDGET)
                    },
                    onCloseDrawer = ::close
                )
            },
            PanelSpec(MODE_CLOCK_WIDGET, "🕰️  ", "Clock Widget Settings", "nav_customize") { panel ->
                ClockWidgetPanel.build(context, panel, settings, onLiveRefresh) {
                    open(MODE_CUSTOMIZE)
                }
            },
            PanelSpec(MODE_WIFI, "📶  ", "Network & Internet", "nav_wifi") { panel ->
                WifiPanel.build(context, panel, settings)
            },
            PanelSpec(MODE_ALERTS, "🔔  ", "Alerts & Notifications", "nav_alerts") { panel ->
                AlertsPowerPanel.buildAlertsSubPanel(context, panel, settings)
            },
            PanelSpec(MODE_POWER, "⏻  ", "Power & System", "nav_power") { panel ->
                AlertsPowerPanel.build(
                    context, panel, settings,
                    onCloseDrawer = ::close,
                    onRestartLauncher = {
                        AppsShelfDesign.clearCache()
                        onLiveRefresh()
                    }
                )
                PanelSurfaceKit.PanelLifecycle()
            },
            PanelSpec(MODE_WALLPAPER_EDIT, "🖼  ", "Wallpaper Studio", "nav_customize") { panel ->
                WallpaperPanel.build(context, panel, settings, onWallpaperRefresh, onPickWallpaper) {
                    open(MODE_CUSTOMIZE)
                }
            },
            PanelSpec(MODE_SUB_INPUTS, "📺  ", "TV Inputs & HDMI", "nav_quick") { panel ->
                PictureAudioPanel.buildInputsSubPanel(context, panel, settings) { open(MODE_QUICK) }
                PanelSurfaceKit.PanelLifecycle()
            },
            PanelSpec(MODE_SUB_PICTURE, "☀  ", "Display & Sleep Timer", "nav_quick") { panel ->
                PictureAudioPanel.buildPictureAndDisplayPanel(context, panel, settings) { open(MODE_QUICK) }
                PanelSurfaceKit.PanelLifecycle()
            },
            PanelSpec(MODE_SUB_SOUND, "🔊  ", "Sound & Audio Out", "nav_quick") { panel ->
                PictureAudioPanel.buildSoundSubPanel(context, panel, settings) { open(MODE_QUICK) }
                PanelSurfaceKit.PanelLifecycle()
            },
            PanelSpec(MODE_SUB_BLUETOOTH, "🔵  ", "Bluetooth & Remotes", "nav_quick") { panel ->
                PictureAudioPanel.buildBluetoothPanel(context, panel, settings) { open(MODE_QUICK) }
            },
            PanelSpec(MODE_SUB_STORAGE, "💾  ", "Storage & Installed Apps", "nav_quick") { panel ->
                PictureAudioPanel.buildStorageAndAppsPanel(context, panel, settings) { open(MODE_QUICK) }
                PanelSurfaceKit.PanelLifecycle()
            }
        )
    }

    var isOpen = false
        private set
    private var currentMode = ""
    private var activeScroll: ScrollView? = null
    private var activePanel: LinearLayout? = null
    private var stageWidget: View? = null

    private var lastDrawerBgTheme = ""
    private var lastDrawerBgAccent = 0

    init {
        settings.addStyleListener {
            if (isOpen) {
                lastDrawerBgTheme = settings.tileColor
                lastDrawerBgAccent = settings.accentColor
                syncDrawerBackgroundAndChromeColors()
            }
        }
    }

    fun attachStageWidget(widget: View) {
        stageWidget = widget
    }

    fun getActivePanelView(): ViewGroup? = activePanel

    fun getParentNavTag(): String =
        panelRegistry.find { it.mode == currentMode }?.navTag ?: panelRegistry.first().navTag

    fun toggle(mode: String) {
        if (isOpen && mode == currentMode) close() else open(mode)
    }

    private fun setBodyFocusable(enabled: Boolean) {
        val body = (mainPage as? HomeScreen)?.bodyContainer ?: return
        body.descendantFocusability = if (enabled) {
            ViewGroup.FOCUS_AFTER_DESCENDANTS
        } else {
            ViewGroup.FOCUS_BLOCK_DESCENDANTS
        }
    }

    private fun syncBackCrumbStyle() {
        val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
        val focused = backCrumb.hasFocus()
        val cardCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, focused, settings.tileColor)
        backCrumb.setTextColor(
            Themes.getAdaptiveTextColor(cardCols, secondary = false, accentColor = settings.accentColor, backdropOverride = drawerBackdrop)
        )
        Themes.applySurfaceTextShadow(backCrumb, cardCols, backdropOverride = drawerBackdrop)
        backCrumb.background = PanelSurfaceKit.glassCardBg(context, settings.accentColor, focused, settings.tileColor)
    }

    private fun syncCloseBtnStyle() {
        val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
        val closeFocused = closeX.hasFocus()
        val closeCols = if (closeFocused) {
            intArrayOf(Color.argb(145, 255, 82, 98), Color.argb(105, 195, 36, 62))
        } else {
            intArrayOf(Color.argb(46, 255, 255, 255), Color.argb(24, 185, 210, 245))
        }
        val accentTint = if (closeFocused) Color.rgb(255, 96, 118) else settings.accentColor
        closeX.setTextColor(
            Themes.getAdaptiveTextColor(closeCols, secondary = false, accentColor = accentTint, backdropOverride = drawerBackdrop)
        )
        Themes.applySurfaceTextShadow(closeX, closeCols, backdropOverride = drawerBackdrop)
        closeX.background = closeBtnBg(closeFocused)
    }

    private fun syncDrawerBackgroundAndChromeColors() {
        drawerLayout.background = PanelSurfaceKit.glassContainerBg(
            context,
            themeKey = settings.tileColor,
            accent = settings.accentColor,
            cornerRadiusDp = 24f,
            elevated = true
        )
        if (chromeBuilt) {
            val primaryCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true)
            val secondaryCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true, secondary = true)
            headerTitleTv.setTextColor(primaryCol)
            Themes.applyPanelTextShadow(headerTitleTv, settings.tileColor, settings.accentColor, elevated = true, strong = true)
            dividerView.setBackgroundColor(LayoutMetrics.withAlpha(secondaryCol, 42))
            syncCloseBtnStyle()
            syncBackCrumbStyle()
        }
    }

    fun open(mode: String) {
        val wasOpen = isOpen
        val prevMode = currentMode
        val drawerHadFocus = drawerLayout.findFocus() != null

        if (prevMode.isNotEmpty() && prevMode != mode) {
            panelCache[prevMode]?.let { prev ->
                prev.panel.findFocus()?.let { f -> prev.lastFocusedView = WeakReference(f) }
                prev.lifecycle.onDeactivated()
            }
        }

        currentMode = mode
        isOpen = true
        setBodyFocusable(false)

        val screenW = context.resources.displayMetrics.widthPixels
        val minStageW = LayoutMetrics.dp(context, Themes.PANEL_MIN_WIDTH_DP)
        val dynamicDrawerW = maxOf(minStageW, (screenW * (settings.panelWidthPct / 100f)).toInt())
        drawerLayout.layoutParams.width = dynamicDrawerW
        drawerLayout.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        drawerLayout.isFocusable = false
        drawerLayout.clipChildren = true
        drawerLayout.clipToPadding = true
        drawerLayout.requestLayout()

        lastDrawerBgTheme = settings.tileColor
        lastDrawerBgAccent = settings.accentColor
        drawerLayout.outlineProvider = null

        scrim.setBackgroundColor(Color.argb(34, 4, 8, 18))
        scrim.visibility = View.VISIBLE
        drawerLayout.visibility = View.VISIBLE

        ensureDrawerChrome()
        syncDrawerBackgroundAndChromeColors()
        updateHeaderForMode(mode)

        val cached = getOrCreatePanel(mode)
        for ((m, entry) in panelCache) {
            entry.scrollView.visibility = if (m == mode) View.VISIBLE else View.GONE
        }
        activeScroll = cached.scrollView
        activePanel = cached.panel
        cached.lifecycle.onActivated()

        if (!wasOpen) {
            AnimationController.resetTransform(drawerLayout)
            AnimationController.animatePanelEnter(drawerLayout, stageWidget, dynamicDrawerW, settings.motionStyle) {}
        } else if (prevMode != mode) {
            cached.scrollView.let { v ->
                v.animate().cancel()
                v.alpha = 0f
                v.translationX = LayoutMetrics.dpF(context, 14f)
                v.animate().alpha(1f).translationX(0f)
                    .setDuration(190L)
                    .setInterpolator(LayoutMetrics.SILKY_EASE)
                    .start()
            }
        }

        if (!wasOpen || (prevMode != mode && drawerHadFocus)) {
            cached.panel.post {
                if (!isOpen || currentMode != mode) return@post
                val savedTag = if (mode == MODE_CUSTOMIZE) returnFocusTagInDrawer else null
                val target = savedTag?.let { cached.panel.findViewWithTag<View>(it) }
                    ?: cached.lastFocusedView?.get()?.takeIf { it.isAttachedToWindow && it.isShown && it.isFocusable }
                    ?: cached.lifecycle.findPreferredFocus()?.takeIf { it.isAttachedToWindow && it.isShown && it.isFocusable }
                    ?: FocusRouter.findPreferredFocus(cached.panel)
                    ?: FocusRouter.findFirstFocusable(cached.panel)
                if (savedTag != null) returnFocusTagInDrawer = null
                target?.requestFocus()
            }
        }
    }

    fun close() {
        if (!isOpen) return
        val returnTag = getParentNavTag()
        val drawerHeldFocus = drawerLayout.findFocus() != null
        panelCache[currentMode]?.let { cur ->
            cur.panel.findFocus()?.let { f -> cur.lastFocusedView = WeakReference(f) }
            cur.lifecycle.onDeactivated()
        }
        isOpen = false
        currentMode = ""
        returnFocusTagInDrawer = null
        val out = maxOf(LayoutMetrics.dp(context, 340), drawerLayout.width + LayoutMetrics.dp(context, 30))

        setBodyFocusable(true)

        AnimationController.animatePanelExit(drawerLayout, stageWidget, out, settings.motionStyle) {
            scrim.visibility = View.GONE
            drawerLayout.visibility = View.GONE
            if (drawerHeldFocus) mainPage.findViewWithTag<View>(returnTag)?.requestFocus()
        }
        drawerLayout.post { onLiveRefresh() }
    }

    fun showProfileEditDialog() {
        AvatarEditorPanel.show(context, settings, onPickProfilePic) {
            onLiveRefresh()
            if (isOpen && currentMode.isNotEmpty()) {
                panelCache[currentMode]?.lifecycle?.onActivated?.invoke()
            }
        }
    }

    private fun ensureDrawerChrome() {
        if (chromeBuilt) return
        chromeBuilt = true

        val padH = LayoutMetrics.dynamicSpace(context, ratio = 0.014f, minDp = 10, maxDp = 20, horizontal = true)
        val padV = LayoutMetrics.dynamicSpace(context, ratio = 0.016f, minDp = 10, maxDp = 20, horizontal = false)
        val closeSize = LayoutMetrics.dynamicSpace(context, ratio = 0.034f, minDp = 26, maxDp = 36, horizontal = false)
        drawerLayout.setPadding(padH, padV, padH, padV)

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(padH / 2, padV / 3, padH / 2, padV / 2)
        }

        backCrumb = ContrastTextView(context).apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = Typeface.DEFAULT_BOLD
            isFocusable = true
            isClickable = true
            visibility = View.GONE
            setPadding(padH / 2, padV / 4, padH / 2, padV / 4)
            setOnFocusChangeListener { v, f ->
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 6f)
                syncBackCrumbStyle()
            }
            setOnClickListener { open(activeBackTarget) }
        }
        topRow.addView(backCrumb, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = padH / 2 })

        val badgeSize = LayoutMetrics.dp(context, 30)
        val glyphSize = LayoutMetrics.dp(context, 17)
        headerGlyph = VectorGlyphDesign(context, "sparkle", settings.accentColor, settings.accentColor)
        headerBadge = FrameLayout(context).apply {
            addView(headerGlyph, FrameLayout.LayoutParams(glyphSize, glyphSize, Gravity.CENTER))
        }
        topRow.addView(headerBadge, LinearLayout.LayoutParams(badgeSize, badgeSize).apply { rightMargin = padH / 2 })

        headerTitleTv = ContrastTextView(context).apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.SUBTITLE)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        topRow.addView(headerTitleTv, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = padH / 3 })

        closeX = ContrastTextView(context).apply {
            text = "✕"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            setOnFocusChangeListener { v, f ->
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.12f, 6f)
                syncCloseBtnStyle()
            }
            setOnClickListener { close() }
        }
        topRow.addView(closeX, LinearLayout.LayoutParams(closeSize, closeSize))
        drawerLayout.addView(topRow)

        dividerView = View(context)
        drawerLayout.addView(
            dividerView,
            LinearLayout.LayoutParams(-1, LayoutMetrics.dp(context, 1)).apply { bottomMargin = padV / 2 }
        )

        contentFrame = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
        }
        drawerLayout.addView(contentFrame, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun updateHeaderForMode(mode: String) {
        val spec = panelRegistry.find { it.mode == mode } ?: panelRegistry.first()
        val isSubPanel = mode.startsWith("sub_") || mode == MODE_WALLPAPER_EDIT || mode == MODE_CLOCK_WIDGET
        if (isSubPanel) {
            val parentMode = if (mode == MODE_WALLPAPER_EDIT || mode == MODE_CLOCK_WIDGET) MODE_CUSTOMIZE else MODE_QUICK
            val parentLabel = if (mode == MODE_WALLPAPER_EDIT || mode == MODE_CLOCK_WIDGET) "Customize" else "Quick Settings"
            activeBackTarget = parentMode
            backCrumb.text = "‹ $parentLabel"
            backCrumb.visibility = View.VISIBLE
            syncBackCrumbStyle()
        } else {
            backCrumb.visibility = View.GONE
        }

        val headerBadgeStyle = PanelSurfaceKit.resolveIconBadgeStyle(spec.icon, settings.accentColor)
        headerBadge.background = PanelSurfaceKit.glassBadgeBg(
            context, headerBadgeStyle.primary, headerBadgeStyle.secondary, cornerRadiusDp = 7f
        )
        headerGlyph.setIcon(headerBadgeStyle.glyphKey, headerBadgeStyle.primary, headerBadgeStyle.secondary)
        headerTitleTv.text = spec.title
    }

    private fun getOrCreatePanel(mode: String): CachedPanel {
        panelCache[mode]?.let { return it }
        val padH = LayoutMetrics.dynamicSpace(context, ratio = 0.014f, minDp = 10, maxDp = 20, horizontal = true)
        val padV = LayoutMetrics.dynamicSpace(context, ratio = 0.016f, minDp = 10, maxDp = 20, horizontal = false)

        val scrollView = ScrollView(context).apply {
            isFocusable = false
            isFocusableInTouchMode = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            isVerticalScrollBarEnabled = false
            overScrollMode = ScrollView.OVER_SCROLL_NEVER
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
        }
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(padH / 2, padV / 2, padH / 2, padV)
        }
        scrollView.addView(panel)
        contentFrame.addView(scrollView, FrameLayout.LayoutParams(-1, -1))

        val spec = panelRegistry.find { it.mode == mode } ?: panelRegistry.first()
        val lifecycle = spec.render(panel)
        return CachedPanel(scrollView, panel, lifecycle).also { panelCache[mode] = it }
    }

    private fun closeBtnBg(focused: Boolean) = PanelSurfaceKit.crystalGlassBg(
        ctx = context,
        fillColors = if (focused) {
            intArrayOf(Color.argb(145, 255, 82, 98), Color.argb(105, 195, 36, 62))
        } else {
            intArrayOf(Color.argb(46, 255, 255, 255), Color.argb(24, 185, 210, 245))
        },
        accent = if (focused) Color.rgb(255, 96, 118) else settings.accentColor,
        focused = focused,
        isOval = true,
        rimTopAlpha = if (focused) 215 else 110,
        rimBottomAlpha = if (focused) 90 else 32,
        strokeDp = if (focused) 1.45f else 0.95f,
        sheenTopAlpha = if (focused) 72 else 46
    )
}
