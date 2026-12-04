// Important instructions:
// - Render a sleek, theme-adaptive unified Clock & Weather glass stage driven dynamically by Themes.CLOCK_STYLES (6 models).
// - Eliminate all per-second allocations in onDraw (cached Typefaces, Calendar, and Shaders) and support D-Pad location selection.
package shree.tvhome.design

import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.location.Geocoder
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import shree.tvhome.panels.PanelSurfaceKit
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.sin

class ClockWeatherCardDesign(
    ctx: Context,
    private val settings: AppSettings
) : LinearLayout(ctx) {
    private val clockFaceView = DynamicClockFaceView(ctx)
    private val digitalTimeTv = ContrastTextView(ctx)
    private val amPmTv = ContrastTextView(ctx)
    private val datePillTv = ContrastTextView(ctx)
    private val weatherIconTv = TextView(ctx)
    private val tempTv = ContrastTextView(ctx)
    private val condTv = ContrastTextView(ctx)
    private val cityTv = ContrastTextView(ctx)
    private val pinGlyph = VectorGlyphDesign(ctx, "pin", Color.rgb(255, 108, 142), Color.rgb(255, 192, 82))
    private val cityChip = LinearLayout(ctx)
    private val weatherCapsule = LinearLayout(ctx)
    private val uiHandler = Handler(Looper.getMainLooper())
    private var bgExecutor = Executors.newSingleThreadExecutor()
    private var lastWeatherFetchMs = 0L
    private var activeDialog: Dialog? = null
    private var pendingSearchRunnable: Runnable? = null
    private val fmtTime = SimpleDateFormat("hh:mm", Locale.getDefault())
    private val fmtAmPm = SimpleDateFormat("a", Locale.getDefault())
    private val fmtDate = SimpleDateFormat("EEE • d MMM", Locale.getDefault())
    private val timeDateHolder = Date()
    private val styleSyncListener: () -> Unit = { refreshStyle() }
    private val clockTicker = object : Runnable {
        override fun run() {
            updateTimeDisplay()
            clockFaceView.invalidate()
            uiHandler.postDelayed(this, 1000L)
        }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val cardPadH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.012f, minDp = 12, maxDp = 22, horizontal = true)
        val cardPadV = LayoutMetrics.dynamicSpace(ctx, ratio = 0.014f, minDp = 12, maxDp = 22, horizontal = false)
        setPadding(cardPadH, cardPadV, cardPadH, cardPadV)

        val dialInit = LayoutMetrics.dynamicSpace(ctx, ratio = 0.22f, minDp = 112, maxDp = 180, horizontal = false)
        addView(clockFaceView, LayoutParams(dialInit, dialInit).apply { bottomMargin = cardPadV / 2 })

        // Editorial time + inline tinted AM/PM badge lockup.
        val timeRow = LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }
        digitalTimeTv.apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CLOCK_TIME)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = -0.02f
            isSingleLine = true
        }
        amPmTv.apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.06f
            gravity = Gravity.CENTER
            setPadding(LayoutMetrics.dp(ctx, 8), LayoutMetrics.dp(ctx, 2), LayoutMetrics.dp(ctx, 8), LayoutMetrics.dp(ctx, 2))
        }
        timeRow.addView(digitalTimeTv)
        timeRow.addView(amPmTv, LayoutParams(-2, -2).apply { leftMargin = LayoutMetrics.dp(ctx, 7) })
        addView(timeRow)

        datePillTv.apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.07f
            gravity = Gravity.CENTER
            isSingleLine = true
            setPadding(cardPadH, LayoutMetrics.dp(ctx, 4), cardPadH, LayoutMetrics.dp(ctx, 4))
        }
        addView(datePillTv, LayoutParams(-2, -2).apply {
            topMargin = LayoutMetrics.dp(ctx, 5)
            bottomMargin = (cardPadV * 0.78f).toInt()
        })

        // Sleek two-tier theme-adaptive weather card (top: icon + temp + condition, bottom: interactive city pill).
        weatherCapsule.apply {
            orientation = VERTICAL
            isFocusable = false
            isFocusableInTouchMode = false
            isClickable = true
            setPadding(cardPadH, (cardPadV * 0.65f).toInt(), cardPadH, (cardPadV * 0.65f).toInt())
            setOnClickListener { showLocationSelectorDialog() }
        }

        val cachedVisual = decodeWeatherCode(settings.cachedWeatherCode)
        val topWeatherRow = LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        weatherIconTv.apply {
            text = cachedVisual.first
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.WEATHER_ICON)
            setPadding(0, 0, LayoutMetrics.dp(ctx, 8), 0)
        }
        tempTv.apply {
            text = settings.prefs.getString(AppSettings.PREF_CACHED_TEMP, null) ?: "--°"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.WEATHER_TEMP)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
        }
        condTv.apply {
            text = settings.prefs.getString(AppSettings.PREF_CACHED_COND, cachedVisual.second) ?: cachedVisual.second
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.END
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        topWeatherRow.addView(weatherIconTv)
        topWeatherRow.addView(tempTv)
        topWeatherRow.addView(condTv, LayoutParams(0, -2, 1f).apply { leftMargin = LayoutMetrics.dp(ctx, 6) })
        weatherCapsule.addView(topWeatherRow, LayoutParams(-1, -2))

        val savedCity = settings.prefs.getString(AppSettings.PREF_CACHED_CITY, settings.weatherCity.ifBlank { "Auto Location" })
        val modeTag = if (settings.locationMode == "manual") "Manual" else "Auto"
        cityChip.apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(LayoutMetrics.dp(ctx, 10), LayoutMetrics.dp(ctx, 5), LayoutMetrics.dp(ctx, 10), LayoutMetrics.dp(ctx, 5))
            val pinSz = LayoutMetrics.dp(ctx, 13)
            addView(pinGlyph, LayoutParams(pinSz, pinSz).apply { rightMargin = LayoutMetrics.dp(ctx, 5) })
            cityTv.apply {
                text = "$savedCity • $modeTag ▾"
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
                typeface = Typeface.DEFAULT_BOLD
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            }
            addView(cityTv, LayoutParams(-2, -2))
        }
        weatherCapsule.addView(cityChip, LayoutParams(-1, -2).apply { topMargin = LayoutMetrics.dp(ctx, 7) })

        addView(weatherCapsule, LayoutParams(-1, -2))
        updateTimeDisplay()
        refreshStyle()
    }

    private fun weatherCapsuleBg(accent: Int): PanelSurfaceKit.CrystalGlassDrawable =
        PanelSurfaceKit.glassCardBg(context, accent, active = false, themeKey = settings.tileColor, cornerRadiusDp = 16f)

    // Opens a D-Pad friendly location dialog supporting Automatic/Manual toggle, quick cities, and live search.
    fun showLocationSelectorDialog() {
        activeDialog?.dismiss()
        val dialog = Dialog(context)
        activeDialog = dialog
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val padH = LayoutMetrics.dynamicSpace(context, ratio = 0.02f, minDp = 14, maxDp = 26, horizontal = true)
        val padV = LayoutMetrics.dynamicSpace(context, ratio = 0.02f, minDp = 12, maxDp = 22, horizontal = false)
        val gapH = LayoutMetrics.dynamicSpace(context, ratio = 0.008f, minDp = 6, maxDp = 12, horizontal = true)
        val gapV = LayoutMetrics.dynamicSpace(context, ratio = 0.008f, minDp = 6, maxDp = 12, horizontal = false)
        val scrollWrapper = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = ScrollView.OVER_SCROLL_NEVER
        }
        val dialogBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
        val primaryCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
        val secondaryCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true, secondary = true)
        val box = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(padH, padV, padH, padV)
            background = PanelSurfaceKit.glassContainerBg(
                ctx = context,
                themeKey = settings.tileColor,
                accent = settings.accentColor,
                cornerRadiusDp = 22f,
                elevated = true,
                dialogStrong = true
            )
        }
        scrollWrapper.addView(box)

        val titleRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, gapV)
        }
        titleRow.addView(
            VectorGlyphDesign(context, "pin", Color.rgb(255, 104, 138), Color.rgb(255, 186, 84)),
            LayoutParams(LayoutMetrics.dp(context, 18), LayoutMetrics.dp(context, 18)).apply { rightMargin = gapH }
        )
        titleRow.addView(ContrastTextView(context).apply {
            text = "Weather Location"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.HEADING)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(primaryCol)
            Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
        })
        box.addView(titleRow)

        val modeRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        Themes.LOCATION_MODES.forEachIndexed { idx, modeSpec ->
            val isSelected = settings.locationMode == modeSpec.key
            val initCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, isSelected, settings.tileColor)
            val modeBtn = ContrastTextView(context).apply {
                text = if (isSelected) "✓  ${modeSpec.label}" else modeSpec.label
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Themes.getAdaptiveTextColor(initCols, false, settings.accentColor, backdropOverride = dialogBackdrop))
                Themes.applySurfaceTextShadow(this, initCols, backdropOverride = dialogBackdrop)
                gravity = Gravity.CENTER
                isFocusable = true
                isClickable = true
                setPadding(gapH, gapV, gapH, gapV)
                background = PanelSurfaceKit.glassCardBg(
                    ctx = context,
                    accent = settings.accentColor,
                    active = isSelected,
                    themeKey = settings.tileColor,
                    cornerRadiusDp = 12f
                )
                setOnFocusChangeListener { v, f ->
                    val active = f || isSelected
                    val activeCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, active, settings.tileColor)
                    setTextColor(Themes.getAdaptiveTextColor(activeCols, false, settings.accentColor, backdropOverride = dialogBackdrop))
                    Themes.applySurfaceTextShadow(this, activeCols, backdropOverride = dialogBackdrop)
                    v.background = PanelSurfaceKit.glassCardBg(
                        ctx = context,
                        accent = settings.accentColor,
                        active = active,
                        themeKey = settings.tileColor,
                        cornerRadiusDp = 12f,
                        focused = f
                    )
                }
                setOnClickListener {
                    settings.locationMode = modeSpec.key
                    if (modeSpec.key == Themes.LOCATION_MODES.first().key) {
                        settings.weatherCity = ""
                        settings.prefs.edit()
                            .remove(AppSettings.PREF_SAVED_LAT)
                            .remove(AppSettings.PREF_SAVED_LON)
                            .remove(AppSettings.PREF_CACHED_CITY)
                            .apply()
                        dialog.dismiss()
                        triggerWeatherRefresh(true)
                    } else {
                        dialog.dismiss()
                        showLocationSelectorDialog()
                    }
                }
            }
            modeRow.addView(modeBtn, LayoutParams(0, -2, 1f).apply {
                if (idx == 0) rightMargin = gapH
            })
        }
        box.addView(modeRow, LayoutParams(-1, -2).apply { bottomMargin = gapV })
        val suggestionsContainer = LinearLayout(context).apply { orientation = VERTICAL }
        val applySelectedCity: (Themes.CitySpec) -> Unit = { item ->
            settings.locationMode = "manual"
            settings.weatherCity = item.name
            settings.prefs.edit()
                .putString(AppSettings.PREF_CACHED_CITY, item.name)
                .putFloat(AppSettings.PREF_SAVED_LAT, item.lat.toFloat())
                .putFloat(AppSettings.PREF_SAVED_LON, item.lon.toFloat())
                .apply()
            cityTv.text = "${item.name} • Manual ▾"
            dialog.dismiss()
            triggerWeatherRefresh(true)
        }
        val headingTv = ContrastTextView(context).apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Themes.getPanelHighlightTextColor(settings.tileColor, settings.accentColor, settings.accentColor, elevated = true, dialogStrong = true))
            Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
            setPadding(0, 0, 0, gapV / 2)
        }
        suggestionsContainer.addView(headingTv)

        data class CitySlot(
            val btn: LinearLayout,
            val nameTv: ContrastTextView,
            val subTv: ContrastTextView,
            var boundCity: Themes.CitySpec? = null
        )
        val slotPairs = ArrayList<Pair<LinearLayout, List<CitySlot>>>()
        val idleCityCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, false, settings.tileColor)
        val focusedCityCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, true, settings.tileColor)
        val idleCityPri = Themes.getAdaptiveTextColor(idleCityCols, false, settings.accentColor, backdropOverride = dialogBackdrop)
        val idleCitySec = Themes.getAdaptiveTextColor(idleCityCols, true, settings.accentColor, backdropOverride = dialogBackdrop)
        val focusedCityPri = Themes.getAdaptiveTextColor(focusedCityCols, false, settings.accentColor, backdropOverride = dialogBackdrop)
        val focusedCitySec = Themes.getAdaptiveTextColor(focusedCityCols, true, settings.accentColor, backdropOverride = dialogBackdrop)
        val renderCityRows: (List<Themes.CitySpec>, String) -> Unit = { list, heading ->
            headingTv.text = heading
            val chunks = list.chunked(2)
            while (slotPairs.size < chunks.size) {
                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    clipChildren = false
                    clipToPadding = false
                }
                val pairSlots = (0..1).map { colIdx ->
                    val nameTv = ContrastTextView(context).apply {
                        LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(idleCityPri)
                        Themes.applySurfaceTextShadow(this, idleCityCols, backdropOverride = dialogBackdrop)
                    }
                    val subTv = ContrastTextView(context).apply {
                        LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
                        setTextColor(idleCitySec)
                        Themes.applySurfaceTextShadow(this, idleCityCols, backdropOverride = dialogBackdrop)
                    }
                    lateinit var slot: CitySlot
                    val rowBtn = LinearLayout(context).apply {
                        orientation = VERTICAL
                        isFocusable = true
                        isClickable = true
                        setPadding(gapH, gapV, gapH, gapV)
                        background = PanelSurfaceKit.glassCardBg(
                            ctx = context,
                            accent = settings.accentColor,
                            active = false,
                            themeKey = settings.tileColor,
                            cornerRadiusDp = 12f
                        )
                        setOnFocusChangeListener { v, f ->
                            shree.tvhome.core.AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 6f)
                            val cols = if (f) focusedCityCols else idleCityCols
                            nameTv.setTextColor(if (f) focusedCityPri else idleCityPri)
                            subTv.setTextColor(if (f) focusedCitySec else idleCitySec)
                            Themes.applySurfaceTextShadow(nameTv, cols, backdropOverride = dialogBackdrop)
                            Themes.applySurfaceTextShadow(subTv, cols, backdropOverride = dialogBackdrop)
                            v.background = PanelSurfaceKit.glassCardBg(
                                ctx = context,
                                accent = settings.accentColor,
                                active = f,
                                themeKey = settings.tileColor,
                                cornerRadiusDp = 12f
                            )
                        }
                        setOnClickListener { slot.boundCity?.let { applySelectedCity(it) } }
                        addView(nameTv)
                        addView(subTv)
                    }
                    slot = CitySlot(rowBtn, nameTv, subTv)
                    row.addView(rowBtn, LayoutParams(0, -2, 1f).apply {
                        if (colIdx == 0) rightMargin = gapH
                    })
                    slot
                }
                suggestionsContainer.addView(row, LayoutParams(-1, -2).apply { bottomMargin = gapV })
                slotPairs.add(row to pairSlots)
            }
            slotPairs.forEachIndexed { rowIdx, (rowView, slots) ->
                val pair = chunks.getOrNull(rowIdx)
                if (pair == null) {
                    rowView.visibility = View.GONE
                } else {
                    rowView.visibility = View.VISIBLE
                    slots.forEachIndexed { colIdx, slot ->
                        val item = pair.getOrNull(colIdx)
                        if (item == null) {
                            slot.boundCity = null
                            slot.btn.visibility = View.INVISIBLE
                            slot.btn.isFocusable = false
                        } else {
                            slot.boundCity = item
                            slot.btn.visibility = View.VISIBLE
                            slot.btn.isFocusable = true
                            slot.nameTv.text = item.name
                            val subStr = listOf(item.admin, item.country).filter { it.isNotBlank() }.joinToString(", ")
                            slot.subTv.text = subStr
                            slot.subTv.visibility = if (subStr.isNotEmpty()) View.VISIBLE else View.GONE
                        }
                    }
                }
            }
        }
        val inputW = LayoutMetrics.dynamicSpace(context, ratio = 0.34f, minDp = 240, maxDp = 420, horizontal = true)
        val input = EditText(context).apply {
            isSingleLine = true
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
            isFocusable = true
            isFocusableInTouchMode = true
            hint = "Search city..."
            setText(if (settings.locationMode == "manual") settings.weatherCity else "")
            setTextColor(primaryCol)
            setHintTextColor(secondaryCol)
            Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
            setPadding(gapH, gapV, gapH, gapV)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            background = PanelSurfaceKit.glassInputBg(context, settings.tileColor, settings.accentColor, cornerRadiusDp = 12f)
        }
        box.addView(input, LayoutParams(inputW, -2).apply { bottomMargin = gapV })
        val statusTv = ContrastTextView(context).apply {
            text = "Choose a city or type 2+ characters"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            setTextColor(secondaryCol)
            Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
            setPadding(0, 0, 0, gapV / 2)
        }
        box.addView(statusTv)
        box.addView(suggestionsContainer)
        renderCityRows(Themes.QUICK_CITIES, "QUICK CITIES")
        dialog.setContentView(scrollWrapper)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim().orEmpty()
                pendingSearchRunnable?.let { uiHandler.removeCallbacks(it) }
                if (q.length < 2) {
                    renderCityRows(Themes.QUICK_CITIES, "QUICK CITIES")
                    statusTv.text = "Choose a city or type 2+ characters"
                } else {
                    statusTv.text = "Searching..."
                    if (bgExecutor.isShutdown) bgExecutor = Executors.newSingleThreadExecutor()
                    val r = Runnable {
                        bgExecutor.execute {
                            val (list, errMsg) = fetchCitySuggestionsWithStatus(q)
                            uiHandler.post {
                                if (!dialog.isShowing) return@post
                                if (errMsg != null) {
                                    statusTv.text = errMsg
                                } else if (list.isEmpty()) {
                                    statusTv.text = "No results"
                                } else {
                                    statusTv.text = "Select city:"
                                    renderCityRows(list, "RESULTS")
                                }
                            }
                        }
                    }
                    pendingSearchRunnable = r
                    uiHandler.postDelayed(r, 300L)
                }
            }
        })
        dialog.setOnDismissListener {
            pendingSearchRunnable?.let { uiHandler.removeCallbacks(it) }
            pendingSearchRunnable = null
            if (activeDialog === dialog) activeDialog = null
        }
        dialog.show()
    }

    private fun fetchCitySuggestions(query: String): List<Themes.CitySpec> =
        fetchCitySuggestionsWithStatus(query).first

    private fun fetchCitySuggestionsWithStatus(query: String): Pair<List<Themes.CitySpec>, String?> {
        try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=6&language=en&format=json"
            val rawResponse = fetchUrl(url)
            val json = JSONObject(rawResponse)
            val arr = json.optJSONArray("results")
            if (arr != null && arr.length() > 0) {
                val out = ArrayList<Themes.CitySpec>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    out.add(
                        Themes.CitySpec(
                            name = obj.optString("name"),
                            admin = obj.optString("admin1"),
                            country = obj.optString("country"),
                            lat = obj.optDouble("latitude", 0.0),
                            lon = obj.optDouble("longitude", 0.0)
                        )
                    )
                }
                return out to null
            }
        } catch (_: Exception) {}
        return try {
            @Suppress("DEPRECATION")
            val addresses = Geocoder(context, Locale.getDefault()).getFromLocationName(query, 6)
            if (!addresses.isNullOrEmpty()) {
                val out = addresses.mapNotNull { addr ->
                    val cName = addr.locality ?: addr.subAdminArea ?: addr.featureName ?: return@mapNotNull null
                    Themes.CitySpec(
                        name = cName,
                        admin = addr.adminArea ?: "",
                        country = addr.countryName ?: "",
                        lat = addr.latitude,
                        lon = addr.longitude
                    )
                }
                if (out.isNotEmpty()) out to null else emptyList<Themes.CitySpec>() to null
            } else {
                emptyList<Themes.CitySpec>() to null
            }
        } catch (e: Exception) {
            emptyList<Themes.CitySpec>() to (e.message ?: "Network unavailable")
        }
    }

    // Updates clock face spec, theme-adaptive glass surface, colorful badges, and display-proportional sizing.
    fun refreshStyle() {
        val accent = settings.accentColor
        val accentSpec = Themes.getAccentSpec(accent, settings.accentName)
        val containerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, accent, elevated = false)
        val primaryCol = Themes.getPanelTextColor(settings.tileColor, accent, elevated = false)
        val cardCols = PanelSurfaceKit.glassCardFillColors(accent, active = false, themeKey = settings.tileColor)

        digitalTimeTv.setTextColor(primaryCol)
        Themes.applyPanelTextShadow(digitalTimeTv, settings.tileColor, accent, elevated = false, strong = true)

        val accentFill = accentSpec.gradientColors.map { LayoutMetrics.withAlpha(it, 215) }.toIntArray()
        amPmTv.background = PanelSurfaceKit.crystalGlassBg(
            ctx = context,
            fillColors = accentFill,
            accent = accent,
            focused = true,
            cornerRadiusDp = 999f,
            strokeDp = 0.85f
        )
        Themes.applyImageTextShadow(amPmTv, accentFill, accent, backdropOverride = containerBackdrop)

        datePillTv.setTextColor(Themes.getAdaptiveTextColor(cardCols, secondary = false, accentColor = accent, backdropOverride = containerBackdrop))
        Themes.applySurfaceTextShadow(datePillTv, cardCols, backdropOverride = containerBackdrop)
        datePillTv.background = PanelSurfaceKit.glassPillBg(context, accent, focused = false, themeKey = settings.tileColor)

        tempTv.setTextColor(Themes.getAdaptiveTextColor(cardCols, secondary = false, accentColor = accent, backdropOverride = containerBackdrop))
        Themes.applySurfaceTextShadow(tempTv, cardCols, strong = true, backdropOverride = containerBackdrop)
        condTv.setTextColor(Themes.getAdaptiveHighlightTextColor(cardCols, accentSpec.gradientColors.lastOrNull() ?: accent, backdropOverride = containerBackdrop))
        Themes.applySurfaceTextShadow(condTv, cardCols, backdropOverride = containerBackdrop)
        cityTv.setTextColor(Themes.getAdaptiveTextColor(cardCols, secondary = false, accentColor = accent, backdropOverride = containerBackdrop))
        Themes.applySurfaceTextShadow(cityTv, cardCols, backdropOverride = containerBackdrop)
        cityChip.background = PanelSurfaceKit.glassCardBg(
            ctx = context,
            accent = accent,
            active = false,
            themeKey = settings.tileColor,
            cornerRadiusDp = 10f
        )

        clockFaceView.updateSpec(
            newSpec = Themes.getClockStyle(settings.clockStyle),
            newAccentSpec = accentSpec,
            themeKey = settings.tileColor
        )

        background = PanelSurfaceKit.glassContainerBg(
            ctx = context,
            themeKey = settings.tileColor,
            accent = accent,
            cornerRadiusDp = 22f,
            elevated = false
        )
        weatherCapsule.background = weatherCapsuleBg(accent)

        val minWidth = Themes.PANEL_WIDTH_OPTIONS.first()
        val isNarrow = settings.panelWidthPct <= minWidth + 2
        val ratio = if (isNarrow) 0.17f else 0.22f
        val dialSize = LayoutMetrics.dynamicSpace(context, ratio = ratio, minDp = 104, maxDp = 178, horizontal = false)
        clockFaceView.layoutParams?.let { lp ->
            lp.width = dialSize
            lp.height = dialSize
        }
        val fontScale = if (isNarrow) 0.82f else 1.0f
        LayoutMetrics.applyDynamicTextSize(digitalTimeTv, LayoutMetrics.TypeRole.CLOCK_TIME, fontScale)
        LayoutMetrics.applyDynamicTextSize(amPmTv, LayoutMetrics.TypeRole.MICRO, if (isNarrow) 0.88f else 1.0f)
        LayoutMetrics.applyDynamicTextSize(datePillTv, LayoutMetrics.TypeRole.CAPTION, if (isNarrow) 0.88f else 1.0f)
        LayoutMetrics.applyDynamicTextSize(weatherIconTv, LayoutMetrics.TypeRole.WEATHER_ICON, if (isNarrow) 0.84f else 1.0f)
        LayoutMetrics.applyDynamicTextSize(tempTv, LayoutMetrics.TypeRole.WEATHER_TEMP, fontScale)
        LayoutMetrics.applyDynamicTextSize(condTv, LayoutMetrics.TypeRole.CAPTION, if (isNarrow) 0.88f else 1.0f)
        LayoutMetrics.applyDynamicTextSize(cityTv, LayoutMetrics.TypeRole.MICRO, if (isNarrow) 0.88f else 1.0f)
        clockFaceView.requestLayout()

        val savedCity = settings.prefs.getString(AppSettings.PREF_CACHED_CITY, settings.weatherCity.ifBlank { "Auto Location" })
        val modeTag = if (settings.locationMode == "manual") "Manual" else "Auto"
        cityTv.text = "$savedCity • $modeTag ▾"
    }

    // Fetches weather safely off the UI thread using manual coordinates or automatic timezone/locale fallback.
    fun triggerWeatherRefresh(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastWeatherFetchMs < 20 * 60 * 1000L) return
        lastWeatherFetchMs = now
        if (bgExecutor.isShutdown) bgExecutor = Executors.newSingleThreadExecutor()
        val appCtx = context.applicationContext
        bgExecutor.execute {
            try {
                val isManual = settings.locationMode == "manual"
                var lat = if (isManual) settings.prefs.getFloat(AppSettings.PREF_SAVED_LAT, 0f).toDouble() else 0.0
                var lon = if (isManual) settings.prefs.getFloat(AppSettings.PREF_SAVED_LON, 0f).toDouble() else 0.0
                var cityName = if (isManual) settings.weatherCity.trim() else ""
                if (cityName.isNotEmpty() && (lat == 0.0 || lon == 0.0)) {
                    val found = fetchCitySuggestions(cityName).firstOrNull()
                    if (found != null) {
                        lat = found.lat
                        lon = found.lon
                        cityName = found.name
                        settings.prefs.edit()
                            .putFloat(AppSettings.PREF_SAVED_LAT, lat.toFloat())
                            .putFloat(AppSettings.PREF_SAVED_LON, lon.toFloat())
                            .apply()
                    }
                }
                if (lat == 0.0 && lon == 0.0) {
                    val tzCity = TimeZone.getDefault().id
                        .substringAfterLast('/')
                        .replace('_', ' ')
                        .takeIf { it.isNotBlank() && it != "GMT" && it != "UTC" }
                    val fallbackQuery = tzCity ?: Locale.getDefault().displayCountry
                    if (fallbackQuery.isNotBlank()) {
                        val resolved = fetchCitySuggestions(fallbackQuery).firstOrNull()
                        if (resolved != null) {
                            lat = resolved.lat
                            lon = resolved.lon
                            if (cityName.isEmpty()) cityName = resolved.name
                        }
                    }
                }
                val wUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code"
                val wJson = JSONObject(fetchUrl(wUrl))
                val cw = wJson.optJSONObject("current") ?: return@execute
                if (!cw.has("temperature_2m")) return@execute
                val temp = "${cw.getDouble("temperature_2m").toInt()}°C"
                val code = cw.optInt("weather_code", 0)
                val (emoji, desc) = decodeWeatherCode(code)
                val modeTag = if (isManual) "Manual" else "Auto"
                val displayCity = cityName.ifBlank { appCtx.getString(android.R.string.unknownName) }
                settings.prefs.edit()
                    .putString(AppSettings.PREF_CACHED_TEMP, temp)
                    .putString(AppSettings.PREF_CACHED_COND, desc)
                    .putString(AppSettings.PREF_CACHED_CITY, displayCity)
                    .putInt(AppSettings.PREF_CACHED_WEATHER_CODE, code)
                    .apply()
                uiHandler.post {
                    weatherIconTv.text = emoji
                    tempTv.text = temp
                    condTv.text = desc
                    cityTv.text = "$displayCity • $modeTag ▾"
                }
            } catch (_: Exception) {}
        }
    }

    private fun fetchUrl(urlStr: String): String {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android TV; shree_tvhome)")
            conn.setRequestProperty("Accept", "application/json")
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun decodeWeatherCode(code: Int): Pair<String, String> {
        val matched = Themes.WEATHER_VISUAL_SPECS.find { code in it.range }
        return if (matched != null) matched.emoji to matched.label else "⛅" to "Pleasant Weather"
    }

    private fun updateTimeDisplay() {
        timeDateHolder.time = System.currentTimeMillis()
        digitalTimeTv.text = fmtTime.format(timeDateHolder)
        amPmTv.text = fmtAmPm.format(timeDateHolder).uppercase(Locale.ROOT)
        datePillTv.text = fmtDate.format(timeDateHolder).uppercase(Locale.ROOT)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (bgExecutor.isShutdown) bgExecutor = Executors.newSingleThreadExecutor()
        settings.addStyleListener(styleSyncListener)
        uiHandler.post(clockTicker)
        triggerWeatherRefresh(false)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        settings.removeStyleListener(styleSyncListener)
        uiHandler.removeCallbacks(clockTicker)
        pendingSearchRunnable?.let { uiHandler.removeCallbacks(it) }
        pendingSearchRunnable = null
        activeDialog?.dismiss()
        activeDialog = null
        bgExecutor.shutdownNow()
    }

    // Refined luxury clock face renderer supporting all 6 clock models with zero per-frame allocations.
    private class DynamicClockFaceView(ctx: Context) : View(ctx) {
        private val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val dialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val dialLensSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val coronaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        private val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private val numHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        private val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val barBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        private val serifTypeface = Typeface.create("serif", Typeface.BOLD)
        private val sansTypeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        private val cal = Calendar.getInstance()
        private val shapeRect = RectF()
        private val barRect = RectF()
        private val coronaMatrix = Matrix()
        private val dashEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        private val fmtDigital24 = SimpleDateFormat("HH:mm", Locale.getDefault())
        private val fmtDigitalSec = SimpleDateFormat(":ss", Locale.getDefault())
        private val clockDateHolder = Date()

        private var styleSpec: Themes.ClockStyleSpec = Themes.CLOCK_STYLES.first()
        private var accentSpec: Themes.AccentSpec = Themes.ACCENTS.first()
        private var currentThemeKey = Themes.THEMES.first().key
        private var cachedW = 0f
        private var cachedH = 0f
        private var cachedSpecKey = ""
        private var cachedAccent = 0
        private var cachedThemeKey = ""
        private var cachedBackdropAvg = 0
        private var dialPrimaryText = Color.WHITE
        private var dialMutedText = Color.LTGRAY
        private var dialHaloCol = Color.BLACK
        private var dialHighlightCol = Color.CYAN
        private var dialHaloStrength = 1.0f

        fun updateSpec(newSpec: Themes.ClockStyleSpec, newAccentSpec: Themes.AccentSpec, themeKey: String) {
            styleSpec = newSpec
            accentSpec = newAccentSpec
            currentThemeKey = themeKey
            cachedSpecKey = ""
            invalidate()
        }

        private fun ensureDialShaders(w: Float, h: Float, r: Float, spec: Themes.ClockStyleSpec) {
            val curBackdropAvg = Themes.getActiveBackdropAvgColor()
            if (w == cachedW &&
                h == cachedH &&
                spec.key == cachedSpecKey &&
                accentSpec.color == cachedAccent &&
                currentThemeKey == cachedThemeKey &&
                curBackdropAvg == cachedBackdropAvg
            ) return
            cachedW = w
            cachedH = h
            cachedSpecKey = spec.key
            cachedAccent = accentSpec.color
            cachedThemeKey = currentThemeKey
            cachedBackdropAvg = curBackdropAvg

            val containerBackdrop = Themes.resolvePanelBackdrop(currentThemeKey, accentSpec.color, elevated = false)
            val themeColors = Themes.getTheme(currentThemeKey).normalColors
            val isLight = Themes.isLightSurface(themeColors) && !spec.showCoronaHalo
            val cTop = if (isLight) Color.argb(165, 245, 250, 255) else LayoutMetrics.blendWithAccent(themeColors.first(), accentSpec.color, 0.16f, 92)
            val cMid = if (isLight) Color.argb(135, 220, 234, 250) else Color.argb(64, 16, 26, 56)
            val cEdge = if (isLight) Color.argb(112, 192, 214, 242) else Color.argb(42, 8, 14, 34)

            val dialSurface = if (spec.showDialFace) {
                intArrayOf(cTop, cMid, cEdge)
            } else {
                intArrayOf(LayoutMetrics.withAlpha(accentSpec.color, 28), Color.argb(12, 0, 0, 0))
            }
            dialPrimaryText = Themes.getAdaptiveTextColor(dialSurface, secondary = false, accentColor = accentSpec.color, backdropOverride = containerBackdrop)
            dialMutedText = Themes.getAdaptiveTextColor(dialSurface, secondary = true, accentColor = accentSpec.color, backdropOverride = containerBackdrop)
            dialHaloCol = Themes.getContrastHaloColor(currentThemeKey, dialPrimaryText, containerBackdrop, dialSurface)
            dialHaloStrength = Themes.computeDynamicHaloStrength(dialPrimaryText, dialSurface, strong = false, backdropOverride = containerBackdrop)
            val secEndCol = accentSpec.gradientColors.lastOrNull() ?: accentSpec.color
            dialHighlightCol = Themes.getAdaptiveHighlightTextColor(dialSurface, secEndCol, backdropOverride = containerBackdrop)

            if (spec.showDialFace) {
                dialPaint.shader = if (spec.showDigitalReadout && !spec.showActivityRings) {
                    LinearGradient(
                        0f, 0f, w, h,
                        intArrayOf(cTop, cMid, cEdge),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                } else {
                    RadialGradient(
                        w / 2f, h * 0.42f, r,
                        intArrayOf(cTop, cMid, cEdge),
                        floatArrayOf(0f, 0.72f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
            } else {
                dialPaint.shader = RadialGradient(
                    w / 2f, h / 2f, r,
                    intArrayOf(LayoutMetrics.withAlpha(accentSpec.color, 28), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
            }
            dialLensSheenPaint.shader = LinearGradient(
                0f, 0f, 0f, h * 0.56f,
                intArrayOf(
                    Color.argb(if (isLight) 68 else 48, 255, 255, 255),
                    Color.argb(12, 255, 255, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )

            bezelPaint.shader = SweepGradient(
                w / 2f, h / 2f,
                intArrayOf(
                    accentSpec.gradientColors.first(),
                    accentSpec.gradientColors.last(),
                    Color.WHITE,
                    accentSpec.gradientColors.first()
                ),
                floatArrayOf(0f, 0.38f, 0.68f, 1f)
            )
            if (spec.showCoronaHalo) {
                coronaPaint.shader = SweepGradient(
                    w / 2f, h / 2f,
                    intArrayOf(
                        Color.argb(235, 255, 224, 118),
                        LayoutMetrics.withAlpha(accentSpec.color, 210),
                        Color.argb(120, 128, 195, 255),
                        Color.argb(235, 255, 224, 118)
                    ),
                    null
                )
            }
            barFillPaint.shader = LinearGradient(
                w * 0.22f, 0f, w * 0.78f, 0f,
                accentSpec.gradientColors, null, Shader.TileMode.CLAMP
            )
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val cx = w / 2f
            val cy = h / 2f
            val r = minOf(cx, cy) - LayoutMetrics.dpF(context, 4f)
            if (r <= 0f) return

            val spec = styleSpec
            ensureDialShaders(w, h, r, spec)
            val accent = accentSpec.color
            val accentMid = accentSpec.gradientColors.getOrElse(1) { accent }
            val accentEnd = accentSpec.gradientColors.lastOrNull() ?: accent

            cal.timeInMillis = System.currentTimeMillis()
            val sec = cal.get(Calendar.SECOND)
            val min = cal.get(Calendar.MINUTE) + sec / 60f
            val hr = (cal.get(Calendar.HOUR) % 12) + min / 60f

            if (spec.showDigitalReadout && !spec.showActivityRings) {
                val pad = LayoutMetrics.dpF(context, 6f)
                shapeRect.set(pad, pad, w - pad, h - pad)
                val dialCorner = r * spec.cornerRadiusRatio
                canvas.drawRoundRect(shapeRect, dialCorner, dialCorner, dialPaint)
                canvas.drawRoundRect(shapeRect, dialCorner, dialCorner, dialLensSheenPaint)
            } else {
                canvas.drawCircle(cx, cy, r, dialPaint)
                if (spec.showDialFace) {
                    canvas.drawCircle(cx, cy, r, dialLensSheenPaint)
                }
            }

            if (spec.showCoronaHalo) {
                coronaMatrix.setRotate(sec * 6f, cx, cy)
                coronaPaint.shader?.setLocalMatrix(coronaMatrix)
                coronaPaint.strokeWidth = LayoutMetrics.dpF(context, 5.5f)
                coronaPaint.alpha = 115
                canvas.drawCircle(cx, cy, r * 0.96f, coronaPaint)

                coronaPaint.strokeWidth = LayoutMetrics.dpF(context, 2.2f)
                coronaPaint.alpha = 240
                canvas.drawCircle(cx, cy, r * 0.92f, coronaPaint)
            } else if (spec.showBezelRing) {
                if (spec.showDigitalReadout && !spec.showActivityRings) {
                    val pad = LayoutMetrics.dpF(context, 6f)
                    shapeRect.set(pad, pad, w - pad, h - pad)
                    bezelPaint.strokeWidth = LayoutMetrics.dpF(context, 2.4f)
                    canvas.drawRoundRect(shapeRect, r * spec.cornerRadiusRatio, r * spec.cornerRadiusRatio, bezelPaint)
                } else {
                    bezelPaint.strokeWidth = LayoutMetrics.dpF(context, 2.8f)
                    canvas.drawCircle(cx, cy, r, bezelPaint)
                }
            }

            if (spec.dashedOuterRing) {
                innerRingPaint.style = Paint.Style.STROKE
                innerRingPaint.strokeWidth = LayoutMetrics.dpF(context, 1.8f)
                innerRingPaint.color = LayoutMetrics.withAlpha(accent, 165)
                innerRingPaint.pathEffect = dashEffect
                canvas.drawCircle(cx, cy, r * spec.outerRingRatio, innerRingPaint)
                innerRingPaint.pathEffect = null

                innerRingPaint.strokeWidth = LayoutMetrics.dpF(context, 1.0f)
                innerRingPaint.color = LayoutMetrics.withAlpha(dialMutedText, 75)
                canvas.drawCircle(cx, cy, r * spec.innerRingRatio, innerRingPaint)

                // Orbiting seconds satellite dot gliding around the outer dashed orbit ring.
                val satRad = Math.toRadians((sec * 6f - 90f).toDouble())
                val satX = (cx + cos(satRad) * r * spec.outerRingRatio).toFloat()
                val satY = (cy + sin(satRad) * r * spec.outerRingRatio).toFloat()
                handPaint.style = Paint.Style.FILL
                handPaint.color = LayoutMetrics.withAlpha(accentEnd, 95)
                canvas.drawCircle(satX, satY, LayoutMetrics.dpF(context, 6f), handPaint)
                handPaint.color = accent
                canvas.drawCircle(satX, satY, LayoutMetrics.dpF(context, 3.2f), handPaint)
            } else if (spec.showDialFace && !spec.showDigitalReadout && !spec.showActivityRings) {
                innerRingPaint.style = Paint.Style.STROKE
                innerRingPaint.strokeWidth = LayoutMetrics.dpF(context, 1f)
                innerRingPaint.color = LayoutMetrics.withAlpha(dialMutedText, 65)
                canvas.drawCircle(cx, cy, r * spec.innerRingRatio * 0.72f, innerRingPaint)
            }

            if (spec.showActivityRings) {
                val hrSweep = (hr / 12f) * 360f
                val minSweep = (min / 60f) * 360f
                val secSweep = (sec / 60f) * 360f
                val sw = LayoutMetrics.dpF(context, 4.4f)
                drawRing(canvas, cx, cy, r * 0.90f, sw, accent, secSweep, dialMutedText)
                drawRing(canvas, cx, cy, r * 0.76f, sw, Color.rgb(62, 232, 198), minSweep, dialMutedText)
                drawRing(canvas, cx, cy, r * 0.62f, sw, Color.rgb(255, 194, 72), hrSweep, dialMutedText)
            } else if (spec.showProgressArcs) {
                val secSweep = (sec / 60f) * 360f
                val minSweep = (min / 60f) * 360f
                drawRing(canvas, cx, cy, r * spec.outerRingRatio, LayoutMetrics.dpF(context, 4.6f), accent, secSweep, dialMutedText)
                drawRing(canvas, cx, cy, r * spec.innerRingRatio, LayoutMetrics.dpF(context, 3.2f), Color.rgb(88, 235, 205), minSweep, dialMutedText)
            }

            if (spec.showTicks) {
                for (i in 0 until 60) {
                    val ang = Math.toRadians((i * 6 - 90).toDouble())
                    val isHour = i % 5 == 0
                    val isCardinal = i % 15 == 0
                    tickPaint.strokeWidth = LayoutMetrics.dpF(context, if (isCardinal) 2.6f else if (isHour) 1.8f else 0.9f)
                    tickPaint.color = when {
                        isCardinal -> accentEnd
                        isHour -> accent
                        else -> LayoutMetrics.withAlpha(dialMutedText, 95)
                    }
                    val inner = r * if (isCardinal) 0.78f else if (isHour) 0.81f else 0.85f
                    val outer = r * 0.88f
                    canvas.drawLine(
                        (cx + cos(ang) * inner).toFloat(), (cy + sin(ang) * inner).toFloat(),
                        (cx + cos(ang) * outer).toFloat(), (cy + sin(ang) * outer).toFloat(), tickPaint
                    )
                }
            }

            val drawDialHalo = dialHaloStrength > 0.08f
            if (spec.showNumerals) {
                numPaint.typeface = serifTypeface
                numHaloPaint.typeface = serifTypeface
                numHaloPaint.color = LayoutMetrics.withAlpha(dialHaloCol, (165 * dialHaloStrength.coerceIn(0f, 1f)).toInt().coerceIn(40, 175))
                for (hrNum in 1..12) {
                    val ang = Math.toRadians((hrNum * 30 - 90).toDouble())
                    val isCardinal = hrNum % 3 == 0
                    val sz = r * if (isCardinal) 0.22f else 0.165f
                    numPaint.textSize = sz
                    numHaloPaint.textSize = sz
                    numHaloPaint.strokeWidth = maxOf(LayoutMetrics.dpF(context, 0.6f), sz * 0.085f) * dialHaloStrength
                    numPaint.color = if (isCardinal) dialPrimaryText else dialMutedText
                    val numDist = r * spec.innerRingRatio
                    val nx = (cx + cos(ang) * numDist).toFloat()
                    val ny = (cy + sin(ang) * numDist).toFloat() - ((numPaint.descent() + numPaint.ascent()) / 2f)
                    val s = hrNum.toString()
                    if (drawDialHalo) canvas.drawText(s, nx, ny, numHaloPaint)
                    canvas.drawText(s, nx, ny, numPaint)
                }
            }

            if (spec.showDigitalReadout) {
                clockDateHolder.time = cal.timeInMillis
                val timeStr = fmtDigital24.format(clockDateHolder)
                val secStr = fmtDigitalSec.format(clockDateHolder)
                val scale = if (spec.showActivityRings) 0.66f else 1.0f
                numPaint.typeface = sansTypeface
                numHaloPaint.typeface = sansTypeface
                numHaloPaint.color = LayoutMetrics.withAlpha(dialHaloCol, (165 * dialHaloStrength.coerceIn(0f, 1f)).toInt().coerceIn(40, 175))
                val timeSz = r * 0.40f * scale
                numPaint.textSize = timeSz
                numHaloPaint.textSize = timeSz
                numHaloPaint.strokeWidth = maxOf(LayoutMetrics.dpF(context, 0.7f), timeSz * 0.08f) * dialHaloStrength
                numPaint.color = dialPrimaryText
                val timeY = cy - r * 0.02f * scale
                if (drawDialHalo) canvas.drawText(timeStr, cx, timeY, numHaloPaint)
                canvas.drawText(timeStr, cx, timeY, numPaint)

                val secSz = r * 0.24f * scale
                numPaint.textSize = secSz
                numHaloPaint.textSize = secSz
                numHaloPaint.strokeWidth = maxOf(LayoutMetrics.dpF(context, 0.6f), secSz * 0.085f) * dialHaloStrength
                numPaint.color = dialHighlightCol
                val secY = cy + r * 0.28f * scale
                if (drawDialHalo) canvas.drawText(secStr, cx, secY, numHaloPaint)
                canvas.drawText(secStr, cx, secY, numPaint)

                if (!spec.showActivityRings) {
                    val barW = w * 0.56f
                    val barH = LayoutMetrics.dpF(context, 4.5f)
                    val barY = cy + r * 0.48f
                    barBgPaint.color = LayoutMetrics.withAlpha(dialMutedText, 48)
                    barRect.set(cx - barW / 2f, barY, cx + barW / 2f, barY + barH)
                    canvas.drawRoundRect(barRect, barH, barH, barBgPaint)

                    val progW = barW * (sec / 60f).coerceIn(0.05f, 1f)
                    barRect.set(cx - barW / 2f, barY, (cx - barW / 2f) + progW, barY + barH)
                    canvas.drawRoundRect(barRect, barH, barH, barFillPaint)
                }
            }

            if (spec.showHands) {
                drawHands(canvas, cx, cy, r * spec.handScaleRatio, hr, min, sec, dialPrimaryText, accentMid, accentEnd)
            }
        }

        private fun drawRing(
            canvas: Canvas, cx: Float, cy: Float, radius: Float,
            strokeW: Float, color: Int, sweepDeg: Float, trackCol: Int
        ) {
            arcPaint.style = Paint.Style.STROKE
            arcPaint.strokeWidth = strokeW
            arcPaint.color = LayoutMetrics.withAlpha(trackCol, 38)
            shapeRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
            canvas.drawArc(shapeRect, 0f, 360f, false, arcPaint)
            arcPaint.color = color
            canvas.drawArc(shapeRect, -90f, sweepDeg, false, arcPaint)
        }

        private fun drawHands(
            canvas: Canvas, cx: Float, cy: Float, r: Float,
            hr: Float, min: Float, sec: Int,
            primaryCol: Int, minCol: Int, secCol: Int
        ) {
            drawHand(canvas, cx, cy, (hr * 30f - 90f), r * 0.46f, 0f, 4.2f, primaryCol)
            drawHand(canvas, cx, cy, (min * 6f - 90f), r * 0.68f, 0f, 2.6f, minCol)
            drawHand(canvas, cx, cy, (sec * 6f - 90f), r * 0.78f, r * 0.14f, 1.4f, secCol)
            handPaint.style = Paint.Style.FILL
            handPaint.color = secCol
            canvas.drawCircle(cx, cy, LayoutMetrics.dpF(context, 4.8f), handPaint)
            handPaint.color = primaryCol
            canvas.drawCircle(cx, cy, LayoutMetrics.dpF(context, 2.0f), handPaint)
        }

        private fun drawHand(canvas: Canvas, cx: Float, cy: Float, deg: Float, len: Float, tail: Float, strokeDp: Float, col: Int) {
            val rad = Math.toRadians(deg.toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            handPaint.style = Paint.Style.STROKE
            handPaint.strokeWidth = LayoutMetrics.dpF(context, strokeDp)
            handPaint.color = col
            canvas.drawLine(cx - cosA * tail, cy - sinA * tail, cx + cosA * len, cy + sinA * len, handPaint)
        }
    }
}
