// Important instructions:
// - Act as the single source of truth for palettes, rich gradient accents, tile options, 6 clock styles, weather specs, and layout ratios.
// - Keep accent gradients natural with multi-stop color blends rather than flat single colors.
package shree.tvhome.core

import android.content.Context
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.net.wifi.WifiManager

object Themes {
    data class ThemeSpec(
        val key: String,
        val name: String,
        val subtitle: String,
        val normalColors: IntArray,
        val focusedColors: IntArray
    )
    // Natural multi-stop gradient accent specification for rich visual depth.
    data class AccentSpec(
        val key: String,
        val label: String,
        val color: Int,
        val gradientColors: IntArray
    )
    data class TileSizeSpec(
        val key: String,
        val label: String,
        val badgeDp: Int,
        val desiredGridDp: Int,
        val hiddenScale: Float
    )
    data class OptionSpec(
        val key: String,
        val label: String
    )
    data class GreetingStyleSpec(val key: String, val label: String, val desc: String)
    data class GreetingFontSpec(val key: String, val label: String, val family: String)
    data class WeatherVisualSpec(val range: IntRange, val emoji: String, val label: String)
    data class CitySpec(val name: String, val admin: String, val country: String, val lat: Double, val lon: Double)
    data class ClockStyleSpec(
        val key: String,
        val label: String,
        val showDialFace: Boolean = true,
        val showBezelRing: Boolean = true,
        val showTicks: Boolean = false,
        val showNumerals: Boolean = false,
        val showProgressArcs: Boolean = false,
        val dashedOuterRing: Boolean = false,
        val showDigitalReadout: Boolean = false,
        val showHands: Boolean = true,
        val showCoronaHalo: Boolean = false,
        val showActivityRings: Boolean = false,
        val outerRingRatio: Float = 0.88f,
        val innerRingRatio: Float = 0.62f,
        val handScaleRatio: Float = 1.0f,
        val cornerRadiusRatio: Float = 0.35f
    )
    // Shared proportional screen height ratios (Top/Bottom 5% safe gap + Header + 17.5% Favorites + App Shelf).
    const val VERTICAL_EDGE_SAFE_RATIO = 0.05f
    const val HEADER_BAR_HEIGHT_RATIO = 0.050f
    const val HEADER_BAR_MIN_DP = 32
    const val HEADER_BAR_MAX_DP = 44
    const val AVATAR_SIZE_MULTIPLIER = 2.10f
    const val AVATAR_TOP_CLEARANCE_RATIO = 0.62f
    const val AVATAR_BOTTOM_GAP_RATIO = 0.68f
    const val FAV_BAND_HEIGHT_RATIO = 0.175f
    const val SHELF_BAND_GAP_RATIO = 0.014f

