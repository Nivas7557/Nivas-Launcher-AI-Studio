// Important instructions:
// - Render crisp 360-degree contrast stroke + soft outer halo around every glyph ("letter చుట్టూ contrast") with zero per-frame state mutations.
// - Preserve normal TextView layout, padding, gravity, and ellipsizing metrics cleanly at any screen-scaled font size.

package shree.tvhome.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.Gravity
import android.widget.TextView
import shree.tvhome.core.LayoutMetrics

class ContrastTextView(ctx: Context) : TextView(ctx) {

    private var haloColor: Int = Color.argb(232, 4, 8, 22)
    private var haloStrength: Float = 1.0f

    // Sets the 360-degree contour halo color and thickness multiplier; invalidates only on change.
    fun setContrastHalo(color: Int, strength: Float = 1.0f) {
        val clamped = strength.coerceIn(0.65f, 1.6f)
        if (haloColor == color && haloStrength == clamped) return
        haloColor = color
        haloStrength = clamped
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val tl = layout
        if (tl != null && !text.isNullOrEmpty() && Color.alpha(haloColor) > 0) {
            val p = paint
            val origStyle = p.style
            val origColor = p.color
            val origStrokeW = p.strokeWidth
            val origJoin = p.strokeJoin
            val origCap = p.strokeCap
            val origShader = p.shader

            val availW = (width - compoundPaddingLeft - compoundPaddingRight).coerceAtLeast(1)
            val availH = (height - compoundPaddingTop - compoundPaddingBottom).coerceAtLeast(1)
            val vGrav = gravity and Gravity.VERTICAL_GRAVITY_MASK
            val extraY = when (vGrav) {
                Gravity.CENTER_VERTICAL -> ((availH - tl.height) / 2f).coerceAtLeast(0f)
                Gravity.BOTTOM -> (availH - tl.height).toFloat().coerceAtLeast(0f)
                else -> 0f
            }
            val dx = if (tl.width > availW && tl.lineCount == 1) {
                val lineLeft = tl.getLineLeft(0)
                val lineW = tl.getLineWidth(0)
                val absHGrav = Gravity.getAbsoluteGravity(gravity, layoutDirection) and Gravity.HORIZONTAL_GRAVITY_MASK
                val gravOffset = when (absHGrav) {
                    Gravity.CENTER_HORIZONTAL -> (availW - lineW) / 2f
                    Gravity.RIGHT -> availW - lineW
                    else -> 0f
                }
                compoundPaddingLeft + gravOffset - lineLeft
            } else {
                compoundPaddingLeft.toFloat()
            }
            val dy = extendedPaddingTop + extraY

            p.shader = null
            p.style = Paint.Style.STROKE
            p.strokeJoin = Paint.Join.ROUND
            p.strokeCap = Paint.Cap.ROUND
            val baseStroke = maxOf(LayoutMetrics.dpF(context, 1.85f), textSize * 0.125f) * haloStrength

            canvas.save()
            canvas.translate(dx, dy)

            // Outer soft feathered 360-degree contrast ring.
            p.strokeWidth = baseStroke * 1.48f
            p.color = LayoutMetrics.withAlpha(haloColor, ((Color.alpha(haloColor) * 0.48f).toInt()).coerceIn(60, 145))
            tl.draw(canvas)

            // Inner crisp rim hugging every letter contour on all sides.
            p.strokeWidth = baseStroke * 0.78f
            p.color = LayoutMetrics.withAlpha(haloColor, ((Color.alpha(haloColor) * 0.92f).toInt()).coerceIn(160, 245))
            tl.draw(canvas)

            canvas.restore()

            p.style = origStyle
            p.color = origColor
            p.strokeWidth = origStrokeW
            p.strokeJoin = origJoin
            p.strokeCap = origCap
            p.shader = origShader
        }
        super.onDraw(canvas)
    }
}
