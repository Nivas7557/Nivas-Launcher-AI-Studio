// Important instructions:
// - Render 6 rich, multi-layered atmospheric TV backdrops (Aurora ribbons, Swirling Nebula, Golden Horizon, Abyssal Caustics, Monsoon Storm, Solar Eclipse).
// - Pre-build all shaders outside onDraw and animate exclusively with Matrix transforms and Paint alpha for zero lag and zero RAM churn.

package shree.tvhome.core

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import shree.tvhome.core.db.BackgroundConfigEntity
import shree.tvhome.core.db.LauncherCacheRepository
import java.lang.ref.WeakReference
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

object LiveBackdrop {
    const val MODE_SMART = "smart"
    const val MODE_AUTO_TIME = "auto"
    const val MODE_MORNING = "morning"
    const val MODE_PASTEL = "pastel"
    const val MODE_SUNSET = "sunset"
    const val MODE_AQUA = "aqua"
    const val MODE_RAIN = "rain"
    const val MODE_COSMOS = "cosmos"

    data class SmartModeSpec(
        val key: String,
        val icon: String,
        val name: String,
        val subtitle: String,
        val swatch: IntArray
    )

    data class SceneSpec(
        val key: String,
        val icon: String,
        val name: String,
        val swatch: IntArray,
        val renderStyle: String,
        val skyColors: IntArray,
        val primaryGlowColors: IntArray,
        val secondaryGlowColors: IntArray
    ) {
        val particleKind: String get() = renderStyle
    }

    // Smart automatic wallpaper modes.
    val SMART_MODES = listOf(
        SmartModeSpec(
            key = MODE_SMART,
            icon = "✨",
            name = "Smart Auto",
            subtitle = "Time + Weather",
            swatch = intArrayOf(Color.rgb(42, 118, 215), Color.rgb(138, 56, 175))
        ),
        SmartModeSpec(
            key = MODE_AUTO_TIME,
            icon = "🕒",
            name = "Time Flow",
            subtitle = "Day to Night",
            swatch = intArrayOf(Color.rgb(218, 118, 58), Color.rgb(28, 46, 112))
        )
    )

    // Six cinematic atmospheric scenes with lush multi-stop palettes.
    val SCENES = listOf(
        SceneSpec(
            key = MODE_MORNING,
            icon = "🌌",
            name = "Aurora Borealis",
            swatch = intArrayOf(Color.rgb(16, 178, 152), Color.rgb(88, 62, 198)),
            renderStyle = "aurora",
            skyColors = intArrayOf(Color.rgb(4, 14, 30), Color.rgb(10, 44, 68), Color.rgb(18, 26, 72)),
            primaryGlowColors = intArrayOf(Color.argb(190, 46, 248, 188), Color.argb(85, 36, 192, 228), Color.TRANSPARENT),
            secondaryGlowColors = intArrayOf(Color.argb(155, 148, 86, 255), Color.argb(55, 68, 138, 245), Color.TRANSPARENT)
        ),
        SceneSpec(
            key = MODE_PASTEL,
            icon = "🔮",
            name = "Nebula Cosmos",
            swatch = intArrayOf(Color.rgb(142, 48, 205), Color.rgb(34, 168, 232)),
            renderStyle = "nebula",
            skyColors = intArrayOf(Color.rgb(10, 8, 28), Color.rgb(44, 16, 86), Color.rgb(14, 42, 98)),
            primaryGlowColors = intArrayOf(Color.argb(195, 228, 72, 188), Color.argb(85, 132, 62, 242), Color.TRANSPARENT),
            secondaryGlowColors = intArrayOf(Color.argb(170, 48, 212, 248), Color.argb(55, 88, 112, 245), Color.TRANSPARENT)
        ),
        SceneSpec(
            key = MODE_SUNSET,
            icon = "🌇",
            name = "Golden Horizon",
            swatch = intArrayOf(Color.rgb(182, 44, 92), Color.rgb(252, 148, 56)),
            renderStyle = "horizon",
            skyColors = intArrayOf(Color.rgb(22, 12, 46), Color.rgb(126, 32, 76), Color.rgb(232, 108, 48)),
            primaryGlowColors = intArrayOf(Color.argb(225, 255, 205, 88), Color.argb(105, 245, 82, 92), Color.TRANSPARENT),
            secondaryGlowColors = intArrayOf(Color.argb(145, 168, 52, 152), Color.argb(48, 255, 142, 64), Color.TRANSPARENT)
        ),
        SceneSpec(
            key = MODE_AQUA,
            icon = "🌊",
            name = "Abyssal Rays",
            swatch = intArrayOf(Color.rgb(10, 92, 168), Color.rgb(28, 212, 192)),
            renderStyle = "abyssal",
            skyColors = intArrayOf(Color.rgb(4, 24, 56), Color.rgb(10, 92, 142), Color.rgb(6, 36, 72)),
            primaryGlowColors = intArrayOf(Color.argb(185, 58, 242, 222), Color.argb(72, 32, 162, 238), Color.TRANSPARENT),
            secondaryGlowColors = intArrayOf(Color.argb(140, 48, 132, 242), Color.argb(48, 18, 215, 178), Color.TRANSPARENT)
        ),
        SceneSpec(
            key = MODE_RAIN,
            icon = "🌧️",
            name = "Monsoon Mist",
            swatch = intArrayOf(Color.rgb(22, 54, 88), Color.rgb(68, 148, 192)),
            renderStyle = "rain",
            skyColors = intArrayOf(Color.rgb(10, 22, 42), Color.rgb(22, 58, 86), Color.rgb(10, 22, 40)),
            primaryGlowColors = intArrayOf(Color.argb(135, 92, 195, 245), Color.argb(42, 72, 138, 212), Color.TRANSPARENT),
            secondaryGlowColors = intArrayOf(Color.argb(105, 68, 155, 232), Color.argb(35, 118, 218, 238), Color.TRANSPARENT)
        ),
        SceneSpec(
            key = MODE_COSMOS,
            icon = "🌙",
            name = "Royal Eclipse",
            swatch = intArrayOf(Color.rgb(14, 20, 52), Color.rgb(68, 86, 162)),
            renderStyle = "eclipse",
            skyColors = intArrayOf(Color.rgb(6, 10, 26), Color.rgb(16, 26, 56), Color.rgb(6, 10, 24)),
            primaryGlowColors = intArrayOf(Color.argb(225, 255, 242, 186), Color.argb(95, 255, 198, 108), Color.argb(28, 138, 188, 255), Color.TRANSPARENT),
            secondaryGlowColors = intArrayOf(Color.argb(110, 88, 178, 252), Color.argb(36, 168, 112, 245), Color.TRANSPARENT)
        )
    )

