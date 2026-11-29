// Important instructions:
// - Assemble 16:9 TV Banner 3D embedded tiles above a separated centered App Name Pill.
// - Load genuine Android TV banners when declared; auto-generate & LruCache zoom-to-fit 16:9 banners from app icons otherwise.
package shree.tvhome.design

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.LruCache
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

object AppTileDesign {
    interface TileActions {
        fun onToggleFavorite(pkg: String, label: String)
        fun onMoveFavorite(pkg: String, delta: Int)
        fun onHideApp(pkg: String, label: String)
    }

    private val labelCache = ConcurrentHashMap<String, String>()
    private val dominantColorCache = ConcurrentHashMap<String, Int>()
    private val autoBannerCache = object : LruCache<String, BitmapDrawable>(6 * 1024) {
        override fun sizeOf(key: String, value: BitmapDrawable): Int {
            val bmp = value.bitmap ?: return 1
            return (bmp.byteCount / 1024).coerceAtLeast(1)
        }
    }

    // Releases auto-generated 16:9 banner bitmaps on background memory pressure while keeping tiny label/color maps.
    fun trimBannerCache() {
        autoBannerCache.evictAll()
    }

    // Releases cached labels, dominant icon colors, and auto-generated 16:9 banner drawables cleanly.
    fun clearAssetCache() {
        labelCache.clear()
        dominantColorCache.clear()
        autoBannerCache.evictAll()
    }

    // Returns cached app display label without repeated PackageManager IPC calls.
    fun getCachedLabel(pm: PackageManager, info: ResolveInfo): String {
        val pkg = info.activityInfo.packageName
        return labelCache.getOrPut(pkg) {
            info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
        }
    }

    // Resolves native Android TV Banner first; generates & caches a 16:9 zoom-to-fit banner from icon when missing.
    private fun resolveOrGenerateBanner(
        ctx: Context,
        pm: PackageManager,
        info: ResolveInfo,
        pkg: String,
        dominantCol: Int,
        iconDrawable: Drawable?
    ): Pair<Drawable?, Boolean> {
        val nativeBanner = try {
            info.activityInfo.loadBanner(pm)
                ?: pm.getActivityBanner(android.content.ComponentName(pkg, info.activityInfo.name))
        } catch (_: Exception) {
            null
        } ?: try {
            pm.getApplicationBanner(pkg)
        } catch (_: Exception) {
            null
        }

        if (nativeBanner != null) return nativeBanner to true

        autoBannerCache.get(pkg)?.let { cached ->
            val bmp = cached.bitmap
            if (bmp != null && !bmp.isRecycled) return cached to false
        }

        val generated = generateAutoTvBanner(ctx, pkg, iconDrawable, dominantCol)
        if (generated != null) {
            autoBannerCache.put(pkg, generated)
            return generated to false
        }
        return iconDrawable to false
    }

    // Builds a studio-quality 16:9 TV banner (320x180) trimming transparent margins and zooming the icon to fit cleanly.
    private fun generateAutoTvBanner(
        ctx: Context,
        pkg: String,
        iconDrawable: Drawable?,
        dominantCol: Int
    ): BitmapDrawable? {
        if (iconDrawable == null) return null
        val sampleSz = 96
        var srcBmp: Bitmap? = null
        return try {
            srcBmp = Bitmap.createBitmap(sampleSz, sampleSz, Bitmap.Config.ARGB_8888)
            val srcCanvas = Canvas(srcBmp)
            iconDrawable.setBounds(0, 0, sampleSz, sampleSz)
            iconDrawable.draw(srcCanvas)

            // Detect non-transparent bounding box & secondary palette harmony from source pixels.
            var minX = sampleSz
            var minY = sampleSz
            var maxX = -1
            var maxY = -1
            var secColor = dominantCol
            var secScore = -1f
            val hsvDom = FloatArray(3)
            val hsvPx = FloatArray(3)
            Color.colorToHSV(dominantCol, hsvDom)

            for (y in 0 until sampleSz) {
                for (x in 0 until sampleSz) {
                    val px = srcBmp.getPixel(x, y)
                    val a = Color.alpha(px)
                    if (a > 24) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                        if (a > 170) {
                            Color.colorToHSV(px, hsvPx)
                            val hueDiff = kotlin.math.abs(hsvPx[0] - hsvDom[0]).let { minOf(it, 360f - it) }
                            val score = (hueDiff / 180f) + hsvPx[1] * 0.9f + hsvPx[2] * 0.4f
                            if (hsvPx[2] > 0.20f && score > secScore) {
                                secScore = score
                                secColor = px
                            }
                        }
                    }
                }
            }

            if (maxX <= minX || maxY <= minY) {
                minX = 0; minY = 0; maxX = sampleSz - 1; maxY = sampleSz - 1
            }

            val bw = 320
            val bh = 180
            val bannerBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bannerBmp)

