package com.clydecole.capask4ui.ui

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.clydecole.capask4ui.BuildConfig
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.update.ReleaseNoteItem
import com.clydecole.capask4ui.update.ReleaseNoteTag
import com.clydecole.capask4ui.update.ReleaseNotes
import com.clydecole.capask4ui.update.UpdateInstallResult
import com.clydecole.capask4ui.update.UpdateInstaller
import com.clydecole.capask4ui.update.UpdateLevel
import com.clydecole.capask4ui.update.UpdateManager
import com.clydecole.capask4ui.update.UpdateManifest
import com.clydecole.capask4ui.ui.settings.HintFadeMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private const val PullHoldMillis = 100L
private const val ProgressAnimMillis = 600

/** Appends the three dots in code so localized resources never carry the ellipsis. */
@Composable
private fun fetchingLabel(): String = stringResource(R.string.update_state_fetching) + "..."

private enum class UpdateDialogProblem { Permission, Missing, Install }

/** Shared rule for back / scrim / drag / 返回 circle dismissal. */
internal fun isUpdateDismissible(state: UpdateManager.UpdateState?): Boolean {
    if (state == null) return false
    if (state.manifest.updateLevel == UpdateLevel.FORCE) return false
    return state is UpdateManager.UpdateState.Idle ||
        state is UpdateManager.UpdateState.Ready ||
        state is UpdateManager.UpdateState.Failed
}

@StringRes
private fun updateTitleRes(level: UpdateLevel): Int = when (level) {
    UpdateLevel.OPTIONAL -> R.string.update_title_optional
    UpdateLevel.IMPORTANT -> R.string.update_title_important
    UpdateLevel.FORCE -> R.string.update_title_force
}

@StringRes
private fun failureMessageRes(reason: UpdateManager.FailureReason): Int = when (reason) {
    UpdateManager.FailureReason.START -> R.string.update_error_start
    UpdateManager.FailureReason.DOWNLOAD -> R.string.update_error_download
    UpdateManager.FailureReason.VERIFY -> R.string.update_error_verifying
    UpdateManager.FailureReason.STORAGE -> R.string.update_error_storage
    UpdateManager.FailureReason.FETCH -> R.string.update_error_fetch
}

@StringRes
private fun problemMessageRes(problem: UpdateDialogProblem): Int = when (problem) {
    UpdateDialogProblem.Permission -> R.string.update_permission_hint
    UpdateDialogProblem.Missing -> R.string.update_error_missing
    UpdateDialogProblem.Install -> R.string.update_error_install
}

@StringRes
private fun releaseNoteTagLabelRes(tag: ReleaseNoteTag): Int = when (tag) {
    ReleaseNoteTag.ADD -> R.string.update_tag_add
    ReleaseNoteTag.PERF -> R.string.update_tag_perf
    ReleaseNoteTag.FIX -> R.string.update_tag_fix
    ReleaseNoteTag.REMOVE -> R.string.update_tag_remove
    ReleaseNoteTag.REFACTOR -> R.string.update_tag_refactor
    ReleaseNoteTag.SEC -> R.string.update_tag_sec
    ReleaseNoteTag.DOC -> R.string.update_tag_doc
    ReleaseNoteTag.DROP -> R.string.update_tag_drop
}

private fun formatBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    val kb = 1024.0
    return when {
        safe >= 1024L * 1024L * 1024L ->
            String.format(Locale.US, "%.1f GB", safe / (kb * kb * kb))
        safe >= 1024L * 1024L ->
            String.format(Locale.US, "%.1f MB", safe / (kb * kb))
        safe >= 1024L -> String.format(Locale.US, "%.1f KB", safe / kb)
        else -> "$safe B"
    }
}

/**
 * Update prompt shown on launch.
 *
 * - `optional` opens [UpdateSheet], a draggable bottom sheet.
 * - `important` opens [UpdateScreen] full-screen and relies on MainActivity's floating
 *   返回 circle for dismissal.
 * - `force` opens [UpdateScreen] full-screen, blocking back and offering only update / exit.
 */
