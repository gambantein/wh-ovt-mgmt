package io.github.gambantein.whovtmgmt.data.crash

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** エラーの記録（設計書 8.1） */
@RunWith(RobolectricTestRunner::class)
class CrashLogTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val log = CrashLog(context, Clock.fixed(Instant.parse("2026-12-11T10:28:58Z"), ZoneId.of("Asia/Tokyo")))

    @Before fun setUp() {
        File(context.filesDir, CrashLog.DIR).deleteRecursively()
    }

    @Test fun crashIsRecordedAndPromptedOnce() {
        assertThat(log.hasUnseenCrash()).isFalse()
        assertThat(log.reportText()).isNull()

        log.recordCrash("main", NullPointerException("barcode scanner was null"))
        assertThat(log.hasUnseenCrash()).isTrue()
        assertThat(log.lastCrashAt()).isNotNull()
        val text = log.reportText()!!
        assertThat(text).contains("前回の異常終了")
        assertThat(text).contains("スレッド: main")
        assertThat(text).contains("java.lang.NullPointerException: barcode scanner was null")
        assertThat(text).contains("CrashLogTest") // スタックトレース
        assertThat(text).contains("Android")

        log.markCrashSeen()
        assertThat(log.hasUnseenCrash()).isFalse()
        // 次の異常終了では、また案内する
        log.recordCrash("main", IllegalStateException("again"))
        assertThat(log.hasUnseenCrash()).isTrue()
    }

    @Test fun problemsKeepOnlyTheLatestTwenty() {
        repeat(25) { log.recordProblem("カメラを起動できなかった $it", IllegalArgumentException("no camera $it")) }
        assertThat(log.problemCount()).isEqualTo(20)
        val text = log.reportText()!!
        assertThat(text).contains("そのほかの問題")
        assertThat(text).contains("no camera 24")
        assertThat(text).doesNotContain("no camera 4\\n")
        assertThat(text).doesNotContain("カメラを起動できなかった 0\\n")
        assertThat(log.hasUnseenCrash()).isFalse() // 落ちていないので案内はしない
    }

    @Test fun clearRemovesEverything() {
        log.recordCrash("main", RuntimeException("x"))
        log.recordProblem("y", RuntimeException("y"))
        log.clear()
        assertThat(log.reportText()).isNull()
        assertThat(log.problemCount()).isEqualTo(0)
        assertThat(log.hasUnseenCrash()).isFalse()
    }

    @Test fun installKeepsThePreviousHandler() {
        var passedOn: Throwable? = null
        val original = Thread.getDefaultUncaughtExceptionHandler()
        try {
            Thread.setDefaultUncaughtExceptionHandler { _, e -> passedOn = e }
            log.install()
            val error = IllegalStateException("boom")
            Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), error)
            assertThat(passedOn).isSameInstanceAs(error)
            assertThat(log.reportText()).contains("boom")
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(original)
        }
    }
}
