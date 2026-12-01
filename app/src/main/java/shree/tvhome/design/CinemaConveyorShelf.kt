// Important instructions:
// - Render a fixed 3xC prime-focus grid with configurable dynamic Band 0 Prime Focus cell (Start/Center/End from column count C).
// - Support 4 live-switchable Apps Path modes from Themes.APPS_PATH_MODES: horizon, vertical, diagonal, and zigzag.
package shree.tvhome.design

import android.animation.ValueAnimator
import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.OverScroller
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import java.util.ArrayList
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

class CinemaConveyorShelf(context: Context) : ViewGroup(context) {
    var columns: Int = Themes.GRID_COL_RANGE.first
        private set
    var tileW: Int = 0
        private set
    var tileH: Int = 0
        private set
    var gap: Int = 0
        private set

    private var focusPositionKey: String = Themes.FOCUS_CELL_POSITIONS.first().key
    private var appsPathMode: String = Themes.APPS_PATH_MODES.first().key
    private var virtualPosition: Float = 0f
    private var verticalRowShift: Float = 0f
    private var activeIndex: Int = 0
    private var topBandY: Float = 0f
    private var centerBandY: Float = 0f
    private var bottomBandY: Float = 0f
    private var neighborScale: Float = 0.75f

    private val scroller = OverScroller(context, LayoutMetrics.SILKY_EASE)
    private var glideAnimator: ValueAnimator? = null
    private var verticalRowAnimator: ValueAnimator? = null
    private var velocityTracker: VelocityTracker? = null
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val maxFlingVelocity = ViewConfiguration.get(context).scaledMaximumFlingVelocity
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var isDragging = false
    private var hadShelfFocus = false
    private var globalFocusListener: ViewTreeObserver.OnGlobalFocusChangeListener? = null

    init {
        clipChildren = false
        clipToPadding = false
        isFocusable = false
        isChildrenDrawingOrderEnabled = true
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val listener = ViewTreeObserver.OnGlobalFocusChangeListener { _, _ ->
            val nowHasFocus = findFocus() != null
            if (nowHasFocus != hadShelfFocus) {
                hadShelfFocus = nowHasFocus
                applyConveyorTransforms()
            }
        }
        globalFocusListener = listener
        viewTreeObserver.addOnGlobalFocusChangeListener(listener)
    }

    // Draws the active prime-focus tile last so its focus glow, 3D shadow, and scale always sit cleanly on top.
    override fun getChildDrawingOrder(childCount: Int, drawingPosition: Int): Int {
        val active = activeIndex
        if (active !in 0 until childCount) return drawingPosition
        return when {
            drawingPosition == childCount - 1 -> active
            drawingPosition >= active -> drawingPosition + 1
            else -> drawingPosition
        }
    }

    // Ensures entering the shelf from outside (Header, Favorites, or Panel close) always lands on the active prime-focus item.
    override fun addFocusables(views: ArrayList<View>, direction: Int, focusableMode: Int) {
        if (findFocus() == null) {
            val active = getActiveItemView()
            if (active != null && active.isFocusable) {
                if (active.visibility != View.VISIBLE) active.visibility = View.VISIBLE
                views.add(active)
                return
            }
        }
        super.addFocusables(views, direction, focusableMode)
    }

    // Keeps activeIndex synced smoothly if mouse/touch/accessibility focuses another visible tile directly.
    override fun requestChildFocus(child: View, focused: View?) {
        super.requestChildFocus(child, focused)
        val idx = indexOfChild(child)
        if (idx >= 0 && idx != activeIndex) {
            moveToIndex(idx, animate = true, transferFocus = false)
        } else {
            applyConveyorTransforms()
        }
    }

    // Resolves Band 0 Prime Focus column index dynamically from current column count C (zero hardcoded cell slots).
    private fun resolveFocusCol(): Int {
        val c = columns.coerceAtLeast(1)
        return Themes.getFocusPositionSpec(focusPositionKey).resolveCol(c).coerceIn(0, c - 1)
    }

    // Switches Focus Cell anchor and Apps Path mode live from Themes specs without recreating any child views.
    fun setShelfBehavior(focusPosKey: String, pathModeKey: String) {
        val nextFocus = Themes.getFocusPositionSpec(focusPosKey).key
        val nextPath = Themes.getAppsPathSpec(pathModeKey).key
        if (focusPositionKey == nextFocus && appsPathMode == nextPath) return
        focusPositionKey = nextFocus
        appsPathMode = nextPath
        verticalRowShift = 0f
        verticalRowAnimator?.cancel()
        applyConveyorTransforms()
        invalidate()
    }

