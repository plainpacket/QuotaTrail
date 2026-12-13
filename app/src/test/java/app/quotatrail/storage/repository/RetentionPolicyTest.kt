package app.quotatrail.storage.repository

import app.quotatrail.domain.settings.RetentionPreference
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RetentionPolicyTest {
    @Test
    fun `seven day retention deletes history before cutoff only`() {
        val result = RetentionPolicy.forPreference(RetentionPreference.SevenDays).evaluate(NOW)

        assertEquals(Instant.parse("2026-05-17T12:00:00Z"), result.deleteHistoryBefore)
        assertTrue(result.deleteQuotaSnapshots)
        assertTrue(result.deleteRefreshAttempts)
        assertFalse(result.deleteSessions)
    }

    @Test
    fun `longer or forever preferences saved by older versions are capped at seven days`() {
        listOf(
            RetentionPreference.ThirtyDays,
            RetentionPreference.NinetyDays,
            RetentionPreference.Forever,
        ).forEach { preference ->
            val result = RetentionPolicy.forPreference(preference).evaluate(NOW)

            assertEquals(Instant.parse("2026-05-17T12:00:00Z"), result.deleteHistoryBefore)
            assertTrue(result.deleteQuotaSnapshots)
            assertTrue(result.deleteRefreshAttempts)
            assertFalse(result.deleteSessions)
        }
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-05-24T12:00:00Z")
    }
}
