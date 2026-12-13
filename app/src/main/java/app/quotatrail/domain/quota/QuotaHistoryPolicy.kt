package app.quotatrail.domain.quota

import java.time.Duration
import java.time.Instant

/**
 * Local quota history rules shared by storage, cleanup and the history chart.
 *
 * Every successful check is recorded, but at most one point per account is kept in each
 * [RECORDING_SLOT]: a later check in the same slot replaces the earlier one, so repeated taps do
 * not flood the chart. Records older than [RETENTION] are deleted to keep the database small.
 */
object QuotaHistoryPolicy {
    val RECORDING_SLOT: Duration = Duration.ofSeconds(20)
    val RETENTION: Duration = Duration.ofDays(7)

    fun recordingSlot(fetchedAt: Instant): Long =
        Math.floorDiv(fetchedAt.toEpochMilli(), RECORDING_SLOT.toMillis())

    /** Storage key that makes two snapshots of one account in the same slot replace each other. */
    fun slotSnapshotId(providerId: String, localAccountId: String, fetchedAt: Instant): String =
        "$providerId:$localAccountId:slot:${recordingSlot(fetchedAt)}"

    fun retentionCutoff(now: Instant): Instant = now.minus(RETENTION)
}
