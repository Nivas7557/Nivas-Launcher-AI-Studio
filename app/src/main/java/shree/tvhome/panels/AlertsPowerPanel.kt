// Important instructions:
// - Display live system/app notifications from AlertsListener and toggle Do Not Disturb cleanly in-place.
// - Update existing alert cards & empty states in-place without removeAllViews() or panel rebuilds.

package shree.tvhome.panels

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import shree.tvhome.MainActivity
import shree.tvhome.core.AlertsListener
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes

object AlertsPowerPanel {

    // Builds the live notifications panel with in-place DND toggle, incremental alert reuse, and app launch support.
    fun buildAlertsSubPanel(
        ctx: Context,
        panel: LinearLayout,
        settings: AppSettings
    ): PanelSurfaceKit.PanelLifecycle {
        val permHeader = PanelSurfaceKit.addSectionHeaderView(ctx, panel, settings, "PERMISSION REQUIRED")
        val permRow = PanelSurfaceKit.makeActionRow(
            ctx, settings, "🔓",
            "Enable Notification Access",
            "Allow launcher to show real system & app alerts"
        ) {
            try { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: Exception) {}
        }
        panel.addView(permRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 8) })

        val mainBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        panel.addView(mainBox, LinearLayout.LayoutParams(-1, -2))

        lateinit var dndRow: LinearLayout
        val syncDndRow = {
            val dndOn = settings.dndEnabled
            PanelSurfaceKit.updateActionRow(
                ctx, dndRow,
                if (dndOn) "🔕" else "🔔",
                if (dndOn) "Do Not Disturb: ON" else "Do Not Disturb: OFF",
                if (dndOn) "Sleep nudges muted" else "Tap to mute sleep nudges",
                settings.accentColor,
                if (dndOn) "ON" else "OFF"
            )
        }
        val initDnd = settings.dndEnabled
        dndRow = PanelSurfaceKit.makeActionRow(
            ctx, settings,
            if (initDnd) "🔕" else "🔔",
            if (initDnd) "Do Not Disturb: ON" else "Do Not Disturb: OFF",
            if (initDnd) "Sleep nudges muted" else "Tap to mute sleep nudges",
            if (initDnd) "ON" else "OFF"
        ) {
            settings.dndEnabled = !settings.dndEnabled
            syncDndRow()
        }
        mainBox.addView(dndRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 8) })

        val topBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val headerCountTv = TextView(ctx).apply {
            text = "LIVE SYSTEM ALERTS (0)"
            textSize = 9f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(settings.accentColor)
        }
        topBar.addView(headerCountTv)
        topBar.addView(LinearLayout(ctx), LinearLayout.LayoutParams(0, 1, 1f))

        val listHolder = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val primaryCol = Themes.getPrimaryTextColor(settings.tileColor)
        val secondaryCol = Themes.getSecondaryTextColor(settings.tileColor)
        val emptyTv = emptyAlertView(ctx, secondaryCol)
        listHolder.addView(emptyTv)

        val pooledCards = HashMap<String, LinearLayout>()

        lateinit var clearBtn: TextView
        val syncAlertsInPlace = {
            val granted = AlertsListener.isPermissionGranted(ctx)
            permHeader.visibility = if (granted) View.GONE else View.VISIBLE
            permRow.visibility = if (granted) View.GONE else View.VISIBLE
            mainBox.visibility = if (granted) View.VISIBLE else View.GONE

            if (granted) {
                syncDndRow()
                val alerts = AlertsListener.getAlerts()
                headerCountTv.text = "LIVE SYSTEM ALERTS (${alerts.size})"
                clearBtn.visibility = if (alerts.isNotEmpty()) View.VISIBLE else View.GONE
                emptyTv.visibility = if (alerts.isEmpty()) View.VISIBLE else View.GONE

                val activeKeys = HashSet<String>(alerts.size)
                alerts.forEach { activeKeys.add(itemKey(it)) }

                val toRemove = ArrayList<LinearLayout>()
                for ((k, v) in pooledCards) {
                    if (!activeKeys.contains(k)) {
                        toRemove.add(v)
                    }
                }
                toRemove.forEach { card ->
                    listHolder.removeView(card)
                }
                pooledCards.keys.retainAll(activeKeys)

                alerts.forEachIndexed { idx, item ->
                    val k = itemKey(item)
                    val card = pooledCards[k] ?: createAlertCard(ctx, settings, item, primaryCol, secondaryCol) { clickedView ->
                        item.packageName?.let { pkg ->
                            try {
                                ctx.packageManager.getLaunchIntentForPackage(pkg)?.let { ctx.startActivity(it) }
                            } catch (_: Exception) {}
                        }
                        AlertsListener.dismissAlert(item.key)
                        listHolder.removeView(clickedView)
                        pooledCards.remove(k)
                        val rem = AlertsListener.getAlerts().size
                        headerCountTv.text = "LIVE SYSTEM ALERTS ($rem)"
                        clearBtn.visibility = if (rem > 0) View.VISIBLE else View.GONE
                        emptyTv.visibility = if (rem == 0) View.VISIBLE else View.GONE
                    }.also { pooledCards[k] = it }

                    val currentIdx = listHolder.indexOfChild(card)
                    val targetIdx = idx + 1 // Keep persistent emptyTv at index 0.
                    if (currentIdx == -1) {
                        listHolder.addView(card, targetIdx, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 7) })
                    } else if (currentIdx != targetIdx) {
                        listHolder.removeView(card)
                        listHolder.addView(card, targetIdx.coerceAtMost(listHolder.childCount))
                    }
                }
            }
        }

        clearBtn = TextView(ctx).apply {
            text = "Clear All"
            textSize = 9f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(primaryCol)
            setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3))
            isFocusable = true
            background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, false, settings.tileColor)
            setOnFocusChangeListener { v, f ->
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 6f)
                v.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, f, settings.tileColor)
            }
            setOnClickListener {
                AlertsListener.clearAllAlerts()
                for (card in pooledCards.values) {
                    listHolder.removeView(card)
                }
                pooledCards.clear()
                headerCountTv.text = "LIVE SYSTEM ALERTS (0)"
                visibility = View.GONE
                emptyTv.visibility = View.VISIBLE
                dndRow.requestFocus()
            }
        }
        topBar.addView(clearBtn)

        mainBox.addView(topBar, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 8) })
        mainBox.addView(listHolder, LinearLayout.LayoutParams(-1, -2))
        syncAlertsInPlace()

        return PanelSurfaceKit.PanelLifecycle(
            onActivated = syncAlertsInPlace,
            findPreferredFocus = { if (permRow.visibility == View.VISIBLE) permRow else dndRow }
        )
    }

    private fun itemKey(item: AlertsListener.RealAlert): String = "${item.key}|${item.title}|${item.text}"

    private fun createAlertCard(
        ctx: Context,
        settings: AppSettings,
        item: AlertsListener.RealAlert,
        primaryCol: Int,
        secondaryCol: Int,
        onDismiss: (LinearLayout) -> Unit
    ): LinearLayout {
        lateinit var card: LinearLayout
        card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            isFocusable = true
            background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, false, settings.tileColor)
            setOnFocusChangeListener { v, f ->
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.03f, 7f)
                v.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, f, settings.tileColor)
            }
            setOnClickListener { onDismiss(card) }
        }
        val row1 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(TextView(ctx).apply {
            text = "🔔  ${item.appName}"
            textSize = 9f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(settings.accentColor)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row1.addView(TextView(ctx).apply {
            text = "${item.timeStr}  ›"
            textSize = 8.5f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(secondaryCol)
        })
        card.addView(row1)
        card.addView(TextView(ctx).apply {
            text = item.title
            textSize = 10.5f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(primaryCol)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(ctx, 3), 0, dp(ctx, 1))
        })
        card.addView(TextView(ctx).apply {
            text = item.text
            textSize = 9f
            setTextColor(secondaryCol)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        })
        return card
    }

    // Builds device power and launcher reload actions inside the power panel.
    fun build(
        ctx: Context,
        panel: LinearLayout,
        settings: AppSettings,
        onCloseDrawer: () -> Unit,
        onRestartLauncher: () -> Unit
    ) {
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "DEVICE POWER & LAUNCHER")
        panel.addView(
            PanelSurfaceKit.makeActionRow(
                ctx, settings, "🕰️", "Ambient Clock Screensaver", "Enter full-screen clock & weather view"
            ) {
                onCloseDrawer()
                ctx.sendBroadcast(Intent(MainActivity.ACTION_ENTER_AMBIENT).setPackage(ctx.packageName))
            },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) }
        )
        panel.addView(
            PanelSurfaceKit.makeActionRow(
                ctx, settings, "🌙", "Home Standby", "Return to system home intent"
            ) {
                try { ctx.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)) } catch (_: Exception) {}
                onCloseDrawer()
            },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) }
        )
        panel.addView(
            PanelSurfaceKit.makeActionRow(
                ctx, settings, "🔄", "Refresh Launcher", "Reload apps, icons & visual shaders"
            ) {
                onRestartLauncher()
                onCloseDrawer()
            },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) }
        )
    }

    private fun emptyAlertView(ctx: Context, textCol: Int): TextView = TextView(ctx).apply {
        text = "No active notifications right now"
        textSize = 10.5f
        setTextColor(textCol)
        gravity = android.view.Gravity.CENTER
        setPadding(0, dp(ctx, 28), 0, dp(ctx, 28))
    }

    private fun dp(ctx: Context, v: Int): Int = LayoutMetrics.dp(ctx, v)
}
