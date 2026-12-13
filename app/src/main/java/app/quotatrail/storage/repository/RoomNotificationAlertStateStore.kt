package app.quotatrail.storage.repository

import app.quotatrail.domain.model.LocalAccountId
import app.quotatrail.domain.model.ProviderId
import app.quotatrail.domain.model.QuotaWindowId
import app.quotatrail.storage.local.dao.AlertStateDao
import app.quotatrail.storage.local.entity.AlertStateEntity
import app.quotatrail.surfaces.notification.AlertDedupeKey
import app.quotatrail.surfaces.notification.NotificationAlertStateStore
import app.quotatrail.surfaces.notification.QuotaAlertEvent
import java.time.Duration
import java.time.Instant

class RoomNotificationAlertStateStore(
    private val alertStateDao: AlertStateDao,
) : NotificationAlertStateStore {
    /**
     * Providers report a window's reset time with jitter (Claude sends fractional seconds that move
     * between calls), so an exact match would treat every refresh as a new cycle and alert again.
     * Reset times this close together are the same window cycle.
     */
    override suspend fun hasNotified(key: AlertDedupeKey): Boolean =
        statesFor(key.providerId, key.localAccountId, key.windowId).any { state ->
            state.threshold == key.threshold && sameCycle(state.resetAt.toInstantOrNull(), key.resetAt)
        }

    override suspend fun markNotified(event: QuotaAlertEvent, notifiedAt: Instant) {
        markNotified(event.key, notifiedAt)
    }

    override suspend fun markNotified(key: AlertDedupeKey, notifiedAt: Instant) {
        // Forget cycles that ended over a day ago so the table does not grow without bound.
        statesFor(key.providerId, key.localAccountId, key.windowId)
            .filter { state -> state.resetAt.toInstantOrNull()?.isBefore(notifiedAt.minus(STALE_CYCLE_AGE)) == true }
            .forEach { state -> alertStateDao.deleteById(state.alertStateId) }
        alertStateDao.upsert(
            AlertStateEntity(
                alertStateId = key.toAlertStateId(),
                providerId = key.providerId.value,
                localAccountId = key.localAccountId.value,
                windowId = key.windowId.value,
                threshold = key.threshold,
                resetAt = key.resetAt?.toString().orEmpty(),
                lastNotifiedAt = notifiedAt.toString(),
            ),
        )
    }

    override suspend fun lastNotifiedAt(
        providerId: ProviderId,
        localAccountId: LocalAccountId,
        windowId: QuotaWindowId,
    ): Instant? =
        statesFor(providerId, localAccountId, windowId)
            .mapNotNull { it.lastNotifiedAt.toInstantOrNull() }
            .maxOrNull()

    override suspend fun clear(
        providerId: ProviderId,
        localAccountId: LocalAccountId,
        windowId: QuotaWindowId,
    ) {
        alertStateDao.deleteForWindow(providerId.value, localAccountId.value, windowId.value)
    }

    private suspend fun statesFor(
        providerId: ProviderId,
        localAccountId: LocalAccountId,
        windowId: QuotaWindowId,
    ): List<AlertStateEntity> =
        alertStateDao.listForWindow(providerId.value, localAccountId.value, windowId.value)

    private fun sameCycle(stored: Instant?, current: Instant?): Boolean =
        if (stored == null || current == null) {
            stored == current
        } else {
            Duration.between(stored, current).abs() <= SAME_CYCLE_TOLERANCE
        }

    private fun String.toInstantOrNull(): Instant? =
        takeIf { it.isNotBlank() }?.let { runCatching { Instant.parse(it) }.getOrNull() }

    private fun AlertDedupeKey.toAlertStateId(): String =
        listOf(
            providerId.value,
            localAccountId.value,
            windowId.value,
            (resetAt?.toEpochMilli()?.toString()).orEmpty(),
            threshold.toString(),
        ).joinToString(separator = "-")

    private companion object {
        val SAME_CYCLE_TOLERANCE: Duration = Duration.ofMinutes(15)
        val STALE_CYCLE_AGE: Duration = Duration.ofDays(1)
    }
}
