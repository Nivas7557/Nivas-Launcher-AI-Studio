// Important instructions:
// - Display live system/app notifications from AlertsListener and toggle Do Not Disturb cleanly in-place.
// - Update existing alert cards & empty states in-place without removeAllViews() or panel rebuilds.

package shree.tvhome.panels

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import shree.tvhome.MainActivity
import shree.tvhome.core.AlertsListener
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import shree.tvhome.design.ContrastTextView
import shree.tvhome.design.VectorGlyphDesign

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
        val headerCountTv = ContrastTextView(ctx).apply {
            text = "LIVE SYSTEM ALERTS (0)"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Themes.getPanelHighlightTextColor(settings.tileColor, settings.accentColor, settings.accentColor, elevated = true))
            Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true)
        }
        topBar.addView(headerCountTv)
        topBar.addView(LinearLayout(ctx), LinearLayout.LayoutParams(0, 1, 1f))

        val listHolder = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val emptySecCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true, secondary = true)
        val emptyTv = emptyAlertView(ctx, emptySecCol, settings)
        listHolder.addView(emptyTv)

        val pooledCards = HashMap<String, LinearLayout>()

        lateinit var clearBtn: ContrastTextView
        val syncAlertsInPlace = {
            val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
            val secondaryCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true, secondary = true)
            headerCountTv.setTextColor(Themes.getPanelHighlightTextColor(settings.tileColor, settings.accentColor, settings.accentColor, elevated = true))
            Themes.applyPanelTextShadow(headerCountTv, settings.tileColor, settings.accentColor, elevated = true)
            emptyTv.setTextColor(secondaryCol)
            Themes.applyPanelTextShadow(emptyTv, settings.tileColor, settings.accentColor, elevated = true)
            val clearFocused = clearBtn.hasFocus()
            val clearCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, clearFocused, settings.tileColor)
            clearBtn.setTextColor(Themes.getAdaptiveTextColor(clearCols, false, settings.accentColor, backdropOverride = drawerBackdrop))
            Themes.applySurfaceTextShadow(clearBtn, clearCols, backdropOverride = drawerBackdrop)
            clearBtn.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, clearFocused, settings.tileColor)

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
                    val card = pooledCards[k] ?: createAlertCard(ctx, settings, item) { clickedView ->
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

                    syncAlertCardColors(ctx, settings, card)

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

        clearBtn = ContrastTextView(ctx).apply {
            text = "Clear All"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            val initBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
            val initCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, false, settings.tileColor)
            setTextColor(Themes.getAdaptiveTextColor(initCols, false, settings.accentColor, backdropOverride = initBackdrop))
            Themes.applySurfaceTextShadow(this, initCols, backdropOverride = initBackdrop)
            setPadding(dp(ctx, 10), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4))
            isFocusable = true
            background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, false, settings.tileColor)
            setOnFocusChangeListener { v, f ->
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 6f)
                val curBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
                val cols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, f, settings.tileColor)
                v.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, f, settings.tileColor)
                setTextColor(Themes.getAdaptiveTextColor(cols, false, settings.accentColor, backdropOverride = curBackdrop))
                Themes.applySurfaceTextShadow(this, cols, backdropOverride = curBackdrop)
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

        val styleListener: () -> Unit = {
            if (panel.isAttachedToWindow) syncAlertsInPlace()
        }
        panel.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { settings.addStyleListener(styleListener) }
            override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(styleListener) }
        })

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
                syncAlertCardColors(ctx, settings, card)
            }
            setOnClickListener { onDismiss(card) }
        }
        val bellStyle = PanelSurfaceKit.resolveIconBadgeStyle("bell", settings.accentColor)
        val row1 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val glyphSize = dp(ctx, 14)
        row1.addView(
            VectorGlyphDesign(ctx, bellStyle.glyphKey, bellStyle.primary, bellStyle.secondary),
            LinearLayout.LayoutParams(glyphSize, glyphSize).apply { rightMargin = dp(ctx, 6) }
        )
        row1.addView(ContrastTextView(ctx).apply {
            tag = "alert_app"
            text = item.appName
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row1.addView(ContrastTextView(ctx).apply {
            tag = "alert_time"
            text = "${item.timeStr}  ›"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        card.addView(row1)
        card.addView(ContrastTextView(ctx).apply {
            tag = "alert_title"
            text = item.title
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(ctx, 3), 0, dp(ctx, 1))
        })
        card.addView(ContrastTextView(ctx).apply {
            tag = "alert_body"
            text = item.text
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        })
        syncAlertCardColors(ctx, settings, card)
        return card
    }

    private fun syncAlertCardColors(ctx: Context, settings: AppSettings, card: LinearLayout) {
        val focused = card.hasFocus()
        val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
        val cardCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, focused, settings.tileColor)
        val primaryCol = Themes.getAdaptiveTextColor(cardCols, false, settings.accentColor, backdropOverride = drawerBackdrop)
        val secondaryCol = Themes.getAdaptiveTextColor(cardCols, true, settings.accentColor, backdropOverride = drawerBackdrop)
        card.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, focused, settings.tileColor)
        card.findViewWithTag<TextView>("alert_app")?.let {
            it.setTextColor(Themes.getAdaptiveHighlightTextColor(cardCols, settings.accentColor, backdropOverride = drawerBackdrop))
            Themes.applySurfaceTextShadow(it, cardCols, backdropOverride = drawerBackdrop)
        }
        card.findViewWithTag<TextView>("alert_time")?.let {
            it.setTextColor(secondaryCol)
            Themes.applySurfaceTextShadow(it, cardCols, backdropOverride = drawerBackdrop)
        }
        card.findViewWithTag<TextView>("alert_title")?.let {
            it.setTextColor(primaryCol)
            Themes.applySurfaceTextShadow(it, cardCols, backdropOverride = drawerBackdrop)
        }
        card.findViewWithTag<TextView>("alert_body")?.let {
            it.setTextColor(secondaryCol)
            Themes.applySurfaceTextShadow(it, cardCols, backdropOverride = drawerBackdrop)
        }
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

    private fun emptyAlertView(ctx: Context, textCol: Int, settings: AppSettings): ContrastTextView = ContrastTextView(ctx).apply {
        text = "No active notifications right now"
        LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
        setTextColor(textCol)
        Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true)
        gravity = android.view.Gravity.CENTER
        setPadding(0, dp(ctx, 28), 0, dp(ctx, 28))
    }

    private fun dp(ctx: Context, v: Int): Int = LayoutMetrics.dp(ctx, v)
}
