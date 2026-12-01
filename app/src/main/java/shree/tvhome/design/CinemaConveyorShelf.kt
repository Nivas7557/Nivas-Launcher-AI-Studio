// Important instructions:
// - Render a 3-band perspective conveyor shelf with a rock-solid Center-Left focus anchor (Band 0 Col 0) and zero cross-row diagonal overlap.
// - Animate D-Pad Up/Down along vertical aligned columns and Left/Right with clean edge-fade wraps; preserve focus scale, 3D shadow, and z-order without recreating views.
package shree.tvhome.design

import android.animation.ValueAnimator
import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.OverScroller
import shree.tvhome.core.LayoutMetrics
import shree.tvhome.core.Themes
import java.util.ArrayList
import kotlin.math.abs
import kotlin.math.roundToInt

class CinemaConveyorShelf(context: Context) : ViewGroup(context) {
    var columns: Int = Themes.GRID_COL_RANGE.first
        private set
    var tileW: Int = 0
        private set
    var tileH: Int = 0
        private set
    var gap: Int = 0
        private set

    private var virtualPosition: Float = 0f
    private var verticalRowShift: Float = 0f
    private var activeIndex: Int = 0
    private var topBandY: Float = 0f
    private var centerBandY: Float = 0f
    private var bottomBandY: Float = 0f
    private var neighborScale: Float = Themes.CONVEYOR_NEIGHBOR_SCALE_RANGE.start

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

    init {
        clipChildren = false
        clipToPadding = false
        isFocusable = false
        isChildrenDrawingOrderEnabled = true
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
    }

    // Draws the active center-focus tile last so its focus glow, 3D shadow, and 1.07x scale always sit cleanly on top.
    override fun getChildDrawingOrder(childCount: Int, drawingPosition: Int): Int {
        val active = activeIndex
        if (active !in 0 until childCount) return drawingPosition
        return when {
            drawingPosition == childCount - 1 -> active
            drawingPosition >= active -> drawingPosition + 1
            else -> drawingPosition
        }
    }

