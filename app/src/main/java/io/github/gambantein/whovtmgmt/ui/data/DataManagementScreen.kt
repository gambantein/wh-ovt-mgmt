package io.github.gambantein.whovtmgmt.ui.data

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import io.github.gambantein.whovtmgmt.R
import io.github.gambantein.whovtmgmt.ui.crash.ErrorLogSection
import kotlinx.coroutines.launch
import io.github.gambantein.whovtmgmt.data.backup.BackupException
import io.github.gambantein.whovtmgmt.domain.model.AutoBackupSettings
import io.github.gambantein.whovtmgmt.domain.model.BackupFrequency
import io.github.gambantein.whovtmgmt.ui.theme.AppColors
import java.time.DayOfWeek
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")

private fun Long.displayDateTime(): String = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).format(DATE_TIME)

private fun ZonedDateTime.display(): String = format(DATE_TIME)

/** 月曜始まりの曜日（日本語の短い表記） */
private val WEEK = listOf(
    DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY,
)

/** SC-11 データの管理（設計書 5.8） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataManagementScreen(viewModel: DataManagementViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var enableAfterPick by remember { mutableStateOf(false) }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(viewModel::backup)
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::inspectRestore)
    }
    val createCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(viewModel::exportCsv)
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.onFolderPicked(uri, enableAfterPick)
        enableAfterPick = false
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val text = when (event) {
                is DataEvent.BackupDone -> resources.getString(R.string.backup_done, event.summary.itemCount, event.summary.photoCount)
                is DataEvent.RestoreDone -> if (event.summary.missingPhotoCount > 0) {
                    resources.getString(R.string.restore_done_missing, event.summary.itemCount, event.summary.missingPhotoCount)
                } else {
                    resources.getString(R.string.restore_done, event.summary.itemCount)
                }
                is DataEvent.CsvDone -> resources.getString(R.string.csv_done, event.count)
                is DataEvent.Failed -> resources.getString(
                    when (event.reason) {
                        BackupException.Reason.NOT_BACKUP -> R.string.error_not_backup
                        BackupException.Reason.TOO_NEW -> R.string.error_too_new
                        BackupException.Reason.BROKEN -> R.string.error_broken
                        null -> R.string.error_io
                    },
                )
                DataEvent.FolderNotWritable -> resources.getString(R.string.auto_folder_not_writable)
                DataEvent.RunNowStarted -> resources.getString(R.string.auto_run_now_started)
            }
            snackbar.showSnackbar(text, duration = SnackbarDuration.Long)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.data_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_cd)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.data_summary, state.itemCount, state.photoCount),
                style = MaterialTheme.typography.titleMedium,
            )

            // ---- バックアップ・復元 ----
            Section(stringResource(R.string.section_backup)) {
                Text(
                    state.settings.lastManualAt?.let { stringResource(R.string.last_backup, it.displayDateTime()) }
                        ?: stringResource(R.string.last_backup_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.Sub,
                )
                ActionButton(Icons.Filled.Backup, stringResource(R.string.backup_create), stringResource(R.string.backup_create_desc), primary = true) {
                    createBackup.launch(viewModel.suggestedBackupName())
                }
                ActionButton(Icons.Filled.Restore, stringResource(R.string.restore), stringResource(R.string.restore_desc)) {
                    openBackup.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed"))
                }
            }

            // ---- CSV ----
            Section(stringResource(R.string.section_csv)) {
                ActionButton(Icons.Filled.TableChart, stringResource(R.string.csv_export), stringResource(R.string.csv_desc)) {
                    createCsv.launch(viewModel.suggestedCsvName())
                }
            }

            // ---- 自動バックアップ ----
            AutoBackupSection(
                settings = state.settings,
                folderName = state.folderName,
                nextRun = state.nextRun,
                onEnabled = { on ->
                    if (!viewModel.setEnabled(on)) {
                        enableAfterPick = true
                        pickFolder.launch(null)
                    }
                },
                onPickFolder = { pickFolder.launch(null) },
                onFrequency = viewModel::setFrequency,
                onToggleDay = viewModel::toggleDay,
                onDayOfMonth = viewModel::setDayOfMonth,
                onTime = viewModel::setTime,
                onGenerations = viewModel::changeGenerations,
                onRunNow = viewModel::runNow,
            )
            // エラーの記録（異常終了・カメラを起動できなかった など）を担当者に送る
            HorizontalDivider(color = AppColors.Line)
            ErrorLogSection(onCleared = { scope.launch { snackbar.showSnackbar(resources.getString(R.string.error_log_cleared)) } })
        }
    }

    state.pendingRestore?.let { pending ->
        val created = runCatching { OffsetDateTime.parse(pending.manifest.createdAt).atZoneSameInstant(ZoneId.systemDefault()).display() }
            .getOrDefault(pending.manifest.createdAt)
        AlertDialog(
            onDismissRequest = viewModel::cancelRestore,
            icon = { Icon(Icons.Filled.Restore, null) },
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.restore_confirm_message,
                        created,
                        pending.manifest.itemCount,
                        pending.manifest.photoCount,
                        state.itemCount,
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmRestore,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = AppColors.Danger),
                ) { Text(stringResource(R.string.restore_confirm)) }
            },
            dismissButton = { TextButton(onClick = viewModel::cancelRestore) { Text(stringResource(R.string.cancel)) } },
        )
    }

    // 処理中は他の操作をできないようにする
    state.busy?.let { busy ->
        Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(32.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(
                        stringResource(
                            when (busy) {
                                Busy.BACKUP -> R.string.processing_backup
                                Busy.RESTORE -> R.string.processing_restore
                                Busy.CSV -> R.string.processing_csv
                            },
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = AppColors.Line)
        Text(title, style = MaterialTheme.typography.titleMedium, color = AppColors.DarkSurface)
        content()
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, description: String, primary: Boolean = false, onClick: () -> Unit) {
    Column {
        if (primary) {
            Button(onClick = onClick, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Icon(icon, null)
                Spacer(Modifier.width(8.dp))
                Text(label)
            }
        } else {
            OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Icon(icon, null)
                Spacer(Modifier.width(8.dp))
                Text(label)
            }
        }
        Text(description, style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub, modifier = Modifier.padding(top = 4.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutoBackupSection(
    settings: AutoBackupSettings,
    folderName: String?,
    nextRun: ZonedDateTime?,
    onEnabled: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onFrequency: (BackupFrequency) -> Unit,
    onToggleDay: (DayOfWeek) -> Unit,
    onDayOfMonth: (Int) -> Unit,
    onTime: (Int) -> Unit,
    onGenerations: (Int) -> Unit,
    onRunNow: () -> Unit,
) {
    var timeDialog by remember { mutableStateOf(false) }
    var dayMenu by remember { mutableStateOf(false) }
    val schedule = settings.schedule

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider(color = AppColors.Line)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.section_auto), style = MaterialTheme.typography.titleMedium, color = AppColors.DarkSurface, modifier = Modifier.weight(1f))
            Switch(checked = settings.enabled, onCheckedChange = onEnabled)
        }
        LabeledRow(stringResource(R.string.auto_folder)) {
            Text(folderName ?: stringResource(R.string.auto_folder_none), modifier = Modifier.weight(1f), color = if (folderName == null) AppColors.Sub else AppColors.Text)
            TextButton(onClick = onPickFolder) {
                Icon(Icons.Filled.FolderOpen, null)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.auto_folder_choose))
            }
        }
        LabeledRow(stringResource(R.string.auto_frequency)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    BackupFrequency.DAILY to R.string.freq_daily,
                    BackupFrequency.WEEKLY to R.string.freq_weekly,
                    BackupFrequency.MONTHLY to R.string.freq_monthly,
                ).forEach { (f, label) ->
                    FilterChip(selected = schedule.frequency == f, onClick = { onFrequency(f) }, label = { Text(stringResource(label)) })
                }
            }
        }
        when (schedule.frequency) {
            BackupFrequency.WEEKLY -> LabeledRow(stringResource(R.string.auto_days)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WEEK.forEach { day ->
                        FilterChip(
                            selected = day in schedule.daysOfWeek,
                            onClick = { onToggleDay(day) },
                            label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.JAPANESE)) },
                        )
                    }
                }
            }
            BackupFrequency.MONTHLY -> LabeledRow(stringResource(R.string.auto_day_of_month)) {
                Box {
                    OutlinedButton(onClick = { dayMenu = true }) { Text(dayLabel(schedule.dayOfMonth)) }
                    DropdownMenu(expanded = dayMenu, onDismissRequest = { dayMenu = false }) {
                        (1..31).forEach { day ->
                            DropdownMenuItem(text = { Text(dayLabel(day)) }, onClick = {
                                onDayOfMonth(day)
                                dayMenu = false
                            })
                        }
                    }
                }
            }
            BackupFrequency.DAILY -> Unit
        }
        LabeledRow(stringResource(R.string.auto_time)) {
            OutlinedButton(onClick = { timeDialog = true }) {
                Text("%02d:%02d".format(schedule.minuteOfDay / 60, schedule.minuteOfDay % 60))
            }
        }
        LabeledRow(stringResource(R.string.auto_generations)) {
            IconButton(
                onClick = { onGenerations(-1) },
                enabled = settings.generations > AutoBackupSettings.MIN_GENERATIONS,
            ) { Icon(Icons.Filled.RemoveCircleOutline, stringResource(R.string.generations_minus_cd), tint = AppColors.Main) }
            Text(settings.generations.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(
                onClick = { onGenerations(1) },
                enabled = settings.generations < AutoBackupSettings.MAX_GENERATIONS,
            ) { Icon(Icons.Filled.AddCircleOutline, stringResource(R.string.generations_plus_cd), tint = AppColors.Main) }
        }
        nextRun?.let { Text(stringResource(R.string.auto_next, it.display()), style = MaterialTheme.typography.bodyLarge) }
        settings.lastAutoAt?.let { at ->
            val ok = settings.lastAutoOk == true
            Text(
                stringResource(R.string.auto_last, at.displayDateTime(), stringResource(if (ok) R.string.auto_last_ok else R.string.auto_last_ng)),
                color = if (ok) AppColors.Main else AppColors.Danger,
                fontWeight = FontWeight.Bold,
            )
            settings.lastAutoMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = if (ok) AppColors.Sub else AppColors.Danger) }
        }
        Text(stringResource(R.string.auto_time_note), style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub)
        OutlinedButton(
            onClick = onRunNow,
            enabled = settings.folderUri != null,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text(stringResource(R.string.auto_run_now)) }
    }

    if (timeDialog) {
        val pickerState = rememberTimePickerState(
            initialHour = schedule.minuteOfDay / 60,
            initialMinute = schedule.minuteOfDay % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { timeDialog = false },
            title = { Text(stringResource(R.string.auto_time)) },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(onClick = {
                    onTime(pickerState.hour * 60 + pickerState.minute)
                    timeDialog = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { timeDialog = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun dayLabel(day: Int): String =
    if (day == 31) stringResource(R.string.day_of_month_last) else stringResource(R.string.day_of_month_n, day)

@Composable
private fun LabeledRow(label: String, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub, modifier = Modifier.width(72.dp))
        content()
    }
}
