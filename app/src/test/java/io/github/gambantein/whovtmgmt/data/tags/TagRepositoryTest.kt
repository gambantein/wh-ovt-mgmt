package io.github.gambantein.whovtmgmt.data.tags

import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.gambantein.whovtmgmt.data.AddTagResult
import io.github.gambantein.whovtmgmt.data.ItemRepository
import io.github.gambantein.whovtmgmt.data.TagRepository
import io.github.gambantein.whovtmgmt.domain.ItemSorter
import io.github.gambantein.whovtmgmt.domain.model.ItemDraft
import io.github.gambantein.whovtmgmt.domain.model.SortKey
import io.github.gambantein.whovtmgmt.domain.model.Tag
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.inject.Inject

/** タグの追加・削除のルールと、タグでの並べ替え（設計書 3.10） */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class)
class TagRepositoryTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject lateinit var tags: TagRepository
    @Inject lateinit var items: ItemRepository

    @Before
    fun setUp() = hilt.inject()

    private fun tagId(name: String) = runBlocking { tags.observeAll().first().single { it.name == name }.id }

    @Test
    fun builtInTagsArePresentInOrder(): Unit = runBlocking {
        val all = tags.observeAll().first()
        assertThat(all.map { it.name }).containsExactlyElementsIn(Tag.BUILT_IN).inOrder()
        assertThat(all.all { it.builtIn }).isTrue()
    }

    @Test
    fun addValidatesNameAndAppendsAtTheEnd(): Unit = runBlocking {
        assertThat(tags.add("  ")).isEqualTo(AddTagResult.BLANK)
        assertThat(tags.add("あ".repeat(21))).isEqualTo(AddTagResult.TOO_LONG)
        assertThat(tags.add("ｃｄ")).isEqualTo(AddTagResult.DUPLICATE) // 全角でも「CD」と同じ
        assertThat(tags.add("ぷらもでる")).isEqualTo(AddTagResult.DUPLICATE) // ひらがなでも「プラモデル」と同じ
        assertThat(tags.add(" ボードゲーム ")).isEqualTo(AddTagResult.ADDED)
        val all = tags.observeAll().first()
        assertThat(all.last().name).isEqualTo("ボードゲーム")
        assertThat(all.last().builtIn).isFalse()
    }

    @Test
    fun builtInTagsCannotBeDeleted(): Unit = runBlocking {
        assertThat(tags.delete(tagId("小説"))).isFalse()
        assertThat(tags.observeAll().first().map { it.name }).contains("小説")
    }

    @Test
    fun deletingAUserTagUntagsItsItems(): Unit = runBlocking {
        tags.add("ボードゲーム")
        val id = tagId("ボードゲーム")
        val itemId = items.insert(ItemDraft(officialName = "カタン", tagId = id), null)
        assertThat(tags.observeUsage().first()[id]).isEqualTo(1)
        assertThat(items.getById(itemId)!!.tagName).isEqualTo("ボードゲーム")

        assertThat(tags.delete(id)).isTrue()
        val item = items.getById(itemId)!!
        assertThat(item.tagId).isNull()
        assertThat(item.tagName).isNull()
    }

    @Test
    fun sortByTagUsesTagOrderAndPutsUntaggedLast(): Unit = runBlocking {
        items.insert(ItemDraft(officialName = "雑誌A", tagId = tagId("雑誌")), null)
        items.insert(ItemDraft(officialName = "タグなし"), null)
        items.insert(ItemDraft(officialName = "小説A", tagId = tagId("小説")), null)
        items.insert(ItemDraft(officialName = "CD A", tagId = tagId("CD")), null)
        val all = items.observeAll().first()
        assertThat(ItemSorter.sort(all, SortKey.TAG, ascending = true).map { it.officialName })
            .containsExactly("小説A", "CD A", "雑誌A", "タグなし").inOrder()
        assertThat(ItemSorter.sort(all, SortKey.TAG, ascending = false).map { it.officialName })
            .containsExactly("雑誌A", "CD A", "小説A", "タグなし").inOrder()
    }
}
