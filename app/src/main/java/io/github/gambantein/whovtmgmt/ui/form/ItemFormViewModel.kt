package io.github.gambantein.whovtmgmt.ui.form

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gambantein.whovtmgmt.data.ItemRepository
import io.github.gambantein.whovtmgmt.data.TagRepository
import io.github.gambantein.whovtmgmt.data.barcode.BarcodeRepository
import io.github.gambantein.whovtmgmt.data.book.BookLookup
import io.github.gambantein.whovtmgmt.data.book.BookLookupResult
import io.github.gambantein.whovtmgmt.data.book.BookSource
import io.github.gambantein.whovtmgmt.data.book.CoverDownloader
import io.github.gambantein.whovtmgmt.data.book.Isbn
import io.github.gambantein.whovtmgmt.data.barcode.StillBarcodeReader
import io.github.gambantein.whovtmgmt.data.ocr.ProductTextRecognizer
import io.github.gambantein.whovtmgmt.data.photo.PhotoStorage
import io.github.gambantein.whovtmgmt.domain.DraftRules
import io.github.gambantein.whovtmgmt.domain.InsertMode
import io.github.gambantein.whovtmgmt.domain.model.AddFlow
import io.github.gambantein.whovtmgmt.domain.model.BarcodeFormat
import io.github.gambantein.whovtmgmt.domain.model.BarcodeMaster
import io.github.gambantein.whovtmgmt.domain.model.ItemDraft
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import io.github.gambantein.whovtmgmt.domain.model.RecognizedLine
import io.github.gambantein.whovtmgmt.domain.model.ScannedCode
import io.github.gambantein.whovtmgmt.domain.model.Tag
import io.github.gambantein.whovtmgmt.domain.model.TextTarget
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

enum class FormMode { ADD_PHOTO_FIRST, ADD_FORM_FIRST, EDIT }

/** SC-10 写真から文字を拾う の状態（設計書 7章 TextPickerUiState） */
data class TextPickState(
    val photo: String? = null,
    val bitmap: Bitmap? = null,
    val lines: List<RecognizedLine> = emptyList(),
    val selected: List<Int> = emptyList(),
    val pickedText: String = "",
    val loading: Boolean = false,
    val failed: Boolean = false,
)

data class FormUiState(
    val initialized: Boolean = false,
    val mode: FormMode = FormMode.ADD_FORM_FIRST,
    val draft: ItemDraft = ItemDraft(),
    val dirty: Boolean = false,
    val showNameError: Boolean = false,
    val saving: Boolean = false,
    val processingPhoto: Boolean = false,
    /** 台帳・書籍DBから自動入力した欄（色を変えて示す） */
    val autofilled: Set<TextTarget> = emptySet(),
    /** 製造年月日（出版年月日）を自動入力した */
    val autofilledDate: Boolean = false,
    /** 書籍DBを調べている（設計書 3.13） */
    val lookingUpBook: Boolean = false,
    /** 同じバーコードで登録済みの品物の数（追加時のみ） */
    val duplicateCount: Int = 0,
    /** 写真に複数のバーコードが写っていたときの候補 */
    val barcodeCandidates: List<ScannedCode> = emptyList(),
    val textPick: TextPickState = TextPickState(),
) {
    val isEdit: Boolean get() = mode == FormMode.EDIT
}

sealed interface FormEvent {
    data class Saved(val id: Long, val isNew: Boolean) : FormEvent
    data object SaveFailed : FormEvent
    data object NameRequired : FormEvent
    data class Autofilled(val canOverwrite: Boolean) : FormEvent
    /** 書籍DBから入れた（[source] は出典としてお知らせに出す。[withCover] は表紙の画像も写真にした） */
    data class BookFilled(val source: BookSource, val canOverwrite: Boolean, val withCover: Boolean = false) : FormEvent
    data object BookNotFound : FormEvent
    data object BookLookupFailed : FormEvent
    /** 書籍の2段目のバーコードを読んだ */
    data object BookSecondCode : FormEvent
    data class Inserted(val target: TextTarget) : FormEvent
    data object NotFound : FormEvent
}

