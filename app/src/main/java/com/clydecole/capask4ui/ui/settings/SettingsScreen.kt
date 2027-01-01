package com.clydecole.capask4ui.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.KeyBindings
import com.clydecole.capask4ui.config.SettingsStore
import com.clydecole.capask4ui.config.ThemeColor
import com.clydecole.capask4ui.config.UiLanguage
import com.clydecole.capask4ui.ui.AiSettingsState
import com.clydecole.capask4ui.ui.CapAskTheme
import com.clydecole.capask4ui.ui.CardDivider
import com.clydecole.capask4ui.ui.CircleButtonSize
import com.clydecole.capask4ui.ui.DangerButton
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.PanelDangerButton
import com.clydecole.capask4ui.ui.SecondaryButton
import com.clydecole.capask4ui.ui.SettingsDialog
import com.clydecole.capask4ui.ui.noRippleClickable

/**
 * Everything the settings screen can change, in one object. Emitted on every edit and
 * persisted by `MainActivity`; there is no 儲存設定 button any more.
 */
data class SettingsDraft(
    val apiKey: String,
    val baseUrl: String,
    val model: String,
    val refreshRate: Int?,
    val uiScalePercent: Int,
    val uiLanguage: UiLanguage,
    val themeColor: ThemeColor,
    val vibration: SettingsStore.VibrationSettings,
    val keyBindings: KeyBindings,
)

/**
 * Settings screen: lets the user override the AI endpoint, model and API key that
 * were baked into the APK from `local.properties`. Values are stored on the device
 * by [com.clydecole.capask4ui.config.SettingsStore].
 *
 * The page itself is **an entry list, not a form**: AI 設定 / 按鍵綁定 / 震動 / 縮放 /
 * 螢幕幀率 open their controls in a popup ([SettingsSectionCard]), while 日誌記錄 opens a
 * full-screen panel of its own (the floating back circle returns here).
 *
 * In a managed build (`aiLocked = true`) the AI entry and its popup do not exist at all:
 * those values stay inside the APK, and only 按鍵綁定 / 幀率 / 震動 / 縮放 / 日誌記錄 remain
 * editable.
 *
 * **Every edit saves itself.** The screen emits a [SettingsDraft] through `onDraftChange` as
 * soon as something changes, so 返回 cannot lose work and there is no save / cancel pair.
 * `API Key` sits above `AI 服務` inside the AI popup on purpose — the key is what makes the
 * endpoint usable, and 「獲取模型」 needs it.
 */
