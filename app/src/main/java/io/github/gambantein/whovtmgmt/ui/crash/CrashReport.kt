package io.github.gambantein.whovtmgmt.ui.crash

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gambantein.whovtmgmt.R
import io.github.gambantein.whovtmgmt.data.crash.CrashLog
import io.github.gambantein.whovtmgmt.ui.theme.AppColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class CrashReportState(
    /** 前回の異常終了をまだ案内していない */
    val showPrompt: Boolean = false,
    val lastCrashAt: Long? = null,
    val problemCount: Int = 0,
) {
    val hasRecords: Boolean get() = lastCrashAt != null || problemCount > 0
}

/** エラーの記録の表示と送信（設計書 8.1） */
@HiltViewModel
class CrashReportViewModel @Inject constructor(private val crashLog: CrashLog) : ViewModel() {
    private val _state = MutableStateFlow(read())
    val state: StateFlow<CrashReportState> = _state.asStateFlow()

    private fun read() = CrashReportState(
        showPrompt = crashLog.hasUnseenCrash(),
        lastCrashAt = crashLog.lastCrashAt(),
        problemCount = crashLog.problemCount(),
    )

    /** 画面を開くたびに読み直す（ほかの画面で記録が増えていることがある） */
    fun refresh() {
        _state.value = read().copy(showPrompt = _state.value.showPrompt && crashLog.hasUnseenCrash())
    }

    fun dismissPrompt() {
        crashLog.markCrashSeen()
        _state.value = _state.value.copy(showPrompt = false)
    }

    fun reportText(): String? = crashLog.reportText()

    fun clear() {
        crashLog.clear()
        _state.value = read()
    }
}

/** 記録をメール・チャットなどで送る（Android の共有画面を開く） */
fun shareReport(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.crash_share_subject))
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(
        Intent.createChooser(send, context.getString(R.string.crash_send)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

/** 起動したとき、前回異常終了していたら記録を送るよう案内する */
@Composable
fun CrashReportPrompt(viewModel: CrashReportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    if (!state.showPrompt) return
    AlertDialog(
        onDismissRequest = viewModel::dismissPrompt,
        icon = { Icon(Icons.Filled.ReportProblem, null, tint = AppColors.Danger) },
        title = { Text(stringResource(R.string.crash_prompt_title)) },
        text = { Text(stringResource(R.string.crash_prompt_message)) },
        confirmButton = {
            Button(onClick = {
                viewModel.reportText()?.let { shareReport(context, it) }
                viewModel.dismissPrompt()
            }) { Text(stringResource(R.string.crash_send)) }
        },
        dismissButton = { TextButton(onClick = viewModel::dismissPrompt) { Text(stringResource(R.string.crash_later)) } },
    )
}

private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")

/** データの管理（SC-11）の「エラーの記録」 */
@Composable
fun ErrorLogSection(onCleared: () -> Unit, viewModel: CrashReportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { viewModel.refresh() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.section_error_log), style = MaterialTheme.typography.titleMedium)
        if (!state.hasRecords) {
            Text(stringResource(R.string.error_log_none), style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub)
            return@Column
        }
        state.lastCrashAt?.let {
            Text(
                stringResource(R.string.error_log_crash, TIME.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (state.problemCount > 0) {
            Text(stringResource(R.string.error_log_problems, state.problemCount), style = MaterialTheme.typography.bodyMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { viewModel.reportText()?.let { shareReport(context, it) } },
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.crash_send))
            }
            OutlinedButton(
                onClick = {
                    viewModel.clear()
                    onCleared()
                },
                modifier = Modifier.weight(1f).height(48.dp),
            ) { Text(stringResource(R.string.error_log_clear)) }
        }
        Text(stringResource(R.string.error_log_desc), style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub)
    }
}
