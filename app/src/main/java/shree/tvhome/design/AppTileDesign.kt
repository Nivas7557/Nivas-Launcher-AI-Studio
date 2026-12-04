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
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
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
import shree.tvhome.panels.PanelSurfaceKit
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

        val generated = generateAutoTvBanner(ctx, iconDrawable, dominantCol)
        if (generated != null) {
            autoBannerCache.put(pkg, generated)
            return generated to false
        }
        return iconDrawable to false
    }

    // Builds a studio-quality 16:9 TV banner (320x180) separating AdaptiveIconDrawable layers cleanly with zero white stickers.
    private fun generateAutoTvBanner(
        ctx: Context,
        iconDrawable: Drawable?,
        dominantCol: Int
    ): BitmapDrawable? {
        if (iconDrawable == null) return null
        val sampleSz = 128
        var srcBmp: Bitmap? = null
        var bgSampleBmp: Bitmap? = null
        return try {
            val adaptiveBg: Drawable?
            val emblemDrawable: Drawable
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && iconDrawable is AdaptiveIconDrawable) {
                adaptiveBg = iconDrawable.background
                emblemDrawable = iconDrawable.foreground ?: iconDrawable
            } else {
                adaptiveBg = null
                emblemDrawable = iconDrawable
            }

            // Detect whether an adaptive background is plain white/light vs colorful artwork.
            var useFullBleedAdaptiveBg = false
            if (adaptiveBg != null) {
                bgSampleBmp = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
                val bgCanvas = Canvas(bgSampleBmp)
                adaptiveBg.setBounds(0, 0, 24, 24)
                adaptiveBg.draw(bgCanvas)
                var lumSum = 0f
                var satSum = 0f
                val bgHsv = FloatArray(3)
                for (py in 4 until 20) {
                    for (px in 4 until 20) {
                        val c = bgSampleBmp.getPixel(px, py)
                        Color.colorToHSV(c, bgHsv)
                        satSum += bgHsv[1]
                        lumSum += bgHsv[2]
                    }
                }
                val count = 16f * 16f
                val avgSat = satSum / count
                val avgLum = lumSum / count
                useFullBleedAdaptiveBg = !(avgSat < 0.14f && avgLum > 0.84f)
            }

            srcBmp = Bitmap.createBitmap(sampleSz, sampleSz, Bitmap.Config.ARGB_8888)
            val srcCanvas = Canvas(srcBmp)
            emblemDrawable.setBounds(0, 0, sampleSz, sampleSz)
            emblemDrawable.draw(srcCanvas)

            // Detect non-transparent bounding box & secondary palette harmony from emblem pixels.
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
                    if (a > 20) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                        if (a > 165) {
                            Color.colorToHSV(px, hsvPx)
                            val hueDiff = kotlin.math.abs(hsvPx[0] - hsvDom[0]).let { minOf(it, 360f - it) }
                            val score = (hueDiff / 180f) + hsvPx[1] * 1.1f + hsvPx[2] * 0.45f
                            if (hsvPx[2] > 0.22f && hsvPx[1] > 0.16f && score > secScore) {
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

            // Check if the cropped emblem fills its 4 corners (opaque box) vs free-form organic silhouette.
            val corners = intArrayOf(
                srcBmp.getPixel(minX.coerceIn(0, sampleSz - 1), minY.coerceIn(0, sampleSz - 1)),
                srcBmp.getPixel(maxX.coerceIn(0, sampleSz - 1), minY.coerceIn(0, sampleSz - 1)),
                srcBmp.getPixel(minX.coerceIn(0, sampleSz - 1), maxY.coerceIn(0, sampleSz - 1)),
                srcBmp.getPixel(maxX.coerceIn(0, sampleSz - 1), maxY.coerceIn(0, sampleSz - 1))
            )
            val isBoxedEmblem = corners.count { Color.alpha(it) > 200 } >= 3

            val bw = 320
            val bh = 180
            val bannerBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bannerBmp)

            // Vivid 16:9 dynamic dominant-color gradient backdrop.
            val hsvRichBase = floatArrayOf(
                hsvDom[0],
                if (hsvDom[1] > 0.14f) (hsvDom[1] * 1.08f).coerceIn(0.46f, 0.96f) else 0.35f,
                (hsvDom[2] * 0.54f).coerceIn(0.24f, 0.48f)
            )
            val richCol = Color.HSVToColor(hsvRichBase)
            val deepCol = Color.HSVToColor(floatArrayOf(
                hsvRichBase[0],
                (hsvRichBase[1] * 0.96f).coerceIn(0.40f, 0.96f),
                (hsvRichBase[2] * 0.45f).coerceIn(0.10f, 0.22f)
            ))
            val hsvSec = FloatArray(3)
            Color.colorToHSV(secColor, hsvSec)
            hsvSec[1] = if (hsvSec[1] > 0.14f) (hsvSec[1] * 1.05f).coerceIn(0.42f, 0.96f) else hsvRichBase[1]
            hsvSec[2] = (hsvSec[2] * 0.44f).coerceIn(0.18f, 0.42f)
            val secMidCol = Color.HSVToColor(hsvSec)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            paint.shader = LinearGradient(
                0f, 0f, bw.toFloat(), bh.toFloat(),
                intArrayOf(deepCol, richCol, secMidCol),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), paint)

            // Blend rich colorful adaptive background full-bleed when non-white.
            if (useFullBleedAdaptiveBg && adaptiveBg != null) {
                adaptiveBg.setBounds(-30, -100, bw + 30, bh + 100)
                adaptiveBg.draw(canvas)
                paint.shader = LinearGradient(
                    0f, 0f, bw.toFloat(), bh.toFloat(),
                    intArrayOf(
                        LayoutMetrics.withAlpha(deepCol, 115),
                        LayoutMetrics.withAlpha(richCol, 55),
                        LayoutMetrics.withAlpha(deepCol, 135)
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), paint)
            }

            // Volumetric center aura spotlight + soft dark logo legibility cushion when needed.
            paint.shader = RadialGradient(
                bw * 0.5f, bh * 0.48f, bw * 0.50f,
                intArrayOf(
                    LayoutMetrics.withAlpha(dominantCol, if (useFullBleedAdaptiveBg) 95 else 185),
                    LayoutMetrics.withAlpha(secColor, 68),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), paint)

            // Subtle upper-left specular studio light wash for dimensional TV glass polish.
            paint.shader = LinearGradient(
                0f, 0f, bw * 0.45f, bh * 0.65f,
                intArrayOf(Color.argb(48, 255, 255, 255), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), paint)

            // Centered crisp emblem sizing.
            val cropW = (maxX - minX + 1).toFloat()
            val cropH = (maxY - minY + 1).toFloat()
            val trimRect = Rect(minX, minY, maxX + 1, maxY + 1)

            val targetMaxW = bw * (if (isBoxedEmblem) 0.36f else 0.45f)
            val targetMaxH = bh * (if (isBoxedEmblem) 0.56f else 0.65f)
            val scale = min(targetMaxW / cropW, targetMaxH / cropH)
            val drawW = cropW * scale
            val drawH = cropH * scale
            val left = (bw - drawW) * 0.5f
            val top = (bh - drawH) * 0.5f
            val iconRect = RectF(left, top, left + drawW, top + drawH)

            paint.shader = null
            // Soft floating 3D drop shadow beneath the centered emblem.
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    bw * 0.5f, top + drawH * 0.86f, maxOf(drawW, drawH) * 0.68f,
                    intArrayOf(Color.argb(130, 0, 0, 0), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
            }
            canvas.drawOval(
                RectF(left - drawW * 0.08f, top + drawH * 0.52f, left + drawW * 1.08f, top + drawH * 1.14f),
                shadowPaint
            )

            if (isBoxedEmblem) {
                val clipPath = android.graphics.Path().apply {
                    val r = min(drawW, drawH) * 0.24f
                    addRoundRect(iconRect, r, r, android.graphics.Path.Direction.CW)
                }
                canvas.save()
                canvas.clipPath(clipPath)
                canvas.drawBitmap(srcBmp, trimRect, iconRect, paint)
                canvas.restore()

                // Crisp subtle glass edge rim around boxed emblems.
                val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 1.5f
                    color = Color.argb(72, 255, 255, 255)
                }
                canvas.drawPath(clipPath, rimPaint)
            } else {
                canvas.drawBitmap(srcBmp, trimRect, iconRect, paint)
            }

            BitmapDrawable(ctx.resources, bannerBmp)
        } catch (_: Exception) {
            null
        } finally {
            srcBmp?.let { if (!it.isRecycled) it.recycle() }
            bgSampleBmp?.let { if (!it.isRecycled) it.recycle() }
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

        val bannerH = computeBannerHeight(ctx, w, h, settings.nameplateMode == "hidden")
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
            val badgeCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, active = false, themeKey = settings.tileColor)
            val badgeTv = ContrastTextView(ctx).apply {
                tag = "tile_badge"
                text = badgeStr
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
                setTextColor(Themes.getAdaptiveTextColor(badgeCols, secondary = false, accentColor = settings.accentColor))
                Themes.applySurfaceTextShadow(this, badgeCols, strong = true)
                gravity = Gravity.CENTER
                background = PanelSurfaceKit.glassCircleBg(ctx, settings.accentColor, focused = false, themeKey = settings.tileColor)
            }
            val bSize = LayoutMetrics.dp(ctx, 20)
            val m = LayoutMetrics.dp(ctx, 7)
            bannerSurface.addView(badgeTv, FrameLayout.LayoutParams(bSize, bSize, Gravity.BOTTOM or Gravity.END).apply {
                bottomMargin = m
                rightMargin = m
            })
        }

        val starTv = ContrastTextView(ctx).apply {
            tag = "fav_star"
            text = "★"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
            setTextColor(Color.rgb(255, 214, 92))
            setContrastHalo(Color.argb(235, 5, 9, 22), 1.1f)
            setShadowLayer(LayoutMetrics.dpF(ctx, 2.2f), 0f, 0f, Color.argb(175, 4, 8, 20))
            gravity = Gravity.CENTER
            setPadding(LayoutMetrics.dp(ctx, 6), LayoutMetrics.dp(ctx, 1), LayoutMetrics.dp(ctx, 6), LayoutMetrics.dp(ctx, 1))
            background = PanelSurfaceKit.crystalGlassBg(
                ctx = ctx,
                fillColors = intArrayOf(Color.argb(115, 14, 22, 44), Color.argb(80, 8, 14, 30)),
                accent = Color.rgb(255, 212, 88),
                focused = false,
                cornerRadiusDp = 999f,
                rimTopAlpha = 175,
                rimBottomAlpha = 68,
                strokeDp = 0.9f
            )
            visibility = if (isFav && !isHiddenMode) View.VISIBLE else View.GONE
        }
        val starMargin = LayoutMetrics.dp(ctx, 6)
        bannerSurface.addView(starTv, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            topMargin = starMargin
            rightMargin = starMargin
        })

        val pillScale = (w / LayoutMetrics.dpF(ctx, 114f)).coerceIn(0.86f, 1.16f)
        val namePill = ContrastTextView(ctx).apply {
            tag = "tile_label"
            text = label
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION, pillScale)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isSingleLine = true
            maxWidth = w
            ellipsize = TextUtils.TruncateAt.END
            setPadding(LayoutMetrics.dp(ctx, 11), LayoutMetrics.dp(ctx, 3), LayoutMetrics.dp(ctx, 11), LayoutMetrics.dp(ctx, 3))
        }

        val stateHolder = TileStateHolder(
            isFav = isFav,
            canMoveLeft = canMoveLeft,
            canMoveRight = canMoveRight,
            isHiddenMode = isHiddenMode
        )
        bannerSurface.setTag(TILE_STATE_TAG_KEY, stateHolder)

        val applyPillStyle = { focused: Boolean ->
            namePill.visibility = when (settings.nameplateMode) {
                "hidden" -> View.GONE
                "focus", "focus_only" -> if (focused) View.VISIBLE else View.INVISIBLE
                else -> View.VISIBLE
            }
            val pillCols = PanelSurfaceKit.glassCardFillColors(dominantCol, focused, settings.tileColor)
            namePill.setTextColor(Themes.getAdaptiveTextColor(pillCols, secondary = false, accentColor = dominantCol))
            Themes.applySurfaceTextShadow(namePill, pillCols)
            namePill.background = PanelSurfaceKit.glassPillBg(ctx, dominantCol, focused, settings.tileColor)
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
                isFav = stateHolder.isFav,
                canMoveLeft = stateHolder.canMoveLeft,
                canMoveRight = stateHolder.canMoveRight,
                isHiddenMode = stateHolder.isHiddenMode,
                onLaunch = { launchApp(ctx, pm, pkg) },
                onToggleFav = { actions.onToggleFavorite(pkg, label) },
                onMoveFav = { delta -> actions.onMoveFavorite(pkg, delta) },
                onHideOrUnhide = { actions.onHideApp(pkg, label) }
            )
        }

        root.setOnFocusChangeListener { v, hasFocus ->
            if (v.parent is CinemaConveyorShelf) {
                v.elevation = if (hasFocus) LayoutMetrics.dpF(ctx, 10f) else 0f
            } else {
                AnimationController.animateFocus(v, hasFocus, settings.motionStyle, 1.07f, 10f)
            }
            bannerSurface.setFocusVisualActive(hasFocus)
            applyPillStyle(hasFocus)
        }
        root.setOnClickListener { v ->
            if (stateHolder.isHiddenMode) {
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

    private const val TILE_STATE_TAG_KEY = 0x53485201

    private data class TileStateHolder(
        var isFav: Boolean,
        var canMoveLeft: Boolean,
        var canMoveRight: Boolean,
        var isHiddenMode: Boolean
    )

    // Updates favorite badge, reorder flags, and banner size cleanly in-place without recreating tile views.
    fun updateTileBinding(
        tile: View,
        settings: AppSettings,
        isFav: Boolean,
        canMoveLeft: Boolean,
        canMoveRight: Boolean,
        targetW: Int,
        targetH: Int
    ) {
        val bannerSurface = tile.findViewWithTag<FocusAppGlowDesign>("banner_surface")
        (bannerSurface?.getTag(TILE_STATE_TAG_KEY) as? TileStateHolder)?.let { holder ->
            holder.isFav = isFav
            holder.canMoveLeft = canMoveLeft
            holder.canMoveRight = canMoveRight
            bannerSurface.findViewWithTag<View>("fav_star")?.visibility =
                if (isFav && !holder.isHiddenMode) View.VISIBLE else View.GONE
        }
        updateTileAppearance(tile, settings, targetW, targetH)
    }

    // Computes strict 16:9 banner height clamped comfortably inside tile total height.
    private fun computeBannerHeight(ctx: Context, w: Int, totalH: Int, hideNameplate: Boolean): Int {
        val reservedForPill = if (hideNameplate) 0 else LayoutMetrics.nameplateReservePx(ctx)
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
            val newBannerH = computeBannerHeight(tile.context, targetW, targetH, settings.nameplateMode == "hidden")
            if (lp != null && (lp.width != targetW || lp.height != newBannerH)) {
                lp.width = targetW
                lp.height = newBannerH
                bannerSurface.layoutParams = lp
            }
            labelTv?.maxWidth = targetW
        }

        bannerSurface?.findViewWithTag<ContrastTextView>("tile_badge")?.let { badgeTv ->
            val badgeCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, active = false, themeKey = settings.tileColor)
            badgeTv.setTextColor(Themes.getAdaptiveTextColor(badgeCols, secondary = false, accentColor = settings.accentColor))
            Themes.applySurfaceTextShadow(badgeTv, badgeCols, strong = true)
            badgeTv.background = PanelSurfaceKit.glassCircleBg(tile.context, settings.accentColor, focused = false, themeKey = settings.tileColor)
        }

        if (labelTv != null) {
            val refW = if (targetW > 0) targetW else bannerSurface?.layoutParams?.width?.takeIf { it > 0 } ?: LayoutMetrics.dp(tile.context, 114)
            val pillScale = (refW / LayoutMetrics.dpF(tile.context, 114f)).coerceIn(0.86f, 1.16f)
            LayoutMetrics.applyDynamicTextSize(labelTv, LayoutMetrics.TypeRole.CAPTION, pillScale)
            labelTv.visibility = when (settings.nameplateMode) {
                "hidden" -> View.GONE
                "focus", "focus_only" -> if (focused) View.VISIBLE else View.INVISIBLE
                else -> View.VISIBLE
            }
            val pillCols = PanelSurfaceKit.glassCardFillColors(glowCol, focused, settings.tileColor)
            labelTv.setTextColor(Themes.getAdaptiveTextColor(pillCols, secondary = false, accentColor = glowCol))
            Themes.applySurfaceTextShadow(labelTv, pillCols)
            labelTv.background = PanelSurfaceKit.glassPillBg(tile.context, glowCol, focused, settings.tileColor)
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