/**
 * 追加・編集で共通の入力フォームの ViewModel（設計書 4.1）。
 * 追加・編集それぞれのネストグラフにスコープし、撮影・スキャン・文字を拾う画面と下書きを共有する。
 */
abstract class ItemFormViewModel(
    private val bookLookup: BookLookup,
    private val coverDownloader: CoverDownloader,
    tagRepository: TagRepository,
    protected val itemRepository: ItemRepository,
    private val barcodeRepository: BarcodeRepository,
    protected val photoStorage: PhotoStorage,
    private val stillBarcodeReader: StillBarcodeReader,
    private val textRecognizer: ProductTextRecognizer,
) : ViewModel() {

    protected val _state = MutableStateFlow(FormUiState())
    val state: StateFlow<FormUiState> = _state.asStateFlow()

    private val _events = Channel<FormEvent>(Channel.BUFFERED)
    val events: Flow<FormEvent> = _events.receiveAsFlow()

    /** タグの選択肢（設計書 3.10） */
    val tags: StateFlow<List<Tag>> = tagRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** メーカー名・アドレスの入力候補の元になる登録済みの値 */
    val makerCandidates: StateFlow<List<String>> = itemRepository.observeMakers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val addressCandidates: StateFlow<List<String>> = itemRepository.observeAddresses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    protected var initialDraft: ItemDraft = ItemDraft()
    private var lastMaster: BarcodeMaster? = null
    private var saved = false

    protected abstract suspend fun persist(draft: ItemDraft, photoPath: String?, newPhotoCommitted: Boolean): Long

    fun newCaptureFile(): File = photoStorage.newCaptureFile()

    fun updateDraft(transform: (ItemDraft) -> ItemDraft) = setDraft(transform(_state.value.draft))

    /** 種類（設計書 3.12）。名前などの見出しが変わるだけで、入力した値はそのまま */
    fun setKind(kind: ItemKind) = updateDraft { it.copy(kind = kind) }

    /** 製造年月日（出版年月日）。利用者が直したら自動入力の色を外す */
    fun setManufactureDate(date: PartialDate?) {
        _state.update { it.copy(autofilledDate = false) }
        updateDraft { it.copy(manufactureDate = date) }
    }

    /** 名前の欄を利用者が直したら、自動入力の色を外す */
    fun updateText(target: TextTarget, value: String) {
        _state.update { it.copy(autofilled = it.autofilled - target) }
        setDraft(_state.value.draft.withText(target, value))
    }

    protected fun setDraft(draft: ItemDraft) {
        _state.update {
            it.copy(
                draft = draft,
                dirty = draft != initialDraft,
                showNameError = it.showNameError && draft.officialName.isBlank(),
            )
        }
    }

    protected fun emit(event: FormEvent) {
        _events.trySend(event)
    }

    // ---------- バーコード（F12） ----------

    fun onBarcode(code: ScannedCode) {
        viewModelScope.launch { applyBarcode(code) }
    }

    /**
     * バーコードを入れる（設計書 3.6・3.13）。
     * 1. 台帳にあれば、その値を空欄に入れる。
     * 2. 台帳になく ISBN なら、書籍DBから書籍名・著者・出版社・出版年月日を取り出して空欄に入れる。
     * ISBN なら、見つかったかどうかにかかわらず種類を「書籍」にする。
     */
    private suspend fun applyBarcode(code: ScannedCode) {
        _state.update { it.copy(barcodeCandidates = emptyList()) }
        val isJan = code.format == BarcodeFormat.JAN
        if (isJan && Isbn.isBookSecondCode(code.value)) {
            emit(FormEvent.BookSecondCode)
            return
        }
        val isbn = isJan && Isbn.isIsbn13(code.value)
        val draft = _state.value.draft.copy(barcode = code.value, barcodeFormat = code.format.name)
        setDraft(if (isbn) draft.copy(kind = ItemKind.BOOK) else draft)
        if (!_state.value.isEdit) {
            val count = itemRepository.findByBarcode(code.value).size
            _state.update { it.copy(duplicateCount = count) }
        }
        val master = barcodeRepository.find(code.value)
        lastMaster = master
        when {
            master != null -> applyFound(master) { FormEvent.Autofilled(canOverwrite = it) }
            isbn -> lookUpBook(code.value)
        }
    }

    private suspend fun lookUpBook(isbn: String) {
        _state.update { it.copy(lookingUpBook = true) }
        try {
            lookUpBookNow(isbn)
        } finally {
            _state.update { it.copy(lookingUpBook = false) }
        }
    }

    private suspend fun lookUpBookNow(isbn: String) {
        val result = bookLookup.lookup(isbn)
        // 調べている間に別のバーコードに変わっていたら使わない
        if (_state.value.draft.barcode != isbn) return
        when (result) {
            is BookLookupResult.Found -> {
                val info = result.info
                val master = BarcodeMaster(
                    barcode = isbn,
                    format = BarcodeFormat.JAN,
                    officialName = info.title,
                    shortName = info.authors,
                    maker = info.publisher,
                    kind = ItemKind.BOOK,
                    manufactureDate = info.published,
                )
                lastMaster = master
                // 写真がまだなければ、表紙の画像を品物の写真にする（撮影した写真は置き換えない）
                val withCover = info.coverUrl?.let { useCover(it, isbn) } ?: false
                applyFound(master) { FormEvent.BookFilled(info.source, canOverwrite = it, withCover = withCover) }
            }
            BookLookupResult.NotFound -> emit(FormEvent.BookNotFound)
            BookLookupResult.Failed -> emit(FormEvent.BookLookupFailed)
        }
    }

    /** 表紙の画像を取って一時ファイルにし、下書きの写真にする。入れたら true */
    private suspend fun useCover(url: String, isbn: String): Boolean {
        if (_state.value.draft.currentPhoto != null) return false
        val bytes = coverDownloader.download(url) ?: return false
        val file = photoStorage.saveDownloadedImage(bytes) ?: return false
        val draft = _state.value.draft
        // 取っている間に写真を撮った・別のバーコードにしたときは使わない
        if (draft.currentPhoto != null || draft.barcode != isbn) {
            file.delete()
            return false
        }
        setDraft(draft.copy(photoTempPath = file.path))
        _state.update { it.copy(textPick = TextPickState()) }
        return true
    }

    /** 空欄だけに入れ、入れた欄の色を変える。入力済みで違う値の欄があれば「上書きする」を出す */
    private fun applyFound(master: BarcodeMaster, event: (canOverwrite: Boolean) -> FormEvent) {
        val result = DraftRules.applyMaster(_state.value.draft, master)
        setDraft(result.draft)
        _state.update { it.copy(autofilled = it.autofilled + result.filled, autofilledDate = it.autofilledDate || result.dateFilled) }
        if (result.anyFilled || result.hasConflicts) emit(event(result.hasConflicts))
    }

    /** お知らせの「上書きする」 */
    fun overwriteFromMaster() {
        val master = lastMaster ?: return
        setDraft(DraftRules.overwriteWithMaster(_state.value.draft, master))
        _state.update {
            it.copy(
                autofilled = it.autofilled + TextTarget.entries.filter { t -> master.valueFor(t).isNotBlank() },
                autofilledDate = it.autofilledDate || master.manufactureDate != null,
            )
        }
    }

    fun clearBarcode() {
        lastMaster = null
        _state.update { it.copy(duplicateCount = 0) }
        setDraft(_state.value.draft.copy(barcode = "", barcodeFormat = ""))
    }

    // ---------- 写真 ----------

    /**
     * 撮影した写真を下書きに入れる。
     * 撮影から追加（F1）では写真に写った JAN・QR も読み取る。
     * 入力から追加（F2）では続けて保存する。
     */
    fun usePhoto(file: File, readBarcode: Boolean, thenSave: Boolean) {
        if (_state.value.processingPhoto || _state.value.saving) return
        _state.update { it.copy(processingPhoto = true) }
        viewModelScope.launch {
            try {
                photoStorage.normalizeCapture(file)
                _state.value.draft.photoTempPath?.let { old -> if (old != file.path) photoStorage.delete(old) }
                setDraft(_state.value.draft.copy(photoTempPath = file.path))
                _state.update { it.copy(textPick = TextPickState()) }
                if (readBarcode && _state.value.draft.barcode.isBlank()) {
                    val codes = photoStorage.loadBitmap(file.path)?.let { stillBarcodeReader.read(it) }.orEmpty()
                    when {
                        codes.size == 1 -> applyBarcode(codes.single())
                        codes.size > 1 -> _state.update { it.copy(barcodeCandidates = codes) }
                    }
                }
            } finally {
                _state.update { it.copy(processingPhoto = false) }
            }
            if (thenSave) saveNow()
        }
    }

    // ---------- 保存 ----------

    /** 商品名正式名称は必須（設計書 5.5） */
    fun validate(): Boolean {
        val ok = _state.value.draft.officialName.isNotBlank()
        if (!ok) {
            _state.update { it.copy(showNameError = true) }
            emit(FormEvent.NameRequired)
        }
        return ok
    }

    fun requestSave() {
        if (_state.value.saving || !validate()) return
        viewModelScope.launch { saveNow() }
    }

    private suspend fun saveNow() {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true) }
        var committed: String? = null
        try {
            val draft = _state.value.draft
            committed = draft.photoTempPath?.let { photoStorage.commit(it) }
            val id = persist(draft.copy(photoTempPath = null), committed ?: draft.photoPath, committed != null)
            saved = true
            emit(FormEvent.Saved(id, isNew = !_state.value.isEdit))
        } catch (e: Exception) {
            // DB への保存に失敗したら、移した写真は消す（設計書 6.2・6.4）
            committed?.let { photoStorage.delete(it) }
            _state.update { s -> s.copy(draft = s.draft.copy(photoTempPath = null)) }
            emit(FormEvent.SaveFailed)
        } finally {
            _state.update { it.copy(saving = false) }
        }
    }

    // ---------- 写真から文字を拾う（F14） ----------

    /** 同じ写真なら2回目は読み直さない */
    fun loadText() {
        val photo = _state.value.draft.currentPhoto ?: return
        val current = _state.value.textPick
        if (current.photo == photo && (current.loading || current.bitmap != null)) return
        _state.update { it.copy(textPick = TextPickState(photo = photo, loading = true)) }
        viewModelScope.launch {
            val result = runCatching {
                val bitmap = photoStorage.loadBitmap(photo) ?: error("photo not found")
                bitmap to textRecognizer.recognize(bitmap)
            }
            _state.update {
                if (it.textPick.photo != photo) return@update it
                it.copy(
                    textPick = result.fold(
                        onSuccess = { (bmp, lines) -> TextPickState(photo = photo, bitmap = bmp, lines = lines) },
                        onFailure = { TextPickState(photo = photo, failed = true) },
                    ),
                )
            }
        }
    }

    fun toggleLine(index: Int) = _state.update {
        val tp = it.textPick
        val selected = if (index in tp.selected) tp.selected - index else tp.selected + index
        it.copy(textPick = tp.copy(selected = selected, pickedText = DraftRules.joinSelected(tp.lines, selected)))
    }

    fun setPickedText(value: String) = _state.update { it.copy(textPick = it.textPick.copy(pickedText = value)) }

    fun clearSelection() = _state.update { it.copy(textPick = it.textPick.copy(selected = emptyList(), pickedText = "")) }

    /** 入れる先に文字があり、モード未指定なら true（置き換える／後ろに足すを聞く） */
    fun needsInsertConfirm(target: TextTarget): Boolean = _state.value.draft.text(target).isNotBlank()

    fun applyPicked(target: TextTarget, mode: InsertMode) {
        val text = _state.value.textPick.pickedText
        if (text.isBlank()) return
        _state.update { it.copy(autofilled = it.autofilled - target) }
        setDraft(DraftRules.insertText(_state.value.draft, target, text, mode))
        clearSelection()
        emit(FormEvent.Inserted(target))
    }

    override fun onCleared() {
        // 保存せずに離れたら、撮影した一時ファイルを消す（残っても起動時の後始末で消える）
        if (!saved) _state.value.draft.photoTempPath?.let { photoStorage.resolve(it).delete() }
    }

    private fun BarcodeMaster.valueFor(target: TextTarget) = when (target) {
        TextTarget.OFFICIAL_NAME -> officialName
        TextTarget.SHORT_NAME -> shortName
        TextTarget.MAKER -> maker
    }
}