@Composable
fun SettingsScreen(
    aiLocked: Boolean,
    initialApiKey: String,
    initialBaseUrl: String,
    initialModel: String,
    initialVibration: SettingsStore.VibrationSettings,
    initialKeyBindings: KeyBindings,
    initialUiScalePercent: Int,
    initialUiLanguage: UiLanguage,
    initialThemeColor: ThemeColor,
    refreshRateOptions: List<Int>,
    savedRefreshRate: Int?,
    currentRefreshRate: Int?,
    onBack: () -> Unit,
    /** Opens the full-screen 日誌 panel; the back circle there returns to this page. */
    onOpenLogs: () -> Unit,
    /** Opens the full-screen 更新 panel; the back circle there returns to this page. */
    onOpenUpdate: () -> Unit,
    /** The only commit path: called with the whole screen state on every edit. */
    onDraftChange: (SettingsDraft) -> Unit,
    onReset: () -> Unit,
) {
    CapAskTheme {
        val colors = LocalCapAskColors.current
        val focusManager = LocalFocusManager.current

        // A managed build has no AI fields on this screen, so the key must not even enter the
        // UI state. Everything else below uses these gated values, never the raw parameters.
        val openedApiKey = if (aiLocked) "" else initialApiKey
        val openedBaseUrl = if (aiLocked) "" else initialBaseUrl
        val openedModel = if (aiLocked) "" else initialModel

        // Shared with the main screen's AI popup: one object holds the key / endpoint / model.
        // Not keyed on the opened values on purpose — auto-save writes them straight back, so a
        // parent recomposition would rebuild the fields and drop the caret mid-word.
        val ai = remember { AiSettingsState(openedApiKey, openedBaseUrl, openedModel) }
        // Not keyed on savedRefreshRate for the same reason as uiScalePercent below: applying
        // a rate updates the parent and recomposes this screen, and replacing the state object
        // would strand the long-lived auto-save snapshotFlow on the old one.
        var pickedRate by remember { mutableStateOf(savedRefreshRate) }
        // Not keyed on initialUiScalePercent: applying a new scale recomposes this screen, and
        // replacing the state object would leave the long-lived auto-save snapshotFlow reading
        // the old one, so the next change would never be emitted until the screen is reopened.
        var uiScalePercent by remember { mutableStateOf(initialUiScalePercent) }
        // Same non-keyed holder as the scale: switching language recomposes this screen, and a
        // keyed state would strand the auto-save collector on the old one.
        var uiLanguage by remember { mutableStateOf(initialUiLanguage) }
        var themeColor by remember { mutableStateOf(initialThemeColor) }
        var vibration by remember(initialVibration) { mutableStateOf(initialVibration) }
        var keyBindings by remember(initialKeyBindings) { mutableStateOf(initialKeyBindings) }
        var showResetDialog by remember { mutableStateOf(false) }
        // Which section popup is open. The page itself only lists the sections.
        var openSection by remember { mutableStateOf<SettingsSection?>(null) }
        // Set right before 恢復預設值: clearing the store changes the `initial*` values, and
        // without this the auto-save collector would write the build-time defaults straight
        // back into SharedPreferences.
        var autoSavePaused by remember { mutableStateOf(false) }

        /**
         * The single snapshot the app persists.
         *
         * Everything is read *inside* the function on purpose: values computed next to it in the
         * composition are plain locals and would be frozen at the value they had when the
         * auto-save effect started. Reading the [AiSettingsState] / state delegates instead
         * always yields the current text, and the endpoint that is half typed is swapped for
         * the one the screen was opened with by [AiSettingsState.safeBaseUrl].
         */
        fun draft(): SettingsDraft = SettingsDraft(
            apiKey = ai.apiKey,
            baseUrl = ai.safeBaseUrl,
            model = ai.model.trim(),
            refreshRate = pickedRate,
            uiScalePercent = uiScalePercent,
            uiLanguage = uiLanguage,
            themeColor = themeColor,
            vibration = vibration,
            keyBindings = keyBindings,
        )

        // One summary line per entry, so the page is readable at a glance and the actual
        // controls can live in a popup instead of making the page one long scroll.
        // 按鍵綁定 deliberately has none: six gestures crammed into one row always ellipsized.
        val notSet = stringResource(R.string.status_not_set)
        val autoLabel = stringResource(R.string.option_auto)
        val aiSummary = ai.model.trim().ifEmpty { notSet }
        val vibrationSummary = when {
            !vibration.onSegment && !vibration.onButton && !vibration.onBack &&
                !vibration.onTrigger && !vibration.onNotification ->
                stringResource(R.string.status_off)
            vibration.onTrigger && vibration.onNotification ->
                "${vibration.triggerMillis} / ${vibration.notificationMillis} ms"
            vibration.onTrigger ->
                stringResource(R.string.vibration_summary_trigger, vibration.triggerMillis)
            vibration.onNotification ->
                stringResource(
                    R.string.vibration_summary_notification,
                    vibration.notificationMillis,
                )
            else -> stringResource(R.string.status_on)
        }

        // What the screen was opened with. Only used to decide whether leaving still has an
        // edit to flush — it must never be written back, or just visiting this screen would
        // copy the build-time defaults into SharedPreferences.
        val openedDraft = SettingsDraft(
            apiKey = openedApiKey,
            baseUrl = openedBaseUrl.trim(),
            model = openedModel.trim(),
            refreshRate = savedRefreshRate,
            uiScalePercent = initialUiScalePercent,
            uiLanguage = initialUiLanguage,
            themeColor = initialThemeColor,
            vibration = initialVibration,
            keyBindings = initialKeyBindings,
        )

        // Auto-save. snapshotFlow only re-emits when the draft really differs, so holding a
        // key down or toggling the same switch twice cannot spam SharedPreferences.
        val persist by rememberUpdatedState(onDraftChange)
        LaunchedEffect(Unit) {
            var firstEmission = true
            snapshotFlow { draft() }.collect { current ->
                if (firstEmission) {
                    firstEmission = false
                } else if (!autoSavePaused) {
                    persist(current)
                }
            }
        }

        // The floating 返回 circle is drawn by MainActivity, outside the animated panel, so the
        // panel's exit slide can neither drag nor clip it. That also means it closes this screen
        // without going through `exit` below, so whatever is still in flight is flushed when
        // the composition goes away.
        DisposableEffect(Unit) {
            onDispose {
                val current = draft()
                if (!autoSavePaused && current != openedDraft) persist(current)
            }
        }

        val exit: () -> Unit = {
            val current = draft()
            if (!autoSavePaused && current != openedDraft) persist(current)
            onBack()
        }

        BackHandler(onBack = exit)

        Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
            // The 返回 circle is drawn by MainActivity outside this panel. This Box only
            // reserves room for it: the scrolling content starts below FloatingBackInset.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    // Edge-to-edge means the window is not resized for the keyboard, so add
                    // the IME inset ourselves; otherwise the field being typed in ends up
                    // underneath the keyboard and looks like it stopped accepting input.
                    .imePadding(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        // Tap anywhere that is not a text field -> stop editing, hide keyboard.
                        // Children that handle taps consume the event, so fields and buttons
                        // are unaffected. Must sit next to the content, after scroll, so it
                        // still receives taps in the empty parts of the cards.
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { focusManager.clearFocus() })
                        }
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = FloatingBackInset,
                            bottom = 16.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                    )

                    // The page is just the entry list. Every control lives in the popup of
                    // its entry, so the groups of settings do not turn into one long scroll.
                    SettingsGroup(title = stringResource(R.string.settings_group_ai)) {
                        if (!aiLocked) {
                            SettingsEntryRow(
                                iconRes = R.drawable.ic_ai,
                                label = stringResource(R.string.settings_ai),
                                value = aiSummary,
                                onClick = { openSection = SettingsSection.Ai },
                            )
                            CardDivider()
                        }
                        SettingsEntryRow(
                            iconRes = R.drawable.ic_key_bindings,
                            label = stringResource(R.string.settings_key_bindings),
                            onClick = { openSection = SettingsSection.Keys },
                        )
                        CardDivider()
                        SettingsEntryRow(
                            iconRes = R.drawable.ic_vibration,
                            label = stringResource(R.string.settings_vibration),
                            value = vibrationSummary,
                            onClick = { openSection = SettingsSection.Vibration },
                        )
                    }

                    SettingsGroup(title = stringResource(R.string.settings_group_display)) {
                        SettingsEntryRow(
                            // Material core icon; no custom palette vector exists yet.
                            imageVector = Icons.Filled.Star,
                            label = stringResource(R.string.settings_theme_color),
                            value = stringResource(themeColorLabelRes(themeColor)),
                            onClick = { openSection = SettingsSection.ThemeColor },
                        )
                        CardDivider()
                        SettingsEntryRow(
                            iconRes = R.drawable.ic_display_scale,
                            label = stringResource(R.string.settings_scale),
                            value = "$uiScalePercent%",
                            onClick = { openSection = SettingsSection.Scale },
                        )
                        CardDivider()
                        SettingsEntryRow(
                            // Material core icon; no custom vector is drawn for this.
                            imageVector = Icons.Filled.Refresh,
                            label = stringResource(R.string.settings_refresh_rate),
                            value = pickedRate?.let { "$it Hz" } ?: autoLabel,
                            onClick = { openSection = SettingsSection.RefreshRate },
                        )
                        CardDivider()
                        SettingsEntryRow(
                            iconRes = R.drawable.ic_language,
                            label = stringResource(R.string.settings_language),
                            value = uiLanguage.label,
                            onClick = { openSection = SettingsSection.Language },
                        )
                    }

                    SettingsGroup(title = stringResource(R.string.settings_group_system)) {
                        SettingsEntryRow(
                            iconRes = R.drawable.ic_download,
                            label = stringResource(R.string.settings_update),
                            onClick = onOpenUpdate,
                        )
                        CardDivider()
                        SettingsEntryRow(
                            iconRes = R.drawable.ic_document,
                            label = stringResource(R.string.settings_logs),
                            onClick = onOpenLogs,
                        )
                    }

                    // A managed build has no AI fields at all, so this popup is never composed.
                    AiSettingsSection(
                        state = ai,
                        open = !aiLocked && openSection == SettingsSection.Ai,
                        onDismiss = { openSection = null },
                    )

                    KeyBindingsSection(
                        open = openSection == SettingsSection.Keys,
                        bindings = keyBindings,
                        onChange = { keyBindings = it },
                        onDismiss = { openSection = null },
                    )

                    VibrationSection(
                        open = openSection == SettingsSection.Vibration,
                        vibration = vibration,
                        onChange = { vibration = it },
                        onDismiss = { openSection = null },
                    )

                    // The scale is committed only when the popup closes, so choosing a
                    // percentage does not resize the page behind the popup.
                    UiScaleSection(
                        open = openSection == SettingsSection.Scale,
                        selected = uiScalePercent,
                        options = SettingsStore.uiScaleOptions,
                        onDismiss = { picked ->
                            uiScalePercent = picked
                            openSection = null
                        },
                    )

                    // Same deferred commit as 縮放: the display mode changes only on close.
                    RefreshRateSection(
                        open = openSection == SettingsSection.RefreshRate,
                        options = refreshRateOptions,
                        selected = pickedRate,
                        currentRefreshRate = currentRefreshRate,
                        onDismiss = { picked ->
                            pickedRate = picked
                            openSection = null
                        },
                    )

                    // Language also commits on close: the popup finishes at the old language,
                    // then the whole page (and app) switches as one.
                    LanguageSection(
                        open = openSection == SettingsSection.Language,
                        selected = uiLanguage,
                        onDismiss = { picked ->
                            uiLanguage = picked
                            openSection = null
                        },
                    )

                    ThemeColorSection(
                        open = openSection == SettingsSection.ThemeColor,
                        selected = themeColor,
                        onDismiss = { picked ->
                            themeColor = picked
                            openSection = null
                        },
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PanelDangerButton(
                            text = stringResource(R.string.settings_reset_button),
                            onClick = { showResetDialog = true },
                        )
                        Text(
                            text = stringResource(R.string.settings_reset_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                            textAlign = TextAlign.Center,
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        if (showResetDialog) {
            ResetDefaultsDialog(
                onDismiss = { showResetDialog = false },
                onConfirm = {
                    showResetDialog = false
                    autoSavePaused = true
                    onReset()
                },
            )
        }
    }
}

/**
 * 恢復預設值 wipes the key / endpoint / model that the user typed by hand, and auto-save means
 * there is nothing to undo it with — so it asks first. 取消 sits on the left, the destructive
 * action on the right.
 */
@Composable
private fun ResetDefaultsDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    SettingsDialog(
        title = stringResource(R.string.reset_dialog_title),
        subtitle = stringResource(R.string.reset_dialog_message),
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SecondaryButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            DangerButton(
                text = stringResource(R.string.reset_dialog_confirm),
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** The settings-page popups. */
private enum class SettingsSection { Ai, Keys, Vibration, Scale, RefreshRate, Language, ThemeColor }

/**
 * A titled group: the small muted heading above a white panel holding the section entries.
 * The settings page is these groups and the 恢復預設值 footer; every control lives in the
 * popup of its entry.
 */
@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalCapAskColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.muted,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.panel)
                .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                .padding(horizontal = 20.dp, vertical = 6.dp),
            content = content,
        )
    }
}

/**
 * One tappable line: icon, name and — optionally — the current state. Tapping opens that
 * section's popup, which is the only place its controls exist.
 *
 * [value] is the one-line state on the right. A section whose state cannot be said in a few
 * words (按鍵綁定: six gestures) passes `null` and shows only the name.
 *
 * Most icons come from `res/drawable` (Material Symbols from fonts.google.com); the refresh-rate
 * row uses Material core. `material-icons-extended` is far too large to pull in for a few glyphs.
 */
@Composable
private fun SettingsEntryRow(
    @DrawableRes iconRes: Int? = null,
    imageVector: ImageVector? = null,
    label: String,
    onClick: () -> Unit,
    value: String? = null,
) {
    val colors = LocalCapAskColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .noRippleClickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (imageVector != null) {
            Icon(
                imageVector = imageVector,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        } else if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (value != null) {
            Text(
                text = value,
                modifier = Modifier.widthIn(max = 180.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "›",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.muted,
        )
    }
}

/**
 * Top inset of the scrolling content: the floating 返回 circle sits in the top-left corner
 * (drawn by `MainActivity`), so the heading starts below it instead of behind it.
 */
private val FloatingBackInset = 16.dp + CircleButtonSize + 16.dp
