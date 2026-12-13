package app.quotatrail.application

import androidx.room.Room
import app.quotatrail.storage.local.db.QuotaTrailDatabase
import app.quotatrail.storage.local.entity.ProviderAccountEntity
import app.quotatrail.storage.local.entity.QuotaSnapshotEntity
import app.quotatrail.domain.settings.NotificationPreferenceReader
import app.quotatrail.domain.settings.NotificationPreferences
import app.quotatrail.surfaces.widget.WidgetQuotaConfiguration
import app.quotatrail.surfaces.widget.WidgetSlotConfiguration
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Robolectric SDK 36 currently requires Java 21, while this project is pinned to Java 17.
@Config(sdk = [35])
class WidgetProjectionRepositoryTest {
    @Test
    fun `default configuration yields unconfigured state with accounts flag`() = runTest {
        withRepository { db, repository ->
            // 库中存在至少一个非删除账号，但配置为空 -> 引导态、hasAccounts=true
            db.providerAccountDao().upsert(account(localAccountId = "local-1", displayName = "Work"))
            db.quotaSnapshotDao().insert(snapshot(snapshotId = "snapshot-1", localAccountId = "local-1"))

            val state = repository.loadWidgetQuotaState(WidgetQuotaConfiguration())

            assertTrue(state.isUnconfigured)
            assertTrue(state.hasAccounts)
        }
    }

    @Test
    fun `configured slots combine limits from codex and claude independently`() = runTest {
        withRepository { db, repository ->
            db.providerAccountDao().upsert(account(localAccountId = "codex-1", displayName = "Codex", providerId = "codex"))
            db.providerAccountDao().upsert(account(localAccountId = "claude-1", displayName = "Claude", providerId = "claude"))
            db.quotaSnapshotDao().insert(snapshot(snapshotId = "snapshot-codex", localAccountId = "codex-1", providerId = "codex"))
            db.quotaSnapshotDao().insert(snapshot(snapshotId = "snapshot-claude", localAccountId = "claude-1", providerId = "claude"))

            val config = WidgetQuotaConfiguration(
                slots = listOf(
                    WidgetSlotConfiguration("claude", "claude-1", "weekly"),
                    WidgetSlotConfiguration("codex", "codex-1", "five_hour"),
                ),
            )
            val state = repository.loadWidgetQuotaState(config)
            assertFalse(state.isUnconfigured)
            assertEquals(listOf("weekly", "five_hour"), state.fields.map { it.windowId })
            assertEquals(listOf("Claude", "Codex"), state.fields.map { it.providerName })
            assertEquals(setOf("claude-1", "codex-1"), state.refreshAccountIds.toSet())
            assertEquals(Instant.parse("2026-05-23T11:50:00Z"), state.lastUpdatedAt)
        }
    }

    @Test
    fun `all configured slots past four reach the widget and same-provider accounts are numbered`() = runTest {
        withRepository { db, repository ->
            db.providerAccountDao().upsert(account(localAccountId = "codex-1", displayName = "Codex", providerId = "codex"))
            db.providerAccountDao().upsert(
                account(
                    localAccountId = "claude-b",
                    displayName = "Personal",
                    providerId = "claude",
                    createdAt = Instant.parse("2026-05-01T00:00:00Z"),
                ),
            )
            db.providerAccountDao().upsert(
                account(
                    localAccountId = "claude-a",
                    displayName = "Team",
                    providerId = "claude",
                    createdAt = Instant.parse("2026-05-02T00:00:00Z"),
                ),
            )
            listOf("codex" to "codex-1", "claude" to "claude-b", "claude" to "claude-a").forEach { (provider, id) ->
                db.quotaSnapshotDao().insert(snapshot(snapshotId = "snapshot-$id", localAccountId = id, providerId = provider))
            }

            val config = WidgetQuotaConfiguration(
                slots = listOf("codex" to "codex-1", "claude" to "claude-b", "claude" to "claude-a").flatMap { (provider, id) ->
                    listOf(
                        WidgetSlotConfiguration(provider, id, "five_hour"),
                        WidgetSlotConfiguration(provider, id, "weekly"),
                    )
                },
            )
            val state = repository.loadWidgetQuotaState(config)

            assertEquals(6, state.fields.size)
            assertEquals(
                listOf("Codex", "Codex", "Claude #1", "Claude #1", "Claude #2", "Claude #2"),
                state.fields.map { it.providerName },
            )
            assertEquals(listOf("codex-1", "claude-b", "claude-a"), state.refreshAccountIds)
        }
    }

    private suspend fun withRepository(
        notificationPreferences: NotificationPreferences = NotificationPreferences(),
        block: suspend (QuotaTrailDatabase, WidgetProjectionRepository) -> Unit,
    ) {
        val db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            QuotaTrailDatabase::class.java,
        ).build()
        val repository = WidgetProjectionRepository(
            providerAccountDao = db.providerAccountDao(),
            quotaSnapshotDao = db.quotaSnapshotDao(),
            refreshAttemptDao = db.refreshAttemptDao(),
            notificationPreferenceReader = StaticNotificationPreferenceReader(notificationPreferences),
            clock = Clock.fixed(Instant.parse("2026-05-23T12:00:00Z"), ZoneOffset.UTC),
        )

        try {
            block(db, repository)
        } finally {
            db.close()
        }
    }

    private class StaticNotificationPreferenceReader(
        private val notificationPreferences: NotificationPreferences,
    ) : NotificationPreferenceReader {
        override suspend fun notificationPreferences(): NotificationPreferences = notificationPreferences
    }

    private fun account(
        localAccountId: String,
        displayName: String,
        providerId: String = "codex",
        createdAt: Instant = Instant.parse("2026-05-23T11:00:00Z"),
    ) = ProviderAccountEntity(
        localAccountId = localAccountId,
        providerId = providerId,
        providerAccountId = "acct-$localAccountId",
        displayName = displayName,
        avatarInitial = displayName.first().toString(),
        avatarColorKey = localAccountId,
        status = "active",
        createdAt = createdAt.toEpochMilli(),
        updatedAt = Instant.parse("2026-05-23T11:30:00Z").toEpochMilli(),
        lastSuccessfulRefreshAt = null,
    )

    private fun snapshot(
        snapshotId: String,
        localAccountId: String,
        providerId: String = "codex",
        fiveHourUsed: Int = 62,
        weeklyUsed: Int = 41,
    ) = QuotaSnapshotEntity(
        snapshotId = snapshotId,
        providerId = providerId,
        localAccountId = localAccountId,
        providerAccountId = "acct-$localAccountId",
        fetchedAt = Instant.parse("2026-05-23T11:50:00Z").toEpochMilli(),
        source = "manualRefresh",
        planType = "plus",
        windowsJson = """[{"windowId":"five_hour","titleKey":"quota_window_five_hour","usedPercent":$fiveHourUsed,"resetAt":1779555600000,"limitWindowSeconds":18000,"isPrimaryCandidate":true,"availability":"Available"},{"windowId":"weekly","titleKey":"quota_window_weekly","usedPercent":$weeklyUsed,"resetAt":1780012800000,"limitWindowSeconds":604800,"isPrimaryCandidate":true,"availability":"Available"}]""",
        creditsJson = null,
        responseDigest = "safe-digest-$snapshotId",
    )
}