@HiltViewModel
class AddItemViewModel @Inject constructor(
    bookLookup: BookLookup,
    coverDownloader: CoverDownloader,
    tagRepository: TagRepository,
    itemRepository: ItemRepository,
    barcodeRepository: BarcodeRepository,
    photoStorage: PhotoStorage,
    stillBarcodeReader: StillBarcodeReader,
    textRecognizer: ProductTextRecognizer,
) : ItemFormViewModel(bookLookup, coverDownloader, tagRepository, itemRepository, barcodeRepository, photoStorage, stillBarcodeReader, textRecognizer) {

    /** 追加（F1・F2 共通）：入庫日＝今日、数量＝1 */
    fun start(flow: AddFlow, prefill: ScannedCode?) {
        if (_state.value.initialized) return
        val draft = ItemDraft.newDefault(itemRepository.today())
        initialDraft = draft
        _state.value = FormUiState(
            initialized = true,
            mode = if (flow == AddFlow.PHOTO_FIRST) FormMode.ADD_PHOTO_FIRST else FormMode.ADD_FORM_FIRST,
            draft = draft,
        )
        prefill?.let(::onBarcode)
    }

    override suspend fun persist(draft: ItemDraft, photoPath: String?, newPhotoCommitted: Boolean): Long =
        itemRepository.insert(draft, photoPath)
}