@Composable
internal fun UpdateDialog(
    state: UpdateManager.UpdateState,
    onDownload: (background: Boolean) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onLater: () -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val manifest = state.manifest
    val dismissible = isUpdateDismissible(state)
    var problem by remember(manifest.versionCode, state is UpdateManager.UpdateState.Ready) {
        mutableStateOf<UpdateDialogProblem?>(null)
    }

    val install: () -> Unit = {
        val ready = state as? UpdateManager.UpdateState.Ready
        if (ready != null) {
            problem = when (UpdateInstaller.install(context, ready.pending.apkFile)) {
                UpdateInstallResult.Started -> null
                UpdateInstallResult.NeedsInstallPermission -> {
                    UpdateInstaller.openInstallPermissionSettings(context)
                    UpdateDialogProblem.Permission
                }
                UpdateInstallResult.ApkMissing -> UpdateDialogProblem.Missing
                UpdateInstallResult.Failed -> UpdateDialogProblem.Install
            }
        }
    }

    val cellular = rememberIsCellular()
    val showCellularBanner = cellular && when (state) {
        is UpdateManager.UpdateState.Idle,
        is UpdateManager.UpdateState.Downloading,
        is UpdateManager.UpdateState.Paused -> true
        else -> false
    }
    val notes = remember(manifest.changelog) { ReleaseNotes.parse(manifest.changelog) }
    val openWifiSettings: () -> Unit = { launchWifiSettings(context) }

    when (manifest.updateLevel) {
        UpdateLevel.OPTIONAL -> UpdateSheet(
            state = state,
            notes = notes,
            problem = problem,
            dismissible = dismissible,
            showCellularBanner = showCellularBanner,
            onOpenWifiSettings = openWifiSettings,
            onDownload = onDownload,
            onPause = onPause,
            onResume = onResume,
            onCancel = onCancel,
            onRetry = onRetry,
            onLater = onLater,
            onExit = onExit,
            onInstall = install,
        )

        UpdateLevel.IMPORTANT,
        UpdateLevel.FORCE -> UpdateScreen(
            state = state,
            notes = notes,
            problem = problem,
            dismissible = dismissible,
            showCellularBanner = showCellularBanner,
            onOpenWifiSettings = openWifiSettings,
            onDownload = onDownload,
            onPause = onPause,
            onResume = onResume,
            onCancel = onCancel,
            onRetry = onRetry,
            onLater = onLater,
            onExit = onExit,
            onInstall = install,
        )
    }
}

/**
 * `optional` bottom sheet: always occupies 80% of the screen height, scrolls its content
 * internally, and keeps the action bar pinned at the bottom. Drag handle, drag-down / scrim /
 * back dismissal close it with a [HintFadeMillis] exit animation before calling [onLater].
 */
