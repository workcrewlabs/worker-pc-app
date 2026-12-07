package com.workcrew.appblocker

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.TextView

/**
 * A small badge that floats over a limited app for as long as it is open,
 * counting down what is left of its allowance.
 *
 * Unlike [OverlayReminder] it never takes the screen. It cannot be focused or
 * touched, so every tap goes straight through to the app underneath and the app
 * behaves exactly as it did without it; it is only ever something to look at.
 * It appears when the app comes to the front and goes when the app does.
 *
 * The service polls every few seconds, which is too coarse to watch a clock
 * on, so between polls the number counts down by itself, and each poll
 * re-syncs it to the real remaining time so it cannot drift.
 */
class TimeLeftBadge(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var shownFor: String? = null

    // Monotonic, so a change to the phone's clock cannot move the countdown.
    private var remainingAtSyncMs = 0L
    private var syncedAtMs = 0L

    private val tick = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, TICK_MS)
        }
    }

    /**
     * Call on every poll with what [BlockerEngine.timeLeftFor] returned. Null
     * hides the badge; the same app again re-syncs the clock without rebuilding
     * the window; a different app swaps it for that app's own.
     */
    fun update(timeLeft: BlockerEngine.TimeLeft?) {
        if (timeLeft == null) {
            hide()
            return
        }
        remainingAtSyncMs = timeLeft.remainingMs
        syncedAtMs = SystemClock.elapsedRealtime()
        if (view != null && shownFor == timeLeft.limit.packageName) {
            render()
            return
        }
        hide()
        show(timeLeft.limit)
    }

    private fun show(limit: AppLimit) {
        if (!Settings.canDrawOverlays(context)) return

        val themed = ContextThemeWrapper(context, R.style.Theme_AppBlocker)
        val v = LayoutInflater.from(themed).inflate(R.layout.badge_time_left, null)
        v.findViewById<TextView>(R.id.badge_app).text = limit.label

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // Not focusable and not touchable: it must never steal a tap or the
            // keyboard from the app it is sitting on.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = dp(MARGIN_END_DP)
            // Clear of a bottom navigation bar, so it doesn't sit on the tabs.
            y = dp(MARGIN_BOTTOM_DP)
        }
        try {
            windowManager.addView(v, params)
        } catch (e: Exception) {
            // Permission revoked mid-run or the window token is gone; go without
            // the badge rather than crash the service.
            return
        }
        view = v
        shownFor = limit.packageName
        render()
        handler.postDelayed(tick, TICK_MS)
    }

    private fun render() {
        val shown = view ?: return
        val left = Countdown.after(remainingAtSyncMs, SystemClock.elapsedRealtime() - syncedAtMs)
        shown.findViewById<TextView>(R.id.badge_time).text =
            context.getString(R.string.badge_remaining, Countdown.format(left))
    }

    fun hide() {
        handler.removeCallbacksAndMessages(null)
        view?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
                // Already removed; nothing to do.
            }
        }
        view = null
        shownFor = null
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private companion object {
        const val TICK_MS = 1_000L
        const val MARGIN_END_DP = 8
        const val MARGIN_BOTTOM_DP = 96
    }
}