@HiltViewModel
class EditItemViewModel @Inject constructor(
    bookLookup: BookLookup,
    coverDownloader: CoverDownloader,
    tagRepository: TagRepository,
    itemRepository: ItemRepository,
    barcodeRepository: BarcodeRepository,
    photoStorage: PhotoStorage,
    stillBarcodeReader: StillBarcodeReader,
    textRecognizer: ProductTextRecognizer,
) : ItemFormViewModel(bookLookup, coverDownloader, tagRepository, itemRepository, barcodeRepository, photoStorage, stillBarcodeReader, textRecognizer) {
    private var itemId: Long = 0
    private var createdAt: Long = 0
    private var started = false

    fun start(id: Long) {
        if (started) return
        started = true
        viewModelScope.launch {
            val item = itemRepository.getById(id)
            if (item == null) {
                emit(FormEvent.NotFound)
                return@launch
            }
            itemId = id
            createdAt = item.createdAt
            val draft = ItemDraft.from(item)
            initialDraft = draft
            _state.value = FormUiState(initialized = true, mode = FormMode.EDIT, draft = draft)
        }
    }

    /** 新しい写真は DB 更新が成功してから旧写真を消す（設計書 3.4） */
    override suspend fun persist(draft: ItemDraft, photoPath: String?, newPhotoCommitted: Boolean): Long {
        val oldPhoto = initialDraft.photoPath
        itemRepository.update(itemId, draft, photoPath, createdAt)
        if (newPhotoCommitted && oldPhoto != null && oldPhoto != photoPath) photoStorage.delete(oldPhoto)
        return itemId
    }
}
