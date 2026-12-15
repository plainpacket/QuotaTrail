package app.quotatrail.presentation.quota

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuotaWindowPaceTest {
    private val now = Instant.parse("2026-12-16T08:00:00Z")

    @Test
    fun `five hour window reports elapsed share of five hours`() {
        // 1h43m into the session: resets in 3h17m.
        val fraction = QuotaWindowPace.elapsedFraction("claude_5h_window", now.plus(Duration.ofMinutes(197)), now)!!
        assertEquals(103f / 300f, fraction, 0.001f)
    }

    @Test
    fun `weekly windows report elapsed share of seven days`() {
        val fraction = QuotaWindowPace.elapsedFraction("claude_7d_window", now.plus(Duration.ofDays(5)), now)!!
        assertEquals(2f / 7f, fraction, 0.001f)
        assertEquals(2f / 7f, QuotaWindowPace.elapsedFraction("weekly", now.plus(Duration.ofDays(5)), now)!!, 0.001f)
    }

    @Test
    fun `elapsed share is clamped and unknown windows have none`() {
        assertEquals(1f, QuotaWindowPace.elapsedFraction("five_hour", now.minusSeconds(60), now)!!, 0f)
        assertEquals(0f, QuotaWindowPace.elapsedFraction("five_hour", now.plus(Duration.ofHours(9)), now)!!, 0f)
        assertNull(QuotaWindowPace.elapsedFraction("five_hour", null, now))
        assertNull(QuotaWindowPace.elapsedFraction("balance", now.plusSeconds(60), now))
        assertNull(QuotaWindowPace.elapsedFraction("kimi_monthly_window", now.plusSeconds(60), now))
    }
}
