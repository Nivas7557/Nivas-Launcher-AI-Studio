// Important instructions:
// - Keep app shelf layout dynamic using proportional vertical/horizontal allotment ratios and single-source geometry math.
// - Cache installed apps and reuse existing tile views in-place across sort, favorite, and style updates with zero forced requestFocus() or full view rebuilds.
package shree.tvhome.design

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import shree.tvhome.core.AppSettings
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import shree.tvhome.panels.PanelSurfaceKit
import java.util.Locale

object AppsShelfDesign {
    private data class ShelfGeometry(
        val colCount: Int,
        val gap: Int,
        val cellW: Int,
        val tileW: Int,
        val tileH: Int,
        val favTileW: Int,
        val favTileH: Int,
        val sideMargin: Int
    )

    private var cachedApps: List<ResolveInfo>? = null
    private val mainTileViews = HashMap<String, View>()
    private val favTileViews = HashMap<String, View>()
    private val hiddenTileViews = HashMap<String, View>()
    private var lastAppSequence: List<String> = emptyList()
    private var lastFavSequence: List<String> = emptyList()
    private var lastHiddenSequence: List<String> = emptyList()
    private var hasAssignedInitialFocus = false

    // Clears cached package lists, reusable tile view pools, and rendered icon/color caches cleanly.
    fun clearCache() {
        cachedApps = null
        mainTileViews.clear()
        favTileViews.clear()
        hiddenTileViews.clear()
        lastAppSequence = emptyList()
        lastFavSequence = emptyList()
        lastHiddenSequence = emptyList()
        AppTileDesign.clearAssetCache()
    }

    // Returns the active grid column count C from the shared shelf geometry calculator so other UI components stay synced.
    fun getCurrentColumnCount(ctx: Context, settings: AppSettings): Int {
        return computeShelfGeometry(ctx, settings, hasFavorites = settings.getOrderedFavorites().isNotEmpty()).colCount
    }

