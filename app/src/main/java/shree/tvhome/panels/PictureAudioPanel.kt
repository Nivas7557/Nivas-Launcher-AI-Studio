// Important instructions:
// - Reference shared glass card styling from PanelSurfaceKit so palette/accent changes stay unified.
// - Apply display brightness and eye-care warmth tint safely with system write checks.

package shree.tvhome.panels

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.DeviceSpecs
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import shree.tvhome.design.ContrastTextView
import shree.tvhome.design.VectorGlyphDesign
import java.util.Locale
import kotlin.math.abs

object PictureAudioPanel {

    const val REQ_BLUETOOTH_CONNECT = 202
    private const val WARM_OVERLAY_TAG = "shree_warm_tint_overlay"

    data class PicturePreset(val key: String, val label: String, val brightness: Int, val warmth: Int)
    data class TimeoutOption(val millis: Int, val label: String)

    val PICTURE_MODES = listOf(
        PicturePreset("Standard", "Standard", 80, 0),
        PicturePreset("Cinema", "Cinema / Movie", 65, 18),
        PicturePreset("Sports", "Sports", 95, 0),
        PicturePreset("Vivid", "Vivid", 100, 0),
        PicturePreset("EyeCare", "Night Eye-Care", 40, 38),
        PicturePreset("Custom", "Custom (Adjust)", 80, 10)
    )

