// Important instructions:
// - Serve as the shared surface kit for section headers, glass cards, segmented tracks, and D-Pad pill sliders.
// - Support direct DPAD_LEFT / DPAD_RIGHT adjustments on pill sliders cleanly.

package shree.tvhome.panels

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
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

    data class PanelLifecycle(
        val onActivated: () -> Unit = {},
        val onDeactivated: () -> Unit = {}
    )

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

    fun glassCardBg(ctx: Context, accent: Int, active: Boolean, themeKey: String? = null) = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        if (active) {
            intArrayOf(
                LayoutMetrics.withAlpha(accent, 225),
                LayoutMetrics.withAlpha(accent, 145)
            )
        } else {
            val base = Themes.getTheme(themeKey).normalColors
            val topCol = base.firstOrNull() ?: Color.rgb(22, 34, 72)
            val botCol = base.lastOrNull() ?: topCol
            intArrayOf(
                LayoutMetrics.blendWithAccent(topCol, accent, 0.14f, 185),
                LayoutMetrics.withAlpha(botCol, 155)
            )
        }
    ).apply {
        cornerRadius = LayoutMetrics.dpF(ctx, 14f)
        setStroke(
            dp(ctx, if (active) 2 else 1),
            if (active) Color.WHITE else LayoutMetrics.withAlpha(accent, 115)
        )
    }

    fun addSegmentedTrack(
        ctx: Context,
        parent: LinearLayout,
        settings: AppSettings,
        options: List<Pair<String, String>>,
        getSelected: () -> String,
        onSelect: (String) -> Unit
    ) {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3))
            clipChildren = false
            clipToPadding = false
        }

        val buttons = ArrayList<Pair<String, TextView>>()
        val refreshChips = {
            val baseGlass = Themes.getGlassPanelColors(settings.tileColor, settings.accentColor, elevated = false)
            row.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(LayoutMetrics.withAlpha(baseGlass.first(), 135), LayoutMetrics.withAlpha(baseGlass.last(), 105))
            ).apply {
                cornerRadius = LayoutMetrics.dpF(ctx, 14f)
                setStroke(dp(ctx, 1), LayoutMetrics.withAlpha(settings.accentColor, 95))
            }
            val current = getSelected()
            val textColor = Themes.getPrimaryTextColor(settings.tileColor)
            val activeChipColors = intArrayOf(settings.accentColor)
            buttons.forEach { (k, tv) ->
                val isSel = k == current
                tv.setTextColor(
                    if (isSel || tv.hasFocus()) Themes.getAdaptiveTextColor(activeChipColors, secondary = false)
                    else textColor
                )
                tv.background = if (isSel || tv.hasFocus()) {
                    GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT,
                        intArrayOf(LayoutMetrics.withAlpha(settings.accentColor, 230), LayoutMetrics.withAlpha(settings.accentColor, 155))
                    ).apply {
                        cornerRadius = LayoutMetrics.dpF(ctx, 11f)
                        setStroke(dp(ctx, if (tv.hasFocus()) 2 else 1), Color.WHITE)
                    }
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
            private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
            private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.DEFAULT_BOLD
            }
            private val clipPath = Path()
            private val rect = RectF()
            private var isFocusedState = false
            private var lastFillW = -1f
            private var lastAccent = 0
            private val styleListener: () -> Unit = { invalidate() }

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

                canvas.save()
                canvas.clipPath(clipPath)

                val trackBase = Themes.getTheme(settings.tileColor).normalColors.lastOrNull() ?: Color.rgb(16, 24, 52)
                trackPaint.color = LayoutMetrics.withAlpha(trackBase, 110)
                canvas.drawRect(rect, trackPaint)

                val fillW = w * (currentPct / 100f)
                val safeFillW = fillW.coerceAtLeast(1f)
                if (lastFillW != safeFillW || lastAccent != settings.accentColor) {
                    lastFillW = safeFillW
                    lastAccent = settings.accentColor
                    val spec = Themes.getAccentSpec(settings.accentColor, settings.accentName)
                    val cols = spec.gradientColors.map { LayoutMetrics.withAlpha(it, 215) }.toIntArray()
                    fillPaint.shader = LinearGradient(
                        0f, 0f, safeFillW, 0f,
                        cols, null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, fillW, h, fillPaint)
                canvas.restore()

                borderPaint.strokeWidth = LayoutMetrics.dpF(ctx, if (isFocusedState) 2f else 1f)
                borderPaint.color = if (isFocusedState) Color.WHITE else LayoutMetrics.withAlpha(settings.accentColor, 110)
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
                fillPaint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), colors, null, Shader.TileMode.CLAMP)
            }
            canvas.drawCircle(cx, cy, r, fillPaint)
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
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    LayoutMetrics.withAlpha(resolved.primary, 58),
                    LayoutMetrics.withAlpha(resolved.secondary, 34)
                )
            ).apply {
                cornerRadius = LayoutMetrics.dpF(ctx, 9f)
                setStroke(dp(ctx, 1), LayoutMetrics.withAlpha(resolved.primary, 135))
            }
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
            background = glassCardBg(ctx, settings.accentColor, hasFocus(), settings.tileColor)
            titleTv.setTextColor(primaryCol)
            subTv.setTextColor(secondaryCol)
            trailTv.setTextColor(if (hasFocus()) primaryCol else resolved.primary)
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
        badge?.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                LayoutMetrics.withAlpha(resolved.primary, 58),
                LayoutMetrics.withAlpha(resolved.secondary, 34)
            )
        ).apply {
            cornerRadius = LayoutMetrics.dpF(ctx, 9f)
            setStroke(dp(ctx, 1), LayoutMetrics.withAlpha(resolved.primary, 135))
        }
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
