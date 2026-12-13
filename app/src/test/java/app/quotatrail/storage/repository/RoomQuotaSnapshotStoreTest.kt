package app.quotatrail.storage.repository

import androidx.room.Room
import app.quotatrail.domain.model.LocalAccountId
import app.quotatrail.domain.model.ProviderAccountId
import app.quotatrail.domain.model.ProviderId
import app.quotatrail.domain.model.QuotaWindowId
import app.quotatrail.domain.model.SnapshotId
import app.quotatrail.domain.quota.QuotaSnapshot
import app.quotatrail.domain.quota.QuotaSnapshotSource
import app.quotatrail.domain.quota.QuotaWindow
import app.quotatrail.domain.quota.QuotaWindowAvailability
import app.quotatrail.storage.local.db.QuotaTrailDatabase
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomQuotaSnapshotStoreTest {
    @Test
    fun `checks in one 20 second slot keep only the latest and other slots add points`() = runTest {
        withStore { db, store ->
            store.save(snapshot(Instant.parse("2026-05-24T12:00:01Z"), used = 10))
            store.save(snapshot(Instant.parse("2026-05-24T12:00:19Z"), used = 11))
            store.save(snapshot(Instant.parse("2026-05-24T12:00:20Z"), used = 12))
            store.save(snapshot(Instant.parse("2026-05-24T12:00:20Z"), used = 12, account = "local-2"))

            val local1 = db.quotaSnapshotDao().listForAccountSince("codex", "local-1", 0L)
                .map { it.toDomain() }
            assertEquals(
                listOf(Instant.parse("2026-05-24T12:00:19Z"), Instant.parse("2026-05-24T12:00:20Z")),
                local1.map { it.fetchedAt },
            )
            assertEquals(listOf(11, 12), local1.map { it.windows.single().usedPercent })
            assertEquals(1, db.quotaSnapshotDao().listForAccountSince("codex", "local-2", 0L).size)
        }
    }

    @Test
    fun `saving a check deletes history older than seven days`() = runTest {
        withStore { db, store ->
            store.save(snapshot(Instant.parse("2026-05-17T11:59:59Z"), used = 1))
            store.save(snapshot(Instant.parse("2026-05-17T12:00:01Z"), used = 2))
            store.save(snapshot(Instant.parse("2026-05-24T12:00:00Z"), used = 3))

            val remaining = db.quotaSnapshotDao().listForAccountSince("codex", "local-1", 0L)
            assertEquals(2, remaining.size)
        }
    }

    private suspend fun withStore(block: suspend (QuotaTrailDatabase, RoomQuotaSnapshotStore) -> Unit) {
        val db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            QuotaTrailDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            block(db, RoomQuotaSnapshotStore(db.quotaSnapshotDao()))
        } finally {
            db.close()
        }
    }

    private fun snapshot(fetchedAt: Instant, used: Int, account: String = "local-1") = QuotaSnapshot(
        snapshotId = SnapshotId(UUID.randomUUID().toString()),
        providerId = ProviderId("codex"),
        localAccountId = LocalAccountId(account),
        providerAccountId = ProviderAccountId("acct-1"),
        fetchedAt = fetchedAt,
        source = QuotaSnapshotSource.ManualRefresh,
        planType = "plus",
        windows = listOf(
            QuotaWindow(
                windowId = QuotaWindowId("weekly"),
                titleKey = "quota_window_weekly",
                usedPercent = used,
                resetAt = null,
                limitWindowSeconds = 604_800,
                isPrimaryCandidate = true,
                availability = QuotaWindowAvailability.Available,
            ),
        ),
        credits = null,
        responseDigest = null,
    )
}
