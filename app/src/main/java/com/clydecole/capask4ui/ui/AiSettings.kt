package com.clydecole.capask4ui.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.ai.ModelCatalog
import com.clydecole.capask4ui.ui.settings.HintFadeMillis
import com.clydecole.capask4ui.ui.settings.SettingsSectionCard
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Everything the `AI 設定` card needs, in one object.
 *
 * It lives outside the composables so **both** screens can show the exact same card: the
 * settings screen owns one instance next to its other sections, and the main screen owns one
 * behind its popup. Persistence stays with the caller — this only holds what is typed.
 */
internal class AiSettingsState(
    initialApiKey: String,
    /** The endpoint the card was opened with; a half-typed URL falls back to it. */
    private val openedBaseUrl: String,
    initialModel: String,
) {
    val apiKeyState = TextFieldState(initialApiKey)

    var showApiKey by mutableStateOf(false)
    var baseUrl by mutableStateOf(openedBaseUrl)
    var model by mutableStateOf(initialModel)

    // 「獲取模型」 results, only alive while this card is on screen.
    var models by mutableStateOf<List<String>>(emptyList())
    var fetching by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var pickerOpen by mutableStateOf(false)

    val apiKey: String
        get() = apiKeyState.text.toString()

    /**
     * What may be written to SharedPreferences. The accessibility service reads the stored
     * endpoint on every press, so storing "htt" would break every request until the user
     * finished typing. The text under the field still says it is not valid yet.
     */
    val safeBaseUrl: String
        get() {
            val url = baseUrl.trim()
            return if (url.isNotEmpty() && !url.startsWith("http")) openedBaseUrl else url
        }

    /** True while the typed endpoint cannot be used — and is not being saved. */
    val baseUrlInvalid: Boolean
        get() {
            val url = baseUrl.trim()
            return url.isNotEmpty() && !url.startsWith("http")
        }
}

/**
 * The `AI 設定` body: **`API Key` first** (金鑰 + 顯示/隱藏), then `AI 服務`
 * (端點 URL / 模型 + 「獲取模型」). The key comes first on purpose — it is what makes the
 * endpoint and the model list usable at all.
 *
 * State lives in [state] so the settings screen's auto-save can read the values synchronously
 * (its 返回 flush would otherwise race a frame).
 */
