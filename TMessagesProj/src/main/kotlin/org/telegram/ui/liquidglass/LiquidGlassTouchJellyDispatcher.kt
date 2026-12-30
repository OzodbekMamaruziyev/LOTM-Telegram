package org.telegram.ui.liquidglass

import android.app.Activity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.CompoundButton
import androidx.recyclerview.widget.RecyclerView
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.hypot

/**
 * Strictly read-only universal touch observer that brings unmistakable Jelly squash-and-stretch
 * physics to every interactive control across LOTM Telegram — buttons, ActionBar icons,
 * switches, checkboxes, tabs, chips, settings rows, dialog rows, gallery/sticker/emoji tiles,
 * popup menu items, and compact chat message taps — without ever altering or consuming touch events.
 */
object LiquidGlassTouchJellyDispatcher {

    private class WindowTouchState(
        var activePointerId: Int = MotionEvent.INVALID_POINTER_ID,
        var downRawX: Float = 0f,
        var downRawY: Float = 0f,
        var movedBeyondSlop: Boolean = false,
        var touchSlopPx: Float = 24f,
        var targetRef: WeakReference<View>? = null,
        var isWideRow: Boolean = false,
        var strength: Float = 1f
    )

    private val windowStates = WeakHashMap<View, WindowTouchState>()
    private val tmpLoc = IntArray(2)

    @JvmStatic
    fun isWideRowTarget(viewWidthPx: Int, screenWidthPx: Int): Boolean =
        screenWidthPx > 0 && viewWidthPx >= (screenWidthPx * 0.72f).toInt()

    @JvmStatic
    fun isEligibleTargetSize(
        w: Int,
        h: Int,
        screenW: Int,
        screenH: Int,
        isListItem: Boolean
    ): Boolean {
        if (w < 12 || h < 12 || screenW <= 0 || screenH <= 0) return false
        if (h > (screenH * 0.48f).toInt()) return false
        if (!isListItem && w > (screenW * 0.94f).toInt() && h > (screenH * 0.45f).toInt()) {
            return false
        }
        return true
    }

    @JvmStatic
    fun isSkippedClassName(className: String): Boolean {
        if (className.startsWith("androidx.compose.")) return true
        val simple = className.substringAfterLast('.')
        return simple == "ComposeView" ||
            simple == "WebView" ||
            simple == "SurfaceView" ||
            simple == "TextureView" ||
            simple == "VideoView" ||
            simple == "EditText" ||
            simple == "EditTextBoldCursor" ||
            simple == "EditTextCaption" ||
            simple == "SeekBar" ||
            simple == "SeekBarView" ||
            simple == "VideoPlayerSeekBar" ||
            simple == "ProfileActionsView" ||
            simple == "FloatingBottomNavBar" ||
            simple == "RecyclerView" ||
            simple == "RecyclerListView" ||
            simple == "ScrollView" ||
            simple == "HorizontalScrollView" ||
            simple == "NestedScrollView" ||
            simple == "ViewPager" ||
            simple == "ViewPager2" ||
            simple == "DrawerLayoutContainer" ||
            simple == "ActionBarLayout" ||
            simple == "SizeNotifierFrameLayout" ||
            simple == "SwipeRefreshLayout"
    }

    private fun isInteractiveType(view: View): Boolean {
        if (view is CompoundButton) return true
        if (view.isClickable || view.isLongClickable || view.hasOnClickListeners()) return true
        val simple = view.javaClass.simpleName
        return simple.contains("Switch") ||
            simple.contains("CheckBox") ||
            simple.contains("Radio") ||
            simple == "ActionBarMenuItem" ||
            simple == "ActionBarMenuSubItem" ||
            simple == "StoryCell" ||
            simple == "ReactionHolderView" ||
            simple.contains("Sticker") ||
            simple.contains("Emoji") ||
            simple.contains("PhotoAttach") ||
            simple.contains("TabView") ||
            simple.contains("Chip") ||
            simple.contains("Button")
    }

    @JvmStatic
    fun onActivityTouch(activity: Activity?, ev: MotionEvent?) {
        if (activity == null || ev == null) return
        val window = activity.window ?: return
        onRootViewTouch(window.decorView, ev)
    }

