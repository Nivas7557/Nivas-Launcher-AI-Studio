package shree.tvhome.design

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import java.util.Calendar

class GreetingCardDesign(
    ctx: Context,
    private var userName: String,
    private var customPhrase: String,
    private var accentColor: Int,
    private var tileThemeKey: String = Themes.THEMES.first().key
) : LinearLayout(ctx) {

    private data class GreetingPeriodSpec(val hours: IntRange, val glyph: String, val label: String)

    private val greetingPeriods = listOf(
        GreetingPeriodSpec(5..11, "sun", "Good Morning"),
        GreetingPeriodSpec(12..16, "sun", "Good Afternoon"),
        GreetingPeriodSpec(17..20, "moon", "Good Evening")
    )

    private val glyphView = VectorGlyphDesign(ctx, "sun", Color.rgb(245, 214, 148), Color.rgb(138, 206, 255))
    private val titleTv = ContrastTextView(ctx)
    private var overlayBubble: TextView? = null
    private var fogAnim: ValueAnimator? = null
    private var fogProgress = 0f

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val topSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val airFogPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shaderMatrix = Matrix()
    private val shapePath = Path()
    private val avatarCutoutPath = Path()
    private val clipRect = RectF()

    private var cutoutCenterX = -1f
    private var cutoutCenterY = -1f
    private var cutoutRadius = 0f
    private var maxCardWidthPx: Int = Int.MAX_VALUE

    // Initializes greeting typography, pill geometry, and default time-based text.
    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        outlineProvider = null
        setWillNotDraw(false)
        setPadding(dp(14), dp(7), dp(16), dp(7))

        val glyphSz = dp(20)
        titleTv.apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.TITLE)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        addView(glyphView, LayoutParams(glyphSz, glyphSz).apply { rightMargin = dp(8) })
        addView(titleTv)
        updateGreeting(userName, customPhrase)
        setAccentColor(accentColor)
    }

    fun setMaxCardWidth(maxWidthPx: Int) {
        if (maxCardWidthPx == maxWidthPx) return
        maxCardWidthPx = maxWidthPx
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val cappedSpec = if (maxCardWidthPx < Int.MAX_VALUE) {
            val mode = MeasureSpec.getMode(widthMeasureSpec)
            val size = MeasureSpec.getSize(widthMeasureSpec)
            val cappedSize = if (mode == MeasureSpec.UNSPECIFIED) maxCardWidthPx else minOf(size, maxCardWidthPx)
            MeasureSpec.makeMeasureSpec(cappedSize, MeasureSpec.AT_MOST)
        } else {
            widthMeasureSpec
        }
        super.onMeasure(cappedSpec, heightMeasureSpec)
    }

    // Stores optional floating bubble reference associated with this greeting card.
    fun attachOverlayBubble(bubble: TextView) {
        overlayBubble = bubble
    }

    // Updates avatar circular cutout geometry and rebuilds the card path.
    fun setAvatarCutout(centerXInCard: Float, centerYInCard: Float, radiusWithGap: Float) {
        cutoutCenterX = centerXInCard
        cutoutCenterY = centerYInCard
        cutoutRadius = radiusWithGap
        rebuildShapePath(width, height)
        invalidate()
    }

    // Updates theme + accent visual context so greeting text and contrast halo stay synced with gloss + backdrop.
    fun setThemeContext(themeKey: String, accent: Int) {
        tileThemeKey = themeKey
        setAccentColor(accent)
    }

    // Updates the accent gradient tint and rebuilds the diagonal air-fog shader.
    fun setAccentColor(accent: Int) {
        accentColor = accent
        syncTypographyColors()
        if (width > 0 && height > 0) {
            rebuildShaders(width.toFloat(), height.toFloat())
        }
        invalidate()
    }

    private fun syncTypographyColors() {
        val cardSurface = intArrayOf(
            LayoutMetrics.withAlpha(accentColor, 88),
            Color.argb(52, 22, 34, 72),
            LayoutMetrics.withAlpha(accentColor, 42)
        )
        titleTv.setTextColor(Themes.getAdaptiveTextColor(cardSurface, secondary = false, accentColor = accentColor))
        Themes.applySurfaceTextShadow(titleTv, cardSurface, strong = true)
    }

    // Updates greeting phrase, font family, and user name based on Greeting Studio settings (preserving air-fog & avatar cutout).
    fun updateGreeting(name: String, phrase: String, styleKey: String = "timeOfDay", fontFamily: String = "sans-serif-medium") {
        userName = name
        customPhrase = phrase

        val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val matched = greetingPeriods.find { hr in it.hours }
        val glyphKey = matched?.glyph ?: "moon"
        val autoGreet = matched?.label ?: "Good Night"

        val primaryGlyph = if (glyphKey == "sun") Color.rgb(248, 222, 162) else Color.rgb(186, 218, 255)
        val secondaryGlyph = if (glyphKey == "sun") Color.rgb(142, 206, 255) else Color.rgb(232, 198, 138)
        glyphView.setIcon(glyphKey, primaryGlyph, secondaryGlyph)
        titleTv.typeface = Typeface.create(fontFamily, Typeface.BOLD)
        val cleanName = userName.trim()

        titleTv.text = when (styleKey) {
            "minimal" -> cleanName.ifEmpty { autoGreet }
            "welcome" -> if (cleanName.isNotEmpty()) "Welcome Back, $cleanName" else "Welcome Back"
            "custom" -> {
                val p = customPhrase.trim().ifEmpty { "Hello" }
                if (cleanName.isNotEmpty()) "$p, $cleanName" else p
            }
            else -> if (cleanName.isNotEmpty()) "$autoGreet, $cleanName" else autoGreet
        }
        syncTypographyColors()
    }

    // Subtracts the avatar circle path from the rounded pill path so the seam stays crisp.
    private fun rebuildShapePath(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val r = h / 2f
        clipRect.set(0f, 0f, w.toFloat(), h.toFloat())
        shapePath.reset()
        shapePath.addRoundRect(clipRect, r, r, Path.Direction.CW)

        if (cutoutRadius > 0f) {
            avatarCutoutPath.reset()
            avatarCutoutPath.addCircle(cutoutCenterX, cutoutCenterY, cutoutRadius, Path.Direction.CW)
            shapePath.op(avatarCutoutPath, Path.Op.DIFFERENCE)
        }
    }

    // Builds translucent crystal glass gradient, specular sheen, bevel rim, and 45-degree diagonal air-fog dissolve shader.
    private fun rebuildShaders(w: Float, h: Float) {
        bgPaint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                LayoutMetrics.withAlpha(accentColor, 88),
                Color.argb(52, 22, 34, 72),
                LayoutMetrics.withAlpha(accentColor, 42)
            ),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP
        )

        topSheenPaint.shader = LinearGradient(
            0f, 0f, 0f, h * 0.55f,
            intArrayOf(Color.argb(56, 255, 255, 255), Color.argb(16, 255, 255, 255), Color.TRANSPARENT),
            floatArrayOf(0f, 0.36f, 1f),
            Shader.TileMode.CLAMP
        )

        rimStrokePaint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                Color.argb(145, 255, 255, 255),
                LayoutMetrics.withAlpha(accentColor, 115),
                Color.argb(34, 255, 255, 255)
            ),
            null,
            Shader.TileMode.CLAMP
        )

        // Wide diagonal mist gradient that dissolves smoothly at both leading and trailing edges.
        airFogPaint.shader = LinearGradient(
            0f, 0f, w * 0.72f, h * 1.15f,
            intArrayOf(
                Color.TRANSPARENT,
                LayoutMetrics.withAlpha(accentColor, 26),
                Color.argb(64, 255, 255, 255),
                LayoutMetrics.withAlpha(accentColor, 34),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.26f, 0.50f, 0.74f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    // Rebuilds path and starts continuous diagonal air-fog drift animation.
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        rebuildShapePath(w, h)
        rebuildShaders(w.toFloat(), h.toFloat())

        fogAnim?.cancel()
        fogAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 4600L
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                fogProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    // Draws the sculpted crystal glass greeting background, upper specular reflection, and beveled rim.
    override fun onDraw(canvas: Canvas) {
        if (width > 0 && height > 0) {
            canvas.drawPath(shapePath, bgPaint)
            canvas.save()
            canvas.clipPath(shapePath)
            canvas.drawRect(0f, 0f, width.toFloat(), height * 0.55f, topSheenPaint)
            canvas.restore()
            rimStrokePaint.strokeWidth = LayoutMetrics.dpF(context, 1f)
            canvas.drawPath(shapePath, rimStrokePaint)
        }
        super.onDraw(canvas)
    }

    // Clips and drifts the diagonal air-fog mist across the greeting card while dissolving its alpha near edges.
    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (width > 0 && height > 0 && airFogPaint.shader != null) {
            val w = width.toFloat()
            val h = height.toFloat()
            // Dissolve opacity smoothly at start (0.0) and end (1.0) of the drift cycle.
            val dissolveEnvelope = kotlin.math.sin(fogProgress * Math.PI).toFloat().coerceIn(0f, 1f)
            airFogPaint.alpha = (255 * dissolveEnvelope).toInt()

            val dx = (-w * 0.65f) + (w * 1.45f * fogProgress)
            val dy = (-h * 0.25f) + (h * 0.50f * fogProgress)
            canvas.save()
            canvas.clipPath(shapePath)
            shaderMatrix.setTranslate(dx, dy)
            airFogPaint.shader.setLocalMatrix(shaderMatrix)
            canvas.drawRect(0f, 0f, w, h, airFogPaint)
            canvas.restore()
        }
    }

    // Stops fog animation when detached from window.
    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        fogAnim?.cancel()
    }

    private fun dp(v: Int): Int = LayoutMetrics.dp(context, v)
}
