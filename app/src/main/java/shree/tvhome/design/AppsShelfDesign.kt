// Important instructions:
// - Keep app shelf layout dynamic with zero favorite badges, zero forced requestFocus(), and single-source geometry math.
// - Cache installed app lists and labels cleanly, and delegate tile rendering & context menus to AppTileDesign.
package shree.tvhome.design

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import java.util.Locale

object AppsShelfDesign {
    private data class ShelfGeometry(
        val colCount: Int,
        val gap: Int,
        val cellW: Int,
        val tileW: Int,
        val tileH: Int,
        val sideMargin: Int
    )
    private var cachedApps: List<ResolveInfo>? = null
    private var lastAppSignature = ""
    private var lastFavSignature = ""
    private var hasAssignedInitialFocus = false
    // Clears cached package lists, labels, and rendered icon/color caches to keep RAM clean.
    fun clearCache() {
        cachedApps = null
        lastAppSignature = ""
        lastFavSignature = ""
        AppTileDesign.clearAssetCache()
    }
    // Computes responsive shelf column count and proportional gaps inside the 3D embedded shelf well.
    private fun computeShelfGeometry(ctx: Context, settings: AppSettings): ShelfGeometry {
        val sizeSpec = Themes.getTileSizeSpec(settings.tileSize)
        val screenW = ctx.resources.displayMetrics.widthPixels
        val sidePad = LayoutMetrics.screenHorizontalPadding(ctx) * 2
        val innerBoxPad = LayoutMetrics.dynamicSpace(ctx, ratio = 0.014f, minDp = 12, maxDp = 22, horizontal = true) * 2
        val gap = LayoutMetrics.dynamicSpace(ctx, ratio = 0.014f, minDp = 12, maxDp = 24, horizontal = true)
        val minStageW = dp(ctx, Themes.PANEL_MIN_WIDTH_DP)
        val rightStageW = maxOf(minStageW, (screenW * (settings.panelWidthPct / 100f)).toInt())
        val stageClearance = LayoutMetrics.dynamicSpace(ctx, ratio = 0.018f, minDp = 12, maxDp = 30, horizontal = true)
        val availableW = maxOf(dp(ctx, 200), screenW - sidePad - innerBoxPad - rightStageW - stageClearance)
        val desiredTilePx = dp(ctx, sizeSpec.desiredGridDp)
        val colRange = Themes.GRID_COL_RANGE
        val colCount = ((availableW + gap) / (desiredTilePx + gap)).coerceIn(colRange.first, colRange.last)
        val cellW = maxOf(1, (availableW - (gap * (colCount - 1))) / colCount)
        val tileW = maxOf(1, (cellW * 0.90f).toInt())
        val bannerH = maxOf(dp(ctx, 44), (tileW * 9f / 16f).toInt())
        val extraNameplateH = LayoutMetrics.dynamicSpace(ctx, ratio = 0.026f, minDp = 20, maxDp = 26, horizontal = false)
        val tileH = maxOf(1, bannerH + extraNameplateH)
        val sideMargin = maxOf(0, (cellW - tileW) / 2)
        return ShelfGeometry(colCount, gap, cellW, tileW, tileH, sideMargin)
    }
    // Builds a shelf header row with colorful vector icon, optional A-Z/Z-A sort toggle, and live app count badge.
    fun createHeader(
        ctx: Context,
        title: String,
        isFavoritesRow: Boolean,
        settings: AppSettings? = null,
        onSortChanged: (() -> Unit)? = null
    ): LinearLayout {
        val isHiddenRow = title.contains("HIDDEN", ignoreCase = true)
        val cleanTitle = title.replace("♥", "").replace("⊞", "").replace("👁", "").trim()
        val glyphKey = when {
            isFavoritesRow -> "heart"
            isHiddenRow -> "eye"
            else -> "apps"
        }
        val iconPrimary = when {
            isFavoritesRow -> Color.rgb(255, 92, 148)
            isHiddenRow -> Color.rgb(255, 198, 72)
            else -> Color.rgb(68, 218, 255)
        }
        val iconSecondary = when {
            isFavoritesRow -> Color.rgb(255, 178, 92)
            isHiddenRow -> Color.rgb(255, 108, 138)
            else -> Color.rgb(168, 128, 255)
        }

        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            val pH = dp(ctx, 14)
            val pV = dp(ctx, 5)
            setPadding(pH, pV, pH, pV)

            val iconSize = dp(ctx, 15)
            addView(
                VectorGlyphDesign(ctx, glyphKey, iconPrimary, iconSecondary),
                LinearLayout.LayoutParams(iconSize, iconSize).apply { rightMargin = dp(ctx, 8) }
            )
            val titleTv = TextView(ctx).apply {
                text = cleanTitle
                textSize = 11.2f
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.08f
                isSingleLine = true
            }
            addView(titleTv, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(ctx, 10) })

