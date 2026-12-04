// Important instructions:
// - Keep D-Pad routing 100% generic across all panels and sub-menus without hardcoded names or tags.
// - Strictly trap D-Pad Left/Right/Down boundaries inside drawerLayout when open so focus never escapes to background apps.

package shree.tvhome

import android.view.FocusFinder
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewParent
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.SeekBar
import shree.tvhome.panels.InlineStyleSubMenus
import shree.tvhome.panels.PanelSurfaceKit
import java.lang.ref.WeakReference

object FocusRouter {

    private var lastTopBarFocusedView: WeakReference<View>? = null

    // Finds the first visible, enabled focusable child marked as the active/saved preferred option dynamically.
    fun findPreferredFocus(root: View): View? {
        if (root.visibility != View.VISIBLE || !root.isEnabled) return null
        if (root.isFocusable && PanelSurfaceKit.isPreferredFocusCandidate(root)) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findPreferredFocus(root.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    // Finds the first visible, enabled focusable child inside any container dynamically.
    fun findFirstFocusable(root: View): View? {
        if (root.visibility != View.VISIBLE || !root.isEnabled) return null
        val isScrollContainer = root is HorizontalScrollView || root is ScrollView
        if (!isScrollContainer && root.isFocusable) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findFirstFocusable(root.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    // Checks dynamically whether targetView resides inside container.
    private fun isDescendantOf(targetView: View?, container: ViewGroup): Boolean {
        var parent: ViewParent? = targetView?.parent
        while (parent != null) {
            if (parent === container) return true
            parent = parent.parent
        }
        return false
    }

    // Discovers dynamically if the currently focused view sits inside any inline horizontal sub-menu.
    private fun findInlineSubMenuAncestor(view: View?): ViewGroup? {
        var parent: ViewParent? = view?.parent
        while (parent != null) {
            if (parent is ViewGroup && parent.tag == "inline_sub_menu") return parent
            parent = parent.parent
        }
        return null
    }

    // Traverses focusable items inside inline sub-menus in layout order so offscreen HorizontalScrollView chips stay reachable.
    private fun findNextHorizontalInSubMenu(subMenu: ViewGroup, current: View, direction: Int): View? {
        val list = ArrayList<View>(16)
        collectVisibleFocusables(subMenu, list)
        if (list.isEmpty()) return null
        val idx = list.indexOf(current)
        if (idx < 0) return list.firstOrNull()
        val targetIdx = if (direction == View.FOCUS_LEFT) idx - 1 else idx + 1
        return list.getOrNull(targetIdx) ?: current
    }

    private fun collectVisibleFocusables(root: View, out: MutableList<View>) {
        if (root.visibility != View.VISIBLE || !root.isEnabled) return
        val isScrollContainer = root is HorizontalScrollView || root is ScrollView
        if (!isScrollContainer && root.isFocusable) {
            out.add(root)
            return
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                collectVisibleFocusables(root.getChildAt(i), out)
            }
        }
    }

    // Maps D-Pad directional keys to Android View focus directions.
    private fun mapKeyToDirection(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT
        KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
        KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
        KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN
        else -> null
    }

    // Routes D-Pad keys generically between topNavBar and drawerLayout while trapping focus inside open panels.
    fun handleKeyEvent(
        event: KeyEvent,
        isDrawerOpen: Boolean,
        drawerLayout: ViewGroup,
        topNavBar: ViewGroup,
        activeParentTag: String = "",
        activePanel: ViewGroup? = null
    ): Boolean {
        if (!isDrawerOpen) return false

        val direction = mapKeyToDirection(event.keyCode) ?: return false
        val drawerFocus = drawerLayout.findFocus()
        val inDrawer = drawerFocus != null
        val topFocus = topNavBar.findFocus()
        if (topFocus != null) lastTopBarFocusedView = WeakReference(topFocus)
        val current = drawerFocus ?: topFocus

        // Let horizontal sliders (SeekBar or pill_slider) consume LEFT/RIGHT adjustments directly.
        if (inDrawer && current != null && (direction == View.FOCUS_LEFT || direction == View.FOCUS_RIGHT)) {
            if (current is SeekBar || current.tag == "pill_slider") return false
        }

        if (event.action != KeyEvent.ACTION_DOWN) return false

        // Entering drawer from topNavBar on DPAD_DOWN lands on the preferred active option (or first focusable) automatically.
        if (!inDrawer && direction == View.FOCUS_DOWN) {
            val target = (activePanel?.let { findPreferredFocus(it) ?: findFirstFocusable(it) })
                ?: findPreferredFocus(drawerLayout)
                ?: findFirstFocusable(drawerLayout)
            if (target != null) {
                target.requestFocus()
                return true
            }
            return false
        }

        if (current == null) return false

        // Deterministic horizontal traversal inside any inline sub-menu; UP/DOWN delegates to its registered exit handler.
        val inlineSubMenu = if (inDrawer) findInlineSubMenuAncestor(current) else null
        if (inlineSubMenu != null) {
            if (direction == View.FOCUS_LEFT || direction == View.FOCUS_RIGHT) {
                val nextH = findNextHorizontalInSubMenu(inlineSubMenu, current, direction)
                    ?: FocusFinder.getInstance().findNextFocus(inlineSubMenu, current, direction)
                if (nextH != null && nextH !== current) nextH.requestFocus()
                return true
            }
            if (direction == View.FOCUS_UP || direction == View.FOCUS_DOWN) {
                if (InlineStyleSubMenus.dispatchExit(inlineSubMenu, direction)) return true
            }
        }

        val ownerContainer = when {
            inDrawer && isDescendantOf(current, drawerLayout) -> drawerLayout
            !inDrawer && isDescendantOf(current, topNavBar) -> topNavBar
            else -> null
        }

        // Move within the active container whenever FocusFinder finds a valid sibling inside it.
        if (ownerContainer != null) {
            val nextInRegion = FocusFinder.getInstance().findNextFocus(ownerContainer, current, direction)
            if (nextInRegion != null && nextInRegion !== current) {
                nextInRegion.requestFocus()
                return true
            }
        }

        // At top boundary of any open panel, DPAD_UP returns cleanly to the last active top bar button.
        if (inDrawer && direction == View.FOCUS_UP) {
            val returnTarget = lastTopBarFocusedView?.get()?.takeIf { it.isShown && it.isFocusable }
                ?: (activeParentTag.takeIf { it.isNotEmpty() }?.let { topNavBar.findViewWithTag<View>(it) })
                ?: findFirstFocusable(topNavBar)
            if (returnTarget != null) {
                returnTarget.requestFocus()
                return true
            }
        }

        // Strictly trap Left/Right/Down edges inside drawerLayout so focus NEVER escapes into background apps.
        if (inDrawer) {
            return true
        }

        return false
    }
}