    // Ensures entering the shelf from outside (Header, Favorites, or Panel close) always lands on the active Center-Left tile.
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
        }
    }

    // Updates grid column count and base tile metrics cleanly in-place without resetting active position.
    fun updateConveyorMetrics(newCols: Int, newTileW: Int, newTileH: Int, newGap: Int, animate: Boolean) {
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

    // Returns the currently active center-left item view so initial or restored focus attaches cleanly.
    fun getActiveItemView(): View? = if (activeIndex in 0 until childCount) getChildAt(activeIndex) else null

    // Glides the conveyor smoothly to targetIndex using pure vertical row slides for Up/Down and horizontal flow for Left/Right.
    fun moveToIndex(index: Int, animate: Boolean = true, transferFocus: Boolean = true) {
        if (childCount == 0) return
        val clamped = index.coerceIn(0, childCount - 1)
        val prevIndex = activeIndex
        activeIndex = clamped
        scroller.abortAnimation()
        glideAnimator?.cancel()
        verticalRowAnimator?.cancel()

        val deltaCount = clamped - prevIndex
        val isPureRowShift = animate && columns > 1 && abs(deltaCount) >= columns && (abs(deltaCount) % columns == 0)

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
                duration = 235L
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

    // Computes proportional Y anchors strictly inside stage bounds so top & bottom rows never half-slice.
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val stageH = (b - t).toFloat()
        if (stageH <= 0f || tileH <= 0) return

        val edgeClearance = LayoutMetrics.dynamicSpace(context, ratio = 0.010f, minDp = 6, maxDp = 12, horizontal = false).toFloat()
        val verticalGap = LayoutMetrics.dynamicSpace(context, ratio = 0.012f, minDp = 6, maxDp = 14, horizontal = false).toFloat()
        centerBandY = (stageH - tileH) / 2f

        val maxSideH = ((stageH - tileH) / 2f - verticalGap - edgeClearance).coerceAtLeast(tileH * 0.36f)
        val maxSideScale = Themes.CONVEYOR_NEIGHBOR_SCALE_RANGE.endInclusive.coerceAtLeast(0.36f)
        neighborScale = (maxSideH / tileH.toFloat()).coerceIn(0.36f, maxSideScale)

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
                val deltaItems = (-dx / pitchX) + ((-dy / pitchY) * columns)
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
                    val velItemsPerSec = (-vx / pitchX) + ((-vy / pitchY) * columns)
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

    // Routes D-Pad directional keys so Right/Left shifts by 1 slot and Down/Up shifts by 1 aligned row.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && childCount > 0) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (activeIndex + 1 < childCount) {
                        moveToIndex(activeIndex + 1, animate = true, transferFocus = true)
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (activeIndex - 1 >= 0) {
                        moveToIndex(activeIndex - 1, animate = true, transferFocus = true)
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (activeIndex + columns < childCount) {
                        moveToIndex(activeIndex + columns, animate = true, transferFocus = true)
                    } else if (activeIndex < childCount - 1) {
                        moveToIndex(childCount - 1, animate = true, transferFocus = true)
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    if (activeIndex - columns >= 0) {
                        moveToIndex(activeIndex - columns, animate = true, transferFocus = true)
                        return true
                    }
                    // On Row 1, block descendant FocusFinder so it exits upward to Favorites/Header instead of jumping to Band -1 index 0.
                    val savedDesc = descendantFocusability
                    descendantFocusability = FOCUS_BLOCK_DESCENDANTS
                    val focusedNow = findFocus() ?: this
                    val rootVg = rootView as? ViewGroup
                    val upTarget = rootVg?.let { android.view.FocusFinder.getInstance().findNextFocus(it, focusedNow, View.FOCUS_UP) }
                    descendantFocusability = savedDesc
                    if (upTarget != null) {
                        upTarget.requestFocus(View.FOCUS_UP)
                        return true
                    }
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // Applies smooth conveyor transforms across Top, Center Focus, and Bottom bands without stomping focused tile scale/shadow.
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
                interpolateBandVertical(basePose.x, shiftedBandF)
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

                val settledOnCenter = isActiveTarget && abs(delta) < 0.05f && abs(verticalRowShift) < 0.05f && child.hasFocus()
                if (!settledOnCenter) {
                    val focusFactor = if (isActiveTarget && child.hasFocus()) 1.05f else 1f
                    child.scaleX = shiftedPose.scale * focusFactor
                    child.scaleY = shiftedPose.scale * focusFactor
                }
            } else if (child.visibility != View.INVISIBLE) {
                child.visibility = View.INVISIBLE
            }
        }
    }

    private data class SlotPose(val band: Int, val x: Float, val y: Float, val scale: Float, val alpha: Float)

    // Smoothly interpolates vertical band properties (y, scale, alpha) while keeping X locked to its exact column slot.
    private fun interpolateBandVertical(colX: Float, bandFloat: Float): SlotPose {
        val lowBand = kotlin.math.floor(bandFloat.toDouble()).toInt()
        val frac = bandFloat - lowBand
        val yA = bandToY(lowBand)
        val yB = bandToY(lowBand + 1)
        val sA = bandToScale(lowBand)
        val sB = bandToScale(lowBand + 1)
        val aA = bandToAlpha(lowBand)
        val aB = bandToAlpha(lowBand + 1)
        return SlotPose(
            band = bandFloat.roundToInt(),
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

    private fun bandToAlpha(band: Int): Float = when (band) {
        0 -> 1f
        -1, 1 -> Themes.CONVEYOR_NEIGHBOR_ALPHA
        else -> 0f
    }

    // Computes interpolated (x, y, scale, alpha) using clean edge-fade wraps across row boundaries instead of diagonal collisions.
    private fun computeSlotPose(delta: Float, startX: Float, pitchX: Float): SlotPose {
        val floorDelta = kotlin.math.floor(delta.toDouble()).toInt()
        val frac = delta - floorDelta
        val a = discreteSlotPose(floorDelta, startX, pitchX)
        val b = discreteSlotPose(floorDelta + 1, startX, pitchX)

        if (a.band == b.band || frac <= 0.001f || frac >= 0.999f) {
            return SlotPose(
                band = if (frac < 0.5f) a.band else b.band,
                x = a.x + (b.x - a.x) * frac,
                y = a.y + (b.y - a.y) * frac,
                scale = a.scale + (b.scale - a.scale) * frac,
                alpha = a.alpha + (b.alpha - a.alpha) * frac
            )
        }

        // Row boundary wrap: glide cleanly off the row edge and fade in cleanly on the adjacent band without diagonal crossing.
        val edgeDrift = pitchX * 0.36f
        return if (frac < 0.48f) {
            val t = frac / 0.48f
            SlotPose(
                band = a.band,
                x = a.x + (edgeDrift * t),
                y = a.y,
                scale = a.scale * (1f - 0.06f * t),
                alpha = a.alpha * (1f - t)
            )
        } else {
            val t = ((frac - 0.52f) / 0.48f).coerceIn(0f, 1f)
            SlotPose(
                band = b.band,
                x = b.x - (edgeDrift * (1f - t)),
                y = b.y,
                scale = b.scale * (0.94f + 0.06f * t),
                alpha = b.alpha * t
            )
        }
    }

    // Maps an integer delta into Top (-columns..-1), Center (0..columns-1), or Bottom (columns..2*columns-1) slots.
    private fun discreteSlotPose(delta: Int, startX: Float, pitchX: Float): SlotPose {
        val band: Int
        val colSlot: Int
        when {
            delta in 0 until columns -> {
                band = 0
                colSlot = delta
            }
            delta in -columns until 0 -> {
                band = -1
                colSlot = columns + delta
            }
            delta in columns until (columns * 2) -> {
                band = 1
                colSlot = delta - columns
            }
            else -> {
                band = kotlin.math.floor(delta.toDouble() / columns).toInt()
                colSlot = ((delta % columns) + columns) % columns
            }
        }
        val x = startX + (colSlot * pitchX)
        return SlotPose(
            band = band,
            x = x,
            y = bandToY(band),
            scale = bandToScale(band),
            alpha = bandToAlpha(band)
        )
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        scroller.abortAnimation()
        glideAnimator?.cancel()
        verticalRowAnimator?.cancel()
        velocityTracker?.recycle()
        velocityTracker = null
    }
}
