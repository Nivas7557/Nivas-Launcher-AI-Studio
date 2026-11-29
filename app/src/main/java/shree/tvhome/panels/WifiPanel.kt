// Important instructions:
// - Reference shared glass card styling from PanelSurfaceKit so palette/accent changes stay unified.
// - Query live Wi-Fi state dynamically on every toggle instead of relying on stale boolean flags.

package shree.tvhome.panels

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import java.net.InetAddress
import java.util.Locale
import java.util.concurrent.Executors

object WifiPanel {

    const val REQ_WIFI_LOCATION = 201
    private val netExecutor = Executors.newSingleThreadExecutor()

    // Builds Wi-Fi toggle status, link metrics, scan controls, and nearby network rows.
    @Suppress("DEPRECATION")
    fun build(ctx: Context, panel: LinearLayout, settings: AppSettings) {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val initialOn = try { wm?.isWifiEnabled == true } catch (_: Exception) { true }

        val statusCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            isFocusable = true
            background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, initialOn, settings.tileColor)
            setOnFocusChangeListener { v, f ->
                val currentOn = try { wm?.isWifiEnabled == true } catch (_: Exception) { true }
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.02f, 4f)
                v.background = PanelSurfaceKit.glassCardBg(
                    ctx, settings.accentColor, f || currentOn, settings.tileColor
                )
            }
        }

        val infoCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val connectedSsid = Themes.getConnectedSsid(ctx)
        val primaryCol = Themes.getPrimaryTextColor(settings.tileColor)
        val secondaryCol = Themes.getSecondaryTextColor(settings.tileColor)
        val activeCol = Themes.getAdaptiveTextColor(intArrayOf(settings.accentColor), secondary = false)
        val titleTv = TextView(ctx).apply {
            text = if (initialOn) connectedSsid else "Wi-Fi Turned Off"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (initialOn) activeCol else primaryCol)
        }
        val subTv = TextView(ctx).apply {
            text = if (initialOn) "● Online • Tap to toggle Wi-Fi" else "○ Tap to turn on Wi-Fi"
            textSize = 9.5f
            setTextColor(if (initialOn) Color.rgb(120, 245, 175) else secondaryCol)
        }
        infoCol.addView(titleTv)
        infoCol.addView(subTv)
        statusCard.addView(infoCol, LinearLayout.LayoutParams(0, -2, 1f))

        val togglePill = TextView(ctx).apply {
            text = if (initialOn) "ON" else "OFF"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (initialOn) Color.WHITE else primaryCol)
            setPadding(dp(ctx, 12), dp(ctx, 5), dp(ctx, 12), dp(ctx, 5))
            background = GradientDrawable().apply {
                setColor(if (initialOn) Color.rgb(34, 185, 110) else LayoutMetrics.withAlpha(primaryCol, 38))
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
            val curOn = try { wm?.isWifiEnabled == true } catch (_: Exception) { true }
            val curSsid = Themes.getConnectedSsid(ctx)

            titleTv.text = if (curOn) curSsid else "Wi-Fi Turned Off"
            titleTv.setTextColor(if (curOn || statusCard.hasFocus()) activeCol else primaryCol)
            subTv.text = if (curOn) "● Online • Tap to toggle Wi-Fi" else "○ Tap to turn on Wi-Fi"
            subTv.setTextColor(if (curOn) Color.rgb(120, 245, 175) else secondaryCol)
            togglePill.text = if (curOn) "ON" else "OFF"
            togglePill.setTextColor(if (curOn) Color.WHITE else primaryCol)
            togglePill.background = GradientDrawable().apply {
                setColor(if (curOn) Color.rgb(34, 185, 110) else LayoutMetrics.withAlpha(primaryCol, 38))
                cornerRadius = LayoutMetrics.dpF(ctx, 14f)
            }

            if (curOn && wm != null) {
                val info = try { wm.connectionInfo } catch (_: Exception) { null }
                val ipInt = info?.ipAddress ?: 0
                val ipStr = if (ipInt != 0) String.format(
                    Locale.US, "%d.%d.%d.%d",
                    ipInt and 0xff, ipInt shr 8 and 0xff, ipInt shr 16 and 0xff, ipInt shr 24 and 0xff
                ) else "Connected"
                val speed = info?.linkSpeed ?: 0

                val metricCard = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
                    background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, false, settings.tileColor)
                }
                val col1 = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                col1.addView(TextView(ctx).apply { text = "LINK SPEED"; textSize = 8f; setTextColor(secondaryCol) })
                col1.addView(TextView(ctx).apply {
                    text = if (speed > 0) "$speed Mbps" else "Active"
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(primaryCol)
                })
                metricCard.addView(col1, LinearLayout.LayoutParams(0, -2, 1f))

                val col2 = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                col2.addView(TextView(ctx).apply { text = "IP ADDRESS"; textSize = 8f; setTextColor(secondaryCol) })
                col2.addView(TextView(ctx).apply {
                    text = ipStr
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(primaryCol)
                })
                metricCard.addView(col2, LinearLayout.LayoutParams(0, -2, 1f))

                val col3 = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                col3.addView(TextView(ctx).apply { text = "PING"; textSize = 8f; setTextColor(secondaryCol) })
                val pingTv = TextView(ctx).apply {
                    text = "Checking..."
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.rgb(120, 245, 175))
                }
                col3.addView(pingTv)
                metricCard.addView(col3, LinearLayout.LayoutParams(0, -2, 0.8f))

                netExecutor.execute {
                    val start = System.currentTimeMillis()
                    val reachable = try {
                        InetAddress.getByName("8.8.8.8").isReachable(1500)
                    } catch (_: Exception) { false }
                    val ms = System.currentTimeMillis() - start
                    pingTv.post {
                        if (!pingTv.isAttachedToWindow) return@post
                        pingTv.text = if (reachable) "${ms}ms" else "Offline"
                        pingTv.setTextColor(if (reachable) Color.rgb(120, 245, 175) else Color.rgb(255, 115, 130))
                    }
                }
                dynamicListContainer.addView(metricCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 10) })
            }

            dynamicListContainer.addView(TextView(ctx).apply {
                text = "NEARBY NETWORKS (TAP TO CONNECT IN-APP)"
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
            val results = if (hasLocPerm) {
                try { wm?.scanResults ?: emptyList() } catch (_: Exception) { emptyList() }
            } else emptyList()
            val unique = results.filter { !it.SSID.isNullOrBlank() }.distinctBy { it.SSID }.sortedByDescending { it.level }

            if (unique.isEmpty()) {
                dynamicListContainer.addView(TextView(ctx).apply {
                    text = if (hasLocPerm) "No nearby networks scanned yet. Tap Refresh Scan above."
                    else "Location permission is required by Android TV to list nearby Wi-Fi networks."
                    textSize = 9.5f
                    setTextColor(secondaryCol)
                    setPadding(dp(ctx, 4), dp(ctx, 8), dp(ctx, 4), dp(ctx, 8))
                })
            } else {
                for (scan in unique.take(8)) {
                    val isCurrent = scan.SSID == curSsid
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
                            showGlossyWifiConnectDialog(ctx, settings, wm, scan.SSID)
                        }
                    }
                    netRow.addView(TextView(ctx).apply {
                        text = if (isCurrent) "✓  ${scan.SSID}" else "📶  ${scan.SSID}"
                        textSize = 10.5f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(if (isCurrent) activeCol else primaryCol)
                    }, LinearLayout.LayoutParams(0, -2, 1f))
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

        // Toggle using live Wi-Fi state so rapid state updates never use stale booleans.
        statusCard.setOnClickListener {
            val nowOn = try { wm?.isWifiEnabled == true } catch (_: Exception) { true }
            try {
                wm?.isWifiEnabled = !nowOn
                renderDynamicWifiContent()
            } catch (_: Exception) {
                Toast.makeText(ctx, "Wi-Fi radio controlled by TV OS", Toast.LENGTH_SHORT).show()
            }
        }

        val refreshBtn = makeGlassBtn(ctx, settings, "🔄  Refresh Nearby Networks") {
            try { wm?.startScan() } catch (_: Exception) {}
            renderDynamicWifiContent()
            Toast.makeText(ctx, "Wi-Fi list refreshed", Toast.LENGTH_SHORT).show()
        }
        panel.addView(refreshBtn, LinearLayout.LayoutParams(-1, dp(ctx, 38)).apply { bottomMargin = dp(ctx, 10) })
        panel.addView(dynamicListContainer, LinearLayout.LayoutParams(-1, -2))
        renderDynamicWifiContent()
    }

    // Prompts for password and initiates a Wi-Fi connection across supported Android API levels.
    @Suppress("DEPRECATION")
    private fun showGlossyWifiConnectDialog(ctx: Context, settings: AppSettings, wm: WifiManager?, ssid: String) {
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
                val pwd = passInput.text.toString()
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
                        if (pwd.isNotEmpty()) preSharedKey = "\"$pwd\"" else allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
                    }
                    val netId = wm.addNetwork(conf)
                    if (netId != -1) {
                        wm.disconnect()
                        wm.enableNetwork(netId, true)
                        wm.reconnect()
                    }
                }
                Toast.makeText(ctx, "Connecting to $ssid...", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            },
            LinearLayout.LayoutParams(0, dp(ctx, 38), 1.2f)
        )

        box.addView(btnRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(ctx, 14) })
        dialog.setContentView(box)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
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
