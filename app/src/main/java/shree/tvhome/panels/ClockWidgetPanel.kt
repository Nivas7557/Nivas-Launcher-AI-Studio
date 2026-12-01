// Important instructions:
// - Render a visible, well-proportioned Clock Widget Settings & Live Preview stage without clipping the analog/digital dial.
// - Drive clock styles and location modes directly from Themes (single source of truth).

package shree.tvhome.panels

import android.content.Context
import android.widget.LinearLayout
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import shree.tvhome.design.ClockWeatherCardDesign

object ClockWidgetPanel {

    // Builds the Clock Widget Settings panel with a live preview stage, style track, and location controls.
    fun build(
        context: Context,
        panel: LinearLayout,
        settings: AppSettings,
        onLiveRefresh: () -> Unit,
        onBack: () -> Unit
    ): PanelSurfaceKit.PanelLifecycle {
        panel.clipChildren = false
        panel.clipToPadding = false

        val gapV = LayoutMetrics.dynamicSpace(context, ratio = 0.01f, minDp = 6, maxDp = 14, horizontal = false)

        PanelSurfaceKit.addSectionHeader(context, panel, settings, "LIVE WIDGET PREVIEW")
        val previewStage = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
            descendantFocusability = LinearLayout.FOCUS_BLOCK_DESCENDANTS
            clipChildren = false
            clipToPadding = false
            background = PanelSurfaceKit.glassCardBg(context, settings.accentColor, false, settings.tileColor)
            val padH = LayoutMetrics.dynamicSpace(context, ratio = 0.010f, minDp = 6, maxDp = 12, horizontal = true)
            val padV = LayoutMetrics.dynamicSpace(context, ratio = 0.010f, minDp = 6, maxDp = 12, horizontal = false)
            setPadding(padH, padV, padH, padV)
        }
        val previewWidget = ClockWeatherCardDesign(context, settings).apply {
            isFocusable = false
            isClickable = false
            descendantFocusability = LinearLayout.FOCUS_BLOCK_DESCENDANTS
        }
        // Use WRAP_CONTENT (-2) height so the dial, digital time, and weather badge never clip.
        previewStage.addView(previewWidget, LinearLayout.LayoutParams(-1, -2))
        panel.addView(previewStage, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })

        PanelSurfaceKit.addSectionHeader(context, panel, settings, "CLOCK STYLE")
        val findActiveClockStyle = PanelSurfaceKit.addSegmentedTrack(
            ctx = context,
            parent = panel,
            settings = settings,
            options = Themes.CLOCK_STYLES.map { it.key to it.label },
            getSelected = { settings.clockStyle },
            onSelect = { key ->
                settings.clockStyle = key
                previewWidget.refreshStyle()
                onLiveRefresh()
            }
        )

        PanelSurfaceKit.addSectionHeader(context, panel, settings, "LOCATION MODE")
        PanelSurfaceKit.addSegmentedTrack(
            ctx = context,
            parent = panel,
            settings = settings,
            options = Themes.LOCATION_MODES.map { it.key to it.label },
            getSelected = { settings.locationMode },
            onSelect = { key ->
                settings.locationMode = key
                if (key == Themes.LOCATION_MODES.first().key) {
                    settings.weatherCity = ""
                    settings.prefs.edit()
                        .remove(AppSettings.PREF_SAVED_LAT)
                        .remove(AppSettings.PREF_SAVED_LON)
                        .remove(AppSettings.PREF_CACHED_CITY)
                        .apply()
                }
                previewWidget.triggerWeatherRefresh(true)
                onLiveRefresh()
            }
        )

        val resolveCityLabel = {
            settings.weatherCity.ifBlank {
                settings.prefs.getString(AppSettings.PREF_CACHED_CITY, Themes.LOCATION_MODES.first().label)
                    ?: Themes.LOCATION_MODES.first().label
            }
        }
        lateinit var locationRow: LinearLayout
        locationRow = PanelSurfaceKit.makeActionRow(
            context, settings, "📍", "Choose Manual Location", resolveCityLabel()
        ) {
            previewWidget.showLocationSelectorDialog()
        }
        panel.addView(locationRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV })

        panel.addView(
            PanelSurfaceKit.makeActionRow(
                context, settings, "‹", "Back to Customize", "Return to launcher customization", ""
            ) {
                onBack()
            },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gapV * 2 }
        )

        return PanelSurfaceKit.PanelLifecycle(
            onActivated = {
                previewWidget.refreshStyle()
                PanelSurfaceKit.updateActionRow(
                    context, locationRow, "📍", "Choose Manual Location", resolveCityLabel(), settings.accentColor
                )
            },
            findPreferredFocus = findActiveClockStyle
        )
    }
}
