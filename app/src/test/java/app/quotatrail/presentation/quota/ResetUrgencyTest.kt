package app.quotatrail.presentation.quota

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class ResetUrgencyTest {
    private val now = Instant.parse("2026-12-14T00:00:00Z")

    private fun weeklyIn(duration: Duration) = ResetUrgency.of("weekly", now.plus(duration), now)

    @Test
    fun `weekly reset tints by time left, counting hours`() {
        assertEquals(ResetUrgency.None, weeklyIn(Duration.ofDays(5)))
        assertEquals(ResetUrgency.None, weeklyIn(Duration.ofDays(3)))
        assertEquals(ResetUrgency.Soon, weeklyIn(Duration.ofDays(3).minusMinutes(1)))
        assertEquals(ResetUrgency.Soon, weeklyIn(Duration.ofHours(50)))
        assertEquals(ResetUrgency.Sooner, weeklyIn(Duration.ofHours(47)))
        assertEquals(ResetUrgency.Sooner, weeklyIn(Duration.ofHours(24)))
        assertEquals(ResetUrgency.Imminent, weeklyIn(Duration.ofHours(23).plusMinutes(59)))
        assertEquals(ResetUrgency.Imminent, weeklyIn(Duration.ofHours(-1)))
    }

    @Test
    fun `claude seven day windows use the same scale`() {
        assertEquals(ResetUrgency.Imminent, ResetUrgency.of("claude_7d_window", now.plusSeconds(3_600), now))
        assertEquals(ResetUrgency.Sooner, ResetUrgency.of("claude_7d_sonnet_window", now.plus(Duration.ofHours(30)), now))
    }

    @Test
    fun `sub day windows and missing resets stay untinted`() {
        assertEquals(ResetUrgency.None, ResetUrgency.of("five_hour", now.plusSeconds(600), now))
        assertEquals(ResetUrgency.None, ResetUrgency.of("claude_5h_window", now.plusSeconds(600), now))
        assertEquals(ResetUrgency.None, ResetUrgency.of("kimi_daily_window", now.plusSeconds(600), now))
        assertEquals(ResetUrgency.None, ResetUrgency.of("weekly", null, now))
    }
}