@Composable
private fun UpdateSheet(
    state: UpdateManager.UpdateState,
    notes: ReleaseNotes,
    problem: UpdateDialogProblem?,
    dismissible: Boolean,
    showCellularBanner: Boolean,
    onOpenWifiSettings: () -> Unit,
    onDownload: (Boolean) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onLater: () -> Unit,
    onExit: () -> Unit,
    onInstall: () -> Unit,
) {
    val colors = LocalCapAskColors.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(HintFadeMillis),
        label = "UpdateSheetAlpha",
    )
    val slide by animateFloatAsState(
        targetValue = if (visible) 0f else 1f,
        animationSpec = tween(HintFadeMillis),
        label = "UpdateSheetSlide",
    )
    val dragOffset = remember { Animatable(0f) }
    val closeOffsetPx = with(density) { 96.dp.toPx() }
    val draggingUpRef = remember { booleanArrayOf(false) }
    val pullHoldStartMs = remember { longArrayOf(0L) }
    val scrolledContentRef = remember { booleanArrayOf(false) }

    val dismiss: () -> Unit = {
        if (dismissible && !closing) {
            closing = true
            visible = false
            scope.launch {
                delay(HintFadeMillis.toLong())
                onLater()
            }
        }
    }

    // Only explicit actions (後臺更新 / 稍後再說) or dragging down may close the optional sheet.
    BackHandler(enabled = true) { }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sheetHeight = maxHeight * 0.80f
        val closeThresholdPx = with(density) { (sheetHeight / 3f).toPx() }

        val settleDrag: (Float) -> Unit = { velocityY ->
            val movingUp = draggingUpRef[0] || velocityY < 0f
            draggingUpRef[0] = false
            if (dragOffset.value > closeThresholdPx && !movingUp) {
                dismiss()
            } else {
                scope.launch { dragOffset.animateTo(0f) }
            }
        }

        val dragModifier = if (dismissible) {
            Modifier.pointerInput(dismissible, closing, closeThresholdPx) {
                detectVerticalDragGestures(
                    onDragStart = { draggingUpRef[0] = false },
                    onVerticalDrag = { change, dragAmount ->
                        if (dragOffset.value > 0f || dragAmount > 0f) {
                            if (dragAmount < -0.5f) {
                                draggingUpRef[0] = true
                            } else if (dragAmount > 0.5f) {
                                draggingUpRef[0] = false
                            }
                            change.consume()
                            scope.launch {
                                dragOffset.snapTo(
                                    (dragOffset.value + dragAmount).coerceAtLeast(0f)
                                )
                            }
                        }
                    },
                    onDragEnd = { settleDrag(0f) },
                    onDragCancel = {
                        draggingUpRef[0] = false
                        scope.launch { dragOffset.animateTo(0f) }
                    },
                )
            }
        } else {
            Modifier
        }

        val sheetNestedScroll = remember(dismissible, closing, closeThresholdPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (!dismissible || closing) return Offset.Zero
                    val current = dragOffset.value
                    if (current > 0f && available.y < 0f) {
                        if (available.y < -0.5f) draggingUpRef[0] = true
                        val consumedY = available.y.coerceAtLeast(-current)
                        scope.launch { dragOffset.snapTo((current + consumedY).coerceAtLeast(0f)) }
                        return Offset(0f, consumedY)
                    }
                    if (current <= 0f && available.y < 0f) {
                        pullHoldStartMs[0] = 0L
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (!dismissible || closing || source != NestedScrollSource.UserInput) {
                        return Offset.Zero
                    }
                    if (consumed.y != 0f) {
                        scrolledContentRef[0] = true
                    }
                    if (available.y > 0f) {
                        if (dragOffset.value <= 0f && scrolledContentRef[0]) {
                            val now = SystemClock.uptimeMillis()
                            if (pullHoldStartMs[0] == 0L) {
                                pullHoldStartMs[0] = now
                                return Offset(0f, available.y)
                            }
                            if (now - pullHoldStartMs[0] < PullHoldMillis) {
                                return Offset(0f, available.y)
                            }
                        }
                        if (available.y > 0.5f) draggingUpRef[0] = false
                        scope.launch {
                            dragOffset.snapTo((dragOffset.value + available.y).coerceAtLeast(0f))
                        }
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    pullHoldStartMs[0] = 0L
                    scrolledContentRef[0] = false
                    if (!dismissible || closing || dragOffset.value <= 0f) return Velocity.Zero
                    settleDrag(available.y)
                    return available
                }
            }
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = 0.42f * alpha))
                // Swallow taps on the scrim so outside taps neither close the sheet nor hit main UI.
                .pointerInput(Unit) { detectTapGestures(onTap = {}) },
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(sheetHeight)
                .graphicsLayer {
                    translationY = dragOffset.value + slide * closeOffsetPx
                    this.alpha = alpha
                }
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(colors.panel)
                .navigationBarsPadding()
                .nestedScroll(sheetNestedScroll)
                .then(dragModifier)
                // Swallow taps on the sheet background so they don't fall through.
                .pointerInput(Unit) { detectTapGestures(onTap = {}) },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 4.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(colors.border),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = true)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                UpdatePromptContent(
                    state = state,
                    notes = notes,
                    problem = problem,
                    showCellularBanner = showCellularBanner,
                    onOpenWifiSettings = onOpenWifiSettings,
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            UpdateActions(
                state = state,
                onDownload = onDownload,
                onPause = onPause,
                onResume = onResume,
                onCancel = onCancel,
                onRetry = onRetry,
                onLater = dismiss,
                onExit = onExit,
                onInstall = onInstall,
            )
        }
    }
}