            // Lush 16:9 dynamic dominant-color gradient fill (diagonal gradient + volumetric center aura + top sheen).
            val hsvDom2 = FloatArray(3)
            Color.colorToHSV(dominantCol, hsvDom2)

            val hsvDeep = floatArrayOf(
                hsvDom2[0],
                (hsvDom2[1] * 0.92f).coerceIn(0.32f, 0.96f),
                (hsvDom2[2] * 0.26f).coerceIn(0.10f, 0.24f)
            )
            val deepCol = Color.HSVToColor(hsvDeep)

            val hsvRich = floatArrayOf(
                hsvDom2[0],
                (hsvDom2[1] * 0.96f).coerceIn(0.38f, 0.98f),
                (hsvDom2[2] * 0.56f).coerceIn(0.24f, 0.50f)
            )
            val richCol = Color.HSVToColor(hsvRich)

            val hsvSec = FloatArray(3)
            Color.colorToHSV(secColor, hsvSec)
            hsvSec[1] = (hsvSec[1] * 0.90f).coerceIn(0.30f, 0.95f)
            hsvSec[2] = (hsvSec[2] * 0.44f).coerceIn(0.18f, 0.42f)
            val secMidCol = Color.HSVToColor(hsvSec)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            paint.shader = LinearGradient(
                0f, 0f, bw.toFloat(), bh.toFloat(),
                intArrayOf(deepCol, richCol, secMidCol),
                floatArrayOf(0f, 0.54f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), paint)

