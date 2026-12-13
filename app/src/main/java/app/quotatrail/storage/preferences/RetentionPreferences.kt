package app.quotatrail.storage.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.quotatrail.domain.settings.RetentionPreference
import app.quotatrail.domain.settings.RetentionPreferenceStore
import java.io.File

class RetentionPreferences(
    private val dataStore: DataStore<Preferences>,
) : RetentionPreferenceStore {
    // History retention is fixed at seven days (QuotaHistoryPolicy.RETENTION); a value saved by an
    // older version is ignored so the settings screen and the cleanup always agree.
    override suspend fun retentionPreference(): RetentionPreference = RetentionPreference.SevenDays

    override suspend fun updateRetentionPreference(preference: RetentionPreference) {
        dataStore.edit { preferences ->
            preferences[Keys.RETENTION_PREFERENCE] = preference.name
        }
    }

    companion object {
        fun create(file: File): RetentionPreferences =
            RetentionPreferences(
                PreferenceDataStoreFactory.create(
                    produceFile = { file },
                ),
            )
    }

    object Keys {
        val RETENTION_PREFERENCE = stringPreferencesKey("retention_preference")
    }
}