    // Translucent crystal glass surface palettes shared across tiles, panels, and stage surfaces.
    val THEMES = listOf(
        ThemeSpec(
            key = "frost",
            name = "Royal Indigo",
            subtitle = "Deep Sapphire Crystal",
            normalColors = intArrayOf(Color.argb(66, 36, 68, 152), Color.argb(46, 16, 32, 82), Color.argb(62, 54, 92, 185)),
            focusedColors = intArrayOf(Color.argb(118, 66, 122, 232), Color.argb(88, 32, 72, 165), Color.argb(114, 96, 158, 255))
        ),
        ThemeSpec(
            key = "ocean",
            name = "Ocean Breeze",
            subtitle = "Electric Cyan Crystal",
            normalColors = intArrayOf(Color.argb(66, 16, 108, 182), Color.argb(46, 8, 56, 118), Color.argb(62, 26, 146, 218)),
            focusedColors = intArrayOf(Color.argb(118, 28, 168, 250), Color.argb(88, 14, 98, 190), Color.argb(114, 58, 206, 255))
        ),
        ThemeSpec(
            key = "cyber",
            name = "Cyber Neon",
            subtitle = "Violet & Magenta Crystal",
            normalColors = intArrayOf(Color.argb(66, 98, 32, 172), Color.argb(46, 48, 16, 108), Color.argb(62, 162, 42, 192)),
            focusedColors = intArrayOf(Color.argb(118, 165, 62, 250), Color.argb(88, 92, 32, 182), Color.argb(114, 232, 76, 222))
        ),
        ThemeSpec(
            key = "sunset",
            name = "Sunset Glow",
            subtitle = "Crimson & Amber Crystal",
            normalColors = intArrayOf(Color.argb(66, 168, 42, 92), Color.argb(46, 102, 22, 62), Color.argb(62, 212, 74, 88)),
            focusedColors = intArrayOf(Color.argb(118, 242, 78, 118), Color.argb(88, 175, 42, 88), Color.argb(114, 255, 138, 84))
        ),
        ThemeSpec(
            key = "emerald",
            name = "Emerald Forest",
            subtitle = "Deep Jade Crystal",
            normalColors = intArrayOf(Color.argb(66, 18, 128, 96), Color.argb(46, 10, 72, 58), Color.argb(62, 28, 158, 122)),
            focusedColors = intArrayOf(Color.argb(118, 32, 195, 148), Color.argb(88, 18, 125, 94), Color.argb(114, 62, 232, 185))
        ),
        ThemeSpec(
            key = "dark",
            name = "Slate Dark",
            subtitle = "Smoked Obsidian Crystal",
            normalColors = intArrayOf(Color.argb(72, 34, 42, 62), Color.argb(54, 16, 22, 34), Color.argb(68, 48, 58, 84)),
            focusedColors = intArrayOf(Color.argb(122, 62, 76, 108), Color.argb(92, 34, 44, 66), Color.argb(118, 86, 102, 142))
        ),
        ThemeSpec(
            key = "crystal",
            name = "Frosted Crystal",
            subtitle = "Luminous Ice Glass",
            normalColors = intArrayOf(Color.argb(122, 222, 236, 254), Color.argb(96, 190, 214, 246), Color.argb(118, 234, 246, 255)),
            focusedColors = intArrayOf(Color.argb(176, 244, 250, 255), Color.argb(148, 214, 234, 255), Color.argb(182, 255, 255, 255))
        ),
        ThemeSpec(
            key = "obsidian",
            name = "Golden Obsidian",
            subtitle = "Smoked Onyx & Gold",
            normalColors = intArrayOf(Color.argb(72, 46, 38, 24), Color.argb(54, 20, 18, 14), Color.argb(68, 74, 58, 30)),
            focusedColors = intArrayOf(Color.argb(122, 112, 88, 40), Color.argb(92, 52, 42, 24), Color.argb(118, 168, 132, 52))
        )
    )
    // Natural multi-stop gradient accents inspired by organic canvas color harmonies.
    val ACCENTS = listOf(
        AccentSpec(
            "aurora", "Aurora", Color.rgb(64, 216, 198),
            intArrayOf(Color.rgb(42, 145, 235), Color.rgb(52, 228, 182), Color.rgb(155, 245, 145))
        ),
        AccentSpec(
            "ember", "Ember", Color.rgb(255, 122, 78),
            intArrayOf(Color.rgb(232, 56, 108), Color.rgb(255, 128, 64), Color.rgb(255, 204, 82))
        ),
        AccentSpec(
            "orchid", "Orchid", Color.rgb(198, 112, 255),
            intArrayOf(Color.rgb(112, 78, 245), Color.rgb(208, 92, 235), Color.rgb(255, 134, 182))
        ),
        AccentSpec(
            "lagoon", "Lagoon", Color.rgb(72, 196, 255),
            intArrayOf(Color.rgb(24, 102, 218), Color.rgb(48, 196, 245), Color.rgb(118, 245, 225))
        ),
        AccentSpec(
            "solar", "Solar", Color.rgb(255, 192, 68),
            intArrayOf(Color.rgb(245, 136, 42), Color.rgb(255, 196, 68), Color.rgb(255, 238, 138))
        ),
        AccentSpec(
            "meadow", "Meadow", Color.rgb(92, 232, 132),
            intArrayOf(Color.rgb(28, 168, 112), Color.rgb(88, 224, 128), Color.rgb(188, 245, 108))
        )
    )
    val TILE_SIZES = listOf(
        TileSizeSpec("small", "Small", badgeDp = 56, desiredGridDp = 96, hiddenScale = 0.78f),
        TileSizeSpec("medium", "Medium", badgeDp = 66, desiredGridDp = 114, hiddenScale = 0.88f),
        TileSizeSpec("large", "Large", badgeDp = 78, desiredGridDp = 136, hiddenScale = 0.98f)
    )
    val GREETING_STYLES = listOf(
        GreetingStyleSpec("timeOfDay", "Time of Day", "Good Morning / Evening"),
        GreetingStyleSpec("welcome", "Welcome Back", "Welcome Back, Name"),
        GreetingStyleSpec("minimal", "Minimal", "Profile Name Only"),
        GreetingStyleSpec("custom", "Custom Phrase", "Personalized Prefix")
    )
    val GREETING_FONTS = listOf(
        GreetingFontSpec("jakarta", "Jakarta", "sans-serif-medium"),
        GreetingFontSpec("outfit", "Outfit", "sans-serif-light"),
        GreetingFontSpec("mono", "Cyber Mono", "monospace")
    )
    val TILE_SHAPES = listOf(
        OptionSpec("rounded", "TV Card"),
        OptionSpec("squircle", "Squircle"),
        OptionSpec("circle", "Capsule"),
        OptionSpec("heart", "Heart")
    )
    // WMO weather code mappings shared across ClockWeatherCardDesign and backdrop weather aura.
    val WEATHER_VISUAL_SPECS = listOf(
        WeatherVisualSpec(0..0, "☀️", "Clear Sky"),
        WeatherVisualSpec(1..2, "🌤️", "Partly Cloudy"),
        WeatherVisualSpec(3..3, "☁️", "Overcast"),
        WeatherVisualSpec(45..48, "🌫️", "Misty Fog"),
        WeatherVisualSpec(51..67, "🌧️", "Light Rain"),
        WeatherVisualSpec(80..82, "🌦️", "Rain Showers"),
        WeatherVisualSpec(95..99, "⛈️", "Thunderstorm")
    )
    // Curated quick cities for D-Pad location selector dialog.
    val QUICK_CITIES = listOf(
        CitySpec("Hyderabad", "Telangana", "India", 17.3850, 78.4867),
        CitySpec("Visakhapatnam", "Andhra Pradesh", "India", 17.6868, 83.2185),
        CitySpec("Bengaluru", "Karnataka", "India", 12.9716, 77.5946),
        CitySpec("Chennai", "Tamil Nadu", "India", 13.0827, 80.2707),
        CitySpec("Mumbai", "Maharashtra", "India", 19.0760, 72.8777),
        CitySpec("New Delhi", "Delhi", "India", 28.6139, 77.2090)
    )
    fun getCornerRadiusDp(shapeKey: String?): Float = when (shapeKey) {
        "circle" -> 999f
        "heart" -> 28f
        "rounded" -> 14f
        else -> 24f
    }
    // Single source of truth for all 6 clock widget styles; edit here to sync everywhere automatically.
    val CLOCK_STYLES = listOf(
        ClockStyleSpec(
            key = "classic",
            label = "Classic",
            showDialFace = true,
            showBezelRing = true,
            showTicks = true,
            showNumerals = true,
            showHands = true,
            outerRingRatio = 0.88f,
            innerRingRatio = 0.67f,
            handScaleRatio = 1.0f
        ),
        ClockStyleSpec(
            key = "chrono",
            label = "Chrono",
            showDialFace = true,
            showProgressArcs = true,
            showHands = true,
            outerRingRatio = 0.90f,
            innerRingRatio = 0.74f,
            handScaleRatio = 0.92f
        ),
        ClockStyleSpec(
            key = "eclipse",
            label = "Eclipse",
            showDialFace = true,
            showCoronaHalo = true,
            showTicks = true,
            showHands = true,
            outerRingRatio = 0.86f,
            innerRingRatio = 0.64f,
            handScaleRatio = 0.95f
        ),
        ClockStyleSpec(
            key = "matrix",
            label = "Pulse Rings",
            showDialFace = true,
            showActivityRings = true,
            showDigitalReadout = true,
            showHands = false,
            outerRingRatio = 0.90f,
            innerRingRatio = 0.72f
        ),
        ClockStyleSpec(
            key = "minimal",
            label = "Orbit",
            showDialFace = false,
            dashedOuterRing = true,
            showHands = true,
            outerRingRatio = 0.88f,
            innerRingRatio = 0.62f,
            handScaleRatio = 1.0f
        ),
        ClockStyleSpec(
            key = "digital",
            label = "Digital",
            showDialFace = true,
            showBezelRing = true,
            showDigitalReadout = true,
            showHands = false,
            cornerRadiusRatio = 0.35f
        )
    )
    val LOCATION_MODES = listOf(
        OptionSpec("auto", "Automatic"),
        OptionSpec("manual", "Manual")
    )
    // Single source of truth for app tile nameplate visibility modes.
    val NAMEPLATE_MODES = listOf(
        OptionSpec("always", "Always"),
        OptionSpec("focus", "On Focus"),
        OptionSpec("hidden", "Hidden")
    )
    // Dynamic Prime Focus cell anchor spec computed purely from grid column count C (zero hardcoded cell IDs).
    data class FocusPositionSpec(
        val key: String,
        val label: String,
        val resolveCol: (Int) -> Int
    ) {
        fun slotNumber(cols: Int): Int = cols + resolveCol(cols.coerceAtLeast(1)) + 1
        fun dynamicLabel(cols: Int): String = "$label (j${slotNumber(cols)})"
        fun dynamicShortBadge(cols: Int): String = "$label · j${slotNumber(cols)}"
    }
    // Single source of truth for Prime Focus position anchors along the 20% center band.
    val FOCUS_CELL_POSITIONS = listOf(
        FocusPositionSpec("start", "Start") { 0 },
        FocusPositionSpec("center", "Center") { cols -> ((cols - 1) / 2).coerceAtLeast(0) },
        FocusPositionSpec("end", "End") { cols -> (cols - 1).coerceAtLeast(0) }
    )
    // Single source of truth for All-Apps conveyor path & flow modes selectable in Customize Launcher.
    val APPS_PATH_MODES = listOf(
        OptionSpec("horizon", "Horizon"),
        OptionSpec("vertical", "Vertical"),
        OptionSpec("diagonal", "Diagonal"),
        OptionSpec("zigzag", "Zig-Zag")
    )
    // Proportional minimum width ratios for adaptive panel grids.
    const val MIN_SUMMARY_CARD_DP = 112
    const val MIN_TEXT_CHIP_DP = 64
    const val MIN_SWATCH_ORB_DP = 40
    val PANEL_WIDTH_OPTIONS = listOf(20, 25, 30, 35)
    const val PANEL_MIN_WIDTH_DP = 165
    val TEXT_SCALE_RANGE = 70..130
    const val TEXT_SCALE_STEP = 5
    const val TEXT_SCALE_DEFAULT = 100
    val GRID_COL_RANGE = 2..10
    val CONVEYOR_NEIGHBOR_SCALE_RANGE = 0.65f..0.80f
    const val CONVEYOR_NEIGHBOR_ALPHA = 0.75f
    const val CONVEYOR_SIDE_MIN_HEIGHT_RATIO = 0.72f
    private val themeMap by lazy { THEMES.associateBy { it.key } }
    private val sizeMap by lazy { TILE_SIZES.associateBy { it.key } }
    private val accentByColorMap by lazy { ACCENTS.associateBy { it.color } }
    private val accentByKeyOrLabelMap by lazy {
        buildMap {
            ACCENTS.forEach { spec ->
                put(spec.key.lowercase(), spec)
                put(spec.label.lowercase(), spec)
            }
        }
    }
    private val clockStyleMap by lazy { CLOCK_STYLES.associateBy { it.key } }
    private val focusPosMap by lazy { FOCUS_CELL_POSITIONS.associateBy { it.key } }
    private val appsPathMap by lazy { APPS_PATH_MODES.associateBy { it.key } }
    fun getTheme(key: String?): ThemeSpec = themeMap[key] ?: THEMES.first()
    fun getClockStyle(key: String?): ClockStyleSpec = clockStyleMap[key] ?: CLOCK_STYLES.first()
    fun getFocusPositionSpec(key: String?): FocusPositionSpec = focusPosMap[key] ?: FOCUS_CELL_POSITIONS.first()
    fun getAppsPathSpec(key: String?): OptionSpec = appsPathMap[key] ?: APPS_PATH_MODES.first()
    // Resolves the full AccentSpec for a given accent color or key/label.
    fun getAccentSpec(accentColor: Int, name: String? = null): AccentSpec {
        accentByColorMap[accentColor]?.let { return it }
        name?.lowercase()?.let { key -> accentByKeyOrLabelMap[key]?.let { return it } }
        return ACCENTS.first()
    }
    // Creates a linear shader across a gradient accent's color stops.
    fun createAccentShader(width: Float, height: Float, accentColor: Int): LinearGradient {
        val spec = getAccentSpec(accentColor)
        return LinearGradient(0f, 0f, width.coerceAtLeast(1f), height.coerceAtLeast(1f), spec.gradientColors, null, Shader.TileMode.CLAMP)
    }
    @Volatile
    private var activeBackdropAvgColor: Int = Color.rgb(12, 32, 64)

