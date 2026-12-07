package com.island.app.core.cutout

import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.view.DisplayCutout
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt

@Immutable
data class CutoutInfo(
    val hasCutout: Boolean = false,
    val boundingRect: Rect = Rect(),
    val centerXOffsetFromScreenCenterPx: Int = 0,
    val cutoutTopPx: Int = 0,
    val cutoutHeightPx: Int = 0,
    val cutoutWidthPx: Int = 0,
    val statusBarHeightPx: Int = 0,
    val screenWidthPx: Int = 1080,
    val screenHeightPx: Int = 2340,
    val isLandscape: Boolean = false,
    val density: Float = 3f
) {
    /**
     * Computes the ideal top Y coordinate (in px) so the Island's Idle pill sits
     * vertically centered directly over the front punch-hole camera.
     */
    fun computeAnchorTopYPx(idleHeightDp: Float): Int {
        val idleHeightPx = (idleHeightDp * density).roundToInt()
        if (hasCutout && cutoutHeightPx > 0) {
            val cutoutCenterY = cutoutTopPx + cutoutHeightPx / 2f
            val centeredTop = (cutoutCenterY - idleHeightPx / 2f).roundToInt()
            return centeredTop.coerceAtLeast(0)
        }
        // Fallback for devices without a detected cutout: place neatly inside the status bar
        val fallbackTop = if (statusBarHeightPx > idleHeightPx) {
            (statusBarHeightPx - idleHeightPx) / 2
        } else {
            (6f * density).roundToInt()
        }
        return fallbackTop.coerceAtLeast(0)
    }
}

object CutoutDetector {

    fun detect(context: Context, rootWindowInsets: WindowInsets? = null): CutoutInfo {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val resources = context.resources
        val density = resources.displayMetrics.density
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        var screenWidthPx = resources.displayMetrics.widthPixels
        var screenHeightPx = resources.displayMetrics.heightPixels
        var statusBarHeightPx = getFallbackStatusBarHeight(context)
        var displayCutout: DisplayCutout? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val metrics = windowManager.currentWindowMetrics
                screenWidthPx = metrics.bounds.width()
                screenHeightPx = metrics.bounds.height()
                val insets = metrics.windowInsets
                displayCutout = insets.displayCutout
                val topInset = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
                if (topInset > 0) {
                    statusBarHeightPx = topInset
                }
            }
        }

        if (displayCutout == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            displayCutout = rootWindowInsets?.displayCutout
        }

        if (displayCutout == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                @Suppress("DEPRECATION")
                displayCutout = windowManager.defaultDisplay?.cutout
            }
        }

        val topRect = extractTopCutoutRect(displayCutout)
        if (topRect != null && !topRect.isEmpty) {
            val screenCenterX = screenWidthPx / 2f
            val cutoutCenterX = topRect.exactCenterX()
            val xOffsetFromCenter = (cutoutCenterX - screenCenterX).roundToInt()

            return CutoutInfo(
                hasCutout = true,
                boundingRect = Rect(topRect),
                centerXOffsetFromScreenCenterPx = xOffsetFromCenter,
                cutoutTopPx = topRect.top,
                cutoutHeightPx = topRect.height(),
                cutoutWidthPx = topRect.width(),
                statusBarHeightPx = statusBarHeightPx,
                screenWidthPx = screenWidthPx,
                screenHeightPx = screenHeightPx,
                isLandscape = isLandscape,
                density = density
            )
        }

        return CutoutInfo(
            hasCutout = false,
            boundingRect = Rect(),
            centerXOffsetFromScreenCenterPx = 0,
            cutoutTopPx = 0,
            cutoutHeightPx = 0,
            cutoutWidthPx = 0,
            statusBarHeightPx = statusBarHeightPx,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            isLandscape = isLandscape,
            density = density
        )
    }

    private fun extractTopCutoutRect(cutout: DisplayCutout?): Rect? {
        if (cutout == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val topRect = cutout.boundingRectTop
            if (!topRect.isEmpty) return topRect
        }
        return cutout.boundingRects.firstOrNull { rect ->
            !rect.isEmpty && rect.top <= cutout.safeInsetTop
        }
    }

    private fun getFallbackStatusBarHeight(context: Context): Int {
        val resourceId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resourceId > 0) {
            context.resources.getDimensionPixelSize(resourceId)
        } else {
            (28f * context.resources.displayMetrics.density).roundToInt()
        }
    }
}
