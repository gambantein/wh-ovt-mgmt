package io.github.gambantein.whovtmgmt.domain

import io.github.gambantein.whovtmgmt.domain.model.BarcodeMaster
import io.github.gambantein.whovtmgmt.domain.model.ItemDraft
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.domain.model.RecognizedLine
import io.github.gambantein.whovtmgmt.domain.model.TextTarget

/** 台帳の自動入力の結果 */
data class MasterApplyResult(
    val draft: ItemDraft,
    /** 台帳の値を入れた欄 */
    val filled: Set<TextTarget>,
    /** 入力済みで台帳の値と違うため、書き換えなかった欄 */
    val conflicts: Set<TextTarget>,
    /** 製造年月日（出版年月日）を入れた */
    val dateFilled: Boolean = false,
    /** 製造年月日が入力済みで台帳の値と違うため、書き換えなかった */
    val dateConflict: Boolean = false,
) {
    val anyFilled: Boolean get() = filled.isNotEmpty() || dateFilled
    val hasConflicts: Boolean get() = conflicts.isNotEmpty() || dateConflict
}

enum class InsertMode { REPLACE, APPEND }

/** 下書きに関するルール（設計書 3.6・5.5.1） */
object DraftRules {

    /**
     * 台帳（または書籍DB）の値を「空欄だけ」に入れる。入力済みの欄は書き換えない。
     * 台帳の種類が「書籍」なら、種類も「書籍」にする。
     */
    fun applyMaster(draft: ItemDraft, master: BarcodeMaster): MasterApplyResult {
        var result = if (master.kind == ItemKind.BOOK) draft.copy(kind = ItemKind.BOOK) else draft
        val filled = mutableSetOf<TextTarget>()
        val conflicts = mutableSetOf<TextTarget>()
        for (target in TextTarget.entries) {
            val masterValue = master.text(target)
            if (masterValue.isBlank()) continue
            val current = draft.text(target)
            when {
                current.isBlank() -> {
                    result = result.withText(target, masterValue)
                    filled += target
                }
                current != masterValue -> conflicts += target
            }
        }
        var dateFilled = false
        var dateConflict = false
        master.manufactureDate?.let { date ->
            when (draft.manufactureDate) {
                null -> {
                    result = result.copy(manufactureDate = date)
                    dateFilled = true
                }
                date -> Unit
                else -> dateConflict = true
            }
        }
        return MasterApplyResult(result, filled, conflicts, dateFilled, dateConflict)
    }

    /** 「上書きする」を選んだとき：台帳に値がある欄はすべて台帳の値にする */
    fun overwriteWithMaster(draft: ItemDraft, master: BarcodeMaster): ItemDraft {
        val texts = TextTarget.entries.fold(draft) { d, target ->
            val v = master.text(target)
            if (v.isBlank()) d else d.withText(target, v)
        }
        return texts.copy(
            kind = if (master.kind == ItemKind.BOOK) ItemKind.BOOK else texts.kind,
            manufactureDate = master.manufactureDate ?: texts.manufactureDate,
        )
    }

    /** 選んだ行を、選んだ順に半角スペースでつなぐ */
    fun joinSelected(lines: List<RecognizedLine>, selected: List<Int>): String =
        selected.mapNotNull { lines.getOrNull(it)?.text?.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    /** 写真から拾った文字を欄に入れる。後ろに足すときは半角スペースで区切る */
    fun insertText(draft: ItemDraft, target: TextTarget, text: String, mode: InsertMode): ItemDraft {
        val value = text.trim()
        if (value.isEmpty()) return draft
        val current = draft.text(target)
        val next = when {
            mode == InsertMode.REPLACE || current.isBlank() -> value
            else -> "${current.trimEnd()} $value"
        }
        return draft.withText(target, next)
    }

    private fun BarcodeMaster.text(target: TextTarget) = when (target) {
        TextTarget.OFFICIAL_NAME -> officialName
        TextTarget.SHORT_NAME -> shortName
        TextTarget.MAKER -> maker
    }
}
