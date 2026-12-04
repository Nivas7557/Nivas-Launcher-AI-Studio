// Important instructions:
// - Dedicated 4-card glass App Context & App Info modal (Open, Favorite/Reorder, App Info, Disable, Uninstall, Hide/Unhide).
// - Derive all dialog dimensions and paddings dynamically from LayoutMetrics without hardcoded values.
package shree.tvhome.design

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import shree.tvhome.core.AnimationController
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import shree.tvhome.panels.PanelSurfaceKit

object AppMenuDialogDesign {
    // Opens the contextual glass modal for any visible or hidden app tile.
    fun show(
        ctx: Context,
        pm: PackageManager,
        settings: AppSettings,
        pkg: String,
        label: String,
        isFavRow: Boolean,
        isFav: Boolean,
        canMoveLeft: Boolean,
        canMoveRight: Boolean,
        isHiddenMode: Boolean = false,
        onLaunch: () -> Unit,
        onToggleFav: () -> Unit = {},
        onMoveFav: (Int) -> Unit = {},
        onHideOrUnhide: () -> Unit = {}
    ) {
        val dialog = Dialog(ctx).apply { requestWindowFeature(Window.FEATURE_NO_TITLE) }
        val padH = LayoutMetrics.dynamicSpace(ctx, 0.020f, 16, 26, true)
        val padV = LayoutMetrics.dynamicSpace(ctx, 0.020f, 14, 22, false)
        val gap = LayoutMetrics.dynamicSpace(ctx, 0.010f, 6, 12, false)
        val dialogBackdrop = Themes.resolvePanelBackdrop(settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
        val primaryCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
        val secondaryCol = Themes.getPanelTextColor(settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true, secondary = true)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
            background = PanelSurfaceKit.glassContainerBg(
                ctx = ctx,
                themeKey = settings.tileColor,
                accent = settings.accentColor,
                cornerRadiusDp = 26f,
                elevated = true,
                dialogStrong = true
            )
        }
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, padV / 2)
        }
        val iconImg = ImageView(ctx).apply {
            try { setImageDrawable(pm.getApplicationIcon(pkg)) } catch (_: Exception) {}
        }
        val iconBoxSize = LayoutMetrics.dp(ctx, 42)
        header.addView(iconImg, LinearLayout.LayoutParams(iconBoxSize, iconBoxSize).apply { rightMargin = padH / 2 })
        val titleCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(ContrastTextView(ctx).apply {
            text = label
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.HEADING)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(primaryCol)
            Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
        })
        titleCol.addView(ContrastTextView(ctx).apply {
            text = pkg
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
            typeface = Typeface.MONOSPACE
            setTextColor(secondaryCol)
            Themes.applyPanelTextShadow(this, settings.tileColor, settings.accentColor, elevated = true, dialogStrong = true)
        })
        header.addView(titleCol, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header)
        val actionList = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val infoSheet = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        fun makeActionCard(icon: String, title: String, sub: String, tint: Int, flipX: Boolean = false, onClick: () -> Unit): LinearLayout {
            return LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isFocusable = true
                isClickable = true
                val cPadH = LayoutMetrics.dynamicSpace(ctx, 0.012f, 10, 16, true)
                val cPadV = LayoutMetrics.dynamicSpace(ctx, 0.009f, 7, 12, false)
                setPadding(cPadH, cPadV, cPadH, cPadV)
                val resolved = PanelSurfaceKit.resolveIconBadgeStyle(icon, tint)
                val gSize = LayoutMetrics.dp(ctx, 18)
                val badge = FrameLayout(ctx).apply {
                    background = PanelSurfaceKit.glassBadgeBg(ctx, tint, resolved.secondary, cornerRadiusDp = 8f)
                    addView(
                        VectorGlyphDesign(
                            ctx,
                            resolved.glyphKey,
                            Themes.getPanelHighlightTextColor(settings.tileColor, tint, settings.accentColor, elevated = true, dialogStrong = true),
                            resolved.secondary
                        ).apply {
                            if (flipX) rotation = 180f
                        },
                        FrameLayout.LayoutParams(gSize, gSize, Gravity.CENTER)
                    )
                }
                val titleTv = ContrastTextView(ctx).apply {
                    text = title
                    LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.BODY)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(primaryCol)
                }
                val subTv = ContrastTextView(ctx).apply {
                    text = sub
                    LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.MICRO)
                    setTextColor(secondaryCol)
                }
                val syncCardBg = {
                    val focused = hasFocus()
                    val cardCols = PanelSurfaceKit.glassCardFillColors(tint, focused, settings.tileColor)
                    background = PanelSurfaceKit.glassCardBg(
                        ctx = ctx,
                        accent = tint,
                        active = focused,
                        themeKey = settings.tileColor,
                        cornerRadiusDp = 18f
                    )
                    titleTv.setTextColor(Themes.getAdaptiveTextColor(cardCols, secondary = false, accentColor = tint, backdropOverride = dialogBackdrop))
                    subTv.setTextColor(Themes.getAdaptiveTextColor(cardCols, secondary = true, accentColor = tint, backdropOverride = dialogBackdrop))
                    Themes.applySurfaceTextShadow(titleTv, cardCols, backdropOverride = dialogBackdrop)
                    Themes.applySurfaceTextShadow(subTv, cardCols, backdropOverride = dialogBackdrop)
                }
                syncCardBg()
                setOnFocusChangeListener { v, f ->
                    AnimationController.animateFocus(v, f, settings.motionStyle, 1.035f, 7f)
                    syncCardBg()
                }
                setOnClickListener { onClick() }
                val bSize = LayoutMetrics.dp(ctx, 36)
                addView(badge, LinearLayout.LayoutParams(bSize, bSize).apply { rightMargin = cPadH })
                val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                col.addView(titleTv)
                col.addView(subTv)
                addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            }
        }
        actionList.addView(
            makeActionCard("play", "Open App", "Launch on TV screen", settings.accentColor) {
                dialog.dismiss()
                onLaunch()
            },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap }
        )
        if (!isHiddenMode) {
            actionList.addView(
                makeActionCard(
                    "sparkle",
                    if (isFav) "Remove from Favorites" else "Add to Favorites",
                    if (isFav) "Unpin from top favorites ribbon" else "Pin to top favorites ribbon",
                    Color.rgb(235, 196, 108)
                ) {
                    dialog.dismiss()
                    onToggleFav()
                },
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap }
            )
            if (isFavRow && (canMoveLeft || canMoveRight)) {
                val orderRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                if (canMoveLeft) {
                    orderRow.addView(
                        makeActionCard("back", "Move Left", "Reorder earlier", Color.rgb(112, 198, 248)) {
                            dialog.dismiss()
                            onMoveFav(-1)
                        },
                        LinearLayout.LayoutParams(0, -2, 1f).apply { if (canMoveRight) rightMargin = gap }
                    )
                }
                if (canMoveRight) {
                    orderRow.addView(
                        makeActionCard("back", "Move Right", "Reorder later", Color.rgb(112, 198, 248), flipX = true) {
                            dialog.dismiss()
                            onMoveFav(1)
                        },
                        LinearLayout.LayoutParams(0, -2, 1f)
                    )
                }
                actionList.addView(orderRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap })
            }
        }
        actionList.addView(
            makeActionCard("info", "App Info", "Version, package specs & system details", Color.rgb(122, 202, 248)) {
                actionList.visibility = View.GONE
                infoSheet.visibility = View.VISIBLE
            },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap }
        )
        actionList.addView(
            makeActionCard(
                "eye",
                if (isHiddenMode) "Unhide to Home" else "Hide from Home",
                if (isHiddenMode) "Restore app back to launcher shelves" else "Hide app from launcher shelves",
                if (isHiddenMode) Color.rgb(92, 224, 168) else Color.rgb(175, 195, 235)
            ) {
                dialog.dismiss()
                onHideOrUnhide()
            },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap }
        )
        val pkgInfo = try { pm.getPackageInfo(pkg, 0) } catch (_: Exception) { null }
        val verName = pkgInfo?.versionName ?: "1.0"
        val infoCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, active = false, themeKey = settings.tileColor)
        infoSheet.addView(ContrastTextView(ctx).apply {
            text = "Version: $verName\nPackage: $pkg\nStorage & App Management"
            LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
            setTextColor(Themes.getAdaptiveTextColor(infoCols, secondary = false, accentColor = settings.accentColor, backdropOverride = dialogBackdrop))
            Themes.applySurfaceTextShadow(this, infoCols, backdropOverride = dialogBackdrop)
            setPadding(padH / 2, padV / 2, padH / 2, padV / 2)
            background = PanelSurfaceKit.glassCardBg(
                ctx = ctx,
                accent = settings.accentColor,
                active = false,
                themeKey = settings.tileColor,
                cornerRadiusDp = 14f
            )
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap })
        infoSheet.addView(
            makeActionCard("gear", "Disable / App Settings", "Manage permissions, storage or disable", Color.rgb(235, 188, 108)) {
                dialog.dismiss()
                try {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                    Toast.makeText(ctx, "App details unavailable", Toast.LENGTH_SHORT).show()
                }
            },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap }
        )
        infoSheet.addView(
            makeActionCard("power", "Uninstall App", "Remove application from TV", Color.rgb(245, 118, 128)) {
                dialog.dismiss()
                try {
                    val delIntent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (delIntent.resolveActivity(pm) != null) ctx.startActivity(delIntent)
                } catch (_: Exception) {}
            },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = gap }
        )
        infoSheet.addView(
            makeActionCard("back", "Back to Actions", "Return to app actions", settings.accentColor) {
                infoSheet.visibility = View.GONE
                actionList.visibility = View.VISIBLE
            },
            LinearLayout.LayoutParams(-1, -2)
        )
        root.addView(actionList)
        root.addView(infoSheet)
        dialog.setContentView(root, LinearLayout.LayoutParams(LayoutMetrics.dynamicSpace(ctx, 0.34f, 260, 420, true), -2))
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }
}
