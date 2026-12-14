package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "alvorada_prefs")

data class UserPreferences(
    val defaultWindowMinutes: Int = 30,
    val gentleSnoozeMinutes: Int = 5,
    val overrideSystemAlarmVolume: Boolean = true,
    val restoreSystemVolumeAfterWake: Boolean = true,
    val smartwatchSyncEnabled: Boolean = true,
    val preferredWatchAddress: String = "",
    val preferredWatchName: String = "",
    val seededInitialAlarms: Boolean = false
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val DEFAULT_WINDOW_MINUTES = intPreferencesKey("default_window_minutes")
        val GENTLE_SNOOZE_MINUTES = intPreferencesKey("gentle_snooze_minutes")
        val OVERRIDE_SYSTEM_ALARM_VOLUME = booleanPreferencesKey("override_system_alarm_volume")
        val RESTORE_SYSTEM_VOLUME_AFTER_WAKE = booleanPreferencesKey("restore_system_volume_after_wake")
        val SMARTWATCH_SYNC_ENABLED = booleanPreferencesKey("smartwatch_sync_enabled")
        val PREFERRED_WATCH_ADDRESS = stringPreferencesKey("preferred_watch_address")
        val PREFERRED_WATCH_NAME = stringPreferencesKey("preferred_watch_name")
        val SEEDED_INITIAL_ALARMS = booleanPreferencesKey("seeded_initial_alarms")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            defaultWindowMinutes = prefs[Keys.DEFAULT_WINDOW_MINUTES] ?: 30,
            gentleSnoozeMinutes = prefs[Keys.GENTLE_SNOOZE_MINUTES] ?: 5,
            overrideSystemAlarmVolume = prefs[Keys.OVERRIDE_SYSTEM_ALARM_VOLUME] ?: true,
            restoreSystemVolumeAfterWake = prefs[Keys.RESTORE_SYSTEM_VOLUME_AFTER_WAKE] ?: true,
            smartwatchSyncEnabled = prefs[Keys.SMARTWATCH_SYNC_ENABLED] ?: true,
            preferredWatchAddress = prefs[Keys.PREFERRED_WATCH_ADDRESS] ?: "",
            preferredWatchName = prefs[Keys.PREFERRED_WATCH_NAME] ?: "",
            seededInitialAlarms = prefs[Keys.SEEDED_INITIAL_ALARMS] ?: false
        )
    }

    suspend fun setDefaultWindowMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_WINDOW_MINUTES] = minutes.coerceIn(10, 60) }
    }

    suspend fun setGentleSnoozeMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.GENTLE_SNOOZE_MINUTES] = minutes.coerceIn(3, 15) }
    }

    suspend fun setOverrideSystemAlarmVolume(enabled: Boolean) {
        context.dataStore.edit { it[Keys.OVERRIDE_SYSTEM_ALARM_VOLUME] = enabled }
    }

    suspend fun setRestoreSystemVolumeAfterWake(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RESTORE_SYSTEM_VOLUME_AFTER_WAKE] = enabled }
    }

    suspend fun setSmartwatchSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SMARTWATCH_SYNC_ENABLED] = enabled }
    }

    suspend fun setPreferredWatch(address: String, name: String) {
        context.dataStore.edit {
            it[Keys.PREFERRED_WATCH_ADDRESS] = address
            it[Keys.PREFERRED_WATCH_NAME] = name
        }
    }

    suspend fun markInitialAlarmsSeeded() {
        context.dataStore.edit { it[Keys.SEEDED_INITIAL_ALARMS] = true }
    }
}