    // Builds picture mode presets, custom sliders, and screen sleep timeout options.
    fun buildPictureAndDisplayPanel(ctx: Context, panel: LinearLayout, settings: AppSettings, onBack: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.System.canWrite(ctx)) {
            val permBtn = PanelSurfaceKit.makeActionRow(
                ctx, settings, "🔓", "Enable System Brightness Control", "Allow launcher to adjust TV backlight"
            ) {
                try {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                } catch (_: Exception) {}
            }
            panel.addView(permBtn, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 8) })
        }

        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "DISPLAY PICTURE MODES")
        val customSlidersBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val slidersOnlyBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val brightSeek = addSliderCard(ctx, slidersOnlyBox, settings, "sun", "Custom Brightness", settings.customBrightnessPct) { p ->
            settings.customBrightnessPct = p
            applyBrightness(ctx, p)
        }
        val warmSeek = addSliderCard(ctx, slidersOnlyBox, settings, "eye", "Warmth / Eye-Care Tint", settings.customWarmthPct) { w ->
            settings.customWarmthPct = w
            applyWarmTintOverlay(ctx, w)
        }
        customSlidersBox.addView(slidersOnlyBox, LinearLayout.LayoutParams(-1, -2))
        DeviceSpecs.resolveIntent(ctx, Settings.ACTION_DISPLAY_SETTINGS)?.let { dispIntent ->
            val hwBtn = PanelSurfaceKit.makeActionRow(
                ctx, settings, "🎛", "TV Sharpness, Contrast & HDR", "Open native TV hardware picture menu"
            ) {
                try { ctx.startActivity(dispIntent) } catch (_: Exception) {}
            }
            customSlidersBox.addView(hwBtn, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) })
        }

        val syncCustomControlsVisibility = {
            val isCustom = settings.pictureMode == "Custom"
            slidersOnlyBox.visibility = if (isCustom) View.VISIBLE else View.GONE
            if (isCustom) {
                brightSeek.progress = settings.customBrightnessPct
                warmSeek.progress = settings.customWarmthPct
            }
        }

        val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
        data class ModeCardBinding(val card: LinearLayout, val titleTv: TextView, val pctTv: TextView)
        val modeCards = ArrayList<ModeCardBinding>()
        val syncModeCard = { card: LinearLayout, titleTv: TextView, pctTv: TextView, preset: PicturePreset, focused: Boolean ->
            val selected = settings.pictureMode == preset.key
            val active = focused || selected
            val cardCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, active, settings.tileColor)
            card.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor, focused = focused)
            titleTv.text = if (selected) "✓  ${preset.label}" else "○  ${preset.label}"
            titleTv.setTextColor(Themes.getAdaptiveTextColor(cardCols, false, settings.accentColor, backdropOverride = drawerBackdrop))
            Themes.applySurfaceTextShadow(titleTv, cardCols, backdropOverride = drawerBackdrop)
            pctTv.setTextColor(Themes.getAdaptiveTextColor(cardCols, !selected && !focused, settings.accentColor, backdropOverride = drawerBackdrop))
            Themes.applySurfaceTextShadow(pctTv, cardCols, backdropOverride = drawerBackdrop)
        }
        PICTURE_MODES.forEach { preset ->
            val targetBright = if (preset.key == "Custom") settings.customBrightnessPct else preset.brightness
            val titleTv = makeText(ctx, "○  ${preset.label}", LayoutMetrics.TypeRole.BODY, Color.WHITE, true)
            val pctTv = makeText(ctx, "$targetBright%", LayoutMetrics.TypeRole.CAPTION, Color.WHITE, true)
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
                isFocusable = true
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.03f, 7f)
                    syncModeCard(this, titleTv, pctTv, preset, f)
                }
                setOnClickListener {
                    settings.pictureMode = preset.key
                    val b = if (preset.key == "Custom") settings.customBrightnessPct else preset.brightness
                    val w = if (preset.key == "Custom") settings.customWarmthPct else preset.warmth
                    applyBrightness(ctx, b)
                    applyWarmTintOverlay(ctx, w)
                    modeCards.forEachIndexed { i, binding ->
                        syncModeCard(binding.card, binding.titleTv, binding.pctTv, PICTURE_MODES[i], binding.card.hasFocus())
                    }
                    syncCustomControlsVisibility()
                }
            }
            card.addView(titleTv, LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(pctTv)
            syncModeCard(card, titleTv, pctTv, preset, false)
            modeCards.add(ModeCardBinding(card, titleTv, pctTv))
            panel.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) })
        }

        panel.addView(customSlidersBox, LinearLayout.LayoutParams(-1, -2))
        syncCustomControlsVisibility()

        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "SCREEN SLEEP TIMEOUT")
        val currentTimeout = try {
            Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 900_000)
        } catch (_: Exception) { 900_000 }

        val baseTimeouts = mutableListOf(
            TimeoutOption(300_000, "5 Minutes"),
            TimeoutOption(900_000, "15 Minutes"),
            TimeoutOption(1_800_000, "30 Minutes"),
            TimeoutOption(2_147_483_647, "Never Sleep")
        )
        if (baseTimeouts.none { isTimeoutMatch(currentTimeout, it.millis) } && currentTimeout > 0) {
            val mins = maxOf(1, currentTimeout / 60_000)
            baseTimeouts.add(0, TimeoutOption(currentTimeout, "$mins Minutes (TV Default)"))
        }

        var activeTimeout = currentTimeout
        val tCards = ArrayList<Pair<LinearLayout, TextView>>()
        val syncTimeoutCard = { card: LinearLayout, tv: TextView, opt: TimeoutOption, focused: Boolean ->
            val selected = isTimeoutMatch(activeTimeout, opt.millis)
            val active = focused || selected
            val cardCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, active, settings.tileColor)
            card.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, active, settings.tileColor, focused = focused)
            tv.text = if (selected) "✓  ${opt.label}" else "○  ${opt.label}"
            tv.setTextColor(Themes.getAdaptiveTextColor(cardCols, false, settings.accentColor, backdropOverride = drawerBackdrop))
            Themes.applySurfaceTextShadow(tv, cardCols, backdropOverride = drawerBackdrop)
        }
        baseTimeouts.forEach { opt ->
            val tv = makeText(ctx, "○  ${opt.label}", LayoutMetrics.TypeRole.BODY, Color.WHITE, true)
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
                isFocusable = true
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.03f, 7f)
                    syncTimeoutCard(this, tv, opt, f)
                }
                setOnClickListener {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.System.canWrite(ctx)) {
                        try {
                            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, opt.millis)
                            activeTimeout = opt.millis
                            tCards.forEachIndexed { idx, (cView, tView) ->
                                syncTimeoutCard(cView, tView, baseTimeouts[idx], cView.hasFocus())
                            }
                            Toast.makeText(ctx, "Sleep timer: ${opt.label}", Toast.LENGTH_SHORT).show()
                        } catch (_: Exception) {}
                    } else {
                        Toast.makeText(ctx, "Enable System Brightness/Write Control above first", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            card.addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
            syncTimeoutCard(card, tv, opt, false)
            tCards.add(card to tv)
            panel.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) })
        }
        addBackBtn(ctx, panel, settings, onBack)
    }

    // Builds audio output device list and mute toggle controls.
    fun buildSoundSubPanel(ctx: Context, panel: LinearLayout, settings: AppSettings, onBack: () -> Unit) {
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "ACTIVE AUDIO OUTPUTS")
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val devices = DeviceSpecs.getAudioOutputs(ctx)
        if (devices.isEmpty()) {
            panel.addView(
                PanelSurfaceKit.makeActionRow(ctx, settings, "🔊", DeviceSpecs.mapAudioDeviceType(0), "Default TV audio output", "") {},
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) }
            )
        } else {
            devices.forEach { dev ->
                panel.addView(
                    PanelSurfaceKit.makeActionRow(ctx, settings, "🎧", dev.typeName, dev.productName, "") {},
                    LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) }
                )
            }
        }
        val initialMuted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) am?.isStreamMute(AudioManager.STREAM_MUSIC) == true else false
        lateinit var muteCard: LinearLayout
        muteCard = PanelSurfaceKit.makeActionRow(
            ctx, settings,
            if (initialMuted) "🔇" else "🔈",
            if (initialMuted) "Unmute TV Audio" else "Mute TV Audio",
            "Instant audio toggle"
        ) {
            am?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
            val nowMuted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) am?.isStreamMute(AudioManager.STREAM_MUSIC) == true else !initialMuted
            PanelSurfaceKit.updateActionRow(
                ctx, muteCard,
                if (nowMuted) "🔇" else "🔈",
                if (nowMuted) "Unmute TV Audio" else "Mute TV Audio",
                "Instant audio toggle",
                settings.accentColor
            )
        }
        panel.addView(muteCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) })
        val soundActions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            listOf(android.provider.Settings.Panel.ACTION_VOLUME, android.provider.Settings.ACTION_SOUND_SETTINGS)
        } else {
            listOf(android.provider.Settings.ACTION_SOUND_SETTINGS)
        }
        DeviceSpecs.resolveFirstSupportedIntent(ctx, soundActions)?.let { soundIntent ->
            panel.addView(
                PanelSurfaceKit.makeActionRow(
                    ctx, settings, "🎛", "System Sound & Volume", "Open native TV OS audio panel"
                ) {
                    try { ctx.startActivity(soundIntent) } catch (_: Exception) {}
                },
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) }
            )
        }
        addBackBtn(ctx, panel, settings, onBack)
    }

    // Lists detected TV inputs and launches their setup intents when available.
    fun buildInputsSubPanel(ctx: Context, panel: LinearLayout, settings: AppSettings, onBack: () -> Unit) {
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "DETECTED TV & HDMI INPUTS")
        val inputs = DeviceSpecs.getTvInputs(ctx)
        if (inputs.isEmpty()) {
            val secCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true, secondary = true)
            panel.addView(makeText(ctx, "No external HDMI tuner inputs reported by this TV.", LayoutMetrics.TypeRole.CAPTION, secCol, false).apply {
                Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true)
                setPadding(dp(ctx, 4), dp(ctx, 8), dp(ctx, 4), dp(ctx, 12))
            })
        } else {
            for (inp in inputs) {
                panel.addView(
                    PanelSurfaceKit.makeActionRow(ctx, settings, "📺", inp.label, "Tap to configure or switch source") {
                        try { inp.setupIntent?.let { ctx.startActivity(it) } } catch (_: Exception) {}
                    },
                    LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) }
                )
            }
        }
        addBackBtn(ctx, panel, settings, onBack)
    }

    // Builds Bluetooth power toggle and paired device list with in-place PanelLifecycle updates on Android 12+ permission grant.
    @SuppressLint("MissingPermission")
    fun buildBluetoothPanel(
        ctx: Context,
        panel: LinearLayout,
        settings: AppSettings,
        onBack: () -> Unit
    ): PanelSurfaceKit.PanelLifecycle {
        val bm = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bm?.adapter ?: @Suppress("DEPRECATION") BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) {
            val secCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true, secondary = true)
            panel.addView(makeText(ctx, "Bluetooth hardware not detected on this device.", LayoutMetrics.TypeRole.BODY, secCol, false).apply {
                Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true)
            })
            addBackBtn(ctx, panel, settings, onBack)
            return PanelSurfaceKit.PanelLifecycle()
        }

        val checkPerm = {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        }

        lateinit var statusCard: LinearLayout
        lateinit var permBtn: LinearLayout
        lateinit var emptyTv: TextView
        val devicesBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val deviceRows = HashMap<String, LinearLayout>()

        val refreshBtState = {
            val hasBtPerm = checkPerm()
            val isBtOn = try { adapter.isEnabled } catch (_: Exception) { false }
            PanelSurfaceKit.updateActionRow(
                ctx, statusCard, "🔵",
                if (isBtOn) "Bluetooth Enabled" else "Bluetooth Turned Off",
                "Tap to toggle Bluetooth radio",
                settings.accentColor
            )
            permBtn.visibility = if (!hasBtPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) View.VISIBLE else View.GONE
            if (!hasBtPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                devicesBox.visibility = View.GONE
                emptyTv.visibility = View.GONE
            } else {
                val bonded = try { adapter.bondedDevices?.toList() ?: emptyList() } catch (_: Exception) { emptyList() }
                if (bonded.isEmpty()) {
                    devicesBox.visibility = View.GONE
                    emptyTv.visibility = View.VISIBLE
                } else {
                    emptyTv.visibility = View.GONE
                    devicesBox.visibility = View.VISIBLE
                    val activeAddrs = HashSet<String>(bonded.size)
                    for (dev in bonded) {
                        val addr = dev.address ?: continue
                        activeAddrs.add(addr)
                        val dName = try { dev.name ?: addr } catch (_: Exception) { "Bluetooth Device" }
                        val row = deviceRows.getOrPut(addr) {
                            PanelSurfaceKit.makeActionRow(ctx, settings, "🎧", dName, "Paired • $addr", "") {}.also {
                                devicesBox.addView(it, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) })
                            }
                        }
                        row.visibility = View.VISIBLE
                        PanelSurfaceKit.updateActionRow(ctx, row, "🎧", dName, "Paired • $addr", settings.accentColor)
                    }
                    for ((addr, row) in deviceRows) {
                        if (!activeAddrs.contains(addr)) row.visibility = View.GONE
                    }
                }
            }
        }

        statusCard = PanelSurfaceKit.makeActionRow(
            ctx, settings, "🔵",
            "Bluetooth",
            "Tap to toggle Bluetooth radio"
        ) {
            if (!checkPerm() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (ctx as? Activity)?.requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQ_BLUETOOTH_CONNECT)
                return@makeActionRow
            }
            try {
                val wasOn = try { adapter.isEnabled } catch (_: Exception) { false }
                @Suppress("DEPRECATION")
                if (wasOn) adapter.disable() else adapter.enable()
                Toast.makeText(ctx, if (!wasOn) "Bluetooth Turning On..." else "Bluetooth Turning Off...", Toast.LENGTH_SHORT).show()
                panel.postDelayed({ refreshBtState() }, 350L)
            } catch (_: Exception) {
                Toast.makeText(ctx, "Bluetooth state controlled by TV OS", Toast.LENGTH_SHORT).show()
            }
        }
        panel.addView(statusCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 10) })

        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "PAIRED REMOTES & AUDIO")
        permBtn = PanelSurfaceKit.makeActionRow(ctx, settings, "🔓", "Allow Bluetooth Access", "Tap to view paired devices") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (ctx as? Activity)?.requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQ_BLUETOOTH_CONNECT)
            }
        }
        panel.addView(permBtn, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 8) })

        val emptyCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true, secondary = true)
        emptyTv = makeText(ctx, "No paired Bluetooth devices found.", LayoutMetrics.TypeRole.CAPTION, emptyCol, false).apply {
            Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true)
        }
        panel.addView(emptyTv)
        panel.addView(devicesBox, LinearLayout.LayoutParams(-1, -2))

        refreshBtState()
        addBackBtn(ctx, panel, settings, onBack)
        return PanelSurfaceKit.PanelLifecycle(onActivated = refreshBtState)
    }

    // Displays internal storage usage and lists installed launcher apps for quick app settings access.
    fun buildStorageAndAppsPanel(ctx: Context, panel: LinearLayout, settings: AppSettings, onBack: () -> Unit) {
        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "INTERNAL STORAGE")
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalBytes = stat.blockSizeLong * stat.blockCountLong
        val freeBytes = stat.blockSizeLong * stat.availableBlocksLong
        val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
        val usedPct = ((usedBytes.toDouble() / totalBytes.coerceAtLeast(1L)) * 100).toInt()
        val totalGb = String.format(Locale.US, "%.1f GB", totalBytes / 1_073_741_824.0)
        val freeGb = String.format(Locale.US, "%.1f GB", freeBytes / 1_073_741_824.0)
        val usedGb = String.format(Locale.US, "%.1f GB", usedBytes / 1_073_741_824.0)

        val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
        val storageCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, true, settings.tileColor)
        val storagePri = Themes.getAdaptiveTextColor(storageCols, false, settings.accentColor, backdropOverride = drawerBackdrop)
        val storageAvail = Themes.getAdaptiveHighlightTextColor(storageCols, Color.rgb(108, 245, 175), backdropOverride = drawerBackdrop)
        val storageCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, true, settings.tileColor)
        }
        storageCard.addView(makeText(ctx, "Used: $usedGb / $totalGb ($usedPct%)", LayoutMetrics.TypeRole.BODY, storagePri, true).apply {
            Themes.applySurfaceTextShadow(this, storageCols, backdropOverride = drawerBackdrop)
        })
        storageCard.addView(
            makeText(ctx, "Available Space: $freeGb Free", LayoutMetrics.TypeRole.CAPTION, storageAvail, true).apply {
                Themes.applySurfaceTextShadow(this, storageCols, backdropOverride = drawerBackdrop)
            }
        )
        panel.addView(storageCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 10) })

        PanelSurfaceKit.addSectionHeader(ctx, panel, settings, "INSTALLED APPS")
        val pm = ctx.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase(Locale.ROOT) }

        for (info in apps) {
            val pkg = info.activityInfo.packageName
            val lbl = info.loadLabel(pm).toString()
            panel.addView(
                PanelSurfaceKit.makeActionRow(ctx, settings, "📦", lbl, pkg) {
                    try { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))) } catch (_: Exception) {}
                },
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 6) }
            )
        }
        addBackBtn(ctx, panel, settings, onBack)
    }

    // Reads current system screen brightness as a clamped percentage (10..100).
    fun getCurrentBrightnessPct(ctx: Context): Int = try {
        val raw = Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 200)
        ((raw / 255f) * 100f).toInt().coerceIn(10, 100)
    } catch (_: Exception) { 80 }

    // Applies brightness to the current window and updates system brightness when permitted.
    fun applyBrightness(ctx: Context, pct: Int) {
        val clamped = pct.coerceIn(10, 100)
        (ctx as? Activity)?.window?.let { win ->
            val attr = win.attributes
            attr.screenBrightness = clamped / 100f
            win.attributes = attr
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.System.canWrite(ctx)) {
            try {
                Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, ((clamped / 100f) * 255).toInt())
            } catch (_: Exception) {}
        }
    }

    // Adds or removes a non-interactive warm tint overlay on the activity decor view.
    fun applyWarmTintOverlay(ctx: Context, warmthPct: Int) {
        val root = (ctx as? Activity)?.window?.decorView as? ViewGroup ?: return
        var overlay = root.findViewWithTag<View>(WARM_OVERLAY_TAG)
        if (warmthPct <= 0) {
            if (overlay != null) root.removeView(overlay)
            return
        }
        if (overlay == null) {
            overlay = View(ctx).apply {
                tag = WARM_OVERLAY_TAG
                isClickable = false
                isFocusable = false
            }
            root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        }
        val alpha = ((warmthPct / 100f) * 110).toInt().coerceIn(0, 95)
        overlay.background = ColorDrawable(Color.argb(alpha, 255, 145, 45))
    }

    private fun isTimeoutMatch(cur: Int, opt: Int): Boolean =
        abs(cur - opt) < 60_000 || (opt > 100_000_000 && cur > 100_000_000)

    private fun addSliderCard(
        ctx: Context,
        parent: LinearLayout,
        settings: AppSettings,
        glyphKey: String,
        label: String,
        initPct: Int,
        onChange: (Int) -> Unit
    ): SeekBar {
        val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
        }
        val badgeStyle = PanelSurfaceKit.resolveIconBadgeStyle(glyphKey, settings.accentColor)
        val top = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val glyphSize = dp(ctx, 16)
        top.addView(
            VectorGlyphDesign(ctx, badgeStyle.glyphKey, badgeStyle.primary, badgeStyle.secondary),
            LinearLayout.LayoutParams(glyphSize, glyphSize).apply { rightMargin = dp(ctx, 7) }
        )
        val labelTv = makeText(ctx, label, LayoutMetrics.TypeRole.BODY, Color.WHITE, true)
        val pct = makeText(ctx, "$initPct%", LayoutMetrics.TypeRole.BODY, Color.WHITE, true)
        top.addView(labelTv)
        top.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        top.addView(pct)
        card.addView(top)

        val syncSliderCardStyle = { focused: Boolean ->
            val cardCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, focused, settings.tileColor)
            card.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, focused, settings.tileColor, focused = focused)
            labelTv.setTextColor(Themes.getAdaptiveTextColor(cardCols, false, settings.accentColor, backdropOverride = drawerBackdrop))
            Themes.applySurfaceTextShadow(labelTv, cardCols, backdropOverride = drawerBackdrop)
            pct.setTextColor(Themes.getAdaptiveHighlightTextColor(cardCols, settings.accentColor, backdropOverride = drawerBackdrop))
            Themes.applySurfaceTextShadow(pct, cardCols, backdropOverride = drawerBackdrop)
        }
        syncSliderCardStyle(false)

        val sb = SeekBar(ctx).apply {
            max = 100
            progress = initPct
            isFocusable = true
            setOnFocusChangeListener { _, f ->
                AnimationController.animateFocus(card, f, settings.motionStyle, 1.02f, 6f)
                syncSliderCardStyle(f)
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    pct.text = "$p%"
                    if (user) onChange(p)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        card.addView(sb, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(ctx, 5) })
        parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(ctx, 7) })
        return sb
    }

    private fun addBackBtn(ctx: Context, panel: LinearLayout, settings: AppSettings, onBack: () -> Unit) {
        val drawerBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true)
        val btnCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, true, settings.tileColor)
        val btn = ContrastTextView(ctx).apply {
            text = "‹  Back to Quick Settings"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Themes.getAdaptiveTextColor(btnCols, false, settings.accentColor, backdropOverride = drawerBackdrop))
            Themes.applySurfaceTextShadow(this, btnCols, backdropOverride = drawerBackdrop)
            gravity = Gravity.CENTER
            isFocusable = true
            background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, true, settings.tileColor)
            setOnFocusChangeListener { v, f ->
                AnimationController.animateFocus(v, f, settings.motionStyle, 1.04f, 6f)
                v.background = PanelSurfaceKit.glassCardBg(ctx, settings.accentColor, true, settings.tileColor, focused = f)
                setTextColor(Themes.getAdaptiveTextColor(btnCols, false, settings.accentColor, backdropOverride = drawerBackdrop))
                Themes.applySurfaceTextShadow(this, btnCols, backdropOverride = drawerBackdrop)
            }
            setOnClickListener { onBack() }
        }
        panel.addView(btn, LinearLayout.LayoutParams(-1, dp(ctx, 46)).apply {
            topMargin = dp(ctx, 10)
            bottomMargin = dp(ctx, 20)
        })
    }

    private fun makeText(
        ctx: Context,
        v: String,
        role: LayoutMetrics.TypeRole,
        col: Int,
        bld: Boolean,
        themeKey: String? = null
    ) = ContrastTextView(ctx).apply {
        text = v
        LayoutMetrics.applyDynamicTextSize(this, role)
        setTextColor(col)
        if (bld) typeface = Typeface.DEFAULT_BOLD
        if (themeKey != null) Themes.applyCrispTextShadow(this, themeKey)
    }

    private fun dp(ctx: Context, v: Int): Int = LayoutMetrics.dp(ctx, v)
}
