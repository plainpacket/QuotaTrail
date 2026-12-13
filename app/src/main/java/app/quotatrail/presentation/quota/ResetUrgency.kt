package app.quotatrail.presentation.quota

import app.quotatrail.R
import java.time.Duration
import java.time.Instant

/**
 * How close a quota window's reset is, used to tint the reset time: yellow under 3 days left,
 * orange under 2 days, red under 1 day.
 *
 * Windows that always reset within a day (5-hour, daily) stay [None]: they would be red all the
 * time, so the tint would carry no signal.
 */
enum class ResetUrgency {
    None,
    Soon,
    Sooner,
    Imminent,
    ;

    companion object {
        private val IMMINENT = Duration.ofDays(1)
        private val SOONER = Duration.ofDays(2)
        private val SOON = Duration.ofDays(3)

        fun of(windowId: String, resetAt: Instant?, now: Instant = Instant.now()): ResetUrgency {
            if (resetAt == null || isSubDayWindow(windowId)) return None
            val remaining = Duration.between(now, resetAt)
            return when {
                remaining < IMMINENT -> Imminent
                remaining < SOONER -> Sooner
                remaining < SOON -> Soon
                else -> None
            }
        }

        private fun isSubDayWindow(windowId: String): Boolean =
            quotaWindowLabelRes(windowId).let {
                it == R.string.account_quota_five_hour_label || it == R.string.window_label_daily
            }
    }
}