/**
 * `important` / `force` full-screen prompt. Drawn in the Activity window (not a Dialog) so the
 * floating 返回 circle can sit above it; `force` consumes back and never dismisses.
 */
@Composable
private fun UpdateScreen(
    state: UpdateManager.UpdateState,
    notes: ReleaseNotes,
    problem: UpdateDialogProblem?,
    dismissible: Boolean,
    showCellularBanner: Boolean,
    onOpenWifiSettings: () -> Unit,
    onDownload: (Boolean) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onLater: () -> Unit,
    onExit: () -> Unit,
    onInstall: () -> Unit,
) {
    val colors = LocalCapAskColors.current
    val level = state.manifest.updateLevel
    val statusBarTop = androidx.compose.foundation.layout.WindowInsets
        .statusBars
        .asPaddingValues()
        .calculateTopPadding()
    // On important the floating 返回 circle occupies the top-left corner: status bar + 16dp
    // top padding + 56dp circle + 12dp gap.
    val topPadding = if (level == UpdateLevel.IMPORTANT) {
        statusBarTop + 84.dp
    } else {
        statusBarTop + 16.dp
    }

    BackHandler(enabled = true) {
        if (dismissible) onLater()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .pointerInput(Unit) { detectTapGestures(onTap = {}) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = topPadding, bottom = 16.dp),
            ) {
                UpdatePromptContent(
                    state = state,
                    notes = notes,
                    problem = problem,
                    showCellularBanner = showCellularBanner,
                    onOpenWifiSettings = onOpenWifiSettings,
                )
            }
            if (state !is UpdateManager.UpdateState.Verifying) {
                CardDivider()
            }
            UpdateActions(
                state = state,
                onDownload = onDownload,
                onPause = onPause,
                onResume = onResume,
                onCancel = onCancel,
                onRetry = onRetry,
                onLater = onLater,
                onExit = onExit,
                onInstall = onInstall,
            )
        }
    }
}

@Composable
private fun UpdatePromptContent(
    state: UpdateManager.UpdateState,
    notes: ReleaseNotes,
    problem: UpdateDialogProblem?,
    showCellularBanner: Boolean,
    onOpenWifiSettings: () -> Unit,
) {
    val manifest = state.manifest
    val colors = LocalCapAskColors.current
    val level = manifest.updateLevel

    Column(modifier = Modifier.fillMaxWidth()) {
        UpdateHeader(manifest)
        if (level == UpdateLevel.FORCE) {
            Spacer(modifier = Modifier.height(16.dp))
            ForceReasonCard(manifest.forceUpdateMessage)
        }
        if (showCellularBanner) {
            Spacer(modifier = Modifier.height(12.dp))
            CellularBanner(onOpenWifiSettings = onOpenWifiSettings)
        }
        if (state !is UpdateManager.UpdateState.Idle) {
            Spacer(modifier = Modifier.height(12.dp))
            UpdateStateCard(state)
        }
        if (notes.raw.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            ReleaseNotesCard(notes)
        }
        if (problem != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(problemMessageRes(problem)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.danger,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdateHeader(manifest: UpdateManifest) {
    val colors = LocalCapAskColors.current
    val halo = lerp(colors.primary, Color.White, 0.28f)
    val iconBrush = Brush.linearGradient(listOf(colors.primary, halo))

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(iconBrush),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_download),
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(updateTitleRes(manifest.updateLevel)),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (manifest.updateLevel == UpdateLevel.FORCE) {
                    Spacer(modifier = Modifier.height(6.dp))
                    StatusPill(
                        text = stringResource(R.string.update_badge_force),
                        container = colors.infoContainer,
                        content = colors.onInfoContainer,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(colors.control)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.update_info_version,
                        BuildConfig.VERSION_NAME,
                        manifest.versionName,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.onControl,
                )
            }
            MetaText(text = formatBytes(manifest.sizeBytes))
            val releaseDate = manifest.releaseDate.trim()
            if (releaseDate.isNotEmpty()) {
                MetaText(text = releaseDate)
            }
        }
    }
}

@Composable
private fun MetaText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = LocalCapAskColors.current.muted,
        modifier = Modifier.padding(vertical = 5.dp),
    )
}

