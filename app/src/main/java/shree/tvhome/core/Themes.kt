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
    private fun computeAverageLuminance(colors: IntArray): Float {
        if (colors.isEmpty()) return 0f
        var sum = 0f
        for (c in colors) {
            val r = Color.red(c) / 255f
            val g = Color.green(c) / 255f
            val b = Color.blue(c) / 255f
            sum += (0.2126f * r + 0.7152f * g + 0.0722f * b)
        }
        return sum / colors.size
    }
    private fun computeRelativeLuminance(color: Int): Float {
        val r = Color.red(color) / 255f
        val g = Color.green(color) / 255f
        val b = Color.blue(color) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }
    private fun blendRgb(c1: Int, c2: Int, ratio: Float, alpha: Int = 255): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t).toInt()
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t).toInt()
        val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t).toInt()
        return Color.argb(alpha.coerceIn(0, 255), r, g, b)
    }
    fun isLightSurface(colors: IntArray): Boolean = computeAverageLuminance(colors) > 0.45f
    // Computes high-contrast primary & secondary text colors calibrated for 10-15ft TV legibility on translucent glass.
    fun getAdaptiveTextColor(colors: IntArray, secondary: Boolean = false): Int {
        val sample = colors.firstOrNull() ?: return Color.WHITE
        val hsv = FloatArray(3)
        Color.colorToHSV(sample, hsv)
        return if (isLightSurface(colors)) {
            hsv[1] = (hsv[1] * 0.78f).coerceIn(0.32f, 0.84f)
            hsv[2] = if (secondary) 0.24f else 0.13f
            Color.HSVToColor(if (secondary) 242 else 255, hsv)
        } else {
            hsv[1] = if (secondary) (hsv[1] * 0.08f).coerceIn(0f, 0.09f) else (hsv[1] * 0.04f).coerceIn(0f, 0.05f)
            hsv[2] = if (secondary) 0.96f else 1.0f
            Color.HSVToColor(if (secondary) 238 else 255, hsv)
        }
    }
    fun getPrimaryTextColor(themeKey: String?): Int =
        getAdaptiveTextColor(getTheme(themeKey).normalColors, secondary = false)
    fun getSecondaryTextColor(themeKey: String?): Int =
        getAdaptiveTextColor(getTheme(themeKey).normalColors, secondary = true)
    // High-contrast text color for active/focused translucent glass surfaces (never forces dark text onto dark translucent glass).
    fun getActiveGlassTextColor(themeKey: String?, secondary: Boolean = false): Int {
        val base = getTheme(themeKey).normalColors
        return if (isLightSurface(base)) {
            getAdaptiveTextColor(base, secondary = secondary)
        } else {
            if (secondary) Color.argb(242, 238, 246, 255) else Color.WHITE
        }
    }
    // Computes a crystal-clear highlight/accent text color that never camouflages into matching theme hues on translucent glass.
    fun getContrastHighlightTextColor(themeKey: String?, tintColor: Int): Int {
        val theme = getTheme(themeKey)
        val base = theme.normalColors
        val sampleTheme = theme.focusedColors.firstOrNull() ?: base.firstOrNull() ?: tintColor
        val tintHsv = FloatArray(3)
        val themeHsv = FloatArray(3)
        Color.colorToHSV(tintColor, tintHsv)
        Color.colorToHSV(sampleTheme, themeHsv)

        val hueDiff = kotlin.math.abs(tintHsv[0] - themeHsv[0]).let { minOf(it, 360f - it) }
        val sameHueFamily = themeHsv[1] > 0.26f && hueDiff < 54f

        return if (isLightSurface(base)) {
            // Light Frosted Crystal glass: enforce deep saturated ink and shift away if hue matches pale ice blue (185..235 deg).
            val targetHue = if (sameHueFamily) (themeHsv[0] + 150f) % 360f else tintHsv[0]
            tintHsv[0] = targetHue
            tintHsv[1] = tintHsv[1].coerceIn(0.68f, 0.94f)
            // Keep yellow/lime extra dark so luminance never washes out on white frosted glass.
            val maxV = if (targetHue in 40f..95f) 0.30f else 0.40f
            tintHsv[2] = minOf(tintHsv[2], maxV).coerceAtLeast(0.20f)
            Color.HSVToColor(255, tintHsv)
        } else {
            // Dark translucent glass: if accent shares theme hue (e.g. cyan on Ocean, green on Emerald, crimson on Sunset) or is dim,
            // elevate toward luminous ice/pearl highlight so contrast stays effortless from 10-15ft.
            val lum = computeRelativeLuminance(tintColor)
            val blendToWhite = when {
                sameHueFamily -> 0.78f
                lum < 0.45f -> 0.68f
                lum < 0.65f -> 0.54f
                else -> 0.42f
            }
            val bright = blendRgb(tintColor, Color.rgb(248, 252, 255), blendToWhite, 255)
            // If still visually similar in hue + low delta, guarantee ultra-crisp warm/cool contrast white.
            if (sameHueFamily) blendRgb(bright, Color.WHITE, 0.35f, 255) else bright
        }
    }
    // Applies a subtle dark crisp halo shadow on dark/translucent glass so TV text pops cleanly over animated scenes; clears on light ice glass.
    fun applyCrispTextShadow(tv: android.widget.TextView, themeKey: String?, strong: Boolean = false) {
        val base = getTheme(themeKey).normalColors
        if (isLightSurface(base)) {
            tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        } else {
            tv.setShadowLayer(
                if (strong) 5.0f else 3.4f,
                0f,
                if (strong) 1.6f else 1.2f,
                Color.argb(if (strong) 185 else 148, 3, 8, 20)
            )
        }
    }
    // Applies crisp halo shadow for white text placed directly over bright scenic swatches/artworks.
    fun applyImageTextShadow(tv: android.widget.TextView) {
        tv.setShadowLayer(3.8f, 0f, 1.3f, Color.argb(180, 4, 8, 22))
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
        val light = isLightSurface(base)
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