    @JvmStatic
    fun onRootViewTouch(root: View?, ev: MotionEvent?) {
        if (root == null || ev == null) return
        if (!LiquidGlassJellyAnimator.isJellyEnabled()) {
            windowStates[root]?.targetRef?.get()?.let {
                LiquidGlassJellyAnimator.cancelPressJelly(it)
            }
            windowStates.remove(root)
            return
        }

        val state = windowStates.getOrPut(root) {
            val slop = runCatching {
                ViewConfiguration.get(root.context).scaledTouchSlop.toFloat()
            }.getOrDefault(24f)
            WindowTouchState(touchSlopPx = slop.coerceAtLeast(12f))
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                state.targetRef?.get()?.let { LiquidGlassJellyAnimator.cancelPressJelly(it) }
                state.targetRef = null
                state.movedBeyondSlop = false
                state.activePointerId = ev.getPointerId(0)
                state.downRawX = ev.rawX
                state.downRawY = ev.rawY

                val dm = root.resources?.displayMetrics
                val screenW = dm?.widthPixels ?: root.width.coerceAtLeast(1)
                val screenH = dm?.heightPixels ?: root.height.coerceAtLeast(1)

                val target = findJellyTarget(root, ev.rawX, ev.rawY, screenW, screenH, false)
                if (target != null) {
                    val isWide = isWideRowTarget(target.width, screenW)
                    val strength = if (target.javaClass.simpleName == "ChatMessageCell") 0.72f else 1.0f
                    state.targetRef = WeakReference(target)
                    state.isWideRow = isWide
                    state.strength = strength
                    LiquidGlassJellyAnimator.animatePressDown(target, isWide)
                }
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // Multi-touch (e.g. pinch zoom): cancel any pending jelly press cleanly
                state.movedBeyondSlop = true
                state.targetRef?.get()?.let { LiquidGlassJellyAnimator.cancelPressJelly(it) }
                state.targetRef = null
            }

            MotionEvent.ACTION_MOVE -> {
                if (state.movedBeyondSlop || state.targetRef == null) return
                val idx = ev.findPointerIndex(state.activePointerId)
                if (idx < 0) return
                val rawDx = ev.rawX - state.downRawX
                val rawDy = ev.rawY - state.downRawY
                if (hypot(rawDx, rawDy) > state.touchSlopPx) {
                    state.movedBeyondSlop = true
                    state.targetRef?.get()?.let { LiquidGlassJellyAnimator.cancelPressJelly(it) }
                    state.targetRef = null
                }
            }

            MotionEvent.ACTION_UP -> {
                val target = state.targetRef?.get()
                state.targetRef = null
                if (!state.movedBeyondSlop && target != null) {
                    LiquidGlassJellyAnimator.playTapJelly(target, state.isWideRow, state.strength)
                } else if (target != null) {
                    LiquidGlassJellyAnimator.cancelPressJelly(target)
                }
                state.activePointerId = MotionEvent.INVALID_POINTER_ID
            }

            MotionEvent.ACTION_CANCEL -> {
                state.targetRef?.get()?.let { LiquidGlassJellyAnimator.cancelPressJelly(it) }
                state.targetRef = null
                state.activePointerId = MotionEvent.INVALID_POINTER_ID
            }
        }
    }

    private fun isPointInView(view: View, rawX: Float, rawY: Float): Boolean {
        if (view.visibility != View.VISIBLE || view.alpha <= 0.02f) return false
        if (view.width <= 0 || view.height <= 0) return false
        view.getLocationOnScreen(tmpLoc)
        val l = tmpLoc[0].toFloat()
        val t = tmpLoc[1].toFloat()
        return rawX >= l && rawX <= l + view.width && rawY >= t && rawY <= t + view.height
    }

    private fun findJellyTarget(
        view: View,
        rawX: Float,
        rawY: Float,
        screenW: Int,
        screenH: Int,
        isDirectListChild: Boolean
    ): View? {
        if (!isPointInView(view, rawX, rawY)) return null

        val clsName = view.javaClass.name
        val isSkipped = isSkippedClassName(clsName)
        // Hard stop on Compose / WebView / Surface / EditText / SeekBar / self-managed multi-pill views
        if (clsName.startsWith("androidx.compose.") ||
            clsName.endsWith(".ComposeView") ||
            clsName.endsWith(".WebView") ||
            clsName.endsWith(".SurfaceView") ||
            clsName.endsWith(".TextureView") ||
            clsName.endsWith(".VideoView") ||
            clsName.endsWith(".EditText") ||
            clsName.endsWith(".EditTextBoldCursor") ||
            clsName.endsWith(".EditTextCaption") ||
            clsName.endsWith(".SeekBar") ||
            clsName.endsWith(".SeekBarView") ||
            clsName.endsWith(".VideoPlayerSeekBar") ||
            clsName.endsWith(".ProfileActionsView") ||
            clsName.endsWith(".FloatingBottomNavBar")
        ) {
            return null
        }

        val isSelfListContainer = view is RecyclerView || view is AdapterView<*>
        val selfEligible = !isSkipped &&
            isEligibleTargetSize(view.width, view.height, screenW, screenH, isDirectListChild) &&
            (isDirectListChild || isInteractiveType(view))

        if (view is ViewGroup) {
            val childCount = view.childCount
            for (i in childCount - 1 downTo 0) {
                val child = view.getChildAt(i) ?: continue
                val found = findJellyTarget(child, rawX, rawY, screenW, screenH, isSelfListContainer)
                if (found != null) {
                    // Prefer a compact clickable parent container over a non-clickable decorative ImageView/TextView leaf
                    if (selfEligible &&
                        !isDirectListChild &&
                        view.height <= (screenH * 0.25f).toInt() &&
                        !isInteractiveType(found) &&
                        found.javaClass.simpleName.let { it == "ImageView" || it == "TextView" || it == "SimpleTextView" }
                    ) {
                        return view
                    }
                    return found
                }
            }
        }

        return if (selfEligible) view else null
    }
}
