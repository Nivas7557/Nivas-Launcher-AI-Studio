// Important instructions:
// - Serve as the shared surface kit for section headers, glass cards, segmented tracks, and D-Pad pill sliders.
// - Support direct DPAD_LEFT / DPAD_RIGHT adjustments on pill sliders cleanly.

package shree.tvhome.panels

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import shree.tvhome.design.ContrastTextView
import shree.tvhome.design.VectorGlyphDesign
import java.util.Locale

object PanelSurfaceKit {

    private const val PREFERRED_FOCUS_TAG_KEY = 0x53485202

    fun markPreferredFocus(view: View, isPreferred: Boolean) {
        view.setTag(PREFERRED_FOCUS_TAG_KEY, if (isPreferred) true else null)
    }

    fun isPreferredFocusCandidate(view: View): Boolean = view.getTag(PREFERRED_FOCUS_TAG_KEY) == true

    data class PanelLifecycle(
        val onActivated: () -> Unit = {},
        val onDeactivated: () -> Unit = {},
        val findPreferredFocus: () -> View? = { null }
    )

    // Multi-layered optical crystal glass drawable with zero per-frame allocations (base tint, specular top sheen, asymmetric bevel rim).
    class CrystalGlassDrawable(
        private val fillColors: IntArray,
        private val cornerRadiusPx: Float,
        private val isOval: Boolean = false,
        private val strokeWidthPx: Float = 2f,
        private val rimColors: IntArray,
        private val sheenTopAlpha: Int = 46,
        private val diagonalSheenAlpha: Int = 22
    ) : Drawable() {

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val diagSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeWidthPx
        }
        private val bodyRect = RectF()
        private val rimRect = RectF()
        private val clipPath = Path()
        private val sheenRect = RectF()

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 1f || h <= 1f) return

            val l = bounds.left.toFloat()
            val t = bounds.top.toFloat()
            val r = bounds.right.toFloat()
            val b = bounds.bottom.toFloat()
            val halfStroke = strokeWidthPx * 0.5f

            bodyRect.set(l, t, r, b)
            rimRect.set(l + halfStroke, t + halfStroke, r - halfStroke, b - halfStroke)
            sheenRect.set(l, t, r, t + h * 0.54f)

            clipPath.reset()
            if (isOval) {
                clipPath.addOval(bodyRect, Path.Direction.CW)
            } else {
                val safeR = minOf(cornerRadiusPx, minOf(w, h) * 0.5f)
                clipPath.addRoundRect(bodyRect, safeR, safeR, Path.Direction.CW)
            }

            val resolvedFill = if (fillColors.size >= 2) fillColors else intArrayOf(fillColors.firstOrNull() ?: Color.TRANSPARENT, Color.TRANSPARENT)
            fillPaint.shader = LinearGradient(l, t, r, b, resolvedFill, null, Shader.TileMode.CLAMP)

            if (sheenTopAlpha > 0) {
                sheenPaint.shader = LinearGradient(
                    l, t, l, t + h * 0.54f,
                    intArrayOf(
                        Color.argb(sheenTopAlpha, 255, 255, 255),
                        Color.argb((sheenTopAlpha * 0.35f).toInt(), 255, 255, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.38f, 1f),
                    Shader.TileMode.CLAMP
                )
            } else {
                sheenPaint.shader = null
            }

            if (diagonalSheenAlpha > 0) {
                diagSheenPaint.shader = LinearGradient(
                    l, t, l + w * 0.65f, t + h * 0.65f,
                    intArrayOf(
                        Color.argb(diagonalSheenAlpha, 255, 255, 255),
                        Color.argb((diagonalSheenAlpha * 0.25f).toInt(), 255, 255, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            } else {
                diagSheenPaint.shader = null
            }

            if (strokeWidthPx > 0f && rimColors.isNotEmpty()) {
                val resolvedRim = if (rimColors.size >= 2) rimColors else intArrayOf(rimColors[0], rimColors[0])
                rimPaint.shader = LinearGradient(l, t, r, b, resolvedRim, null, Shader.TileMode.CLAMP)
            } else {
                rimPaint.shader = null
            }
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val w = b.width().toFloat()
            val h = b.height().toFloat()
            if (w <= 1f || h <= 1f) return

            val saveCount = canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawRect(bodyRect, fillPaint)
            if (sheenPaint.shader != null) canvas.drawRect(sheenRect, sheenPaint)
            if (diagSheenPaint.shader != null) canvas.drawRect(bodyRect, diagSheenPaint)
            canvas.restoreToCount(saveCount)

            if (strokeWidthPx > 0f) {
                if (isOval) {
                    canvas.drawOval(rimRect, rimPaint)
                } else {
                    val safeR = minOf(cornerRadiusPx, minOf(w, h) * 0.5f)
                    canvas.drawRoundRect(rimRect, safeR, safeR, rimPaint)
                }
            }
        }

        override fun setAlpha(alpha: Int) {
            fillPaint.alpha = alpha
            sheenPaint.alpha = alpha
            diagSheenPaint.alpha = alpha
            rimPaint.alpha = alpha
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            fillPaint.colorFilter = colorFilter
            rimPaint.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    fun crystalGlassBg(
        ctx: Context,
        fillColors: IntArray,
        accent: Int,
        focused: Boolean = false,
        cornerRadiusDp: Float = 14f,
        isOval: Boolean = false,
        rimTopAlpha: Int = if (focused) 205 else 92,
        rimBottomAlpha: Int = if (focused) 88 else 26,
        strokeDp: Float = if (focused) 1.45f else 0.95f,
        sheenTopAlpha: Int = if (focused) 66 else 42,
        diagonalSheenAlpha: Int = if (focused) 28 else 16
    ): CrystalGlassDrawable {
        val rimCols = intArrayOf(
            Color.argb(rimTopAlpha.coerceIn(0, 255), 255, 255, 255),
            LayoutMetrics.withAlpha(accent, if (focused) 185 else 68),
            Color.argb(rimBottomAlpha.coerceIn(0, 255), 255, 255, 255)
        )
        return CrystalGlassDrawable(
            fillColors = fillColors,
            cornerRadiusPx = if (cornerRadiusDp >= 500f) 9999f else LayoutMetrics.dpF(ctx, cornerRadiusDp),
            isOval = isOval,
            strokeWidthPx = LayoutMetrics.dpF(ctx, strokeDp),
            rimColors = rimCols,
            sheenTopAlpha = sheenTopAlpha,
            diagonalSheenAlpha = diagonalSheenAlpha
        )
    }

    fun glassCardFillColors(
        accent: Int,
        active: Boolean,
        themeKey: String? = null
    ): IntArray {
        val base = Themes.getTheme(themeKey).normalColors
        val light = Themes.isLightSurface(base)
        val topCol = base.firstOrNull() ?: Color.rgb(22, 34, 72)
        val botCol = base.lastOrNull() ?: topCol
        return if (active) {
            val accentTopAlpha = if (light) 152 else 94
            val accentBotAlpha = if (light) 128 else 62
            intArrayOf(
                LayoutMetrics.blendWithAccent(topCol, accent, if (light) 0.34f else 0.56f, accentTopAlpha),
                LayoutMetrics.blendWithAccent(botCol, accent, if (light) 0.24f else 0.38f, accentBotAlpha)
            )
        } else {
            val restTopAlpha = if (light) 114 else 48
            val restBotAlpha = if (light) 92 else 30
            intArrayOf(
                LayoutMetrics.blendWithAccent(topCol, accent, 0.12f, restTopAlpha),
                LayoutMetrics.withAlpha(botCol, restBotAlpha)
            )
        }
    }

    fun glassCardBg(
        ctx: Context,
        accent: Int,
        active: Boolean,
        themeKey: String? = null,
        cornerRadiusDp: Float = 14f,
        focused: Boolean = active
    ): CrystalGlassDrawable {
        val fillCols = glassCardFillColors(accent = accent, active = active, themeKey = themeKey)
        return crystalGlassBg(
            ctx = ctx,
            fillColors = fillCols,
            accent = accent,
            focused = focused || active,
            cornerRadiusDp = cornerRadiusDp,
            isOval = false,
            rimTopAlpha = if (focused) 210 else if (active) 165 else 92,
            rimBottomAlpha = if (focused) 95 else if (active) 62 else 24,
            strokeDp = if (focused) 1.45f else 0.95f,
            sheenTopAlpha = if (active || focused) 68 else 42,
            diagonalSheenAlpha = if (active || focused) 28 else 16
        )
    }

    fun glassPillBg(
        ctx: Context,
        accent: Int,
        focused: Boolean,
        themeKey: String? = null,
        active: Boolean = false
    ): CrystalGlassDrawable = glassCardBg(
        ctx = ctx,
        accent = accent,
        active = active || focused,
        themeKey = themeKey,
        cornerRadiusDp = 999f,
        focused = focused
    )

    fun glassCircleBg(
        ctx: Context,
        accent: Int,
        focused: Boolean,
        themeKey: String? = null,
        tintOverride: Int = 0
    ): CrystalGlassDrawable {
        val rimTint = if (tintOverride != 0) tintOverride else accent
        val base = Themes.getTheme(themeKey).normalColors
        val light = Themes.isLightSurface(base)
        val topCol = base.firstOrNull() ?: Color.rgb(22, 34, 72)
        val botCol = base.lastOrNull() ?: topCol
        val fillCols = if (focused) {
            intArrayOf(
                LayoutMetrics.blendWithAccent(topCol, rimTint, 0.42f, if (light) 162 else 98),
                LayoutMetrics.blendWithAccent(botCol, rimTint, 0.28f, if (light) 135 else 68)
            )
        } else {
            intArrayOf(
                LayoutMetrics.blendWithAccent(topCol, rimTint, 0.14f, if (light) 118 else 52),
                LayoutMetrics.withAlpha(botCol, if (light) 96 else 32)
            )
        }
        return crystalGlassBg(
            ctx = ctx,
            fillColors = fillCols,
            accent = rimTint,
            focused = focused,
            isOval = true,
            rimTopAlpha = if (focused) 215 else 108,
            rimBottomAlpha = if (focused) 98 else 30,
            strokeDp = if (focused) 1.5f else 0.95f,
            sheenTopAlpha = if (focused) 72 else 46,
            diagonalSheenAlpha = if (focused) 26 else 14
        )
    }

    fun glassContainerBg(
        ctx: Context,
        themeKey: String? = null,
        accent: Int,
        cornerRadiusDp: Float = 22f,
        elevated: Boolean = false,
        dialogStrong: Boolean = false
    ): CrystalGlassDrawable {
        val cols = Themes.getGlassPanelColors(themeKey, accent, elevated = elevated, dialogStrong = dialogStrong)
        return crystalGlassBg(
            ctx = ctx,
            fillColors = cols,
            accent = accent,
            focused = elevated,
            cornerRadiusDp = cornerRadiusDp,
            isOval = false,
            rimTopAlpha = if (dialogStrong) 168 else if (elevated) 142 else 112,
            rimBottomAlpha = if (dialogStrong) 52 else 32,
            strokeDp = if (dialogStrong) 1.15f else 1.0f,
            sheenTopAlpha = if (elevated) 44 else 38,
            diagonalSheenAlpha = if (elevated) 18 else 14
        )
    }

    fun glassBadgeBg(ctx: Context, primary: Int, secondary: Int, cornerRadiusDp: Float = 7f, isOval: Boolean = false): CrystalGlassDrawable =
        crystalGlassBg(
            ctx = ctx,
            fillColors = intArrayOf(
                LayoutMetrics.withAlpha(primary, 54),
                LayoutMetrics.withAlpha(secondary, 28)
            ),
            accent = primary,
            focused = false,
            cornerRadiusDp = cornerRadiusDp,
            isOval = isOval,
            rimTopAlpha = 140,
            rimBottomAlpha = 42,
            strokeDp = 0.9f,
            sheenTopAlpha = 48,
            diagonalSheenAlpha = 18
        )

    fun glassInputBg(ctx: Context, themeKey: String?, accent: Int, cornerRadiusDp: Float = 12f): CrystalGlassDrawable {
        val base = Themes.getTheme(themeKey).normalColors
        val light = Themes.isLightSurface(base)
        val topCol = base.firstOrNull() ?: Color.rgb(22, 34, 72)
        val botCol = base.lastOrNull() ?: topCol
        return crystalGlassBg(
            ctx = ctx,
            fillColors = intArrayOf(
                LayoutMetrics.blendWithAccent(topCol, accent, 0.14f, if (light) 138 else 76),
                LayoutMetrics.withAlpha(botCol, if (light) 118 else 58)
            ),
            accent = accent,
            focused = true,
            cornerRadiusDp = cornerRadiusDp,
            isOval = false,
            rimTopAlpha = 165,
            rimBottomAlpha = 64,
            strokeDp = 1.1f,
            sheenTopAlpha = 34,
            diagonalSheenAlpha = 12
        )
    }

    fun addSectionHeader(
        ctx: Context,
        parent: LinearLayout,
        settings: AppSettings,
        label: String,
        dotColor: Int = 0,
        elevated: Boolean = true
    ) {
        addSectionHeaderView(ctx, parent, settings, label, dotColor, elevated = elevated)
    }

    fun addSectionHeaderView(
        ctx: Context,
        parent: LinearLayout,
        settings: AppSettings,
        label: String,
        dotColor: Int = 0,
        elevated: Boolean = true
    ): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dot = View(ctx)
        val tv = ContrastTextView(ctx).apply {
            text = label.uppercase(Locale.ROOT)
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
        }
        val applyColor = {
            val effectiveDot = if (dotColor != 0) dotColor else settings.accentColor
            dot.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(effectiveDot)
            }
            tv.setTextColor(Themes.getPanelHighlightTextColor(settings.tileColor, effectiveDot, settings.accentColor, elevated = elevated))
            Themes.applyPanelTextShadow(tv, settings.tileColor, settings.accentColor, elevated = elevated)
        }
        applyColor()
        settings.addStyleListener(applyColor)
        row.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(applyColor) }
        })
        val dotSize = LayoutMetrics.dynamicSpace(ctx, 0.006f, 6, 8, false)
        val topGap = LayoutMetrics.dynamicSpace(ctx, 0.011f, 6, 10, false)
        val botGap = LayoutMetrics.dynamicSpace(ctx, 0.006f, 4, 6, false)
        row.addView(dot, LinearLayout.LayoutParams(dotSize, dotSize).apply { rightMargin = dp(ctx, 7) })
        row.addView(tv)
        parent.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = topGap
            bottomMargin = botGap
        })
        return row
    }

    fun addSegmentedTrack(
        ctx: Context,
        parent: LinearLayout,
        settings: AppSettings,
        options: List<Pair<String, String>>,
        getSelected: () -> String,
        onSelect: (String) -> Unit
    ): () -> View? {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3))
            clipChildren = false
            clipToPadding = false
        }

        val buttons = ArrayList<Pair<String, ContrastTextView>>()
        val refreshChips = {
            val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
            val containerCols = Themes.getGlassPanelColors(settings.tileColor, settings.accentColor, elevated = false)
            val activeCardCols = glassCardFillColors(settings.accentColor, active = true, themeKey = settings.tileColor)
            row.background = glassContainerBg(ctx, settings.tileColor, settings.accentColor, cornerRadiusDp = 14f, elevated = false)
            val current = getSelected()
            val textColor = Themes.getAdaptiveTextColor(containerCols, secondary = false, accentColor = settings.accentColor, backdropOverride = drawerBackdrop)
            val activeTextColor = Themes.getAdaptiveTextColor(activeCardCols, secondary = false, accentColor = settings.accentColor, backdropOverride = drawerBackdrop)
            buttons.forEach { (k, tv) ->
                val isSel = k == current
                val focused = tv.hasFocus()
                markPreferredFocus(tv, isSel)
                val surfCols = if (isSel || focused) activeCardCols else containerCols
                tv.setTextColor(if (isSel || focused) activeTextColor else textColor)
                Themes.applySurfaceTextShadow(tv, surfCols, backdropOverride = drawerBackdrop)
                tv.background = if (isSel || focused) {
                    glassCardBg(ctx, settings.accentColor, active = true, themeKey = settings.tileColor, cornerRadiusDp = 11f, focused = focused)
                } else null
            }
        }

        options.forEachIndexed { idx, (key, label) ->
            val tv = ContrastTextView(ctx).apply {
                text = label
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                isFocusable = true
                isClickable = true
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.05f, 7f)
                    refreshChips()
                }
                setOnClickListener {
                    onSelect(key)
                    refreshChips()
                }
            }
            buttons.add(key to tv)
            row.addView(tv, LinearLayout.LayoutParams(0, dp(ctx, 36), 1f).apply {
                if (idx < options.lastIndex) rightMargin = dp(ctx, 3)
            })
        }
        refreshChips()
        settings.addStyleListener(refreshChips)
        row.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(refreshChips) }
        })
        parent.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) })
        return {
            val current = getSelected()
            buttons.find { it.first == current }?.second ?: buttons.firstOrNull()?.second
        }
    }

    // Adds a D-Pad controllable percentage pill slider (DPAD_LEFT / DPAD_RIGHT adjust by stepPct across minPct..maxPct).
    fun addGlossyPillSlider(
        ctx: Context,
        parent: LinearLayout,
        settings: AppSettings,
        icon: String,
        title: String,
        initialPct: Int,
        minPct: Int = 0,
        maxPct: Int = 100,
        stepPct: Int = 5,
        onChange: (Int) -> Unit
    ) {
        val loPct = minOf(minPct, maxPct)
        val hiPct = maxOf(minPct, maxPct)
        val step = stepPct.coerceAtLeast(1)
        var currentPct = initialPct.coerceIn(loPct, hiPct)
        val sliderView = object : View(ctx) {
            private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
            private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.DEFAULT_BOLD
            }
            private val textHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.DEFAULT_BOLD
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            private val glyphStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.SQUARE
                strokeJoin = Paint.Join.MITER
            }
            private val glyphFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }
            private val glyphTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            private val glyphArcRect = RectF()
            private val clipPath = Path()
            private val rect = RectF()
            private var isFocusedState = false
            private var lastW = -1f
            private var lastH = -1f
            private var lastFillW = -1f
            private var lastAccent = 0
            private var lastThemeKey = ""
            private var lastBackdropAvg = 0
            private var lastPctBand = -1
            private var lastFocused = false
            private var trackFillCol = 0
            private val evalSurface = IntArray(3)
            private val trackOnlySurface = IntArray(1)
            private var cachedPrimaryTextCol = 0
            private var cachedGlyphHighlightCol = 0
            private var cachedHaloCol = 0
            private var cachedHaloStrength = 0f
            private val styleListener: () -> Unit = {
                lastAccent = 0
                invalidate()
            }

            init {
                tag = "pill_slider"
                isFocusable = true
                isClickable = true
                settings.addStyleListener(styleListener)
                addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {}
                    override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(styleListener) }
                })
                setOnFocusChangeListener { v, f ->
                    isFocusedState = f
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.03f, 7f)
                    invalidate()
                }
                setOnKeyListener { _, keyCode, event ->
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        when (keyCode) {
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                val next = (currentPct - step).coerceIn(loPct, hiPct)
                                if (next != currentPct) {
                                    currentPct = next
                                    onChange(currentPct)
                                    invalidate()
                                }
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                val next = (currentPct + step).coerceIn(loPct, hiPct)
                                if (next != currentPct) {
                                    currentPct = next
                                    onChange(currentPct)
                                    invalidate()
                                }
                                true
                            }
                            else -> false
                        }
                    } else false
                }
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                    val ratio = (event.x / width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val span = (hiPct - loPct).coerceAtLeast(1)
                    val stepped = loPct + (((ratio * span) / step).toInt() * step)
                    val next = stepped.coerceIn(loPct, hiPct)
                    if (next != currentPct) {
                        currentPct = next
                        onChange(currentPct)
                        invalidate()
                    }
                    return true
                }
                if (event.action == MotionEvent.ACTION_UP) performClick()
                return super.onTouchEvent(event)
            }

            override fun performClick(): Boolean {
                super.performClick()
                return true
            }

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 0f || h <= 0f) return
                val r = LayoutMetrics.dpF(ctx, 14f)
                rect.set(0f, 0f, w, h)
                clipPath.reset()
                clipPath.addRoundRect(rect, r, r, Path.Direction.CW)

                val span = (hiPct - loPct).coerceAtLeast(1)
                val progressRatio = ((currentPct - loPct).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val fillW = w * progressRatio
                val safeFillW = fillW.coerceAtLeast(1f)
                val curBackdropAvg = Themes.getActiveBackdropAvgColor()
                val pctBand = if (progressRatio <= 0.02f) 0 else if (progressRatio < 0.72f) 1 else 2
                if (lastW != w ||
                    lastH != h ||
                    lastFillW != safeFillW ||
                    lastAccent != settings.accentColor ||
                    lastThemeKey != settings.tileColor ||
                    lastBackdropAvg != curBackdropAvg ||
                    lastPctBand != pctBand ||
                    lastFocused != isFocusedState
                ) {
                    lastW = w
                    lastH = h
                    lastFillW = safeFillW
                    lastAccent = settings.accentColor
                    lastThemeKey = settings.tileColor
                    lastBackdropAvg = curBackdropAvg
                    lastPctBand = pctBand
                    lastFocused = isFocusedState

                    val spec = Themes.getAccentSpec(settings.accentColor, settings.accentName)
                    val cols = spec.gradientColors.map { LayoutMetrics.withAlpha(it, 138) }.toIntArray()
                    fillPaint.shader = LinearGradient(0f, 0f, safeFillW, 0f, cols, null, Shader.TileMode.CLAMP)

                    sheenPaint.shader = LinearGradient(
                        0f, 0f, 0f, h * 0.52f,
                        intArrayOf(Color.argb(if (isFocusedState) 68 else 44, 255, 255, 255), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )

                    borderPaint.shader = LinearGradient(
                        0f, 0f, w, h,
                        intArrayOf(
                            Color.argb(if (isFocusedState) 210 else 105, 255, 255, 255),
                            LayoutMetrics.withAlpha(settings.accentColor, if (isFocusedState) 185 else 72),
                            Color.argb(if (isFocusedState) 95 else 28, 255, 255, 255)
                        ),
                        null, Shader.TileMode.CLAMP
                    )

                    val themeNormal = Themes.getTheme(settings.tileColor).normalColors
                    val trackBase = themeNormal.lastOrNull() ?: Color.rgb(16, 24, 52)
                    trackFillCol = LayoutMetrics.withAlpha(trackBase, if (Themes.isLightSurface(themeNormal)) 115 else 54)
                    trackPaint.color = trackFillCol

                    val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
                    val activeSurface = if (progressRatio > 0.02f) {
                        evalSurface[0] = trackFillCol
                        evalSurface[1] = cols.first()
                        evalSurface[2] = cols.last()
                        evalSurface
                    } else {
                        trackOnlySurface[0] = trackFillCol
                        trackOnlySurface
                    }
                    cachedPrimaryTextCol = Themes.getAdaptiveTextColor(
                        colors = activeSurface,
                        secondary = false,
                        accentColor = settings.accentColor,
                        backdropOverride = drawerBackdrop
                    )
                    cachedGlyphHighlightCol = Themes.getAdaptiveHighlightTextColor(
                        surfaceColors = activeSurface,
                        tintColor = settings.accentColor,
                        backdropOverride = drawerBackdrop
                    )
                    cachedHaloCol = Themes.getContrastHaloColor(settings.tileColor, cachedPrimaryTextCol, drawerBackdrop, activeSurface)
                    cachedHaloStrength = Themes.computeDynamicHaloStrength(
                        textColor = cachedPrimaryTextCol,
                        surfaceColors = activeSurface,
                        strong = isFocusedState,
                        backdropOverride = drawerBackdrop
                    )
                }

                canvas.save()
                canvas.clipPath(clipPath)
                canvas.drawRect(rect, trackPaint)
                if (fillW > 0f) canvas.drawRect(0f, 0f, fillW, h, fillPaint)
                canvas.drawRect(0f, 0f, w, h * 0.52f, sheenPaint)
                canvas.restore()

                val sw = LayoutMetrics.dpF(ctx, if (isFocusedState) 1.45f else 0.95f)
                borderPaint.strokeWidth = sw
                rect.set(sw * 0.5f, sw * 0.5f, w - sw * 0.5f, h - sw * 0.5f)
                canvas.drawRoundRect(rect, r, r, borderPaint)

                val shadowRadiusDp = (if (isFocusedState) 2.0f else 1.5f) + cachedHaloStrength * 0.7f
                val shadowAlpha = ((if (isFocusedState) 125 else 96) + (cachedHaloStrength * 50f).toInt()).coerceIn(85, 180)
                val dyDp = if (cachedHaloStrength > 0.35f) 0f else 0.75f
                textPaint.color = cachedPrimaryTextCol
                glyphStrokePaint.color = cachedPrimaryTextCol
                glyphFillPaint.color = cachedGlyphHighlightCol
                glyphStrokePaint.strokeWidth = LayoutMetrics.dpF(ctx, 1.5f)
                textPaint.setShadowLayer(
                    LayoutMetrics.dpF(ctx, shadowRadiusDp),
                    0f,
                    LayoutMetrics.dpF(ctx, dyDp),
                    LayoutMetrics.withAlpha(cachedHaloCol, shadowAlpha)
                )

                // Draw crisp vector glyph inline instead of raw emoji characters.
                val padX = LayoutMetrics.dpF(ctx, 13f)
                val gR = LayoutMetrics.dpF(ctx, 7.2f)
                val gCx = padX + gR
                val gCy = h / 2f
                val glyphKey = if (icon == "text_scale") "text_scale" else resolveIconBadgeStyle(icon, settings.accentColor).glyphKey
                when (glyphKey) {
                    "text_scale" -> {
                        glyphTextPaint.textSize = LayoutMetrics.dpF(ctx, 12.5f)
                        glyphTextPaint.color = cachedGlyphHighlightCol
                        val gTy = gCy - ((glyphTextPaint.descent() + glyphTextPaint.ascent()) / 2f)
                        canvas.drawText("Aa", gCx, gTy, glyphTextPaint)
                    }
                    "speaker" -> {
                        glyphStrokePaint.strokeWidth = LayoutMetrics.dpF(ctx, 1.45f)
                        canvas.drawRect(gCx - gR * 0.72f, gCy - gR * 0.28f, gCx - gR * 0.24f, gCy + gR * 0.28f, glyphStrokePaint)
                        canvas.drawLine(gCx - gR * 0.24f, gCy - gR * 0.28f, gCx + gR * 0.16f, gCy - gR * 0.62f, glyphStrokePaint)
                        canvas.drawLine(gCx + gR * 0.16f, gCy - gR * 0.62f, gCx + gR * 0.16f, gCy + gR * 0.62f, glyphStrokePaint)
                        canvas.drawLine(gCx + gR * 0.16f, gCy + gR * 0.62f, gCx - gR * 0.24f, gCy + gR * 0.28f, glyphStrokePaint)
                        glyphArcRect.set(gCx - gR * 0.05f, gCy - gR * 0.44f, gCx + gR * 0.62f, gCy + gR * 0.44f)
                        canvas.drawArc(glyphArcRect, -45f, 90f, false, glyphStrokePaint)
                        glyphArcRect.set(gCx - gR * 0.05f, gCy - gR * 0.74f, gCx + gR * 0.92f, gCy + gR * 0.74f)
                        canvas.drawArc(glyphArcRect, -45f, 90f, false, glyphStrokePaint)
                    }
                    else -> {
                        canvas.drawCircle(gCx, gCy, gR * 0.42f, glyphStrokePaint)
                        canvas.drawCircle(gCx, gCy, gR * 0.16f, glyphFillPaint)
                        for (i in 0 until 8) {
                            val ang = Math.toRadians(i * 45.0)
                            val x1 = (gCx + kotlin.math.cos(ang) * gR * 0.66f).toFloat()
                            val y1 = (gCy + kotlin.math.sin(ang) * gR * 0.66f).toFloat()
                            val x2 = (gCx + kotlin.math.cos(ang) * gR * 0.94f).toFloat()
                            val y2 = (gCy + kotlin.math.sin(ang) * gR * 0.94f).toFloat()
                            canvas.drawLine(x1, y1, x2, y2, glyphStrokePaint)
                        }
                    }
                }

                val bodyPx = LayoutMetrics.fontPx(ctx, LayoutMetrics.TypeRole.BODY)
                val pctLabel = if (isFocusedState) "◄ $currentPct% ►" else "$currentPct%"
                val pctX = w - LayoutMetrics.dpF(ctx, 12f)
                val titleX = gCx + gR + LayoutMetrics.dpF(ctx, 9f)
                val gapPx = LayoutMetrics.dpF(ctx, 8f)

                textPaint.textSize = bodyPx
                val pctW = textPaint.measureText(pctLabel)
                val maxTitleW = (pctX - pctW - gapPx - titleX).coerceAtLeast(LayoutMetrics.dpF(ctx, 40f))
                val titleW = textPaint.measureText(title)
                val titleSize = if (titleW > maxTitleW) {
                    (bodyPx * (maxTitleW / titleW)).coerceAtLeast(LayoutMetrics.dpF(ctx, 9.5f))
                } else {
                    bodyPx
                }

                val drawHalo = cachedHaloStrength > 0.06f
                fun syncHaloForSize(px: Float) {
                    textHaloPaint.textSize = px
                    if (drawHalo) {
                        val rawStroke = maxOf(LayoutMetrics.dpF(ctx, 0.55f), px * 0.068f) * cachedHaloStrength
                        val maxSafeStroke = maxOf(LayoutMetrics.dpF(ctx, 1.9f), px * 0.135f)
                        textHaloPaint.strokeWidth = minOf(rawStroke, maxSafeStroke)
                        val targetAlpha = (Color.alpha(cachedHaloCol) * (0.48f + 0.40f * cachedHaloStrength.coerceIn(0f, 1.1f)))
                            .toInt().coerceIn(36, 178)
                        textHaloPaint.color = LayoutMetrics.withAlpha(cachedHaloCol, targetAlpha)
                    }
                }

                textPaint.textSize = titleSize
                syncHaloForSize(titleSize)
                val titleTy = (h / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
                textHaloPaint.textAlign = Paint.Align.LEFT
                textPaint.textAlign = Paint.Align.LEFT
                if (drawHalo) canvas.drawText(title, titleX, titleTy, textHaloPaint)
                canvas.drawText(title, titleX, titleTy, textPaint)

                textPaint.textSize = bodyPx
                syncHaloForSize(bodyPx)
                val pctTy = (h / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
                textHaloPaint.textAlign = Paint.Align.RIGHT
                textPaint.textAlign = Paint.Align.RIGHT
                if (drawHalo) canvas.drawText(pctLabel, pctX, pctTy, textHaloPaint)
                canvas.drawText(pctLabel, pctX, pctTy, textPaint)
            }
        }
        parent.addView(sliderView, LinearLayout.LayoutParams(-1, dp(ctx, 46)).apply { bottomMargin = dp(ctx, 7) })
    }

    fun createThemeOrbView(ctx: Context, colors: IntArray, selected: Boolean): View = object : View(ctx) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private var lastW = 0
        private var lastH = 0

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(cx, cy) - LayoutMetrics.dpF(ctx, 2f)
            if (r <= 0f) return
            if (lastW != width || lastH != height) {
                lastW = width
                lastH = height
                val solidCols = colors.map { LayoutMetrics.withAlpha(it, 255) }.toIntArray()
                fillPaint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), solidCols, null, Shader.TileMode.CLAMP)
                sheenPaint.shader = LinearGradient(
                    0f, cy - r, 0f, cy + r * 0.1f,
                    intArrayOf(Color.argb(115, 255, 255, 255), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, r, fillPaint)
            canvas.drawCircle(cx, cy, r * 0.94f, sheenPaint)
            ringPaint.strokeWidth = LayoutMetrics.dpF(ctx, if (selected) 2f else 1f)
            ringPaint.color = if (selected) Color.WHITE else Color.argb(120, 255, 255, 255)
            canvas.drawCircle(cx, cy, r, ringPaint)
        }
    }

    data class IconBadgeStyle(val glyphKey: String, val primary: Int, val secondary: Int)

    // Maps semantic keys or symbol hints to sophisticated architectural titanium + jewel duo-tone vector glyphs.
    fun resolveIconBadgeStyle(icon: String, fallbackAccent: Int): IconBadgeStyle = when (icon.trim()) {
        "☀", "brightness" -> IconBadgeStyle("sun", Color.rgb(235, 204, 128), Color.rgb(154, 198, 245))
        "🔊", "🔈", "🔇", "🎧", "speaker" -> IconBadgeStyle("speaker", Color.rgb(122, 214, 248), Color.rgb(186, 218, 255))
        "📶", "wifi" -> IconBadgeStyle("wifi", Color.rgb(112, 224, 196), Color.rgb(148, 202, 255))
        "🔵", "bluetooth" -> IconBadgeStyle("bluetooth", Color.rgb(126, 188, 255), Color.rgb(182, 162, 255))
        "📺", "tv" -> IconBadgeStyle("tv", Color.rgb(188, 214, 248), Color.rgb(128, 178, 245))
        "💾", "📦", "storage" -> IconBadgeStyle("storage", Color.rgb(138, 224, 178), Color.rgb(116, 188, 224))
        "🌙", "moon" -> IconBadgeStyle("moon", Color.rgb(218, 226, 248), Color.rgb(232, 194, 126))
        "👁", "eye" -> IconBadgeStyle("eye", Color.rgb(132, 216, 248), Color.rgb(174, 232, 218))
        "⏲️", "🕰️", "clock" -> IconBadgeStyle("clock", Color.rgb(206, 222, 248), Color.rgb(148, 188, 245))
        "🚀", "⚡", "bolt" -> IconBadgeStyle("bolt", Color.rgb(245, 208, 124), Color.rgb(138, 202, 255))
        "🔔", "🔕", "bell" -> IconBadgeStyle("bell", Color.rgb(242, 208, 132), Color.rgb(184, 206, 242))
        "📍", "pin" -> IconBadgeStyle("pin", Color.rgb(236, 162, 154), Color.rgb(235, 204, 138))
        "🔄", "refresh" -> IconBadgeStyle("refresh", Color.rgb(128, 220, 208), Color.rgb(154, 198, 248))
        "‹", "back" -> IconBadgeStyle("back", Color.rgb(188, 218, 252), Color.rgb(148, 186, 238))
        "✦", "🎛", "sparkle" -> IconBadgeStyle("sparkle", Color.rgb(220, 234, 255), Color.rgb(124, 198, 248))
        "⚙", "gear" -> IconBadgeStyle("gear", Color.rgb(168, 218, 236), Color.rgb(128, 176, 242))
        "🔓", "🛡", "power" -> IconBadgeStyle("power", Color.rgb(242, 148, 156), Color.rgb(235, 198, 136))
        "🖼", "image" -> IconBadgeStyle("image", Color.rgb(152, 214, 252), Color.rgb(198, 182, 248))
        "play" -> IconBadgeStyle("play", Color.rgb(164, 222, 255), Color.rgb(112, 182, 245))
        "info" -> IconBadgeStyle("info", Color.rgb(168, 216, 252), Color.rgb(198, 226, 255))
        else -> IconBadgeStyle(
            when {
                icon.all { it.isLetterOrDigit() } -> icon.lowercase(Locale.ROOT)
                else -> "sparkle"
            },
            fallbackAccent,
            Color.rgb(176, 216, 255)
        )
    }

    fun makeActionRow(
        ctx: Context,
        settings: AppSettings,
        icon: String,
        title: String,
        sub: String,
        trailingText: String = "›",
        iconTint: Int = 0,
        elevated: Boolean = true,
        onClick: () -> Unit
    ) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
        isFocusable = true
        isClickable = true

        val resolved = resolveIconBadgeStyle(icon, if (iconTint != 0) iconTint else settings.accentColor)
        val badgeSize = dp(ctx, 30)
        val glyphSize = dp(ctx, 17)
        val glyphView = VectorGlyphDesign(ctx, resolved.glyphKey, resolved.primary, resolved.secondary).apply {
            tag = "row_glyph"
        }
        val iconBadge = FrameLayout(ctx).apply {
            tag = "row_badge"
            background = glassBadgeBg(ctx, resolved.primary, resolved.secondary, cornerRadiusDp = 7f)
            addView(glyphView, FrameLayout.LayoutParams(glyphSize, glyphSize, Gravity.CENTER))
        }
        val titleTv = ContrastTextView(ctx).apply {
            text = title
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        val subTv = ContrastTextView(ctx).apply {
            text = sub
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        val trailTv = ContrastTextView(ctx).apply {
            text = trailingText
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.SUBTITLE)
            typeface = Typeface.DEFAULT_BOLD
        }

        val syncVisuals = {
            val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = elevated)
            val focused = hasFocus()
            val cardCols = glassCardFillColors(settings.accentColor, focused, settings.tileColor)
            val titleCol = Themes.getAdaptiveTextColor(cardCols, secondary = false, accentColor = settings.accentColor, backdropOverride = drawerBackdrop)
            val subCol = Themes.getAdaptiveTextColor(cardCols, secondary = true, accentColor = settings.accentColor, backdropOverride = drawerBackdrop)
            val trailCol = if (focused) titleCol else Themes.getAdaptiveHighlightTextColor(cardCols, resolved.primary, backdropOverride = drawerBackdrop)
            background = glassCardBg(ctx, settings.accentColor, focused, settings.tileColor)
            titleTv.setTextColor(titleCol)
            subTv.setTextColor(subCol)
            trailTv.setTextColor(trailCol)
            Themes.applySurfaceTextShadow(titleTv, cardCols, backdropOverride = drawerBackdrop)
            Themes.applySurfaceTextShadow(subTv, cardCols, backdropOverride = drawerBackdrop)
            Themes.applySurfaceTextShadow(trailTv, cardCols, backdropOverride = drawerBackdrop)
        }
        syncVisuals()
        settings.addStyleListener(syncVisuals)
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(syncVisuals) }
        })

        setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.03f, 7f)
            syncVisuals()
        }
        setOnClickListener { onClick() }

        addView(iconBadge, LinearLayout.LayoutParams(badgeSize, badgeSize).apply { rightMargin = dp(ctx, 10) })
        val mid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        mid.addView(titleTv)
        mid.addView(subTv)
        addView(mid, LinearLayout.LayoutParams(0, -2, 1f))
        addView(trailTv)
    }

    // Updates an existing makeActionRow icon badge, title, subtitle, and optional trailing label smoothly in-place.
    fun updateActionRow(
        ctx: Context,
        row: LinearLayout,
        icon: String,
        title: String,
        sub: String,
        fallbackAccent: Int,
        trailingText: String? = null
    ) {
        val resolved = resolveIconBadgeStyle(icon, fallbackAccent)
        val badge = row.findViewWithTag<FrameLayout>("row_badge")
        badge?.background = glassBadgeBg(ctx, resolved.primary, resolved.secondary, cornerRadiusDp = 9f)
        badge?.findViewWithTag<VectorGlyphDesign>("row_glyph")?.setIcon(resolved.glyphKey, resolved.primary, resolved.secondary)
        val mid = row.getChildAt(1) as? LinearLayout
        (mid?.getChildAt(0) as? TextView)?.text = title
        (mid?.getChildAt(1) as? TextView)?.text = sub
        if (trailingText != null) {
            (row.getChildAt(2) as? TextView)?.text = trailingText
        }
    }

    private fun dp(ctx: Context, v: Int): Int = LayoutMetrics.dp(ctx, v)
}