            // Volumetric center spotlight in dominant icon color.
            paint.shader = RadialGradient(
                bw * 0.5f, bh * 0.48f, bw * 0.48f,
                intArrayOf(LayoutMetrics.withAlpha(dominantCol, 175), LayoutMetrics.withAlpha(secColor, 65), Color.TRANSPARENT),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), paint)

            // Subtle upper-left glossy light wash so the 16:9 gradient feels dimensional.
            paint.shader = LinearGradient(
                0f, 0f, 0f, bh * 0.55f,
                intArrayOf(Color.argb(46, 255, 255, 255), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, bw.toFloat(), bh * 0.55f, paint)

            // Centered crisp emblem sizing (keeps icons balanced and sharp inside 16:9 banner without over-stretching).
            val cropW = (maxX - minX + 1).toFloat()
            val cropH = (maxY - minY + 1).toFloat()
            val trimRect = Rect(minX, minY, maxX + 1, maxY + 1)

            val targetMaxW = bw * 0.48f
            val targetMaxH = bh * 0.62f
            val scale = min(targetMaxW / cropW, targetMaxH / cropH)
            val drawW = cropW * scale
            val drawH = cropH * scale
            val left = (bw - drawW) * 0.5f
            val top = (bh - drawH) * 0.5f
            val iconRect = RectF(left, top, left + drawW, top + drawH)

            paint.shader = null
            // Soft drop shadow beneath centered emblem for floating 3D depth.
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    bw * 0.5f, top + drawH * 0.88f, maxOf(drawW, drawH) * 0.65f,
                    intArrayOf(Color.argb(125, 0, 0, 0), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
            }
            canvas.drawOval(
                RectF(left - drawW * 0.06f, top + drawH * 0.55f, left + drawW * 1.06f, top + drawH * 1.12f),
                shadowPaint
            )

            // Round off square/opaque adaptive icon stickers cleanly so there are no harsh sharp corners.
            val clipPath = android.graphics.Path().apply {
                val r = min(drawW, drawH) * 0.22f
                addRoundRect(iconRect, r, r, android.graphics.Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawBitmap(srcBmp, trimRect, iconRect, paint)
            canvas.restore()

            BitmapDrawable(ctx.resources, bannerBmp)
        } catch (_: Exception) {
            null
        } finally {
            srcBmp?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    // Extracts a vibrant dominant color from a tiny 16x16 bitmap sample and recycles immediately.
    private fun extractDominantColor(pkg: String, iconDrawable: Drawable?, fallbackColor: Int): Int {
        dominantColorCache[pkg]?.let { return it }
        if (iconDrawable == null) return fallbackColor
        var sampleBmp: Bitmap? = null
        return try {
            val size = 16
            sampleBmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sampleBmp)
            iconDrawable.setBounds(0, 0, size, size)
            iconDrawable.draw(canvas)
            var bestColor = fallbackColor
            var bestScore = -1f
            val hsv = FloatArray(3)
            for (y in 2 until size - 2) {
                for (x in 2 until size - 2) {
                    val px = sampleBmp.getPixel(x, y)
                    if (Color.alpha(px) < 160) continue
                    Color.colorToHSV(px, hsv)
                    val sat = hsv[1]
                    val valBrightness = hsv[2]
                    if (valBrightness < 0.22f) continue
                    val score = (sat * 2.2f) + (valBrightness * 0.8f)
                    if (score > bestScore) {
                        bestScore = score
                        bestColor = px
                    }
                }
            }
            dominantColorCache[pkg] = bestColor
            bestColor
        } catch (_: Exception) {
            fallbackColor
        } finally {
            sampleBmp?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    // Builds a 16:9 TV Banner 3D embedded tile stacked cleanly above a separate centered App Name Pill.
    fun create(
        ctx: Context,
        pm: PackageManager,
        settings: AppSettings,
        info: ResolveInfo,
        isFavRow: Boolean,
        isFav: Boolean,
        canMoveLeft: Boolean,
        canMoveRight: Boolean,
        w: Int,
        h: Int,
        actions: TileActions,
        isHiddenMode: Boolean = false
    ): View {
        val pkg = info.activityInfo.packageName
        val label = getCachedLabel(pm, info)
        val prefix = if (isHiddenMode) "hidden_" else if (isFavRow) "fav_" else "all_"
        val iconDrawable = try { info.loadIcon(pm) } catch (_: Exception) { null }
        val dominantCol = extractDominantColor(pkg, iconDrawable, settings.accentColor)
        val (bannerDrawable, isNativeBanner) = resolveOrGenerateBanner(ctx, pm, info, pkg, dominantCol, iconDrawable)

        val bannerH = computeBannerHeight(ctx, w, h)
        val pillGap = LayoutMetrics.dp(ctx, 5)

        val root = LinearLayout(ctx).apply {
            tag = "$prefix$pkg"
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
            isFocusable = true
            isClickable = true
            isLongClickable = true
        }

        val bannerSurface = FocusAppGlowDesign(ctx, settings, dominantCol).apply {
            tag = "banner_surface"
            isFocusable = false
            isClickable = false
        }

        val bannerIv = ImageView(ctx).apply {
            scaleType = if (isNativeBanner) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_XY
            if (bannerDrawable != null) setImageDrawable(bannerDrawable)
        }
        bannerSurface.addView(bannerIv, FrameLayout.LayoutParams(-1, -1))

        val badgeStr = settings.iconBadge
        if (badgeStr.isNotEmpty()) {
            val badgeTv = TextView(ctx).apply {
                text = badgeStr
                textSize = 9.5f
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(215, 22, 28, 46))
                    setStroke(LayoutMetrics.dp(ctx, 1), Color.argb(120, 255, 255, 255))
                }
            }
            val bSize = LayoutMetrics.dp(ctx, 18)
            val m = LayoutMetrics.dp(ctx, 7)
            bannerSurface.addView(badgeTv, FrameLayout.LayoutParams(bSize, bSize, Gravity.BOTTOM or Gravity.END).apply {
                bottomMargin = m
                rightMargin = m
            })
        }

        if (isFav && !isHiddenMode) {
            val starTv = TextView(ctx).apply {
                text = "★"
                textSize = 10f
                setTextColor(Color.rgb(255, 206, 72))
                gravity = Gravity.CENTER
                setPadding(LayoutMetrics.dp(ctx, 5), LayoutMetrics.dp(ctx, 1), LayoutMetrics.dp(ctx, 5), LayoutMetrics.dp(ctx, 1))
                background = GradientDrawable().apply {
                    setColor(Color.argb(165, 12, 18, 36))
                    cornerRadius = LayoutMetrics.dpF(ctx, 999f)
                    setStroke(LayoutMetrics.dp(ctx, 1), Color.argb(110, 255, 212, 88))
                }
            }
            val m = LayoutMetrics.dp(ctx, 6)
            bannerSurface.addView(starTv, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
                topMargin = m
                rightMargin = m
            })
        }

        val namePill = TextView(ctx).apply {
            tag = "tile_label"
            text = label
            textSize = 9.8f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isSingleLine = true
            maxWidth = w
            ellipsize = TextUtils.TruncateAt.END
            setPadding(LayoutMetrics.dp(ctx, 10), LayoutMetrics.dp(ctx, 3), LayoutMetrics.dp(ctx, 10), LayoutMetrics.dp(ctx, 3))
        }

        val applyPillStyle = { focused: Boolean ->
            namePill.visibility = when (settings.nameplateMode) {
                "hidden" -> View.GONE
                "focus", "focus_only" -> if (focused) View.VISIBLE else View.INVISIBLE
                else -> View.VISIBLE
            }
            val glassCols = Themes.getGlassPanelColors(settings.tileColor, dominantCol, elevated = focused)
            val isLight = Themes.isLightSurface(Themes.getTheme(settings.tileColor).normalColors)
            namePill.setTextColor(
                if (focused && !isLight) Color.WHITE
                else Themes.getPrimaryTextColor(settings.tileColor)
            )
            namePill.background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                if (focused) {
                    intArrayOf(
                        LayoutMetrics.blendWithAccent(glassCols.first(), dominantCol, 0.35f, 225),
                        LayoutMetrics.blendWithAccent(glassCols.last(), settings.accentColor, 0.25f, 210)
                    )
                } else {
                    intArrayOf(
                        LayoutMetrics.withAlpha(glassCols.first(), 135),
                        LayoutMetrics.withAlpha(glassCols.last(), 110)
                    )
                }
            ).apply {
                cornerRadius = LayoutMetrics.dpF(ctx, 999f)
                setStroke(
                    LayoutMetrics.dp(ctx, 1),
                    if (focused) LayoutMetrics.withAlpha(dominantCol, 220) else LayoutMetrics.withAlpha(Color.WHITE, 60)
                )
            }
        }
        applyPillStyle(false)

        root.addView(bannerSurface, LinearLayout.LayoutParams(w, bannerH))
        root.addView(namePill, LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = pillGap
        })

        val openContextMenu = {
            AppMenuDialogDesign.show(
                ctx = ctx,
                pm = pm,
                settings = settings,
                pkg = pkg,
                label = label,
                isFavRow = isFavRow,
                isFav = isFav,
                canMoveLeft = canMoveLeft,
                canMoveRight = canMoveRight,
                isHiddenMode = isHiddenMode,
                onLaunch = { launchApp(ctx, pm, pkg) },
                onToggleFav = { actions.onToggleFavorite(pkg, label) },
                onMoveFav = { delta -> actions.onMoveFavorite(pkg, delta) },
                onHideOrUnhide = { actions.onHideApp(pkg, label) }
            )
        }

        root.setOnFocusChangeListener { v, hasFocus ->
            AnimationController.animateFocus(v, hasFocus, settings.motionStyle, 1.07f, 10f)
            bannerSurface.setFocusVisualActive(hasFocus)
            applyPillStyle(hasFocus)
        }
        root.setOnClickListener { v ->
            if (isHiddenMode) {
                openContextMenu()
            } else {
                v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90L).withEndAction {
                    v.animate().scaleX(1.05f).scaleY(1.05f).setDuration(110L).start()
                    launchApp(ctx, pm, pkg)
                }.start()
            }
        }
        root.setOnLongClickListener {
            openContextMenu()
            true
        }
        root.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_MENU) {
                openContextMenu()
                true
            } else false
        }
        return root
    }

    // Computes strict 16:9 banner height clamped comfortably inside tile total height.
    private fun computeBannerHeight(ctx: Context, w: Int, totalH: Int): Int {
        val reservedForPill = LayoutMetrics.dp(ctx, 26)
        val ideal169 = (w * 9f / 16f).toInt()
        return minOf(ideal169, (totalH - reservedForPill).coerceAtLeast(LayoutMetrics.dp(ctx, 40)))
    }

    // Updates banner size, nameplate pill visibility, and silhouette styling in-place when settings change.
    fun updateTileAppearance(tile: View, settings: AppSettings, targetW: Int = 0, targetH: Int = 0) {
        val labelTv = tile.findViewWithTag<TextView>("tile_label")
        val bannerSurface = tile.findViewWithTag<FocusAppGlowDesign>("banner_surface")
        val glowCol = bannerSurface?.getDominantGlowColor() ?: settings.accentColor
        val focused = tile.hasFocus()

        if (targetW > 0 && targetH > 0 && bannerSurface != null) {
            val lp = bannerSurface.layoutParams
            val newBannerH = computeBannerHeight(tile.context, targetW, targetH)
            if (lp != null && (lp.width != targetW || lp.height != newBannerH)) {
                lp.width = targetW
                lp.height = newBannerH
                bannerSurface.layoutParams = lp
            }
            labelTv?.maxWidth = targetW
        }

        if (labelTv != null) {
            labelTv.visibility = when (settings.nameplateMode) {
                "hidden" -> View.GONE
                "focus", "focus_only" -> if (focused) View.VISIBLE else View.INVISIBLE
                else -> View.VISIBLE
            }
            val glassCols = Themes.getGlassPanelColors(settings.tileColor, glowCol, elevated = focused)
            val isLight = Themes.isLightSurface(Themes.getTheme(settings.tileColor).normalColors)
            labelTv.setTextColor(
                if (focused && !isLight) Color.WHITE
                else Themes.getPrimaryTextColor(settings.tileColor)
            )
            labelTv.background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                if (focused) {
                    intArrayOf(
                        LayoutMetrics.blendWithAccent(glassCols.first(), glowCol, 0.35f, 225),
                        LayoutMetrics.blendWithAccent(glassCols.last(), settings.accentColor, 0.25f, 210)
                    )
                } else {
                    intArrayOf(
                        LayoutMetrics.withAlpha(glassCols.first(), 135),
                        LayoutMetrics.withAlpha(glassCols.last(), 110)
                    )
                }
            ).apply {
                cornerRadius = LayoutMetrics.dpF(tile.context, 999f)
                setStroke(
                    LayoutMetrics.dp(tile.context, 1),
                    if (focused) LayoutMetrics.withAlpha(glowCol, 220) else LayoutMetrics.withAlpha(Color.WHITE, 60)
                )
            }
        }
        bannerSurface?.invalidate()
        tile.invalidate()
    }

    // Launches the target package using Leanback intent first and standard launcher intent as fallback.
    private fun launchApp(ctx: Context, pm: PackageManager, pkg: String) {
        val launchIntent = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { ctx.startActivity(launchIntent) } catch (_: Exception) {}
        }
    }
}
