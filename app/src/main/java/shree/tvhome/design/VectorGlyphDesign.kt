// Important instructions:
// - Render precision architectural CAD-grade duo-tone vector glyphs directly on Canvas with zero per-frame allocations.
// - Use sharp mitered joints, dual structural/hairline stroke hierarchy, and cached shaders across bounds and theme updates.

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
        strokeCap = Paint.Cap.SQUARE
        strokeJoin = Paint.Join.MITER
        color = tintColor
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = tintColor
    }
    private val accentStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.SQUARE
        strokeJoin = Paint.Join.MITER
    }
    private val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.SQUARE
        strokeJoin = Paint.Join.MITER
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

    // Updates glyph key and architectural duo-tone colors cleanly without recreating the view.
    fun setIcon(type: String, color: Int = tintColor, accent: Int = secondaryColor) {
        if (iconType == type && tintColor == color && secondaryColor == accent) return
        iconType = type
        tintColor = color
        secondaryColor = accent
        cachedPrimary = 0
        invalidate()
    }

    // Derives a crisp complementary architectural metallic/accent partner when only primary tint is provided.
    private fun resolveSecondaryColor(): Int {
        if (secondaryColor != 0) return secondaryColor
        val hsv = FloatArray(3)
        Color.colorToHSV(tintColor, hsv)
        if (hsv[1] < 0.15f) return Color.rgb(142, 198, 255)
        hsv[0] = (hsv[0] + 32f) % 360f
        hsv[1] = (hsv[1] * 0.84f).coerceIn(0.38f, 0.92f)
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
        hairlinePaint.color = Color.argb(145, Color.red(sec), Color.green(sec), Color.blue(sec))
    }

    // Draws precision architectural geometric glyphs proportionally inside view bounds.
    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        ensureShaders(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.38f
        val strokeW = maxOf(1.8f, minOf(w, h) * 0.066f)
        strokePaint.strokeWidth = strokeW
        accentStrokePaint.strokeWidth = strokeW * 0.92f
        hairlinePaint.strokeWidth = maxOf(1.1f, strokeW * 0.56f)

        when (iconType) {
            "mic" -> {
                // Studio architectural condenser capsule & chamfered acoustic cradle.
                rect.set(cx - r * 0.28f, cy - r * 0.86f, cx + r * 0.28f, cy + r * 0.10f)
                canvas.drawRoundRect(rect, r * 0.14f, r * 0.14f, strokePaint)
                canvas.drawLine(cx - r * 0.16f, cy - r * 0.44f, cx + r * 0.16f, cy - r * 0.44f, hairlinePaint)
                path.reset()
                path.moveTo(cx - r * 0.58f, cy - r * 0.28f)
                path.lineTo(cx - r * 0.58f, cy + r * 0.26f)
                path.lineTo(cx - r * 0.28f, cy + r * 0.52f)
                path.lineTo(cx + r * 0.28f, cy + r * 0.52f)
                path.lineTo(cx + r * 0.58f, cy + r * 0.26f)
                path.lineTo(cx + r * 0.58f, cy - r * 0.28f)
                canvas.drawPath(path, accentStrokePaint)
                canvas.drawLine(cx, cy + r * 0.52f, cx, cy + r * 0.86f, strokePaint)
                canvas.drawLine(cx - r * 0.40f, cy + r * 0.86f, cx + r * 0.40f, cy + r * 0.86f, accentStrokePaint)
            }
            "wifi" -> {
                // Calibrated phased-array signal arcs with architectural diamond emitter node.
                val ox = cx
                val oy = cy + r * 0.62f
                val nr = r * 0.13f
                path.reset()
                path.moveTo(ox, oy - nr)
                path.lineTo(ox + nr, oy)
                path.lineTo(ox, oy + nr)
                path.lineTo(ox - nr, oy)
                path.close()
                canvas.drawPath(path, accentFillPaint)
                for (i in 1..3) {
                    val rad = r * (0.40f * i)
                    rect.set(ox - rad, oy - rad, ox + rad, oy + rad)
                    canvas.drawArc(rect, 226f, 88f, false, if (i == 2) accentStrokePaint else strokePaint)
                }
            }
            "bell" -> {
                // Minimalist architectural faceted acoustic chime profile.
                path.reset()
                path.moveTo(cx - r * 0.68f, cy + r * 0.42f)
                path.lineTo(cx + r * 0.68f, cy + r * 0.42f)
                path.lineTo(cx + r * 0.46f, cy + r * 0.14f)
                path.lineTo(cx + r * 0.46f, cy - r * 0.44f)
                path.lineTo(cx + r * 0.20f, cy - r * 0.72f)
                path.lineTo(cx - r * 0.20f, cy - r * 0.72f)
                path.lineTo(cx - r * 0.46f, cy - r * 0.44f)
                path.lineTo(cx - r * 0.46f, cy + r * 0.14f)
                path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(cx, cy - r * 0.88f, cx, cy - r * 0.72f, accentStrokePaint)
                canvas.drawLine(cx - r * 0.20f, cy + r * 0.70f, cx + r * 0.20f, cy + r * 0.70f, accentStrokePaint)
            }
            "sparkle" -> {
                // Architectural precision 4-axis drafting diamond compass & concentric calibration reticle.
                canvas.drawCircle(cx, cy, r * 0.62f, hairlinePaint)
                path.reset()
                path.moveTo(cx, cy - r * 0.92f)
                path.lineTo(cx + r * 0.24f, cy - r * 0.24f)
                path.lineTo(cx + r * 0.92f, cy)
                path.lineTo(cx + r * 0.24f, cy + r * 0.24f)
                path.lineTo(cx, cy + r * 0.92f)
                path.lineTo(cx - r * 0.24f, cy + r * 0.24f)
                path.lineTo(cx - r * 0.92f, cy)
                path.lineTo(cx - r * 0.24f, cy - r * 0.24f)
                path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawCircle(cx, cy, r * 0.16f, accentFillPaint)
            }
            "gear" -> {
                // CNC-chamfered octagonal turbine bezel with concentric shaft aperture.
                path.reset()
                for (i in 0 until 8) {
                    val ang = Math.toRadians(i * 45.0 + 22.5)
                    val px = (cx + cos(ang) * r * 0.76f).toFloat()
                    val py = (cy + sin(ang) * r * 0.76f).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.34f, accentStrokePaint)
                for (i in 0 until 4) {
                    val ang = Math.toRadians(i * 90.0)
                    canvas.drawLine(
                        (cx + cos(ang) * r * 0.72f).toFloat(),
                        (cy + sin(ang) * r * 0.72f).toFloat(),
                        (cx + cos(ang) * r * 0.95f).toFloat(),
                        (cy + sin(ang) * r * 0.95f).toFloat(),
                        accentStrokePaint
                    )
                }
            }
            "power" -> {
                // Machined architectural power collar with sharp breaker pin.
                rect.set(cx - r * 0.70f, cy - r * 0.66f, cx + r * 0.70f, cy + r * 0.74f)
                canvas.drawArc(rect, -48f, 276f, false, strokePaint)
                canvas.drawLine(cx, cy - r * 0.90f, cx, cy - r * 0.08f, accentStrokePaint)
            }
            "bolt" -> {
                // Sharp faceted architectural chevron lightning prism.
                path.reset()
                path.moveTo(cx + r * 0.16f, cy - r * 0.90f)
                path.lineTo(cx - r * 0.56f, cy + r * 0.04f)
                path.lineTo(cx + r * 0.02f, cy + r * 0.04f)
                path.lineTo(cx - r * 0.16f, cy + r * 0.90f)
                path.lineTo(cx + r * 0.58f, cy - r * 0.04f)
                path.lineTo(cx - r * 0.02f, cy - r * 0.04f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
            "palette" -> {
                // Overlapping isometric architectural elevation glass slabs & swatch indices.
                rect.set(cx - r * 0.78f, cy - r * 0.68f, cx + r * 0.38f, cy + r * 0.48f)
                canvas.drawRoundRect(rect, r * 0.08f, r * 0.08f, strokePaint)
                rect.set(cx - r * 0.24f, cy - r * 0.20f, cx + r * 0.80f, cy + r * 0.74f)
                canvas.drawRoundRect(rect, r * 0.08f, r * 0.08f, accentStrokePaint)
                canvas.drawRect(cx + r * 0.02f, cy + r * 0.16f, cx + r * 0.28f, cy + r * 0.42f, fillPaint)
                canvas.drawRect(cx + r * 0.42f, cy + r * 0.16f, cx + r * 0.62f, cy + r * 0.42f, accentFillPaint)
            }
            "shapes" -> {
                // Architectural isometric chamfered 3D prism wireframe & highlighted facet.
                path.reset()
                path.moveTo(cx, cy - r * 0.86f)
                path.lineTo(cx + r * 0.78f, cy - r * 0.42f)
                path.lineTo(cx + r * 0.78f, cy + r * 0.42f)
                path.lineTo(cx, cy + r * 0.86f)
                path.lineTo(cx - r * 0.78f, cy + r * 0.42f)
                path.lineTo(cx - r * 0.78f, cy - r * 0.42f)
                path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(cx, cy - r * 0.86f, cx, cy, hairlinePaint)
                canvas.drawLine(cx, cy, cx + r * 0.78f, cy - r * 0.42f, accentStrokePaint)
                canvas.drawLine(cx, cy, cx - r * 0.78f, cy - r * 0.42f, hairlinePaint)
                canvas.drawLine(cx, cy, cx, cy + r * 0.86f, accentStrokePaint)
            }
            "tag" -> {
                // Architectural chamfered nameplate spec plate.
                path.reset()
                path.moveTo(cx - r * 0.78f, cy - r * 0.54f)
                path.lineTo(cx - r * 0.04f, cy - r * 0.54f)
                path.lineTo(cx + r * 0.80f, cy + r * 0.30f)
                path.lineTo(cx + r * 0.26f, cy + r * 0.84f)
                path.lineTo(cx - r * 0.58f, cy)
                path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawRect(cx - r * 0.48f, cy - r * 0.28f, cx - r * 0.24f, cy - r * 0.04f, accentFillPaint)
            }
            "panel" -> {
                // Architectural widescreen elevation stage with right drawer louver rail.
                rect.set(cx - r * 0.86f, cy - r * 0.62f, cx + r * 0.86f, cy + r * 0.62f)
                canvas.drawRoundRect(rect, r * 0.08f, r * 0.08f, strokePaint)
                canvas.drawLine(cx + r * 0.20f, cy - r * 0.62f, cx + r * 0.20f, cy + r * 0.62f, strokePaint)
                canvas.drawRect(cx + r * 0.34f, cy - r * 0.44f, cx + r * 0.70f, cy + r * 0.44f, accentFillPaint)
            }
            else -> drawExtraIcons(canvas, cx, cy, r, strokeW)
        }
    }

    // Draws secondary architectural panel and modal glyphs with zero per-frame allocation.
    private fun drawExtraIcons(canvas: Canvas, cx: Float, cy: Float, r: Float, strokeW: Float) {
        when (iconType) {
            "user" -> {
                // Minimalist architectural bust & polygonal shoulder plinth.
                canvas.drawCircle(cx, cy - r * 0.34f, r * 0.32f, strokePaint)
                path.reset()
                path.moveTo(cx - r * 0.68f, cy + r * 0.82f)
                path.lineTo(cx - r * 0.52f, cy + r * 0.26f)
                path.lineTo(cx + r * 0.52f, cy + r * 0.26f)
                path.lineTo(cx + r * 0.68f, cy + r * 0.82f)
                canvas.drawPath(path, accentStrokePaint)
            }
            "grid", "apps" -> {
                // Precision 2x2 architectural modular facade blocks.
                val gap = r * 0.14f
                val box = r * 0.46f
                val cr = r * 0.06f
                canvas.drawRoundRect(cx - box - gap, cy - box - gap, cx - gap, cy - gap, cr, cr, strokePaint)
                canvas.drawRoundRect(cx + gap, cy - box - gap, cx + box + gap, cy - gap, cr, cr, accentFillPaint)
                canvas.drawRoundRect(cx - box - gap, cy + gap, cx - gap, cy + box + gap, cr, cr, accentStrokePaint)
                canvas.drawRoundRect(cx + gap, cy + gap, cx + box + gap, cy + box + gap, cr, cr, strokePaint)
            }
            "heart" -> {
                // Faceted geometric diamond-heart architectural crest.
                path.reset()
                path.moveTo(cx, cy + r * 0.80f)
                path.lineTo(cx - r * 0.86f, cy - r * 0.08f)
                path.lineTo(cx - r * 0.56f, cy - r * 0.64f)
                path.lineTo(cx - r * 0.18f, cy - r * 0.64f)
                path.lineTo(cx, cy - r * 0.34f)
                path.lineTo(cx + r * 0.18f, cy - r * 0.64f)
                path.lineTo(cx + r * 0.56f, cy - r * 0.64f)
                path.lineTo(cx + r * 0.86f, cy - r * 0.08f)
                path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(cx - r * 0.38f, cy - r * 0.12f, cx, cy + r * 0.38f, hairlinePaint)
            }
            "image" -> {
                // Architectural wide viewport frame with geometric elevation horizon.
                rect.set(cx - r * 0.84f, cy - r * 0.62f, cx + r * 0.84f, cy + r * 0.62f)
                canvas.drawRoundRect(rect, r * 0.08f, r * 0.08f, strokePaint)
                canvas.drawRect(cx - r * 0.52f, cy - r * 0.38f, cx - r * 0.28f, cy - r * 0.14f, accentFillPaint)
                path.reset()
                path.moveTo(cx - r * 0.66f, cy + r * 0.50f)
                path.lineTo(cx - r * 0.16f, cy + r * 0.02f)
                path.lineTo(cx + r * 0.16f, cy + r * 0.30f)
                path.lineTo(cx + r * 0.44f, cy + r * 0.06f)
                path.lineTo(cx + r * 0.72f, cy + r * 0.50f)
                canvas.drawPath(path, accentStrokePaint)
            }
            "moon" -> {
                // Sleek astronomical crescent bevel + meridian axis line.
                path.reset()
                path.moveTo(cx + r * 0.28f, cy - r * 0.76f)
                path.cubicTo(cx - r * 0.68f, cy - r * 0.62f, cx - r * 0.68f, cy + r * 0.62f, cx + r * 0.28f, cy + r * 0.76f)
                path.cubicTo(cx - r * 0.16f, cy + r * 0.44f, cx - r * 0.16f, cy - r * 0.44f, cx + r * 0.28f, cy - r * 0.76f)
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(cx + r * 0.48f, cy - r * 0.46f, cx + r * 0.48f, cy + r * 0.46f, hairlinePaint)
            }
            "sun" -> {
                // Precision solar azimuth ring with calibrated compass tick notches.
                canvas.drawCircle(cx, cy, r * 0.40f, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.14f, accentFillPaint)
                for (i in 0 until 8) {
                    val ang = Math.toRadians(i * 45.0)
                    canvas.drawLine(
                        (cx + cos(ang) * r * 0.66f).toFloat(),
                        (cy + sin(ang) * r * 0.66f).toFloat(),
                        (cx + cos(ang) * r * 0.90f).toFloat(),
                        (cy + sin(ang) * r * 0.90f).toFloat(),
                        if (i % 2 == 0) accentStrokePaint else hairlinePaint
                    )
                }
            }
            "speaker" -> {
                // Architectural acoustic horn profile with calibrated concentric wavefronts.
                path.reset()
                path.moveTo(cx - r * 0.74f, cy - r * 0.24f)
                path.lineTo(cx - r * 0.34f, cy - r * 0.24f)
                path.lineTo(cx + r * 0.08f, cy - r * 0.62f)
                path.lineTo(cx + r * 0.08f, cy + r * 0.62f)
                path.lineTo(cx - r * 0.34f, cy + r * 0.24f)
                path.lineTo(cx - r * 0.74f, cy + r * 0.24f)
                path.close()
                canvas.drawPath(path, strokePaint)
                rect.set(cx - r * 0.04f, cy - r * 0.38f, cx + r * 0.52f, cy + r * 0.38f)
                canvas.drawArc(rect, -46f, 92f, false, accentStrokePaint)
                rect.set(cx - r * 0.04f, cy - r * 0.68f, cx + r * 0.80f, cy + r * 0.68f)
                canvas.drawArc(rect, -46f, 92f, false, hairlinePaint)
            }
            "clock" -> {
                // Swiss architectural horology dial with 4 cardinal index batons.
                canvas.drawCircle(cx, cy, r * 0.78f, strokePaint)
                canvas.drawLine(cx, cy - r * 0.74f, cx, cy - r * 0.58f, hairlinePaint)
                canvas.drawLine(cx, cy + r * 0.58f, cx, cy + r * 0.74f, hairlinePaint)
                canvas.drawLine(cx - r * 0.74f, cy, cx - r * 0.58f, cy, hairlinePaint)
                canvas.drawLine(cx + r * 0.58f, cy, cx + r * 0.74f, cy, hairlinePaint)
                canvas.drawLine(cx, cy, cx, cy - r * 0.44f, accentStrokePaint)
                canvas.drawLine(cx, cy, cx + r * 0.36f, cy + r * 0.16f, strokePaint)
                canvas.drawCircle(cx, cy, strokeW * 0.48f, accentFillPaint)
            }
            "eye" -> {
                // Precision chamfered optical lens aperture & iris reticle.
                path.reset()
                path.moveTo(cx - r * 0.90f, cy)
                path.lineTo(cx - r * 0.38f, cy - r * 0.50f)
                path.lineTo(cx + r * 0.38f, cy - r * 0.50f)
                path.lineTo(cx + r * 0.90f, cy)
                path.lineTo(cx + r * 0.38f, cy + r * 0.50f)
                path.lineTo(cx - r * 0.38f, cy + r * 0.50f)
                path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.28f, accentStrokePaint)
                canvas.drawCircle(cx, cy, r * 0.10f, accentFillPaint)
            }
            "tv" -> {
                // Cantilevered architectural widescreen display & plinth.
                rect.set(cx - r * 0.86f, cy - r * 0.62f, cx + r * 0.86f, cy + r * 0.40f)
                canvas.drawRoundRect(rect, r * 0.08f, r * 0.08f, strokePaint)
                canvas.drawLine(cx - r * 0.46f, cy + r * 0.74f, cx + r * 0.46f, cy + r * 0.74f, accentStrokePaint)
                canvas.drawLine(cx, cy + r * 0.40f, cx, cy + r * 0.74f, accentStrokePaint)
            }
            "bluetooth" -> {
                // Sharp geometric Nordic runic architectural vector.
                path.reset()
                path.moveTo(cx - r * 0.04f, cy - r * 0.84f)
                path.lineTo(cx - r * 0.04f, cy + r * 0.84f)
                path.lineTo(cx + r * 0.50f, cy + r * 0.36f)
                path.lineTo(cx - r * 0.50f, cy - r * 0.36f)
                path.moveTo(cx - r * 0.04f, cy - r * 0.84f)
                path.lineTo(cx + r * 0.50f, cy - r * 0.36f)
                path.lineTo(cx - r * 0.50f, cy + r * 0.36f)
                canvas.drawPath(path, strokePaint)
            }
            "storage" -> {
                // Dual modular architectural chassis blades with slot indicators.
                rect.set(cx - r * 0.76f, cy - r * 0.64f, cx + r * 0.76f, cy - r * 0.10f)
                canvas.drawRoundRect(rect, r * 0.06f, r * 0.06f, strokePaint)
                rect.set(cx - r * 0.76f, cy + r * 0.10f, cx + r * 0.76f, cy + r * 0.64f)
                canvas.drawRoundRect(rect, r * 0.06f, r * 0.06f, accentStrokePaint)
                canvas.drawLine(cx - r * 0.46f, cy - r * 0.37f, cx - r * 0.10f, cy - r * 0.37f, accentStrokePaint)
                canvas.drawLine(cx - r * 0.46f, cy + r * 0.37f, cx - r * 0.10f, cy + r * 0.37f, strokePaint)
                canvas.drawRect(cx + r * 0.32f, cy + r * 0.30f, cx + r * 0.48f, cy + r * 0.44f, accentFillPaint)
            }
            "pin" -> {
                // Precision faceted architectural surveyor beacon & axis center.
                path.reset()
                path.moveTo(cx, cy + r * 0.86f)
                path.lineTo(cx - r * 0.56f, cy - r * 0.08f)
                path.lineTo(cx - r * 0.34f, cy - r * 0.72f)
                path.lineTo(cx + r * 0.34f, cy - r * 0.72f)
                path.lineTo(cx + r * 0.56f, cy - r * 0.08f)
                path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx, cy - r * 0.22f, r * 0.20f, accentStrokePaint)
            }
            "refresh" -> {
                // Calibrated orbital ring segment + geometric arrow chevron.
                rect.set(cx - r * 0.70f, cy - r * 0.70f, cx + r * 0.70f, cy + r * 0.70f)
                canvas.drawArc(rect, -32f, 276f, false, strokePaint)
                path.reset()
                path.moveTo(cx + r * 0.36f, cy - r * 0.74f)
                path.lineTo(cx + r * 0.82f, cy - r * 0.52f)
                path.lineTo(cx + r * 0.48f, cy - r * 0.18f)
                canvas.drawPath(path, accentStrokePaint)
            }
            "back" -> {
                // Crisp mitered architectural chevron.
                path.reset()
                path.moveTo(cx + r * 0.32f, cy - r * 0.62f)
                path.lineTo(cx - r * 0.34f, cy)
                path.lineTo(cx + r * 0.32f, cy + r * 0.62f)
                canvas.drawPath(path, strokePaint)
            }
            "play" -> {
                // Architectural chamfered launch triangle inside subtle keystone bezel.
                path.reset()
                path.moveTo(cx - r * 0.44f, cy - r * 0.66f)
                path.lineTo(cx + r * 0.70f, cy)
                path.lineTo(cx - r * 0.44f, cy + r * 0.66f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
            "info" -> {
                // Precision architectural octagon frame + vertical datum pillar.
                canvas.drawCircle(cx, cy, r * 0.76f, strokePaint)
                canvas.drawLine(cx, cy - r * 0.12f, cx, cy + r * 0.42f, accentStrokePaint)
                canvas.drawRect(cx - strokeW * 0.45f, cy - r * 0.46f, cx + strokeW * 0.45f, cy - r * 0.28f, accentFillPaint)
            }
            "path" -> {
                // Precision architectural stepped routing vector with chamfered terminal nodes.
                path.reset()
                path.moveTo(cx - r * 0.68f, cy + r * 0.56f)
                path.lineTo(cx - r * 0.14f, cy + r * 0.56f)
                path.lineTo(cx + r * 0.14f, cy - r * 0.56f)
                path.lineTo(cx + r * 0.68f, cy - r * 0.56f)
                canvas.drawPath(path, strokePaint)
                canvas.drawRect(cx - r * 0.76f, cy + r * 0.44f, cx - r * 0.56f, cy + r * 0.68f, accentFillPaint)
                canvas.drawRect(cx + r * 0.56f, cy - r * 0.68f, cx + r * 0.76f, cy - r * 0.44f, accentFillPaint)
                canvas.drawLine(cx - r * 0.58f, cy - r * 0.56f, cx - r * 0.14f, cy - r * 0.56f, hairlinePaint)
            }
            else -> {
                rect.set(cx - r * 0.68f, cy - r * 0.68f, cx + r * 0.68f, cy + r * 0.68f)
                canvas.drawRoundRect(rect, r * 0.10f, r * 0.10f, strokePaint)
            }
        }
    }
}
