package io.github.gambantein.whovtmgmt.data

import androidx.room.withTransaction
import io.github.gambantein.whovtmgmt.data.db.AppDatabase
import io.github.gambantein.whovtmgmt.data.db.TagEntity
import io.github.gambantein.whovtmgmt.domain.Suggestions
import io.github.gambantein.whovtmgmt.domain.model.Tag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class AddTagResult { ADDED, BLANK, TOO_LONG, DUPLICATE }

/** タグの追加・削除（設計書 3.10） */
@Singleton
class TagRepository @Inject constructor(private val db: AppDatabase) {
    private val tagDao get() = db.tagDao()

    fun observeAll(): Flow<List<Tag>> = tagDao.observeAll().map { list -> list.map { it.toModel() } }

    /** タグ ID → そのタグの品物の数 */
    fun observeUsage(): Flow<Map<Long, Int>> = db.itemDao().observeTagCounts().map { list -> list.associate { it.tagId to it.count } }

    /** 空・長すぎる・同じ名前（全角半角・大文字小文字・かなの違いは同じとみなす）は追加しない */
    suspend fun add(name: String): AddTagResult {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return AddTagResult.BLANK
        if (trimmed.length > Tag.MAX_NAME_LENGTH) return AddTagResult.TOO_LONG
        return db.withTransaction {
            val key = Suggestions.normalize(trimmed)
            if (tagDao.getAll().any { Suggestions.normalize(it.name) == key }) return@withTransaction AddTagResult.DUPLICATE
            tagDao.insert(TagEntity(name = trimmed, builtin = false, sortOrder = tagDao.maxSortOrder() + 1))
            AddTagResult.ADDED
        }
    }

    /** 最初から用意したタグは削除しない。使っている品物はタグなしに戻す */
    suspend fun delete(id: Long): Boolean = db.withTransaction {
        val tag = tagDao.getById(id) ?: return@withTransaction false
        if (tag.builtin) return@withTransaction false
        db.itemDao().clearTag(id)
        tagDao.deleteById(id) > 0
    }
}
