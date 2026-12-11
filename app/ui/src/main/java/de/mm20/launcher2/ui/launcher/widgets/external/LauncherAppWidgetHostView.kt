package de.mm20.launcher2.ui.launcher.widgets.external

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.SparseIntArray
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.AdapterViewAnimator
import android.widget.HorizontalScrollView
import android.widget.RemoteViews
import android.widget.ScrollView
import androidx.core.view.ViewCompat
import androidx.core.view.iterator
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Custom [AppWidgetHost] that creates [LauncherAppWidgetHostView] instances
 * with proper touch/scroll handling and memoized size/color updates so
 * interactive widgets (RemoteViews, Glance, collections, checkboxes, buttons)
 * work reliably inside Jetpack Compose without re-inflation loops.
 */
class LauncherAppWidgetHost(
    context: Context,
    hostId: Int,
) : AppWidgetHost(context, hostId) {

    override fun onCreateView(
        context: Context,
        appWidgetId: Int,
        appWidget: AppWidgetProviderInfo?,
    ): AppWidgetHostView {
        return LauncherAppWidgetHostView(context)
    }
}

class LauncherAppWidgetHostView(
    context: Context,
) : AppWidgetHostView(context) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var hasHorizontalScrollableChild = false
    private var hasVerticalScrollableChild = false
    private var disallowedParent = false

    // Memoized state to avoid triggering redundant APPWIDGET_UPDATE_OPTIONS / re-inflation storms
    private var appliedPaddingPx: Int = -1
    private var appliedLightBackground: Boolean? = null
    private var appliedUseThemeColors: Boolean? = null
    private var appliedColorHash: Int = 0
    private var pendingSizeReport: Runnable? = null

    override fun updateAppWidget(remoteViews: RemoteViews?) {
        super.updateAppWidget(remoteViews)
        enableNestedScrollingRecursive(this)
    }

    override fun onViewAdded(child: View?) {
        super.onViewAdded(child)
        if (child != null) {
            enableNestedScrollingRecursive(child)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            scheduleSizeSyncFromMeasuredBounds()
        }
    }

    override fun onDetachedFromWindow() {
        pendingSizeReport?.let { removeCallbacks(it) }
        pendingSizeReport = null
        super.onDetachedFromWindow()
    }

    fun applyPaddingIfChanged(paddingPx: Int) {
        if (appliedPaddingPx == paddingPx) return
        appliedPaddingPx = paddingPx
        setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
        if (width > 0 && height > 0) {
            scheduleSizeSyncFromMeasuredBounds()
        }
    }

    fun applyLightBackgroundIfChanged(onLightBackground: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (appliedLightBackground == onLightBackground) return
        appliedLightBackground = onLightBackground
        setOnLightBackground(onLightBackground)
    }

    fun applyThemeColorsIfChanged(useThemeColors: Boolean, colorMapping: SparseIntArray?, colorHash: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (appliedUseThemeColors == null && !useThemeColors) {
            appliedUseThemeColors = false
            return
        }
        if (appliedUseThemeColors == useThemeColors && (!useThemeColors || appliedColorHash == colorHash)) {
            return
        }
        appliedUseThemeColors = useThemeColors
        appliedColorHash = colorHash
        if (useThemeColors && colorMapping != null) {
            setColorResources(colorMapping)
        } else {
            resetColorResources()
        }
    }

    fun applyWidgetSizeIfChanged(contentWidthDp: Int, contentHeightDp: Int, force: Boolean = false) {
        if (contentWidthDp <= 0 || contentHeightDp <= 0) return
        val id = appWidgetId
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val last = lastReportedSizeByWidgetId[id]
        if (!force && last != null &&
            abs(last.first - contentWidthDp) <= 1 &&
            abs(last.second - contentHeightDp) <= 1
        ) {
            return
        }

        lastReportedSizeByWidgetId[id] = contentWidthDp to contentHeightDp

        val options = Bundle().apply {
            putInt(
                AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
                AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
            )
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, contentWidthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, contentWidthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, contentHeightDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, contentHeightDp)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            updateAppWidgetSize(
                options,
                arrayListOf(SizeF(contentWidthDp.toFloat(), contentHeightDp.toFloat())),
            )
        } else {
            @Suppress("DEPRECATION")
            updateAppWidgetSize(options, contentWidthDp, contentHeightDp, contentWidthDp, contentHeightDp)
        }
    }

    private fun scheduleSizeSyncFromMeasuredBounds() {
        pendingSizeReport?.let { removeCallbacks(it) }
        val runnable = Runnable {
            pendingSizeReport = null
            if (!isAttachedToWindow) return@Runnable
            val density = resources.displayMetrics.density
            if (density <= 0f) return@Runnable
            val innerW = ((width - paddingLeft - paddingRight) / density).roundToInt()
            val innerH = ((height - paddingTop - paddingBottom) / density).roundToInt()
            if (innerW > 0 && innerH > 0) {
                applyWidgetSizeIfChanged(innerW, innerH)
            }
        }
        pendingSizeReport = runnable
        post(runnable)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                hasHorizontalScrollableChild = findScrollableChildAt(this, ev.x, ev.y, horizontal = true)
                hasVerticalScrollableChild = findScrollableChildAt(this, ev.x, ev.y, horizontal = false)
                if (hasHorizontalScrollableChild) {
                    setDisallowParentIntercept(true)
                }
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                    if (hasHorizontalScrollableChild && canChildScrollAt(this, downX, downY, horizontal = true, direction = if (dx > 0) -1 else 1)) {
                        setDisallowParentIntercept(true)
                    } else if (disallowedParent) {
                        setDisallowParentIntercept(false)
                    }
                } else if (abs(dy) > touchSlop && abs(dy) >= abs(dx)) {
                    if (hasVerticalScrollableChild && canChildScrollAt(this, downX, downY, horizontal = false, direction = if (dy > 0) -1 else 1)) {
                        setDisallowParentIntercept(true)
                    } else if (disallowedParent) {
                        setDisallowParentIntercept(false)
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                setDisallowParentIntercept(false)
                hasHorizontalScrollableChild = false
                hasVerticalScrollableChild = false
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    private fun setDisallowParentIntercept(disallow: Boolean) {
        if (disallowedParent == disallow) return
        disallowedParent = disallow
        parent?.requestDisallowInterceptTouchEvent(disallow)
    }

    private fun enableNestedScrollingRecursive(view: View) {
        if (view is AbsListView ||
            view is ScrollView ||
            view is HorizontalScrollView ||
            view is AdapterViewAnimator
        ) {
            ViewCompat.setNestedScrollingEnabled(view, true)
        }
        if (view is ViewGroup) {
            for (child in view.iterator()) {
                enableNestedScrollingRecursive(child)
            }
        }
    }

    private val tmpRect = Rect()

    private fun isPointInChild(container: ViewGroup, child: View, x: Float, y: Float): Boolean {
        if (child.visibility != VISIBLE) return false
        tmpRect.set(0, 0, child.width, child.height)
        container.offsetDescendantRectToMyCoords(child, tmpRect)
        return tmpRect.contains(x.toInt(), y.toInt())
    }

    private fun findScrollableChildAt(root: ViewGroup, x: Float, y: Float, horizontal: Boolean): Boolean {
        for (i in root.childCount - 1 downTo 0) {
            val child = root.getChildAt(i)
            if (!isPointInChild(this, child, x, y)) continue
            val canScroll = if (horizontal) {
                child.canScrollHorizontally(-1) || child.canScrollHorizontally(1) || child is HorizontalScrollView
            } else {
                child.canScrollVertically(-1) || child.canScrollVertically(1) ||
                    child is AbsListView || child is ScrollView || child is AdapterViewAnimator
            }
            if (canScroll) return true
            if (child is ViewGroup && findScrollableChildAt(child, x, y, horizontal)) {
                return true
            }
        }
        return false
    }

    private fun canChildScrollAt(root: ViewGroup, x: Float, y: Float, horizontal: Boolean, direction: Int): Boolean {
        for (i in root.childCount - 1 downTo 0) {
            val child = root.getChildAt(i)
            if (!isPointInChild(this, child, x, y)) continue
            if (child is ViewGroup && canChildScrollAt(child, x, y, horizontal, direction)) {
                return true
            }
            val canScroll = if (horizontal) {
                child.canScrollHorizontally(direction)
            } else {
                child.canScrollVertically(direction)
            }
            if (canScroll) return true
        }
        return false
    }

    companion object {
        private val lastReportedSizeByWidgetId = ConcurrentHashMap<Int, Pair<Int, Int>>()
        val sizeInvalidationVersion = MutableStateFlow(0L)

        /**
         * Clears the last reported size for [widgetId] so active hosts (e.g. after
         * closing ConfigureWidgetSheet) immediately re-report their true unfolded/cover bounds.
         */
        fun invalidateReportedSize(widgetId: Int) {
            lastReportedSizeByWidgetId.remove(widgetId)
            sizeInvalidationVersion.value += 1L
        }
    }
}
