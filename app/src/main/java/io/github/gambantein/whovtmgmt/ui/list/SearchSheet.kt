package io.github.gambantein.whovtmgmt.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.gambantein.whovtmgmt.R
import io.github.gambantein.whovtmgmt.domain.DateRange
import io.github.gambantein.whovtmgmt.domain.SearchCriteria
import io.github.gambantein.whovtmgmt.domain.TagCondition
import io.github.gambantein.whovtmgmt.domain.TextMatch
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.domain.model.Tag
import io.github.gambantein.whovtmgmt.ui.common.display
import io.github.gambantein.whovtmgmt.ui.common.labelRes
import io.github.gambantein.whovtmgmt.ui.theme.AppColors
import java.time.LocalDate

/** SC-13 検索（設計書 5.10）。条件はすべて満たすもの（AND）で絞り込む */
@Composable
fun SearchSheet(
    initial: SearchCriteria,
    tags: List<Tag>,
    onApply: (SearchCriteria) -> Unit,
    onClear: () -> Unit,
) {
    var c by remember(initial) { mutableStateOf(initial) }
    Column(Modifier.fillMaxWidth()) {
    // 条件は縦にスクロールし、ボタンは常に見えるよう下に固定する
    Column(
        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.search_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.search_note), style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub)

        // 書籍のときの見出しも併記する（設計書 3.12）
        TextCondition(
            label = stringResource(R.string.column_official_name_dual),
            value = c.officialName,
            match = c.officialNameMatch,
            onValue = { c = c.copy(officialName = it) },
            onMatch = { c = c.copy(officialNameMatch = it) },
        )
        TextCondition(
            label = stringResource(R.string.column_short_name_dual),
            value = c.shortName,
            match = c.shortNameMatch,
            onValue = { c = c.copy(shortName = it) },
            onMatch = { c = c.copy(shortNameMatch = it) },
        )

        Text(stringResource(R.string.column_tag), style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = c.tag == TagCondition.Any,
                onClick = { c = c.copy(tag = TagCondition.Any) },
                label = { Text(stringResource(R.string.search_tag_any)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
                selected = c.tag == TagCondition.Untagged,
                onClick = { c = c.copy(tag = TagCondition.Untagged) },
                label = { Text(stringResource(R.string.search_tag_none)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            tags.forEach { tag ->
                FilterChip(
                    selected = c.tag == TagCondition.Is(tag.id),
                    onClick = { c = c.copy(tag = TagCondition.Is(tag.id)) },
                    label = { Text(tag.name) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        Text(stringResource(R.string.column_kind), style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = c.kind == null,
                onClick = { c = c.copy(kind = null) },
                label = { Text(stringResource(R.string.search_tag_any)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            listOf(ItemKind.BOOK, ItemKind.OTHER).forEach { kind ->
                FilterChip(
                    selected = c.kind == kind,
                    onClick = { c = c.copy(kind = kind) },
                    label = { Text(stringResource(kind.labelRes())) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        RangeCondition(stringResource(R.string.field_inbound_date), c.inbound) { c = c.copy(inbound = it) }
        RangeCondition(stringResource(R.string.field_outbound_date), c.outbound) { c = c.copy(outbound = it) }
    }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            OutlinedButton(
                onClick = {
                    c = SearchCriteria()
                    onClear()
                },
                modifier = Modifier.weight(1f).height(56.dp),
            ) { Text(stringResource(R.string.search_clear)) }
            Button(
                onClick = { onApply(c) },
                enabled = c.isValid,
                modifier = Modifier.weight(1f).height(56.dp),
            ) { Text(stringResource(R.string.search_apply)) }
        }
    }
}

@Composable
private fun TextCondition(label: String, value: String, match: TextMatch, onValue: (String) -> Unit, onMatch: (TextMatch) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValue,
            label = { Text(label) },
            singleLine = true,
            trailingIcon = if (value.isNotEmpty()) {
                { IconButton(onClick = { onValue("") }) { Icon(Icons.Filled.Close, null) } }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = match == TextMatch.CONTAINS, onClick = { onMatch(TextMatch.CONTAINS) }, label = { Text(stringResource(R.string.match_contains)) })
            FilterChip(selected = match == TextMatch.EXACT, onClick = { onMatch(TextMatch.EXACT) }, label = { Text(stringResource(R.string.match_exact)) })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeCondition(label: String, range: DateRange, onChange: (DateRange) -> Unit) {
    var picking by remember { mutableStateOf<Boolean?>(null) } // true=開始日, false=終了日
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub)
        Row(verticalAlignment = Alignment.CenterVertically) {
            DateButton(stringResource(R.string.search_from), range.from, Modifier.weight(1f), onPick = { picking = true }, onClear = { onChange(range.copy(from = null)) })
            Text("〜", modifier = Modifier.padding(horizontal = 6.dp))
            DateButton(stringResource(R.string.search_to), range.to, Modifier.weight(1f), onPick = { picking = false }, onClear = { onChange(range.copy(to = null)) })
        }
        if (range.isInverted) {
            Text(stringResource(R.string.search_range_inverted), color = AppColors.Danger, style = MaterialTheme.typography.bodyMedium)
        }
    }
    picking?.let { isFrom ->
        val initial = if (isFrom) range.from else range.to
        val state = rememberDatePickerState(initialSelectedDateMillis = initial?.let { it.toEpochDay() * MILLIS_PER_DAY })
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                TextButton(onClick = {
                    val picked = state.selectedDateMillis?.let { LocalDate.ofEpochDay(Math.floorDiv(it, MILLIS_PER_DAY)) }
                    onChange(if (isFrom) range.copy(from = picked) else range.copy(to = picked))
                    picking = null
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun DateButton(label: String, date: LocalDate?, modifier: Modifier, onPick: () -> Unit, onClear: () -> Unit) {
    OutlinedButton(onClick = onPick, modifier = modifier.heightIn(min = 48.dp)) {
        Icon(Icons.Filled.CalendarToday, null)
        Spacer(Modifier.width(6.dp))
        Text(date?.display() ?: label, modifier = Modifier.weight(1f), maxLines = 1)
        if (date != null) {
            IconButton(onClick = onClear, modifier = Modifier.width(32.dp)) { Icon(Icons.Filled.Close, null) }
        }
    }
}

private const val MILLIS_PER_DAY = 86_400_000L

/** 一覧の上に出す、検索条件の要約 */
@Composable
fun searchSummary(c: SearchCriteria, tags: List<Tag>): String {
    val res = LocalResources.current
    val parts = mutableListOf<String>()
    fun text(labelRes: Int, value: String, match: TextMatch) {
        if (value.isBlank()) return
        val label = res.getString(labelRes)
        parts += if (match == TextMatch.CONTAINS) {
            res.getString(R.string.summary_text_contains, label, value.trim())
        } else {
            res.getString(R.string.summary_text_exact, label, value.trim())
        }
    }
    fun range(labelRes: Int, r: DateRange) {
        if (r.isEmpty) return
        parts += res.getString(R.string.summary_range, res.getString(labelRes), r.from?.display() ?: "", r.to?.display() ?: "")
    }
    text(R.string.column_official_name_dual, c.officialName, c.officialNameMatch)
    text(R.string.column_short_name_dual, c.shortName, c.shortNameMatch)
    when (val t = c.tag) {
        TagCondition.Any -> Unit
        TagCondition.Untagged -> parts += res.getString(R.string.summary_untagged)
        is TagCondition.Is -> parts += res.getString(R.string.summary_tag, tags.firstOrNull { it.id == t.tagId }?.name ?: "?")
    }
    c.kind?.let { parts += res.getString(R.string.summary_kind, res.getString(it.labelRes())) }
    range(R.string.field_inbound_date, c.inbound)
    range(R.string.field_outbound_date, c.outbound)
    return parts.joinToString("・")
}
