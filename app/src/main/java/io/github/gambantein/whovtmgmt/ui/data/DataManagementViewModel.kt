package io.github.gambantein.whovtmgmt.ui.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.gambantein.whovtmgmt.data.ItemRepository
import io.github.gambantein.whovtmgmt.data.backup.AutoBackupScheduler
import io.github.gambantein.whovtmgmt.data.backup.BackupException
import io.github.gambantein.whovtmgmt.data.backup.BackupManager
import io.github.gambantein.whovtmgmt.data.backup.BackupRetention
import io.github.gambantein.whovtmgmt.data.backup.BackupScheduleCalculator
import io.github.gambantein.whovtmgmt.data.backup.BackupSettingsRepository
import io.github.gambantein.whovtmgmt.domain.model.AutoBackupSettings
import io.github.gambantein.whovtmgmt.domain.model.BackupFrequency
import io.github.gambantein.whovtmgmt.domain.model.BackupManifest
import io.github.gambantein.whovtmgmt.domain.model.BackupSchedule
import io.github.gambantein.whovtmgmt.domain.model.BackupSummary
import io.github.gambantein.whovtmgmt.domain.model.RestoreSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.DayOfWeek
import java.time.ZonedDateTime
import javax.inject.Inject

enum class Busy { BACKUP, RESTORE, CSV }

data class PendingRestore(val uri: Uri, val manifest: BackupManifest)

data class DataUiState(
    val itemCount: Int = 0,
    val photoCount: Int = 0,
    val settings: AutoBackupSettings = AutoBackupSettings(),
    val folderName: String? = null,
    val nextRun: ZonedDateTime? = null,
    val busy: Busy? = null,
    val pendingRestore: PendingRestore? = null,
)

sealed interface DataEvent {
    data class BackupDone(val summary: BackupSummary) : DataEvent
    data class RestoreDone(val summary: RestoreSummary) : DataEvent
    data class CsvDone(val count: Int) : DataEvent
    data class Failed(val reason: BackupException.Reason?) : DataEvent
    data object FolderNotWritable : DataEvent
    data object RunNowStarted : DataEvent
}

