package io.github.gambantein.whovtmgmt.data.barcode

import io.github.gambantein.whovtmgmt.data.db.AppDatabase
import io.github.gambantein.whovtmgmt.domain.model.BarcodeMaster
import javax.inject.Inject
import javax.inject.Singleton

/** バーコード台帳の読み出し。書き込みは ItemRepository が品物の保存と同じトランザクションで行う */
@Singleton
class BarcodeRepository @Inject constructor(private val db: AppDatabase) {
    suspend fun find(barcode: String): BarcodeMaster? =
        if (barcode.isBlank()) null else db.barcodeMasterDao().find(barcode)?.toModel()
}