            var sortPill: TextView? = null
            if (!isFavoritesRow && settings != null && onSortChanged != null) {
                sortPill = TextView(ctx).apply {
                    text = if (settings.sortOrder == "za") "⇅  Z-A ORDER" else "⇅  A-Z ORDER"
                    textSize = 10f
                    typeface = Typeface.DEFAULT_BOLD
                    isSingleLine = true
                    maxLines = 1
                    setPadding(dp(ctx, 12), dp(ctx, 4), dp(ctx, 12), dp(ctx, 4))
                    isFocusable = true
                    background = badgeBg(ctx, false, settings)
                    setOnFocusChangeListener { v, f ->
                        LayoutMetrics.applyFocusSpring(v, f, 1.05f, 4f)
                        v.background = badgeBg(ctx, f, settings)
                    }
                    setOnClickListener {
                        settings.sortOrder = if (settings.sortOrder == "za") "az" else "za"
                        text = if (settings.sortOrder == "za") "⇅  Z-A ORDER" else "⇅  A-Z ORDER"
                        onSortChanged()
                    }
                }
                addView(sortPill, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(ctx, 8) })
            }
            val countTv = TextView(ctx).apply {
                tag = "count_tv"
                text = "0 Apps"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(ctx, 11), dp(ctx, 4), dp(ctx, 11), dp(ctx, 4))
                background = badgeBg(ctx, false, settings)
            }
            addView(countTv)

            val syncHeaderColors = {
                val primaryCol = Themes.getPrimaryTextColor(settings?.tileColor)
                val secondaryCol = Themes.getSecondaryTextColor(settings?.tileColor)
                titleTv.setTextColor(primaryCol)
                sortPill?.setTextColor(primaryCol)
                sortPill?.background = badgeBg(ctx, sortPill?.hasFocus() == true, settings)
                countTv.setTextColor(secondaryCol)
                countTv.background = badgeBg(ctx, false, settings)
            }
            syncHeaderColors()
            if (settings != null) {
                settings.addStyleListener(syncHeaderColors)
                addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {}
                    override fun onViewDetachedFromWindow(v: View) { settings.removeStyleListener(syncHeaderColors) }
                })
            }
        }
    }
    // Populates the hidden-apps horizontal ribbon when hidden packages exist.
    fun populateHiddenRibbon(
        ctx: Context,
        settings: AppSettings,
        hiddenSection: LinearLayout,
        hiddenRow: LinearLayout,
        hiddenCount: TextView,
        onUnhideApp: (String, String) -> Unit
    ) {
        val pm = ctx.packageManager
        val hiddenSet = settings.getHiddenApps()
        val hiddenApps = getInstalledApps(ctx, pm).filter { hiddenSet.contains(it.activityInfo.packageName) }
        if (hiddenApps.isEmpty()) {
            hiddenSection.visibility = View.GONE
            hiddenRow.removeAllViews()
            return
        }
        hiddenSection.visibility = View.VISIBLE
        hiddenCount.text = "${hiddenApps.size} Hidden • Select for Options"
        val geom = computeShelfGeometry(ctx, settings)
        val sizeSpec = Themes.getTileSizeSpec(settings.tileSize)
        val tileW = (geom.cellW * sizeSpec.hiddenScale).toInt()
        val bannerH = maxOf(dp(ctx, 44), (tileW * 9f / 16f).toInt())
        val tileH = bannerH + dp(ctx, 26)
        val sideMargin = maxOf(0, (geom.cellW - tileW) / 2)
        hiddenRow.setPadding(sideMargin, dp(ctx, 4), sideMargin, dp(ctx, 4))
        hiddenRow.removeAllViews()
        val hiddenActions = object : AppTileDesign.TileActions {
            override fun onToggleFavorite(pkg: String, label: String) {}
            override fun onMoveFavorite(pkg: String, delta: Int) {}
            override fun onHideApp(pkg: String, label: String) { onUnhideApp(pkg, label) }
        }
        hiddenApps.forEachIndexed { idx, info ->
            val tile = AppTileDesign.create(
                ctx = ctx,
                pm = pm,
                settings = settings,
                info = info,
                isFavRow = false,
                isFav = false,
                canMoveLeft = false,
                canMoveRight = false,
                w = tileW,
                h = tileH,
                actions = hiddenActions,
                isHiddenMode = true
            )
            val p = LinearLayout.LayoutParams(tileW, tileH).apply {
                if (idx < hiddenApps.lastIndex) rightMargin = geom.gap
            }
            hiddenRow.addView(tile, p)
        }
    }
        // Populates favorites and main conveyor tiles in-place without recreating views when only styles/sizes change.
    fun populate(
        ctx: Context,
        settings: AppSettings,
        favSection: LinearLayout,
        favRow: LinearLayout,
        favCount: TextView,
        appGrid: LinearLayout,
        allCount: TextView,
        shouldRequestFocus: Boolean,
        restorePkg: String?,
        isDrawerOpen: Boolean,
        actions: AppTileDesign.TileActions
    ) {
        val pm = ctx.packageManager
        val visibleApps = getInstalledApps(ctx, pm).filter { !settings.getHiddenApps().contains(it.activityInfo.packageName) }
        val byPkg = visibleApps.associateBy { it.activityInfo.packageName }
        val favOrder = settings.getOrderedFavorites()
        val favApps = favOrder.mapNotNull { byPkg[it] }
        val sortedAll = if (settings.sortOrder == "za") {
            visibleApps.sortedByDescending { AppTileDesign.getCachedLabel(pm, it).lowercase(Locale.ROOT) }
        } else {
            visibleApps.sortedBy { AppTileDesign.getCachedLabel(pm, it).lowercase(Locale.ROOT) }
        }
        val geom = computeShelfGeometry(ctx, settings)
        val currentFavSig = favApps.joinToString { it.activityInfo.packageName }
        val favInnerPad = LayoutMetrics.dynamicSpace(ctx, ratio = 0.006f, minDp = 4, maxDp = 10, horizontal = false)
        favSection.visibility = View.VISIBLE
        if (favApps.isEmpty()) {
            favCount.text = "0 Apps • Long-press any app to pin"
            favRow.removeAllViews()
            favRow.minimumHeight = geom.tileH + (favInnerPad * 2)
            lastFavSignature = ""
        } else {
            favCount.text = "${favApps.size} Apps"
            favRow.minimumHeight = geom.tileH + (favInnerPad * 2)
            favRow.setPadding(geom.sideMargin, favInnerPad, geom.sideMargin, favInnerPad)
            if (currentFavSig != lastFavSignature) {
                favRow.removeAllViews()
                favApps.forEachIndexed { idx, info ->
                    val tile = AppTileDesign.create(
                        ctx = ctx,
                        pm = pm,
                        settings = settings,
                        info = info,
                        isFavRow = true,
                        isFav = true,
                        canMoveLeft = idx > 0,
                        canMoveRight = idx < favApps.lastIndex,
                        w = geom.tileW,
                        h = geom.tileH,
                        actions = actions
                    )
                    val p = LinearLayout.LayoutParams(geom.tileW, geom.tileH).apply {
                        if (idx < favApps.lastIndex) rightMargin = geom.gap
                    }
                    favRow.addView(tile, p)
                }
                lastFavSignature = currentFavSig
            } else {
                for (i in 0 until favRow.childCount) {
                    val child = favRow.getChildAt(i)
                    AppTileDesign.updateTileAppearance(child, settings, geom.tileW, geom.tileH)
                    animateLayoutParams(child, geom.tileW, geom.tileH, 0, if (i < favRow.childCount - 1) geom.gap else 0)
                }
            }
        }
        allCount.text = "${sortedAll.size} Apps"
        val favSet = favOrder.toSet()
        val currentAppSig = sortedAll.joinToString { it.activityInfo.packageName } + "_${favSet.size}"
        var conveyor = appGrid.findViewWithTag<CinemaConveyorShelf>("spatial_engine")
        if (conveyor == null || currentAppSig != lastAppSignature) {
            appGrid.removeAllViews()
            conveyor = CinemaConveyorShelf(ctx).apply { tag = "spatial_engine" }
            appGrid.addView(
                conveyor,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
            )
            sortedAll.forEach { info ->
                val tile = AppTileDesign.create(
                    ctx = ctx,
                    pm = pm,
                    settings = settings,
                    info = info,
                    isFavRow = false,
                    isFav = favSet.contains(info.activityInfo.packageName),
                    canMoveLeft = false,
                    canMoveRight = false,
                    w = geom.tileW,
                    h = geom.tileH,
                    actions = actions
                )
                conveyor.addView(tile)
            }
            lastAppSignature = currentAppSig
            conveyor.updateConveyorMetrics(geom.colCount, geom.tileW, geom.tileH, geom.gap, animate = false)
        } else {
            for (i in 0 until conveyor.childCount) {
                AppTileDesign.updateTileAppearance(conveyor.getChildAt(i), settings, geom.tileW, geom.tileH)
            }
            conveyor.updateConveyorMetrics(geom.colCount, geom.tileW, geom.tileH, geom.gap, animate = true)
        }
        // Assign default initial focus only once on first launch (never force focus on settings/panel updates).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isDrawerOpen && shouldRequestFocus && !hasAssignedInitialFocus) {
            hasAssignedInitialFocus = true
            val targetView = if (restorePkg != null) {
                favRow.findViewWithTag<View>("fav_$restorePkg")
                    ?: conveyor.findViewWithTag<View>("all_$restorePkg")
            } else null
            val defaultTile = targetView ?: favRow.getChildAt(0) ?: conveyor.getActiveItemView() ?: conveyor.getChildAt(0)
            defaultTile?.isFocusedByDefault = true
        }
    }
    // Smoothly animates tile size and horizontal margin changes in-place when layout metrics update.
    private fun animateLayoutParams(view: View, w: Int, h: Int, lMargin: Int, rMargin: Int) {
        val p = view.layoutParams as? LinearLayout.LayoutParams ?: return
        val startW = p.width
        val startH = p.height
        val startL = p.leftMargin
        val startR = p.rightMargin
        if (startW == w && startH == h && startL == lMargin && startR == rMargin) return
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 320L
            interpolator = LayoutMetrics.FLUID_SPRING
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                p.width = (startW + (w - startW) * f).toInt()
                p.height = (startH + (h - startH) * f).toInt()
                p.leftMargin = (startL + (lMargin - startL) * f).toInt()
                p.rightMargin = (startR + (rMargin - startR) * f).toInt()
                view.requestLayout()
            }
            start()
        }
    }
    // Queries Leanback and standard launcher activities once per cache lifecycle.
    private fun getInstalledApps(ctx: Context, pm: PackageManager): List<ResolveInfo> {
        cachedApps?.let { return it }
        val map = LinkedHashMap<String, ResolveInfo>()
        LayoutMetrics.addApps(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, map, ctx.packageName)
        LayoutMetrics.addApps(pm, Intent.CATEGORY_LAUNCHER, map, ctx.packageName)
        val result = map.values.toList()
        cachedApps = result
        return result
    }
    private fun badgeBg(ctx: Context, focused: Boolean, settings: AppSettings? = null): GradientDrawable {
        val accent = settings?.accentColor ?: Color.rgb(72, 196, 255)
        val glass = Themes.getGlassPanelColors(settings?.tileColor, accent, elevated = focused)
        return GradientDrawable().apply {
            setColor(LayoutMetrics.withAlpha(glass.first(), if (focused) 195 else 85))
            if (focused) {
                setStroke(dp(ctx, 1), accent)
            } else {
                setStroke(0, Color.TRANSPARENT)
            }
            cornerRadius = LayoutMetrics.dpF(ctx, 999f)
        }
    }
    private fun dp(ctx: Context, v: Int): Int = LayoutMetrics.dp(ctx, v)
}
