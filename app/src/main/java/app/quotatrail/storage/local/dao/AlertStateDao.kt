package app.quotatrail.storage.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.quotatrail.storage.local.entity.ALERT_STATES_TABLE_NAME
import app.quotatrail.storage.local.entity.AlertStateEntity

@Dao
interface AlertStateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(alertState: AlertStateEntity)

    @Query(
        "SELECT * FROM " + ALERT_STATES_TABLE_NAME +
            " WHERE provider_id = :providerId" +
            " AND local_account_id = :localAccountId" +
            " AND window_id = :windowId" +
            " AND reset_at = :resetAt" +
            " AND threshold = :threshold" +
            " LIMIT 1",
    )
    suspend fun getByDedupeKey(
        providerId: String,
        localAccountId: String,
        windowId: String,
        resetAt: String,
        threshold: Double,
    ): AlertStateEntity?

    @Query(
        "SELECT * FROM " + ALERT_STATES_TABLE_NAME +
            " WHERE provider_id = :providerId" +
            " AND local_account_id = :localAccountId" +
            " AND window_id = :windowId",
    )
    suspend fun listForWindow(
        providerId: String,
        localAccountId: String,
        windowId: String,
    ): List<AlertStateEntity>

    @Query(
        "DELETE FROM " + ALERT_STATES_TABLE_NAME +
            " WHERE provider_id = :providerId" +
            " AND local_account_id = :localAccountId" +
            " AND window_id = :windowId",
    )
    suspend fun deleteForWindow(
        providerId: String,
        localAccountId: String,
        windowId: String,
    ): Int

    @Query("DELETE FROM " + ALERT_STATES_TABLE_NAME + " WHERE alert_state_id = :alertStateId")
    suspend fun deleteById(alertStateId: String): Int

    @Query(
        "DELETE FROM " + ALERT_STATES_TABLE_NAME +
            " WHERE provider_id = :providerId AND local_account_id = :localAccountId",
    )
    suspend fun deleteForAccount(
        providerId: String,
        localAccountId: String,
    ): Int

    @Query("DELETE FROM " + ALERT_STATES_TABLE_NAME)
    suspend fun deleteAll(): Int
}
