package io.github.gambantein.whovtmgmt.domain

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SuggestionsTest {
    private val makers = listOf("佐藤工業", "山田製作所", "東邦ツール", "北川化成", "日本精機", "佐藤精工")

    @Test fun emptyInputShowsNothing() {
        assertThat(Suggestions.filter(makers, "")).isEmpty()
        assertThat(Suggestions.filter(makers, "  ")).isEmpty()
    }

    @Test fun containsMatchWithPrefixFirst() {
        assertThat(Suggestions.filter(makers, "精")).containsExactly("日本精機", "佐藤精工").inOrder()
        assertThat(Suggestions.filter(listOf("日本精工", "精工舎"), "精工")).containsExactly("精工舎", "日本精工").inOrder()
    }

    @Test fun exactValueIsNotSuggested() {
        assertThat(Suggestions.filter(makers, "佐藤工業")).isEmpty()
        assertThat(Suggestions.filter(makers, "佐藤")).containsExactly("佐藤工業", "佐藤精工").inOrder()
    }

    @Test fun ignoresWidthCaseAndKana() {
        val addresses = listOf("A-01-03", "A-01-04", "B-02-05")
        assertThat(Suggestions.filter(addresses, "ａ－０１")).containsExactly("A-01-03", "A-01-04").inOrder()
        assertThat(Suggestions.filter(listOf("ナカムラ製作所"), "なかむら")).containsExactly("ナカムラ製作所")
        assertThat(Suggestions.filter(listOf("ACME Tools"), "acme")).containsExactly("ACME Tools")
    }

    @Test fun limitedToFive() {
        val many = (1..9).map { "A-0$it" }
        assertThat(Suggestions.filter(many, "A-")).hasSize(5)
    }
}
