package io.github.gambantein.whovtmgmt.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** 設計書 3.3 */
@Dao
interface ItemDao {
    @Query("SELECT items.*, tags.name AS tag_name, tags.sort_order AS tag_order FROM items LEFT JOIN tags ON items.tag_id = tags.id")
    fun observeAll(): Flow<List<ItemWithTag>>

    @Query("SELECT items.*, tags.name AS tag_name, tags.sort_order AS tag_order FROM items LEFT JOIN tags ON items.tag_id = tags.id WHERE items.id = :id")
    fun observeById(id: Long): Flow<ItemWithTag?>

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun getById(id: Long): ItemEntity?

    @Query("SELECT items.*, tags.name AS tag_name, tags.sort_order AS tag_order FROM items LEFT JOIN tags ON items.tag_id = tags.id WHERE items.id = :id")
    suspend fun getWithTagById(id: Long): ItemWithTag?

    /** スキャン検索・重複の確認 */
    @Query("SELECT items.*, tags.name AS tag_name, tags.sort_order AS tag_order FROM items LEFT JOIN tags ON items.tag_id = tags.id WHERE items.barcode = :barcode")
    suspend fun findByBarcode(barcode: String): List<ItemWithTag>

    /** CSV（タグの名前つき） */
    @Query("SELECT items.*, tags.name AS tag_name, tags.sort_order AS tag_order FROM items LEFT JOIN tags ON items.tag_id = tags.id ORDER BY items.id")
    suspend fun getAllWithTag(): List<ItemWithTag>

    /** タグを削除するとき、そのタグの品物をタグなしに戻す */
    @Query("UPDATE items SET tag_id = NULL WHERE tag_id = :tagId")
    suspend fun clearTag(tagId: Long)

    @Query("SELECT tag_id, COUNT(*) AS count FROM items WHERE tag_id IS NOT NULL GROUP BY tag_id")
    fun observeTagCounts(): Flow<List<TagCount>>

    @Query("SELECT photo_path FROM items WHERE photo_path IS NOT NULL")
    suspend fun allPhotoPaths(): List<String>

    /** 入力候補：登録済みのメーカー名（削除した品物の分もバーコード台帳から拾う） */
    @Query(
        """SELECT maker FROM items WHERE maker != ''
           UNION SELECT maker FROM barcode_master WHERE maker != ''
           ORDER BY maker""",
    )
    fun observeMakers(): Flow<List<String>>

    /** 入力候補：登録済みのアドレス */
    @Query("SELECT DISTINCT address FROM items WHERE address != '' ORDER BY address")
    fun observeAddresses(): Flow<List<String>>

    @Insert
    suspend fun insert(item: ItemEntity): Long

    // バックアップ・復元・CSV（設計書 3.7・3.8）
    @Query("SELECT * FROM items ORDER BY id")
    suspend fun getAll(): List<ItemEntity>

    @Insert
    suspend fun insertAll(items: List<ItemEntity>)

    @Query("DELETE FROM items")
    suspend fun deleteAll()

    @Update
    suspend fun update(item: ItemEntity): Int

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    /** 入庫：数量+1 と入庫日更新を1文で原子的に実行（連打・競合対策） */
    @Query(
        """UPDATE items SET quantity = quantity + 1,
           inbound_date = :today, updated_at = :now WHERE id = :id""",
    )
    suspend fun stockIn(id: Long, today: LocalDate, now: Long): Int

    /** 出庫：数量が1以上のときだけ減らす。更新件数0なら在庫なし */
    @Query(
        """UPDATE items SET quantity = quantity - 1,
           outbound_date = :today, updated_at = :now
           WHERE id = :id AND quantity > 0""",
    )
    suspend fun stockOut(id: Long, today: LocalDate, now: Long): Int
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY sort_order, id")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY sort_order, id")
    suspend fun getAll(): List<TagEntity>

    @Query("SELECT * FROM tags WHERE id = :id")
    suspend fun getById(id: Long): TagEntity?

    @Query("SELECT COALESCE(MAX(sort_order), 0) FROM tags")
    suspend fun maxSortOrder(): Int

    @Insert
    suspend fun insert(tag: TagEntity): Long

    /** 同じ名前があれば飛ばす（最初から用意するタグの補充に使う） */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnoringDuplicates(tags: List<TagEntity>)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM tags")
    suspend fun deleteAll()
}

@Dao
interface BarcodeMasterDao {
    @Query("SELECT * FROM barcode_master WHERE barcode = :barcode")
    suspend fun find(barcode: String): BarcodeMasterEntity?

    @Upsert
    suspend fun upsert(entry: BarcodeMasterEntity)

    @Query("SELECT * FROM barcode_master ORDER BY barcode")
    suspend fun getAll(): List<BarcodeMasterEntity>

    @Insert
    suspend fun insertAll(entries: List<BarcodeMasterEntity>)

    @Query("DELETE FROM barcode_master")
    suspend fun deleteAll()
}
