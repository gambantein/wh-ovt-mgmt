package io.github.gambantein.whovtmgmt.data.backup

import android.content.Context
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.gambantein.whovtmgmt.R
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** 自動バックアップの予定を WorkManager に登録する（設計書 3.9） */
@Singleton
class AutoBackupScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: BackupSettingsRepository,
    private val clock: Clock,
) {
    private val workManager get() = WorkManager.getInstance(context)

    /** 設定に合わせて次の予定を登録し直す（OFF・保存先なしなら取り消す） */
    suspend fun reschedule() {
        val s = settings.current()
        if (!s.enabled || s.folderUri == null) {
            workManager.cancelUniqueWork(SCHEDULED_WORK)
            return
        }
        val now = ZonedDateTime.now(clock)
        val next = BackupScheduleCalculator.nextRun(s.schedule, now)
        val request = OneTimeWorkRequestBuilder<AutoBackupWorker>()
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
            .setConstraints(constraints())
            .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniqueWork(SCHEDULED_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    /** 「今すぐ実行」：予定とは別にすぐ1回行う */
    fun runNow() {
        val request = OneTimeWorkRequestBuilder<AutoBackupWorker>()
            .setInputData(workDataOf(AutoBackupWorker.KEY_RUN_NOW to true))
            .build()
        workManager.enqueueUniqueWork(NOW_WORK, ExistingWorkPolicy.KEEP, request)
    }

    private fun constraints() = Constraints.Builder()
        .setRequiresBatteryNotLow(true)
        .setRequiresStorageNotLow(true)
        .build()

    companion object {
        const val SCHEDULED_WORK = "auto_backup"
        const val NOW_WORK = "auto_backup_now"
    }
}

/**
 * 自動バックアップの実行（F18）。
 * 保存先フォルダに whovt-autobackup-yyyyMMdd-HHmmss.zip を作り、世代数を超えた古いものを消す。
 */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun backupManager(): BackupManager
        fun settings(): BackupSettingsRepository
        fun scheduler(): AutoBackupScheduler
        fun clock(): Clock
    }

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, Dependencies::class.java)
        val settings = deps.settings().current()
        val runNow = inputData.getBoolean(KEY_RUN_NOW, false)
        if (!settings.enabled && !runNow) return Result.success()

        val clock = deps.clock()
        val result = runCatching { backupTo(settings.folderUri, settings.generations, deps.backupManager(), clock) }
        val now = clock.millis()
        result.fold(
            onSuccess = { summary ->
                deps.settings().recordAuto(
                    now, ok = true,
                    message = applicationContext.getString(R.string.backup_done, summary.itemCount, summary.photoCount),
                )
            },
            onFailure = { error ->
                // 一時的な失敗かもしれないので、予定の実行は1回だけ再試行する
                if (!runNow && runAttemptCount < 1) return Result.retry()
                deps.settings().recordAuto(now, ok = false, message = failureMessage(error))
            },
        )
        if (!runNow) deps.scheduler().reschedule()
        return Result.success()
    }

    private suspend fun backupTo(folderUri: String?, generations: Int, manager: BackupManager, clock: Clock) =
        run {
            val folder = folderUri?.let { DocumentFile.fromTreeUri(applicationContext, it.toUri()) }
                ?: throw FolderUnavailableException()
            if (!folder.exists() || !folder.canWrite()) throw FolderUnavailableException()
            val name = BackupRetention.autoFileName(ZonedDateTime.now(clock))
            val file = folder.createFile("application/zip", name) ?: throw FolderUnavailableException()
            try {
                val summary = applicationContext.contentResolver.openOutputStream(file.uri)?.use { manager.export(it) }
                    ?: throw FolderUnavailableException()
                // 世代管理：自動バックアップのファイルだけを、新しい順に世代数まで残す
                val files = folder.listFiles()
                val names = files.mapNotNull { it.name }
                val delete = BackupRetention.toDelete(names, generations).toSet()
                files.filter { it.name in delete }.forEach { it.delete() }
                summary
            } catch (e: Exception) {
                file.delete()
                throw e
            }
        }

    private fun failureMessage(error: Throwable): String = applicationContext.getString(
        if (error is FolderUnavailableException) R.string.auto_backup_folder_unavailable else R.string.auto_backup_failed,
    )

    class FolderUnavailableException : Exception()

    companion object {
        const val KEY_RUN_NOW = "run_now"
    }
}
