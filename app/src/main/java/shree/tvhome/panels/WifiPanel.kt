// Important instructions:
// - Discover network transport, IP, gateway/DNS latency probes, and nearby Wi-Fi telemetry natively via OS APIs (zero hardcoded IPs or fallbacks).
// - Support Android Q+ native Settings.Panel / System Wi-Fi settings and live BroadcastReceiver updates while preserving glass cards.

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
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.WifiConfiguration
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
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.DeviceSpecs
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import java.util.concurrent.Executors

object WifiPanel {

    const val REQ_WIFI_LOCATION = 201
    private val netExecutor = Executors.newSingleThreadExecutor()

    // Builds live native network telemetry, OS Wi-Fi controls, and nearby Wi-Fi scanner.
    @Suppress("DEPRECATION")
    fun build(ctx: Context, panel: LinearLayout, settings: AppSettings) {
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
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.02f, 4f)
                v.background = PanelSurfaceKit.glassCardBg(
                    ctx, settings.accentColor, f || curOn, settings.tileColor
                )
            }
        }

        val infoCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val primaryCol = Themes.getPrimaryTextColor(settings.tileColor)
        val secondaryCol = Themes.getSecondaryTextColor(settings.tileColor)
        val activeCol = Themes.getAdaptiveTextColor(intArrayOf(settings.accentColor), secondary = false)

        val titleTv = TextView(ctx).apply {
            text = initialSnap.transportLabel
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (initialSnap.connected) activeCol else primaryCol)
        }
        val subTv = TextView(ctx).apply {
            text = formatStatusSubtitle(initialSnap, initialWifiOn)
            textSize = 9.5f
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (initialSnap.connected) Color.rgb(120, 245, 175) else secondaryCol)
        }
        infoCol.addView(titleTv)
        infoCol.addView(subTv)
        statusCard.addView(infoCol, LinearLayout.LayoutParams(0, -2, 1f))

        val togglePill = TextView(ctx).apply {
            text = if (initialWifiOn) "ON" else if (initialSnap.isEthernet) "LAN" else "OFF"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (initialWifiOn || initialSnap.isEthernet) Color.WHITE else primaryCol)
            setPadding(dp(ctx, 12), dp(ctx, 5), dp(ctx, 12), dp(ctx, 5))
            background = GradientDrawable().apply {
                setColor(
                    if (initialWifiOn || initialSnap.isEthernet) Color.rgb(34, 185, 110)
                    else LayoutMetrics.withAlpha(primaryCol, 38)
                )
                cornerRadius = LayoutMetrics.dpF(ctx, 14f)
            }
        }
        statusCard.addView(togglePill)
        panel.addView(statusCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 8) })

        val dynamicListContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val renderDynamicWifiContent = {
            dynamicListContainer.removeAllViews()
            val snap = DeviceSpecs.getActiveNetworkSnapshot(ctx)
            val curWifiOn = try { wm?.isWifiEnabled == true } catch (_: Exception) { snap.isWifi }

            titleTv.text = when {
                snap.ssid.isNotEmpty() -> snap.ssid
                snap.connected -> snap.transportLabel
                curWifiOn -> "Wi-Fi Enabled"
                else -> "Wi-Fi Turned Off"
            }
            titleTv.setTextColor(if (snap.connected || statusCard.hasFocus()) activeCol else primaryCol)
            subTv.text = formatStatusSubtitle(snap, curWifiOn)
            subTv.setTextColor(if (snap.connected) Color.rgb(120, 245, 175) else secondaryCol)
            togglePill.text = when {
                curWifiOn -> "ON"
                snap.isEthernet -> "LAN"
                else -> "OFF"
            }
            togglePill.setTextColor(if (curWifiOn || snap.isEthernet) Color.WHITE else primaryCol)
            togglePill.background = GradientDrawable().apply {
                setColor(
                    if (curWifiOn || snap.isEthernet) Color.rgb(34, 185, 110)
                    else LayoutMetrics.withAlpha(primaryCol, 38)
                )
                cornerRadius = LayoutMetrics.dpF(ctx, 14f)
            }

            if (snap.connected) {
                val metricCard = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
                    background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, false, settings.tileColor)
                }

                val speedText = when {
                    snap.linkSpeedMbps > 0 -> "${snap.linkSpeedMbps} Mbps"
                    snap.downstreamKbps >= 1000 -> "${snap.downstreamKbps / 1000} Mbps"
                    snap.downstreamKbps > 0 -> "${snap.downstreamKbps} kbps"
                    else -> "--"
                }

                val col1 = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                col1.addView(TextView(ctx).apply { text = "LINK SPEED"; textSize = 8f; setTextColor(secondaryCol) })
                col1.addView(TextView(ctx).apply {
                    text = speedText
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(primaryCol)
                })
                metricCard.addView(col1, LinearLayout.LayoutParams(0, -2, 1f))

                val col2 = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                col2.addView(TextView(ctx).apply { text = "IP ADDRESS"; textSize = 8f; setTextColor(secondaryCol) })
                col2.addView(TextView(ctx).apply {
                    text = snap.ipAddress.ifBlank { "--" }
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(primaryCol)
                })
                metricCard.addView(col2, LinearLayout.LayoutParams(0, -2, 1f))

                val col3 = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                col3.addView(TextView(ctx).apply { text = "GATEWAY PING"; textSize = 8f; setTextColor(secondaryCol) })
                val pingTv = TextView(ctx).apply {
                    text = if (snap.probeHosts.isEmpty()) "--" else "..."
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.rgb(120, 245, 175))
                }
                col3.addView(pingTv)
                metricCard.addView(col3, LinearLayout.LayoutParams(0, -2, 0.85f))

                if (snap.probeHosts.isNotEmpty()) {
                    netExecutor.execute {
                        val ms = DeviceSpecs.probeLiveLatencyMs(snap.probeHosts)
                        pingTv.post {
                            if (!pingTv.isAttachedToWindow) return@post
                            if (ms != null) {
                                pingTv.text = "${ms}ms"
                                pingTv.setTextColor(Color.rgb(120, 245, 175))
                            } else {
                                pingTv.text = if (snap.isValidated) "Online" else "No Route"
                                pingTv.setTextColor(if (snap.isValidated) Color.rgb(120, 245, 175) else Color.rgb(255, 178, 92))
                            }
                        }
                    }
                }
                dynamicListContainer.addView(metricCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 10) })
            }

            dynamicListContainer.addView(TextView(ctx).apply {
                text = "NEARBY WI-FI NETWORKS"
                textSize = 9f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(
                    if (Themes.isLightSurface(Themes.getTheme(settings.tileColor).normalColors)) primaryCol
                    else settings.accentColor
                )
                letterSpacing = 0.08f
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) })

            val hasLocPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

            if (!hasLocPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val permBtn = makeGlassBtn(ctx, settings, "📍  Allow Location to Scan Wi-Fi") {
                    (ctx as? Activity)?.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), REQ_WIFI_LOCATION)
                }
                dynamicListContainer.addView(permBtn, LinearLayout.LayoutParams(-1, dp(ctx, 40)).apply { bottomMargin = dp(ctx, 8) })
            }

            @SuppressLint("MissingPermission")
            val results = if (hasLocPerm && curWifiOn) {
                try { wm?.scanResults ?: emptyList() } catch (_: Exception) { emptyList() }
            } else emptyList()
            val unique = results
                .filter { !it.SSID.isNullOrBlank() }
                .distinctBy { it.SSID }
                .sortedByDescending { it.level }

            if (unique.isEmpty()) {
                dynamicListContainer.addView(TextView(ctx).apply {
                    text = when {
                        !curWifiOn -> "Turn on Wi-Fi above or open System Network Panel to view networks."
                        !hasLocPerm -> "Location permission is needed to list nearby Wi-Fi networks."
                        else -> "No nearby networks found yet. Tap Refresh Scan above."
                    }
                    textSize = 9.5f
                    setTextColor(secondaryCol)
                    setPadding(dp(ctx, 4), dp(ctx, 8), dp(ctx, 4), dp(ctx, 8))
                })
            } else {
                for (scan in unique.take(10)) {
                    val isCurrent = scan.SSID == snap.ssid && snap.isWifi
                    val isSecured = isSecuredNetwork(scan)
                    val bandLabel = when {
                        scan.frequency >= 5925 -> "6G"
                        scan.frequency >= 4900 -> "5G"
                        scan.frequency in 2400..2500 -> "2.4G"
                        else -> ""
                    }
                    val signalBars = WifiManager.calculateSignalLevel(scan.level, 4)
                    val netRow = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
                        isFocusable = true
                        background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, isCurrent, settings.tileColor)
                        setOnFocusChangeListener { v, f ->
                            AnimationController.animateFocus(v, f, settings.motionStyle, 1.02f, 4f)
                            v.background = PanelSurfaceKit.glassCardBg(
                                ctx, settings.accentColor, f || isCurrent, settings.tileColor
                            )
                        }
                        setOnClickListener {
                            showGlossyWifiConnectDialog(ctx, settings, wm, scan.SSID, isSecured)
                        }
                    }
                    val prefixGlyph = if (isCurrent) "✓" else if (isSecured) "🔒" else "📶"
                    netRow.addView(TextView(ctx).apply {
                        text = "$prefixGlyph  ${scan.SSID}"
                        textSize = 10.5f
                        typeface = Typeface.DEFAULT_BOLD
                        isSingleLine = true
                        ellipsize = TextUtils.TruncateAt.END
                        setTextColor(if (isCurrent) activeCol else primaryCol)
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                    val metaStr = buildString {
                        if (bandLabel.isNotEmpty()) append(bandLabel).append(" • ")
                        append("${signalBars + 1}/4")
                    }
                    netRow.addView(TextView(ctx).apply {
                        text = metaStr
                        textSize = 8.5f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(if (isCurrent) activeCol else secondaryCol)
                        setPadding(dp(ctx, 6), 0, dp(ctx, 6), 0)
                    })
                    netRow.addView(TextView(ctx).apply {
                        text = "›"
                        textSize = 14f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(if (isCurrent) activeCol else secondaryCol)
                    })
                    dynamicListContainer.addView(netRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) })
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
                if (toggled) {
                    renderDynamicWifiContent()
                } else {
                    openNativeWifiPanel(ctx)
                }
            }
        }

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        val refreshBtn = makeGlassBtn(ctx, settings, "🔄  Refresh Scan") {
            val started = try { wm?.startScan() == true } catch (_: Exception) { false }
            renderDynamicWifiContent()
            Toast.makeText(
                ctx,
                if (started) "Scanning Wi-Fi networks..." else "Network status refreshed",
                Toast.LENGTH_SHORT
            ).show()
        }
        btnRow.addView(refreshBtn, LinearLayout.LayoutParams(0, dp(ctx, 38), 1f).apply {
            rightMargin = dp(ctx, 6)
        })

        val osPanelBtn = makeGlassBtn(ctx, settings, "⚙  System Wi-Fi") {
            openNativeWifiPanel(ctx)
        }
        btnRow.addView(osPanelBtn, LinearLayout.LayoutParams(0, dp(ctx, 38), 1f))
        panel.addView(btnRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 10) })
        panel.addView(dynamicListContainer, LinearLayout.LayoutParams(-1, -2))
        renderDynamicWifiContent()

        // Keep panel live-synced with real OS Wi-Fi / Connectivity state changes while attached.
        val netReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (panel.isAttachedToWindow) renderDynamicWifiContent()
            }
        }
        panel.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            private var registered = false
            override fun onViewAttachedToWindow(v: View) {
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
                if (!registered) return
                registered = false
                try { ctx.unregisterReceiver(netReceiver) } catch (_: Exception) {}
            }
        })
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

    // Prompts for credentials if secured and initiates connection natively across Android API levels.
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
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                Themes.getGlassPanelColors(settings.tileColor, settings.accentColor, elevated = true)
            ).apply {
                cornerRadius = LayoutMetrics.dpF(ctx, 22f)
                setStroke(dp(ctx, 1), LayoutMetrics.withAlpha(settings.accentColor, 175))
            }
        }

        box.addView(TextView(ctx).apply {
            text = "📶  Connect to $ssid"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(primaryCol)
            setPadding(0, 0, 0, dp(ctx, 12))
        })

        val passInput = EditText(ctx).apply {
            isSingleLine = true
            hint = "Enter Wi-Fi Password"
            setTextColor(primaryCol)
            setHintTextColor(secondaryCol)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            background = GradientDrawable().apply {
                setColor(LayoutMetrics.withAlpha(primaryCol, 28))
                cornerRadius = LayoutMetrics.dpF(ctx, 12f)
                setStroke(dp(ctx, 1), settings.accentColor)
            }
        }
        val inputW = LayoutMetrics.dynamicSpace(ctx, ratio = 0.28f, minDp = 220, maxDp = 340, horizontal = true)
        box.addView(passInput, LinearLayout.LayoutParams(inputW, -2))

        val btnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(
            makeGlassBtn(ctx, settings, "Cancel") { dialog.dismiss() },
            LinearLayout.LayoutParams(0, dp(ctx, 38), 1f).apply { rightMargin = dp(ctx, 8) }
        )

        btnRow.addView(
            makeGlassBtn(ctx, settings, "✓  Connect") {
                connectToNetwork(ctx, wm, ssid, passInput.text.toString())
                dialog.dismiss()
            },
            LinearLayout.LayoutParams(0, dp(ctx, 38), 1.2f)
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
            val conf = WifiConfiguration().apply {
                SSID = "\"$ssid\""
                if (pwd.isNotEmpty()) preSharedKey = "\"$pwd\""
                else allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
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

    private fun makeGlassBtn(ctx: Context, settings: AppSettings, label: String, onClick: () -> Unit) = TextView(ctx).apply {
        val normalCol = Themes.getPrimaryTextColor(settings.tileColor)
        val activeCol = Themes.getAdaptiveTextColor(intArrayOf(settings.accentColor), secondary = false)
        text = label
        textSize = 9.5f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(normalCol)
        gravity = Gravity.CENTER
        isFocusable = true
        isClickable = true
        background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, false, settings.tileColor)
        setOnFocusChangeListener { v, f ->
            AnimationController.animateFocus(v, f, settings.motionStyle, 1.03f, 4f)
            v.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, f, settings.tileColor)
            setTextColor(if (f) activeCol else normalCol)
        }
        setOnClickListener { onClick() }
    }

    private fun dp(ctx: Context, v: Int): Int = LayoutMetrics.dp(ctx, v)
}