    // Updates grid column count and base tile metrics cleanly in-place without resetting active position.
    fun updateConveyorMetrics(newCols: Int, newTileW: Int, newTileH: Int, newGap: Int) {
        columns = newCols.coerceAtLeast(1)
        tileW = newTileW.coerceAtLeast(1)
        tileH = newTileH.coerceAtLeast(1)
        gap = newGap.coerceAtLeast(0)
        if (childCount > 0) {
            activeIndex = activeIndex.coerceIn(0, childCount - 1)
            virtualPosition = activeIndex.toFloat()
        } else {
            activeIndex = 0
            virtualPosition = 0f
        }
        verticalRowShift = 0f
        requestLayout()
        post { applyConveyorTransforms() }
    }

    fun getActiveIndex(): Int = activeIndex

    // Returns the currently active prime-focus item view so initial or restored focus attaches cleanly.
    fun getActiveItemView(): View? = if (activeIndex in 0 until childCount) getChildAt(activeIndex) else null

    // Glides the conveyor smoothly to targetIndex using vertical band shifts for Up/Down in row flows or path-aligned glide.
    fun moveToIndex(index: Int, animate: Boolean = true, transferFocus: Boolean = true) {
        if (childCount == 0) return
        val clamped = index.coerceIn(0, childCount - 1)
        val prevIndex = activeIndex
        activeIndex = clamped
        scroller.abortAnimation()
        glideAnimator?.cancel()
        verticalRowAnimator?.cancel()

        val deltaCount = clamped - prevIndex
        val usesRowShift = appsPathMode == "horizon" || appsPathMode == "diagonal"
        val isPureRowShift = animate && usesRowShift && columns > 1 && abs(deltaCount) >= columns && (abs(deltaCount) % columns == 0)

        // Make destination view VISIBLE *before* calling requestFocus() so Android never fails focus transfer and jumps to index 0.
        val targetView = getChildAt(clamped)
        if (targetView != null && targetView.visibility != View.VISIBLE) {
            targetView.visibility = View.VISIBLE
            targetView.alpha = 0f
        }
        if (transferFocus && targetView != null && !targetView.hasFocus()) {
            targetView.requestFocus()
        }

        if (isPureRowShift) {
            val rowDelta = (deltaCount / columns).toFloat()
            virtualPosition = clamped.toFloat()
            verticalRowShift = rowDelta
            applyConveyorTransforms()
            verticalRowAnimator = ValueAnimator.ofFloat(rowDelta, 0f).apply {
                duration = 250L
                interpolator = LayoutMetrics.SILKY_EASE
                addUpdateListener { anim ->
                    verticalRowShift = anim.animatedValue as Float
                    applyConveyorTransforms()
                }
                start()
            }
        } else if (animate && abs(virtualPosition - clamped.toFloat()) > 0.005f) {
            verticalRowShift = 0f
            val startPos = virtualPosition
            val targetPos = clamped.toFloat()
            glideAnimator = ValueAnimator.ofFloat(startPos, targetPos).apply {
                duration = if (appsPathMode == "diagonal" || appsPathMode == "zigzag") 255L else 235L
                interpolator = LayoutMetrics.SILKY_EASE
                addUpdateListener { anim ->
                    virtualPosition = anim.animatedValue as Float
                    applyConveyorTransforms()
                }
                start()
            }
        } else {
            verticalRowShift = 0f
            virtualPosition = clamped.toFloat()
            applyConveyorTransforms()
        }
        invalidate()
    }

