package io.github.gambantein.whovtmgmt.domain.model

import java.time.DayOfWeek

/** 自動バックアップの間隔（設計書 3.9） */
enum class BackupFrequency { DAILY, WEEKLY, MONTHLY }

data class BackupSchedule(
    val frequency: BackupFrequency = BackupFrequency.DAILY,
    /** 0:00 からの分 */
    val minuteOfDay: Int = 3 * 60,
    /** 毎週のときの曜日（1つ以上） */
    val daysOfWeek: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY),
    /** 毎月のときの日にち（1〜31。その月にない日は月末） */
    val dayOfMonth: Int = 1,
)

data class AutoBackupSettings(
    val enabled: Boolean = false,
    val folderUri: String? = null,
    val schedule: BackupSchedule = BackupSchedule(),
    val generations: Int = DEFAULT_GENERATIONS,
    val lastManualAt: Long? = null,
    val lastAutoAt: Long? = null,
    val lastAutoOk: Boolean? = null,
    val lastAutoMessage: String? = null,
) {
    companion object {
        const val DEFAULT_GENERATIONS = 7
        const val MIN_GENERATIONS = 1
        const val MAX_GENERATIONS = 30
    }
}

/** バックアップファイルの manifest.json（設計書 3.7） */
data class BackupManifest(
    val formatVersion: Int,
    val createdAt: String,
    val appVersionCode: Long,
    val itemCount: Int,
    val barcodeMasterCount: Int,
    val photoCount: Int,
)

data class BackupSummary(val itemCount: Int, val photoCount: Int)

data class RestoreSummary(val itemCount: Int, val barcodeMasterCount: Int, val photoCount: Int, val missingPhotoCount: Int)
