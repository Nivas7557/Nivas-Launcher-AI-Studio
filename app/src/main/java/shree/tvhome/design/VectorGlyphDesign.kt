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
        val r = minOf(w, h) * 0.37f
        val strokeW = maxOf(2.1f, minOf(w, h) * 0.082f)
        strokePaint.strokeWidth = strokeW
        accentStrokePaint.strokeWidth = strokeW

        when (iconType) {
            "mic" -> {
                rect.set(cx - r * 0.32f, cy - r * 0.86f, cx + r * 0.32f, cy + r * 0.14f)
                canvas.drawRoundRect(rect, r * 0.32f, r * 0.32f, strokePaint)
                rect.set(cx - r * 0.66f, cy - r * 0.42f, cx + r * 0.66f, cy + r * 0.50f)
                canvas.drawArc(rect, 0f, 180f, false, accentStrokePaint)
                canvas.drawLine(cx, cy + r * 0.50f, cx, cy + r * 0.88f, strokePaint)
                canvas.drawLine(cx - r * 0.36f, cy + r * 0.88f, cx + r * 0.36f, cy + r * 0.88f, accentStrokePaint)
            }
            "wifi" -> {
                canvas.drawCircle(cx, cy + r * 0.64f, strokeW * 0.78f, accentFillPaint)
                for (i in 1..3) {
                    val rad = r * (0.39f * i)
                    rect.set(cx - rad, cy + r * 0.64f - rad, cx + rad, cy + r * 0.64f + rad)
                    canvas.drawArc(rect, 224f, 92f, false, if (i == 2) accentStrokePaint else strokePaint)
                }
            }
            "bell" -> {
                path.reset()
                path.moveTo(cx - r * 0.66f, cy + r * 0.40f)
                path.lineTo(cx + r * 0.66f, cy + r * 0.40f)
                path.cubicTo(cx + r * 0.46f, cy + r * 0.16f, cx + r * 0.50f, cy - r * 0.66f, cx, cy - r * 0.74f)
                path.cubicTo(cx - r * 0.50f, cy - r * 0.66f, cx - r * 0.46f, cy + r * 0.16f, cx - r * 0.66f, cy + r * 0.40f)
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx, cy - r * 0.84f, strokeW * 0.45f, accentFillPaint)
                rect.set(cx - r * 0.22f, cy + r * 0.46f, cx + r * 0.22f, cy + r * 0.80f)
                canvas.drawArc(rect, 0f, 180f, false, accentStrokePaint)
            }
            "sparkle" -> {
                path.reset()
                path.moveTo(cx - r * 0.10f, cy - r * 0.94f)
                path.quadTo(cx - r * 0.10f, cy - r * 0.08f, cx + r * 0.78f, cy - r * 0.08f)
                path.quadTo(cx - r * 0.10f, cy - r * 0.08f, cx - r * 0.10f, cy + r * 0.80f)
                path.quadTo(cx - r * 0.10f, cy - r * 0.08f, cx - r * 0.96f, cy - r * 0.08f)
                path.quadTo(cx - r * 0.10f, cy - r * 0.08f, cx - r * 0.10f, cy - r * 0.94f)
                path.close()
                canvas.drawPath(path, fillPaint)
                // Secondary twinkle star top-right.
                val sx = cx + r * 0.64f
                val sy = cy - r * 0.60f
                val sr = r * 0.30f
                path.reset()
                path.moveTo(sx, sy - sr)
                path.quadTo(sx, sy, sx + sr, sy)
                path.quadTo(sx, sy, sx, sy + sr)
                path.quadTo(sx, sy, sx - sr, sy)
                path.quadTo(sx, sy, sx, sy - sr)
                path.close()
                canvas.drawPath(path, accentFillPaint)
                canvas.drawCircle(cx + r * 0.60f, cy + r * 0.58f, r * 0.12f, accentFillPaint)
            }
            "gear" -> {
                canvas.drawCircle(cx, cy, r * 0.38f, accentStrokePaint)
                for (i in 0 until 8) {
                    val ang = Math.toRadians(i * 45.0)
                    val x1 = (cx + cos(ang) * r * 0.60f).toFloat()
                    val y1 = (cy + sin(ang) * r * 0.60f).toFloat()
                    val x2 = (cx + cos(ang) * r * 0.90f).toFloat()
                    val y2 = (cy + sin(ang) * r * 0.90f).toFloat()
                    canvas.drawLine(x1, y1, x2, y2, strokePaint)
                }
            }
            "power" -> {
                rect.set(cx - r * 0.72f, cy - r * 0.68f, cx + r * 0.72f, cy + r * 0.76f)
                canvas.drawArc(rect, -52f, 284f, false, strokePaint)
                canvas.drawLine(cx, cy - r * 0.90f, cx, cy - r * 0.10f, accentStrokePaint)
            }
            "bolt" -> {
                path.reset()
                path.moveTo(cx + r * 0.14f, cy - r * 0.92f)
                path.lineTo(cx - r * 0.54f, cy + r * 0.06f)
                path.lineTo(cx + r * 0.04f, cy + r * 0.06f)
                path.lineTo(cx - r * 0.16f, cy + r * 0.92f)
                path.lineTo(cx + r * 0.56f, cy - r * 0.06f)
                path.lineTo(cx - r * 0.04f, cy - r * 0.06f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
            "palette" -> {
                // Sculpted overlapping glass theme cards + vibrant swatch dots.
                rect.set(cx - r * 0.78f, cy - r * 0.68f, cx + r * 0.40f, cy + r * 0.54f)
                canvas.drawRoundRect(rect, r * 0.24f, r * 0.24f, strokePaint)
                rect.set(cx - r * 0.26f, cy - r * 0.24f, cx + r * 0.82f, cy + r * 0.74f)
                canvas.drawRoundRect(rect, r * 0.24f, r * 0.24f, accentStrokePaint)
                canvas.drawCircle(cx + r * 0.12f, cy + r * 0.22f, r * 0.16f, fillPaint)
                canvas.drawCircle(cx + r * 0.48f, cy + r * 0.22f, r * 0.14f, accentFillPaint)
            }
            "shapes" -> {
                // Rounded TV card frame + crisp foreground circle badge.
                rect.set(cx - r * 0.80f, cy - r * 0.64f, cx + r * 0.44f, cy + r * 0.44f)
                canvas.drawRoundRect(rect, r * 0.22f, r * 0.22f, strokePaint)
                canvas.drawCircle(cx + r * 0.44f, cy + r * 0.34f, r * 0.42f, accentFillPaint)
            }
            "tag" -> {
                // Sleek floating name-pill tag badge.
                path.reset()
                path.moveTo(cx - r * 0.76f, cy - r * 0.50f)
                path.lineTo(cx - r * 0.06f, cy - r * 0.50f)
                path.lineTo(cx + r * 0.78f, cy + r * 0.32f)
                path.lineTo(cx + r * 0.24f, cy + r * 0.84f)
                path.lineTo(cx - r * 0.58f, cy + r * 0.02f)
                path.lineTo(cx - r * 0.76f, cy - r * 0.50f)
                path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx - r * 0.34f, cy - r * 0.14f, r * 0.16f, accentFillPaint)
            }
            "panel" -> {
                // Widescreen stage frame with highlighted right-side drawer bar.
                rect.set(cx - r * 0.86f, cy - r * 0.62f, cx + r * 0.86f, cy + r * 0.62f)
                canvas.drawRoundRect(rect, r * 0.20f, r * 0.20f, strokePaint)
                canvas.drawLine(cx + r * 0.22f, cy - r * 0.58f, cx + r * 0.22f, cy + r * 0.58f, strokePaint)
                rect.set(cx + r * 0.34f, cy - r * 0.44f, cx + r * 0.70f, cy + r * 0.44f)
                canvas.drawRoundRect(rect, r * 0.10f, r * 0.10f, accentFillPaint)
            }
            else -> drawExtraIcons(canvas, cx, cy, r, strokeW)
        }
    }

    // Draws secondary and panel category glyphs without per-frame object allocation.
    private fun drawExtraIcons(canvas: Canvas, cx: Float, cy: Float, r: Float, strokeW: Float) {
        when (iconType) {
            "user" -> {
                canvas.drawCircle(cx, cy - r * 0.34f, r * 0.35f, strokePaint)
                rect.set(cx - r * 0.68f, cy + r * 0.20f, cx + r * 0.68f, cy + r * 1.10f)
                canvas.drawArc(rect, 180f, 180f, false, accentStrokePaint)
            }
            "grid", "apps" -> {
                val gap = r * 0.14f
                val box = r * 0.46f
                val cr = r * 0.14f
                canvas.drawRoundRect(cx - box - gap, cy - box - gap, cx - gap, cy - gap, cr, cr, strokePaint)
                canvas.drawRoundRect(cx + gap, cy - box - gap, cx + box + gap, cy - gap, cr, cr, accentFillPaint)
                canvas.drawRoundRect(cx - box - gap, cy + gap, cx - gap, cy + box + gap, cr, cr, accentStrokePaint)
                canvas.drawRoundRect(cx + gap, cy + gap, cx + box + gap, cy + box + gap, cr, cr, strokePaint)
            }
            "heart" -> {
                path.reset()
                path.moveTo(cx, cy + r * 0.78f)
                path.cubicTo(cx - r * 1.08f, cy + r * 0.12f, cx - r * 0.84f, cy - r * 0.82f, cx, cy - r * 0.30f)
                path.cubicTo(cx + r * 0.84f, cy - r * 0.82f, cx + r * 1.08f, cy + r * 0.12f, cx, cy + r * 0.78f)
                canvas.drawPath(path, fillPaint)
            }
            "image" -> {
                rect.set(cx - r * 0.84f, cy - r * 0.64f, cx + r * 0.84f, cy + r * 0.64f)
                canvas.drawRoundRect(rect, r * 0.20f, r * 0.20f, strokePaint)
                canvas.drawCircle(cx - r * 0.34f, cy - r * 0.22f, r * 0.16f, accentFillPaint)
                path.reset()
                path.moveTo(cx - r * 0.62f, cy + r * 0.52f)
                path.lineTo(cx - r * 0.14f, cy + r * 0.04f)
                path.lineTo(cx + r * 0.18f, cy + r * 0.32f)
                path.lineTo(cx + r * 0.44f, cy + r * 0.08f)
                path.lineTo(cx + r * 0.68f, cy + r * 0.52f)
                canvas.drawPath(path, accentStrokePaint)
            }
            "moon" -> {
                path.reset()
                path.moveTo(cx + r * 0.24f, cy - r * 0.78f)
                path.cubicTo(cx - r * 0.70f, cy - r * 0.62f, cx - r * 0.70f, cy + r * 0.62f, cx + r * 0.24f, cy + r * 0.78f)
                path.cubicTo(cx - r * 0.20f, cy + r * 0.44f, cx - r * 0.20f, cy - r * 0.44f, cx + r * 0.24f, cy - r * 0.78f)
                canvas.drawPath(path, fillPaint)
                canvas.drawCircle(cx + r * 0.54f, cy - r * 0.34f, r * 0.14f, accentFillPaint)
            }
            "sun" -> {
                canvas.drawCircle(cx, cy, r * 0.42f, fillPaint)
                for (i in 0 until 8) {
                    val ang = Math.toRadians(i * 45.0)
                    canvas.drawLine(
                        (cx + cos(ang) * r * 0.64f).toFloat(),
                        (cy + sin(ang) * r * 0.64f).toFloat(),
                        (cx + cos(ang) * r * 0.90f).toFloat(),
                        (cy + sin(ang) * r * 0.90f).toFloat(),
                        accentStrokePaint
                    )
                }
            }
            "speaker" -> {
                path.reset()
                path.moveTo(cx - r * 0.74f, cy - r * 0.26f)
                path.lineTo(cx - r * 0.34f, cy - r * 0.26f)
                path.lineTo(cx + r * 0.08f, cy - r * 0.64f)
                path.lineTo(cx + r * 0.08f, cy + r * 0.64f)
                path.lineTo(cx - r * 0.34f, cy + r * 0.26f)
                path.lineTo(cx - r * 0.74f, cy + r * 0.26f)
                path.close()
                canvas.drawPath(path, fillPaint)
                rect.set(cx - r * 0.08f, cy - r * 0.40f, cx + r * 0.52f, cy + r * 0.40f)
                canvas.drawArc(rect, -50f, 100f, false, accentStrokePaint)
                rect.set(cx - r * 0.08f, cy - r * 0.70f, cx + r * 0.80f, cy + r * 0.70f)
                canvas.drawArc(rect, -50f, 100f, false, accentStrokePaint)
            }
            "clock" -> {
                canvas.drawCircle(cx, cy, r * 0.80f, strokePaint)
                canvas.drawLine(cx, cy, cx, cy - r * 0.44f, accentStrokePaint)
                canvas.drawLine(cx, cy, cx + r * 0.38f, cy + r * 0.16f, strokePaint)
                canvas.drawCircle(cx, cy, strokeW * 0.52f, accentFillPaint)
            }
            "eye" -> {
                path.reset()
                path.moveTo(cx - r * 0.90f, cy)
                path.quadTo(cx, cy - r * 0.74f, cx + r * 0.90f, cy)
                path.quadTo(cx, cy + r * 0.74f, cx - r * 0.90f, cy)
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.28f, accentFillPaint)
            }
            "tv" -> {
                rect.set(cx - r * 0.86f, cy - r * 0.62f, cx + r * 0.86f, cy + r * 0.42f)
                canvas.drawRoundRect(rect, r * 0.18f, r * 0.18f, strokePaint)
                canvas.drawLine(cx - r * 0.40f, cy + r * 0.76f, cx + r * 0.40f, cy + r * 0.76f, accentStrokePaint)
                canvas.drawLine(cx, cy + r * 0.42f, cx, cy + r * 0.76f, accentStrokePaint)
            }
            "bluetooth" -> {
                path.reset()
                path.moveTo(cx - r * 0.05f, cy - r * 0.84f)
                path.lineTo(cx - r * 0.05f, cy + r * 0.84f)
                path.lineTo(cx + r * 0.50f, cy + r * 0.36f)
                path.lineTo(cx - r * 0.50f, cy - r * 0.36f)
                path.moveTo(cx - r * 0.05f, cy - r * 0.84f)
                path.lineTo(cx + r * 0.50f, cy - r * 0.36f)
                path.lineTo(cx - r * 0.50f, cy + r * 0.36f)
                canvas.drawPath(path, strokePaint)
            }
            "storage" -> {
                rect.set(cx - r * 0.72f, cy - r * 0.64f, cx + r * 0.72f, cy + r * 0.64f)
                canvas.drawRoundRect(rect, r * 0.20f, r * 0.20f, strokePaint)
                canvas.drawLine(cx - r * 0.44f, cy - r * 0.08f, cx + r * 0.44f, cy - r * 0.08f, accentStrokePaint)
                canvas.drawCircle(cx + r * 0.34f, cy + r * 0.32f, strokeW * 0.55f, accentFillPaint)
            }
            "pin" -> {
                path.reset()
                path.moveTo(cx, cy + r * 0.88f)
                path.cubicTo(cx - r * 0.64f, cy + r * 0.24f, cx - r * 0.70f, cy - r * 0.76f, cx, cy - r * 0.76f)
                path.cubicTo(cx + r * 0.70f, cy - r * 0.76f, cx + r * 0.64f, cy + r * 0.24f, cx, cy + r * 0.88f)
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx, cy - r * 0.20f, r * 0.24f, accentFillPaint)
            }
            "refresh" -> {
                rect.set(cx - r * 0.70f, cy - r * 0.70f, cx + r * 0.70f, cy + r * 0.70f)
                canvas.drawArc(rect, -35f, 280f, false, strokePaint)
                path.reset()
                path.moveTo(cx + r * 0.36f, cy - r * 0.74f)
                path.lineTo(cx + r * 0.84f, cy - r * 0.54f)
                path.lineTo(cx + r * 0.50f, cy - r * 0.20f)
                canvas.drawPath(path, accentStrokePaint)
            }
            "back" -> {
                path.reset()
                path.moveTo(cx + r * 0.34f, cy - r * 0.60f)
                path.lineTo(cx - r * 0.34f, cy)
                path.lineTo(cx + r * 0.34f, cy + r * 0.60f)
                canvas.drawPath(path, strokePaint)
            }
            else -> {
                rect.set(cx - r * 0.70f, cy - r * 0.70f, cx + r * 0.70f, cy + r * 0.70f)
                canvas.drawRoundRect(rect, r * 0.34f, r * 0.34f, strokePaint)
            }
        }
    }
}
