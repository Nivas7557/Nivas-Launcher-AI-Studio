// Important instructions:
// - Discover network transport, IP, gateway/DNS latency probes, and nearby Wi-Fi telemetry natively via OS APIs (zero hardcoded IPs or fallbacks).
// - Reuse persistent metric/hint/SSID row views in-place across broadcasts so focus never resets and zero removeAllViews() rebuilds occur.

package shree.tvhome.panels

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.DeviceSpecs
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import shree.tvhome.design.ContrastTextView
import shree.tvhome.design.VectorGlyphDesign
import java.util.concurrent.Executors

object WifiPanel {

    const val REQ_WIFI_LOCATION = 201
    private val netExecutor = Executors.newSingleThreadExecutor()

    private class WifiRowHolder(
        val root: LinearLayout,
        val badgeView: FrameLayout,
        val glyphView: VectorGlyphDesign,
        val nameTv: ContrastTextView,
        val metaTv: ContrastTextView,
        val arrowTv: ContrastTextView,
        var ssid: String,
        var isCurrent: Boolean,
        var isSecured: Boolean
    )

    // Builds live native network telemetry, OS Wi-Fi controls, and in-place updated nearby Wi-Fi scanner.
    @Suppress("DEPRECATION")
    fun build(ctx: Context, panel: LinearLayout, settings: AppSettings): PanelSurfaceKit.PanelLifecycle {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val initialSnap = DeviceSpecs.getActiveNetworkSnapshot(ctx)
        val initialWifiOn = try { wm?.isWifiEnabled == true } catch (_: Exception) { initialSnap.isWifi }

        val statusCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            isFocusable = true
            background = PanelSurfaceKit.glassCardBg(
                ctx, settings.accentColor, initialSnap.connected || initialWifiOn, settings.tileColor
            )
            setOnFocusChangeListener { v, f ->
                val curOn = try { wm?.isWifiEnabled == true } catch (_: Exception) { false }
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.03f, 7f)
                v.background = PanelSurfaceKit.glassCardBg(
                    ctx, settings.accentColor, f || curOn, settings.tileColor
                )
            }
        }

        val infoCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val primaryColInit = Themes.getPrimaryTextColor(settings.tileColor)
        val secondaryColInit = Themes.getSecondaryTextColor(settings.tileColor)
        val activeColInit = Themes.getActiveGlassTextColor(settings.tileColor, secondary = false)

        val okGreen = Color.rgb(120, 245, 175)
        val warnAmber = Color.rgb(255, 178, 92)
        val okGreenContrast = Themes.getContrastHighlightTextColor(settings.tileColor, okGreen)
        val connectedPillFill = intArrayOf(Color.argb(145, 34, 185, 110), Color.argb(105, 22, 145, 86))

        val titleTv = ContrastTextView(ctx).apply {
            text = initialSnap.transportLabel
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.SUBTITLE)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (initialSnap.connected) activeColInit else primaryColInit)
            Themes.applyCrispTextShadow(this, settings.tileColor)
        }
        val subTv = ContrastTextView(ctx).apply {
            text = formatStatusSubtitle(initialSnap, initialWifiOn)
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (initialSnap.connected) okGreenContrast else secondaryColInit)
            Themes.applyCrispTextShadow(this, settings.tileColor)
        }
        infoCol.addView(titleTv)
        infoCol.addView(subTv)
        statusCard.addView(infoCol, LinearLayout.LayoutParams(0, -2, 1f))

        val togglePill = ContrastTextView(ctx).apply {
            text = if (initialWifiOn) "ON" else if (initialSnap.isEthernet) "LAN" else "OFF"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = Typeface.DEFAULT_BOLD
            val isOn = initialWifiOn || initialSnap.isEthernet
            setPadding(dp(ctx, 12), dp(ctx, 5), dp(ctx, 12), dp(ctx, 5))
            if (isOn) {
                background = PanelSurfaceKit.crystalGlassBg(
                    ctx = ctx,
                    fillColors = connectedPillFill,
                    accent = Color.rgb(46, 232, 138),
                    focused = true,
                    cornerRadiusDp = 14f,
                    strokeDp = 0.9f
                )
                Themes.applyImageTextShadow(this, connectedPillFill)
            } else {
                setTextColor(primaryColInit)
                Themes.applyCrispTextShadow(this, settings.tileColor)
                background = PanelSurfaceKit.glassPillBg(ctx, settings.accentColor, focused = false, themeKey = settings.tileColor)
            }
        }
        statusCard.addView(togglePill)
        panel.addView(statusCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 8) })

        // Persistent button row created once cleanly.
        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        lateinit var renderDynamicWifiContent: () -> Unit
        val refreshBtn = makeGlassBtn(ctx, settings, "Refresh Scan", "refresh") {
            val started = try { wm?.startScan() == true } catch (_: Exception) { false }
            renderDynamicWifiContent()
            Toast.makeText(
                ctx,
                if (started) "Scanning Wi-Fi networks..." else "Network status refreshed",
                Toast.LENGTH_SHORT
            ).show()
        }
        btnRow.addView(refreshBtn, LinearLayout.LayoutParams(0, dp(ctx, 44), 1f).apply {
            rightMargin = dp(ctx, 6)
        })
        val osPanelBtn = makeGlassBtn(ctx, settings, "System Wi-Fi", "gear") {
            openNativeWifiPanel(ctx)
        }
        btnRow.addView(osPanelBtn, LinearLayout.LayoutParams(0, dp(ctx, 44), 1f))
        panel.addView(btnRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 10) })

        // Persistent metric card updated in-place.
        val speedValTv = ContrastTextView(ctx).apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(primaryColInit)
            Themes.applyCrispTextShadow(this, settings.tileColor)
        }
        val ipValTv = ContrastTextView(ctx).apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(primaryColInit)
            Themes.applyCrispTextShadow(this, settings.tileColor)
        }
        val pingValTv = ContrastTextView(ctx).apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(okGreenContrast)
            Themes.applyCrispTextShadow(this, settings.tileColor)
        }
        val speedLblTv = ContrastTextView(ctx).apply {
            text = "LINK SPEED"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
            setTextColor(secondaryColInit)
            Themes.applyCrispTextShadow(this, settings.tileColor)
        }
        val ipLblTv = ContrastTextView(ctx).apply {
            text = "IP ADDRESS"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
            setTextColor(secondaryColInit)
            Themes.applyCrispTextShadow(this, settings.tileColor)
        }
        val pingLblTv = ContrastTextView(ctx).apply {
            text = "GATEWAY PING"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
            setTextColor(secondaryColInit)
            Themes.applyCrispTextShadow(this, settings.tileColor)
        }
        val metricCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
            background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, false, settings.tileColor)
            visibility = View.GONE
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                addView(speedLblTv)
                addView(speedValTv)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                addView(ipLblTv)
                addView(ipValTv)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                addView(pingLblTv)
                addView(pingValTv)
            }, LinearLayout.LayoutParams(0, -2, 0.85f))
        }
        panel.addView(metricCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 10) })

        val nearbyHeaderTv = ContrastTextView(ctx).apply {
            text = "NEARBY WI-FI NETWORKS"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Themes.getContrastHighlightTextColor(settings.tileColor, settings.accentColor))
            Themes.applyCrispTextShadow(this, settings.tileColor)
            letterSpacing = 0.08f
        }
        panel.addView(nearbyHeaderTv, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) })

        val permBtn = makeGlassBtn(ctx, settings, "Allow Location to Scan Wi-Fi", "pin") {
            (ctx as? Activity)?.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), REQ_WIFI_LOCATION)
        }.apply { visibility = View.GONE }
        panel.addView(permBtn, LinearLayout.LayoutParams(-1, dp(ctx, 44)).apply { bottomMargin = dp(ctx, 8) })

        val emptyHintTv = ContrastTextView(ctx).apply {
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            setTextColor(secondaryColInit)
            Themes.applyCrispTextShadow(this, settings.tileColor)
            setPadding(dp(ctx, 4), dp(ctx, 8), dp(ctx, 4), dp(ctx, 8))
            visibility = View.GONE
        }
        panel.addView(emptyHintTv, LinearLayout.LayoutParams(-1, -2))

        val networksBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        panel.addView(networksBox, LinearLayout.LayoutParams(-1, -2))

        val rowPool = HashMap<String, WifiRowHolder>()
        var lastProbeKey = ""

        renderDynamicWifiContent = {
            val primaryCol = Themes.getPrimaryTextColor(settings.tileColor)
            val secondaryCol = Themes.getSecondaryTextColor(settings.tileColor)
            val activeCol = Themes.getActiveGlassTextColor(settings.tileColor, secondary = false)
            val snap = DeviceSpecs.getActiveNetworkSnapshot(ctx)
            val curWifiOn = try { wm?.isWifiEnabled == true } catch (_: Exception) { snap.isWifi }

            statusCard.background = PanelSurfaceKit.glassCardBg(
                ctx, settings.accentColor, statusCard.hasFocus() || snap.connected || curWifiOn, settings.tileColor
            )
            titleTv.text = when {
                snap.ssid.isNotEmpty() -> snap.ssid
                snap.connected -> snap.transportLabel
                curWifiOn -> "Wi-Fi Enabled"
                else -> "Wi-Fi Turned Off"
            }
            titleTv.setTextColor(if (snap.connected || statusCard.hasFocus()) activeCol else primaryCol)
            Themes.applyCrispTextShadow(titleTv, settings.tileColor)
            subTv.text = formatStatusSubtitle(snap, curWifiOn)
            subTv.setTextColor(if (snap.connected) Themes.getContrastHighlightTextColor(settings.tileColor, okGreen) else secondaryCol)
            Themes.applyCrispTextShadow(subTv, settings.tileColor)
            togglePill.text = when {
                curWifiOn -> "ON"
                snap.isEthernet -> "LAN"
                else -> "OFF"
            }
            val isOn = curWifiOn || snap.isEthernet
            if (isOn) {
                togglePill.background = PanelSurfaceKit.crystalGlassBg(
                    ctx = ctx,
                    fillColors = connectedPillFill,
                    accent = Color.rgb(46, 232, 138),
                    focused = true,
                    cornerRadiusDp = 14f,
                    strokeDp = 0.9f
                )
                Themes.applyImageTextShadow(togglePill, connectedPillFill)
            } else {
                togglePill.setTextColor(primaryCol)
                Themes.applyCrispTextShadow(togglePill, settings.tileColor)
                togglePill.background = PanelSurfaceKit.glassPillBg(ctx, settings.accentColor, focused = false, themeKey = settings.tileColor)
            }

            metricCard.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, false, settings.tileColor)
            speedLblTv.setTextColor(secondaryCol); Themes.applyCrispTextShadow(speedLblTv, settings.tileColor)
            ipLblTv.setTextColor(secondaryCol); Themes.applyCrispTextShadow(ipLblTv, settings.tileColor)
            pingLblTv.setTextColor(secondaryCol); Themes.applyCrispTextShadow(pingLblTv, settings.tileColor)
            speedValTv.setTextColor(primaryCol); Themes.applyCrispTextShadow(speedValTv, settings.tileColor)
            ipValTv.setTextColor(primaryCol); Themes.applyCrispTextShadow(ipValTv, settings.tileColor)
            nearbyHeaderTv.setTextColor(Themes.getContrastHighlightTextColor(settings.tileColor, settings.accentColor))
            Themes.applyCrispTextShadow(nearbyHeaderTv, settings.tileColor)
            emptyHintTv.setTextColor(secondaryCol)
            Themes.applyCrispTextShadow(emptyHintTv, settings.tileColor)

            if (snap.connected) {
                metricCard.visibility = View.VISIBLE
                speedValTv.text = when {
                    snap.linkSpeedMbps > 0 -> "${snap.linkSpeedMbps} Mbps"
                    snap.downstreamKbps >= 1000 -> "${snap.downstreamKbps / 1000} Mbps"
                    snap.downstreamKbps > 0 -> "${snap.downstreamKbps} kbps"
                    else -> "--"
                }
                ipValTv.text = snap.ipAddress.ifBlank { "--" }
                val probeKey = "${snap.ssid}|${snap.ipAddress}|${snap.probeHosts.joinToString(",")}"
                if (snap.probeHosts.isEmpty()) {
                    pingValTv.text = "--"
                } else if (probeKey != lastProbeKey) {
                    lastProbeKey = probeKey
                    pingValTv.text = "..."
                    netExecutor.execute {
                        val ms = DeviceSpecs.probeLiveLatencyMs(snap.probeHosts)
                        pingValTv.post {
                            if (!pingValTv.isAttachedToWindow) return@post
                            if (ms != null) {
                                pingValTv.text = "${ms}ms"
                                pingValTv.setTextColor(Themes.getContrastHighlightTextColor(settings.tileColor, okGreen))
                                Themes.applyCrispTextShadow(pingValTv, settings.tileColor)
                            } else {
                                pingValTv.text = if (snap.isValidated) "Online" else "No Route"
                                pingValTv.setTextColor(
                                    Themes.getContrastHighlightTextColor(
                                        settings.tileColor,
                                        if (snap.isValidated) okGreen else warnAmber
                                    )
                                )
                            }
                        }
                    }
                }
            } else {
                metricCard.visibility = View.GONE
            }

            val hasLocPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            permBtn.visibility = if (!hasLocPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) View.VISIBLE else View.GONE

            @SuppressLint("MissingPermission")
            val results = if (hasLocPerm && curWifiOn) {
                try { wm?.scanResults ?: emptyList() } catch (_: Exception) { emptyList() }
            } else emptyList()
            val unique = results
                .filter { !it.SSID.isNullOrBlank() }
                .distinctBy { it.SSID }
                .sortedByDescending { it.level }
                .take(10)

            if (unique.isEmpty()) {
                emptyHintTv.visibility = View.VISIBLE
                emptyHintTv.text = when {
                    !curWifiOn -> "Turn on Wi-Fi above or open System Network Panel to view networks."
                    !hasLocPerm -> "Location permission is needed to list nearby Wi-Fi networks."
                    else -> "No nearby networks found yet. Tap Refresh Scan above."
                }
                for (i in 0 until networksBox.childCount) {
                    networksBox.getChildAt(i).visibility = View.GONE
                }
            } else {
                emptyHintTv.visibility = View.GONE
                val focusedSsid = (networksBox.findFocus()?.tag as? WifiRowHolder)?.ssid
                val targetSsids = unique.map { it.SSID }.toHashSet()
                val stale = rowPool.keys.filter { !targetSsids.contains(it) }
                for (k in stale) {
                    rowPool.remove(k)?.let { networksBox.removeView(it.root) }
                }

                unique.forEachIndexed { targetIdx, scan ->
                    val isCurrent = scan.SSID == snap.ssid && snap.isWifi
                    val isSecured = isSecuredNetwork(scan)
                    val bandLabel = when {
                        scan.frequency >= 5925 -> "6G"
                        scan.frequency >= 4900 -> "5G"
                        scan.frequency in 2400..2500 -> "2.4G"
                        else -> ""
                    }
                    val signalBars = WifiManager.calculateSignalLevel(scan.level, 4)
                    val metaStr = buildString {
                        if (isCurrent) append("Connected • ")
                        if (bandLabel.isNotEmpty()) append(bandLabel).append(" • ")
                        if (isSecured) append("Secured • ")
                        append("${signalBars + 1}/4")
                    }
                    val badgePrimary = when {
                        isCurrent -> okGreen
                        isSecured -> Color.rgb(235, 204, 128)
                        else -> Color.rgb(122, 214, 248)
                    }
                    val badgeSecondary = if (isCurrent) Color.rgb(148, 224, 245) else Color.rgb(154, 198, 245)

                    var holder = rowPool[scan.SSID]
                    if (holder == null) {
                        val badgeSize = dp(ctx, 26)
                        val glyphSize = dp(ctx, 15)
                        val glyphView = VectorGlyphDesign(ctx, "wifi", badgePrimary, badgeSecondary)
                        val badgeView = FrameLayout(ctx).apply {
                            background = PanelSurfaceKit.glassBadgeBg(ctx, badgePrimary, badgeSecondary, cornerRadiusDp = 7f)
                            addView(glyphView, FrameLayout.LayoutParams(glyphSize, glyphSize, Gravity.CENTER))
                        }
                        val nameTv = ContrastTextView(ctx).apply {
                            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
                            typeface = Typeface.DEFAULT_BOLD; isSingleLine = true; ellipsize = TextUtils.TruncateAt.END
                            Themes.applyCrispTextShadow(this, settings.tileColor)
                        }
                        val metaTv = ContrastTextView(ctx).apply {
                            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
                            typeface = Typeface.DEFAULT_BOLD; setPadding(dp(ctx, 6), 0, dp(ctx, 6), 0)
                            Themes.applyCrispTextShadow(this, settings.tileColor)
                        }
                        val arrowTv = ContrastTextView(ctx).apply {
                            text = "›"
                            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.HEADING)
                            typeface = Typeface.DEFAULT_BOLD
                            Themes.applyCrispTextShadow(this, settings.tileColor)
                        }
                        val netRow = LinearLayout(ctx).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
                            isFocusable = true
                            addView(badgeView, LinearLayout.LayoutParams(badgeSize, badgeSize).apply { rightMargin = dp(ctx, 9) })
                            addView(nameTv, LinearLayout.LayoutParams(0, -2, 1f))
                            addView(metaTv)
                            addView(arrowTv)
                        }
                        holder = WifiRowHolder(netRow, badgeView, glyphView, nameTv, metaTv, arrowTv, scan.SSID, isCurrent, isSecured)
                        netRow.tag = holder
                        netRow.setOnFocusChangeListener { v, f ->
                            val h = v.tag as WifiRowHolder
                            AnimationController.animateFocus(v, f, settings.motionStyle, 1.03f, 7f)
                            val rowActive = f || h.isCurrent
                            val actC = Themes.getActiveGlassTextColor(settings.tileColor, secondary = false)
                            val priC = Themes.getPrimaryTextColor(settings.tileColor)
                            val secC = Themes.getSecondaryTextColor(settings.tileColor)
                            v.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, rowActive, settings.tileColor)
                            h.nameTv.setTextColor(if (rowActive) actC else priC)
                            h.metaTv.setTextColor(if (rowActive) actC else secC)
                            h.arrowTv.setTextColor(if (rowActive) actC else secC)
                            Themes.applyCrispTextShadow(h.nameTv, settings.tileColor)
                            Themes.applyCrispTextShadow(h.metaTv, settings.tileColor)
                            Themes.applyCrispTextShadow(h.arrowTv, settings.tileColor)
                        }
                        netRow.setOnClickListener { v ->
                            val h = v.tag as WifiRowHolder
                            showGlossyWifiConnectDialog(ctx, settings, wm, h.ssid, h.isSecured)
                        }
                        rowPool[scan.SSID] = holder
                    }

                    holder.isCurrent = isCurrent
                    holder.isSecured = isSecured
                    holder.glyphView.setIcon("wifi", badgePrimary, badgeSecondary)
                    holder.badgeView.background = PanelSurfaceKit.glassBadgeBg(ctx, badgePrimary, badgeSecondary, cornerRadiusDp = 7f)
                    holder.nameTv.text = if (isCurrent) "✓  ${scan.SSID}" else scan.SSID
                    holder.nameTv.setTextColor(if (isCurrent || holder.root.hasFocus()) activeCol else primaryCol)
                    holder.metaTv.text = metaStr
                    holder.metaTv.setTextColor(if (isCurrent || holder.root.hasFocus()) activeCol else secondaryCol)
                    holder.arrowTv.setTextColor(if (isCurrent || holder.root.hasFocus()) activeCol else secondaryCol)
                    Themes.applyCrispTextShadow(holder.nameTv, settings.tileColor)
                    Themes.applyCrispTextShadow(holder.metaTv, settings.tileColor)
                    Themes.applyCrispTextShadow(holder.arrowTv, settings.tileColor)
                    holder.root.visibility = View.VISIBLE
                    holder.root.background = PanelSurfaceKit.glassCardBg(
                        ctx, settings.accentColor, holder.root.hasFocus() || isCurrent, settings.tileColor
                    )

                    val curIdx = networksBox.indexOfChild(holder.root)
                    if (curIdx == -1) {
                        networksBox.addView(holder.root, targetIdx.coerceAtMost(networksBox.childCount), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) })
                    } else if (curIdx != targetIdx) {
                        networksBox.removeView(holder.root)
                        networksBox.addView(holder.root, targetIdx.coerceAtMost(networksBox.childCount))
                    }
                }

                if (focusedSsid != null) {
                    val fView = rowPool[focusedSsid]?.root
                    if (fView != null && !fView.hasFocus()) fView.requestFocus()
                }
            }
        }

        // Toggle via native Settings.Panel on Android Q+ (or direct radio toggle pre-Q with fallback).
        statusCard.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                openNativeWifiPanel(ctx)
            } else {
                val nowOn = try { wm?.isWifiEnabled == true } catch (_: Exception) { false }
                val toggled = try { wm?.setWifiEnabled(!nowOn) == true } catch (_: Exception) { false }
                if (toggled) renderDynamicWifiContent() else openNativeWifiPanel(ctx)
            }
        }

        renderDynamicWifiContent()

        val netReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (panel.isAttachedToWindow && panel.isShown) renderDynamicWifiContent()
            }
        }
        val styleSyncListener: () -> Unit = {
            if (panel.isAttachedToWindow) renderDynamicWifiContent()
        }
        panel.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            private var registered = false
            override fun onViewAttachedToWindow(v: View) {
                settings.addStyleListener(styleSyncListener)
                if (registered) return
                val filter = IntentFilter().apply {
                    addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
                    addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
                    addAction(ConnectivityManager.CONNECTIVITY_ACTION)
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ctx.registerReceiver(netReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                    } else {
                        ctx.registerReceiver(netReceiver, filter)
                    }
                    registered = true
                } catch (_: Exception) {}
            }
            override fun onViewDetachedFromWindow(v: View) {
                settings.removeStyleListener(styleSyncListener)
                if (!registered) return
                registered = false
                try { ctx.unregisterReceiver(netReceiver) } catch (_: Exception) {}
            }
        })

        return PanelSurfaceKit.PanelLifecycle(
            onActivated = renderDynamicWifiContent,
            findPreferredFocus = {
                rowPool.values.firstOrNull { it.isCurrent && it.root.isShown }?.root
                    ?: if (permBtn.visibility == View.VISIBLE) permBtn else statusCard
            }
        )
    }

    private fun formatStatusSubtitle(snap: DeviceSpecs.NetworkSnapshot, wifiOn: Boolean): String {
        val band = when {
            snap.frequencyMhz >= 5925 -> " • 6 GHz"
            snap.frequencyMhz >= 4900 -> " • 5 GHz"
            snap.frequencyMhz in 2400..2500 -> " • 2.4 GHz"
            else -> ""
        }
        return when {
            snap.connected && snap.isValidated -> "● Online$band • Tap for System Panel"
            snap.connected -> "● Connected (No Internet)$band"
            wifiOn -> "○ Not Connected • Tap for System Panel"
            else -> "○ Tap to open Wi-Fi Controls"
        }
    }

    @Suppress("DEPRECATION")
    private fun isSecuredNetwork(scan: ScanResult): Boolean {
        val cap = scan.capabilities ?: ""
        return cap.contains("WEP") || cap.contains("PSK") || cap.contains("EAP") || cap.contains("SAE")
    }

    private fun openNativeWifiPanel(ctx: Context) {
        val actions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            listOf(
                Settings.Panel.ACTION_WIFI,
                Settings.Panel.ACTION_INTERNET_CONNECTIVITY,
                Settings.ACTION_WIFI_SETTINGS,
                Settings.ACTION_WIRELESS_SETTINGS
            )
        } else {
            listOf(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS)
        }
        val intent = DeviceSpecs.resolveFirstSupportedIntent(ctx, actions)
        if (intent != null) {
            try {
                ctx.startActivity(intent)
                return
            } catch (_: Exception) {}
        }
        Toast.makeText(ctx, "System Wi-Fi settings unavailable on this device", Toast.LENGTH_SHORT).show()
    }

    @Suppress("DEPRECATION")
    private fun showGlossyWifiConnectDialog(
        ctx: Context,
        settings: AppSettings,
        wm: WifiManager?,
        ssid: String,
        requiresPassword: Boolean
    ) {
        if (!requiresPassword) {
            connectToNetwork(ctx, wm, ssid, "")
            return
        }
        val dialog = Dialog(ctx)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val primaryCol = Themes.getPrimaryTextColor(settings.tileColor)
        val secondaryCol = Themes.getSecondaryTextColor(settings.tileColor)

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 22), dp(ctx, 18), dp(ctx, 22), dp(ctx, 18))
            background = PanelSurfaceKit.glassContainerBg(
                ctx = ctx,
                themeKey = settings.tileColor,
                accent = settings.accentColor,
                cornerRadiusDp = 22f,
                elevated = true,
                dialogStrong = true
            )
        }

        val titleRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(ctx, 12))
            val badgeStyle = PanelSurfaceKit.resolveIconBadgeStyle("wifi", settings.accentColor)
            val badgeSize = dp(ctx, 26)
            val glyphSize = dp(ctx, 15)
            addView(FrameLayout(ctx).apply {
                background = PanelSurfaceKit.glassBadgeBg(ctx, badgeStyle.primary, badgeStyle.secondary, cornerRadiusDp = 7f)
                addView(
                    VectorGlyphDesign(ctx, badgeStyle.glyphKey, badgeStyle.primary, badgeStyle.secondary),
                    FrameLayout.LayoutParams(glyphSize, glyphSize, Gravity.CENTER)
                )
            }, LinearLayout.LayoutParams(badgeSize, badgeSize).apply { rightMargin = dp(ctx, 10) })
            addView(ContrastTextView(ctx).apply {
                text = "Connect to $ssid"
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.HEADING)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(primaryCol)
                Themes.applyCrispTextShadow(this, settings.tileColor, strong = true)
            })
        }
        box.addView(titleRow)

        val passInput = EditText(ctx).apply {
            isSingleLine = true
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
            hint = "Enter Wi-Fi Password"
            setTextColor(primaryCol)
            setHintTextColor(secondaryCol)
            Themes.applyCrispTextShadow(this, settings.tileColor)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            background = PanelSurfaceKit.glassInputBg(ctx, settings.tileColor, settings.accentColor, cornerRadiusDp = 12f)
        }
        val inputW = LayoutMetrics.dynamicSpace(ctx, ratio = 0.28f, minDp = 220, maxDp = 340, horizontal = true)
        box.addView(passInput, LinearLayout.LayoutParams(inputW, -2))

        val btnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(
            makeGlassBtn(ctx, settings, "Cancel") { dialog.dismiss() },
            LinearLayout.LayoutParams(0, dp(ctx, 42), 1f).apply { rightMargin = dp(ctx, 8) }
        )

        btnRow.addView(
            makeGlassBtn(ctx, settings, "✓  Connect") {
                connectToNetwork(ctx, wm, ssid, passInput.text.toString())
                dialog.dismiss()
            },
            LinearLayout.LayoutParams(0, dp(ctx, 42), 1.2f)
        )

        box.addView(btnRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(ctx, 14) })
        dialog.setContentView(box)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }

    @Suppress("DEPRECATION")
    private fun connectToNetwork(ctx: Context, wm: WifiManager?, ssid: String, pwd: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val spec = WifiNetworkSpecifier.Builder().setSsid(ssid).apply {
                if (pwd.isNotEmpty()) setWpa2Passphrase(pwd)
            }.build()
            val req = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .setNetworkSpecifier(spec)
                .build()
            val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.requestNetwork(req, ConnectivityManager.NetworkCallback())
        } else if (wm != null) {
            val conf = android.net.wifi.WifiConfiguration().apply {
                SSID = "\"$ssid\""
                if (pwd.isNotEmpty()) preSharedKey = "\"$pwd\""
                else allowedKeyManagement.set(android.net.wifi.WifiConfiguration.KeyMgmt.NONE)
            }
            val netId = wm.addNetwork(conf)
            if (netId != -1) {
                wm.disconnect()
                wm.enableNetwork(netId, true)
                wm.reconnect()
            }
        }
        Toast.makeText(ctx, "Connecting to $ssid...", Toast.LENGTH_SHORT).show()
    }

    private fun makeGlassBtn(
        ctx: Context,
        settings: AppSettings,
        label: String,
        glyphKey: String? = null,
        onClick: () -> Unit
    ) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(dp(ctx, 10), 0, dp(ctx, 10), 0)
        isFocusable = true
        isClickable = true
        if (glyphKey != null) {
            val style = PanelSurfaceKit.resolveIconBadgeStyle(glyphKey, settings.accentColor)
            val gSize = dp(ctx, 15)
            addView(
                VectorGlyphDesign(ctx, style.glyphKey, style.primary, style.secondary),
                LinearLayout.LayoutParams(gSize, gSize).apply { rightMargin = dp(ctx, 7) }
            )
        }
        val tv = ContrastTextView(ctx).apply {
            text = label
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        addView(tv)
        val syncBtn = {
            val normalCol = Themes.getPrimaryTextColor(settings.tileColor)
            val activeCol = Themes.getActiveGlassTextColor(settings.tileColor, secondary = false)
            val focused = hasFocus()
            background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, focused, settings.tileColor)
            tv.setTextColor(if (focused) activeCol else normalCol)
            Themes.applyCrispTextShadow(tv, settings.tileColor)
        }
        syncBtn()
        settings.addStyleListener(syncBtn)
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(syncBtn) }
        })
        setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 6f)
            syncBtn()
        }
        setOnClickListener { onClick() }
    }

    private fun dp(ctx: Context, v: Int): Int = LayoutMetrics.dp(ctx, v)
}