/** SC-11 データの管理（設計書 5.8） */
@HiltViewModel
class DataManagementViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    itemRepository: ItemRepository,
    private val backupManager: BackupManager,
    private val settingsRepository: BackupSettingsRepository,
    private val scheduler: AutoBackupScheduler,
    private val clock: Clock,
) : ViewModel() {

    private val busy = MutableStateFlow<Busy?>(null)
    private val pendingRestore = MutableStateFlow<PendingRestore?>(null)
    private val _events = Channel<DataEvent>(Channel.BUFFERED)
    val events: Flow<DataEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<DataUiState> = combine(
        itemRepository.observeAll(),
        settingsRepository.settings,
        busy,
        pendingRestore,
    ) { items, settings, busy, pending ->
        DataUiState(
            itemCount = items.size,
            photoCount = items.count { it.photoPath != null },
            settings = settings,
            folderName = settings.folderUri?.let(::folderName),
            nextRun = if (settings.enabled && settings.folderUri != null) {
                BackupScheduleCalculator.nextRun(settings.schedule, ZonedDateTime.now(clock))
            } else {
                null
            },
            busy = busy,
            pendingRestore = pending,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DataUiState())

    fun suggestedBackupName(): String = BackupRetention.manualFileName(ZonedDateTime.now(clock))

    fun suggestedCsvName(): String = BackupRetention.csvFileName(ZonedDateTime.now(clock))

    // ---------- 手動バックアップ・復元・CSV ----------

    fun backup(uri: Uri) = runBusy(Busy.BACKUP) {
        val summary = context.contentResolver.openOutputStream(uri)?.use { backupManager.export(it) }
            ?: error("cannot open $uri")
        settingsRepository.recordManual(clock.millis())
        DataEvent.BackupDone(summary)
    }

    /** 選んだファイルの manifest.json を読み、確認ダイアログを出す */
    fun inspectRestore(uri: Uri) = runBusy(Busy.RESTORE) {
        val manifest = context.contentResolver.openInputStream(uri)?.use { backupManager.readManifest(it) }
            ?: error("cannot open $uri")
        pendingRestore.value = PendingRestore(uri, manifest)
        null
    }

    fun cancelRestore() {
        pendingRestore.value = null
    }

    fun confirmRestore() {
        val pending = pendingRestore.value ?: return
        pendingRestore.value = null
        runBusy(Busy.RESTORE) {
            val summary = context.contentResolver.openInputStream(pending.uri)?.use { backupManager.restore(it) }
                ?: error("cannot open ${pending.uri}")
            DataEvent.RestoreDone(summary)
        }
    }

    fun exportCsv(uri: Uri) = runBusy(Busy.CSV) {
        val count = context.contentResolver.openOutputStream(uri)?.use { backupManager.exportCsv(it) }
            ?: error("cannot open $uri")
        DataEvent.CsvDone(count)
    }

    private fun runBusy(kind: Busy, block: suspend () -> DataEvent?) {
        if (busy.value != null) return
        busy.value = kind
        viewModelScope.launch {
            val event = try {
                block()
            } catch (e: BackupException) {
                DataEvent.Failed(e.reason)
            } catch (e: Exception) {
                DataEvent.Failed(null)
            } finally {
                busy.value = null
            }
            event?.let { _events.trySend(it) }
        }
    }

    // ---------- 自動バックアップ ----------

    /** ON にするとき保存先がなければ、先にフォルダを選んでもらう（戻り値 false） */
    fun setEnabled(enabled: Boolean): Boolean {
        if (enabled && uiState.value.settings.folderUri == null) return false
        updateAndReschedule { settingsRepository.setEnabled(enabled) }
        return true
    }

    /** フォルダを選んだ：永続的な読み書きの許可を取り、書けるか確かめる */
    fun onFolderPicked(uri: Uri, enableAfter: Boolean) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                    DocumentFile.fromTreeUri(context, uri)?.canWrite() == true
                }.getOrDefault(false)
            }
            if (!ok) {
                _events.trySend(DataEvent.FolderNotWritable)
                return@launch
            }
            settingsRepository.setFolder(uri.toString())
            if (enableAfter) settingsRepository.setEnabled(true)
            scheduler.reschedule()
        }
    }

    fun setFrequency(frequency: BackupFrequency) = updateSchedule { it.copy(frequency = frequency) }

    fun setTime(minuteOfDay: Int) = updateSchedule { it.copy(minuteOfDay = minuteOfDay) }

    /** 曜日は1つ以上残す */
    fun toggleDay(day: DayOfWeek) = updateSchedule {
        val days = if (day in it.daysOfWeek) it.daysOfWeek - day else it.daysOfWeek + day
        it.copy(daysOfWeek = days.ifEmpty { it.daysOfWeek })
    }

    fun setDayOfMonth(day: Int) = updateSchedule { it.copy(dayOfMonth = day.coerceIn(1, 31)) }

    fun changeGenerations(delta: Int) = updateAndReschedule {
        settingsRepository.setGenerations(uiState.value.settings.generations + delta)
    }

    fun runNow() {
        scheduler.runNow()
        _events.trySend(DataEvent.RunNowStarted)
    }

    private fun updateSchedule(transform: (BackupSchedule) -> BackupSchedule) = updateAndReschedule {
        settingsRepository.setSchedule(transform(settingsRepository.current().schedule))
    }

    private fun updateAndReschedule(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
            scheduler.reschedule()
        }
    }

    private fun folderName(uri: String): String? =
        runCatching { DocumentFile.fromTreeUri(context, uri.toUri())?.name }.getOrNull() ?: uri.substringAfterLast("%3A").ifBlank { null }
}