@Composable
internal fun AiSettingsBody(state: AiSettingsState) {
    val colors = LocalCapAskColors.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val apiKeyFocus = remember { FocusRequester() }
    val fetchFailed = stringResource(R.string.ai_fetch_models_failed)

    val fetchModels: () -> Unit = {
        if (!state.fetching) {
            // Done typing: drop the caret so the keyboard does not sit on the result.
            focusManager.clearFocus()
            state.fetching = true
            state.error = null
            scope.launch {
                runCatching { ModelCatalog.fetch(state.baseUrl, state.apiKey) }
                    .onSuccess {
                        state.models = it
                        // Straight into the picker: the user asked for a list, not a silent
                        // hint that one is available.
                        state.pickerOpen = true
                    }
                    .onFailure { state.error = it.message ?: fetchFailed }
                state.fetching = false
            }
        }
    }

    DialogSectionLabel(stringResource(R.string.ai_key_section))
    OutlinedSecureTextField(
        state = state.apiKeyState,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(apiKeyFocus),
        label = { Text(stringResource(R.string.ai_key_label)) },
        placeholder = { Text("sk-...") },
        shape = FieldShape,
        textObfuscationMode = if (state.showApiKey) {
            TextObfuscationMode.Visible
        } else {
            TextObfuscationMode.Hidden
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        colors = fieldColors(),
        trailingIcon = {
            Text(
                text = if (state.showApiKey) {
                    stringResource(R.string.action_hide)
                } else {
                    stringResource(R.string.action_show)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier
                    .noRippleClickable {
                        // Switching obfuscation rebuilds the input session and drops focus,
                        // which looked like "the field stopped accepting input, caret gone".
                        // Put the cursor straight back.
                        state.showApiKey = !state.showApiKey
                        apiKeyFocus.requestFocus()
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        },
    )
    Spacer(modifier = Modifier.height(22.dp))
    DialogSectionLabel(stringResource(R.string.ai_service))
    AppTextField(
        value = state.baseUrl,
        onValueChange = { state.baseUrl = it },
        label = stringResource(R.string.ai_endpoint_url),
        placeholder = "https://api.deepseek.com",
        isError = state.baseUrlInvalid,
        keyboardType = KeyboardType.Uri,
        imeAction = ImeAction.Next,
    )
    if (state.baseUrlInvalid) {
        Text(
            text = stringResource(R.string.ai_endpoint_error),
            style = MaterialTheme.typography.bodySmall,
            color = colors.danger,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    Spacer(modifier = Modifier.height(12.dp))
    AppTextField(
        value = state.model,
        onValueChange = { state.model = it },
        label = stringResource(R.string.label_model),
        placeholder = "deepseek-chat",
        imeAction = ImeAction.Done,
    )
    Spacer(modifier = Modifier.height(12.dp))
    SecondaryButton(
        text = if (state.fetching) {
            stringResource(R.string.ai_fetching)
        } else {
            stringResource(R.string.ai_fetch_models)
        },
        enabled = !state.fetching,
        leadingIcon = if (state.fetching) {
            {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.muted,
                )
            }
        } else {
            null
        },
        onClick = fetchModels,
    )
    val error = state.error
    val hint = when {
        error != null -> error
        state.models.isNotEmpty() ->
            stringResource(R.string.ai_models_fetched, state.models.size)
        else -> stringResource(R.string.ai_model_hint)
    }
    AnimatedContent(
        targetState = hint,
        transitionSpec = {
            fadeIn(tween(HintFadeMillis)) togetherWith fadeOut(tween(HintFadeMillis))
        },
        label = "ModelHint",
    ) { text ->
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (error != null) colors.danger else colors.muted,
            modifier = Modifier.padding(top = 10.dp),
        )
    }

    if (state.pickerOpen) {
        ModelPickerDialog(
            models = state.models,
            selected = state.model,
            onDismiss = { state.pickerOpen = false },
            onPick = {
                state.model = it
                state.pickerOpen = false
            },
        )
    }
}

/**
 * The AI card as a popup, used by the main screen: tapping 「AI 設定」 there opens the same
 * fields the settings screen shows instead of walking the user to another screen.
 *
 * Edits are saved as they happen and once more when the popup closes, so a keystroke typed
 * right before tapping 完成 cannot be lost.
 */
@Composable
internal fun AiSettingsDialog(
    state: AiSettingsState,
    onDismiss: () -> Unit,
    onSave: (apiKey: String, baseUrl: String, model: String) -> Unit,
) {
    val save by rememberUpdatedState(onSave)
    val opened = remember(state) {
        Triple(state.apiKey, state.safeBaseUrl, state.model.trim())
    }

    LaunchedEffect(state) {
        snapshotFlow { Triple(state.apiKey, state.safeBaseUrl, state.model.trim()) }
            // The first emission is what the popup was opened with, not an edit.
            .drop(1)
            .collect { (key, url, model) -> save(key, url, model) }
    }
    DisposableEffect(state) {
        onDispose {
            val current = Triple(state.apiKey, state.safeBaseUrl, state.model.trim())
            if (current != opened) save(current.first, current.second, current.third)
        }
    }

    SettingsSectionCard(
        open = true,
        title = stringResource(R.string.settings_ai),
        onDismiss = onDismiss,
    ) {
        AiSettingsBody(state)
    }
}

/** 12dp corners of every text field in the app. */
internal val FieldShape = RoundedCornerShape(12.dp)

/** Bordered text field matching the mock: floating label, 12dp corners, muted border. */
@Composable
internal fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        isError = isError,
        shape = FieldShape,
        colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
    )
}

@Composable
internal fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LocalCapAskColors.current.border,
    unfocusedBorderColor = LocalCapAskColors.current.border,
    focusedLabelColor = LocalCapAskColors.current.muted,
    unfocusedLabelColor = LocalCapAskColors.current.muted,
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
)

/**
 * Shared shell for this app's dialogs: dimmed background, a 20dp card that scales and fades in
 * (dialog windows pop otherwise), a title / optional subtitle and a 20dp inset body.
 *
 * Used by the model picker here and by the 恢復預設值 confirmation in `SettingsScreen`.
 */
@Composable
internal fun SettingsDialog(
    title: String,
    subtitle: String? = null,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalCapAskColors.current

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 380f),
        label = "SettingsDialogScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(HintFadeMillis),
        label = "SettingsDialogAlpha",
    )

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ScaledDensity {
            // `usePlatformDefaultWidth = false` makes the dialog window full screen, so Compose's
            // "touch outside cancels" never fires; the scrim carries its own click. The card
            // swallows taps so tapping it does not dismiss.
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .noRippleClickable(onClick = onDismissRequest),
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        },
                    shape = RoundedCornerShape(20.dp),
                    color = colors.panel,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Column(modifier = Modifier.padding(vertical = 18.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        if (subtitle != null) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                                modifier = Modifier.padding(top = 4.dp, start = 20.dp, end = 20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        content()
                    }
                }
            }
        }
    }
}

/**
 * Modal list of model ids. Opened by 「獲取模型」 right after a successful fetch — the user
 * asked for a picker, not an arrow on the field, and the field itself stays typable for anyone
 * who already knows the exact id.
 */
@Composable
private fun ModelPickerDialog(
    models: List<String>,
    selected: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val colors = LocalCapAskColors.current
    SettingsDialog(
        title = stringResource(R.string.ai_choose_model),
        subtitle = stringResource(R.string.ai_model_count, models.size),
        onDismissRequest = onDismiss,
    ) {
        LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
            itemsIndexed(models) { index, name ->
                // A divider between rows, not around them: without it two neighbouring
                // ids read as one block and a mis-tap picks the wrong model.
                if (index > 0) {
                    Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                        CardDivider()
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .noRippleClickable { onPick(name) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onControl,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (name == selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = colors.muted,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        SecondaryButton(
            text = stringResource(R.string.action_cancel),
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        )
    }
}

/** Small muted heading inside a section popup, e.g. 「API Key」 above its field. */
@Composable
internal fun DialogSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = LocalCapAskColors.current.muted,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}
