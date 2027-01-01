package com.clydecole.capask4ui.ui.logs

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.history.AskHistoryStore
import com.clydecole.capask4ui.history.AskRecord
import com.clydecole.capask4ui.history.AskSessionStore
import com.clydecole.capask4ui.logging.Diagnostics
import com.clydecole.capask4ui.ui.CapAskTheme
import com.clydecole.capask4ui.ui.CardDivider
import com.clydecole.capask4ui.ui.DangerButton
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.SecondaryButton
import com.clydecole.capask4ui.ui.SectionCard
import com.clydecole.capask4ui.ui.SectionCardTitle
import com.clydecole.capask4ui.ui.SettingsDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Which page of the 日誌 panel is showing. Back always moves one step towards [Home]. */
enum class LogsPage { Home, List }

/**
 * `日誌` panel: a full-screen sibling of 設定, opened from the settings entry and rendered by
 * `MainActivity` with the same floating 返回 circle. The record detail is a popup over this
 * panel, not another page.
 */
@Composable
fun LogsScreen(
    page: LogsPage,
    onOpenList: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val stored by AskHistoryStore.records.collectAsState()
    val latest by AskSessionStore.latest.collectAsState()
    val records = remember(stored, latest) { mergeRecords(stored, latest) }
    val scope = rememberCoroutineScope()

    var refresh by remember { mutableStateOf(0) }
    var historySize by remember { mutableStateOf(0L) }
    var diagnosticSize by remember { mutableStateOf(0L) }
    var deleteTarget by remember { mutableStateOf<DeleteTarget?>(null) }
    var detailOpen by remember { mutableStateOf(false) }
    var detailId by remember { mutableStateOf<Long?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageVisible by remember { mutableStateOf(false) }
    var messageVersion by remember { mutableIntStateOf(0) }

    fun showMessage(text: String) {
        message = text
        messageVisible = true
        messageVersion++
    }

    LaunchedEffect(records, refresh) {
        historySize = AskHistoryStore.sizeBytes()
    }
    LaunchedEffect(records.isEmpty()) {
        if (records.isEmpty()) detailOpen = false
    }
    LaunchedEffect(refresh) {
        diagnosticSize = Diagnostics.logFile(context).length()
    }
    LaunchedEffect(messageVersion) {
        if (messageVersion > 0) {
            delay(2000)
            messageVisible = false
        }
    }

    BackHandler(enabled = !detailOpen && deleteTarget == null, onBack = onBack)

    CapAskTheme {
        Box(modifier = Modifier.fillMaxSize()) {
            LogsScaffold {
                when (page) {
                    LogsPage.Home -> LogsHome(
                        modifier = Modifier.weight(1f),
                        latest = records.firstOrNull(),
                        recordCount = records.size,
                        historySize = historySize,
                        diagnosticSize = diagnosticSize,
                        onOpenLatest = {
                            if (records.isNotEmpty()) {
                                detailId = records.first().id
                                detailOpen = true
                            }
                        },
                        onOpenList = onOpenList,
                        onShareDiagnostic = {
                            runCatching {
                                shareDiagnosticLog(context, Diagnostics.logFile(context))
                            }
                        },
                        onDeleteDiagnostic = { deleteTarget = DeleteTarget.Diagnostic },
                        onDeleteHistory = { deleteTarget = DeleteTarget.History },
                        onShowMessage = { showMessage(it) },
                    )

                    LogsPage.List -> LogListScreen(
                        modifier = Modifier.weight(1f),
                        records = records,
                        onOpenDetail = { id ->
                            detailId = id
                            detailOpen = true
                        },
                    )
                }
            }

            TransientMessage(
                message = message,
                visible = messageVisible,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp),
            )
        }

        if (detailOpen) {
            LogDetailDialog(
                records = records,
                initialId = detailId,
                onDismiss = { detailOpen = false },
            )
        }

        deleteTarget?.let { target ->
            val isHistory = target == DeleteTarget.History
            SettingsDialog(
                title = if (isHistory) {
                    stringResource(R.string.logs_delete_history_title)
                } else {
                    stringResource(R.string.logs_delete_diagnostic_title)
                },
                subtitle = if (isHistory) {
                    stringResource(R.string.logs_delete_history_message)
                } else {
                    stringResource(R.string.logs_delete_diagnostic_message)
                },
                onDismissRequest = { deleteTarget = null },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SecondaryButton(
                        text = stringResource(R.string.action_cancel),
                        onClick = { deleteTarget = null },
                        modifier = Modifier.weight(1f),
                    )
                    DangerButton(
                        text = stringResource(R.string.action_delete),
                        onClick = {
                            deleteTarget = null
                            if (isHistory) {
                                scope.launch {
                                    runCatching { AskHistoryStore.deleteAll() }
                                    AskSessionStore.clear()
                                    refresh++
                                }
                            } else {
                                Diagnostics.clear(context)
                                refresh++
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TransientMessage(
    message: String?,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapAskColors.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 2 },
        exit = fadeOut(tween(400)) + slideOutVertically(tween(400)) { it / 2 },
    ) {
        Surface(
            shape = RoundedCornerShape(100.dp),
            color = colors.panel,
            border = BorderStroke(1.dp, colors.border),
            shadowElevation = 4.dp,
        ) {
            Text(
                text = message.orEmpty(),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun LogsHome(
    modifier: Modifier,
    latest: AskRecord?,
    recordCount: Int,
    historySize: Long,
    diagnosticSize: Long,
    onOpenLatest: () -> Unit,
    onOpenList: () -> Unit,
    onShareDiagnostic: () -> Unit,
    onDeleteDiagnostic: () -> Unit,
    onDeleteHistory: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val colors = LocalCapAskColors.current
    val noRecordsMessage = stringResource(R.string.logs_no_records_message)
    val noDiagnosticMessage = stringResource(R.string.logs_no_diagnostic_message)
    val sizeLabel = stringResource(R.string.logs_size)
    val noRecords = stringResource(R.string.logs_no_records)
    val noFile = stringResource(R.string.logs_no_file)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard(
            title = stringResource(R.string.logs_user_logs),
            titleContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionCardTitle(stringResource(R.string.logs_user_logs))
                    Spacer(modifier = Modifier.weight(1f))
                    if (recordCount > 0) {
                        InfoPill(stringResource(R.string.logs_view_details))
                    }
                }
            },
            footer = {
                LogsCaptionRow(
                    label = sizeLabel,
                    value = formatBytes(historySize),
                )
            },
        ) {
            LogsInfoRow(
                label = stringResource(R.string.logs_latest),
                value = latest?.let { formatDateTime(it.createdAt) } ?: noRecords,
                onClick = if (latest != null) onOpenLatest else null,
            )
            CardDivider()
            LogsInfoRow(
                label = stringResource(R.string.logs_list),
                value = stringResource(R.string.logs_record_count, recordCount),
                onClick = onOpenList,
            )
        }

        SectionCard(
            title = stringResource(R.string.logs_diagnostic_logs),
            footer = {
                LogsCaptionRow(
                    label = sizeLabel,
                    value = if (diagnosticSize > 0L) formatBytes(diagnosticSize) else noFile,
                )
            },
        ) {
            Text(
                text = stringResource(R.string.logs_diagnostic_description),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
            Spacer(modifier = Modifier.height(14.dp))
        }

        SectionCard(title = stringResource(R.string.logs_export_delete_title)) {
            LogsExportRow(
                title = stringResource(R.string.logs_export_diagnostic),
                subtitle = if (diagnosticSize > 0L) {
                    stringResource(R.string.logs_export_diagnostic_subtitle)
                } else {
                    noFile
                },
                enabled = diagnosticSize > 0L,
                onClick = onShareDiagnostic,
            )
            Spacer(modifier = Modifier.height(8.dp))
            LogsDeleteRow(
                label = stringResource(R.string.logs_delete_user),
                dimmed = recordCount <= 0,
                onClick = {
                    if (recordCount > 0) {
                        onDeleteHistory()
                    } else {
                        onShowMessage(noRecordsMessage)
                    }
                },
            )
            CardDivider()
            LogsDeleteRow(
                label = stringResource(R.string.logs_delete_diagnostic),
                dimmed = diagnosticSize <= 0L,
                onClick = {
                    if (diagnosticSize > 0L) {
                        onDeleteDiagnostic()
                    } else {
                        onShowMessage(noDiagnosticMessage)
                    }
                },
            )
        }
    }
}

private enum class DeleteTarget { Diagnostic, History }

private fun mergeRecords(stored: List<AskRecord>, latest: AskRecord?): List<AskRecord> {
    val merged = if (latest == null) {
        stored
    } else {
        listOf(latest) + stored.filterNot { it.id == latest.id }
    }
    return merged.sortedByDescending { it.createdAt }
}
