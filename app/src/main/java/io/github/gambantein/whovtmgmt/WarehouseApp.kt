package io.github.gambantein.whovtmgmt

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.github.gambantein.whovtmgmt.data.ItemRepository
import io.github.gambantein.whovtmgmt.data.backup.AutoBackupScheduler
import io.github.gambantein.whovtmgmt.data.crash.CrashLog
import io.github.gambantein.whovtmgmt.data.photo.PhotoStorage
import io.github.gambantein.whovtmgmt.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class WarehouseApp : Application() {
    @Inject lateinit var itemRepository: ItemRepository
    @Inject lateinit var photoStorage: PhotoStorage
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope
    @Inject lateinit var autoBackupScheduler: AutoBackupScheduler
    @Inject lateinit var crashLog: CrashLog

    override fun onCreate() {
        super.onCreate()
        // 異常終了したときに記録を残す（次の起動時に案内する）
        crashLog.install()
        // 設計書 3.4: 起動時に撮影の残骸と、DB に紐づかない写真を消す
        val startedAt = System.currentTimeMillis()
        appScope.launch {
            runCatching { photoStorage.cleanup(itemRepository.allPhotoPaths(), olderThan = startedAt) }
        }
        // 設計書 3.9: 自動バックアップの次の予定を登録し直す（設定の変更・アプリの更新に追従）
        appScope.launch { runCatching { autoBackupScheduler.reschedule() } }
    }
}
