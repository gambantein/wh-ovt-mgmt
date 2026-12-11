package io.github.gambantein.whovtmgmt.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.gambantein.whovtmgmt.domain.model.Column
import io.github.gambantein.whovtmgmt.domain.model.ListSettings
import io.github.gambantein.whovtmgmt.domain.model.SortKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** 一覧のソート・表示設定（設計書 3.5）。アプリを閉じても残す */
@Singleton
class ListSettingsRepository @Inject constructor(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<ListSettings> = dataStore.data.map { prefs ->
        val sortKey = prefs[SORT_KEY]?.let { runCatching { SortKey.valueOf(it) }.getOrNull() } ?: SortKey.OFFICIAL_NAME
        val visible = Column.entries.filter { prefs[showKey(it)] ?: it.defaultVisible }.toSet()
        ListSettings(
            sortKey = sortKey,
            ascending = prefs[SORT_ASCENDING] ?: true,
            visibleColumns = visible.ifEmpty { setOf(Column.OFFICIAL_NAME) },
        )
    }

    suspend fun setSort(key: SortKey, ascending: Boolean) {
        dataStore.edit {
            it[SORT_KEY] = key.name
            it[SORT_ASCENDING] = ascending
        }
    }

    /** 復元（F16）：並べ替えと表示設定をまとめて置き換える */
    suspend fun replace(settings: ListSettings) {
        dataStore.edit { prefs ->
            prefs[SORT_KEY] = settings.sortKey.name
            prefs[SORT_ASCENDING] = settings.ascending
            val visible = settings.visibleColumns.ifEmpty { setOf(Column.OFFICIAL_NAME) }
            Column.entries.forEach { prefs[showKey(it)] = it in visible }
        }
    }

    /** 最低1項目は表示する。最後の1つは OFF にしない */
    suspend fun setColumnVisible(column: Column, visible: Boolean) {
        dataStore.edit { prefs ->
            if (!visible) {
                val othersVisible = Column.entries.filter { it != column }.count { prefs[showKey(it)] ?: it.defaultVisible }
                if (othersVisible == 0) return@edit
            }
            prefs[showKey(column)] = visible
        }
    }

    private companion object {
        val SORT_KEY = stringPreferencesKey("sort_key")
        val SORT_ASCENDING = booleanPreferencesKey("sort_ascending")
        fun showKey(column: Column) = booleanPreferencesKey("show_${column.name.lowercase()}")
    }
}