    // Measures children at full center-focus dimensions; neighbor bands scale down smoothly via GPU transforms.
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val cwSpec = MeasureSpec.makeMeasureSpec(tileW, MeasureSpec.EXACTLY)
        val chSpec = MeasureSpec.makeMeasureSpec(tileH, MeasureSpec.EXACTLY)
        for (i in 0 until childCount) {
            getChildAt(i).measure(cwSpec, chSpec)
        }
        setMeasuredDimension(w, h)
    }

    // Computes proportional Y anchors strictly inside stage bounds for 15% / 20% / 15% rows so top & bottom rows never slice.
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val stageH = (b - t).toFloat()
        if (stageH <= 0f || tileH <= 0) return

        val edgeClearance = LayoutMetrics.dynamicSpace(context, ratio = 0.010f, minDp = 6, maxDp = 12, horizontal = false).toFloat()
        val verticalGap = LayoutMetrics.dynamicSpace(context, ratio = 0.012f, minDp = 6, maxDp = 14, horizontal = false).toFloat()
        centerBandY = (stageH - tileH) / 2f

        val targetSideScale = 0.75f // 15% / 20% band proportion
        val maxSideH = ((stageH - tileH) / 2f - verticalGap - edgeClearance).coerceAtLeast(tileH * 0.36f)
        val maxSideScale = Themes.CONVEYOR_NEIGHBOR_SCALE_RANGE.endInclusive.coerceAtLeast(0.36f)
        neighborScale = minOf(targetSideScale, maxSideH / tileH.toFloat()).coerceIn(0.36f, maxSideScale)

        val scaledNeighborH = tileH * neighborScale
        val visualOffset = (tileH - scaledNeighborH) / 2f
        topBandY = (centerBandY - verticalGap - scaledNeighborH) - visualOffset
        bottomBandY = (centerBandY + tileH + verticalGap) - visualOffset

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            child.layout(0, 0, tileW, tileH)
            child.pivotX = tileW / 2f
            child.pivotY = tileH / 2f
        }
        applyConveyorTransforms()
    }

    // Intercepts vertical or horizontal touch drags on mobile/touch displays while letting clean taps launch apps.
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (childCount <= 1) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                scroller.abortAnimation()
                glideAnimator?.cancel()
                verticalRowAnimator?.cancel()
                verticalRowShift = 0f
                lastTouchX = ev.x
                lastTouchY = ev.y
                isDragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = abs(ev.x - lastTouchX)
                val dy = abs(ev.y - lastTouchY)
                if (dx > touchSlop || dy > touchSlop) {
                    isDragging = true
                    return true
                }
            }
        }
        return false
    }

    // Handles touch drag and kinetic fling scrolling for mobile phones and touch-enabled TVs.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (childCount <= 1) return false
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain()
        velocityTracker?.addMovement(event)
        val pitchX = (tileW + gap).coerceAtLeast(1).toFloat()
        val pitchY = (tileH * 0.85f).coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                scroller.abortAnimation()
                glideAnimator?.cancel()
                verticalRowAnimator?.cancel()
                verticalRowShift = 0f
                lastTouchX = event.x
                lastTouchY = event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastTouchX
                val dy = event.y - lastTouchY
                lastTouchX = event.x
                lastTouchY = event.y
                val deltaItems = if (appsPathMode == "vertical") {
                    (-dy / pitchY) + ((-dx / pitchX) * 3f)
                } else {
                    (-dx / pitchX) + ((-dy / pitchY) * columns)
                }
                virtualPosition = (virtualPosition + deltaItems).coerceIn(0f, (childCount - 1).toFloat())
                activeIndex = virtualPosition.roundToInt().coerceIn(0, childCount - 1)
                applyConveyorTransforms()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                velocityTracker?.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
                val vx = velocityTracker?.xVelocity ?: 0f
                val vy = velocityTracker?.yVelocity ?: 0f
                velocityTracker?.recycle()
                velocityTracker = null
                if (abs(vx) > minFlingVelocity || abs(vy) > minFlingVelocity) {
                    val startPx = (virtualPosition * 100f).roundToInt()
                    val velItemsPerSec = if (appsPathMode == "vertical") {
                        (-vy / pitchY) + ((-vx / pitchX) * 3f)
                    } else {
                        (-vx / pitchX) + ((-vy / pitchY) * columns)
                    }
                    val maxPx = (childCount - 1) * 100
                    scroller.fling(startPx, 0, (velItemsPerSec * 100f).roundToInt(), 0, 0, maxPx, 0, 0)
                    postInvalidateOnAnimation()
                } else {
                    if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
                    moveToIndex(virtualPosition.roundToInt(), animate = true, transferFocus = false)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    // Advances touch fling inertia and snaps cleanly onto the nearest conveyor slot when settled.
    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            virtualPosition = (scroller.currX / 100f).coerceIn(0f, (childCount - 1).toFloat())
            activeIndex = virtualPosition.roundToInt().coerceIn(0, childCount - 1)
            applyConveyorTransforms()
            postInvalidateOnAnimation()
        } else if (!isDragging && abs(virtualPosition - virtualPosition.roundToInt()) > 0.005f && glideAnimator?.isRunning != true) {
            moveToIndex(virtualPosition.roundToInt(), animate = true, transferFocus = false)
        }
    }

    // Routes D-Pad directional keys according to the active Apps Path mode with strict boundary stops.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && childCount > 0) {
            val focusCol = resolveFocusCol()
            val (stepRight, stepLeft, stepDown, stepUp) = when (appsPathMode) {
                "vertical" -> intArrayOf(3, -3, 1, -1)
                "zigzag" -> intArrayOf(
                    1,
                    -1,
                    (2 * columns) - 1 - (2 * focusCol),
                    -1 - (2 * focusCol)
                )
                else -> intArrayOf(1, -1, columns, -columns)
            }

            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    val target = activeIndex + stepRight
                    if (target in 0 until childCount) {
                        moveToIndex(target, animate = true, transferFocus = true)
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    val target = activeIndex + stepLeft
                    if (target in 0 until childCount) {
                        moveToIndex(target, animate = true, transferFocus = true)
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    val target = activeIndex + stepDown
                    if (target in 0 until childCount) {
                        moveToIndex(target, animate = true, transferFocus = true)
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    val target = activeIndex + stepUp
                    if (target in 0 until childCount) {
                        moveToIndex(target, animate = true, transferFocus = true)
                        return true
                    }
                    // On Row 1 / top boundary, block descendant FocusFinder so UP exits cleanly to Favorites/Sort/Header.
                    val savedDesc = descendantFocusability
                    descendantFocusability = FOCUS_BLOCK_DESCENDANTS
                    val focusedNow = findFocus() ?: this
                    val rootVg = rootView as? ViewGroup
                    val upTarget = rootVg?.let { android.view.FocusFinder.getInstance().findNextFocus(it, focusedNow, View.FOCUS_UP) }
                    descendantFocusability = savedDesc
                    if (upTarget != null) {
                        upTarget.requestFocus(View.FOCUS_UP)
                    }
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // Applies smooth conveyor transforms across Top (-1), Center Prime Focus (0), and Bottom (+1) bands.
    private fun applyConveyorTransforms() {
        if (childCount == 0 || columns <= 0 || width <= 0) return
        val totalGridW = (columns * tileW) + ((columns - 1) * gap)
        val startX = maxOf(0f, (width - totalGridW) / 2f)
        val pitchX = (tileW + gap).toFloat()

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val delta = i - virtualPosition
            val basePose = computeSlotPose(delta, startX, pitchX)
            val shiftedPose = if (abs(verticalRowShift) > 0.001f) {
                val shiftedBandF = basePose.band + verticalRowShift
                interpolateBandVertical(basePose.x, basePose.colSlot, shiftedBandF)
            } else {
                basePose
            }

            val isActiveTarget = (i == activeIndex)
            val isVisibleBand = shiftedPose.alpha > 0.02f || isActiveTarget || child.hasFocus()
            if (isVisibleBand) {
                if (child.visibility != View.VISIBLE) child.visibility = View.VISIBLE
                child.x = shiftedPose.x
                child.y = shiftedPose.y
                child.alpha = shiftedPose.alpha

                val focusBoostTarget = if (appsPathMode == "diagonal") 0.02f else 0.07f
                val settleProgress = (1f - (abs(delta) * 2.2f + abs(verticalRowShift) * 2.2f)).coerceIn(0f, 1f)
                val focusFactor = if (isActiveTarget && child.hasFocus()) 1f + (focusBoostTarget * settleProgress) else 1f
                child.scaleX = shiftedPose.scale * focusFactor
                child.scaleY = shiftedPose.scale * focusFactor
            } else if (child.visibility != View.INVISIBLE) {
                child.visibility = View.INVISIBLE
            }
        }
    }

    private data class SlotPose(
        val band: Int,
        val colSlot: Int,
        val x: Float,
        val y: Float,
        val scale: Float,
        val alpha: Float
    )

    // Smoothly interpolates vertical band properties (y, scale, alpha) while keeping X locked to its exact column slot.
    private fun interpolateBandVertical(colX: Float, colSlot: Int, bandFloat: Float): SlotPose {
        val lowBand = floor(bandFloat.toDouble()).toInt()
        val frac = bandFloat - lowBand
        val yA = bandToColY(lowBand, colSlot)
        val yB = bandToColY(lowBand + 1, colSlot)
        val sA = bandToColScale(lowBand, colSlot)
        val sB = bandToColScale(lowBand + 1, colSlot)
        val aA = bandToAlpha(lowBand, colSlot)
        val aB = bandToAlpha(lowBand + 1, colSlot)
        return SlotPose(
            band = bandFloat.roundToInt(),
            colSlot = colSlot,
            x = colX,
            y = yA + (yB - yA) * frac,
            scale = sA + (sB - sA) * frac,
            alpha = aA + (aB - aA) * frac
        )
    }

    private fun bandToY(band: Int): Float = when {
        band == 0 -> centerBandY
        band == -1 -> topBandY
        band == 1 -> bottomBandY
        band < -1 -> topBandY - ((abs(band) - 1) * tileH * 0.48f)
        else -> bottomBandY + ((band - 1) * tileH * 0.48f)
    }

    private fun bandToScale(band: Int): Float = when (band) {
        0 -> 1f
        -1, 1 -> neighborScale
        else -> neighborScale * 0.85f
    }

    private fun bandToColScale(band: Int, colSlot: Int): Float {
        if (appsPathMode != "diagonal") return bandToScale(band)
        val maxCol = (columns - 1).coerceAtLeast(1)
        val focusCol = resolveFocusCol()
        val c = colSlot.coerceIn(0, maxCol)
        val colDist = abs(c - focusCol)
        val normDist = (colDist.toFloat() / maxCol.toFloat()).coerceIn(0f, 1f)
        val sideCap = Themes.CONVEYOR_NEIGHBOR_SCALE_RANGE.endInclusive
        return when (band) {
            0 -> if (colDist == 0) 1.06f else (0.94f - (colDist - 1) * 0.055f).coerceAtLeast(0.76f)
            -1 -> minOf(sideCap, neighborScale * (1.02f - 0.16f * normDist))
            1 -> minOf(sideCap, neighborScale * (0.98f - 0.16f * normDist))
            else -> neighborScale * 0.78f
        }
    }

    private fun bandToColY(band: Int, colSlot: Int): Float {
        val baseY = bandToY(band)
        if (appsPathMode != "diagonal") return baseY
        val maxCol = (columns - 1).coerceAtLeast(1)
        val focusCol = resolveFocusCol()
        val c = colSlot.coerceIn(0, maxCol)
        val normDist = (abs(c - focusCol).toFloat() / maxCol.toFloat()).coerceIn(0f, 1f)
        val nudgeMax = tileH * 0.045f
        return when (band) {
            0 -> baseY + (normDist * nudgeMax)
            -1 -> baseY - (normDist * nudgeMax)
            1 -> baseY + (normDist * nudgeMax)
            else -> baseY
        }
    }

    private fun bandToAlpha(band: Int, colSlot: Int): Float {
        if (colSlot !in 0 until columns) return 0f
        return when (band) {
            0 -> 1f
            -1, 1 -> Themes.CONVEYOR_NEIGHBOR_ALPHA
            else -> 0f
        }
    }

    // Computes interpolated (x, y, scale, alpha) tuned to the selected Apps Path (horizon, vertical, diagonal, zigzag).
    private fun computeSlotPose(delta: Float, startX: Float, pitchX: Float): SlotPose {
        val floorDelta = floor(delta.toDouble()).toInt()
        val frac = delta - floorDelta
        val a = discreteSlotPose(floorDelta, startX, pitchX)
        val b = discreteSlotPose(floorDelta + 1, startX, pitchX)

        if (frac <= 0.001f || frac >= 0.999f) {
            return if (frac >= 0.999f) b else a
        }

        if (appsPathMode == "diagonal" || appsPathMode == "zigzag") {
            val lift = if (a.band != b.band) sin(frac * Math.PI).toFloat() * 0.03f else 0f
            return SlotPose(
                band = if (frac < 0.5f) a.band else b.band,
                colSlot = if (frac < 0.5f) a.colSlot else b.colSlot,
                x = a.x + (b.x - a.x) * frac,
                y = a.y + (b.y - a.y) * frac,
                scale = a.scale + (b.scale - a.scale) * frac + lift,
                alpha = a.alpha + (b.alpha - a.alpha) * frac
            )
        }

        if (appsPathMode == "vertical") {
            if (a.colSlot == b.colSlot) {
                return SlotPose(
                    band = if (frac < 0.5f) a.band else b.band,
                    colSlot = a.colSlot,
                    x = a.x + (b.x - a.x) * frac,
                    y = a.y + (b.y - a.y) * frac,
                    scale = a.scale + (b.scale - a.scale) * frac,
                    alpha = a.alpha + (b.alpha - a.alpha) * frac
                )
            }
            // Column wrap in Vertical mode: fade out smoothly at bottom/top edge and fade in on adjacent column.
            val verticalDrift = tileH * 0.36f
            return if (frac < 0.48f) {
                val t = frac / 0.48f
                SlotPose(
                    band = a.band,
                    colSlot = a.colSlot,
                    x = a.x,
                    y = a.y + (verticalDrift * t),
                    scale = a.scale * (1f - 0.06f * t),
                    alpha = a.alpha * (1f - t)
                )
            } else {
                val t = ((frac - 0.52f) / 0.48f).coerceIn(0f, 1f)
                SlotPose(
                    band = b.band,
                    colSlot = b.colSlot,
                    x = b.x,
                    y = b.y - (verticalDrift * (1f - t)),
                    scale = b.scale * (0.94f + 0.06f * t),
                    alpha = b.alpha * t
                )
            }
        }

        if (a.band == b.band) {
            return SlotPose(
                band = a.band,
                colSlot = if (frac < 0.5f) a.colSlot else b.colSlot,
                x = a.x + (b.x - a.x) * frac,
                y = a.y + (b.y - a.y) * frac,
                scale = a.scale + (b.scale - a.scale) * frac,
                alpha = a.alpha + (b.alpha - a.alpha) * frac
            )
        }

        // Horizon mode row boundary wrap: glide off edge cleanly and fade in on adjacent band without diagonal crossing.
        val edgeDrift = pitchX * 0.36f
        return if (frac < 0.48f) {
            val t = frac / 0.48f
            SlotPose(
                band = a.band,
                colSlot = a.colSlot,
                x = a.x + (edgeDrift * t),
                y = a.y,
                scale = a.scale * (1f - 0.06f * t),
                alpha = a.alpha * (1f - t)
            )
        } else {
            val t = ((frac - 0.52f) / 0.48f).coerceIn(0f, 1f)
            SlotPose(
                band = b.band,
                colSlot = b.colSlot,
                x = b.x - (edgeDrift * (1f - t)),
                y = b.y,
                scale = b.scale * (0.94f + 0.06f * t),
                alpha = b.alpha * t
            )
        }
    }

    // Maps an integer delta into fixed 3xC grid coordinates using dynamic focusCol and the active Apps Path mode.
    private fun discreteSlotPose(delta: Int, startX: Float, pitchX: Float): SlotPose {
        val focusCol = resolveFocusCol()
        val band: Int
        val colSlot: Int
        when (appsPathMode) {
            "vertical" -> {
                val colMajor = (focusCol * 3) + 1 + delta
                val bandMod = ((colMajor % 3) + 3) % 3
                band = bandMod - 1
                colSlot = floor(colMajor.toDouble() / 3.0).toInt()
            }
            "zigzag" -> {
                val s = focusCol + delta
                band = floor(s.toDouble() / columns).toInt()
                val inBand = ((s % columns) + columns) % columns
                colSlot = if ((abs(band) % 2) == 0) inBand else (columns - 1) - inBand
            }
            else -> {
                val s = focusCol + delta
                band = floor(s.toDouble() / columns).toInt()
                colSlot = ((s % columns) + columns) % columns
            }
        }
        val x = startX + (colSlot * pitchX)
        return SlotPose(
            band = band,
            colSlot = colSlot,
            x = x,
            y = bandToColY(band, colSlot),
            scale = bandToColScale(band, colSlot),
            alpha = bandToAlpha(band, colSlot)
        )
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        globalFocusListener?.let { viewTreeObserver.removeOnGlobalFocusChangeListener(it) }
        globalFocusListener = null
        scroller.abortAnimation()
        glideAnimator?.cancel()
        verticalRowAnimator?.cancel()
        velocityTracker?.recycle()
        velocityTracker = null
    }
}
