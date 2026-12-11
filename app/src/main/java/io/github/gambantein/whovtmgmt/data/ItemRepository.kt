package io.github.gambantein.whovtmgmt.data

import androidx.room.withTransaction
import io.github.gambantein.whovtmgmt.data.db.AppDatabase
import io.github.gambantein.whovtmgmt.data.db.BarcodeMasterEntity
import io.github.gambantein.whovtmgmt.data.db.ItemEntity
import io.github.gambantein.whovtmgmt.data.photo.PhotoStorage
import io.github.gambantein.whovtmgmt.domain.model.Item
import io.github.gambantein.whovtmgmt.domain.model.ItemDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ItemRepository @Inject constructor(
    private val db: AppDatabase,
    private val photoStorage: PhotoStorage,
    private val clock: Clock,
) {
    private val itemDao get() = db.itemDao()
    private val masterDao get() = db.barcodeMasterDao()

    fun observeAll(): Flow<List<Item>> = itemDao.observeAll().map { list -> list.map { it.toModel() } }

    fun observeById(id: Long): Flow<Item?> = itemDao.observeById(id).map { it?.toModel() }

    suspend fun getById(id: Long): Item? = itemDao.getWithTagById(id)?.toModel()

    suspend fun findByBarcode(barcode: String): List<Item> =
        if (barcode.isBlank()) emptyList() else itemDao.findByBarcode(barcode).map { it.toModel() }

    suspend fun allPhotoPaths(): List<String> = itemDao.allPhotoPaths()

    fun observeMakers(): Flow<List<String>> = itemDao.observeMakers()

    fun observeAddresses(): Flow<List<String>> = itemDao.observeAddresses()

    /** 登録。バーコードがあれば同じトランザクションで台帳も更新する（設計書 6.4） */
    suspend fun insert(draft: ItemDraft, photoPath: String?): Long {
        val now = clock.millis()
        return db.withTransaction {
            val id = itemDao.insert(draft.toEntity(id = 0, photoPath = photoPath, createdAt = now, updatedAt = now))
            upsertMaster(draft, now)
            id
        }
    }

    suspend fun update(id: Long, draft: ItemDraft, photoPath: String?, createdAt: Long) {
        val now = clock.millis()
        db.withTransaction {
            itemDao.update(draft.toEntity(id = id, photoPath = photoPath, createdAt = createdAt, updatedAt = now))
            upsertMaster(draft, now)
        }
    }

    /** 削除。DB 削除が成功したら写真も消す。台帳は残す（設計書 6.5） */
    suspend fun delete(id: Long): Boolean {
        val item = itemDao.getById(id) ?: return false
        val deleted = itemDao.deleteById(id) > 0
        if (deleted) item.photoPath?.let { photoStorage.delete(it) }
        return deleted
    }

    /** 入庫。成功したら新しい数量を返す */
    suspend fun stockIn(id: Long): Int? {
        val changed = itemDao.stockIn(id, today(), clock.millis())
        return if (changed > 0) itemDao.getById(id)?.quantity else null
    }

    /** 出庫。在庫がなければ null */
    suspend fun stockOut(id: Long): Int? {
        val changed = itemDao.stockOut(id, today(), clock.millis())
        return if (changed > 0) itemDao.getById(id)?.quantity else null
    }

    fun today(): LocalDate = LocalDate.now(clock)

    private suspend fun upsertMaster(draft: ItemDraft, now: Long) {
        if (draft.barcode.isBlank() || draft.officialName.isBlank()) return
        masterDao.upsert(
            BarcodeMasterEntity(
                barcode = draft.barcode,
                format = draft.barcodeFormat,
                officialName = draft.officialName.trim(),
                shortName = draft.shortName.trim(),
                maker = draft.maker.trim(),
                updatedAt = now,
                kind = draft.kind.name,
                manufactureDate = draft.manufactureDate?.toIso(),
            ),
        )
    }

    private fun ItemDraft.toEntity(id: Long, photoPath: String?, createdAt: Long, updatedAt: Long) = ItemEntity(
        id = id,
        officialName = officialName.trim(),
        shortName = shortName.trim(),
        maker = maker.trim(),
        inboundDate = inboundDate,
        outboundDate = outboundDate,
        quantity = quantity,
        address = address.trim(),
        note = note.trim(),
        photoPath = photoPath,
        barcode = barcode,
        barcodeFormat = if (barcode.isBlank()) "" else barcodeFormat,
        createdAt = createdAt,
        updatedAt = updatedAt,
        tagId = tagId,
        kind = kind.name,
        manufactureDate = manufactureDate?.toIso(),
    )
}
