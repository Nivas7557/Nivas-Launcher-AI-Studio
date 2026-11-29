// Important instructions:
// - Render lightweight, colorful duo-tone gradient vector glyphs directly on Canvas with zero per-frame allocations.
// - Cache LinearGradient shaders across view size and color changes to keep RAM and CPU minimal.

package shree.tvhome.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class VectorGlyphDesign(
    ctx: Context,
    private var iconType: String,
    private var tintColor: Int = Color.WHITE,
    private var secondaryColor: Int = 0
) : View(ctx) {

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = tintColor
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = tintColor
    }
    private val accentStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val accentFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val path = Path()
    private val rect = RectF()
    private var cachedW = 0f
    private var cachedH = 0f
    private var cachedPrimary = 0
    private var cachedSecondary = 0

    // Updates glyph key and duo-tone gradient colors cleanly without recreating the view.
    fun setIcon(type: String, color: Int = tintColor, accent: Int = secondaryColor) {
        if (iconType == type && tintColor == color && secondaryColor == accent) return
        iconType = type
        tintColor = color
        secondaryColor = accent
        cachedPrimary = 0
        invalidate()
    }

    // Derives a vivid complementary partner color automatically when only a single tint is supplied.
    private fun resolveSecondaryColor(): Int {
        if (secondaryColor != 0) return secondaryColor
        val hsv = FloatArray(3)
        Color.colorToHSV(tintColor, hsv)
        if (hsv[1] < 0.15f) return Color.rgb(125, 210, 255)
        hsv[0] = (hsv[0] + 38f) % 360f
        hsv[1] = (hsv[1] * 0.92f).coerceIn(0.45f, 1f)
        hsv[2] = maxOf(hsv[2], 0.92f)
        return Color.HSVToColor(Color.alpha(tintColor), hsv)
    }

    // Rebuilds cached gradient shaders only when bounds or colors change.
    private fun ensureShaders(w: Float, h: Float) {
        val sec = resolveSecondaryColor()
        if (cachedW == w && cachedH == h && cachedPrimary == tintColor && cachedSecondary == sec) return
        cachedW = w
        cachedH = h
        cachedPrimary = tintColor
        cachedSecondary = sec

        val grad = LinearGradient(0f, 0f, w, h, tintColor, sec, Shader.TileMode.CLAMP)
        strokePaint.shader = grad
        fillPaint.shader = grad
        accentStrokePaint.color = sec
        accentFillPaint.color = sec
    }

    // Draws primary and colorful panel/header vector glyphs proportionally inside view bounds.
    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        ensureShaders(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.35f
        val strokeW = maxOf(2f, minOf(w, h) * 0.088f)
        strokePaint.strokeWidth = strokeW
        accentStrokePaint.strokeWidth = strokeW

        when (iconType) {
            "mic" -> {
                rect.set(cx - r * 0.34f, cy - r * 0.85f, cx + r * 0.34f, cy + r * 0.15f)
                canvas.drawRoundRect(rect, r * 0.34f, r * 0.34f, strokePaint)
                rect.set(cx - r * 0.68f, cy - r * 0.45f, cx + r * 0.68f, cy + r * 0.52f)
                canvas.drawArc(rect, 0f, 180f, false, accentStrokePaint)
                canvas.drawLine(cx, cy + r * 0.52f, cx, cy + r * 0.90f, strokePaint)
                canvas.drawLine(cx - r * 0.38f, cy + r * 0.90f, cx + r * 0.38f, cy + r * 0.90f, accentStrokePaint)
            }
            "wifi" -> {
                canvas.drawCircle(cx, cy + r * 0.62f, strokeW * 0.78f, accentFillPaint)
                for (i in 1..3) {
                    val rad = r * (0.38f * i)
                    rect.set(cx - rad, cy + r * 0.62f - rad, cx + rad, cy + r * 0.62f + rad)
                    canvas.drawArc(rect, 225f, 90f, false, if (i == 2) accentStrokePaint else strokePaint)
                }
            }
            "bell" -> {
                path.reset()
                path.moveTo(cx - r * 0.68f, cy + r * 0.42f)
                path.lineTo(cx + r * 0.68f, cy + r * 0.42f)
                path.cubicTo(cx + r * 0.48f, cy + r * 0.18f, cx + r * 0.52f, cy - r * 0.68f, cx, cy - r * 0.75f)
                path.cubicTo(cx - r * 0.52f, cy - r * 0.68f, cx - r * 0.48f, cy + r * 0.18f, cx - r * 0.68f, cy + r * 0.42f)
                canvas.drawPath(path, strokePaint)
                rect.set(cx - r * 0.22f, cy + r * 0.48f, cx + r * 0.22f, cy + r * 0.82f)
                canvas.drawArc(rect, 0f, 180f, false, accentStrokePaint)
            }
            "sparkle" -> {
                path.reset()
                path.moveTo(cx, cy - r * 0.96f)
                path.quadTo(cx, cy, cx + r * 0.96f, cy)
                path.quadTo(cx, cy, cx, cy + r * 0.96f)
                path.quadTo(cx, cy, cx - r * 0.96f, cy)
                path.quadTo(cx, cy, cx, cy - r * 0.96f)
                path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawCircle(cx + r * 0.65f, cy - r * 0.65f, r * 0.16f, accentFillPaint)
            }
            "gear" -> {
                canvas.drawCircle(cx, cy, r * 0.40f, accentStrokePaint)
                for (i in 0 until 8) {
                    val ang = Math.toRadians(i * 45.0)
                    val x1 = (cx + cos(ang) * r * 0.62f).toFloat()
                    val y1 = (cy + sin(ang) * r * 0.62f).toFloat()
                    val x2 = (cx + cos(ang) * r * 0.92f).toFloat()
                    val y2 = (cy + sin(ang) * r * 0.92f).toFloat()
                    canvas.drawLine(x1, y1, x2, y2, strokePaint)
                }
            }
            "power" -> {
                rect.set(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f)
                canvas.drawArc(rect, -55f, 290f, false, strokePaint)
                canvas.drawLine(cx, cy - r * 0.92f, cx, cy - r * 0.12f, accentStrokePaint)
            }
            "bolt" -> {
                path.reset()
                path.moveTo(cx + r * 0.12f, cy - r * 0.92f)
                path.lineTo(cx - r * 0.55f, cy + r * 0.08f)
                path.lineTo(cx + r * 0.05f, cy + r * 0.08f)
                path.lineTo(cx - r * 0.15f, cy + r * 0.92f)
                path.lineTo(cx + r * 0.55f, cy - r * 0.08f)
                path.lineTo(cx - r * 0.05f, cy - r * 0.08f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
            else -> drawExtraIcons(canvas, cx, cy, r, strokeW)
        }
    }

    // Draws secondary and panel category glyphs without per-frame object allocation.
    private fun drawExtraIcons(canvas: Canvas, cx: Float, cy: Float, r: Float, strokeW: Float) {
        when (iconType) {
            "user" -> {
                canvas.drawCircle(cx, cy - r * 0.34f, r * 0.36f, strokePaint)
                rect.set(cx - r * 0.68f, cy + r * 0.22f, cx + r * 0.68f, cy + r * 1.15f)
                canvas.drawArc(rect, 180f, 180f, false, accentStrokePaint)
            }
            "grid", "apps" -> {
                val gap = r * 0.16f
                val box = r * 0.44f
                canvas.drawRoundRect(cx - box - gap, cy - box - gap, cx - gap, cy - gap, 4f, 4f, strokePaint)
                canvas.drawRoundRect(cx + gap, cy - box - gap, cx + box + gap, cy - gap, 4f, 4f, accentStrokePaint)
                canvas.drawRoundRect(cx - box - gap, cy + gap, cx - gap, cy + box + gap, 4f, 4f, accentStrokePaint)
                canvas.drawRoundRect(cx + gap, cy + gap, cx + box + gap, cy + box + gap, 4f, 4f, strokePaint)
            }
            "heart" -> {
                path.reset()
                path.moveTo(cx, cy + r * 0.78f)
                path.cubicTo(cx - r * 1.1f, cy + r * 0.1f, cx - r * 0.85f, cy - r * 0.85f, cx, cy - r * 0.32f)
                path.cubicTo(cx + r * 0.85f, cy - r * 0.85f, cx + r * 1.1f, cy + r * 0.1f, cx, cy + r * 0.78f)
                canvas.drawPath(path, fillPaint)
            }
            "image" -> {
                rect.set(cx - r * 0.84f, cy - r * 0.66f, cx + r * 0.84f, cy + r * 0.66f)
                canvas.drawRoundRect(rect, 6f, 6f, strokePaint)
                canvas.drawCircle(cx - r * 0.35f, cy - r * 0.22f, r * 0.16f, accentFillPaint)
                path.reset()
                path.moveTo(cx - r * 0.65f, cy + r * 0.55f)
                path.lineTo(cx - r * 0.12f, cy + r * 0.05f)
                path.lineTo(cx + r * 0.22f, cy + r * 0.35f)
                path.lineTo(cx + r * 0.45f, cy + r * 0.12f)
                path.lineTo(cx + r * 0.72f, cy + r * 0.55f)
                canvas.drawPath(path, accentStrokePaint)
            }
            "moon" -> {
                path.reset()
                path.moveTo(cx + r * 0.28f, cy - r * 0.80f)
                path.cubicTo(cx - r * 0.68f, cy - r * 0.65f, cx - r * 0.68f, cy + r * 0.65f, cx + r * 0.28f, cy + r * 0.80f)
                path.cubicTo(cx - r * 0.18f, cy + r * 0.45f, cx - r * 0.18f, cy - r * 0.45f, cx + r * 0.28f, cy - r * 0.80f)
                canvas.drawPath(path, fillPaint)
            }
            "sun" -> {
                canvas.drawCircle(cx, cy, r * 0.42f, fillPaint)
                for (i in 0 until 8) {
                    val ang = Math.toRadians(i * 45.0)
                    canvas.drawLine(
                        (cx + cos(ang) * r * 0.64f).toFloat(),
                        (cy + sin(ang) * r * 0.64f).toFloat(),
                        (cx + cos(ang) * r * 0.92f).toFloat(),
                        (cy + sin(ang) * r * 0.92f).toFloat(),
                        accentStrokePaint
                    )
                }
            }
            "speaker" -> {
                path.reset()
                path.moveTo(cx - r * 0.75f, cy - r * 0.28f)
                path.lineTo(cx - r * 0.35f, cy - r * 0.28f)
                path.lineTo(cx + r * 0.08f, cy - r * 0.66f)
                path.lineTo(cx + r * 0.08f, cy + r * 0.66f)
                path.lineTo(cx - r * 0.35f, cy + r * 0.28f)
                path.lineTo(cx - r * 0.75f, cy + r * 0.28f)
                path.close()
                canvas.drawPath(path, fillPaint)
                rect.set(cx - r * 0.1f, cy - r * 0.42f, cx + r * 0.52f, cy + r * 0.42f)
                canvas.drawArc(rect, -50f, 100f, false, accentStrokePaint)
                rect.set(cx - r * 0.1f, cy - r * 0.72f, cx + r * 0.82f, cy + r * 0.72f)
                canvas.drawArc(rect, -50f, 100f, false, accentStrokePaint)
            }
            "clock" -> {
                canvas.drawCircle(cx, cy, r * 0.80f, strokePaint)
                canvas.drawLine(cx, cy, cx, cy - r * 0.45f, accentStrokePaint)
                canvas.drawLine(cx, cy, cx + r * 0.38f, cy + r * 0.16f, strokePaint)
            }
            "eye" -> {
                path.reset()
                path.moveTo(cx - r * 0.92f, cy)
                path.quadTo(cx, cy - r * 0.78f, cx + r * 0.92f, cy)
                path.quadTo(cx, cy + r * 0.78f, cx - r * 0.92f, cy)
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.28f, accentFillPaint)
            }
            "tv" -> {
                rect.set(cx - r * 0.86f, cy - r * 0.64f, cx + r * 0.86f, cy + r * 0.42f)
                canvas.drawRoundRect(rect, r * 0.18f, r * 0.18f, strokePaint)
                canvas.drawLine(cx - r * 0.40f, cy + r * 0.76f, cx + r * 0.40f, cy + r * 0.76f, accentStrokePaint)
                canvas.drawLine(cx, cy + r * 0.42f, cx, cy + r * 0.76f, accentStrokePaint)
            }
            "bluetooth" -> {
                path.reset()
                path.moveTo(cx - r * 0.05f, cy - r * 0.85f)
                path.lineTo(cx - r * 0.05f, cy + r * 0.85f)
                path.lineTo(cx + r * 0.52f, cy + r * 0.38f)
                path.lineTo(cx - r * 0.52f, cy - r * 0.38f)
                path.moveTo(cx - r * 0.05f, cy - r * 0.85f)
                path.lineTo(cx + r * 0.52f, cy - r * 0.38f)
                path.lineTo(cx - r * 0.52f, cy + r * 0.38f)
                canvas.drawPath(path, strokePaint)
            }
            "storage" -> {
                rect.set(cx - r * 0.72f, cy - r * 0.66f, cx + r * 0.72f, cy + r * 0.66f)
                canvas.drawRoundRect(rect, r * 0.20f, r * 0.20f, strokePaint)
                canvas.drawLine(cx - r * 0.45f, cy - r * 0.10f, cx + r * 0.45f, cy - r * 0.10f, accentStrokePaint)
                canvas.drawCircle(cx + r * 0.35f, cy + r * 0.32f, strokeW * 0.55f, accentFillPaint)
            }
            "pin" -> {
                path.reset()
                path.moveTo(cx, cy + r * 0.90f)
                path.cubicTo(cx - r * 0.65f, cy + r * 0.25f, cx - r * 0.72f, cy - r * 0.78f, cx, cy - r * 0.78f)
                path.cubicTo(cx + r * 0.72f, cy - r * 0.78f, cx + r * 0.65f, cy + r * 0.25f, cx, cy + r * 0.90f)
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx, cy - r * 0.20f, r * 0.24f, accentFillPaint)
            }
            "refresh" -> {
                rect.set(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f)
                canvas.drawArc(rect, -35f, 280f, false, strokePaint)
                path.reset()
                path.moveTo(cx + r * 0.38f, cy - r * 0.75f)
                path.lineTo(cx + r * 0.85f, cy - r * 0.55f)
                path.lineTo(cx + r * 0.52f, cy - r * 0.20f)
                canvas.drawPath(path, accentStrokePaint)
            }
            "back" -> {
                path.reset()
                path.moveTo(cx + r * 0.35f, cy - r * 0.62f)
                path.lineTo(cx - r * 0.35f, cy)
                path.lineTo(cx + r * 0.35f, cy + r * 0.62f)
                canvas.drawPath(path, strokePaint)
            }
            else -> {
                rect.set(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f)
                canvas.drawRoundRect(rect, r * 0.35f, r * 0.35f, strokePaint)
            }
        }
    }
}
