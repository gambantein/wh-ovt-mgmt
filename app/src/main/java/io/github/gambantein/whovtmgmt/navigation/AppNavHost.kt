package io.github.gambantein.whovtmgmt.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.gambantein.whovtmgmt.domain.model.AddFlow
import io.github.gambantein.whovtmgmt.domain.model.BarcodeFormat
import io.github.gambantein.whovtmgmt.domain.model.ScannedCode
import io.github.gambantein.whovtmgmt.ui.camera.CameraScreen
import io.github.gambantein.whovtmgmt.ui.data.DataManagementScreen
import io.github.gambantein.whovtmgmt.ui.tags.TagManagementScreen
import io.github.gambantein.whovtmgmt.ui.form.AddItemViewModel
import io.github.gambantein.whovtmgmt.ui.form.EditItemViewModel
import io.github.gambantein.whovtmgmt.ui.form.ItemFormScreen
import io.github.gambantein.whovtmgmt.ui.list.ItemListScreen
import io.github.gambantein.whovtmgmt.ui.list.ItemListViewModel
import io.github.gambantein.whovtmgmt.ui.scan.ScanScreen
import io.github.gambantein.whovtmgmt.ui.textpick.TextPickerScreen
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import android.net.Uri

/**
 * 画面遷移（設計書 5.1）。
 * 追加・編集はそれぞれネストグラフにし、グラフにスコープした ViewModel で下書きを共有する（設計書 4.1）。
 */
private object Routes {
    const val LIST = "list"
    const val SCAN_SEARCH = "scan_search"
    const val DATA = "data"
    const val TAGS = "tags"

    // F1 撮影から追加：撮影 → 入力 → 保存
    const val ADD_PHOTO = "add_photo"
    const val ADD_PHOTO_CAMERA = "add_photo/camera"
    const val ADD_PHOTO_FORM = "add_photo/form"
    const val ADD_PHOTO_TEXT = "add_photo/text"
    const val ADD_PHOTO_SCAN = "add_photo/scan"

    // F2 入力から追加：入力 → 撮影して保存（スキャン検索の「新しく登録」もここ）
    const val ADD_FORM = "add_form?barcode={barcode}&format={format}"
    const val ADD_FORM_FORM = "add_form/form"
    const val ADD_FORM_CAMERA = "add_form/camera"
    const val ADD_FORM_SCAN = "add_form/scan"

    // F10 編集
    const val EDIT = "edit/{id}"
    const val EDIT_FORM = "edit/form"
    const val EDIT_CAMERA = "edit/camera"
    const val EDIT_TEXT = "edit/text"
    const val EDIT_SCAN = "edit/scan"

    fun addForm(prefill: ScannedCode? = null): String =
        if (prefill == null) "add_form" else "add_form?barcode=${Uri.encode(prefill.value)}&format=${prefill.format.name}"

    fun edit(id: Long) = "edit/$id"
}

@Composable
fun AppNavHost(nav: NavHostController = rememberNavController()) {
    NavHost(navController = nav, startDestination = Routes.LIST) {
        composable(Routes.LIST) { entry ->
            val vm: ItemListViewModel = hiltViewModel(entry)
            ItemListScreen(
                viewModel = vm,
                onAddFromPhoto = { nav.navigate(Routes.ADD_PHOTO) },
                onAddFromForm = { nav.navigate(Routes.addForm()) },
                onScan = { nav.navigate(Routes.SCAN_SEARCH) },
                onEdit = { id -> nav.navigate(Routes.edit(id)) },
                onRegisterBarcode = { code -> nav.navigate(Routes.addForm(code)) },
                onOpenDataManagement = { nav.navigate(Routes.DATA) },
                onOpenTags = { nav.navigate(Routes.TAGS) },
            )
        }

        // タグの管理（SC-12）
        composable(Routes.TAGS) { entry ->
            TagManagementScreen(viewModel = hiltViewModel(entry), onBack = { nav.popBackStack() })
        }

        // F15〜F18 データの管理
        composable(Routes.DATA) { entry ->
            DataManagementScreen(viewModel = hiltViewModel(entry), onBack = { nav.popBackStack() })
        }

        // F13 スキャン検索
        composable(Routes.SCAN_SEARCH) { entry ->
            val listVm = entry.listViewModel(nav)
            ScanScreen(
                onResult = { code ->
                    listVm.onScanned(code)
                    nav.popBackStack()
                },
                onBack = { nav.popBackStack() },
            )
        }

        addFromPhotoGraph(nav)
        addFromFormGraph(nav)
        editGraph(nav)
    }
}