    @Volatile
    private var activeBackdropPeakColor: Int = Color.rgb(32, 118, 168)

    @Volatile
    private var activeAccentTintColor: Int = ACCENTS.first().color

    // Updates live backdrop color telemetry and active accent tint used for gloss+background compositing.
    fun updateVisualTelemetry(backdropAvg: Int, backdropPeak: Int, accentColor: Int = activeAccentTintColor) {
        activeBackdropAvgColor = LayoutMetrics.withAlpha(backdropAvg, 255)
        activeBackdropPeakColor = LayoutMetrics.withAlpha(backdropPeak, 255)
        if (accentColor != 0) activeAccentTintColor = LayoutMetrics.withAlpha(accentColor, 255)
    }

    // Updates active accent tint immediately before style listeners fire.
    fun updateAccentTint(accentColor: Int) {
        if (accentColor != 0) activeAccentTintColor = LayoutMetrics.withAlpha(accentColor, 255)
    }

    fun getActiveBackdropAvgColor(): Int = activeBackdropAvgColor

    // Returns linearized sRGB relative luminance (WCAG 2.1 formula, 0.0..1.0).
    private fun computeRelativeLuminance(color: Int): Float {
        fun lin(ch: Int): Float {
            val s = ch / 255f
            return if (s <= 0.04045f) s / 12.92f else Math.pow(((s + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        }
        return 0.2126f * lin(Color.red(color)) +
            0.7152f * lin(Color.green(color)) +
            0.0722f * lin(Color.blue(color))
    }

    private fun contrastRatio(c1: Int, c2: Int): Float {
        val l1 = computeRelativeLuminance(c1)
        val l2 = computeRelativeLuminance(c2)
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun blendRgb(c1: Int, c2: Int, ratio: Float, alpha: Int = 255): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t).toInt()
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t).toInt()
        val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t).toInt()
        return Color.argb(alpha.coerceIn(0, 255), r, g, b)
    }

