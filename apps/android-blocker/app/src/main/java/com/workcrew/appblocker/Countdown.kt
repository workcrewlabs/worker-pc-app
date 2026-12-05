package com.workcrew.appblocker

import java.util.Locale

/**
 * Formatting for the clocks the app shows: the time left in a limited app, the
 * wait before a stop takes effect, and the wait before blocking returns.
 *
 * Kept free of Android imports so it is unit-testable on the JVM, and shared so
 * every countdown in the app reads the same way.
 */
object Countdown {

    /** m:ss, or h:mm:ss once there is an hour or more left to read. */
    fun format(remainingMs: Long): String {
        // Round up, so a timer never shows 0:00 while there is still time left.
        val totalSeconds = (remainingMs.coerceAtLeast(0L) + 999L) / 1000L
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    /**
     * What is left of [startingMs] once [elapsedMs] has passed; never negative.
     *
     * Lets a countdown on screen tick from the moment it was shown, rather than
     * waiting on the next poll of the app in the foreground, which would make
     * the number jump in poll-sized steps instead of counting.
     */
    fun after(startingMs: Long, elapsedMs: Long): Long =
        (startingMs - elapsedMs.coerceAtLeast(0L)).coerceAtLeast(0L)
}
