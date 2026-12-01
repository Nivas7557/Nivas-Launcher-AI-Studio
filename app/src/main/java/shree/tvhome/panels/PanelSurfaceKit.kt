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

    fun glassCardBg(
        ctx: Context,
        accent: Int,
        active: Boolean,
        themeKey: String? = null,
        cornerRadiusDp: Float = 14f,
        focused: Boolean = active
    ): CrystalGlassDrawable {
        val base = Themes.getTheme(themeKey).normalColors
        val light = Themes.isLightSurface(base)
        val topCol = base.firstOrNull() ?: Color.rgb(22, 34, 72)
        val botCol = base.lastOrNull() ?: topCol
        val fillCols = if (active) {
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

    fun glassBadgeBg(ctx: Context, primary: Int, secondary: Int, cornerRadiusDp: Float = 9f, isOval: Boolean = false): CrystalGlassDrawable =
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

    fun addSectionHeader(ctx: Context, parent: LinearLayout, settings: AppSettings, label: String, dotColor: Int = 0) {
        addSectionHeaderView(ctx, parent, settings, label, dotColor)
    }

    fun addSectionHeaderView(
        ctx: Context,
        parent: LinearLayout,
        settings: AppSettings,
        label: String,
        dotColor: Int = 0
    ): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dot = View(ctx)
        val tv = TextView(ctx).apply {
            text = label.uppercase(Locale.ROOT)
            textSize = 8.8f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.09f
        }
        val applyColor = {
            val surfaceColors = Themes.getTheme(settings.tileColor).normalColors
            val effectiveDot = if (dotColor != 0) dotColor else settings.accentColor
            dot.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(effectiveDot)
            }
            tv.setTextColor(
                if (Themes.isLightSurface(surfaceColors)) {
                    Themes.getAdaptiveTextColor(surfaceColors, secondary = false)
                } else {
                    effectiveDot
                }
            )
        }
        applyColor()
        settings.addStyleListener(applyColor)
        row.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(applyColor) }
        })
        val dotSize = LayoutMetrics.dynamicSpace(ctx, 0.005f, 5, 7, false)
        val topGap = LayoutMetrics.dynamicSpace(ctx, 0.010f, 5, 9, false)
        val botGap = LayoutMetrics.dynamicSpace(ctx, 0.005f, 3, 5, false)
        row.addView(dot, LinearLayout.LayoutParams(dotSize, dotSize).apply { rightMargin = dp(ctx, 6) })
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

        val buttons = ArrayList<Pair<String, TextView>>()
        val refreshChips = {
            row.background = glassContainerBg(ctx, settings.tileColor, settings.accentColor, cornerRadiusDp = 14f, elevated = false)
            val current = getSelected()
            val textColor = Themes.getPrimaryTextColor(settings.tileColor)
            val activeTextColor = Themes.getActiveGlassTextColor(settings.tileColor, secondary = false)
            buttons.forEach { (k, tv) ->
                val isSel = k == current
                val focused = tv.hasFocus()
                markPreferredFocus(tv, isSel)
                tv.setTextColor(if (isSel || focused) activeTextColor else textColor)
                tv.background = if (isSel || focused) {
                    glassCardBg(ctx, settings.accentColor, active = true, themeKey = settings.tileColor, cornerRadiusDp = 11f, focused = focused)
                } else null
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
            row.addView(tv, LinearLayout.LayoutParams(0, dp(ctx, 30), 1f).apply {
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

    // Adds a D-Pad controllable percentage pill slider (DPAD_LEFT / DPAD_RIGHT adjust by 5%).
    fun addGlossyPillSlider(
        ctx: Context,
        parent: LinearLayout,
        settings: AppSettings,
        icon: String,
        title: String,
        initialPct: Int,
        onChange: (Int) -> Unit
    ) {
        var currentPct = initialPct.coerceIn(0, 100)
        val sliderView = object : View(ctx) {
            private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
            private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.DEFAULT_BOLD
            }
            private val clipPath = Path()
            private val rect = RectF()
            private var isFocusedState = false
            private var lastW = -1f
            private var lastH = -1f
            private var lastFillW = -1f
            private var lastAccent = 0
            private var lastFocused = false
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
                                currentPct = (currentPct - 5).coerceIn(0, 100)
                                onChange(currentPct)
                                invalidate()
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                currentPct = (currentPct + 5).coerceIn(0, 100)
                                onChange(currentPct)
                                invalidate()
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
                    currentPct = (ratio * 100).toInt()
                    onChange(currentPct)
                    invalidate()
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

                val fillW = w * (currentPct / 100f)
                val safeFillW = fillW.coerceAtLeast(1f)
                if (lastW != w || lastH != h || lastFillW != safeFillW || lastAccent != settings.accentColor || lastFocused != isFocusedState) {
                    lastW = w
                    lastH = h
                    lastFillW = safeFillW
                    lastAccent = settings.accentColor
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
                }

                canvas.save()
                canvas.clipPath(clipPath)

                val trackBase = Themes.getTheme(settings.tileColor).normalColors.lastOrNull() ?: Color.rgb(16, 24, 52)
                trackPaint.color = LayoutMetrics.withAlpha(trackBase, if (Themes.isLightSurface(Themes.getTheme(settings.tileColor).normalColors)) 115 else 54)
                canvas.drawRect(rect, trackPaint)
                canvas.drawRect(0f, 0f, fillW, h, fillPaint)
                canvas.drawRect(0f, 0f, w, h * 0.52f, sheenPaint)
                canvas.restore()

                val sw = LayoutMetrics.dpF(ctx, if (isFocusedState) 1.45f else 0.95f)
                borderPaint.strokeWidth = sw
                rect.set(sw * 0.5f, sw * 0.5f, w - sw * 0.5f, h - sw * 0.5f)
                canvas.drawRoundRect(rect, r, r, borderPaint)

                textPaint.color = Themes.getPrimaryTextColor(settings.tileColor)
                textPaint.textSize = LayoutMetrics.dpF(ctx, 10.5f)
                textPaint.textAlign = Paint.Align.LEFT
                val ty = (h / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
                canvas.drawText("$icon  $title", LayoutMetrics.dpF(ctx, 12f), ty, textPaint)

                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText("$currentPct%", w - LayoutMetrics.dpF(ctx, 12f), ty, textPaint)
            }
        }
        parent.addView(sliderView, LinearLayout.LayoutParams(-1, dp(ctx, 40)).apply { bottomMargin = dp(ctx, 7) })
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

    // Maps symbol/emoji or semantic keys to vibrant duo-tone vector glyphs for colorful panels.
    fun resolveIconBadgeStyle(icon: String, fallbackAccent: Int): IconBadgeStyle = when (icon.trim()) {
        "☀", "brightness" -> IconBadgeStyle("sun", Color.rgb(255, 206, 62), Color.rgb(255, 118, 62))
        "🔊", "🔈", "🔇", "🎧", "speaker" -> IconBadgeStyle("speaker", Color.rgb(72, 224, 248), Color.rgb(92, 138, 255))
        "📶", "wifi" -> IconBadgeStyle("wifi", Color.rgb(58, 232, 168), Color.rgb(68, 198, 255))
        "🔵", "bluetooth" -> IconBadgeStyle("bluetooth", Color.rgb(88, 178, 255), Color.rgb(154, 108, 255))
        "📺", "tv" -> IconBadgeStyle("tv", Color.rgb(255, 112, 168), Color.rgb(172, 98, 255))
        "💾", "📦", "storage" -> IconBadgeStyle("storage", Color.rgb(122, 238, 132), Color.rgb(42, 196, 175))
        "🌙", "moon" -> IconBadgeStyle("moon", Color.rgb(255, 212, 92), Color.rgb(178, 132, 255))
        "👁", "eye" -> IconBadgeStyle("eye", Color.rgb(86, 216, 255), Color.rgb(112, 245, 192))
        "⏲️", "🕰️", "clock" -> IconBadgeStyle("clock", Color.rgb(188, 128, 255), Color.rgb(255, 118, 182))
        "🚀", "⚡", "bolt" -> IconBadgeStyle("bolt", Color.rgb(255, 196, 64), Color.rgb(255, 92, 128))
        "🔔", "🔕", "bell" -> IconBadgeStyle("bell", Color.rgb(255, 208, 72), Color.rgb(255, 118, 92))
        "📍", "pin" -> IconBadgeStyle("pin", Color.rgb(255, 104, 138), Color.rgb(255, 186, 84))
        "🔄", "refresh" -> IconBadgeStyle("refresh", Color.rgb(72, 224, 182), Color.rgb(88, 172, 255))
        "‹", "back" -> IconBadgeStyle("back", Color.rgb(138, 208, 255), Color.rgb(198, 148, 255))
        "✦", "🎛", "sparkle" -> IconBadgeStyle("sparkle", Color.rgb(212, 128, 255), Color.rgb(78, 228, 245))
        "⚙", "gear" -> IconBadgeStyle("gear", Color.rgb(78, 228, 198), Color.rgb(118, 172, 255))
        "🔓", "🛡", "power" -> IconBadgeStyle("power", Color.rgb(255, 108, 132), Color.rgb(255, 182, 86))
        "🖼", "image" -> IconBadgeStyle("image", Color.rgb(98, 218, 255), Color.rgb(212, 122, 255))
        else -> IconBadgeStyle(
            when {
                icon.all { it.isLetterOrDigit() } -> icon.lowercase(Locale.ROOT)
                else -> "sparkle"
            },
            fallbackAccent,
            Color.rgb(120, 225, 255)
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
        onClick: () -> Unit
    ) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(ctx, 11), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
        isFocusable = true
        isClickable = true

        val resolved = resolveIconBadgeStyle(icon, if (iconTint != 0) iconTint else settings.accentColor)
        val badgeSize = dp(ctx, 28)
        val glyphSize = dp(ctx, 16)
        val glyphView = VectorGlyphDesign(ctx, resolved.glyphKey, resolved.primary, resolved.secondary).apply {
            tag = "row_glyph"
        }
        val iconBadge = FrameLayout(ctx).apply {
            tag = "row_badge"
            background = glassBadgeBg(ctx, resolved.primary, resolved.secondary, cornerRadiusDp = 9f)
            addView(glyphView, FrameLayout.LayoutParams(glyphSize, glyphSize, Gravity.CENTER))
        }
        val titleTv = TextView(ctx).apply {
            text = title
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        val subTv = TextView(ctx).apply {
            text = sub
            textSize = 8.5f
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        val trailTv = TextView(ctx).apply {
            text = trailingText
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
        }

        val syncVisuals = {
            val primaryCol = Themes.getPrimaryTextColor(settings.tileColor)
            val secondaryCol = Themes.getSecondaryTextColor(settings.tileColor)
            val focused = hasFocus()
            background = glassCardBg(ctx, settings.accentColor, focused, settings.tileColor)
            titleTv.setTextColor(if (focused) Themes.getActiveGlassTextColor(settings.tileColor) else primaryCol)
            subTv.setTextColor(if (focused) Themes.getActiveGlassTextColor(settings.tileColor, secondary = true) else secondaryCol)
            trailTv.setTextColor(if (focused) Themes.getActiveGlassTextColor(settings.tileColor) else resolved.primary)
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
