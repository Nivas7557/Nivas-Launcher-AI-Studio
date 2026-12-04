// Important instructions:
// - Derive all scaling, dynamic spacing, and paddings from display metrics so no TV screen uses fixed constants.
// - Keep shared interpolators, app discovery, and color blending in one central place.

package shree.tvhome.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import kotlin.math.roundToInt

object LayoutMetrics {
    val FLUID_SPRING = OvershootInterpolator(1.45f)
    val SILKY_EASE = DecelerateInterpolator(1.8f)

    // Proportional screen-height typographic scale tuned for crystal-clear 10-15 ft Android TV readability.
    enum class TypeRole(val heightRatio: Float, val minDp: Float, val maxDp: Float) {
        MICRO(0.0225f, 10.6f, 15.5f),
        CAPTION(0.0250f, 11.8f, 17.5f),
        BODY(0.0278f, 13.0f, 19.5f),
        SUBTITLE(0.0300f, 14.0f, 21.0f),
        TITLE(0.0335f, 15.4f, 23.5f),
        HEADING(0.0375f, 17.0f, 26.5f),
        WEATHER_TEMP(0.0445f, 20.5f, 34.0f),
        WEATHER_ICON(0.0470f, 21.5f, 36.0f),
        CLOCK_TIME(0.0585f, 25.5f, 46.0f),
        AVATAR_INITIAL(0.0550f, 24.0f, 44.0f)
    }

    // Queries launchable activities for a category while excluding the launcher package itself.
    fun addApps(
        pm: PackageManager,
        category: String,
        out: MutableMap<String, ResolveInfo>,
        selfPackageName: String = ""
    ) {
        val query = Intent(Intent.ACTION_MAIN).apply { addCategory(category) }
        val list = try { pm.queryIntentActivities(query, 0) } catch (_: Exception) { emptyList() }
        for (app in list) {
            val pkg = app.activityInfo?.packageName ?: continue
            if (app.activityInfo?.name == null) continue
            if (selfPackageName.isNotEmpty() && pkg == selfPackageName) continue
            if (!out.containsKey(pkg)) out[pkg] = app
        }
    }

    // Computes an adaptive scale factor from display width in dp across 720p, 1080p, and 4K screens.
    fun calculateAdaptiveScale(context: Context): Float {
        val dm = context.resources.displayMetrics
        val maxSidePx = maxOf(dm.widthPixels, dm.heightPixels)
        val widthDp = maxSidePx / dm.density.coerceAtLeast(0.5f)
        return (widthDp / 960f).coerceIn(0.82f, 1.18f)
    }

    private const val TAG_TEXT_ROLE = 0x53485210
    private const val TAG_TEXT_MULT = 0x53485211

    @Volatile
    var userTextScale: Float = 1.0f
        private set

    fun updateUserTextScale(pct: Int) {
        userTextScale = (pct.coerceIn(Themes.TEXT_SCALE_RANGE) / 100f)
    }

    // Computes dynamic pixel font size proportionally from screen height and active user text scaling.
    fun fontPx(context: Context, role: TypeRole, scaleMultiplier: Float = 1f): Float {
        val dm = context.resources.displayMetrics
        val screenH = minOf(dm.widthPixels, dm.heightPixels).coerceAtLeast(360)
        val combinedScale = (scaleMultiplier * userTextScale).coerceIn(0.55f, 1.55f)
        val rawPx = screenH * role.heightRatio * combinedScale
        val minPx = dpF(context, role.minDp * combinedScale)
        val maxPx = dpF(context, role.maxDp * combinedScale)
        return rawPx.coerceIn(minPx, maxPx)
    }

