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
import android.view.View
import android.view.animation.LinearInterpolator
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

    // Detaches and recycles any previously loaded wallpaper bitmap before applying a new backdrop.
    private fun releasePreviousWallpaper() {
        activeWallpaperView?.get()?.setImageDrawable(null)
        activeWallpaperView = null
        activeWallpaperBitmap?.let { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        activeWallpaperBitmap = null
    }

    // Applies either a sampled user gallery image or the live animated canvas backdrop.
    fun apply(ctx: Context, root: FrameLayout, settings: AppSettings) {
        releasePreviousWallpaper()
        activePhotoAuraView = null
        activeCanvasView = null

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
            root.background = null
            val canvasView = DynamicCanvasView(ctx, settings)
            root.addView(canvasView, 0, FrameLayout.LayoutParams(-1, -1))
            activeCanvasView = WeakReference(canvasView)
        }
    }

    // Decodes a sampled RGB_565 bitmap scaled to display size using Room-cached sample bounds to cut RAM and I/O.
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
            activeCanvasView?.get()?.updateConfig()
        } else {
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
                in 11..15 -> MODE_PASTEL
                in 16..18 -> MODE_SUNSET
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

    private fun tintWithAccent(colors: IntArray, accent: Int): IntArray {
        return colors.mapIndexed { idx, col ->
            if (idx == 0) blendColor(col, accent, 0.24f) else col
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

    // Multi-layered zero-allocation atmospheric canvas rendering all 6 living TV scenes.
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
        private val shimmerStripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            strokeCap = Paint.Cap.ROUND
        }
        private val moonDiscPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val moonHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val craterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(36, 165, 185, 225) }
        private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)

        private val shaderMatrix1 = Matrix()
        private val shaderMatrix2 = Matrix()
        private val wavePath = Path()
        private val starPath = Path()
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

        private val particles = List(54) { i ->
            val rnd = Random(i * 997 + 17)
            val d = resources.displayMetrics.density
            Particle(
                0.02f + rnd.nextFloat() * 0.96f,
                0.02f + rnd.nextFloat() * 0.92f,
                (1.5f + rnd.nextFloat() * 3.5f) * d,
                0.8f + rnd.nextFloat() * 2.5f,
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
                duration = 1400L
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

        private fun ensureFlowAnimRunning() {
            if (flowAnim?.isRunning == true) return
            if (flowAnim?.isPaused == true) {
                flowAnim?.resume()
                return
            }
            flowAnim?.cancel()
            flowAnim = ValueAnimator.ofFloat(0f, 6.28318f).apply {
                duration = 24000L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    phase = it.animatedValue as Float
                    val mode = settings.liveWallpaperMode
                    if (mode == MODE_SMART || mode == MODE_AUTO_TIME) {
                        cal.timeInMillis = System.currentTimeMillis()
                        val curMin = cal.get(Calendar.MINUTE)
                        if (curMin != lastCalculatedMinute) {
                            lastCalculatedMinute = curMin
                            activeEffectiveMode = resolveEffectiveMode(context, settings, cal)
                            buildShaders(width, height)
                        }
                    }
                    invalidate()
                }
                start()
            }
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
                flowAnim?.pause()
            }
        }

        private fun getAutoSkyPalette(): IntArray {
            cal.timeInMillis = System.currentTimeMillis()
            val totalMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            lastCalculatedMinute = cal.get(Calendar.MINUTE)

            val morning = getScene(MODE_MORNING).skyColors
            val pastel = getScene(MODE_PASTEL).skyColors
            val sunset = getScene(MODE_SUNSET).skyColors
            val night = getScene(MODE_COSMOS).skyColors

            val (from, to, ratio) = when {
                totalMins in 300..419 -> Triple(night, morning, (totalMins - 300) / 120f)
                totalMins in 420..659 -> Triple(morning, pastel, (totalMins - 420) / 240f)
                totalMins in 660..959 -> Triple(pastel, sunset, (totalMins - 660) / 300f)
                totalMins in 960..1139 -> Triple(sunset, night, (totalMins - 960) / 180f)
                else -> Triple(night, night, 0f)
            }
            return intArrayOf(
                blendColor(from[0], to[0], ratio),
                blendColor(from[1], to[1], ratio),
                blendColor(from[2], to[2], ratio)
            )
        }

        // Pre-builds all scene-specific layer shaders once per size/config change so onDraw allocates nothing.
        private fun buildShaders(w: Int, h: Int) {
            if (w <= 0 || h <= 0) return
            val wf = w.toFloat()
            val hf = h.toFloat()
            val requestedMode = settings.liveWallpaperMode
            val accentColor = settings.accentColor
            val isAuto = requestedMode == MODE_SMART || requestedMode == MODE_AUTO_TIME
            val spec = getScene(activeEffectiveMode)
            val cacheKey = cacheRepo.buildBackdropKey(requestedMode, activeEffectiveMode, accentColor, null)
            val cachedConfig = cacheRepo.getCachedBackdropFast(cacheKey)

            val activeSky = if (isAuto && spec.renderStyle != "rain" && spec.renderStyle != "abyssal") {
                getAutoSkyPalette()
            } else if (cachedConfig != null && cachedConfig.renderStyle == spec.renderStyle) {
                cachedConfig.skyColorsArray()
            } else {
                spec.skyColors
            }
            skyPaint.shader = LinearGradient(
                0f, 0f, wf * 0.35f, hf, activeSky,
                floatArrayOf(0f, 0.54f, 1f), Shader.TileMode.CLAMP
            )

            val orb1Colors = cachedConfig?.takeIf { it.accentColor == accentColor }?.primaryGlowArray()
                ?: tintWithAccent(spec.primaryGlowColors, accentColor)
            val orb2Colors = cachedConfig?.takeIf { it.accentColor == accentColor }?.secondaryGlowArray()
                ?: tintWithAccent(spec.secondaryGlowColors, accentColor)

            val orb1X = if (spec.renderStyle == "eclipse") wf * 0.54f else wf * 0.26f
            val orb1Y = if (spec.renderStyle == "eclipse") hf * 0.18f else hf * 0.24f
            orb1Paint.shader = RadialGradient(
                orb1X, orb1Y, wf * 0.64f,
                orb1Colors, null, Shader.TileMode.CLAMP
            )
            orb2Paint.shader = RadialGradient(
                wf * 0.80f, hf * 0.78f, wf * 0.60f,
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
                wf * 0.5f, hf * 0.5f, wf * 0.82f,
                intArrayOf(Color.TRANSPARENT, Color.argb(105, 4, 8, 18)),
                floatArrayOf(0.54f, 1f),
                Shader.TileMode.CLAMP
            )

            when (spec.renderStyle) {
                "aurora" -> {
                    layer1Paint.shader = LinearGradient(
                        0f, hf * 0.10f, 0f, hf * 0.56f,
                        intArrayOf(Color.TRANSPARENT, Color.argb(115, 42, 248, 188), Color.argb(48, 62, 178, 255), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.36f, 0.72f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    layer2Paint.shader = LinearGradient(
                        0f, hf * 0.22f, 0f, hf * 0.68f,
                        intArrayOf(Color.TRANSPARENT, Color.argb(95, 142, 84, 255), Color.argb(38, 48, 238, 212), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.38f, 0.75f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    layer3Paint.shader = LinearGradient(
                        0f, hf * 0.72f, 0f, hf,
                        intArrayOf(Color.TRANSPARENT, Color.argb(65, 38, 218, 188)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                "nebula" -> {
                    layer1Paint.shader = SweepGradient(
                        wf * 0.48f, hf * 0.45f,
                        intArrayOf(
                            Color.TRANSPARENT, Color.argb(85, 224, 68, 185), Color.TRANSPARENT,
                            Color.argb(92, 54, 198, 248), Color.argb(65, 148, 72, 245), Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.20f, 0.42f, 0.62f, 0.82f, 1f)
                    )
                    layer2Paint.shader = RadialGradient(
                        wf * 0.48f, hf * 0.45f, wf * 0.44f,
                        intArrayOf(Color.argb(120, 178, 86, 255), Color.argb(48, 48, 198, 245), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
                    )
                    layer3Paint.shader = LinearGradient(
                        0f, hf * 0.12f, wf, hf * 0.88f,
                        intArrayOf(Color.TRANSPARENT, Color.argb(72, 224, 72, 185), Color.argb(78, 68, 185, 248), Color.TRANSPARENT),
                        floatArrayOf(0.06f, 0.38f, 0.68f, 0.94f),
                        Shader.TileMode.CLAMP
                    )
                }
                "horizon" -> {
                    val horizonY = hf * 0.62f
                    layer1Paint.shader = RadialGradient(
                        wf * 0.56f, horizonY, wf * 0.34f,
                        intArrayOf(Color.argb(225, 255, 232, 138), Color.argb(135, 255, 148, 72), Color.argb(52, 228, 68, 92), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.28f, 0.62f, 1f), Shader.TileMode.CLAMP
                    )
                    layer2Paint.shader = LinearGradient(
                        0f, horizonY, 0f, hf,
                        intArrayOf(Color.argb(135, 248, 138, 68), Color.argb(165, 62, 24, 68), Color.argb(185, 18, 12, 38)),
                        floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP
                    )
                    layer3Paint.shader = LinearGradient(
                        wf * 0.36f, horizonY, wf * 0.76f, horizonY,
                        intArrayOf(Color.TRANSPARENT, Color.argb(115, 255, 212, 118), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                }
                "abyssal" -> {
                    layer1Paint.shader = LinearGradient(
                        0f, 0f, 0f, hf * 0.88f,
                        intArrayOf(Color.argb(72, 98, 248, 232), Color.argb(26, 48, 198, 235), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.48f, 1f), Shader.TileMode.CLAMP
                    )
                    layer2Paint.shader = LinearGradient(
                        0f, 0f, 0f, hf * 0.32f,
                        intArrayOf(Color.argb(95, 125, 248, 242), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                    layer3Paint.shader = RadialGradient(
                        wf * 0.5f, hf * 0.96f, wf * 0.58f,
                        intArrayOf(Color.argb(75, 28, 224, 198), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                }
                "rain" -> {
                    layer1Paint.shader = RadialGradient(
                        wf * 0.34f, hf * 0.16f, wf * 0.52f,
                        intArrayOf(Color.argb(72, 118, 188, 235), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                    layer2Paint.shader = RadialGradient(
                        wf * 0.68f, hf * 0.18f, wf * 0.48f,
                        intArrayOf(Color.argb(125, 195, 232, 255), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                    layer3Paint.shader = LinearGradient(
                        0f, hf * 0.72f, 0f, hf,
                        intArrayOf(Color.TRANSPARENT, Color.argb(78, 52, 128, 178)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                "eclipse" -> {
                    val moonX = wf * 0.54f
                    val moonY = hf * 0.18f
                    val moonR = 26f * resources.displayMetrics.density
                    moonDiscPaint.shader = RadialGradient(
                        moonX - moonR * 0.22f, moonY - moonR * 0.22f, moonR * 1.25f,
                        intArrayOf(Color.rgb(255, 253, 242), Color.rgb(214, 228, 255), Color.rgb(168, 188, 228)),
                        null, Shader.TileMode.CLAMP
                    )
                    layer1Paint.shader = SweepGradient(
                        moonX, moonY,
                        intArrayOf(
                            Color.argb(185, 255, 212, 112), Color.argb(55, 118, 188, 255),
                            Color.argb(175, 255, 186, 98), Color.argb(65, 168, 128, 255),
                            Color.argb(185, 255, 212, 112)
                        ),
                        null
                    )
                    layer2Paint.shader = RadialGradient(
                        moonX, moonY, moonR * 3.8f,
                        intArrayOf(Color.argb(135, 255, 228, 152), Color.argb(48, 125, 188, 255), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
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

            val driftX = sin(phase) * w * 0.038f
            val driftY = cos(phase * 0.8f) * h * 0.026f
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

        // Draws ambient stars, water shimmer motes, rising bubbles, or multi-depth rain streaks.
        private fun drawAmbientParticles(canvas: Canvas, w: Float, h: Float, style: String) {
            for (s in particles) {
                val wave = sin(phase * s.speed + s.offset) * cos(phase * s.speed * 0.6f + s.offset)
                val pulse = 0.30f + 0.70f * abs(wave)
                val sx = s.xRatio * w
                val sy = s.yRatio * h - parallaxY * 0.25f
                val r = s.sizePx * (0.5f + 0.5f * pulse)

                when (style) {
                    "eclipse", "aurora", "nebula" -> {
                        particlePaint.color = LayoutMetrics.withAlpha(s.hueTint, (pulse * 225).toInt())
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
                        val dropY = ((s.yRatio + (phase * 0.18f * s.speed)) % 1.0f) * h
                        val isFront = s.speed > 2.0f
                        particlePaint.strokeWidth = LayoutMetrics.dpF(context, if (isFront) 1.5f else 0.9f)
                        particlePaint.color = Color.argb(if (isFront) 115 else 58, 195, 235, 255)
                        canvas.drawLine(sx, dropY, sx - 6.5f, dropY + if (isFront) 22f else 14f, particlePaint)
                    }
                    "abyssal" -> {
                        val riseY = ((1f - s.yRatio + (phase * 0.045f * s.speed)) % 1.0f) * h
                        particlePaint.color = Color.argb((pulse * 115).toInt(), 120, 248, 235)
                        canvas.drawCircle(sx + sin(phase + s.offset) * 10f, riseY, r * 0.78f, particlePaint)
                    }
                    else -> {
                        particlePaint.color = Color.argb((pulse * 95).toInt(), 255, 225, 175)
                        canvas.drawCircle(sx + cos(phase + s.offset) * 6f, sy, r * 0.65f, particlePaint)
                    }
                }
            }
        }

        // Flowing dual aurora borealis curtains with bottom caustic reflection and zero allocations.
        private fun drawAuroraCurtains(canvas: Canvas, w: Float, h: Float) {
            drawWaveRibbon(canvas, w, h, baseRatio = 0.21f, ampRatio = 0.068f, freq = 6.28f, speed = 1.25f, idx = 0, paint = layer1Paint)
            drawWaveRibbon(canvas, w, h, baseRatio = 0.34f, ampRatio = 0.056f, freq = 7.85f, speed = 1.65f, idx = 2, paint = layer2Paint)
            canvas.drawRect(0f, h * 0.72f, w, h, layer3Paint)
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
            wavePath.lineTo(w, baseY + h * 0.34f)
            wavePath.lineTo(0f, baseY + h * 0.34f)
            wavePath.close()
            shaderMatrix1.setTranslate(0f, sin(phase + idx) * h * 0.025f)
            paint.shader?.setLocalMatrix(shaderMatrix1)
            canvas.drawPath(wavePath, paint)
        }

        // Swirling dual nebula spiral + diagonal dust veil rotated smoothly via cached Matrix.
        private fun drawNebulaClouds(canvas: Canvas, w: Float, h: Float) {
            val deg = (phase * 180f / Math.PI.toFloat())
            shaderMatrix1.setRotate(deg, w * 0.48f, h * 0.45f)
            layer1Paint.shader?.setLocalMatrix(shaderMatrix1)
            canvas.drawRect(0f, 0f, w, h, layer1Paint)

            canvas.save()
            canvas.translate(sin(phase * 0.7f) * 28f, cos(phase * 0.5f) * 18f)
            canvas.drawRect(-w * 0.05f, -h * 0.05f, w * 1.05f, h * 1.05f, layer2Paint)
            canvas.drawRect(-w * 0.05f, -h * 0.05f, w * 1.05f, h * 1.05f, layer3Paint)
            canvas.restore()
        }

        // Radiant low horizon sun, warm dusk ocean base, and shimmering water reflection ripples.
        private fun drawGoldenHorizon(canvas: Canvas, w: Float, h: Float) {
            val horizonY = h * 0.62f - parallaxY * 0.2f
            val sunX = w * 0.56f
            canvas.drawCircle(sunX, horizonY, w * 0.34f, layer1Paint)
            canvas.drawRect(0f, horizonY, w, h, layer2Paint)

            shimmerStripPaint.color = Color.argb(95, 255, 224, 138)
            for (i in 0 until 7) {
                val ry = horizonY + h * (0.03f + i * 0.048f)
                val halfSpan = w * (0.14f - i * 0.015f) + sin(phase * 1.6f + i) * w * 0.022f
                val cxShift = sunX + cos(phase * 1.2f + i * 0.7f) * w * 0.015f
                shimmerStripPaint.strokeWidth = LayoutMetrics.dpF(context, 2.6f - i * 0.25f)
                shimmerStripPaint.alpha = (115 - i * 12).coerceAtLeast(25)
                canvas.drawLine(cxShift - halfSpan, ry, cxShift + halfSpan, ry, shimmerStripPaint)
            }
        }

        // Five volumetric swaying underwater light beams + animated surface caustic sheen.
        private fun drawAbyssalLightRays(canvas: Canvas, w: Float, h: Float) {
            canvas.drawRect(0f, 0f, w, h * 0.32f, layer2Paint)
            for (i in 0 until 5) {
                val topX = w * (0.12f + i * 0.19f) + sin(phase + i * 0.9f) * 26f
                wavePath.reset()
                wavePath.moveTo(topX - w * 0.028f, 0f)
                wavePath.lineTo(topX + w * 0.038f, 0f)
                wavePath.lineTo(topX + w * 0.15f, h)
                wavePath.lineTo(topX - w * 0.055f, h)
                wavePath.close()
                layer1Paint.alpha = (145 + sin(phase * 1.4f + i) * 75).toInt().coerceIn(70, 230)
                canvas.drawPath(wavePath, layer1Paint)
            }
            canvas.drawRect(0f, h * 0.55f, w, h, layer3Paint)
        }

        // Luminous moon with rotating golden-blue eclipse corona and crisp halo.
        private fun drawRoyalEclipse(canvas: Canvas, w: Float, h: Float) {
            val moonX = w * 0.54f
            val moonY = h * 0.18f - parallaxY * 0.35f
            val moonR = 26f * resources.displayMetrics.density

            shaderMatrix2.setRotate(phase * 57.2958f, moonX, moonY)
            layer1Paint.shader?.setLocalMatrix(shaderMatrix2)
            canvas.drawCircle(moonX, moonY, moonR * 2.15f, layer2Paint)

            moonHaloPaint.strokeWidth = LayoutMetrics.dpF(context, 2.2f)
            moonHaloPaint.shader = layer1Paint.shader
            moonHaloPaint.alpha = 185
            canvas.drawCircle(moonX, moonY, moonR * 1.48f + sin(phase * 1.5f) * 3f, moonHaloPaint)
            moonHaloPaint.shader = null

            canvas.drawCircle(moonX, moonY, moonR, moonDiscPaint)
            canvas.drawCircle(moonX - moonR * 0.32f, moonY - moonR * 0.18f, moonR * 0.22f, craterPaint)
            canvas.drawCircle(moonX + moonR * 0.28f, moonY + moonR * 0.24f, moonR * 0.16f, craterPaint)
        }

        // Drifting storm cloud bank + smooth sheet-lightning pulse + damp ground mist.
        private fun drawMonsoonMist(canvas: Canvas, w: Float, h: Float) {
            shaderMatrix1.setTranslate(sin(phase * 0.6f) * w * 0.12f, 0f)
            layer1Paint.shader?.setLocalMatrix(shaderMatrix1)
            canvas.drawRect(0f, 0f, w, h * 0.52f, layer1Paint)
            canvas.drawRect(0f, h * 0.72f, w, h, layer3Paint)

            val flashPulse = sin(phase * 3.0f)
            if (flashPulse > 0.90f) {
                val strength = ((flashPulse - 0.90f) / 0.10f).coerceIn(0f, 1f)
                layer2Paint.alpha = (strength * 145).toInt()
                canvas.drawRect(0f, 0f, w, h, layer2Paint)
            }
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            flowAnim?.cancel()
            transitionAnim?.cancel()
            flowAnim = null
            transitionAnim = null
        }
    }
}
