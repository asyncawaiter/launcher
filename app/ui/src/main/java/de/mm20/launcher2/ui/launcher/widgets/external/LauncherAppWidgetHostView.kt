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
 * with proper touch/scroll handling and debounced, memoized size/color updates so
 * interactive widgets (RemoteViews, Glance, collections, checkboxes, buttons)
 * work reliably inside Jetpack Compose without flooding Android's broadcast queue.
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
    private var allowSizeReporting: Boolean = true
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
        if (w > 0 && h > 0 && allowSizeReporting) {
            scheduleSizeSyncFromMeasuredBounds(SIZE_DEBOUNCE_MS)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (width > 0 && height > 0 && allowSizeReporting) {
            scheduleSizeSyncFromMeasuredBounds(SIZE_DEBOUNCE_MS)
        }
    }

    override fun onDetachedFromWindow() {
        cancelPendingSizeReport()
        super.onDetachedFromWindow()
    }

    fun setAllowSizeReporting(allow: Boolean) {
        if (allowSizeReporting == allow) return
        allowSizeReporting = allow
        if (!allow) {
            cancelPendingSizeReport()
        } else if (isAttachedToWindow && width > 0 && height > 0) {
            scheduleSizeSyncFromMeasuredBounds(SIZE_DEBOUNCE_MS)
        }
    }

    fun applyPaddingIfChanged(paddingPx: Int) {
        if (appliedPaddingPx == paddingPx) return
        appliedPaddingPx = paddingPx
        setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
        if (isAttachedToWindow && width > 0 && height > 0 && allowSizeReporting) {
            scheduleSizeSyncFromMeasuredBounds(SIZE_DEBOUNCE_MS)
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
        try {
            if (useThemeColors && colorMapping != null) {
                setColorResources(colorMapping)
            } else {
                resetColorResources()
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Schedules a debounced widget size sync. Always coalesces rapid changes (drag resizing,
     * fold/unfold transitions, animations) into a single APPWIDGET_UPDATE_OPTIONS broadcast
     * using the settled inner view bounds so the widget's BroadcastQueue never backs up.
     */
    fun applyWidgetSizeIfChanged(contentWidthDp: Int, contentHeightDp: Int) {
        if (!allowSizeReporting) {
            cancelPendingSizeReport()
            return
        }
        if (contentWidthDp <= 0 || contentHeightDp <= 0) return
        scheduleSizeSync(contentWidthDp, contentHeightDp, SIZE_DEBOUNCE_MS)
    }

    private fun cancelPendingSizeReport() {
        pendingSizeReport?.let { removeCallbacks(it) }
        pendingSizeReport = null
    }

    private fun scheduleSizeSyncFromMeasuredBounds(delayMs: Long) {
        scheduleSizeSync(fallbackWidthDp = null, fallbackHeightDp = null, delayMs = delayMs)
    }

    private fun scheduleSizeSync(
        fallbackWidthDp: Int?,
        fallbackHeightDp: Int?,
        delayMs: Long,
    ) {
        cancelPendingSizeReport()
        val runnable = Runnable {
            pendingSizeReport = null
            if (!isAttachedToWindow || !allowSizeReporting) return@Runnable
            val id = appWidgetId
            if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return@Runnable

            val density = resources.displayMetrics.density
            val measuredW = if (width > 0 && density > 0f) {
                ((width - paddingLeft - paddingRight) / density).roundToInt()
            } else {
                fallbackWidthDp ?: 0
            }
            val measuredH = if (height > 0 && density > 0f) {
                ((height - paddingTop - paddingBottom) / density).roundToInt()
            } else {
                fallbackHeightDp ?: 0
            }
            if (measuredW <= 0 || measuredH <= 0) return@Runnable

            val last = lastReportedSizeByWidgetId[id]
            if (last != null &&
                abs(last.first - measuredW) <= 1 &&
                abs(last.second - measuredH) <= 1
            ) {
                return@Runnable
            }

            // Also check system-persisted options so restarts or sheet closes don't send
            // redundant APPWIDGET_UPDATE_OPTIONS broadcasts when dimensions already match.
            val currentOptions = try {
                AppWidgetManager.getInstance(context).getAppWidgetOptions(id)
            } catch (_: Exception) {
                null
            }
            if (currentOptions != null) {
                val curMinW = currentOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, -1)
                val curMaxW = currentOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, -1)
                val curMinH = currentOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, -1)
                val curMaxH = currentOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, -1)
                if (abs(curMinW - measuredW) <= 1 &&
                    abs(curMaxW - measuredW) <= 1 &&
                    abs(curMinH - measuredH) <= 1 &&
                    abs(curMaxH - measuredH) <= 1
                ) {
                    lastReportedSizeByWidgetId[id] = measuredW to measuredH
                    return@Runnable
                }
            }

            lastReportedSizeByWidgetId[id] = measuredW to measuredH

            val options = Bundle().apply {
                putInt(
                    AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
                    AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                )
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, measuredW)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, measuredW)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, measuredH)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, measuredH)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                updateAppWidgetSize(
                    options,
                    arrayListOf(SizeF(measuredW.toFloat(), measuredH.toFloat())),
                )
            } else {
                @Suppress("DEPRECATION")
                updateAppWidgetSize(options, measuredW, measuredH, measuredW, measuredH)
            }
        }
        pendingSizeReport = runnable
        postDelayed(runnable, delayMs)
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
        private const val SIZE_DEBOUNCE_MS = 280L
        private val lastReportedSizeByWidgetId = ConcurrentHashMap<Int, Pair<Int, Int>>()
        val sizeInvalidationVersion = MutableStateFlow(0L)

        /**
         * Clears the last reported size for [widgetId] so active hosts (e.g. after
         * closing ConfigureWidgetSheet) sync once to their true settled cover/unfolded bounds.
         */
        fun invalidateReportedSize(widgetId: Int) {
            lastReportedSizeByWidgetId.remove(widgetId)
            sizeInvalidationVersion.value += 1L
        }
    }
}
