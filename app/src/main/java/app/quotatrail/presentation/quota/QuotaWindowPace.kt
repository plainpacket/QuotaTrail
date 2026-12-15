package app.quotatrail.presentation.quota

import app.quotatrail.R
import java.time.Duration
import java.time.Instant

/**
 * How far a quota window has run, for the even-pace tick on usage bars: spending the window's
 * quota evenly, used percent would track the elapsed fraction of the window.
 */
object QuotaWindowPace {
    /** Length of a rolling window, or null when the window has no fixed length (balance, plan). */
    fun windowLength(windowId: String): Duration? =
        when (quotaWindowLabelRes(windowId)) {
            R.string.account_quota_five_hour_label -> Duration.ofHours(5)
            R.string.window_label_daily -> Duration.ofDays(1)
            R.string.account_quota_weekly_label,
            R.string.window_label_7d,
            R.string.window_label_7d_opus,
            R.string.window_label_7d_sonnet,
            -> Duration.ofDays(7)
            else -> null
        }

    /** Elapsed fraction of the window in 0..1, or null when the length or reset time is unknown. */
    fun elapsedFraction(windowId: String, resetAt: Instant?, now: Instant = Instant.now()): Float? {
        val length = windowLength(windowId) ?: return null
        resetAt ?: return null
        val remaining = Duration.between(now, resetAt)
        val elapsed = length.minus(remaining).toMillis().toFloat() / length.toMillis()
        return elapsed.coerceIn(0f, 1f)
    }
}
