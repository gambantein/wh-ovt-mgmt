package io.github.gambantein.whovtmgmt.data.crash

import android.content.Context
import android.os.Build
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.gambantein.whovtmgmt.BuildConfig
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * エラーの記録（設計書 8.1）。Android Studio のない現場の端末でも原因を調べられるようにする。
 * - 異常終了：最後の1件を `crash/last_crash.txt` に残す。次の起動時に案内する。
 * - そのほかの問題（カメラを起動できなかった など、落ちずに済んだもの）：最新20件を `crash/problems.txt` に残す。
 * 記録に入るのはエラーの内容（スタックトレース）と端末・アプリの版だけで、品物のデータは入れない。
 */
@Singleton
class CrashLog @Inject constructor(
    @ApplicationContext context: Context,
    private val clock: Clock,
) {
    private val dir = File(context.filesDir, DIR)
    private val crashFile = File(dir, "last_crash.txt")
    private val problemsFile = File(dir, "problems.txt")
    private val seenMarker = File(dir, "crash_seen")

    /** アプリの起動時に1回呼ぶ。落ちたときに記録を書いてから、元の処理（OS の「停止しました」）に渡す */
    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { recordCrash(thread.name, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    @Synchronized
    fun recordCrash(threadName: String, error: Throwable) {
        dir.mkdirs()
        crashFile.writeText(entry("異常終了", "スレッド: $threadName", error))
        seenMarker.delete()
    }

    /** 落ちずに済んだ問題を残す（最新20件・64KB まで） */
    @Synchronized
    fun recordProblem(what: String, error: Throwable) {
        runCatching {
            dir.mkdirs()
            val old = if (problemsFile.exists()) problemsFile.readText().split(SEPARATOR).filter { it.isNotBlank() } else emptyList()
            val entries = (old + entry("問題", what, error)).takeLast(MAX_PROBLEMS)
            var text = entries.joinToString(SEPARATOR)
            while (text.length > MAX_PROBLEMS_CHARS && text.contains(SEPARATOR)) text = text.substringAfter(SEPARATOR)
            problemsFile.writeText(text)
        }
    }

    /** まだ案内していない異常終了があるか */
    fun hasUnseenCrash(): Boolean = crashFile.exists() && !seenMarker.exists()

    fun markCrashSeen() {
        runCatching {
            dir.mkdirs()
            seenMarker.createNewFile()
        }
    }

    /** 最後に異常終了した日時（なければ null） */
    fun lastCrashAt(): Long? = crashFile.takeIf { it.exists() }?.lastModified()

    fun problemCount(): Int =
        if (problemsFile.exists()) problemsFile.readText().split(SEPARATOR).count { it.isNotBlank() } else 0

    /** 送る文面。記録がなければ null */
    fun reportText(): String? {
        val crash = crashFile.takeIf { it.exists() }?.readText()
        val problems = problemsFile.takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
        if (crash == null && problems == null) return null
        return buildString {
            appendLine("倉庫在庫管理 エラーの記録")
            appendLine("アプリ: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("端末: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine()
            if (crash != null) {
                appendLine("■ 前回の異常終了")
                appendLine(crash)
            }
            if (problems != null) {
                appendLine("■ そのほかの問題（新しいものが下）")
                append(problems)
            }
        }
    }

    fun clear() {
        crashFile.delete()
        problemsFile.delete()
        seenMarker.delete()
    }

    private fun entry(kind: String, what: String, error: Throwable): String = buildString {
        appendLine("[$kind] ${TIME.format(Instant.now(clock).atZone(ZoneId.systemDefault()))}")
        appendLine(what)
        appendLine("アプリ: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) / 端末: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}")
        append(error.stackTraceToString().take(MAX_TRACE_CHARS))
    }

    companion object {
        const val DIR = "crash"
        private const val SEPARATOR = "\n----\n"
        private const val MAX_PROBLEMS = 20
        private const val MAX_PROBLEMS_CHARS = 64 * 1024
        private const val MAX_TRACE_CHARS = 16 * 1024
        private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss")
    }
}

/** 画面（Composable）から CrashLog を使うための入口 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface CrashLogEntryPoint {
    fun crashLog(): CrashLog
}

fun crashLogOf(context: Context): CrashLog =
    EntryPointAccessors.fromApplication(context.applicationContext, CrashLogEntryPoint::class.java).crashLog()