@Composable
private fun ForceReasonCard(forceUpdateMessage: String) {
    val fallback = stringResource(R.string.update_force_reason_default)
    val body = forceUpdateMessage.trim().ifEmpty { fallback }
    SectionCard(title = stringResource(R.string.update_force_reason_title)) {
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun CellularBanner(onOpenWifiSettings: () -> Unit) {
    val colors = LocalCapAskColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.infoContainer)
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.update_cellular_warning),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onInfoContainer,
            modifier = Modifier.weight(1f),
        )
        ActionPill(
            text = stringResource(R.string.update_action_wifi_settings),
            onClick = onOpenWifiSettings,
        )
    }
}

private data class TransferProgress(
    val downloaded: Long,
    val total: Long,
)

@Composable
private fun SmoothProgressBar(
    fraction: Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = ProgressAnimMillis, easing = FastOutSlowInEasing),
        label = "UpdateDownloadProgress",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(trackColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = -size.width * (1f - animatedFraction)
                }
                .clip(RoundedCornerShape(4.dp))
                .background(color),
        )
    }
}

@Composable
private fun UpdateStateCard(state: UpdateManager.UpdateState) {
    val colors = LocalCapAskColors.current
    val transfer = when (state) {
        is UpdateManager.UpdateState.Downloading -> TransferProgress(
            downloaded = state.downloadedBytes,
            total = state.totalBytes,
        )
        is UpdateManager.UpdateState.Paused -> TransferProgress(
            downloaded = state.downloadedBytes,
            total = state.totalBytes,
        )
        else -> null
    }

    if (transfer != null) {
        val fraction = if (transfer.total > 0L) {
            (transfer.downloaded.toFloat() / transfer.total.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val titleRes = if (state is UpdateManager.UpdateState.Paused) {
            R.string.update_state_paused
        } else {
            R.string.update_state_downloading
        }
        SectionCard(title = stringResource(titleRes)) {
            SmoothProgressBar(
                fraction = fraction,
                color = MaterialTheme.colorScheme.primary,
                trackColor = colors.control,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(
                    R.string.update_progress_line,
                    (fraction * 100f).toInt(),
                    formatBytes(transfer.downloaded),
                    formatBytes(transfer.total),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
        return
    }

    when (state) {
        is UpdateManager.UpdateState.Fetching -> SectionCard(
            title = fetchingLabel(),
        ) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = colors.control,
            )
        }

        is UpdateManager.UpdateState.Verifying -> SectionCard(
            title = stringResource(R.string.update_state_verifying),
        ) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = colors.control,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.update_state_verifying_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }

        is UpdateManager.UpdateState.Failed -> NoticeCard(
            container = colors.dangerContainer,
            content = colors.onDangerContainer,
            title = stringResource(R.string.update_state_failed_title),
            body = stringResource(failureMessageRes(state.reason)),
            icon = {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = colors.onDangerContainer,
                    modifier = Modifier.size(22.dp),
                )
            },
        )

        is UpdateManager.UpdateState.Ready -> NoticeCard(
            container = colors.successContainer,
            content = colors.onSuccessContainer,
            title = stringResource(R.string.update_state_ready_title),
            body = stringResource(R.string.update_dialog_ready),
            icon = {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = colors.onSuccessContainer,
                    modifier = Modifier.size(22.dp),
                )
            },
        )

        is UpdateManager.UpdateState.Idle,
        is UpdateManager.UpdateState.Fetching,
        is UpdateManager.UpdateState.Downloading,
        is UpdateManager.UpdateState.Paused -> Unit
    }
}

@Composable
private fun NoticeCard(
    container: Color,
    content: Color,
    title: String,
    body: String,
    icon: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(container)
            .padding(18.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            icon()
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = content,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = content,
        )
    }
}

@Composable
private fun ReleaseNotesCard(notes: ReleaseNotes) {
    SectionCard(title = stringResource(R.string.update_notes_title)) {
        ReleaseNotesContent(notes)
    }
}