    // Computes responsive shelf column count and vertical-height-aware tile sizes so Favorites + 3 conveyor bands fit unclipped.
    private fun computeShelfGeometry(ctx: Context, settings: AppSettings, hasFavorites: Boolean): ShelfGeometry {
        val sizeSpec = Themes.getTileSizeSpec(settings.tileSize)
        val dm = ctx.resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels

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
        val idealTileW = maxOf(1, (cellW * 0.90f).toInt())

        // Compute available vertical height budget from shared screen ratios so rows never slice vertically.
        val verticalEdgeGap = maxOf(dp(ctx, 18), (screenH * Themes.VERTICAL_EDGE_SAFE_RATIO).toInt())
        val topBarH = LayoutMetrics.dynamicSpace(ctx, Themes.HEADER_BAR_HEIGHT_RATIO, Themes.HEADER_BAR_MIN_DP, Themes.HEADER_BAR_MAX_DP, false)
        val bandGap = LayoutMetrics.dynamicSpace(ctx, Themes.SHELF_BAND_GAP_RATIO, 8, 16, false)
        val headerChipApproxH = LayoutMetrics.dynamicSpace(ctx, 0.042f, 26, 38, false)
        val shelfPadV = LayoutMetrics.dynamicSpace(ctx, 0.012f, 10, 16, false) * 2

        val bodyContentH = (screenH - (verticalEdgeGap * 2) - topBarH - (bandGap * 2) - (headerChipApproxH * 2) - shelfPadV)
            .coerceAtLeast(dp(ctx, 240))

        val favInnerPad = LayoutMetrics.dynamicSpace(ctx, ratio = 0.005f, minDp = 3, maxDp = 8, horizontal = false)
        val favBandBudgetH = if (hasFavorites) {
            (screenH * Themes.FAV_BAND_HEIGHT_RATIO).toInt().coerceIn(dp(ctx, 64), (bodyContentH * 0.30f).toInt())
        } else {
            LayoutMetrics.dynamicSpace(ctx, ratio = 0.018f, minDp = 10, maxDp = 18, horizontal = false)
        }
        val allStageBudgetH = (bodyContentH - favBandBudgetH).coerceAtLeast(dp(ctx, 175))

        val extraNameplateH = if (settings.nameplateMode == "hidden") 0 else LayoutMetrics.nameplateReservePx(ctx)
        val idealBannerH = maxOf(dp(ctx, 42), (idealTileW * 9f / 16f).toInt())
        val idealTileH = idealBannerH + extraNameplateH

        // Reserve vertical space for 15% top + 20% center prime focus + 15% bottom band (2.50x) plus clearances.
        val verticalConveyorClearance = LayoutMetrics.dynamicSpace(ctx, 0.022f, 16, 28, false)
        val maxMainTileH = ((allStageBudgetH - verticalConveyorClearance) / 2.58f).toInt().coerceAtLeast(dp(ctx, 56))
        val clampedTileH = minOf(idealTileH, maxMainTileH)
        val finalTileW = if (clampedTileH < idealTileH) {
            val scaledBannerH = (clampedTileH - extraNameplateH).coerceAtLeast(dp(ctx, 36))
            minOf(idealTileW, (scaledBannerH * 16f / 9f).toInt())
        } else {
            idealTileW
        }

        val favTileH = if (hasFavorites) {
            minOf(clampedTileH, (favBandBudgetH - favInnerPad * 2).coerceAtLeast(dp(ctx, 52)))
        } else {
            clampedTileH
        }
        val favTileW = if (favTileH < clampedTileH) {
            val fBannerH = (favTileH - extraNameplateH).coerceAtLeast(dp(ctx, 34))
            minOf(finalTileW, (fBannerH * 16f / 9f).toInt())
        } else {
            finalTileW
        }

        val sideMargin = maxOf(0, (cellW - finalTileW) / 2)
        return ShelfGeometry(colCount, gap, cellW, finalTileW, clampedTileH, favTileW, favTileH, sideMargin)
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

            val iconSize = dp(ctx, 17)
            addView(
                VectorGlyphDesign(ctx, glyphKey, iconPrimary, iconSecondary),
                LinearLayout.LayoutParams(iconSize, iconSize).apply { rightMargin = dp(ctx, 8) }
            )
            val titleTv = ContrastTextView(ctx).apply {
                text = cleanTitle
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.SUBTITLE)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.07f
                isSingleLine = true
            }
            addView(titleTv, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(ctx, 10) })

            var sortPill: ContrastTextView? = null
            if (!isFavoritesRow && settings != null && onSortChanged != null) {
                sortPill = ContrastTextView(ctx).apply {
                    text = if (settings.sortOrder == "za") "⇅  Z-A ORDER" else "⇅  A-Z ORDER"
                    LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
                    typeface = Typeface.DEFAULT_BOLD
                    isSingleLine = true
                    maxLines = 1
                    setPadding(dp(ctx, 12), dp(ctx, 4), dp(ctx, 12), dp(ctx, 4))
                    isFocusable = true
                    background = badgeBg(ctx, false, settings)
                    setOnFocusChangeListener { v, f ->
                        LayoutMetrics.applyFocusSpring(v, f, 1.05f, 4f)
                        v.background = badgeBg(ctx, f, settings)
                        (v as? TextView)?.let { tv ->
                            val pillCols = PanelSurfaceKit.glassCardFillColors(settings.accentColor, f, settings.tileColor)
                            tv.setTextColor(Themes.getAdaptiveTextColor(pillCols, secondary = false, accentColor = settings.accentColor))
                            Themes.applySurfaceTextShadow(tv, pillCols)
                        }
                    }
                    setOnClickListener {
                        settings.sortOrder = if (settings.sortOrder == "za") "az" else "za"
                        text = if (settings.sortOrder == "za") "⇅  Z-A ORDER" else "⇅  A-Z ORDER"
                        onSortChanged()
                    }
                }
                addView(sortPill, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(ctx, 8) })
            }
            val countTv = ContrastTextView(ctx).apply {
                tag = "count_tv"
                text = "0 Apps"
                LayoutMetrics.applyDynamicTextSize(this, LayoutMetrics.TypeRole.CAPTION)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(ctx, 11), dp(ctx, 4), dp(ctx, 11), dp(ctx, 4))
                background = badgeBg(ctx, false, settings)
            }
            addView(countTv)

            val syncHeaderColors = {
                val accent = settings?.accentColor ?: Color.rgb(72, 196, 255)
                val themeKey = settings?.tileColor
                val sortFocused = sortPill?.hasFocus() == true
                val headerCols = PanelSurfaceKit.glassCardFillColors(accent, false, themeKey)
                val sortCols = PanelSurfaceKit.glassCardFillColors(accent, sortFocused, themeKey)
                titleTv.setTextColor(Themes.getAdaptiveTextColor(headerCols, secondary = false, accentColor = accent))
                Themes.applySurfaceTextShadow(titleTv, headerCols)
                sortPill?.setTextColor(Themes.getAdaptiveTextColor(sortCols, secondary = false, accentColor = accent))
                sortPill?.let { Themes.applySurfaceTextShadow(it, sortCols) }
                sortPill?.background = badgeBg(ctx, sortFocused, settings)
                countTv.setTextColor(Themes.getAdaptiveTextColor(headerCols, secondary = true, accentColor = accent))
                Themes.applySurfaceTextShadow(countTv, headerCols)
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

    // Populates the hidden-apps horizontal ribbon in-place reusing cached hidden tile views.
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
            lastHiddenSequence = emptyList()
            for (i in 0 until hiddenRow.childCount) hiddenRow.getChildAt(i).visibility = View.GONE
            return
        }
        hiddenSection.visibility = View.VISIBLE
        hiddenCount.text = "${hiddenApps.size} Hidden • Select for Options"
        val geom = computeShelfGeometry(ctx, settings, hasFavorites = settings.getOrderedFavorites().isNotEmpty())
        val sizeSpec = Themes.getTileSizeSpec(settings.tileSize)
        val tileW = (geom.cellW * sizeSpec.hiddenScale).toInt()
        val bannerH = maxOf(dp(ctx, 44), (tileW * 9f / 16f).toInt())
        val tileH = bannerH + if (settings.nameplateMode == "hidden") 0 else LayoutMetrics.nameplateReservePx(ctx)
        val sideMargin = maxOf(0, (geom.cellW - tileW) / 2)
        hiddenRow.setPadding(sideMargin, dp(ctx, 4), sideMargin, dp(ctx, 4))

        val hiddenActions = object : AppTileDesign.TileActions {
            override fun onToggleFavorite(pkg: String, label: String) {}
            override fun onMoveFavorite(pkg: String, delta: Int) {}
            override fun onHideApp(pkg: String, label: String) { onUnhideApp(pkg, label) }
        }

        val seq = hiddenApps.map { it.activityInfo.packageName }
        if (seq != lastHiddenSequence) {
            hiddenApps.forEachIndexed { idx, info ->
                val pkg = info.activityInfo.packageName
                val tile = hiddenTileViews.getOrPut(pkg) {
                    AppTileDesign.create(
                        ctx = ctx, pm = pm, settings = settings, info = info,
                        isFavRow = false, isFav = false, canMoveLeft = false, canMoveRight = false,
                        w = tileW, h = tileH, actions = hiddenActions, isHiddenMode = true
                    )
                }
                tile.visibility = View.VISIBLE
                AppTileDesign.updateTileBinding(tile, settings, isFav = false, canMoveLeft = false, canMoveRight = false, targetW = tileW, targetH = tileH)
                val p = LinearLayout.LayoutParams(tileW, tileH).apply {
                    if (idx < hiddenApps.lastIndex) rightMargin = geom.gap
                }
                if (tile.parent !== hiddenRow) {
                    (tile.parent as? ViewGroup)?.removeView(tile)
                    hiddenRow.addView(tile, p)
                } else {
                    tile.layoutParams = p
                }
            }
            for (i in hiddenRow.childCount - 1 downTo 0) {
                val child = hiddenRow.getChildAt(i)
                val tagPkg = (child.tag as? String)?.removePrefix("hidden_") ?: ""
                if (!hiddenSet.contains(tagPkg)) hiddenRow.removeViewAt(i)
            }
            lastHiddenSequence = seq
        } else {
            for (i in 0 until hiddenRow.childCount) {
                val child = hiddenRow.getChildAt(i)
                child.visibility = View.VISIBLE
                AppTileDesign.updateTileAppearance(child, settings, tileW, tileH)
            }
        }
    }

    // Reuses persistent Favorite & All-Apps tile views in-place across sort, favorite, and visual updates (zero view rebuilds).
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

        val hasFavorites = favApps.isNotEmpty()
        val geom = computeShelfGeometry(ctx, settings, hasFavorites)
        val currentFavSeq = favApps.map { it.activityInfo.packageName }
        val favInnerPad = LayoutMetrics.dynamicSpace(ctx, ratio = 0.005f, minDp = 3, maxDp = 8, horizontal = false)
        favSection.visibility = View.VISIBLE

        if (!hasFavorites) {
            favCount.text = "0 Apps • Long-press any app to pin"
            favRow.minimumHeight = LayoutMetrics.dynamicSpace(ctx, ratio = 0.018f, minDp = 10, maxDp = 18, horizontal = false)
            favRow.setPadding(geom.sideMargin, 0, geom.sideMargin, 0)
            for (i in favRow.childCount - 1 downTo 0) favRow.removeViewAt(i)
            lastFavSequence = emptyList()
        } else {
            favCount.text = "${favApps.size} Apps"
            favRow.minimumHeight = geom.favTileH + (favInnerPad * 2)
            favRow.setPadding(geom.sideMargin, favInnerPad, geom.sideMargin, favInnerPad)

            val needFavReorder = currentFavSeq != lastFavSequence
            if (needFavReorder) {
                for (i in favRow.childCount - 1 downTo 0) {
                    val child = favRow.getChildAt(i)
                    val pkg = (child.tag as? String)?.removePrefix("fav_")
                    if (pkg == null || !currentFavSeq.contains(pkg)) favRow.removeViewAt(i)
                }
                favApps.forEachIndexed { idx, info ->
                    val pkg = info.activityInfo.packageName
                    val tile = favTileViews.getOrPut(pkg) {
                        AppTileDesign.create(
                            ctx = ctx, pm = pm, settings = settings, info = info,
                            isFavRow = true, isFav = true,
                            canMoveLeft = idx > 0, canMoveRight = idx < favApps.lastIndex,
                            w = geom.favTileW, h = geom.favTileH, actions = actions
                        )
                    }
                    AppTileDesign.updateTileBinding(
                        tile, settings, isFav = true,
                        canMoveLeft = idx > 0, canMoveRight = idx < favApps.lastIndex,
                        targetW = geom.favTileW, targetH = geom.favTileH
                    )
                    val targetMargin = if (idx < favApps.lastIndex) geom.gap else 0
                    val existingIdx = favRow.indexOfChild(tile)
                    if (existingIdx != idx) {
                        if (tile.parent != null) (tile.parent as? ViewGroup)?.removeView(tile)
                        val p = LinearLayout.LayoutParams(geom.favTileW, geom.favTileH).apply { rightMargin = targetMargin }
                        favRow.addView(tile, idx.coerceAtMost(favRow.childCount), p)
                    } else {
                        animateLayoutParams(tile, geom.favTileW, geom.favTileH, 0, targetMargin)
                    }
                }
                lastFavSequence = currentFavSeq
            } else {
                favApps.forEachIndexed { idx, _ ->
                    val child = favRow.getChildAt(idx) ?: return@forEachIndexed
                    AppTileDesign.updateTileBinding(
                        child, settings, isFav = true,
                        canMoveLeft = idx > 0, canMoveRight = idx < favApps.lastIndex,
                        targetW = geom.favTileW, targetH = geom.favTileH
                    )
                    animateLayoutParams(child, geom.favTileW, geom.favTileH, 0, if (idx < favApps.lastIndex) geom.gap else 0)
                }
            }
        }

        allCount.text = "${sortedAll.size} Apps"
        val favSet = favOrder.toSet()
        val currentAppSeq = sortedAll.map { it.activityInfo.packageName }
        var conveyor = appGrid.findViewWithTag<CinemaConveyorShelf>("spatial_engine")
        if (conveyor == null) {
            conveyor = CinemaConveyorShelf(ctx).apply { tag = "spatial_engine" }
            appGrid.addView(
                conveyor,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
            )
        }

        val prevFocusedPkg = restorePkg
            ?: (conveyor.getActiveItemView()?.tag as? String)?.removePrefix("all_")
        val favHadFocus = favRow.findFocus() != null
        val conveyorHadFocus = conveyor.findFocus() != null
        val needMainReorder = currentAppSeq != lastAppSequence || conveyor.childCount != sortedAll.size

        if (needMainReorder) {
            for (i in conveyor.childCount - 1 downTo 0) {
                val child = conveyor.getChildAt(i)
                val pkg = (child.tag as? String)?.removePrefix("all_")
                if (pkg == null || !currentAppSeq.contains(pkg)) conveyor.removeViewAt(i)
            }
            sortedAll.forEachIndexed { idx, info ->
                val pkg = info.activityInfo.packageName
                val isFav = favSet.contains(pkg)
                val tile = mainTileViews.getOrPut(pkg) {
                    AppTileDesign.create(
                        ctx = ctx, pm = pm, settings = settings, info = info,
                        isFavRow = false, isFav = isFav,
                        canMoveLeft = false, canMoveRight = false,
                        w = geom.tileW, h = geom.tileH, actions = actions
                    )
                }
                AppTileDesign.updateTileBinding(
                    tile, settings, isFav = isFav,
                    canMoveLeft = false, canMoveRight = false,
                    targetW = geom.tileW, targetH = geom.tileH
                )
                val existingIdx = conveyor.indexOfChild(tile)
                if (existingIdx != idx) {
                    if (tile.parent != null) (tile.parent as? ViewGroup)?.removeView(tile)
                    conveyor.addView(tile, idx.coerceAtMost(conveyor.childCount))
                }
            }
            lastAppSequence = currentAppSeq
            conveyor.setShelfBehavior(settings.focusPosition, settings.appsPathMode)
            conveyor.updateConveyorMetrics(geom.colCount, geom.tileW, geom.tileH, geom.gap)
            val newIdx = if (prevFocusedPkg != null) currentAppSeq.indexOf(prevFocusedPkg) else -1
            val targetIdx = if (newIdx >= 0) newIdx else conveyor.getActiveIndex()
            if (targetIdx in 0 until sortedAll.size) {
                conveyor.moveToIndex(targetIdx, animate = false, transferFocus = !isDrawerOpen && (conveyorHadFocus || favHadFocus && !hasFavorites))
            }
        } else {
            sortedAll.forEachIndexed { idx, info ->
                val pkg = info.activityInfo.packageName
                val child = conveyor.getChildAt(idx) ?: return@forEachIndexed
                AppTileDesign.updateTileBinding(
                    child, settings, isFav = favSet.contains(pkg),
                    canMoveLeft = false, canMoveRight = false,
                    targetW = geom.tileW, targetH = geom.tileH
                )
            }
            conveyor.setShelfBehavior(settings.focusPosition, settings.appsPathMode)
            conveyor.updateConveyorMetrics(geom.colCount, geom.tileW, geom.tileH, geom.gap)
        }

        // Assign fresh-launch default focus directly to prime focus j(C+1) = i1 in the All Apps shelf (not TopHeaderBar or Favorites).
        if (!isDrawerOpen && shouldRequestFocus && !hasAssignedInitialFocus) {
            hasAssignedInitialFocus = true
            val targetView = if (restorePkg != null) {
                favRow.findViewWithTag<View>("fav_$restorePkg")
                    ?: conveyor.findViewWithTag<View>("all_$restorePkg")
            } else null
            val defaultTile = targetView ?: conveyor.getActiveItemView() ?: conveyor.getChildAt(0) ?: favRow.getChildAt(0)
            if (defaultTile != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    defaultTile.isFocusedByDefault = true
                    defaultTile.postDelayed({ defaultTile.isFocusedByDefault = false }, 400L)
                } else {
                    defaultTile.post {
                        if (defaultTile.isAttachedToWindow && defaultTile.rootView.findFocus() == null) {
                            defaultTile.requestFocus()
                        }
                    }
                }
            }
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

    // Refreshes visible tile colors and contrast halos in-place when live backdrop or accent telemetry shifts.
    fun refreshVisibleTileStyles(
        settings: AppSettings,
        favRow: LinearLayout,
        appGrid: LinearLayout,
        hiddenRow: LinearLayout
    ) {
        for (i in 0 until favRow.childCount) {
            AppTileDesign.updateTileAppearance(favRow.getChildAt(i), settings)
        }
        val conveyor = appGrid.findViewWithTag<CinemaConveyorShelf>("spatial_engine")
        if (conveyor != null) {
            for (i in 0 until conveyor.childCount) {
                AppTileDesign.updateTileAppearance(conveyor.getChildAt(i), settings)
            }
        }
        if (hiddenRow.visibility == View.VISIBLE) {
            for (i in 0 until hiddenRow.childCount) {
                AppTileDesign.updateTileAppearance(hiddenRow.getChildAt(i), settings)
            }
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

    private fun badgeBg(ctx: Context, focused: Boolean, settings: AppSettings? = null): PanelSurfaceKit.CrystalGlassDrawable {
        val accent = settings?.accentColor ?: Color.rgb(72, 196, 255)
        return PanelSurfaceKit.glassPillBg(ctx, accent, focused, settings?.tileColor)
    }

    private fun dp(ctx: Context, v: Int): Int = LayoutMetrics.dp(ctx, v)
}
