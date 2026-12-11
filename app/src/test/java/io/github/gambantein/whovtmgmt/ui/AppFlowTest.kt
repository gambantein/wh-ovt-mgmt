package io.github.gambantein.whovtmgmt.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.gambantein.whovtmgmt.MainActivity
import io.github.gambantein.whovtmgmt.data.ItemRepository
import io.github.gambantein.whovtmgmt.data.book.BookInfo
import io.github.gambantein.whovtmgmt.data.book.BookLookupResult
import io.github.gambantein.whovtmgmt.data.book.BookSource
import io.github.gambantein.whovtmgmt.data.settings.ListSettingsRepository
import io.github.gambantein.whovtmgmt.di.FakeBookLookup
import io.github.gambantein.whovtmgmt.di.FakeCoverDownloader
import io.github.gambantein.whovtmgmt.domain.model.Column
import io.github.gambantein.whovtmgmt.domain.model.ItemDraft
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

/**
 * 設計書 9章 UI テスト（カメラを使わない流れ）。
 * Robolectric 上でアプリ全体（画面遷移・ViewModel・Room）を動かして確かめる。
 * 画面の画像を build/screenshots に保存する。
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppFlowTest {

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var repository: ItemRepository

    @Inject
    lateinit var tagRepository: io.github.gambantein.whovtmgmt.data.TagRepository

    @Inject
    lateinit var fakeBooks: FakeBookLookup

    @Inject
    lateinit var fakeCovers: FakeCoverDownloader

    @Inject
    lateinit var crashLog: io.github.gambantein.whovtmgmt.data.crash.CrashLog

    @Inject
    lateinit var listSettings: ListSettingsRepository

    @Before
    fun setUp() {
        hilt.inject()
        runBlocking {
            repository.insert(
                ItemDraft(
                    officialName = "ステンレスボルト M6×20 六角", shortName = "SUSボルトM6", maker = "山田製作所",
                    inboundDate = LocalDate.of(2026, 12, 1), outboundDate = LocalDate.of(2026, 12, 8), quantity = 12,
                    address = "A-01-03",
                ),
                null,
            )
            repository.insert(
                ItemDraft(
                    officialName = "ナイロンナット M6", shortName = "ナイロンN", maker = "佐藤工業",
                    inboundDate = LocalDate.of(2026, 11, 20), quantity = 40, address = "A-01-04",
                    note = "箱入り（100個／箱）", barcode = "4512345678906", barcodeFormat = "JAN",
                ),
                null,
            )
            repository.insert(
                ItemDraft(
                    officialName = "結束バンド 200mm 100本入", shortName = "結束200", maker = "北川化成",
                    inboundDate = LocalDate.of(2026, 10, 12), quantity = 1, address = "C-01-01",
                ),
                null,
            )
        }
        waitForText("ナイロンナット M6")
    }

    @Test
    fun selectRowOpensDetailAndStockInOut() {
        // 未選択のあいだは「詳細」を押しても何も開かない
        compose.onNodeWithText("詳細").performClick()
        assertThat(compose.onAllNodes(isDialog()).fetchSemanticsNodes()).isEmpty()

        compose.onNodeWithText("ナイロンナット M6").performClick()
        screenshot(compose.onRoot(), "01_list_selected")
        compose.onNodeWithText("詳細").performClick()
        waitForText("箱入り（100個／箱）")

        compose.onNodeWithText("入庫 ＋1").performClick()
        waitForText("入庫しました（数量: 41）")
        screenshot(compose.onNode(isDialog()), "02_detail_stock_in")
        compose.onNodeWithText("出庫 −1").performClick()
        waitForText("出庫しました（数量: 40）")

        val item = runBlocking { repository.findByBarcode("4512345678906").single() }
        assertThat(item.quantity).isEqualTo(40)
        assertThat(item.inboundDate).isEqualTo(LocalDate.of(2026, 12, 10))
        assertThat(item.outboundDate).isEqualTo(LocalDate.of(2026, 12, 10))

        // 閉じても選択は残る
        compose.onNodeWithText("閉じる").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun stockOutIsDisabledAtZero() {
        val id = runBlocking { repository.observeAll().first().first { it.officialName.startsWith("結束バンド") }.id }
        runBlocking { repository.stockOut(id) }
        compose.onNodeWithText("結束バンド 200mm 100本入").performClick()
        compose.onNodeWithText("詳細").performClick()
        waitForText("出庫 −1")
        compose.onNodeWithText("出庫 −1").performClick()
        compose.waitForIdle()
        assertThat(runBlocking { repository.getById(id)!!.quantity }).isEqualTo(0)
    }

    @Test
    fun editFromDetailUpdatesItemAndReturnsToDetail() {
        compose.onNodeWithText("ナイロンナット M6").performClick()
        compose.onNodeWithText("詳細").performClick()
        waitForText("編集")
        compose.onNodeWithText("編集").performClick()
        waitForText("品物編集")
        screenshot(compose.onRoot(), "03_edit_form")
        compose.onNode(hasText("ナイロンN")).performTextReplacement("ナイロンナット6")
        compose.onNodeWithText("保存").performClick()
        // 保存すると詳細ダイアログに戻り、新しい値を表示する
        waitForText("ナイロンナット6")
        assertThat(compose.onAllNodes(isDialog()).fetchSemanticsNodes()).isNotEmpty()
    }

    @Test
    fun deleteRemovesItemAndClearsSelection() {
        compose.onNodeWithText("ステンレスボルト M6×20 六角").performClick()
        compose.onNodeWithText("詳細").performClick()
        waitForText("削除")
        compose.onNodeWithText("削除").performClick()
        waitForText("削除する")
        screenshot(compose.onAllNodes(isDialog())[1], "04_delete_confirm")
        compose.onNodeWithText("削除する").performClick()
        waitForText("削除しました")
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("ステンレスボルト M6×20 六角")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun sortMenuTogglesDirectionAndDisplaySettingsHideColumns() {
        compose.onNodeWithContentDescription("並べ替え").performClick()
        compose.onNodeWithText("入庫日").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("並べ替え").performClick()
        compose.onNodeWithText("入庫日").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("並べ替え").performClick()
        waitForContentDescription("降順")
        screenshot(compose.onRoot(), "05_sort_menu")
        compose.onNodeWithText("入庫日").performClick() // 閉じるために選び直す（昇順に戻る）

        compose.onNodeWithContentDescription("表示設定").performClick()
        waitForText("一覧に表示する項目")
        compose.onNodeWithText("出庫日").performClick()
        compose.waitForIdle()
        screenshot(compose.onRoot(), "06_display_settings")
    }

    @Test
    fun addFromFormRequiresOfficialName() {
        compose.onNodeWithContentDescription("追加").performClick()
        waitForContentDescription("入力から追加")
        screenshot(compose.onRoot(), "07_add_menu")
        compose.onNodeWithContentDescription("入力から追加").performClick()
        waitForText("品物登録")
        // 入庫日＝今日、数量＝1 が最初から入る
        waitForText("2026/12/10")
        compose.onNodeWithText("撮影して保存").performClick()
        waitForText("商品名正式名称を入力してください")
        screenshot(compose.onRoot(), "08_add_form_validation")
    }

    @Test
    fun makerAndAddressSuggestRegisteredValues() {
        compose.onNodeWithContentDescription("追加").performClick()
        waitForContentDescription("入力から追加")
        compose.onNodeWithContentDescription("入力から追加").performClick()
        waitForText("品物登録")

        // メーカー名：「佐藤」と打つと「佐藤工業」が候補に出て、選ぶと入る
        compose.onNode(hasText("メーカー名")).performTextInput("佐藤")
        waitForText("佐藤工業")
        screenshot(compose.onRoot(), "09_maker_suggestion")
        compose.onNodeWithText("佐藤工業").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("メーカー名") and hasText("佐藤工業")).fetchSemanticsNodes().isNotEmpty()
        }

        // アドレス：全角で「Ａ－０１」と打っても候補が出る
        compose.onNode(hasText("アドレス")).performTextInput("Ａ－０１")
        waitForText("A-01-03")
        waitForText("A-01-04")
        assertThat(compose.onAllNodes(hasText("C-01-01")).fetchSemanticsNodes()).isEmpty()
    }

    @Test
    fun addFromFormCanSaveWithoutPhotoAndAddPhotoLater() {
        compose.onNodeWithContentDescription("追加").performClick()
        waitForContentDescription("入力から追加")
        compose.onNodeWithContentDescription("入力から追加").performClick()
        waitForText("品物登録")
        compose.onNode(hasText("商品名正式名称 *")).performTextInput("六角ナット M8")
        screenshot(compose.onRoot(), "10_add_without_photo")
        compose.onNodeWithText("写真なしで保存").performClick()

        // 一覧に戻り、新しい行が選ばれている。写真はない
        waitForText("保存しました")
        val saved = runBlocking { repository.observeAll().first().single { it.officialName == "六角ナット M8" } }
        assertThat(saved.photoPath).isNull()
        assertThat(saved.quantity).isEqualTo(1)

        // 編集画面では「写真を撮る」が出る
        compose.onNodeWithText("詳細").performClick()
        waitForText("写真なし")
        compose.onNodeWithText("編集").performClick()
        waitForText("写真を撮る")
    }

    @Test
    fun isbnFillsBookInfoAndSwitchesLabels() {
        fakeBooks.results["9784088820194"] = BookLookupResult.Found(
            BookInfo("ゆらぎ荘の幽奈さん 17", "ミウラタダヒロ", "集英社", PartialDate(2019, 8), BookSource.NDL),
        )
        compose.onNodeWithContentDescription("追加").performClick()
        waitForContentDescription("入力から追加")
        compose.onNodeWithContentDescription("入力から追加").performClick()
        waitForText("品物登録")
        // 種類は最初「その他」で、見出しは商品名
        waitForText("商品名正式名称 *")
        waitForText("製造年月日")

        // ISBN（ハイフン付き）を手入力すると、書籍DBから入り、見出しが書籍用に変わる
        compose.onNodeWithContentDescription("番号を手入力").performClick()
        compose.onNode(hasText("バーコードの番号")).performTextInput("978-4-08-882019-4")
        compose.onNodeWithText("確定").performClick()
        waitForText("国立国会図書館サーチから書籍情報を入力しました")
        waitForText("書籍名 *")
        waitForText("著者")
        waitForText("出版社")
        waitForText("出版年月日")
        waitForText("2019/08")
        assertThat(compose.onAllNodes(hasText("商品名正式名称 *")).fetchSemanticsNodes()).isEmpty()
        assertThat(fakeBooks.requested).containsExactly("9784088820194")
        screenshot(compose.onRoot(), "16_book_autofill")

        compose.onNodeWithText("写真なしで保存").performClick()
        waitForText("保存しました")
        val saved = runBlocking { repository.findByBarcode("9784088820194").single() }
        assertThat(saved.officialName).isEqualTo("ゆらぎ荘の幽奈さん 17")
        assertThat(saved.shortName).isEqualTo("ミウラタダヒロ")
        assertThat(saved.maker).isEqualTo("集英社")
        assertThat(saved.kind).isEqualTo(ItemKind.BOOK)
        assertThat(saved.manufactureDate).isEqualTo(PartialDate(2019, 8))

        // 一覧の行に「書籍」の札が出て、詳細の見出しも書籍用になる
        waitForText("書籍")
        compose.onNodeWithText("詳細").performClick()
        waitForText("出版年月日")
        waitForText("2019/08")
        waitForText("著者")
        screenshot(compose.onNode(isDialog()), "17_book_detail")
    }

    @Test
    fun bookCoverBecomesItemPhoto() {
        val cover = "https://cover.example/9784088820194.jpg"
        fakeBooks.results["9784088820194"] = BookLookupResult.Found(
            BookInfo("ゆらぎ荘の幽奈さん 17", "ミウラタダヒロ", "集英社", PartialDate(2019, 8), BookSource.OPENBD, coverUrl = cover),
        )
        fakeCovers.images[cover] = java.io.ByteArrayOutputStream().also {
            Bitmap.createBitmap(120, 180, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(200, 60, 60)) }
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        compose.onNodeWithContentDescription("追加").performClick()
        waitForContentDescription("入力から追加")
        compose.onNodeWithContentDescription("入力から追加").performClick()
        waitForText("品物登録")
        waitForText("写真なしで保存")
        compose.onNodeWithContentDescription("番号を手入力").performClick()
        compose.onNode(hasText("バーコードの番号")).performTextInput("9784088820194")
        compose.onNodeWithText("確定").performClick()

        // 表紙の画像が写真として入り、左のボタンは「撮らずに保存」になる
        waitForText("openBDから書籍情報と表紙の画像を入力しました")
        waitForText("撮らずに保存")
        assertThat(fakeCovers.requested).containsExactly(cover)
        screenshot(compose.onRoot(), "19_book_cover")
        compose.onNodeWithText("撮らずに保存").performClick()
        waitForText("保存しました")
        val saved = runBlocking { repository.findByBarcode("9784088820194").single() }
        assertThat(saved.photoPath).isNotNull()
        assertThat(File(compose.activity.filesDir, saved.photoPath!!).length()).isGreaterThan(0L)
    }

    @Test
    fun cameraStartFailureShowsMessageInsteadOfCrashing() {
        // テスト環境にはカメラがないので、起動に失敗する。落ちずに知らせ、手入力は使える
        org.robolectric.Shadows.shadowOf(compose.activity.application).grantPermissions(android.Manifest.permission.CAMERA)
        compose.onNodeWithText("スキャン").performClick()
        compose.waitUntil(15_000) { compose.onAllNodes(hasText("カメラを起動できませんでした")).fetchSemanticsNodes().isNotEmpty() }
        waitForText("もう一度試す")
        screenshot(compose.onRoot(), "20_camera_start_failed")
        assertThat(crashLog.problemCount()).isEqualTo(1)
        compose.onNodeWithText("番号を手入力").performClick()
        compose.onNode(hasText("バーコードの番号")).performTextInput("4512345678906")
        compose.onNodeWithText("確定").performClick()
        // 1件見つかるので詳細が開く
        waitForText("箱入り（100個／箱）")
    }

    @Test
    fun errorLogCanBeSentFromDataManagement() {
        crashLog.recordProblem("バーコード読み取りのカメラを起動できなかった", IllegalArgumentException("no camera"))
        compose.onNodeWithContentDescription("その他").performClick()
        compose.onNodeWithText("データの管理").performClick()
        waitForText("品物 3件・写真 0枚")
        compose.onNodeWithText("エラーの記録").performScrollTo()
        waitForText("そのほかの問題 1件（カメラを起動できなかった など）")
        compose.onNodeWithText("記録を送る").performScrollTo().performClick()
        val chooser = org.robolectric.Shadows.shadowOf(compose.activity.application).nextStartedActivity
        assertThat(chooser.action).isEqualTo(android.content.Intent.ACTION_CHOOSER)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<android.content.Intent>(android.content.Intent.EXTRA_INTENT)!!
        assertThat(send.getStringExtra(android.content.Intent.EXTRA_TEXT)).contains("no camera")
        compose.onNodeWithText("記録を消す").performClick()
        waitForText("記録はありません")
    }

    @Test
    fun registeredIsbnComesFromLedgerWithoutLookup() {
        runBlocking {
            repository.insert(
                ItemDraft(
                    officialName = "ゆらぎ荘の幽奈さん 17", shortName = "ミウラタダヒロ", maker = "集英社",
                    barcode = "9784088820194", barcodeFormat = "JAN", kind = ItemKind.BOOK, manufactureDate = PartialDate(2019, 8),
                ),
                null,
            )
        }
        compose.onNodeWithContentDescription("追加").performClick()
        waitForContentDescription("入力から追加")
        compose.onNodeWithContentDescription("入力から追加").performClick()
        waitForText("品物登録")
        compose.onNodeWithContentDescription("番号を手入力").performClick()
        compose.onNode(hasText("バーコードの番号")).performTextInput("9784088820194")
        compose.onNodeWithText("確定").performClick()
        waitForText("登録済みの情報を入力しました")
        waitForText("書籍名 *")
        waitForText("2019/08")
        assertThat(fakeBooks.requested).isEmpty()
    }

    @Test
    fun unknownIsbnStillBecomesBookAndSaysNotFound() {
        compose.onNodeWithContentDescription("追加").performClick()
        waitForContentDescription("入力から追加")
        compose.onNodeWithContentDescription("入力から追加").performClick()
        waitForText("品物登録")
        compose.onNodeWithContentDescription("番号を手入力").performClick()
        compose.onNode(hasText("バーコードの番号")).performTextInput("9780262033848")
        compose.onNodeWithText("確定").performClick()
        waitForText("書籍情報が見つかりませんでした。手で入力してください")
        waitForText("書籍名 *")
        assertThat(fakeBooks.requested).containsExactly("9780262033848")
    }

    @Test
    fun displaySettingsShowBothLabelsAndManufactureDateIsOffAtFirst() {
        compose.onNodeWithContentDescription("表示設定").performClick()
        waitForText("商品名正式名称／書籍名")
        waitForText("商品名略称／著者")
        waitForText("メーカー名／出版社")
        waitForText("種類")
        compose.onNodeWithText("製造年月日／出版年月日").performScrollTo()
        val settings = runBlocking { listSettings.settings.first() }
        assertThat(settings.visibleColumns).contains(Column.KIND)
        assertThat(settings.visibleColumns).doesNotContain(Column.MANUFACTURE_DATE)
        screenshot(compose.onRoot(), "18_display_settings_dual")
    }

    @Test
    fun dataManagementShowsBackupCsvAndAutoBackup() {
        compose.onNodeWithContentDescription("その他").performClick()
        compose.onNodeWithText("データの管理").performClick()
        waitForText("品物 3件・写真 0枚")
        waitForText("バックアップを作る")
        waitForText("CSV を書き出す")
        waitForText("自動バックアップ")
        screenshot(compose.onRoot(), "11_data_management")
    }

    @Test
    fun tagsCanBeAddedDeletedAndAssigned() {
        // タグの管理：追加して、削除する
        compose.onNodeWithContentDescription("その他").performClick()
        compose.onNodeWithText("タグの管理").performClick()
        waitForText("プラモデル")
        compose.onNode(hasText("新しいタグ")).performTextInput("ボードゲーム")
        compose.onNodeWithText("追加").performClick()
        waitForText("「ボードゲーム」を追加しました")
        screenshot(compose.onRoot(), "12_tag_management")
        compose.onNodeWithContentDescription("「ボードゲーム」を削除").performClick()
        waitForText("削除する")
        compose.onNodeWithText("削除する").performClick()
        waitForText("「ボードゲーム」を削除しました")
        // 最初から用意したタグには削除ボタンがない
        assertThat(compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("「小説」を削除")).fetchSemanticsNodes()).isEmpty()
        compose.activity.onBackPressedDispatcher.onBackPressed()

        // 品物にタグを付けると、一覧の行に出る
        compose.onNodeWithText("ナイロンナット M6").performClick()
        compose.onNodeWithText("詳細").performClick()
        waitForText("編集")
        compose.onNodeWithText("編集").performClick()
        waitForText("品物編集")
        compose.onNodeWithText("コミック").performScrollTo().performClick()
        compose.onNodeWithText("保存").performClick()
        waitForText("閉じる")
        compose.onNodeWithText("閉じる").performClick()
        compose.waitUntil(5_000) { runBlocking { repository.findByBarcode("4512345678906").single().tagName == "コミック" } }
        waitForText("コミック")
        screenshot(compose.onRoot(), "13_list_with_tag")
    }

    @Test
    fun searchByNameAndTagWithAnd() {
        // 「ナイロンナット」にタグ「コミック」を付けておく
        runBlocking {
            val comic = tagRepository.observeAll().first().single { it.name == "コミック" }.id
            val nut = repository.findByBarcode("4512345678906").single()
            repository.update(nut.id, io.github.gambantein.whovtmgmt.domain.model.ItemDraft.from(nut).copy(tagId = comic), null, nut.createdAt)
        }
        compose.onNodeWithContentDescription("検索").performClick()
        waitForText("入力した条件をすべて満たす品物を表示します")
        compose.onNode(hasText("商品名正式名称／書籍名")).performTextInput("m6")
        screenshot(compose.onRoot(), "14_search_sheet")
        compose.onAllNodes(hasText("検索") and androidx.compose.ui.test.hasClickAction())[0].performClick()
        // 「M6」を含む2件（ボルトとナット）
        waitForTextContaining("（2件）")
        assertThat(compose.onAllNodes(hasText("結束バンド 200mm 100本入")).fetchSemanticsNodes()).isEmpty()

        // タグも指定すると AND で1件
        compose.onNode(hasText("（2件）", substring = true)).performClick()
        waitForText("入力した条件をすべて満たす品物を表示します")
        // 一覧の行（背面）にも「コミック」があるので、シートの中のチップ（後ろの方）を押す
        compose.onAllNodes(hasText("コミック") and androidx.compose.ui.test.hasClickAction()).onLast().performScrollTo().performClick()
        compose.onAllNodes(hasText("検索") and androidx.compose.ui.test.hasClickAction())[0].performClick()
        waitForTextContaining("（1件）")
        assertThat(compose.onAllNodes(hasText("ステンレスボルト M6×20 六角")).fetchSemanticsNodes()).isEmpty()
        screenshot(compose.onRoot(), "15_search_result")

        // 解除すると全件に戻る
        compose.onNodeWithContentDescription("検索を解除").performClick()
        waitForText("結束バンド 200mm 100本入")
    }

    private fun waitForTextContaining(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForContentDescription(text: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun screenshot(node: SemanticsNodeInteraction, name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