    // Alpha-composites a translucent gloss stop (Porter-Duff SRC_OVER) over an underlying backdrop RGB color.
    private fun compositeOverBackdrop(glassArgb: Int, backdropRgb: Int): Int {
        val a = Color.alpha(glassArgb) / 255f
        val inv = 1f - a
        val r = (Color.red(glassArgb) * a + Color.red(backdropRgb) * inv).toInt().coerceIn(0, 255)
        val g = (Color.green(glassArgb) * a + Color.green(backdropRgb) * inv).toInt().coerceIn(0, 255)
        val b = (Color.blue(glassArgb) * a + Color.blue(backdropRgb) * inv).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private data class CompositedSurface(
        val avgRgb: Int,
        val peakRgb: Int,
        val blendedRgb: Int,
        val avgLum: Float,
        val peakLum: Float,
        val weightedLum: Float,
        val isLight: Boolean
    )

    // Resolves the composited average, peak highlights, and perceptual luminance over the active or overridden backdrop.
    private fun resolveCompositedSurface(
        surfaceColors: IntArray,
        backdropAvg: Int = activeBackdropAvgColor,
        backdropPeak: Int = activeBackdropPeakColor
    ): CompositedSurface {
        if (surfaceColors.isEmpty()) {
            val lumAvg = computeRelativeLuminance(backdropAvg)
            val lumPeak = computeRelativeLuminance(backdropPeak)
            val wLum = lumAvg * 0.76f + lumPeak * 0.24f
            val light = lumAvg > 0.36f || (lumAvg > 0.26f && wLum > 0.40f)
            return CompositedSurface(
                avgRgb = backdropAvg,
                peakRgb = backdropPeak,
                blendedRgb = blendRgb(backdropAvg, backdropPeak, 0.24f),
                avgLum = lumAvg,
                peakLum = lumPeak,
                weightedLum = wLum,
                isLight = light
            )
        }
        var rAvg = 0f
        var gAvg = 0f
        var bAvg = 0f
        var rPeak = 0f
        var gPeak = 0f
        var bPeak = 0f
        var avgLumAccum = 0f
        var peakLumAccum = 0f
        for (c in surfaceColors) {
            val compAvg = compositeOverBackdrop(c, backdropAvg)
            val compPeak = compositeOverBackdrop(c, backdropPeak)
            rAvg += Color.red(compAvg)
            gAvg += Color.green(compAvg)
            bAvg += Color.blue(compAvg)
            rPeak += Color.red(compPeak)
            gPeak += Color.green(compPeak)
            bPeak += Color.blue(compPeak)
            avgLumAccum += computeRelativeLuminance(compAvg)
            peakLumAccum += computeRelativeLuminance(compPeak)
        }
        val n = surfaceColors.size.toFloat()
        val avgRgb = Color.rgb((rAvg / n).toInt(), (gAvg / n).toInt(), (bAvg / n).toInt())
        val peakRgb = Color.rgb((rPeak / n).toInt(), (gPeak / n).toInt(), (bPeak / n).toInt())
        val avgLum = avgLumAccum / n
        val peakLum = peakLumAccum / n
        val effectiveLum = avgLum * 0.76f + peakLum * 0.24f
        val light = avgLum > 0.36f || (avgLum > 0.26f && effectiveLum > 0.40f)
        return CompositedSurface(
            avgRgb = avgRgb,
            peakRgb = peakRgb,
            blendedRgb = blendRgb(avgRgb, peakRgb, 0.24f),
            avgLum = avgLum,
            peakLum = peakLum,
            weightedLum = effectiveLum,
            isLight = light
        )
    }

    private fun computeAverageLuminance(colors: IntArray): Float {
        if (colors.isEmpty()) return 0f
        var sum = 0f
        for (c in colors) {
            sum += computeRelativeLuminance(compositeOverBackdrop(c, activeBackdropAvgColor))
        }
        return sum / colors.size
    }

    fun isLightSurface(colors: IntArray): Boolean = resolveCompositedSurface(colors).isLight

    fun isLightComposite(themeKey: String?, backdropOverride: IntArray? = null): Boolean {
        val base = getTheme(themeKey).normalColors
        val bgAvg = backdropOverride?.firstOrNull() ?: activeBackdropAvgColor
        val bgPeak = backdropOverride?.lastOrNull() ?: activeBackdropPeakColor
        return resolveCompositedSurface(base, bgAvg, bgPeak).isLight
    }

    // Evaluates deep obsidian-jewel ink vs. clean crystal-pearl ink over composited surfaces without letting small bright highlights invert dark cards.
    fun getAdaptiveTextColor(
        colors: IntArray,
        secondary: Boolean = false,
        accentColor: Int = activeAccentTintColor,
        backdropOverride: IntArray? = null
    ): Int {
        val bgAvg = backdropOverride?.firstOrNull() ?: activeBackdropAvgColor
        val bgPeak = backdropOverride?.lastOrNull() ?: activeBackdropPeakColor
        val comp = resolveCompositedSurface(colors, bgAvg, bgPeak)

        val compHsv = FloatArray(3)
        val glassHsv = FloatArray(3)
        val accHsv = FloatArray(3)
        Color.colorToHSV(comp.blendedRgb, compHsv)
        Color.colorToHSV(LayoutMetrics.withAlpha(colors.firstOrNull() ?: comp.blendedRgb, 255), glassHsv)
        Color.colorToHSV(LayoutMetrics.withAlpha(accentColor, 255), accHsv)

        val surfHue = if (compHsv[1] > 0.09f) compHsv[0] else glassHsv[0]
        val baseHue = if (accHsv[1] > 0.14f) {
            val diff = ((accHsv[0] - surfHue + 540f) % 360f) - 180f
            (surfHue + diff * (if (secondary) 0.45f else 0.28f) + 360f) % 360f
        } else {
            surfHue
        }
        val outHue = if (secondary) (baseHue + 14f) % 360f else baseHue
        val targetCR = if (secondary) 4.6f else 6.0f

        // Weight dominant surface contrast 75% and worst peak highlight 25% so bright aurora streaks don't turn dark-pill text black.
        fun effectiveCR(col: Int): Float = contrastRatio(col, comp.avgRgb) * 0.75f + contrastRatio(col, comp.peakRgb) * 0.25f

        // Candidate 1: Deep jewel ink.
        val darkHsv = floatArrayOf(
            outHue,
            if (secondary) (0.50f + compHsv[1] * 0.20f).coerceIn(0.45f, 0.76f) else (0.44f + compHsv[1] * 0.18f).coerceIn(0.38f, 0.68f),
            if (secondary) 0.22f else 0.13f
        )
        val darkAlpha = if (secondary) 236 else 255
        var darkCand = Color.HSVToColor(darkAlpha, darkHsv)
        var guard = 0
        while (effectiveCR(darkCand) < targetCR && guard < 8) {
            darkHsv[2] = (darkHsv[2] * 0.72f).coerceAtLeast(0.04f)
            darkCand = Color.HSVToColor(darkAlpha, darkHsv)
            guard++
        }
        val darkAvgCR = contrastRatio(darkCand, comp.avgRgb)
        val darkCR = effectiveCR(darkCand)

        // Candidate 2: Crisp crystal-pearl ink.
        val hasChroma = compHsv[1] > 0.10f || accHsv[1] > 0.16f
        val brightHsv = floatArrayOf(
            outHue,
            if (hasChroma) (if (secondary) 0.22f else 0.12f) else (if (secondary) 0.15f else 0.08f),
            if (secondary) 0.92f else 0.99f
        )
        val brightAlpha = if (secondary) 224 else 255
        var brightCand = Color.HSVToColor(brightAlpha, brightHsv)
        guard = 0
        while (effectiveCR(brightCand) < targetCR && guard < 8) {
            brightHsv[1] = (brightHsv[1] * 0.68f).coerceAtLeast(0.03f)
            brightHsv[2] = minOf(1.0f, brightHsv[2] + 0.01f)
            brightCand = Color.HSVToColor(brightAlpha, brightHsv)
            guard++
        }
        val brightAvgCR = contrastRatio(brightCand, comp.avgRgb)
        val brightCR = effectiveCR(brightCand)

        return if (comp.isLight) {
            if (brightCR > darkCR + 1.0f && brightAvgCR > darkAvgCR) brightCand else darkCand
        } else {
            val minAccept = if (secondary) 4.4f else 5.0f
            if (brightAvgCR >= minAccept || brightCR >= darkCR || comp.avgLum < 0.26f) brightCand else darkCand
        }
    }

    fun getPrimaryTextColor(themeKey: String?, backdropOverride: IntArray? = null): Int =
        getAdaptiveTextColor(getTheme(themeKey).normalColors, secondary = false, backdropOverride = backdropOverride)

    fun getSecondaryTextColor(themeKey: String?, backdropOverride: IntArray? = null): Int =
        getAdaptiveTextColor(getTheme(themeKey).normalColors, secondary = true, backdropOverride = backdropOverride)

    // High-contrast chromatic text color resolved over active/focused glass composited with live backdrop & accent.
    fun getActiveGlassTextColor(
        themeKey: String?,
        secondary: Boolean = false,
        accentOverride: Int = 0,
        backdropOverride: IntArray? = null
    ): Int {
        val acc = if (accentOverride != 0) accentOverride else activeAccentTintColor
        val theme = getTheme(themeKey)
        val focusedMix = theme.focusedColors.map { col ->
            LayoutMetrics.blendWithAccent(col, acc, 0.42f, Color.alpha(col).coerceAtLeast(94))
        }.toIntArray()
        return getAdaptiveTextColor(focusedMix, secondary = secondary, accentColor = acc, backdropOverride = backdropOverride)
    }

    // Computes the composited panel/dialog backdrop pair used by cards, pills, and dialogs rendered inside elevated containers.
    fun resolvePanelBackdrop(
        themeKey: String?,
        accentColor: Int = activeAccentTintColor,
        elevated: Boolean = false,
        dialogStrong: Boolean = false
    ): IntArray {
        val panelCols = getGlassPanelColors(themeKey, accentColor, elevated = elevated, dialogStrong = dialogStrong)
        val comp = resolveCompositedSurface(panelCols, activeBackdropAvgColor, activeBackdropPeakColor)
        return intArrayOf(comp.avgRgb, comp.peakRgb)
    }

    fun getPanelTextColor(
        themeKey: String?,
        accentColor: Int = activeAccentTintColor,
        elevated: Boolean = false,
        dialogStrong: Boolean = false,
        secondary: Boolean = false,
        backdropOverride: IntArray? = null
    ): Int = getAdaptiveTextColor(
        colors = getGlassPanelColors(themeKey, accentColor, elevated = elevated, dialogStrong = dialogStrong),
        secondary = secondary,
        accentColor = accentColor,
        backdropOverride = backdropOverride
    )

    fun getPanelHighlightTextColor(
        themeKey: String?,
        tintColor: Int,
        accentColor: Int = activeAccentTintColor,
        elevated: Boolean = false,
        dialogStrong: Boolean = false,
        backdropOverride: IntArray? = null
    ): Int = getAdaptiveHighlightTextColor(
        surfaceColors = getGlassPanelColors(themeKey, accentColor, elevated = elevated, dialogStrong = dialogStrong),
        tintColor = tintColor,
        backdropOverride = backdropOverride
    )

    // Computes a crisp chromatic highlight color distinct in both hue and luminance against any composited surface.
    fun getAdaptiveHighlightTextColor(
        surfaceColors: IntArray,
        tintColor: Int,
        backdropOverride: IntArray? = null
    ): Int {
        val bgAvg = backdropOverride?.firstOrNull() ?: activeBackdropAvgColor
        val bgPeak = backdropOverride?.lastOrNull() ?: activeBackdropPeakColor
        val comp = resolveCompositedSurface(surfaceColors, bgAvg, bgPeak)

        val tintHsv = FloatArray(3)
        val surfHsv = FloatArray(3)
        Color.colorToHSV(LayoutMetrics.withAlpha(tintColor, 255), tintHsv)
        Color.colorToHSV(comp.blendedRgb, surfHsv)

        val hueDiff = kotlin.math.abs(tintHsv[0] - surfHsv[0]).let { minOf(it, 360f - it) }
        val sameHueFamily = surfHsv[1] > 0.16f && hueDiff < 40f
        val targetHue = if (sameHueFamily) {
            if (comp.isLight) (surfHsv[0] + 148f) % 360f else (tintHsv[0] + 42f) % 360f
        } else {
            tintHsv[0]
        }

        fun effectiveCR(col: Int): Float = contrastRatio(col, comp.avgRgb) * 0.75f + contrastRatio(col, comp.peakRgb) * 0.25f

        val darkHsv = floatArrayOf(
            targetHue,
            tintHsv[1].coerceIn(0.60f, 0.92f),
            minOf(tintHsv[2], if (targetHue in 42f..98f) 0.30f else 0.38f).coerceAtLeast(0.16f)
        )
        var darkCand = Color.HSVToColor(255, darkHsv)
        var guard = 0
        while (effectiveCR(darkCand) < 4.8f && guard < 7) {
            darkHsv[2] = (darkHsv[2] * 0.72f).coerceAtLeast(0.06f)
            darkCand = Color.HSVToColor(255, darkHsv)
            guard++
        }
        val darkAvgCR = contrastRatio(darkCand, comp.avgRgb)
        val darkCR = effectiveCR(darkCand)

        val brightHsv = floatArrayOf(
            targetHue,
            if (sameHueFamily) 0.44f else tintHsv[1].coerceIn(0.32f, 0.62f),
            0.98f
        )
        var brightCand = Color.HSVToColor(255, brightHsv)
        guard = 0
        while (effectiveCR(brightCand) < 5.0f && guard < 7) {
            brightHsv[1] = (brightHsv[1] * 0.72f).coerceAtLeast(0.10f)
            brightHsv[2] = 1.0f
            brightCand = Color.HSVToColor(255, brightHsv)
            guard++
        }
        val brightAvgCR = contrastRatio(brightCand, comp.avgRgb)
        val brightCR = effectiveCR(brightCand)

        return if (comp.isLight) {
            if (brightCR > darkCR + 1.0f && brightAvgCR > darkAvgCR) brightCand else darkCand
        } else {
            if (brightAvgCR >= 4.5f || brightCR >= darkCR || comp.avgLum < 0.26f) brightCand else darkCand
        }
    }

    fun getContrastHighlightTextColor(
        themeKey: String?,
        tintColor: Int,
        backdropOverride: IntArray? = null
    ): Int = getAdaptiveHighlightTextColor(
        surfaceColors = getTheme(themeKey).normalColors,
        tintColor = tintColor,
        backdropOverride = backdropOverride
    )

    // Resolves a soft, translucent optical halo color opposing resolved text luminance.
    fun getContrastHaloColor(
        themeKey: String?,
        textColor: Int = 0,
        backdropOverride: IntArray? = null,
        surfaceColors: IntArray? = null
    ): Int {
        val lum = if (textColor != 0) computeRelativeLuminance(textColor) else -1f
        val textIsBright = if (lum >= 0f) lum > 0.34f else !isLightComposite(themeKey, backdropOverride)
        val base = surfaceColors ?: getTheme(themeKey).normalColors
        val bgAvg = backdropOverride?.firstOrNull() ?: activeBackdropAvgColor
        val bgPeak = backdropOverride?.lastOrNull() ?: activeBackdropPeakColor
        val comp = resolveCompositedSurface(base, bgAvg, bgPeak).blendedRgb
        return if (textIsBright) {
            blendRgb(Color.rgb(3, 7, 18), comp, 0.22f, 168)
        } else {
            blendRgb(Color.rgb(245, 250, 255), comp, 0.16f, 165)
        }
    }

    // Computes restrained halo strength (0f..1.05f): cleanly omits heavy strokes on high-contrast dark surfaces, activating softly where needed.
    fun computeDynamicHaloStrength(
        textColor: Int,
        surfaceColors: IntArray,
        strong: Boolean = false,
        backdropOverride: IntArray? = null,
        baseStrengthBump: Float = 0f
    ): Float {
        val bgAvg = backdropOverride?.firstOrNull() ?: activeBackdropAvgColor
        val bgPeak = backdropOverride?.lastOrNull() ?: activeBackdropPeakColor
        val comp = resolveCompositedSurface(surfaceColors, bgAvg, bgPeak)
        val minCR = minOf(contrastRatio(textColor, comp.avgRgb), contrastRatio(textColor, comp.peakRgb))
        val lumSpread = kotlin.math.abs(comp.peakLum - comp.avgLum)

        // When worst-case contrast is already strong and backdrop spread is mild, skip cartoon borders cleanly.
        val crBoost = when {
            minCR < 3.8f -> 0.72f
            minCR < 5.0f -> 0.44f
            minCR < 6.4f -> 0.22f
            else -> 0f
        }
        val spreadBoost = when {
            lumSpread > 0.32f -> 0.28f
            lumSpread > 0.18f -> 0.12f
            else -> 0f
        }
        val base = if (strong) 0.20f else 0f
        val total = base + baseStrengthBump + crBoost + spreadBoost
        return if (total < 0.08f) 0f else total.coerceIn(0.18f, 1.05f)
    }

    private fun applyContrastShadowForSurface(
        tv: android.widget.TextView,
        surfaceColors: IntArray,
        strong: Boolean = false,
        backdropOverride: IntArray? = null,
        baseStrengthBump: Float = 0f
    ) {
        val bgAvg = backdropOverride?.firstOrNull() ?: activeBackdropAvgColor
        val bgPeak = backdropOverride?.lastOrNull() ?: activeBackdropPeakColor
        val safeBg = intArrayOf(bgAvg, bgPeak)
        val dynamicStrength = computeDynamicHaloStrength(
            textColor = tv.currentTextColor,
            surfaceColors = surfaceColors,
            strong = strong,
            backdropOverride = safeBg,
            baseStrengthBump = baseStrengthBump
        )
        val haloCol = getContrastHaloColor(null, tv.currentTextColor, safeBg, surfaceColors)
        val shadowRadiusDp = (if (strong) 2.2f else 1.5f) + dynamicStrength * 0.7f
        val shadowAlpha = ((if (strong) 128 else 96) + (dynamicStrength * 52f).toInt()).coerceIn(85, 185)
        val dyDp = if (dynamicStrength > 0.35f) 0f else 0.75f

        if (tv is shree.tvhome.design.ContrastTextView) {
            tv.setContrastHalo(haloCol, dynamicStrength)
        }
        tv.setShadowLayer(
            LayoutMetrics.dpF(tv.context, shadowRadiusDp),
            0f,
            LayoutMetrics.dpF(tv.context, dyDp),
            LayoutMetrics.withAlpha(haloCol, shadowAlpha)
        )
    }

    // Applies clean optical drop shadow + adaptive contour halo only where backdrop contrast tightens.
    fun applyCrispTextShadow(
        tv: android.widget.TextView,
        themeKey: String?,
        strong: Boolean = false,
        backdropOverride: IntArray? = null
    ) {
        applyContrastShadowForSurface(tv, getTheme(themeKey).normalColors, strong = strong, backdropOverride = backdropOverride)
    }

    fun applyPanelTextShadow(
        tv: android.widget.TextView,
        themeKey: String?,
        accentColor: Int = activeAccentTintColor,
        elevated: Boolean = false,
        dialogStrong: Boolean = false,
        strong: Boolean = false,
        backdropOverride: IntArray? = null
    ) {
        applyContrastShadowForSurface(
            tv = tv,
            surfaceColors = getGlassPanelColors(themeKey, accentColor, elevated = elevated, dialogStrong = dialogStrong),
            strong = strong,
            backdropOverride = backdropOverride
        )
    }

    fun applySurfaceTextShadow(
        tv: android.widget.TextView,
        surfaceColors: IntArray,
        strong: Boolean = false,
        backdropOverride: IntArray? = null
    ) {
        applyContrastShadowForSurface(tv, surfaceColors, strong = strong, backdropOverride = backdropOverride)
    }

    // Applies sleek contrast protection for text drawn over custom gradient swatch/image/translucent surfaces.
    fun applyImageTextShadow(
        tv: android.widget.TextView,
        surfaceColors: IntArray? = null,
        accentColor: Int = activeAccentTintColor,
        backdropOverride: IntArray? = null
    ) {
        if (surfaceColors != null && surfaceColors.isNotEmpty()) {
            val isOpaque = surfaceColors.all { Color.alpha(it) >= 240 }
            val effectiveBackdrop = backdropOverride ?: if (isOpaque) surfaceColors else null
            val resolvedCol = getAdaptiveTextColor(
                colors = surfaceColors,
                secondary = false,
                accentColor = accentColor,
                backdropOverride = effectiveBackdrop
            )
            if (resolvedCol != 0) tv.setTextColor(resolvedCol)
            applyContrastShadowForSurface(
                tv = tv,
                surfaceColors = surfaceColors,
                strong = false,
                backdropOverride = effectiveBackdrop,
                baseStrengthBump = 0.25f
            )
        } else {
            val haloCol = Color.argb(165, 3, 7, 18)
            if (tv is shree.tvhome.design.ContrastTextView) {
                tv.setContrastHalo(haloCol, 0.58f)
            }
            tv.setShadowLayer(
                LayoutMetrics.dpF(tv.context, 2.2f),
                0f,
                LayoutMetrics.dpF(tv.context, 0.7f),
                LayoutMetrics.withAlpha(haloCol, 155)
            )
        }
    }

    // Rich full-opacity preview gradient colors for circular theme swatch orbs.
    fun getSwatchColors(themeKey: String?): IntArray =
        getTheme(themeKey).focusedColors.map { LayoutMetrics.withAlpha(it, 255) }.toIntArray()
    fun getTopBottomColors(themeKey: String?, focused: Boolean): IntArray {
        val spec = getTheme(themeKey)
        return if (focused) spec.focusedColors else spec.normalColors
    }
    fun getGlassPanelColors(
        themeKey: String?,
        accentColor: Int,
        elevated: Boolean = false,
        dialogStrong: Boolean = false
    ): IntArray {
        val base = getTheme(themeKey).normalColors
        val light = computeAverageLuminance(base) > 0.45f
        val topCol = base.firstOrNull() ?: Color.rgb(22, 34, 72)
        val botCol = base.lastOrNull() ?: topCol
        val topAlpha = when {
            dialogStrong && light -> 182
            dialogStrong -> 142
            elevated && light -> 166
            elevated -> 108
            light -> 132
            else -> 64
        }
        val botAlpha = when {
            dialogStrong && light -> 164
            dialogStrong -> 122
            elevated && light -> 148
            elevated -> 88
            light -> 114
            else -> 46
        }
        val accentRatio = when {
            dialogStrong -> 0.16f
            elevated -> 0.14f
            else -> 0.10f
        }
        val c1 = LayoutMetrics.blendWithAccent(topCol, accentColor, accentRatio * 0.65f, topAlpha)
        val c2 = LayoutMetrics.withAlpha(botCol, botAlpha)
        val c3 = LayoutMetrics.blendWithAccent(botCol, accentColor, accentRatio, ((topAlpha + botAlpha) / 2))
        return intArrayOf(c1, c2, c3)
    }
    fun getTileSizeSpec(key: String?): TileSizeSpec = sizeMap[key] ?: sizeMap["medium"] ?: TILE_SIZES.first()
    fun getAccentByName(name: String?): Int = name?.lowercase()?.let { accentByKeyOrLabelMap[it]?.color } ?: ACCENTS.first().color
    fun getConnectedSsid(ctx: Context): String {
        return try {
            val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M && cm != null) {
                val activeNet = cm.activeNetwork
                val caps = if (activeNet != null) cm.getNetworkCapabilities(activeNet) else null
                if (caps != null && !caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) {
                    return ""
                }
            }
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val info = wm?.connectionInfo
            @Suppress("DEPRECATION")
            val raw = info?.ssid?.replace("\"", "")?.trim() ?: ""
            if (raw.isNotEmpty() && raw != "<unknown ssid>" && (info?.networkId ?: -1) != -1) raw else ""
        } catch (_: Exception) {
            ""
        }
    }
}
