package io.github.gambantein.whovtmgmt.ui

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.gambantein.whovtmgmt.data.ItemRepository
import io.github.gambantein.whovtmgmt.data.TagRepository
import io.github.gambantein.whovtmgmt.domain.SearchCriteria
import io.github.gambantein.whovtmgmt.data.settings.ListSettingsRepository
import io.github.gambantein.whovtmgmt.domain.model.BarcodeFormat
import io.github.gambantein.whovtmgmt.domain.model.ItemDraft
import io.github.gambantein.whovtmgmt.domain.model.ScannedCode
import io.github.gambantein.whovtmgmt.ui.list.ItemListUiState
import io.github.gambantein.whovtmgmt.ui.list.ItemListViewModel
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.robolectric.Shadows.shadowOf
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.inject.Inject

/** スキャン検索の0件・1件・複数件の振り分け（設計書 5.2・6.8） */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class)
class ItemListViewModelTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject lateinit var repository: ItemRepository
    @Inject lateinit var settings: ListSettingsRepository
    @Inject lateinit var tagRepository: TagRepository

    private lateinit var vm: ItemListViewModel
    private var singleId = 0L

    @Before
    fun setUp() = runBlocking {
        hilt.inject()
        singleId = repository.insert(ItemDraft(officialName = "単品", barcode = "4901234567894", barcodeFormat = "JAN"), null)
        repository.insert(ItemDraft(officialName = "複数A", barcode = "QR-77", barcodeFormat = "QR"), null)
        repository.insert(ItemDraft(officialName = "複数B", barcode = "QR-77", barcodeFormat = "QR"), null)
        vm = ItemListViewModel(repository, settings, tagRepository, SavedStateHandle())
    }

    /**
     * テストはメインスレッドで動くので、メインスレッドを止めて待たずに
     * メインの Looper を回しながら状態を確かめる。
     */
    private fun awaitState(predicate: (ItemListUiState) -> Boolean): ItemListUiState {
        val collector = CoroutineScope(Dispatchers.Main.immediate).launch { vm.uiState.collect {} }
        val deadline = System.currentTimeMillis() + 5_000
        try {
            while (true) {
                shadowOf(Looper.getMainLooper()).idle()
                val state = vm.uiState.value
                if (state.loaded && predicate(state)) return state
                check(System.currentTimeMillis() < deadline) { "timed out: $state" }
                Thread.sleep(20)
            }
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun oneMatchSelectsAndOpensDetail() {
        vm.onScanned(ScannedCode("4901234567894", BarcodeFormat.JAN))
        val state = awaitState { it.showDetailFor != null }
        assertThat(state.selectedItemId).isEqualTo(singleId)
        assertThat(state.showDetailFor).isEqualTo(singleId)
    }

    @Test
    fun manyMatchesFilterTheList() {
        vm.onScanned(ScannedCode("QR-77", BarcodeFormat.QR))
        val state = awaitState { it.barcodeFilter != null }
        assertThat(state.rows.map { it.officialName }).containsExactly("複数A", "複数B")
        vm.clearFilter()
        assertThat(awaitState { it.barcodeFilter == null }.rows).hasSize(3)
    }

    @Test
    fun noMatchAsksToRegister() {
        vm.onScanned(ScannedCode("4987654321094", BarcodeFormat.JAN))
        val state = awaitState { it.unregisteredBarcode != null }
        assertThat(state.unregisteredBarcode!!.value).isEqualTo("4987654321094")
    }

    @Test
    fun searchNarrowsRowsAndClearsHiddenSelection() {
        vm.toggleSelect(singleId)
        assertThat(awaitState { it.selectedItemId == singleId }.rows).hasSize(3)
        vm.applySearch(SearchCriteria(officialName = "複数"))
        val state = awaitState { it.search.isActive }
        assertThat(state.rows.map { it.officialName }).containsExactly("複数A", "複数B")
        assertThat(state.selectedItemId).isNull()
        vm.clearSearch()
        assertThat(awaitState { !it.search.isActive }.rows).hasSize(3)
    }
}