    // Applies proportional screen-height-derived font sizing to any TextView or EditText cleanly and tracks role metadata for live rescaling.
    fun applyDynamicTextSize(tv: TextView, role: TypeRole, scaleMultiplier: Float = 1f) {
        tv.setTag(TAG_TEXT_ROLE, role)
        tv.setTag(TAG_TEXT_MULT, scaleMultiplier)
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, fontPx(tv.context, role, scaleMultiplier))
    }

    // Walks a view tree and updates every dynamic TextView cleanly when global userTextScale changes.
    fun refreshAllDynamicTextSizes(root: View?) {
        if (root == null) return
        if (root is TextView) {
            val role = root.getTag(TAG_TEXT_ROLE) as? TypeRole
            if (role != null) {
                val mult = (root.getTag(TAG_TEXT_MULT) as? Float) ?: 1f
                val targetPx = fontPx(root.context, role, mult)
                if (kotlin.math.abs(root.textSize - targetPx) > 0.25f) {
                    root.setTextSize(TypedValue.COMPLEX_UNIT_PX, targetPx)
                }
            }
        }
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                refreshAllDynamicTextSizes(root.getChildAt(i))
            }
        }
    }

    // Computes dynamic vertical reserve required for an app nameplate pill + gap below a tile banner.
    fun nameplateReservePx(context: Context): Int {
        return (fontPx(context, TypeRole.CAPTION) * 1.45f + dpF(context, 12f)).roundToInt()
    }

    // Computes a screen-proportional spacing value (horizontal or vertical) bounded dynamically.
    fun dynamicSpace(context: Context, ratio: Float, minDp: Int, maxDp: Int, horizontal: Boolean = true): Int {
        val dm = context.resources.displayMetrics
        val basePx = if (horizontal) dm.widthPixels else dm.heightPixels
        val scaled = (basePx * ratio).roundToInt()
        return scaled.coerceIn(dp(context, minDp), dp(context, maxDp))
    }

    // Computes responsive horizontal screen margin/padding from display width.
    fun screenHorizontalPadding(context: Context): Int =
        dynamicSpace(context, ratio = 0.028f, minDp = 16, maxDp = 48, horizontal = true)

    // Computes responsive vertical screen margin/padding from display height.
    fun screenVerticalPadding(context: Context): Int =
        dynamicSpace(context, ratio = 0.032f, minDp = 14, maxDp = 36, horizontal = false)

    // Converts a base dp unit into density- and screen-scaled pixels.
    fun dp(context: Context, value: Int): Int {
        return (value * context.resources.displayMetrics.density * calculateAdaptiveScale(context)).roundToInt()
    }

    // Converts a base dp unit into density- and screen-scaled floating-point pixels.
    fun dpF(context: Context, value: Float): Float {
        return value * context.resources.displayMetrics.density * calculateAdaptiveScale(context)
    }

    // Creates a rounded glass GradientDrawable with optional border stroke.
    fun createGlassDrawable(
        ctx: Context,
        bgColor: Int,
        strokeColor: Int,
        radiusDp: Float,
        strokeDp: Float = 1f
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(bgColor)
            cornerRadius = dpF(ctx, radiusDp)
            setStroke(dpF(ctx, strokeDp).roundToInt(), strokeColor)
        }
    }

    // Applies focus animation using the active motion style from AppSettings.
    fun applyFocusSpring(view: View, focused: Boolean, scale: Float = 1.06f, elevationDp: Float = 8f) {
        val style = AppSettings(view.context).motionStyle
        AnimationController.animateFocus(view, focused, style, scale, elevationDp)
    }

    // Returns a copy of color with alpha clamped to 0..255.
    fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(
            alpha.coerceIn(0, 255),
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        )
    }

    // Blends baseColor toward accentColor by ratio and applies the target alpha.
    fun blendWithAccent(baseColor: Int, accentColor: Int, ratio: Float, alpha: Int): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (Color.red(baseColor) + (Color.red(accentColor) - Color.red(baseColor)) * t).toInt()
        val g = (Color.green(baseColor) + (Color.green(accentColor) - Color.green(baseColor)) * t).toInt()
        val b = (Color.blue(baseColor) + (Color.blue(accentColor) - Color.blue(baseColor)) * t).toInt()
        return Color.argb(alpha.coerceIn(0, 255), r, g, b)
    }
}
