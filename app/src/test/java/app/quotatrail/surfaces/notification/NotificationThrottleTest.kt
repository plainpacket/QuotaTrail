package app.quotatrail.surfaces.notification

import androidx.room.Room
import app.quotatrail.R
import app.quotatrail.domain.model.LocalAccountId
import app.quotatrail.domain.model.ProviderAccount
import app.quotatrail.domain.model.ProviderAccountId
import app.quotatrail.domain.model.ProviderId
import app.quotatrail.domain.model.QuotaWindowId
import app.quotatrail.domain.model.SnapshotId
import app.quotatrail.domain.quota.CurrentQuotaFreshness
import app.quotatrail.domain.quota.CurrentQuotaState
import app.quotatrail.domain.quota.CurrentQuotaStatus
import app.quotatrail.domain.quota.QuotaSnapshot
import app.quotatrail.domain.quota.QuotaSnapshotSource
import app.quotatrail.domain.quota.QuotaWindow
import app.quotatrail.domain.quota.QuotaWindowAvailability
import app.quotatrail.storage.local.db.QuotaTrailDatabase
import app.quotatrail.storage.repository.RoomNotificationAlertStateStore
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationThrottleTest {
    private val start = Instant.parse("2026-05-24T06:00:00Z")
    private val reset = Instant.parse("2026-05-24T10:00:00Z")

    @Test
    fun `jittering reset time does not re-alert the same level on every refresh`() = runTest {
        withPublisher { clock, sink, publisher ->
            repeat(5) { index ->
                clock.now = start.plus(Duration.ofMinutes(15L * index))
                publisher.publish(state(usedPercent = 92, resetAt = reset.plusMillis(index * 537L)))
            }

            assertEquals(1, sink.quotaAlerts().size)
        }
    }

    @Test
    fun `escalation inside the hour waits and then alerts once`() = runTest {
        withPublisher { clock, sink, publisher ->
            publisher.publish(state(usedPercent = 92))
            clock.now = start.plus(Duration.ofMinutes(20))
            publisher.publish(state(usedPercent = 100))
            assertEquals(1, sink.quotaAlerts().size)

            clock.now = start.plus(Duration.ofMinutes(61))
            publisher.publish(state(usedPercent = 100))
            clock.now = start.plus(Duration.ofMinutes(130))
            publisher.publish(state(usedPercent = 100))

            assertEquals(
                listOf(R.string.notification_alert_warning_title_percent_format, R.string.notification_alert_limit_title),
                sink.quotaAlerts().map { it.title.resourceId },
            )
        }
    }

    @Test
    fun `a new window cycle alerts again`() = runTest {
        withPublisher { clock, sink, publisher ->
            publisher.publish(state(usedPercent = 92))
            clock.now = reset.plus(Duration.ofHours(1))
            publisher.publish(state(usedPercent = 92, resetAt = reset.plus(Duration.ofHours(5))))

            assertEquals(2, sink.quotaAlerts().size)
        }
    }

    @Test
    fun `account error is posted once a day until a successful refresh`() = runTest {
        withPublisher { clock, sink, publisher ->
            publisher.publish(state(usedPercent = 50, status = CurrentQuotaStatus.AuthRequired))
            clock.now = start.plus(Duration.ofHours(6))
            publisher.publish(state(usedPercent = 50, status = CurrentQuotaStatus.AuthRequired))
            assertEquals(1, sink.accountErrors().size)

            clock.now = start.plus(Duration.ofHours(25))
            publisher.publish(state(usedPercent = 50, status = CurrentQuotaStatus.AuthRequired))
            assertEquals(2, sink.accountErrors().size)

            clock.now = start.plus(Duration.ofHours(26))
            publisher.publish(state(usedPercent = 50))
            clock.now = start.plus(Duration.ofHours(27))
            publisher.publish(state(usedPercent = 50, status = CurrentQuotaStatus.AuthRequired))
            assertEquals(3, sink.accountErrors().size)
        }
    }

    @Test
    fun `sign-in expiry is warned once inside the last three days`() = runTest {
        val expiresAt = start.plus(Duration.ofDays(4))
        withPublisher(expiresAt = expiresAt) { clock, sink, publisher ->
            publisher.publish(state(usedPercent = 50))
            assertEquals(0, sink.signInWarnings().size)

            clock.now = expiresAt.minus(Duration.ofDays(2)).minus(Duration.ofHours(2))
            publisher.publish(state(usedPercent = 50))
            clock.now = expiresAt.minus(Duration.ofDays(1))
            publisher.publish(state(usedPercent = 50))

            val warning = sink.signInWarnings().single()
            assertEquals(R.string.notification_sign_in_expiry_body_days_format, warning.body.resourceId)
            assertEquals(listOf<Any>(3), warning.body.formatArgs)
        }
    }

    private suspend fun withPublisher(
        expiresAt: Instant? = null,
        block: suspend (MutableClock, RecordingSink, UsageStatusPublisher) -> Unit,
    ) {
        val db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            QuotaTrailDatabase::class.java,
        ).allowMainThreadQueries().build()
        val clock = MutableClock(start)
        val sink = RecordingSink()
        val publisher = UsageStatusPublisher(
            notificationSink = sink,
            alertStateStore = RoomNotificationAlertStateStore(db.alertStateDao()),
            optionsReader = StaticNotificationRequestOptionsReader(
                NotificationRequestOptions(
                    notificationPermissionAvailable = true,
                    statusNotificationEnabled = false,
                    quotaAlertsEnabled = true,
                    accountErrorsEnabled = true,
                ),
            ),
            alertThresholdsReader = StaticAlertThresholdsReader(AlertThresholds()),
            clock = clock,
            signInExpiryReader = SignInExpiryReader { expiresAt },
        )
        try {
            block(clock, sink, publisher)
        } finally {
            db.close()
        }
    }

    private fun state(
        usedPercent: Int,
        resetAt: Instant = reset,
        status: CurrentQuotaStatus = CurrentQuotaStatus.Fresh,
    ): CurrentQuotaState {
        val account = ProviderAccount.createNew(
            localAccountId = LocalAccountId("local-1"),
            providerId = ProviderId("claude"),
            providerAccountId = ProviderAccountId("account:a"),
            displayName = "Main",
            now = start,
        )
        val window = QuotaWindow(
            windowId = QuotaWindowId("five_hour"),
            titleKey = "quota_window_five_hour",
            usedPercent = usedPercent,
            resetAt = resetAt,
            limitWindowSeconds = 18_000,
            isPrimaryCandidate = true,
            availability = QuotaWindowAvailability.Available,
        )
        return CurrentQuotaState(
            status = status,
            freshness = CurrentQuotaFreshness.Fresh,
            account = account,
            snapshot = QuotaSnapshot(
                snapshotId = SnapshotId("s"),
                providerId = account.providerId,
                localAccountId = account.localAccountId,
                providerAccountId = account.providerAccountId,
                fetchedAt = start,
                source = QuotaSnapshotSource.ManualRefresh,
                planType = null,
                windows = listOf(window),
                credits = null,
                responseDigest = null,
            ),
            latestAttempt = null,
            primaryWindow = window,
            secondaryWindows = emptyList(),
            primaryWindowCanAlert = true,
            error = null,
        )
    }

    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }

    private class RecordingSink : NotificationSink {
        val requests = mutableListOf<NotificationRequest>()

        override fun post(request: NotificationRequest) {
            requests += request
        }

        fun quotaAlerts() = requests.filter { it.channelId == NotificationChannels.QUOTA_ALERTS_CHANNEL_ID }

        fun accountErrors() = requests.filter {
            it.channelId == NotificationChannels.ACCOUNT_ERRORS_CHANNEL_ID &&
                it.body.resourceId == R.string.notification_account_error_body_auth_required
        }

        fun signInWarnings() = requests.filter {
            it.body.resourceId == R.string.notification_sign_in_expiry_body_days_format ||
                it.body.resourceId == R.string.notification_sign_in_expiry_body_soon
        }
    }
}