    private val sceneMap by lazy { SCENES.associateBy { it.key } }

    fun getScene(key: String): SceneSpec = sceneMap[key] ?: SCENES.last()

    private var activeWallpaperView: WeakReference<ImageView>? = null
    private var activeWallpaperBitmap: Bitmap? = null
    private var activePhotoAuraView: WeakReference<PhotoWeatherAuraView>? = null
    private var activeCanvasView: WeakReference<DynamicCanvasView>? = null
    private var baseZoom = 1.08f
    private var baseOffsetY = 0
    private var lastReportedAvg = 0
    private var lastReportedPeak = 0

    // Composites a translucent RGB/ARGB overlay color over an opaque base RGB pixel.
    private fun compositeTelemetryColor(fgArgb: Int, bgRgb: Int): Int {
        val a = (Color.alpha(fgArgb) / 255f).coerceIn(0f, 1f)
        val inv = 1f - a
        val r = (Color.red(fgArgb) * a + Color.red(bgRgb) * inv).toInt().coerceIn(0, 255)
        val g = (Color.green(fgArgb) * a + Color.green(bgRgb) * inv).toInt().coerceIn(0, 255)
        val b = (Color.blue(fgArgb) * a + Color.blue(bgRgb) * inv).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    // Computes weighted average and bright peak backdrop RGB for a LiveBackdrop scene and accent color.
    private fun computeSceneTelemetry(scene: SceneSpec, accent: Int): Pair<Int, Int> {
        var rSum = 0f
        var gSum = 0f
        var bSum = 0f
        val skyCount = scene.skyColors.size.coerceAtLeast(1)
        for (c in scene.skyColors) {
            rSum += Color.red(c)
            gSum += Color.green(c)
            bSum += Color.blue(c)
        }
        val baseAvg = Color.rgb((rSum / skyCount).toInt(), (gSum / skyCount).toInt(), (bSum / skyCount).toInt())
        val glow1 = tintSubtleAccent(scene.primaryGlowColors, accent, 0.14f).firstOrNull() ?: Color.TRANSPARENT
        val glow2 = tintSubtleAccent(scene.secondaryGlowColors, accent, 0.14f).firstOrNull() ?: Color.TRANSPARENT
        val peak1 = compositeTelemetryColor(LayoutMetrics.withAlpha(glow1, (Color.alpha(glow1) * 0.55f).toInt()), baseAvg)
        val peak2 = compositeTelemetryColor(LayoutMetrics.withAlpha(glow2, (Color.alpha(glow2) * 0.45f).toInt()), baseAvg)
        val avgOut = blendColor(baseAvg, blendColor(peak1, peak2, 0.45f), 0.32f)
        val peakOut = blendColor(peak1, scene.skyColors.lastOrNull() ?: baseAvg, 0.30f)
        return avgOut to peakOut
    }

    // Fast 10x10 grid color sampler for custom gallery wallpapers with optional PhotoWeatherAura blend.
    private fun sampleBitmapTelemetry(bmp: Bitmap?, weatherAura: Boolean, wCode: Int): Pair<Int, Int> {
        if (bmp == null || bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) {
            return Color.rgb(16, 26, 52) to Color.rgb(42, 78, 128)
        }
        val cols = 10
        val rows = 10
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var peakCol = Color.rgb(24, 38, 72)
        var peakLum = -1f
        var count = 0
        for (gy in 0 until rows) {
            val py = ((gy + 0.5f) / rows * bmp.height).toInt().coerceIn(0, bmp.height - 1)
            for (gx in 0 until cols) {
                val px = ((gx + 0.5f) / cols * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                val pixel = bmp.getPixel(px, py)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                rSum += r
                gSum += g
                bSum += b
                count++
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                if (lum > peakLum) {
                    peakLum = lum
                    peakCol = Color.rgb(r, g, b)
                }
            }
        }
        var avgCol = if (count > 0) {
            Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
        } else {
            Color.rgb(16, 26, 52)
        }
        if (weatherAura) {
            val isRain = wCode in 51..67 || wCode in 80..99
            val auraGlow = if (isRain) Color.argb(36, 65, 165, 225) else Color.argb(32, 255, 210, 120)
            avgCol = compositeTelemetryColor(auraGlow, avgCol)
        }
        return avgCol to peakCol
    }

    private fun telemetryChangedSignificantly(a1: Int, a2: Int): Boolean {
        val dr = abs(Color.red(a1) - Color.red(a2))
        val dg = abs(Color.green(a1) - Color.green(a2))
        val db = abs(Color.blue(a1) - Color.blue(a2))
        return (dr + dg + db) > 14
    }

    private fun publishBackdropTelemetry(avg: Int, peak: Int, settings: AppSettings, rootForNotify: View? = null) {
        Themes.updateVisualTelemetry(avg, peak, settings.accentColor)
        val changed = lastReportedAvg == 0 ||
            telemetryChangedSignificantly(avg, lastReportedAvg) ||
            telemetryChangedSignificantly(peak, lastReportedPeak)
        if (changed) {
            lastReportedAvg = avg
            lastReportedPeak = peak
            rootForNotify?.post {
                if (rootForNotify.isAttachedToWindow) settings.notifyBackdropSampleChanged()
            }
        }
    }

    // Returns true when the backdrop is currently rendering the live canvas and target mode is also live canvas.
    fun canUpdateCanvasInPlace(root: FrameLayout, settings: AppSettings): Boolean {
        val wp = settings.prefs.getString(AppSettings.PREF_WALLPAPER, null)
        val existingCanvas = activeCanvasView?.get()
        return wp == null && existingCanvas != null && existingCanvas.parent === root
    }

    // Releases previous backdrop views from root and recycles any decoded wallpaper bitmap safely.
    private fun releasePreviousWallpaper(root: FrameLayout) {
        activeWallpaperView?.get()?.let { oldImg ->
            oldImg.setImageDrawable(null)
            (oldImg.parent as? FrameLayout)?.removeView(oldImg)
                ?: root.removeView(oldImg)
        }
        activePhotoAuraView?.get()?.let { oldAura ->
            (oldAura.parent as? FrameLayout)?.removeView(oldAura)
                ?: root.removeView(oldAura)
        }
        activeCanvasView?.get()?.let { oldCanvas ->
            (oldCanvas.parent as? FrameLayout)?.removeView(oldCanvas)
                ?: root.removeView(oldCanvas)
        }
        activeWallpaperBitmap?.let { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        activeWallpaperBitmap = null
        activeWallpaperView = null
        activePhotoAuraView = null
        activeCanvasView = null
    }

    // Applies either a sampled user gallery image or the live animated canvas backdrop cleanly.
    fun apply(ctx: Context, root: FrameLayout, settings: AppSettings) {
        if (canUpdateCanvasInPlace(root, settings)) {
            activeCanvasView?.get()?.updateConfig()
            return
        }

        releasePreviousWallpaper(root)

        val wallpaper = settings.prefs.getString(AppSettings.PREF_WALLPAPER, null)
        if (wallpaper != null) {
            root.background = null
            val image = ImageView(ctx).apply {
                scaleType = when (settings.wpScaleMode) {
                    "width" -> ImageView.ScaleType.FIT_XY
                    "height" -> ImageView.ScaleType.FIT_CENTER
                    else -> ImageView.ScaleType.CENTER_CROP
                }
                baseZoom = maxOf(1.08f, settings.wpZoom)
                baseOffsetY = settings.wpOffsetY
                scaleX = baseZoom
                scaleY = baseZoom
                translationX = settings.wpOffsetX.toFloat()
                translationY = baseOffsetY.toFloat()
                val bmp = decodeSampledBitmapFromUri(ctx, Uri.parse(wallpaper), settings)
                if (bmp != null) {
                    activeWallpaperBitmap = bmp
                    setImageBitmap(bmp)
                    val (avgCol, peakCol) = sampleBitmapTelemetry(bmp, settings.photoWeatherAura, settings.cachedWeatherCode)
                    publishBackdropTelemetry(avgCol, peakCol, settings)
                } else {
                    try { setImageURI(Uri.parse(wallpaper)) } catch (_: Exception) {}
                }
            }
            root.addView(image, 0, FrameLayout.LayoutParams(-1, -1))
            activeWallpaperView = WeakReference(image)

            if (settings.photoWeatherAura) {
                val aura = PhotoWeatherAuraView(ctx, settings)
                root.addView(aura, 1, FrameLayout.LayoutParams(-1, -1))
                activePhotoAuraView = WeakReference(aura)
            }
        } else {
            val effMode = resolveEffectiveMode(ctx, settings, Calendar.getInstance())
            val (avgCol, peakCol) = computeSceneTelemetry(getScene(effMode), settings.accentColor)
            publishBackdropTelemetry(avgCol, peakCol, settings)
            root.background = null
            val canvasView = DynamicCanvasView(ctx, settings)
            root.addView(canvasView, 0, FrameLayout.LayoutParams(-1, -1))
            activeCanvasView = WeakReference(canvasView)
        }
    }

    // Decodes a sampled RGB_565 bitmap scaled to display size using SQLite-cached sample bounds to cut RAM and I/O.
    private fun decodeSampledBitmapFromUri(ctx: Context, uri: Uri, settings: AppSettings): Bitmap? {
        return try {
            val dm = ctx.resources.displayMetrics
            val reqW = maxOf(1280, dm.widthPixels)
            val reqH = maxOf(720, dm.heightPixels)
            val uriStr = uri.toString()
            val repo = LauncherCacheRepository.getInstance(ctx)
            val cacheKey = repo.buildBackdropKey("photo", "photo", settings.accentColor, uriStr)
            val cachedConfig = repo.getCachedBackdropFast(cacheKey)

            var inSampleSize = cachedConfig?.takeIf {
                it.customPhotoUri == uriStr && it.inSampleSize >= 1 && it.sampledWidth > 0 && it.sampledHeight > 0
            }?.inSampleSize ?: 0
            var srcW = cachedConfig?.sampledWidth ?: 0
            var srcH = cachedConfig?.sampledHeight ?: 0

            if (inSampleSize <= 0) {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                srcW = options.outWidth
                srcH = options.outHeight
                inSampleSize = 1
                if (srcH > reqH || srcW > reqW) {
                    val halfH = srcH / 2
                    val halfW = srcW / 2
                    while (halfH / inSampleSize >= reqH && halfW / inSampleSize >= reqW) {
                        inSampleSize *= 2
                    }
                }
            }

            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bitmap = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            if (bitmap != null) {
                repo.updatePhotoSampleCacheAsync(uriStr, inSampleSize, maxOf(srcW, bitmap.width), maxOf(srcH, bitmap.height), settings)
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    fun updateThemeAndAccent(root: FrameLayout, settings: AppSettings) {
        if (settings.prefs.getString(AppSettings.PREF_WALLPAPER, null) == null) {
            val canvasView = activeCanvasView?.get()
            if (canvasView != null && canvasView.parent === root) {
                canvasView.updateConfig()
            } else {
                apply(root.context, root, settings)
            }
        } else {
            val (avgCol, peakCol) = sampleBitmapTelemetry(activeWallpaperBitmap, settings.photoWeatherAura, settings.cachedWeatherCode)
            publishBackdropTelemetry(avgCol, peakCol, settings)
            activePhotoAuraView?.get()?.invalidate()
        }
    }

    fun onScrollParallax(scrollY: Int) {
        val shift = minOf(22f, scrollY * 0.07f)
        activeWallpaperView?.get()?.translationY = baseOffsetY - shift
        activeCanvasView?.get()?.setParallaxShift(shift)
    }

    private fun resolveEffectiveMode(ctx: Context, settings: AppSettings, cal: Calendar): String {
        val mode = settings.liveWallpaperMode
        if (mode == MODE_SMART) {
            val offlineWeather = LauncherCacheRepository.getInstance(ctx).getActiveBackdropFast()?.weatherCode ?: 0
            val wCode = if (settings.cachedWeatherCode != 0) settings.cachedWeatherCode else offlineWeather
            if (wCode in 51..67 || wCode in 80..99) return MODE_RAIN
        }
        if (mode == MODE_SMART || mode == MODE_AUTO_TIME) {
            cal.timeInMillis = System.currentTimeMillis()
            val hr = cal.get(Calendar.HOUR_OF_DAY)
            return when (hr) {
                in 6..10 -> MODE_MORNING
                in 11..15 -> MODE_AQUA
                in 16..18 -> MODE_SUNSET
                in 19..21 -> MODE_PASTEL
                else -> MODE_COSMOS
            }
        }
        return if (sceneMap.containsKey(mode)) mode else SCENES.last().key
    }

    private fun blendColor(c1: Int, c2: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val a = (Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * t).toInt()
        val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t).toInt()
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t).toInt()
        val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t).toInt()
        return Color.argb(a, r, g, b)
    }

    private fun tintSubtleAccent(colors: IntArray, accent: Int, weight: Float = 0.14f): IntArray {
        return colors.mapIndexed { idx, col ->
            if (idx == 0) blendColor(col, accent, weight) else col
        }.toIntArray()
    }

    // Draws subtle weather-aware atmospheric glow over custom gallery photos.
    private class PhotoWeatherAuraView(ctx: Context, private val settings: AppSettings) : View(ctx) {
        private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(45, 200, 235, 255)
            strokeCap = Paint.Cap.ROUND
        }
        private val cal = Calendar.getInstance()
        private var cachedW = 0f
        private var cachedH = 0f
        private var cachedGlowCol = 0

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val wCode = settings.cachedWeatherCode
            val isRain = wCode in 51..67 || wCode in 80..99
            cal.timeInMillis = System.currentTimeMillis()
            val isDay = cal.get(Calendar.HOUR_OF_DAY) in 6..17

            val glowCol = when {
                isRain -> Color.argb(52, 65, 165, 225)
                isDay -> Color.argb(48, 255, 210, 110)
                else -> Color.argb(45, 110, 145, 245)
            }
            if (cachedW != w || cachedH != h || cachedGlowCol != glowCol) {
                cachedW = w
                cachedH = h
                cachedGlowCol = glowCol
                edgePaint.shader = RadialGradient(
                    w * 0.88f, h * 0.16f, w * 0.42f,
                    intArrayOf(glowCol, Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h, edgePaint)

            if (isRain) {
                rainPaint.strokeWidth = LayoutMetrics.dpF(context, 1.2f)
                for (i in 0 until 14) {
                    val rx = w * (0.72f + (i % 5) * 0.06f)
                    val ry = h * (0.06f + (i * 0.06f))
                    canvas.drawLine(rx, ry, rx - 8f, ry + 18f, rainPaint)
                }
            }
        }
    }

    // Multi-layered zero-allocation atmospheric canvas rendering all 6 unmistakable living TV scenes.
    private class DynamicCanvasView(
        ctx: Context,
        private val settings: AppSettings
    ) : View(ctx) {

        private val skyPaint = Paint(Paint.DITHER_FLAG)
        private val orb1Paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val orb2Paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val prevSkyPaint = Paint(Paint.DITHER_FLAG)
        private val layer1Paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val layer2Paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val layer3Paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val silhouettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val shimmerStripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            strokeCap = Paint.Cap.ROUND
        }
        private val ringAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)

        private val shaderMatrix1 = Matrix()
        private val shaderMatrix2 = Matrix()
        private val wavePath = Path()
        private val starPath = Path()
        private val ridgePath = Path()
        private val cal = Calendar.getInstance()
        private var flowAnim: ValueAnimator? = null
        private var transitionAnim: ValueAnimator? = null
        private var transitionAlpha = 0f
        private var phase = 0f
        private var parallaxY = 0f
        private val cacheRepo = LauncherCacheRepository.getInstance(ctx)
        private var activeEffectiveMode = resolveEffectiveMode(ctx, settings, cal)
        private var lastCalculatedMinute = -1
        private var lastPersistedCacheKey = ""

        private data class Particle(
            val xRatio: Float,
            val yRatio: Float,
            val sizePx: Float,
            val speed: Float,
            val offset: Float,
            val hueTint: Int
        )

        private val starPalette = intArrayOf(
            Color.rgb(255, 255, 255),
            Color.rgb(195, 232, 255),
            Color.rgb(255, 228, 188),
            Color.rgb(218, 198, 255)
        )

        private val particles = List(58) { i ->
            val rnd = Random(i * 997 + 17)
            val d = resources.displayMetrics.density
            Particle(
                0.02f + rnd.nextFloat() * 0.96f,
                0.02f + rnd.nextFloat() * 0.92f,
                (1.4f + rnd.nextFloat() * 3.2f) * d,
                0.8f + rnd.nextFloat() * 2.4f,
                rnd.nextFloat() * 12f,
                starPalette[i % starPalette.size]
            )
        }

        fun updateConfig() {
            val nextEffective = resolveEffectiveMode(context, settings, cal)
            val modeChanged = nextEffective != activeEffectiveMode
            lastCalculatedMinute = -1

            if (modeChanged && width > 0 && height > 0) {
                prevSkyPaint.shader = skyPaint.shader
                activeEffectiveMode = nextEffective
                buildShaders(width, height)
                startSmoothCrossFade()
            } else {
                activeEffectiveMode = nextEffective
                buildShaders(width, height)
                invalidate()
            }
        }

        private fun startSmoothCrossFade() {
            transitionAnim?.cancel()
            transitionAlpha = 1f
            transitionAnim = ValueAnimator.ofFloat(1f, 0f).apply {
                duration = 950L
                addUpdateListener {
                    transitionAlpha = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun setParallaxShift(shift: Float) {
            if (parallaxY != shift) {
                parallaxY = shift
                invalidate()
            }
        }

        private var startTimeMs = SystemClock.uptimeMillis()
        private var isTickerRunning = false
        private val frameTicker = object : Runnable {
            override fun run() {
                if (!isTickerRunning || !isAttachedToWindow || windowVisibility != View.VISIBLE) {
                    isTickerRunning = false
                    return
                }
                val elapsedSec = (SystemClock.uptimeMillis() - startTimeMs) / 1000f
                phase = elapsedSec * 0.72f
                val mode = settings.liveWallpaperMode
                if (mode == MODE_SMART || mode == MODE_AUTO_TIME) {
                    cal.timeInMillis = System.currentTimeMillis()
                    val curMin = cal.get(Calendar.MINUTE)
                    if (curMin != lastCalculatedMinute) {
                        lastCalculatedMinute = curMin
                        val newEff = resolveEffectiveMode(context, settings, cal)
                        if (newEff != activeEffectiveMode) {
                            activeEffectiveMode = newEff
                            buildShaders(width, height)
                            val (avgCol, peakCol) = computeSceneTelemetry(getScene(activeEffectiveMode), settings.accentColor)
                            publishBackdropTelemetry(avgCol, peakCol, settings, this@DynamicCanvasView)
                        }
                    }
                }
                invalidate()
                postOnAnimation(this)
            }
        }

        private fun ensureFlowAnimRunning() {
            if (isTickerRunning) return
            if (isAttachedToWindow && windowVisibility == View.VISIBLE) {
                isTickerRunning = true
                postOnAnimation(frameTicker)
            }
        }

        private fun stopFlowTicker() {
            isTickerRunning = false
            removeCallbacks(frameTicker)
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            startTimeMs = SystemClock.uptimeMillis()
            ensureFlowAnimRunning()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w <= 0 || h <= 0) return
            lastCalculatedMinute = -1
            activeEffectiveMode = resolveEffectiveMode(context, settings, cal)
            buildShaders(w, h)
            ensureFlowAnimRunning()
        }

        override fun onWindowVisibilityChanged(visibility: Int) {
            super.onWindowVisibilityChanged(visibility)
            if (visibility == View.VISIBLE && width > 0 && height > 0) {
                ensureFlowAnimRunning()
            } else {
                stopFlowTicker()
            }
        }

        // Pre-builds crisp scene shaders and cached skyline/ridge paths once per size or mode change.
        private fun buildShaders(w: Int, h: Int) {
            if (w <= 0 || h <= 0) return
            val wf = w.toFloat()
            val hf = h.toFloat()
            val requestedMode = settings.liveWallpaperMode
            val accentColor = settings.accentColor
            val spec = getScene(activeEffectiveMode)
            val (avgCol, peakCol) = computeSceneTelemetry(spec, accentColor)
            Themes.updateVisualTelemetry(avgCol, peakCol, accentColor)
            val cacheKey = cacheRepo.buildBackdropKey(requestedMode, activeEffectiveMode, accentColor, null)

            val activeSky = spec.skyColors
            skyPaint.shader = LinearGradient(
                0f, 0f, wf * 0.25f, hf, activeSky,
                floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
            )

            // Keep ambient corner orbs soft so scenic silhouettes and particles pop cleanly without haze washout.
            val orb1Colors = tintSubtleAccent(spec.primaryGlowColors, accentColor, 0.14f)
            val orb2Colors = tintSubtleAccent(spec.secondaryGlowColors, accentColor, 0.14f)
            orb1Paint.alpha = 115
            orb2Paint.alpha = 105

            val orb1X = if (spec.renderStyle == "eclipse") wf * 0.62f else wf * 0.22f
            val orb1Y = if (spec.renderStyle == "eclipse") hf * 0.24f else hf * 0.22f
            orb1Paint.shader = RadialGradient(
                orb1X, orb1Y, wf * 0.56f,
                orb1Colors, null, Shader.TileMode.CLAMP
            )
            orb2Paint.shader = RadialGradient(
                wf * 0.82f, hf * 0.78f, wf * 0.52f,
                orb2Colors, null, Shader.TileMode.CLAMP
            )

            if (cacheKey != lastPersistedCacheKey) {
                lastPersistedCacheKey = cacheKey
                cacheRepo.cacheBackdropConfigAsync(
                    BackgroundConfigEntity(
                        cacheKey = cacheKey,
                        requestedMode = requestedMode,
                        effectiveMode = activeEffectiveMode,
                        renderStyle = spec.renderStyle,
                        skyColor0 = activeSky.getOrElse(0) { Color.BLACK },
                        skyColor1 = activeSky.getOrElse(1) { Color.BLACK },
                        skyColor2 = activeSky.getOrElse(2) { Color.BLACK },
                        primaryGlow0 = orb1Colors.getOrElse(0) { Color.TRANSPARENT },
                        primaryGlow1 = orb1Colors.getOrElse(1) { Color.TRANSPARENT },
                        primaryGlow2 = orb1Colors.getOrElse(2) { Color.TRANSPARENT },
                        secondaryGlow0 = orb2Colors.getOrElse(0) { Color.TRANSPARENT },
                        secondaryGlow1 = orb2Colors.getOrElse(1) { Color.TRANSPARENT },
                        secondaryGlow2 = orb2Colors.getOrElse(2) { Color.TRANSPARENT },
                        accentColor = accentColor,
                        weatherCode = settings.cachedWeatherCode,
                        customPhotoUri = null,
                        wpScaleMode = settings.wpScaleMode,
                        wpZoom = settings.wpZoom,
                        wpOffsetX = settings.wpOffsetX,
                        wpOffsetY = settings.wpOffsetY,
                        photoWeatherAura = settings.photoWeatherAura,
                        sampledWidth = w,
                        sampledHeight = h,
                        inSampleSize = 1,
                        isActive = true,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }

            vignettePaint.shader = RadialGradient(
                wf * 0.5f, hf * 0.5f, wf * 0.86f,
                intArrayOf(Color.TRANSPARENT, Color.argb(120, 2, 6, 14)),
                floatArrayOf(0.55f, 1f),
                Shader.TileMode.CLAMP
            )

            ridgePath.reset()
            when (spec.renderStyle) {
                "aurora" -> {
                    layer1Paint.shader = LinearGradient(
                        0f, hf * 0.08f, 0f, hf * 0.62f,
                        intArrayOf(Color.TRANSPARENT, Color.argb(175, 36, 250, 185), Color.argb(72, 48, 178, 255), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.34f, 0.72f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    layer2Paint.shader = LinearGradient(
                        0f, hf * 0.16f, 0f, hf * 0.70f,
                        intArrayOf(Color.TRANSPARENT, Color.argb(150, 152, 82, 255), Color.argb(56, 38, 232, 212), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.38f, 0.74f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    layer3Paint.shader = LinearGradient(
                        0f, hf * 0.78f, 0f, hf,
                        intArrayOf(Color.argb(40, 28, 210, 178), Color.argb(155, 6, 18, 42)),
                        null, Shader.TileMode.CLAMP
                    )
                    // Build crisp northern mountain silhouette along the lower horizon.
                    silhouettePaint.color = Color.argb(235, 6, 14, 30)
                    ridgePath.moveTo(0f, hf * 0.84f)
                    ridgePath.lineTo(wf * 0.14f, hf * 0.71f)
                    ridgePath.lineTo(wf * 0.28f, hf * 0.79f)
                    ridgePath.lineTo(wf * 0.44f, hf * 0.68f)
                    ridgePath.lineTo(wf * 0.60f, hf * 0.77f)
                    ridgePath.lineTo(wf * 0.78f, hf * 0.66f)
                    ridgePath.lineTo(wf * 0.92f, hf * 0.76f)
                    ridgePath.lineTo(wf, hf * 0.72f)
                    ridgePath.lineTo(wf, hf)
                    ridgePath.lineTo(0f, hf)
                    ridgePath.close()
                }
                "nebula" -> {
                    layer1Paint.shader = SweepGradient(
                        wf * 0.56f, hf * 0.44f,
                        intArrayOf(
                            Color.TRANSPARENT, Color.argb(135, 238, 64, 192), Color.TRANSPARENT,
                            Color.argb(145, 42, 208, 255), Color.argb(115, 142, 68, 250), Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.18f, 0.40f, 0.60f, 0.82f, 1f)
                    )
                    layer2Paint.shader = RadialGradient(
                        wf * 0.56f, hf * 0.44f, wf * 0.34f,
                        intArrayOf(Color.argb(175, 255, 224, 255), Color.argb(115, 178, 72, 255), Color.argb(42, 36, 192, 245), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.22f, 0.60f, 1f), Shader.TileMode.CLAMP
                    )
                    layer3Paint.shader = LinearGradient(
                        0f, hf * 0.14f, wf, hf * 0.86f,
                        intArrayOf(Color.TRANSPARENT, Color.argb(95, 228, 68, 190), Color.argb(95, 58, 188, 255), Color.TRANSPARENT),
                        floatArrayOf(0.05f, 0.36f, 0.68f, 0.95f),
                        Shader.TileMode.CLAMP
                    )
                }
                "horizon" -> {
                    val horizonY = hf * 0.60f
                    layer1Paint.shader = RadialGradient(
                        wf * 0.62f, horizonY, wf * 0.30f,
                        intArrayOf(Color.argb(245, 255, 245, 178), Color.argb(185, 255, 165, 72), Color.argb(68, 232, 62, 92), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.24f, 0.58f, 1f), Shader.TileMode.CLAMP
                    )
                    layer2Paint.shader = LinearGradient(
                        0f, horizonY, 0f, hf,
                        intArrayOf(Color.argb(175, 248, 138, 68), Color.argb(205, 54, 18, 62), Color.argb(235, 14, 10, 32)),
                        floatArrayOf(0f, 0.38f, 1f), Shader.TileMode.CLAMP
                    )
                    layer3Paint.shader = LinearGradient(
                        wf * 0.38f, horizonY, wf * 0.86f, horizonY,
                        intArrayOf(Color.TRANSPARENT, Color.argb(165, 255, 222, 128), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                }
                "abyssal" -> {
                    layer1Paint.shader = LinearGradient(
                        0f, 0f, 0f, hf * 0.92f,
                        intArrayOf(Color.argb(105, 108, 252, 238), Color.argb(38, 42, 204, 242), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
                    )
                    layer2Paint.shader = LinearGradient(
                        0f, 0f, 0f, hf * 0.24f,
                        intArrayOf(Color.argb(145, 142, 252, 248), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                    layer3Paint.shader = RadialGradient(
                        wf * 0.5f, hf * 0.98f, wf * 0.64f,
                        intArrayOf(Color.argb(110, 24, 232, 205), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                }
                "rain" -> {
                    layer1Paint.shader = LinearGradient(
                        0f, 0f, 0f, hf * 0.44f,
                        intArrayOf(Color.argb(215, 8, 16, 32), Color.argb(155, 20, 44, 72), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.56f, 1f), Shader.TileMode.CLAMP
                    )
                    layer2Paint.shader = RadialGradient(
                        wf * 0.68f, hf * 0.16f, wf * 0.55f,
                        intArrayOf(Color.argb(175, 210, 242, 255), Color.argb(65, 118, 192, 245), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.48f, 1f), Shader.TileMode.CLAMP
                    )
                    layer3Paint.shader = LinearGradient(
                        0f, hf * 0.68f, 0f, hf,
                        intArrayOf(Color.TRANSPARENT, Color.argb(115, 48, 118, 168)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                "eclipse" -> {
                    val moonX = wf * 0.62f
                    val moonY = hf * 0.24f
                    val moonR = 32f * resources.displayMetrics.density
                    silhouettePaint.color = Color.rgb(6, 10, 24)
                    layer1Paint.shader = SweepGradient(
                        moonX, moonY,
                        intArrayOf(
                            Color.argb(245, 255, 224, 128), Color.argb(95, 118, 188, 255),
                            Color.argb(235, 255, 188, 92), Color.argb(115, 168, 128, 255),
                            Color.argb(245, 255, 224, 128)
                        ),
                        null
                    )
                    layer2Paint.shader = RadialGradient(
                        moonX, moonY, moonR * 3.8f,
                        intArrayOf(Color.argb(195, 255, 232, 148), Color.argb(85, 122, 188, 255), Color.TRANSPARENT),
                        floatArrayOf(0.24f, 0.52f, 1f), Shader.TileMode.CLAMP
                    )
                    layer3Paint.shader = LinearGradient(
                        moonX - moonR * 1.15f, moonY - moonR * 1.15f, moonX + moonR * 0.9f, moonY + moonR * 0.9f,
                        intArrayOf(Color.argb(220, 255, 244, 210), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.45f), Shader.TileMode.CLAMP
                    )
                }
            }
        }

        // Draws multi-layered atmospheric visuals with zero per-frame allocations.
        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            canvas.drawRect(0f, 0f, w, h, skyPaint)
            if (transitionAlpha > 0.01f && prevSkyPaint.shader != null) {
                prevSkyPaint.alpha = (transitionAlpha * 255).toInt()
                canvas.drawRect(0f, 0f, w, h, prevSkyPaint)
            }

            val driftX = sin(phase) * w * 0.036f
            val driftY = cos(phase * 0.8f) * h * 0.024f
            canvas.save()
            canvas.translate(driftX, driftY - parallaxY * 0.3f)
            canvas.drawRect(-w * 0.1f, -h * 0.1f, w * 1.1f, h * 1.1f, orb1Paint)
            canvas.restore()

            canvas.save()
            canvas.translate(-driftX * 0.8f, -driftY * 0.8f)
            canvas.drawRect(-w * 0.1f, -h * 0.1f, w * 1.1f, h * 1.1f, orb2Paint)
            canvas.restore()

            val spec = getScene(activeEffectiveMode)
            when (spec.renderStyle) {
                "aurora" -> drawAuroraCurtains(canvas, w, h)
                "nebula" -> drawNebulaClouds(canvas, w, h)
                "horizon" -> drawGoldenHorizon(canvas, w, h)
                "abyssal" -> drawAbyssalLightRays(canvas, w, h)
                "eclipse" -> drawRoyalEclipse(canvas, w, h)
                "rain" -> drawMonsoonMist(canvas, w, h)
            }

            drawAmbientParticles(canvas, w, h, spec.renderStyle)
            canvas.drawRect(0f, 0f, w, h, vignettePaint)
        }

        // Draws crisp stars, water shimmer motes, rising bubbles, or 2-depth rain streaks.
        private fun drawAmbientParticles(canvas: Canvas, w: Float, h: Float, style: String) {
            for (s in particles) {
                val wave = sin(phase * s.speed + s.offset) * cos(phase * s.speed * 0.6f + s.offset)
                val pulse = 0.30f + 0.70f * abs(wave)
                val sx = s.xRatio * w
                val sy = s.yRatio * h - parallaxY * 0.25f
                val r = s.sizePx * (0.5f + 0.5f * pulse)

                when (style) {
                    "eclipse", "aurora", "nebula" -> {
                        if (style == "aurora" && s.yRatio > 0.72f) continue
                        particlePaint.color = LayoutMetrics.withAlpha(s.hueTint, (pulse * 235).toInt())
                        starPath.reset()
                        val inner = r * 0.22f
                        starPath.moveTo(sx, sy - r)
                        starPath.lineTo(sx + inner, sy - inner)
                        starPath.lineTo(sx + r, sy)
                        starPath.lineTo(sx + inner, sy + inner)
                        starPath.lineTo(sx, sy + r)
                        starPath.lineTo(sx - inner, sy + inner)
                        starPath.lineTo(sx - r, sy)
                        starPath.lineTo(sx - inner, sy - inner)
                        starPath.close()
                        canvas.drawPath(starPath, particlePaint)
                    }
                    "rain" -> {
                        val dropY = ((s.yRatio + (phase * 0.52f * s.speed)) % 1.0f) * h
                        val isFront = s.speed > 1.85f
                        particlePaint.strokeWidth = LayoutMetrics.dpF(context, if (isFront) 1.7f else 1.0f)
                        particlePaint.color = Color.argb(if (isFront) 160 else 86, 198, 238, 255)
                        canvas.drawLine(sx, dropY, sx - 10f, dropY + if (isFront) 28f else 17f, particlePaint)
                    }
                    "abyssal" -> {
                        val riseY = (1f - ((s.yRatio + (phase * 0.14f * s.speed)) % 1.0f)) * h
                        particlePaint.color = Color.argb((pulse * 155).toInt(), 138, 252, 240)
                        canvas.drawCircle(sx + sin(phase * 1.3f + s.offset) * 14f, riseY, r * 0.9f, particlePaint)
                    }
                    else -> {
                        particlePaint.color = Color.argb((pulse * 105).toInt(), 255, 226, 178)
                        canvas.drawCircle(sx + cos(phase + s.offset) * 6f, sy, r * 0.68f, particlePaint)
                    }
                }
            }
        }

        // Flowing dual aurora borealis curtains with alpine ridge silhouette and glacial lake shimmer.
        private fun drawAuroraCurtains(canvas: Canvas, w: Float, h: Float) {
            drawWaveRibbon(canvas, w, h, baseRatio = 0.16f, ampRatio = 0.072f, freq = 6.28f, speed = 1.35f, idx = 0, paint = layer1Paint)
            drawWaveRibbon(canvas, w, h, baseRatio = 0.29f, ampRatio = 0.062f, freq = 7.85f, speed = 1.75f, idx = 2, paint = layer2Paint)
            canvas.drawPath(ridgePath, silhouettePaint)
            canvas.drawRect(0f, h * 0.78f, w, h, layer3Paint)
        }

        private fun drawWaveRibbon(
            canvas: Canvas, w: Float, h: Float,
            baseRatio: Float, ampRatio: Float, freq: Float, speed: Float, idx: Int, paint: Paint
        ) {
            val baseY = h * baseRatio - parallaxY * 0.25f
            wavePath.reset()
            wavePath.moveTo(0f, baseY)
            var x = 0f
            val step = w / 16f
            while (x <= w + step) {
                val yOff = sin((x / w) * freq + phase * speed + idx) * h * ampRatio
                wavePath.lineTo(x, baseY + yOff)
                x += step
            }
            wavePath.lineTo(w, baseY + h * 0.36f)
            wavePath.lineTo(0f, baseY + h * 0.36f)
            wavePath.close()
            shaderMatrix1.setTranslate(0f, sin(phase + idx) * h * 0.028f)
            paint.shader?.setLocalMatrix(shaderMatrix1)
            canvas.drawPath(wavePath, paint)
        }

        // Swirling galactic nebula spiral + glowing star-core + diagonal cosmic dust bands.
        private fun drawNebulaClouds(canvas: Canvas, w: Float, h: Float) {
            val deg = (phase * 180f / Math.PI.toFloat())
            shaderMatrix1.setRotate(deg, w * 0.56f, h * 0.44f)
            layer1Paint.shader?.setLocalMatrix(shaderMatrix1)
            canvas.drawRect(0f, 0f, w, h, layer1Paint)

            canvas.save()
            canvas.translate(sin(phase * 0.75f) * 26f, cos(phase * 0.55f) * 18f)
            canvas.drawCircle(w * 0.56f, h * 0.44f, w * 0.34f, layer2Paint)
            canvas.drawRect(-w * 0.05f, -h * 0.05f, w * 1.05f, h * 1.05f, layer3Paint)
            canvas.restore()
        }

        // Radiant low horizon solar disc, dusk ocean plane, and shimmering golden sun-path ripples.
        private fun drawGoldenHorizon(canvas: Canvas, w: Float, h: Float) {
            val horizonY = h * 0.60f - parallaxY * 0.2f
            val sunX = w * 0.62f
            canvas.drawCircle(sunX, horizonY, w * 0.30f, layer1Paint)
            canvas.drawRect(0f, horizonY, w, h, layer2Paint)
            canvas.drawRect(w * 0.32f, horizonY - 2f, w * 0.92f, horizonY + 3f, layer3Paint)

            shimmerStripPaint.color = Color.argb(120, 255, 228, 148)
            for (i in 0 until 8) {
                val ry = horizonY + h * (0.025f + i * 0.044f)
                val halfSpan = w * (0.15f - i * 0.015f) + sin(phase * 1.7f + i) * w * 0.025f
                val cxShift = sunX + cos(phase * 1.2f + i * 0.7f) * w * 0.014f
                shimmerStripPaint.strokeWidth = LayoutMetrics.dpF(context, 2.8f - i * 0.25f)
                shimmerStripPaint.alpha = (135 - i * 13).coerceAtLeast(28)
                canvas.drawLine(cxShift - halfSpan, ry, cxShift + halfSpan, ry, shimmerStripPaint)
            }
        }

        // Volumetric swaying underwater sunbeams + rippling surface caustics + seabed glow.
        private fun drawAbyssalLightRays(canvas: Canvas, w: Float, h: Float) {
            canvas.drawRect(0f, 0f, w, h * 0.24f, layer2Paint)
            for (i in 0 until 5) {
                val topX = w * (0.14f + i * 0.18f) + sin(phase + i * 0.9f) * 30f
                wavePath.reset()
                wavePath.moveTo(topX - w * 0.024f, 0f)
                wavePath.lineTo(topX + w * 0.036f, 0f)
                wavePath.lineTo(topX + w * 0.16f, h)
                wavePath.lineTo(topX - w * 0.055f, h)
                wavePath.close()
                layer1Paint.alpha = (150 + sin(phase * 1.4f + i) * 75).toInt().coerceIn(85, 235)
                canvas.drawPath(wavePath, layer1Paint)
            }
            canvas.drawRect(0f, h * 0.56f, w, h, layer3Paint)
        }

        // Dramatic eclipsed dark lunar disc with rotating solar corona ring & outer halo.
        private fun drawRoyalEclipse(canvas: Canvas, w: Float, h: Float) {
            val moonX = w * 0.62f
            val moonY = h * 0.24f - parallaxY * 0.35f
            val moonR = 32f * resources.displayMetrics.density

            shaderMatrix2.setRotate(phase * 57.2958f, moonX, moonY)
            layer1Paint.shader?.setLocalMatrix(shaderMatrix2)
            canvas.drawCircle(moonX, moonY, moonR * 3.8f, layer2Paint)

            ringAccentPaint.shader = layer1Paint.shader
            ringAccentPaint.strokeWidth = LayoutMetrics.dpF(context, 4.8f)
            ringAccentPaint.alpha = 185
            canvas.drawCircle(moonX, moonY, moonR * 1.14f + sin(phase * 1.4f) * 2.5f, ringAccentPaint)

            ringAccentPaint.strokeWidth = LayoutMetrics.dpF(context, 1.8f)
            ringAccentPaint.alpha = 240
            canvas.drawCircle(moonX, moonY, moonR * 1.44f, ringAccentPaint)
            ringAccentPaint.shader = null

            canvas.drawCircle(moonX, moonY, moonR, silhouettePaint)
            canvas.drawCircle(moonX - moonR * 0.04f, moonY - moonR * 0.04f, moonR * 0.98f, layer3Paint)
        }

        // Drifting storm cloud bank + smooth sheet-lightning pulse + ground mist.
        private fun drawMonsoonMist(canvas: Canvas, w: Float, h: Float) {
            shaderMatrix1.setTranslate(sin(phase * 0.6f) * w * 0.12f, 0f)
            layer1Paint.shader?.setLocalMatrix(shaderMatrix1)
            canvas.drawRect(0f, 0f, w, h * 0.44f, layer1Paint)
            canvas.drawRect(0f, h * 0.68f, w, h, layer3Paint)

            val flashPulse = sin(phase * 3.2f)
            if (flashPulse > 0.92f) {
                val strength = ((flashPulse - 0.92f) / 0.08f).coerceIn(0f, 1f)
                layer2Paint.alpha = (strength * 155).toInt()
                canvas.drawRect(0f, 0f, w, h, layer2Paint)
            }
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            stopFlowTicker()
            flowAnim?.cancel()
            transitionAnim?.cancel()
            flowAnim = null
            transitionAnim = null
        }
    }
}
