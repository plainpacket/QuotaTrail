package app.quotatrail.storage.preferences

import androidx.datastore.preferences.preferencesDataStoreFile
import app.quotatrail.domain.settings.RetentionPreference
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Robolectric SDK 36 currently requires Java 21, while this project is pinned to Java 17.
@Config(sdk = [35])
class RetentionPreferencesTest {
    @Test
    fun `retention is fixed at seven days`() = runTest {
        val preferences = preferences("retention-default-test.preferences_pb")

        assertEquals(RetentionPreference.SevenDays, preferences.retentionPreference())
    }

    @Test
    fun `a longer retention saved by an older version is ignored`() = runTest {
        val preferences = preferences("retention-persisted-test.preferences_pb")
        preferences.updateRetentionPreference(RetentionPreference.Forever)

        assertEquals(RetentionPreference.SevenDays, preferences.retentionPreference())
    }

    private fun preferences(fileName: String): RetentionPreferences =
        RetentionPreferences.create(
            file = RuntimeEnvironment.getApplication()
                .preferencesDataStoreFile(fileName),
        )
}