private fun NavGraphBuilder.addFromPhotoGraph(nav: NavHostController) {
    navigation(route = Routes.ADD_PHOTO, startDestination = Routes.ADD_PHOTO_CAMERA) {
        composable(Routes.ADD_PHOTO_CAMERA) { entry ->
            val vm: AddItemViewModel = entry.graphViewModel(nav, Routes.ADD_PHOTO)
            LaunchedEffect(Unit) { vm.start(AddFlow.PHOTO_FIRST, prefill = null) }
            CameraScreen(
                newFile = vm::newCaptureFile,
                onUse = { file ->
                    vm.usePhoto(file, readBarcode = true, thenSave = false)
                    nav.navigate(Routes.ADD_PHOTO_FORM) { popUpTo(Routes.ADD_PHOTO_CAMERA) { inclusive = true } }
                },
                onBack = { nav.popBackStack(Routes.ADD_PHOTO, inclusive = true) },
            )
        }
        composable(Routes.ADD_PHOTO_FORM) { entry ->
            val vm: AddItemViewModel = entry.graphViewModel(nav, Routes.ADD_PHOTO)
            val listVm = entry.listViewModel(nav)
            ItemFormScreen(
                viewModel = vm,
                onEditTags = { nav.navigate(Routes.TAGS) },
                onBack = { nav.popBackStack(Routes.ADD_PHOTO, inclusive = true) },
                onScanBarcode = { nav.navigate(Routes.ADD_PHOTO_SCAN) },
                onPickText = { nav.navigate(Routes.ADD_PHOTO_TEXT) },
                onSaved = { id, isNew ->
                    listVm.onItemSaved(id, isNew)
                    nav.popBackStack(Routes.ADD_PHOTO, inclusive = true)
                },
                onOpenExisting = { barcode ->
                    nav.popBackStack(Routes.ADD_PHOTO, inclusive = true)
                    listVm.onScanned(ScannedCode(barcode, vm.state.value.draft.formatOrQr()))
                },
            )
        }
        composable(Routes.ADD_PHOTO_TEXT) { entry ->
            val vm: AddItemViewModel = entry.graphViewModel(nav, Routes.ADD_PHOTO)
            TextPickerScreen(viewModel = vm, onDone = { nav.popBackStack() })
        }
        composable(Routes.ADD_PHOTO_SCAN) { entry ->
            val vm: AddItemViewModel = entry.graphViewModel(nav, Routes.ADD_PHOTO)
            ScanScreen(onResult = { vm.onBarcode(it); nav.popBackStack() }, onBack = { nav.popBackStack() })
        }
    }
}

private fun NavGraphBuilder.addFromFormGraph(nav: NavHostController) {
    navigation(
        route = Routes.ADD_FORM,
        startDestination = Routes.ADD_FORM_FORM,
        arguments = listOf(
            navArgument("barcode") { type = NavType.StringType; nullable = true; defaultValue = null },
            navArgument("format") { type = NavType.StringType; nullable = true; defaultValue = null },
        ),
    ) {
        composable(Routes.ADD_FORM_FORM) { entry ->
            val graphEntry = remember(entry) { nav.getBackStackEntry(Routes.ADD_FORM) }
            val vm: AddItemViewModel = hiltViewModel(graphEntry)
            val listVm = entry.listViewModel(nav)
            LaunchedEffect(Unit) {
                val args = graphEntry.arguments
                val barcode = args?.getString("barcode")
                val format = args?.getString("format")?.let { runCatching { BarcodeFormat.valueOf(it) }.getOrNull() }
                val prefill = if (barcode != null && format != null) ScannedCode(barcode, format) else null
                vm.start(AddFlow.FORM_FIRST, prefill)
            }
            ItemFormScreen(
                viewModel = vm,
                onEditTags = { nav.navigate(Routes.TAGS) },
                onBack = { nav.popBackStack(Routes.ADD_FORM, inclusive = true) },
                onScanBarcode = { nav.navigate(Routes.ADD_FORM_SCAN) },
                onPickText = {},
                onSaved = { id, isNew ->
                    listVm.onItemSaved(id, isNew)
                    nav.popBackStack(Routes.ADD_FORM, inclusive = true)
                },
                onOpenExisting = { barcode ->
                    nav.popBackStack(Routes.ADD_FORM, inclusive = true)
                    listVm.onScanned(ScannedCode(barcode, vm.state.value.draft.formatOrQr()))
                },
                onTakeAndSave = { nav.navigate(Routes.ADD_FORM_CAMERA) },
            )
        }
        // 「撮影して保存」：撮影 → この写真を使う → 保存して一覧へ（設計書 6.2）
        composable(Routes.ADD_FORM_CAMERA) { entry ->
            val vm: AddItemViewModel = entry.graphViewModel(nav, Routes.ADD_FORM)
            val listVm = entry.listViewModel(nav)
            val state by vm.state.collectAsState()
            LaunchedEffect(vm) {
                vm.events.collect { event ->
                    when (event) {
                        is io.github.gambantein.whovtmgmt.ui.form.FormEvent.Saved -> {
                            listVm.onItemSaved(event.id, event.isNew)
                            nav.popBackStack(Routes.ADD_FORM, inclusive = true)
                        }
                        io.github.gambantein.whovtmgmt.ui.form.FormEvent.SaveFailed -> nav.popBackStack()
                        else -> Unit
                    }
                }
            }
            CameraScreen(
                newFile = vm::newCaptureFile,
                onUse = { file -> vm.usePhoto(file, readBarcode = false, thenSave = true) },
                onBack = { nav.popBackStack() },
                busy = state.processingPhoto || state.saving,
            )
        }
        composable(Routes.ADD_FORM_SCAN) { entry ->
            val vm: AddItemViewModel = entry.graphViewModel(nav, Routes.ADD_FORM)
            ScanScreen(onResult = { vm.onBarcode(it); nav.popBackStack() }, onBack = { nav.popBackStack() })
        }
    }
}

