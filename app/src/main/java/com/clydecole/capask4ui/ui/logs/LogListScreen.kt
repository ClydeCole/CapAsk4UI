package com.clydecole.capask4ui.ui.logs

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.KeyAction
import com.clydecole.capask4ui.history.AskRecord
import com.clydecole.capask4ui.ui.CardDivider
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.labelRes
import com.clydecole.capask4ui.ui.noRippleClickable
import com.clydecole.capask4ui.ui.settings.SegmentSelector

private enum class LogFilter {
    All,
    Xml,
    Screenshot,
    Success,
    Failure,
}

@StringRes
private fun LogFilter.labelRes(): Int = when (this) {
    LogFilter.All -> R.string.logs_filter_all
    LogFilter.Xml -> R.string.action_xml
    LogFilter.Screenshot -> R.string.action_screenshot
    LogFilter.Success -> R.string.logs_filter_success
    LogFilter.Failure -> R.string.logs_filter_failure
}

/**
 * Filterable history list: sticky date headers, then one row per round. The row carries the
 * complete summary (time, mode, status, answer preview, total time) so a user can find a round
 * without opening every entry.
 */
@Composable
internal fun LogListScreen(
    modifier: Modifier,
    records: List<AskRecord>,
    onOpenDetail: (Long) -> Unit,
) {
    var filter by remember { mutableStateOf(LogFilter.All) }
    val filtered = remember(records, filter) {
        records.filter { filter.matches(it) }
    }

    val options = LogFilter.entries
    val labels = options.map { stringResource(it.labelRes()) }

    Column(modifier = modifier.fillMaxWidth()) {
        SegmentSelector(
            options = options,
            selectedIndex = options.indexOf(filter),
            label = { labels[options.indexOf(it)] },
            onSelect = { filter = it },
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Text(
                text = if (records.isEmpty()) {
                    stringResource(R.string.logs_empty)
                } else {
                    stringResource(R.string.logs_empty_filter)
                },
                style = MaterialTheme.typography.bodySmall,
                color = LocalCapAskColors.current.muted,
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                filtered
                    .groupBy { formatDayKey(it.createdAt) }
                    .forEach { (dayKey, dayRecords) ->
                        stickyHeader(key = "date-$dayKey") {
                            DayHeader(millis = dayRecords.first().createdAt)
                        }
                        items(
                            items = dayRecords,
                            key = { it.id },
                        ) { record ->
                            LogListRow(record = record, onClick = { onOpenDetail(record.id) })
                        }
                    }
            }
        }
    }
}

@Composable
private fun DayHeader(millis: Long) {
    val colors = LocalCapAskColors.current
    Text(
        text = formatDayLabel(millis),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .padding(vertical = 10.dp),
    )
}

@Composable
private fun LogListRow(record: AskRecord, onClick: () -> Unit) {
    val colors = LocalCapAskColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .noRippleClickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatTime(record.createdAt),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(record.mode.labelRes()),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (record.isSuccess) {
                        stringResource(R.string.logs_filter_success)
                    } else {
                        stringResource(R.string.logs_filter_failure)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (record.isSuccess) colors.success else colors.danger,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            val replyText = record.answer ?: record.error ?: stringResource(R.string.logs_no_reply)
            Text(
                text = replyText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatDuration(record.totalMs),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
    }
    CardDivider()
}

private fun LogFilter.matches(record: AskRecord): Boolean = when (this) {
    LogFilter.All -> true
    LogFilter.Xml -> record.mode == KeyAction.XML
    LogFilter.Screenshot -> record.mode == KeyAction.SCREENSHOT
    LogFilter.Success -> record.isSuccess
    LogFilter.Failure -> !record.isSuccess
}
