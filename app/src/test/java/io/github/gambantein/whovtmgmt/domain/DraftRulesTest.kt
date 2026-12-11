package io.github.gambantein.whovtmgmt.domain

import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.domain.model.BarcodeFormat
import io.github.gambantein.whovtmgmt.domain.model.BarcodeMaster
import io.github.gambantein.whovtmgmt.domain.model.Box
import io.github.gambantein.whovtmgmt.domain.model.ItemDraft
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import io.github.gambantein.whovtmgmt.domain.model.RecognizedLine
import io.github.gambantein.whovtmgmt.domain.model.TextTarget
import org.junit.Test

class DraftRulesTest {

    private val master = BarcodeMaster("4901234567894", BarcodeFormat.JAN, "ボールベアリング 6202ZZ", "ベアリング6202", "日本精機")

    @Test fun masterFillsOnlyEmptyFields() {
        val draft = ItemDraft(officialName = "", shortName = "自分で付けた略称", maker = "")
        val result = DraftRules.applyMaster(draft, master)
        assertThat(result.draft.officialName).isEqualTo("ボールベアリング 6202ZZ")
        assertThat(result.draft.shortName).isEqualTo("自分で付けた略称")
        assertThat(result.draft.maker).isEqualTo("日本精機")
        assertThat(result.filled).containsExactly(TextTarget.OFFICIAL_NAME, TextTarget.MAKER)
        assertThat(result.conflicts).containsExactly(TextTarget.SHORT_NAME)
    }

    @Test fun bookMasterSetsKindAndFillsPublishedDate() {
        val book = BarcodeMaster(
            "9784088820194", BarcodeFormat.JAN, "ゆらぎ荘の幽奈さん 17", "ミウラタダヒロ", "集英社",
            kind = ItemKind.BOOK, manufactureDate = PartialDate(2019, 8),
        )
        val result = DraftRules.applyMaster(ItemDraft(), book)
        assertThat(result.draft.kind).isEqualTo(ItemKind.BOOK)
        assertThat(result.draft.manufactureDate).isEqualTo(PartialDate(2019, 8))
        assertThat(result.dateFilled).isTrue()
        assertThat(result.anyFilled).isTrue()
        assertThat(result.hasConflicts).isFalse()

        // 入力済みで違う日付は書き換えず、「上書きする」で置き換える
        val typed = ItemDraft(manufactureDate = PartialDate(2020, 1, 1))
        val conflict = DraftRules.applyMaster(typed, book)
        assertThat(conflict.draft.manufactureDate).isEqualTo(PartialDate(2020, 1, 1))
        assertThat(conflict.dateConflict).isTrue()
        assertThat(DraftRules.overwriteWithMaster(typed, book).manufactureDate).isEqualTo(PartialDate(2019, 8))
    }

    @Test fun otherMasterKeepsKindChosenByUser() {
        val result = DraftRules.applyMaster(ItemDraft(kind = ItemKind.BOOK), master)
        assertThat(result.draft.kind).isEqualTo(ItemKind.BOOK)
        assertThat(result.dateFilled).isFalse()
    }

    @Test fun sameValueIsNotAConflict() {
        val draft = ItemDraft(maker = "日本精機")
        val result = DraftRules.applyMaster(draft, master)
        assertThat(result.conflicts).isEmpty()
    }

    @Test fun overwriteReplacesWithMasterValues() {
        val draft = ItemDraft(shortName = "自分で付けた略称")
        assertThat(DraftRules.overwriteWithMaster(draft, master).shortName).isEqualTo("ベアリング6202")
    }

    @Test fun selectedLinesJoinInSelectionOrder() {
        val box = Box(0, 0, 1, 1)
        val lines = listOf(RecognizedLine("日本精機", box), RecognizedLine(" ボールベアリング ", box), RecognizedLine("6202ZZ", box))
        assertThat(DraftRules.joinSelected(lines, listOf(1, 2))).isEqualTo("ボールベアリング 6202ZZ")
        assertThat(DraftRules.joinSelected(lines, listOf(2, 1))).isEqualTo("6202ZZ ボールベアリング")
        assertThat(DraftRules.joinSelected(lines, listOf(9))).isEmpty()
    }

    @Test fun insertTextReplacesOrAppends() {
        val draft = ItemDraft(officialName = "ボールベアリング")
        assertThat(DraftRules.insertText(draft, TextTarget.OFFICIAL_NAME, "6202ZZ", InsertMode.APPEND).officialName)
            .isEqualTo("ボールベアリング 6202ZZ")
        assertThat(DraftRules.insertText(draft, TextTarget.OFFICIAL_NAME, "6202ZZ", InsertMode.REPLACE).officialName)
            .isEqualTo("6202ZZ")
        assertThat(DraftRules.insertText(draft, TextTarget.MAKER, "日本精機", InsertMode.APPEND).maker)
            .isEqualTo("日本精機")
    }
}