private fun NavGraphBuilder.editGraph(nav: NavHostController) {
    navigation(
        route = Routes.EDIT,
        startDestination = Routes.EDIT_FORM,
        arguments = listOf(navArgument("id") { type = NavType.LongType }),
    ) {
        composable(Routes.EDIT_FORM) { entry ->
            val graphEntry = remember(entry) { nav.getBackStackEntry(Routes.EDIT) }
            val vm: EditItemViewModel = hiltViewModel(graphEntry)
            val listVm = entry.listViewModel(nav)
            LaunchedEffect(Unit) { vm.start(graphEntry.arguments?.getLong("id") ?: 0L) }
            // 保存・戻るのどちらでも詳細ダイアログに戻る（一覧は詳細を開いたまま）
            ItemFormScreen(
                viewModel = vm,
                onEditTags = { nav.navigate(Routes.TAGS) },
                onBack = { nav.popBackStack(Routes.EDIT, inclusive = true) },
                onScanBarcode = { nav.navigate(Routes.EDIT_SCAN) },
                onPickText = { nav.navigate(Routes.EDIT_TEXT) },
                onSaved = { id, isNew ->
                    listVm.onItemSaved(id, isNew)
                    nav.popBackStack(Routes.EDIT, inclusive = true)
                },
                onOpenExisting = {},
                onRetake = { nav.navigate(Routes.EDIT_CAMERA) },
            )
        }
        composable(Routes.EDIT_CAMERA) { entry ->
            val vm: EditItemViewModel = entry.graphViewModel(nav, Routes.EDIT)
            CameraScreen(
                newFile = vm::newCaptureFile,
                onUse = { file ->
                    vm.usePhoto(file, readBarcode = false, thenSave = false)
                    nav.popBackStack()
                },
                onBack = { nav.popBackStack() },
            )
        }
        composable(Routes.EDIT_TEXT) { entry ->
            val vm: EditItemViewModel = entry.graphViewModel(nav, Routes.EDIT)
            TextPickerScreen(viewModel = vm, onDone = { nav.popBackStack() })
        }
        composable(Routes.EDIT_SCAN) { entry ->
            val vm: EditItemViewModel = entry.graphViewModel(nav, Routes.EDIT)
            ScanScreen(onResult = { vm.onBarcode(it); nav.popBackStack() }, onBack = { nav.popBackStack() })
        }
    }
}

/** ネストグラフにスコープした ViewModel */
@Composable
private inline fun <reified VM : androidx.lifecycle.ViewModel> NavBackStackEntry.graphViewModel(
    nav: NavController,
    graphRoute: String,
): VM {
    val parent = remember(this) { nav.getBackStackEntry(graphRoute) }
    return hiltViewModel(parent)
}

/** 一覧画面の ViewModel（保存後の選択・スキャン検索の結果を渡す） */
@Composable
private fun NavBackStackEntry.listViewModel(nav: NavController): ItemListViewModel {
    val entry = remember(this) { nav.getBackStackEntry(Routes.LIST) }
    return hiltViewModel(entry)
}

private fun io.github.gambantein.whovtmgmt.domain.model.ItemDraft.formatOrQr(): BarcodeFormat =
    runCatching { BarcodeFormat.valueOf(barcodeFormat) }.getOrDefault(BarcodeFormat.QR)
