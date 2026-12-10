package io.github.gambantein.whovtmgmt.data.backup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.github.gambantein.whovtmgmt.domain.model.AutoBackupSettings
import io.github.gambantein.whovtmgmt.domain.model.BackupFrequency
import io.github.gambantein.whovtmgmt.domain.model.BackupSchedule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import javax.inject.Inject
import javax.inject.Singleton

/** 自動バックアップの設定と結果（設計書 3.9）。復元では置き換えない（端末ごとの設定） */
@Singleton
class BackupSettingsRepository @Inject constructor(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<AutoBackupSettings> = dataStore.data.map { p ->
        AutoBackupSettings(
            enabled = p[ENABLED] ?: false,
            folderUri = p[FOLDER],
            schedule = BackupSchedule(
                frequency = p[FREQUENCY]?.let { runCatching { BackupFrequency.valueOf(it) }.getOrNull() } ?: BackupFrequency.DAILY,
                minuteOfDay = (p[TIME] ?: 180).coerceIn(0, 24 * 60 - 1),
                daysOfWeek = p[DAYS]?.mapNotNull { runCatching { DayOfWeek.valueOf(it) }.getOrNull() }?.toSet()
                    ?.ifEmpty { null } ?: setOf(DayOfWeek.MONDAY),
                dayOfMonth = (p[DAY_OF_MONTH] ?: 1).coerceIn(1, 31),
            ),
            generations = (p[GENERATIONS] ?: AutoBackupSettings.DEFAULT_GENERATIONS)
                .coerceIn(AutoBackupSettings.MIN_GENERATIONS, AutoBackupSettings.MAX_GENERATIONS),
            lastManualAt = p[LAST_MANUAL],
            lastAutoAt = p[LAST_AUTO_AT],
            lastAutoOk = p[LAST_AUTO_OK],
            lastAutoMessage = p[LAST_AUTO_MESSAGE],
        )
    }

    suspend fun current(): AutoBackupSettings = settings.first()

    suspend fun setEnabled(value: Boolean) = dataStore.edit { it[ENABLED] = value }

    suspend fun setFolder(uri: String) = dataStore.edit { it[FOLDER] = uri }

    suspend fun setSchedule(schedule: BackupSchedule) = dataStore.edit {
        it[FREQUENCY] = schedule.frequency.name
        it[TIME] = schedule.minuteOfDay
        it[DAYS] = schedule.daysOfWeek.ifEmpty { setOf(DayOfWeek.MONDAY) }.map(DayOfWeek::name).toSet()
        it[DAY_OF_MONTH] = schedule.dayOfMonth.coerceIn(1, 31)
    }

    suspend fun setGenerations(value: Int) = dataStore.edit {
        it[GENERATIONS] = value.coerceIn(AutoBackupSettings.MIN_GENERATIONS, AutoBackupSettings.MAX_GENERATIONS)
    }

    suspend fun recordManual(at: Long) = dataStore.edit { it[LAST_MANUAL] = at }

    suspend fun recordAuto(at: Long, ok: Boolean, message: String) = dataStore.edit {
        it[LAST_AUTO_AT] = at
        it[LAST_AUTO_OK] = ok
        it[LAST_AUTO_MESSAGE] = message
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("backup_auto_enabled")
        val FOLDER = stringPreferencesKey("backup_folder_uri")
        val FREQUENCY = stringPreferencesKey("backup_frequency")
        val TIME = intPreferencesKey("backup_time")
        val DAYS = stringSetPreferencesKey("backup_days_of_week")
        val DAY_OF_MONTH = intPreferencesKey("backup_day_of_month")
        val GENERATIONS = intPreferencesKey("backup_generations")
        val LAST_MANUAL = longPreferencesKey("backup_last_manual_at")
        val LAST_AUTO_AT = longPreferencesKey("backup_last_auto_at")
        val LAST_AUTO_OK = booleanPreferencesKey("backup_last_auto_ok")
        val LAST_AUTO_MESSAGE = stringPreferencesKey("backup_last_auto_message")
    }
}
