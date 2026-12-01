// Important instructions:
// - Render 16:9 TV Banner 3D embedded silhouettes (Banner, Squircle, 16:9 Capsule, 16:9 Heart) with natural organic airflow focus glow.
// - Cache all shaders, paths, and bevel gradients outside dispatchDraw for zero per-frame allocations and zero RAM lag.
package shree.tvhome.design

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import kotlin.math.sin

class FocusAppGlowDesign(
    ctx: Context,
    private val settings: AppSettings,
    private var appDominantColor: Int
) : FrameLayout(ctx) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val topSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bevelShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bevelHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val outerFeatherPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val outerFeatherPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val airflowRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val shapePath = Path()
    private val innerBevelPath = Path()
    private val rect = RectF()
    private val shadowRect = RectF()
    private val bevelRect = RectF()
    private val sheenRect = RectF()
    private val shimmerMatrix = Matrix()
    private val flowMatrix = Matrix()

    private var airflowSweep: SweepGradient? = null
    private var shimmerFraction = -1f
    private var breathPhase = 0f
    private var flowAngleDeg = 0f
    private var focusAnim: ValueAnimator? = null
    private var isVisualFocused = false

    private var cachedWidth = 0f
    private var cachedHeight = 0f
    private var cachedThemeKey = ""
    private var cachedShapeKey = ""
    private var cachedFocusState = false
    private var cachedGlowColor = 0
    private var cachedAccentColor = 0

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
        outlineProvider = null
    }

    // Returns the active glow color for this app tile, falling back to current accent when unavailable.
    fun getDominantGlowColor(): Int = if (appDominantColor != 0) appDominantColor else settings.accentColor

    // Updates the app's dominant icon color without recreating the view.
    fun setDominantColor(color: Int) {
        if (appDominantColor != color) {
            appDominantColor = color
            cachedThemeKey = ""
            invalidate()
        }
    }

    // Starts or stops the natural organic breathing airflow aura on focus change.
    fun setFocusVisualActive(active: Boolean) {
        if (isVisualFocused == active && (focusAnim?.isRunning == active)) return
        isVisualFocused = active
        focusAnim?.cancel()
        cachedThemeKey = ""
        if (active) {
            focusAnim = ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 5600L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { anim ->
                    flowAngleDeg = anim.animatedValue as Float
                    val rad = Math.toRadians((flowAngleDeg * 2.0))
                    breathPhase = ((sin(rad) + 1.0) * 0.5).toFloat()
                    val cyclePos = (flowAngleDeg % 180f) / 180f
                    shimmerFraction = if (cyclePos < 0.55f) (cyclePos / 0.55f) else -1f
                    invalidate()
                }
                start()
            }
        } else {
            breathPhase = 0f
            flowAngleDeg = 0f
            shimmerFraction = -1f
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        focusAnim?.cancel()
        focusAnim = null
    }

    // Builds the silhouette inside full 16:9 banner bounds (16:9 Heart, 16:9 Capsule, Squircle, or Banner).
    private fun buildSilhouettePath(targetPath: Path, targetRect: RectF, w: Float, h: Float, inset: Float) {
        targetPath.reset()
        targetRect.set(inset, inset, (w - inset).coerceAtLeast(inset + 2f), (h - inset).coerceAtLeast(inset + 2f))
        val rw = targetRect.width()
        val rh = targetRect.height()
        when (settings.tileShape) {
            "circle" -> {
                // True 16:9 full-width capsule/pill matching the TV banner footprint cleanly.
                val capsuleR = (rh * 0.5f).coerceAtLeast(4f)
                targetPath.addRoundRect(targetRect, capsuleR, capsuleR, Path.Direction.CW)
            }
            "heart" -> {
                // Proportional 16:9 wide Heart spanning the full TV banner width & height.
                val l = targetRect.left
                val t = targetRect.top
                targetPath.moveTo(l + rw * 0.50f, t + rh * 0.96f)
                targetPath.cubicTo(
                    l + rw * 0.36f, t + rh * 0.88f,
                    l + rw * 0.02f, t + rh * 0.62f,
                    l + rw * 0.02f, t + rh * 0.34f
                )
                targetPath.cubicTo(
                    l + rw * 0.02f, t + rh * 0.11f,
                    l + rw * 0.22f, t + rh * 0.02f,
                    l + rw * 0.38f, t + rh * 0.04f
                )
                targetPath.cubicTo(
                    l + rw * 0.45f, t + rh * 0.05f,
                    l + rw * 0.49f, t + rh * 0.13f,
                    l + rw * 0.50f, t + rh * 0.22f
                )
                targetPath.cubicTo(
                    l + rw * 0.51f, t + rh * 0.13f,
                    l + rw * 0.55f, t + rh * 0.05f,
                    l + rw * 0.62f, t + rh * 0.04f
                )
                targetPath.cubicTo(
                    l + rw * 0.78f, t + rh * 0.02f,
                    l + rw * 0.98f, t + rh * 0.11f,
                    l + rw * 0.98f, t + rh * 0.34f
                )
                targetPath.cubicTo(
                    l + rw * 0.98f, t + rh * 0.62f,
                    l + rw * 0.64f, t + rh * 0.88f,
                    l + rw * 0.50f, t + rh * 0.96f
                )
                targetPath.close()
            }
            "squircle" -> {
                val r = minOf(LayoutMetrics.dpF(context, 16f), rh * 0.24f)
                targetPath.addRoundRect(targetRect, r, r, Path.Direction.CW)
            }
            else -> {
                val r = minOf(LayoutMetrics.dpF(context, 11f), rh * 0.16f)
                targetPath.addRoundRect(targetRect, r, r, Path.Direction.CW)
            }
        }
    }

    // Rebuilds cached gradient shaders only when bounds, theme, shape, focus state, or glow color change.
    private fun ensureShaders(w: Float, h: Float, focused: Boolean, glowColor: Int) {
        val curShape = settings.tileShape
        val curAccent = settings.accentColor
        if (w == cachedWidth &&
            h == cachedHeight &&
            settings.tileColor == cachedThemeKey &&
            curShape == cachedShapeKey &&
            focused == cachedFocusState &&
            glowColor == cachedGlowColor &&
            curAccent == cachedAccentColor
        ) return

        cachedWidth = w
        cachedHeight = h
        cachedThemeKey = settings.tileColor
        cachedShapeKey = curShape
        cachedFocusState = focused
        cachedGlowColor = glowColor
        cachedAccentColor = curAccent

        val theme = Themes.getTheme(settings.tileColor)
        val baseCols = if (focused) theme.focusedColors else theme.normalColors
        val tintedCols = baseCols.mapIndexed { idx, col ->
            if (idx == 0) LayoutMetrics.blendWithAccent(col, glowColor, if (focused) 0.30f else 0.16f, Color.alpha(col)) else col
        }.toIntArray()
        bgPaint.shader = LinearGradient(0f, 0f, w * 0.72f, h, tintedCols, null, Shader.TileMode.CLAMP)

        sheenRect.set(0f, 0f, w, h * 0.48f)
        topSheenPaint.shader = LinearGradient(
            0f, 0f, 0f, h * 0.48f,
            intArrayOf(
                Color.argb(if (focused) 64 else 34, 255, 255, 255),
                Color.argb(if (focused) 22 else 11, 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP
        )

        auraPaint.shader = RadialGradient(
            w * 0.5f, h * 0.42f, maxOf(w, h) * 0.68f,
            intArrayOf(LayoutMetrics.withAlpha(glowColor, 135), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )

        shimmerPaint.shader = LinearGradient(
            0f, 0f, w * 0.52f, h * 0.35f,
            intArrayOf(Color.TRANSPARENT, Color.argb(52, 255, 255, 255), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )

        val bevelHighlightCols = intArrayOf(
            Color.argb(if (focused) 128 else 76, 255, 255, 255),
            Color.argb(16, 255, 255, 255),
            Color.argb(0, 0, 0, 0)
        )
        bevelHighlightPaint.shader = LinearGradient(0f, 0f, w * 0.65f, h * 0.65f, bevelHighlightCols, null, Shader.TileMode.CLAMP)

        val bevelShadowCols = intArrayOf(
            Color.argb(0, 0, 0, 0),
            Color.argb(26, 0, 0, 0),
            Color.argb(75, 0, 0, 0)
        )
        bevelShadowPaint.shader = LinearGradient(w * 0.25f, h * 0.25f, w, h, bevelShadowCols, null, Shader.TileMode.CLAMP)

        rimPaint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                Color.argb(125, 255, 255, 255),
                Color.argb(48, 255, 255, 255),
                Color.argb(24, 255, 255, 255)
            ),
            null, Shader.TileMode.CLAMP
        )

        val accentSpec = Themes.getAccentSpec(curAccent, settings.accentName)
        val secondaryHighlight = accentSpec.gradientColors.lastOrNull() ?: curAccent
        val sweepCols = intArrayOf(
            LayoutMetrics.withAlpha(glowColor, 245),
            LayoutMetrics.withAlpha(secondaryHighlight, 215),
            Color.argb(235, 255, 255, 255),
            LayoutMetrics.withAlpha(curAccent, 210),
            LayoutMetrics.withAlpha(glowColor, 245)
        )
        val stops = floatArrayOf(0f, 0.24f, 0.50f, 0.76f, 1f)
        airflowSweep = SweepGradient(w * 0.5f, h * 0.5f, sweepCols, stops)
        airflowRimPaint.shader = airflowSweep

        val shadowShiftY = LayoutMetrics.dpF(context, 7f)
        shadowRect.set(0f, shadowShiftY, w, h + shadowShiftY * 1.35f)
        dropShadowPaint.shader = RadialGradient(
            w * 0.5f, h * 0.56f + shadowShiftY * 0.4f, maxOf(w, h) * 0.62f,
            intArrayOf(Color.argb(145, 0, 0, 0), Color.argb(65, 0, 0, 0), Color.TRANSPARENT),
            floatArrayOf(0.15f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    // Draws outer breathing airflow halo, 3D embedded banner artwork, beveled depth rims, and breeze shimmer with zero allocations.
    override fun dispatchDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val focused = isVisualFocused || hasFocus()
        val glowColor = getDominantGlowColor()
        ensureShaders(w, h, focused, glowColor)

        val inset = LayoutMetrics.dpF(context, 1.5f)
        buildSilhouettePath(shapePath, rect, w, h, inset)
        buildSilhouettePath(innerBevelPath, bevelRect, w, h, inset + LayoutMetrics.dpF(context, 1.6f))

        // 1. Floating 3D drop shadow + wide multi-layer natural airflow breathing aura when focused.
        if (focused) {
            canvas.drawOval(shadowRect, dropShadowPaint)

            outerFeatherPaint1.strokeWidth = LayoutMetrics.dpF(context, 11.5f + (breathPhase * 4.5f))
            outerFeatherPaint1.color = LayoutMetrics.withAlpha(glowColor, (32 + breathPhase * 34).toInt().coerceIn(24, 72))
            canvas.drawPath(shapePath, outerFeatherPaint1)

            outerFeatherPaint2.strokeWidth = LayoutMetrics.dpF(context, 5.5f + (breathPhase * 2.5f))
            outerFeatherPaint2.color = LayoutMetrics.withAlpha(glowColor, (78 + breathPhase * 68).toInt().coerceIn(68, 155))
            canvas.drawPath(shapePath, outerFeatherPaint2)
        }

        // 2. Clipped 3D embedded TV banner base + artwork + glass top-sheen + inner 3D bevel depth.
        val saveCount = canvas.save()
        canvas.clipPath(shapePath)
        canvas.drawPath(shapePath, bgPaint)
        super.dispatchDraw(canvas)

        if (focused) {
            auraPaint.alpha = (65 + (breathPhase * 55)).toInt().coerceIn(55, 130)
            canvas.drawRect(0f, 0f, w, h, auraPaint)
        }

        canvas.drawRect(sheenRect, topSheenPaint)

        // Recessed 3D embedded depth bevels along inner contour.
        bevelShadowPaint.strokeWidth = LayoutMetrics.dpF(context, 3.2f)
        canvas.drawPath(innerBevelPath, bevelShadowPaint)
        bevelHighlightPaint.strokeWidth = LayoutMetrics.dpF(context, 1.8f)
        canvas.drawPath(innerBevelPath, bevelHighlightPaint)

        if (focused && shimmerFraction in 0f..1f && shimmerPaint.shader != null) {
            val sweepX = (-0.5f + shimmerFraction * 2.0f) * w
            shimmerMatrix.setTranslate(sweepX, 0f)
            shimmerPaint.shader.setLocalMatrix(shimmerMatrix)
            canvas.drawRect(0f, 0f, w, h, shimmerPaint)
        }
        canvas.restoreToCount(saveCount)

        // 3. Rotating infinite-airflow contour rim (focused) or crisp subtle 3D frame (idle).
        if (focused) {
            airflowSweep?.let { shader ->
                flowMatrix.setRotate(flowAngleDeg, w * 0.5f, h * 0.5f)
                shader.setLocalMatrix(flowMatrix)
            }
            airflowRimPaint.strokeWidth = LayoutMetrics.dpF(context, 2.5f + breathPhase * 0.5f)
            airflowRimPaint.alpha = (205 + breathPhase * 50).toInt().coerceIn(195, 255)
            canvas.drawPath(shapePath, airflowRimPaint)
        } else {
            rimPaint.strokeWidth = LayoutMetrics.dpF(context, 1.05f)
            canvas.drawPath(shapePath, rimPaint)
        }
    }
}
