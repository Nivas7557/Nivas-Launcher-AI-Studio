// Important instructions:
// - Keep top navigation free of favorite badges, hardcoded dimensions, or forced focus calls.
// - Release receivers, handlers, and animators cleanly on detach to keep RAM usage minimal.

package shree.tvhome

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import shree.tvhome.design.ContrastTextView
import shree.tvhome.design.GreetingCardDesign
import shree.tvhome.design.VectorGlyphDesign
import shree.tvhome.panels.PanelSurfaceKit
import kotlin.math.roundToInt

class TopHeaderBar(
    context: Context,
    private val settings: AppSettings,
    private val callbacks: NavCallbacks
) : FrameLayout(context) {

    interface NavCallbacks {
        fun onProfileClick()
        fun onVoiceSearch()
        fun onWifiClick()
        fun onAlertsClick()
        fun onCustomizeClick()
        fun onQuickSettingsClick()
        fun onPowerClick()
    }

    private data class NavActionSpec(
        val kind: String,
        val icon: String,
        val label: String?,
        val tint: Int,
        val secondaryTint: Int,
        val tag: String,
        val onClick: () -> Unit
    )

    private val avatarImageView: ImageView
    private val avatarInitialTv: TextView
    private val greetingCard: GreetingCardDesign
    private val nudgeOverlayBubble: TextView
    private lateinit var ramTv: TextView
    private lateinit var wifiPill: LinearLayout
    private lateinit var wifiIconView: VectorGlyphDesign
    private lateinit var wifiLabelTv: TextView
    private lateinit var wifiBubbleTv: TextView

    private var receiverRegistered = false
    private val handler = Handler(Looper.getMainLooper())
    private var swingAnim: ValueAnimator? = null
    private var breatheAnim: ValueAnimator? = null
    private var wifiStateMode = -1
    private var showConnectingAlt = false
    private var lastShownSsid = ""

    // Refreshes RAM and Wi-Fi indicators on system time or Wi-Fi state broadcasts.
    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            syncLiveStatus(refreshProfile = false)
        }
    }

    // Cycles status text or disconnected bubble smoothly while Wi-Fi is enabling or offline.
    private val cycleRunnable = object : Runnable {
        override fun run() {
            if (!::wifiLabelTv.isInitialized) return
            if (wifiStateMode == 1) {
                showConnectingAlt = !showConnectingAlt
                wifiLabelTv.animate().alpha(0f).setDuration(180L).withEndAction {
                    wifiLabelTv.text = if (showConnectingAlt) "Connecting..." else "WI-FI"
                    wifiLabelTv.animate().alpha(1f).setDuration(220L).start()
                }.start()
                handler.postDelayed(this, 1600L)
            } else if (wifiStateMode == 0) {
                triggerMistBubbleCycle()
                handler.postDelayed(this, 10_000L)
            }
        }
    }

    // Builds the profile/greeting hero group and right-side navigation controls using dynamic sizing.
    init {
        clipChildren = false
        clipToPadding = false

        val barHeight = LayoutMetrics.dynamicSpace(context, ratio = Themes.HEADER_BAR_HEIGHT_RATIO, minDp = Themes.HEADER_BAR_MIN_DP, maxDp = Themes.HEADER_BAR_MAX_DP, horizontal = false)
        val avatarSize = (barHeight * Themes.AVATAR_SIZE_MULTIPLIER).roundToInt()
        val navGap = LayoutMetrics.dynamicSpace(context, ratio = 0.008f, minDp = 5, maxDp = 12, horizontal = true)
        val seamGap = LayoutMetrics.dpF(context, 4f)
        val avatarRadius = avatarSize / 2f

        val rightControls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val navItems = listOf(
            NavActionSpec("pill", "mic", "Voice Search", Color.rgb(72, 208, 255), Color.rgb(162, 128, 255), "nav_voice") { callbacks.onVoiceSearch() },
            NavActionSpec("ram", "bolt", "RAM", Color.rgb(255, 212, 72), Color.rgb(255, 118, 68), "nav_ram") {
                System.gc()
                updateRamInfo()
                Toast.makeText(context, ramTv.text, Toast.LENGTH_SHORT).show()
            },
            NavActionSpec("wifi", "wifi", "WI-FI", Color.rgb(88, 215, 255), Color.rgb(138, 245, 205), "nav_wifi") { callbacks.onWifiClick() },
            NavActionSpec("circle", "bell", null, Color.rgb(255, 210, 78), Color.rgb(255, 116, 122), "nav_alerts") { callbacks.onAlertsClick() },
            NavActionSpec("circle", "sparkle", null, Color.rgb(208, 122, 255), Color.rgb(72, 224, 245), "nav_customize") { callbacks.onCustomizeClick() },
            NavActionSpec("circle", "gear", null, Color.rgb(74, 225, 198), Color.rgb(122, 178, 255), "nav_quick") { callbacks.onQuickSettingsClick() },
            NavActionSpec("circle", "power", null, Color.rgb(255, 102, 128), Color.rgb(255, 178, 86), "nav_power") { callbacks.onPowerClick() }
        )

        navItems.forEachIndexed { index, spec ->
            val leftPad = if (index == 0) 0 else navGap
            val view = when (spec.kind) {
                "ram" -> buildRamPill(spec)
                "wifi" -> buildWifiWidget(spec, barHeight)
                "circle" -> makeVectorCircleButton(spec.icon, spec.tint, spec.secondaryTint, spec.tag, spec.onClick)
                else -> makeVectorPill(spec.icon, spec.label.orEmpty(), spec.tint, spec.secondaryTint, spec.tag, spec.onClick)
            }
            val lpSpec = if (spec.kind == "circle") {
                LinearLayout.LayoutParams(barHeight, barHeight)
            } else {
                LinearLayout.LayoutParams(-2, barHeight)
            }.apply { leftMargin = leftPad }
            rightControls.addView(view, lpSpec)
        }

        val profileHeroGroup = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
        }

        val greetingPadStart = (avatarRadius + seamGap + LayoutMetrics.dpF(context, 10f)).roundToInt()
        val greetingPadEnd = LayoutMetrics.dynamicSpace(context, ratio = 0.014f, minDp = 12, maxDp = 22, horizontal = true)
        val greetingPadV = LayoutMetrics.dynamicSpace(context, ratio = 0.01f, minDp = 5, maxDp = 10, horizontal = false)
        val greetingH = LayoutMetrics.dynamicSpace(context, ratio = 0.060f, minDp = 40, maxDp = 52, horizontal = false)

        greetingCard = GreetingCardDesign(context, settings.userName, settings.greetingPhrase, settings.accentColor, settings.tileColor).apply {
            minimumHeight = greetingH
            setPadding(greetingPadStart, greetingPadV, greetingPadEnd, greetingPadV)
        }
        profileHeroGroup.addView(
            greetingCard,
            LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL).apply {
                leftMargin = avatarRadius.roundToInt()
            }
        )

        avatarInitialTv = ContrastTextView(context).apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.AVATAR_INITIAL)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val avatarFrame = FrameLayout(context).apply {
            tag = "nav_profile"
            isFocusable = true
            isClickable = true
            outlineProvider = null
            val syncAvatarBg = { focused: Boolean ->
                val spec = Themes.getAccentSpec(settings.accentColor, settings.accentName)
                val cols = intArrayOf(
                    LayoutMetrics.withAlpha(spec.gradientColors.first(), if (focused) 185 else 135),
                    LayoutMetrics.withAlpha(spec.gradientColors.last(), if (focused) 145 else 95)
                )
                background = PanelSurfaceKit.crystalGlassBg(
                    ctx = context,
                    fillColors = cols,
                    accent = settings.accentColor,
                    focused = focused,
                    isOval = true,
                    rimTopAlpha = if (focused) 235 else 165,
                    rimBottomAlpha = if (focused) 125 else 58,
                    strokeDp = if (focused) 2.0f else 1.25f,
                    sheenTopAlpha = if (focused) 82 else 62
                )
                avatarInitialTv.setTextColor(Themes.getAdaptiveTextColor(cols, secondary = false, accentColor = settings.accentColor))
                Themes.applySurfaceTextShadow(avatarInitialTv, cols, strong = true)
            }
            syncAvatarBg(false)
            setOnFocusChangeListener { v, f ->
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.08f, 12f)
                syncAvatarBg(f)
            }
            setOnClickListener { callbacks.onProfileClick() }
        }
        avatarImageView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        avatarFrame.addView(avatarInitialTv, LayoutParams(-1, -1))
        avatarFrame.addView(avatarImageView, LayoutParams(-1, -1))

        profileHeroGroup.addView(
            avatarFrame,
            LayoutParams(avatarSize, avatarSize, Gravity.START or Gravity.CENTER_VERTICAL)
        )

        profileHeroGroup.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val relCenterX = (avatarFrame.left + avatarFrame.width / 2f) - greetingCard.left
            val relCenterY = (avatarFrame.top + avatarFrame.height / 2f) - greetingCard.top
            val cutoutR = (avatarFrame.width / 2f) + seamGap
            greetingCard.setAvatarCutout(relCenterX, relCenterY, cutoutR)
        }

        nudgeOverlayBubble = ContrastTextView(context).apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Themes.getPrimaryTextColor(settings.tileColor))
            Themes.applyCrispTextShadow(this, settings.tileColor, strong = true)
            setPadding(greetingPadEnd, greetingPadV / 2, greetingPadEnd, greetingPadV / 2)
            isSingleLine = true
            elevation = LayoutMetrics.dpF(context, 10f)
            visibility = View.GONE
        }
        greetingCard.attachOverlayBubble(nudgeOverlayBubble)

        addView(rightControls, LayoutParams(-2, barHeight, Gravity.END or Gravity.CENTER_VERTICAL))
        // Allow profileHeroGroup to wrap the full circular avatar height cleanly without vertical clipping.
        addView(profileHeroGroup, LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL))


        post { syncGreetingCardMaxWidth() }

        syncLiveStatus(refreshProfile = true)
        val syncGreetingAccent = {
            greetingCard.setThemeContext(settings.tileColor, settings.accentColor)
            nudgeOverlayBubble.setTextColor(Themes.getPrimaryTextColor(settings.tileColor))
            Themes.applyCrispTextShadow(nudgeOverlayBubble, settings.tileColor, strong = true)
            val focused = avatarFrame.hasFocus()
            val spec = Themes.getAccentSpec(settings.accentColor, settings.accentName)
            val cols = intArrayOf(
                LayoutMetrics.withAlpha(spec.gradientColors.first(), if (focused) 185 else 135),
                LayoutMetrics.withAlpha(spec.gradientColors.last(), if (focused) 145 else 95)
            )
            avatarFrame.background = PanelSurfaceKit.crystalGlassBg(
                ctx = context,
                fillColors = cols,
                accent = settings.accentColor,
                focused = focused,
                isOval = true,
                rimTopAlpha = if (focused) 235 else 165,
                rimBottomAlpha = if (focused) 125 else 58,
                strokeDp = if (focused) 2.0f else 1.25f,
                sheenTopAlpha = if (focused) 82 else 62
            )
            avatarInitialTv.setTextColor(Themes.getAdaptiveTextColor(cols, secondary = false, accentColor = settings.accentColor))
            Themes.applySurfaceTextShadow(avatarInitialTv, cols, strong = true)
        }
        settings.addStyleListener(syncGreetingAccent)
        addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(syncGreetingAccent) }
        })
    }

    private fun buildRamPill(spec: NavActionSpec): View {
        ramTv = makeText(spec.label.orEmpty(), LayoutMetrics.TypeRole.BODY, Themes.getPrimaryTextColor(settings.tileColor), true)
        val padH = LayoutMetrics.dynamicSpace(context, ratio = 0.012f, minDp = 10, maxDp = 16, horizontal = true)
        val iconSize = LayoutMetrics.dynamicSpace(context, ratio = 0.022f, minDp = 14, maxDp = 19, horizontal = false)
        return LinearLayout(context).apply {
            tag = spec.tag
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(padH, 0, padH, 0)
            isFocusable = true
            isClickable = true
            addView(VectorGlyphDesign(context, spec.icon, spec.tint, spec.secondaryTint), LinearLayout.LayoutParams(iconSize, iconSize).apply {
                rightMargin = padH / 2
            })
            addView(ramTv)
            val syncVisual = {
                val f = hasFocus()
                val pillCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, f, settings.tileColor)
                background = pillBg(f, settings.accentColor)
                ramTv.setTextColor(Themes.getAdaptiveTextColor(pillCols, secondary = false, accentColor = settings.accentColor))
                Themes.applySurfaceTextShadow(ramTv, pillCols)
            }
            syncVisual()
            settings.addStyleListener(syncVisual)
            addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(syncVisual) }
            })
            setOnFocusChangeListener { v, f ->
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.06f, 6f)
                syncVisual()
            }
            setOnClickListener { spec.onClick() }
        }
    }

    private fun buildWifiWidget(spec: NavActionSpec, barHeight: Int): View {
        val wifiWrapper = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
        }
        val padH = LayoutMetrics.dynamicSpace(context, ratio = 0.012f, minDp = 10, maxDp = 18, horizontal = true)
        val iconSize = LayoutMetrics.dynamicSpace(context, ratio = 0.024f, minDp = 14, maxDp = 19, horizontal = false)
        wifiIconView = VectorGlyphDesign(context, spec.icon, spec.tint, spec.secondaryTint)
        wifiLabelTv = makeText(spec.label.orEmpty(), LayoutMetrics.TypeRole.BODY, Themes.getPrimaryTextColor(settings.tileColor), true)
        wifiPill = LinearLayout(context).apply {
            tag = spec.tag
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(padH, 0, padH, 0)
            isFocusable = true
            isClickable = true
            addView(wifiIconView, LinearLayout.LayoutParams(iconSize, iconSize).apply {
                rightMargin = padH / 2
            })
            addView(wifiLabelTv)
            val syncWifiBg = {
                val f = hasFocus()
                if (wifiStateMode == 2) {
                    val green = Color.rgb(46, 232, 138)
                    val greenCols = if (f) {
                        intArrayOf(Color.argb(122, 34, 152, 96), Color.argb(82, 18, 98, 64))
                    } else {
                        intArrayOf(Color.argb(72, 24, 118, 76), Color.argb(42, 14, 72, 48))
                    }
                    background = PanelSurfaceKit.crystalGlassBg(
                        ctx = context,
                        fillColors = greenCols,
                        accent = green,
                        focused = f,
                        cornerRadiusDp = 999f,
                        rimTopAlpha = if (f) 215 else 135,
                        rimBottomAlpha = if (f) 115 else 52,
                        strokeDp = if (f) 1.45f else 1.0f,
                        sheenTopAlpha = if (f) 68 else 46
                    )
                    wifiLabelTv.setTextColor(Themes.getAdaptiveTextColor(greenCols, secondary = false, accentColor = green))
                    Themes.applySurfaceTextShadow(wifiLabelTv, greenCols, strong = true)
                    if (::wifiBubbleTv.isInitialized) {
                        val bubbleCols = intArrayOf(Color.argb(176, 16, 78, 54), Color.argb(144, 10, 52, 38))
                        wifiBubbleTv.setTextColor(Themes.getAdaptiveTextColor(bubbleCols, secondary = false, accentColor = green))
                        Themes.applySurfaceTextShadow(wifiBubbleTv, bubbleCols, strong = false)
                    }
                } else {
                    val pillAccent = if (wifiStateMode == 1) Color.rgb(92, 184, 255) else settings.accentColor
                    val active = f || wifiStateMode == 1
                    val pillCols = PanelSurfaceKit.glassCardFillColors(pillAccent, active, settings.tileColor)
                    background = pillBg(active, pillAccent)
                    wifiLabelTv.setTextColor(Themes.getAdaptiveTextColor(pillCols, secondary = false, accentColor = pillAccent))
                    Themes.applySurfaceTextShadow(wifiLabelTv, pillCols)
                    if (::wifiBubbleTv.isInitialized) {
                        val mistCols = intArrayOf(Color.argb(102, 105, 165, 235), Color.argb(58, 55, 95, 165))
                        wifiBubbleTv.setTextColor(Themes.getAdaptiveTextColor(mistCols, secondary = false, accentColor = settings.accentColor))
                        Themes.applySurfaceTextShadow(wifiBubbleTv, mistCols, strong = true)
                    }
                }
            }
            syncWifiBg()
            settings.addStyleListener(syncWifiBg)
            addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(syncWifiBg) }
            })
            setOnFocusChangeListener { v, f ->
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.07f, 8f)
                syncWifiBg()
            }
            setOnClickListener { spec.onClick() }
        }

        wifiWrapper.addView(wifiPill, LayoutParams(-2, barHeight, Gravity.TOP or Gravity.CENTER_HORIZONTAL))

        val bubbleTop = barHeight + LayoutMetrics.dynamicSpace(context, ratio = 0.008f, minDp = 4, maxDp = 8, horizontal = false)
        val bubblePadH = LayoutMetrics.dynamicSpace(context, ratio = 0.008f, minDp = 8, maxDp = 13, horizontal = true)
        val bubblePadV = LayoutMetrics.dynamicSpace(context, ratio = 0.004f, minDp = 2, maxDp = 5, horizontal = false)
        val bubbleMaxW = LayoutMetrics.dynamicSpace(context, ratio = 0.15f, minDp = 130, maxDp = 200, horizontal = true)

        wifiBubbleTv = ContrastTextView(context).apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Themes.getPrimaryTextColor(settings.tileColor))
            Themes.applyCrispTextShadow(this, settings.tileColor, strong = true)
            setPadding(bubblePadH, bubblePadV, bubblePadH, bubblePadV)
            maxWidth = bubbleMaxW
            ellipsize = TextUtils.TruncateAt.END
            isSingleLine = true
            visibility = View.GONE
        }
        wifiWrapper.addView(
            wifiBubbleTv,
            LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = bubbleTop }
        )
        return wifiWrapper
    }

    fun createFloatingNudgeView(): TextView = nudgeOverlayBubble

    // Refreshes profile avatar bitmap or initial fallback safely.
    fun refreshProfileAvatar() {
        // Resolve initial dynamically from AppSettings device/profile name without hardcoded letter fallbacks.
        val cleanName = settings.userName.trim()
        val initial = cleanName.firstOrNull()?.uppercaseChar()?.toString() ?: "S"
        avatarInitialTv.text = initial

        val picUriStr = settings.profilePicUri
        if (!picUriStr.isNullOrEmpty()) {
            try {
                val uri = Uri.parse(picUriStr)
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                val rawBmp = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                if (rawBmp != null) {
                    val circ = makeCircularBitmap(rawBmp)
                    if (!rawBmp.isRecycled) rawBmp.recycle()
                    avatarImageView.setImageBitmap(circ)
                    avatarImageView.scaleX = 1.0f
                    avatarImageView.scaleY = 1.0f
                    avatarImageView.visibility = View.VISIBLE
                    avatarInitialTv.visibility = View.GONE
                    return
                }
            } catch (_: Exception) {}
        }
        avatarImageView.visibility = View.GONE
        avatarInitialTv.visibility = View.VISIBLE
    }

    private fun makeCircularBitmap(src: Bitmap): Bitmap {
        val outSize = 240
        val output = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val cx = outSize / 2f
        val cy = outSize / 2f
        val r = outSize / 2f

        val clipPath = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        canvas.clipPath(clipPath)

        val zoom = settings.profilePicZoom
        val panX = settings.profilePicPanX
        val panY = settings.profilePicPanY

        val baseScale = maxOf(outSize.toFloat() / src.width, outSize.toFloat() / src.height)
        val finalScale = baseScale * zoom

        val matrix = Matrix().apply {
            postTranslate(-src.width / 2f, -src.height / 2f)
            postScale(finalScale, finalScale)
            postTranslate(cx + (panX * r), cy + (panY * r))
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, matrix, paint)
        return output
    }

    private fun syncLiveStatus(refreshProfile: Boolean) {
        if (refreshProfile) refreshProfileAvatar()
        refreshGreeting()
        updateRamInfo()
        updateWifiVisualState()
    }

    private fun updateRamInfo() {
        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
            val memInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memInfo)
            val total = memInfo.totalMem.coerceAtLeast(1L)
            val used = (total - memInfo.availMem).coerceAtLeast(0L)
            val pct = ((used.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(1, 99)
            ramTv.text = "RAM $pct%"
        } catch (_: Exception) {
            ramTv.text = "RAM"
        }
    }

    @Suppress("DEPRECATION")
    private fun updateWifiVisualState() {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val connectedSsid = Themes.getConnectedSsid(context).takeIf { it != "Wi-Fi" }
        val isWifiEnabling = try { wm?.wifiState == WifiManager.WIFI_STATE_ENABLING } catch (_: Exception) { false }

        val newMode = when {
            connectedSsid != null -> 2
            isWifiEnabling -> 1
            else -> 0
        }

        if (newMode == wifiStateMode && (newMode != 2 || connectedSsid == lastShownSsid)) return
        wifiStateMode = newMode
        lastShownSsid = connectedSsid ?: ""

        handler.removeCallbacks(cycleRunnable)
        swingAnim?.cancel()
        breatheAnim?.cancel()
        wifiPill.scaleX = 1f
        wifiPill.scaleY = 1f
        wifiPill.alpha = 1f

        when (newMode) {
            2 -> {
                val green = Color.rgb(46, 232, 138)
                wifiIconView.setIcon("wifi", green, Color.rgb(122, 250, 215))
                wifiLabelTv.text = "WI-FI"
                val f = wifiPill.hasFocus()
                val greenCols = if (f) {
                    intArrayOf(Color.argb(122, 34, 152, 96), Color.argb(82, 18, 98, 64))
                } else {
                    intArrayOf(Color.argb(72, 24, 118, 76), Color.argb(42, 14, 72, 48))
                }
                wifiLabelTv.setTextColor(Themes.getAdaptiveTextColor(greenCols, secondary = false, accentColor = green))
                Themes.applySurfaceTextShadow(wifiLabelTv, greenCols, strong = true)
                wifiPill.background = PanelSurfaceKit.crystalGlassBg(
                    ctx = context,
                    fillColors = greenCols,
                    accent = green,
                    focused = f,
                    cornerRadiusDp = 999f,
                    rimTopAlpha = if (f) 215 else 135,
                    rimBottomAlpha = if (f) 115 else 52,
                    strokeDp = if (f) 1.45f else 1.0f,
                    sheenTopAlpha = if (f) 68 else 46
                )
                val bubbleCols = intArrayOf(Color.argb(176, 16, 78, 54), Color.argb(144, 10, 52, 38))
                wifiBubbleTv.text = connectedSsid
                wifiBubbleTv.setTextColor(Themes.getAdaptiveTextColor(bubbleCols, secondary = false, accentColor = green))
                Themes.applySurfaceTextShadow(wifiBubbleTv, bubbleCols, strong = false)
                wifiBubbleTv.alpha = 1f
                wifiBubbleTv.translationY = 0f
                wifiBubbleTv.scaleX = 1f
                wifiBubbleTv.scaleY = 1f
                wifiBubbleTv.background = PanelSurfaceKit.crystalGlassBg(
                    ctx = context,
                    fillColors = bubbleCols,
                    accent = green,
                    focused = false,
                    cornerRadiusDp = 12f,
                    rimTopAlpha = 185,
                    rimBottomAlpha = 68,
                    strokeDp = 1.0f,
                    sheenTopAlpha = 52
                )
                wifiBubbleTv.visibility = View.VISIBLE
                startPendulumSwing()
            }
            1 -> {
                val enablingTint = Color.rgb(92, 184, 255)
                val pillCols = PanelSurfaceKit.glassCardFillColors(enablingTint, true, settings.tileColor)
                wifiIconView.setIcon("wifi", enablingTint, Color.rgb(165, 232, 255))
                wifiLabelTv.setTextColor(Themes.getAdaptiveTextColor(pillCols, secondary = false, accentColor = enablingTint))
                Themes.applySurfaceTextShadow(wifiLabelTv, pillCols)
                wifiBubbleTv.visibility = View.GONE
                wifiPill.background = pillBg(true, enablingTint)
                breatheAnim = ValueAnimator.ofFloat(0.96f, 1.04f).apply {
                    duration = 950L
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    interpolator = AccelerateDecelerateInterpolator()
                    addUpdateListener {
                        val s = it.animatedValue as Float
                        wifiPill.scaleX = s
                        wifiPill.scaleY = s
                    }
                    start()
                }
                handler.post(cycleRunnable)
            }
            else -> {
                val f = wifiPill.hasFocus()
                val pillCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, f, settings.tileColor)
                wifiIconView.setIcon("wifi", Color.rgb(88, 215, 255), Color.rgb(138, 245, 205))
                wifiLabelTv.text = "WI-FI"
                wifiLabelTv.setTextColor(Themes.getAdaptiveTextColor(pillCols, secondary = false, accentColor = settings.accentColor))
                Themes.applySurfaceTextShadow(wifiLabelTv, pillCols)
                wifiPill.background = pillBg(f, settings.accentColor)
                wifiBubbleTv.rotation = 0f
                handler.post(cycleRunnable)
            }
        }
    }

    private fun startPendulumSwing() {
        wifiBubbleTv.post {
            wifiBubbleTv.pivotX = wifiBubbleTv.width / 2f
            wifiBubbleTv.pivotY = 0f
            swingAnim = ValueAnimator.ofFloat(-4f, 4f).apply {
                duration = 2100L
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener { wifiBubbleTv.rotation = it.animatedValue as Float }
                start()
            }
        }
    }

    private fun triggerMistBubbleCycle() {
        wifiBubbleTv.animate().cancel()
        val mistCols = intArrayOf(Color.argb(102, 105, 165, 235), Color.argb(58, 55, 95, 165))
        wifiBubbleTv.text = "○"
        wifiBubbleTv.setTextColor(Themes.getAdaptiveTextColor(mistCols, secondary = false, accentColor = settings.accentColor))
        Themes.applySurfaceTextShadow(wifiBubbleTv, mistCols, strong = true)
        wifiBubbleTv.background = PanelSurfaceKit.crystalGlassBg(
            ctx = context,
            fillColors = mistCols,
            accent = Color.rgb(165, 215, 255),
            focused = false,
            cornerRadiusDp = 12f,
            rimTopAlpha = 145,
            rimBottomAlpha = 42,
            strokeDp = 0.9f,
            sheenTopAlpha = 52
        )

        val dropY = LayoutMetrics.dynamicSpace(context, ratio = 0.015f, minDp = 8, maxDp = 14, horizontal = false).toFloat()
        wifiBubbleTv.visibility = View.VISIBLE
        wifiBubbleTv.alpha = 0f
        wifiBubbleTv.translationY = -dropY
        wifiBubbleTv.scaleX = 0.88f
        wifiBubbleTv.scaleY = 0.88f
        wifiBubbleTv.animate()
            .alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setDuration(420L)
            .setInterpolator(LayoutMetrics.FLUID_SPRING)
            .start()

        handler.postDelayed({
            if (wifiStateMode == 0 && wifiBubbleTv.visibility == View.VISIBLE) {
                wifiBubbleTv.animate()
                    .alpha(0f)
                    .translationY(-dropY)
                    .scaleX(1.16f)
                    .scaleY(0.80f)
                    .setDuration(650L)
                    .setInterpolator(LayoutMetrics.SILKY_EASE)
                    .withEndAction { wifiBubbleTv.visibility = View.GONE }
                    .start()
            }
        }, 4200L)
    }

    private fun syncGreetingCardMaxWidth() {
        val barH = LayoutMetrics.dynamicSpace(context, ratio = Themes.HEADER_BAR_HEIGHT_RATIO, minDp = Themes.HEADER_BAR_MIN_DP, maxDp = Themes.HEADER_BAR_MAX_DP, horizontal = false)
        val avatarSize = (barH * Themes.AVATAR_SIZE_MULTIPLIER).roundToInt()
        val rightControls = getChildAt(0) ?: return
        val minGap = LayoutMetrics.dynamicSpace(context, ratio = 0.015f, minDp = 12, maxDp = 24, horizontal = true)
        val availableForLeft = width - rightControls.width - minGap
        if (width > 0 && rightControls.width > 0 && availableForLeft > avatarSize + minGap * 2) {
            val maxCardW = (availableForLeft - minGap - (avatarSize / 2f)).roundToInt().coerceAtLeast(LayoutMetrics.dp(context, 90))
            greetingCard.setMaxCardWidth(maxCardW)
        }
    }

    // Refreshes greetingCard with Greeting Studio style & font family while keeping original avatar cutout & air-fog.
    fun refreshGreeting() {
        val fontSpec = Themes.GREETING_FONTS.find { it.key == settings.greetingFont }
            ?: Themes.GREETING_FONTS.first()
        greetingCard.updateGreeting(
            name = settings.userName,
            phrase = settings.greetingPhrase,
            styleKey = settings.greetingStyle,
            fontFamily = fontSpec.family
        )
        post { syncGreetingCardMaxWidth() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION)
                addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(statusReceiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    context.registerReceiver(statusReceiver, filter)
                }
                receiverRegistered = true
            } catch (_: Exception) {}
            syncLiveStatus(refreshProfile = true)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
        swingAnim?.cancel()
        breatheAnim?.cancel()
        swingAnim = null
        breatheAnim = null
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(statusReceiver)
            } catch (_: Exception) {}
            receiverRegistered = false
        }
    }

    private fun makeVectorPill(icon: String, label: String, iconTint: Int, secondaryTint: Int, tagStr: String, onClick: () -> Unit) = LinearLayout(context).apply {
        tag = tagStr
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        val padH = LayoutMetrics.dynamicSpace(context, ratio = 0.013f, minDp = 11, maxDp = 18, horizontal = true)
        val iconSize = LayoutMetrics.dynamicSpace(context, ratio = 0.024f, minDp = 14, maxDp = 19, horizontal = false)
        setPadding(padH, 0, padH, 0)
        isFocusable = true
        isClickable = true
        addView(VectorGlyphDesign(context, icon, iconTint, secondaryTint), LinearLayout.LayoutParams(iconSize, iconSize).apply {
            rightMargin = padH / 2
        })
        val labelTv = makeText(label, LayoutMetrics.TypeRole.BODY, Themes.getPrimaryTextColor(settings.tileColor), true)
        addView(labelTv)
        val syncVisual = {
            val f = hasFocus()
            val pillCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, f, settings.tileColor)
            background = pillBg(f, settings.accentColor)
            labelTv.setTextColor(Themes.getAdaptiveTextColor(pillCols, secondary = false, accentColor = settings.accentColor))
            Themes.applySurfaceTextShadow(labelTv, pillCols)
        }
        syncVisual()
        settings.addStyleListener(syncVisual)
        addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(syncVisual) }
        })
        setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.07f, 8f)
            syncVisual()
        }
        setOnClickListener { onClick() }
    }

    private fun makeVectorCircleButton(icon: String, tint: Int, secondaryTint: Int, tagStr: String, onClick: () -> Unit) = FrameLayout(context).apply {
        tag = tagStr
        isFocusable = true
        isClickable = true
        val iconSize = LayoutMetrics.dynamicSpace(context, ratio = 0.026f, minDp = 16, maxDp = 22, horizontal = false)
        val iv = VectorGlyphDesign(context, icon, tint, secondaryTint)
        addView(iv, LayoutParams(iconSize, iconSize, Gravity.CENTER))
        val syncVisual = {
            val f = hasFocus()
            background = PanelSurfaceKit.glassCircleBg(context, settings.accentColor, f, settings.tileColor, tintOverride = tint)
        }
        syncVisual()
        settings.addStyleListener(syncVisual)
        addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(syncVisual) }
        })
        setOnClickListener { onClick() }
        setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.15f, 8f)
            syncVisual()
            when (icon) {
                "gear" -> iv.animate().rotation(if (f) 60f else 0f).setDuration(240).start()
                "bell" -> iv.animate().rotation(if (f) 18f else 0f).setDuration(200).start()
                "sparkle" -> iv.animate().rotation(if (f) 45f else 0f).setDuration(240).start()
            }
        }
    }

    private fun pillBg(focused: Boolean, accent: Int) =
        PanelSurfaceKit.glassPillBg(context, accent, focused, settings.tileColor)

    private fun makeText(value: String, role: LayoutMetrics.TypeRole, color: Int, bold: Boolean) = ContrastTextView(context).apply {
        text = value
        LayoutMetrics.applyDynamicTextSize(this, role)
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
}