/** The plain-text or tagged bullet list shared by [ReleaseNotesCard] and the 更新 page dialog. */
@Composable
internal fun ReleaseNotesContent(notes: ReleaseNotes) {
    val colors = LocalCapAskColors.current
    if (!notes.hasTags) {
            Text(
                text = notes.raw,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text(
                text = stringResource(R.string.update_notes_count, notes.itemCount),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                notes.items.forEach { item ->
                    when (item) {
                        is ReleaseNoteItem.Tagged -> Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            StatusPill(
                                text = stringResource(releaseNoteTagLabelRes(item.tag)),
                                container = colors.primary,
                                content = colors.onPrimary,
                            )
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        is ReleaseNoteItem.Plain -> Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                            )
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
}

@Composable
private fun UpdateActions(
    state: UpdateManager.UpdateState,
    onDownload: (Boolean) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onLater: () -> Unit,
    onExit: () -> Unit,
    onInstall: () -> Unit,
) {
    if (state is UpdateManager.UpdateState.Verifying) return
    val level = state.manifest.updateLevel

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        when (state) {
            is UpdateManager.UpdateState.Idle -> {
                PrimaryButton(
                    text = stringResource(R.string.update_action_install),
                    onClick = { onDownload(false) },
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (level == UpdateLevel.FORCE) {
                    SecondaryButton(
                        text = stringResource(R.string.update_action_exit),
                        onClick = onExit,
                    )
                } else {
                    SecondaryButton(
                        text = stringResource(R.string.update_action_background),
                        onClick = { onDownload(true) },
                    )
                }
            }

            is UpdateManager.UpdateState.Downloading -> {
                PrimaryButton(
                    text = stringResource(R.string.update_action_pause),
                    onClick = onPause,
                )
                if (level != UpdateLevel.FORCE) {
                    Spacer(modifier = Modifier.height(10.dp))
                    SecondaryButton(
                        text = stringResource(R.string.update_action_cancel),
                        onClick = onCancel,
                    )
                }
            }

            is UpdateManager.UpdateState.Paused -> {
                PrimaryButton(
                    text = stringResource(R.string.update_action_resume),
                    onClick = onResume,
                )
                if (level != UpdateLevel.FORCE) {
                    Spacer(modifier = Modifier.height(10.dp))
                    SecondaryButton(
                        text = stringResource(R.string.update_action_cancel),
                        onClick = onCancel,
                    )
                }
            }

            is UpdateManager.UpdateState.Fetching -> PrimaryButton(
                text = fetchingLabel(),
                onClick = {},
                enabled = false,
            )

            is UpdateManager.UpdateState.Verifying -> Unit

            is UpdateManager.UpdateState.Failed -> PrimaryButton(
                text = stringResource(R.string.update_action_retry),
                onClick = onRetry,
            )

            is UpdateManager.UpdateState.Ready -> {
                PrimaryButton(
                    text = stringResource(R.string.update_action_install_now),
                    onClick = onInstall,
                )
                if (level != UpdateLevel.FORCE) {
                    Spacer(modifier = Modifier.height(10.dp))
                    SecondaryButton(
                        text = stringResource(R.string.update_action_later),
                        onClick = onLater,
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberIsCellular(): Boolean {
    val context = LocalContext.current
    var cellular by remember { mutableStateOf(isCellularNetwork(context)) }
    DisposableEffect(context) {
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val handler = Handler(Looper.getMainLooper())
        val callback = object : ConnectivityManager.NetworkCallback() {
            private fun refresh() {
                handler.post { cellular = isCellularNetwork(appContext) }
            }

            override fun onAvailable(network: Network) = refresh()
            override fun onLost(network: Network) = refresh()
            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) = refresh()
        }
        val registered = manager?.let { cm ->
            runCatching { cm.registerDefaultNetworkCallback(callback) }.isSuccess
        } ?: false
        onDispose {
            if (registered) {
                try {
                    manager.unregisterNetworkCallback(callback)
                } catch (_: Exception) {
                    // The callback is already gone, or connectivity service is unavailable.
                }
            }
        }
    }
    return cellular
}

private fun isCellularNetwork(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
    return runCatching {
        val network = manager.activeNetwork ?: return@runCatching false
        val capabilities = manager.getNetworkCapabilities(network) ?: return@runCatching false
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }.getOrDefault(false)
}

private fun launchWifiSettings(context: Context) {
    val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        // No Wi-Fi settings activity on this device; the banner button is a no-op.
    }
}
