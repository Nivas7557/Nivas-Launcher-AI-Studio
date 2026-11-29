// Important instructions:
// - Reserve clean top & bottom avatar clearance using shared Themes metrics so TopHeaderBar never overlaps Favorites.
// - Render the App Shelf with a 100% transparent interior and a slim infinite-airflow breathing border blending glossy themes and dynamic app focus glow.
package shree.tvhome

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import shree.tvhome.design.AppsShelfDesign
import shree.tvhome.design.FocusAppGlowDesign
import kotlin.math.sin

class HomeScreen(
    context: Context,
    private val settings: AppSettings,
    callbacks: TopHeaderBar.NavCallbacks,
    onSortChanged: () -> Unit,
    private val onHiddenRibbonClosed: (String?) -> Unit
) : LinearLayout(context) {
    val topBar: TopHeaderBar
    val contentArea: FrameLayout
    val bodyContainer: LinearLayout
    val hiddenSection: LinearLayout
    val hiddenRow: LinearLayout
    val hiddenCount: TextView
    val favSection: LinearLayout
    val favRow: LinearLayout
    val favCount: TextView
    val appGrid: LinearLayout
    val allCount: TextView

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        val hPad = LayoutMetrics.screenHorizontalPadding(context)
        val topBarHeight = LayoutMetrics.dynamicSpace(context, ratio = Themes.HEADER_BAR_HEIGHT_RATIO, minDp = Themes.HEADER_BAR_MIN_DP, maxDp = Themes.HEADER_BAR_MAX_DP, horizontal = false)
        val topAvatarPad = (topBarHeight * Themes.AVATAR_TOP_CLEARANCE_RATIO).toInt()
        val bottomAvatarGap = (topBarHeight * Themes.AVATAR_BOTTOM_GAP_RATIO).toInt()
        val bandGap = LayoutMetrics.dynamicSpace(context, ratio = Themes.SHELF_BAND_GAP_RATIO, minDp = 8, maxDp = 16, horizontal = false)
        val bottomScreenPad = LayoutMetrics.dynamicSpace(context, ratio = 0.020f, minDp = 10, maxDp = 22, horizontal = false)
        setPadding(hPad, topAvatarPad, hPad, bottomScreenPad)
        topBar = TopHeaderBar(context, settings, callbacks)
        addView(topBar, LayoutParams(-1, topBarHeight).apply { bottomMargin = bottomAvatarGap })

        contentArea = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
        }
        addView(contentArea, LayoutParams(-1, 0, 1f))
        bodyContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        contentArea.addView(bodyContainer, FrameLayout.LayoutParams(-1, -1))
        val ribbonPadH = LayoutMetrics.dynamicSpace(context, ratio = 0.012f, minDp = 10, maxDp = 18, horizontal = true)
        val ribbonPadV = LayoutMetrics.dynamicSpace(context, ratio = 0.008f, minDp = 6, maxDp = 12, horizontal = false)
        hiddenSection = LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = View.GONE
            clipChildren = false
            clipToPadding = false
            setPadding(ribbonPadH, ribbonPadV, ribbonPadH, ribbonPadV)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(95, 255, 95, 125), Color.argb(45, 32, 24, 58))
            ).apply {
                cornerRadius = LayoutMetrics.dpF(context, 18f)
                setStroke(LayoutMetrics.dp(context, 1), Color.argb(130, 255, 130, 155))
            }
        }
        val hiddenHeader = AppsShelfDesign.createHeader(context, "HIDDEN APPS", isFavoritesRow = false, settings = settings)
        hiddenCount = hiddenHeader.findViewWithTag("count_tv")
        val closeHiddenBtn = TextView(context).apply {
            text = "Done ✕"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Themes.getPrimaryTextColor(settings.tileColor))
            isFocusable = true
            isClickable = true
            val bPadH = LayoutMetrics.dynamicSpace(context, ratio = 0.010f, minDp = 10, maxDp = 16, horizontal = true)
            val bPadV = LayoutMetrics.dynamicSpace(context, ratio = 0.005f, minDp = 4, maxDp = 8, horizontal = false)
            setPadding(bPadH, bPadV, bPadH, bPadV)
            background = GradientDrawable().apply {
                setColor(Color.argb(85, 255, 255, 255))
                cornerRadius = LayoutMetrics.dpF(context, 14f)
                setStroke(LayoutMetrics.dp(context, 1), Color.argb(140, 255, 255, 255))
            }
            setOnFocusChangeListener { v, f -> AnimationController.animateFocus(v, f, settings.motionStyle, 1.06f, 4f) }
            setOnClickListener { closeHiddenRibbon() }
        }
        hiddenHeader.addView(closeHiddenBtn, LayoutParams(-2, -2).apply { leftMargin = LayoutMetrics.dp(context, 10) })
        hiddenHeader.background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.argb(72, 255, 95, 125), Color.argb(56, 32, 24, 58))
        ).apply {
            cornerRadius = LayoutMetrics.dpF(context, 999f)
        }
        hiddenSection.addView(hiddenHeader, LayoutParams(-2, -2).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = LayoutMetrics.dp(context, 6)
        })
        val hiddenHScroll = HorizontalScrollView(context).apply {
            isFocusable = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            clipChildren = false
        }
        hiddenRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        hiddenHScroll.addView(hiddenRow)
        hiddenSection.addView(hiddenHScroll)
        bodyContainer.addView(hiddenSection, LayoutParams(-1, -2).apply { bottomMargin = bandGap })

        favSection = LinearLayout(context).apply {
            orientation = VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val favHeader = AppsShelfDesign.createHeader(context, "FAVORITES & QUICK ACCESS", isFavoritesRow = true, settings = settings).apply {
            val fPadH = LayoutMetrics.dynamicSpace(context, ratio = 0.014f, minDp = 14, maxDp = 20, horizontal = true)
            val fPadV = LayoutMetrics.dynamicSpace(context, ratio = 0.005f, minDp = 4, maxDp = 7, horizontal = false)
            setPadding(fPadH, fPadV, fPadH, fPadV)
            val syncFavHeader = {
                val glassCols = Themes.getGlassPanelColors(settings.tileColor, settings.accentColor, elevated = false)
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(LayoutMetrics.withAlpha(glassCols.first(), 74), LayoutMetrics.withAlpha(glassCols.last(), 58))
                ).apply {
                    cornerRadius = LayoutMetrics.dpF(context, 999f)
                }
            }
            syncFavHeader()
            settings.addStyleListener(syncFavHeader)
            addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(syncFavHeader) }
            })
        }
        favCount = favHeader.findViewWithTag("count_tv")
        favSection.addView(favHeader, LayoutParams(-2, -2).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = LayoutMetrics.dp(context, 6)
        })
        val favHScroll = HorizontalScrollView(context).apply {
            isFocusable = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            clipChildren = false
        }
        favRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        favHScroll.addView(favRow)
        favSection.addView(favHScroll, LayoutParams(-1, -2))
        bodyContainer.addView(favSection, LayoutParams(-1, -2).apply { bottomMargin = bandGap })

        val shelfPadH = LayoutMetrics.dynamicSpace(context, ratio = 0.012f, minDp = 10, maxDp = 18, horizontal = true)
        val shelfPadV = LayoutMetrics.dynamicSpace(context, ratio = 0.010f, minDp = 8, maxDp = 14, horizontal = false)

        // Borderless centered frosted pill bar placed ABOVE the transparent shelf frame.
        val allHeader = AppsShelfDesign.createHeader(
            context, "ALL APPS", isFavoritesRow = false, settings = settings, onSortChanged = onSortChanged
        ).apply {
            val rPadH = LayoutMetrics.dynamicSpace(context, ratio = 0.014f, minDp = 14, maxDp = 22, horizontal = true)
            val rPadV = LayoutMetrics.dynamicSpace(context, ratio = 0.005f, minDp = 4, maxDp = 7, horizontal = false)
            setPadding(rPadH, rPadV, rPadH, rPadV)
            val syncRibbonBg = {
                val glassCols = Themes.getGlassPanelColors(settings.tileColor, settings.accentColor, elevated = false)
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(
                        LayoutMetrics.withAlpha(glassCols.first(), 74),
                        LayoutMetrics.withAlpha(glassCols.last(), 58)
                    )
                ).apply {
                    cornerRadius = LayoutMetrics.dpF(context, 999f)
                }
            }
            syncRibbonBg()
            settings.addStyleListener(syncRibbonBg)
            addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(syncRibbonBg) }
            })
        }
        allCount = allHeader.findViewWithTag("count_tv")
        bodyContainer.addView(allHeader, LayoutParams(-2, -2).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = LayoutMetrics.dp(context, 6)
        })

        // 100% transparent shelf frame with ethereal feathered infinite-airflow breathing glow (not a thick drawn border).
        val embeddedShelfWell = object : LinearLayout(context) {
            private val whisperGlassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
            private val wideMistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
            private val midAuraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
            private val lightThreadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
            private val wellRect = RectF()
            private val flowMatrix = Matrix()
            private var sweepShader: SweepGradient? = null
            private var cornerR = 0f
            private var lastW = 0f
            private var lastH = 0f
            private var lastTheme = ""
            private var lastAccent = 0
            private var lastBlendedFocusCol = 0

            private var targetFocusCol = settings.accentColor
            private var activeFocusCol = settings.accentColor
            private var flowAngleDeg = 0f
            private var breathPhase = 0f
            private var airflowAnim: ValueAnimator? = null
            private var focusGlowListener: ViewTreeObserver.OnGlobalFocusChangeListener? = null

            private fun blendColor(c1: Int, c2: Int, t: Float): Int {
                val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t).toInt()
                val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t).toInt()
                val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t).toInt()
                return Color.argb(255, r, g, b)
            }

            private fun rebuildRimShader(w: Float, h: Float) {
                val curTheme = settings.tileColor
                val curAccent = settings.accentColor
                if (w == lastW &&
                    h == lastH &&
                    curTheme == lastTheme &&
                    curAccent == lastAccent &&
                    activeFocusCol == lastBlendedFocusCol &&
                    sweepShader != null
                ) return

                lastW = w
                lastH = h
                lastTheme = curTheme
                lastAccent = curAccent
                lastBlendedFocusCol = activeFocusCol

                cornerR = LayoutMetrics.dynamicSpace(context, 0.022f, 18, 28, false).toFloat()
                val inset = LayoutMetrics.dpF(context, 4.5f)
                wellRect.set(inset, inset, w - inset, h - inset)

                val themeCols = Themes.getTheme(curTheme).focusedColors
                val glossyPrimary = themeCols.firstOrNull() ?: curAccent
                val accentSpec = Themes.getAccentSpec(curAccent, settings.accentName)
                val accentHighlight = accentSpec.gradientColors.lastOrNull() ?: curAccent

                // Sparse transparent gaps create soft gliding airflow wisps instead of a solid drawn ribbon.
                val ringColors = intArrayOf(
                    Color.TRANSPARENT,
                    LayoutMetrics.withAlpha(activeFocusCol, 225),
                    LayoutMetrics.withAlpha(Color.WHITE, 195),
                    LayoutMetrics.withAlpha(glossyPrimary, 165),
                    Color.TRANSPARENT,
                    Color.TRANSPARENT,
                    LayoutMetrics.withAlpha(accentHighlight, 195),
                    LayoutMetrics.withAlpha(activeFocusCol, 180),
                    Color.TRANSPARENT,
                    Color.TRANSPARENT
                )
                val stops = floatArrayOf(0f, 0.08f, 0.14f, 0.22f, 0.34f, 0.50f, 0.59f, 0.68f, 0.80f, 1f)
                val shader = SweepGradient(w * 0.5f, h * 0.5f, ringColors, stops)
                sweepShader = shader
                wideMistPaint.shader = shader
                midAuraPaint.shader = shader
                lightThreadPaint.shader = shader
                whisperGlassPaint.strokeWidth = LayoutMetrics.dpF(context, 0.6f)
                lightThreadPaint.strokeWidth = LayoutMetrics.dpF(context, 0.85f)
            }

            private fun startAirflowAnim() {
                if (airflowAnim?.isRunning == true) return
                airflowAnim?.cancel()
                airflowAnim = ValueAnimator.ofFloat(0f, 360f).apply {
                    duration = 10500L
                    repeatCount = ValueAnimator.INFINITE
                    interpolator = LinearInterpolator()
                    addUpdateListener { anim ->
                        flowAngleDeg = anim.animatedValue as Float
                        val rad = Math.toRadians((flowAngleDeg * 2.0))
                        breathPhase = ((sin(rad) + 1.0) * 0.5).toFloat()
                        if (activeFocusCol != targetFocusCol) {
                            activeFocusCol = blendColor(activeFocusCol, targetFocusCol, 0.14f)
                        }
                        invalidate()
                    }
                    start()
                }
            }

            override fun onAttachedToWindow() {
                super.onAttachedToWindow()
                val listener = ViewTreeObserver.OnGlobalFocusChangeListener { _, newFocus ->
                    val glowView = (newFocus as? FocusAppGlowDesign)
                        ?: newFocus?.findViewWithTag<FocusAppGlowDesign>("banner_surface")
                    targetFocusCol = glowView?.getDominantGlowColor() ?: settings.accentColor
                }
                focusGlowListener = listener
                viewTreeObserver.addOnGlobalFocusChangeListener(listener)
                startAirflowAnim()
            }

            override fun onWindowVisibilityChanged(visibility: Int) {
                super.onWindowVisibilityChanged(visibility)
                if (visibility == View.VISIBLE) startAirflowAnim() else airflowAnim?.pause()
            }

            override fun onDetachedFromWindow() {
                super.onDetachedFromWindow()
                airflowAnim?.cancel()
                airflowAnim = null
                focusGlowListener?.let { viewTreeObserver.removeOnGlobalFocusChangeListener(it) }
                focusGlowListener = null
            }

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 0f || h <= 0f) return
                rebuildRimShader(w, h)
                val shader = sweepShader ?: return
                flowMatrix.setRotate(flowAngleDeg, w * 0.5f, h * 0.5f)
                shader.setLocalMatrix(flowMatrix)

                // Whisper translucent glass perimeter + multi-pass feathered airflow glow + delicate light thread.
                whisperGlassPaint.color = LayoutMetrics.withAlpha(activeFocusCol, (24 + breathPhase * 16).toInt())
                canvas.drawRoundRect(wellRect, cornerR, cornerR, whisperGlassPaint)

                wideMistPaint.strokeWidth = LayoutMetrics.dpF(context, 7.0f + breathPhase * 2.6f)
                wideMistPaint.alpha = (16 + breathPhase * 16).toInt()
                canvas.drawRoundRect(wellRect, cornerR, cornerR, wideMistPaint)

                midAuraPaint.strokeWidth = LayoutMetrics.dpF(context, 3.0f + breathPhase * 1.2f)
                midAuraPaint.alpha = (34 + breathPhase * 28).toInt()
                canvas.drawRoundRect(wellRect, cornerR, cornerR, midAuraPaint)

                lightThreadPaint.alpha = (110 + breathPhase * 75).toInt().coerceIn(95, 195)
                canvas.drawRoundRect(wellRect, cornerR, cornerR, lightThreadPaint)
                super.onDraw(canvas)
            }
        }.apply {
            orientation = VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
            setWillNotDraw(false)
            clipChildren = true
            clipToPadding = true
            setPadding(shelfPadH, shelfPadV, shelfPadH, shelfPadV)
        }
        val invalidateWell = { embeddedShelfWell.invalidate() }
        settings.addStyleListener(invalidateWell)
        embeddedShelfWell.addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(invalidateWell) }
        })

        appGrid = LinearLayout(context).apply {
            orientation = VERTICAL
            clipChildren = true
            clipToPadding = false
        }
        embeddedShelfWell.addView(appGrid, LayoutParams(-1, 0, 1f))
        bodyContainer.addView(embeddedShelfWell, LayoutParams(-1, 0, 1f))
    }

    fun setRightStageInset(rightStageWidthPx: Int) {
        val gap = LayoutMetrics.dynamicSpace(context, ratio = 0.018f, minDp = 12, maxDp = 30, horizontal = true)
        bodyContainer.setPadding(0, 0, rightStageWidthPx + gap, 0)
    }

    fun isHiddenRibbonVisible(): Boolean = hiddenSection.visibility == View.VISIBLE

    fun openHiddenRibbon(onUnhideApp: (String, String) -> Unit) {
        AppsShelfDesign.populateHiddenRibbon(context, settings, hiddenSection, hiddenRow, hiddenCount, onUnhideApp)
        if (hiddenSection.visibility == View.VISIBLE) {
            hiddenSection.alpha = 0f
            hiddenSection.scaleY = 0.90f
            hiddenSection.animate()
                .alpha(1f).scaleY(1f)
                .setDuration(300L)
                .setInterpolator(LayoutMetrics.FLUID_SPRING)
                .start()
        }
    }

    fun closeHiddenRibbon(focusPkg: String? = null) {
        if (hiddenSection.visibility != View.VISIBLE) return
        hiddenSection.animate()
            .alpha(0f).scaleY(0.90f)
            .setDuration(220L)
            .setInterpolator(LayoutMetrics.SILKY_EASE)
            .withEndAction {
                hiddenSection.visibility = View.GONE
                hiddenSection.alpha = 1f
                hiddenSection.scaleY = 1f
                onHiddenRibbonClosed(focusPkg)
            }
            .start()
    }
}
