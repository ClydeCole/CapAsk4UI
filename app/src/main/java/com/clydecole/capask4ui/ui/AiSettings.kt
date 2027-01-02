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
 * `AI 設定` 卡片需要的所有東西，集中在一個物件。
 *
 * 它放在 composable 外面，讓**兩個**畫面都能顯示完全相同的卡片：設定頁在
 * 其他區塊旁邊持有自己的實例，主畫面則在彈出視窗後面持有自己的實例。
 * 持久化由呼叫端負責 — 這裡只保存目前輸入的內容。
 */
internal class AiSettingsState(
    initialApiKey: String,
    /** 開啟卡片時的端點；輸入到一半的 URL 會回退到它。 */
    private val openedBaseUrl: String,
    initialModel: String,
) {
    val apiKeyState = TextFieldState(initialApiKey)

    var showApiKey by mutableStateOf(false)
    var baseUrl by mutableStateOf(openedBaseUrl)
    var model by mutableStateOf(initialModel)

    // 「獲取模型」的結果，只在這個卡片顯示期間存活。
    var models by mutableStateOf<List<String>>(emptyList())
    var fetching by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var pickerOpen by mutableStateOf(false)

    val apiKey: String
        get() = apiKeyState.text.toString()

    /**
     * 可以寫入 SharedPreferences 的內容。無障礙服務每次按鍵都會讀取儲存的端點，
     * 所以若把 "htt" 存起來，在使用者輸入完成前每個請求都會失敗。
     * 欄位下方的文字仍會顯示它尚未有效。
     */
    val safeBaseUrl: String
        get() {
            val url = baseUrl.trim()
            return if (url.isNotEmpty() && !url.startsWith("http")) openedBaseUrl else url
        }

    /** 輸入的端點無法使用時為 true — 此時也不會儲存。 */
    val baseUrlInvalid: Boolean
        get() {
            val url = baseUrl.trim()
            return url.isNotEmpty() && !url.startsWith("http")
        }
}

/**
 * `AI 設定` 的內容：**`API Key` 在最前面**（金鑰 + 顯示/隱藏），接著是 `AI 服務`
 * （端點 URL／模型 + 「獲取模型」）。刻意把 key 放在最前面 — 有它才能使用端點與模型清單。
 *
 * 狀態放在 [state]，讓設定頁的自動儲存能同步讀取值
 * （否則它的返回 flush 會和一個 frame 賽跑）。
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
            // 輸入完成：移除游標，讓鍵盤不要擋住結果。
            focusManager.clearFocus()
            state.fetching = true
            state.error = null
            scope.launch {
                runCatching { ModelCatalog.fetch(state.baseUrl, state.apiKey) }
                    .onSuccess {
                        state.models = it
                        // 直接打開選單：使用者要的是清單，不是
                        // 默默提示有清單可用。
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
                        // 切換混淆會重建輸入工作階段並失去焦點，
                        // 看起來就像「欄位不再接受輸入、游標不見了」。
                        // 立刻把游標放回去。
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
 * 主畫面使用的 AI 卡片彈出視窗：點「AI 設定」會開啟與設定頁相同的欄位，
 * 不必把使用者帶到另一個畫面。
 *
 * 編輯會即時儲存，並在彈出視窗關閉時再存一次，所以點完成前才打的那個字
 * 不會遺失。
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
            // 第一次發射是彈出視窗開啟時的值，不是編輯。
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

/** App 內所有文字欄位的 12dp 圓角。 */
internal val FieldShape = RoundedCornerShape(12.dp)

/** 與設計稿一致的有框文字欄位：浮動標籤、12dp 圓角、低調邊框。 */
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
 * 本 App 對話框的共用外殼：變暗背景、會縮放淡入的 20dp 卡片（否則對話框視窗會直接彈出）、
 * 標題／選填副標題，以及 20dp 內距的內容。
 *
 * 這裡的模型選單與 `SettingsScreen` 的恢復預設值確認都使用它。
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
            // `usePlatformDefaultWidth = false` 讓對話框視窗全螢幕，所以 Compose 的
            //「點外面取消」永遠不會觸發；遮罩自己處理點擊。卡片會吃掉點擊，
            // 所以點卡片不會關閉。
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
 * 模型 id 的模態清單。由「獲取模型」在抓取成功後直接開啟 — 使用者要的是選單，
 * 不是欄位上的箭頭；欄位本身仍可輸入，讓已經知道確切 id 的人直接打字。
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
                // 分隔線放在列與列之間，不是包住每一列：沒有它，相鄰的
                // 兩個 id 會看起來像同一塊，誤點就會選錯模型。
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

/** 區塊彈出視窗裡的小型低調標題，例如欄位上方的「API Key」。 */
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
