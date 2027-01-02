package com.clydecole.capask4ui.ui.update

    import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clydecole.capask4ui.BuildConfig
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.SettingsStore
import com.clydecole.capask4ui.ui.CapAskTheme
import com.clydecole.capask4ui.ui.CardDivider
import com.clydecole.capask4ui.ui.CircleButtonSize
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.MotionToggle
import com.clydecole.capask4ui.ui.PrimaryButton
import com.clydecole.capask4ui.ui.ReleaseNotesContent
import com.clydecole.capask4ui.ui.SecondaryButton
import com.clydecole.capask4ui.ui.SectionCard
import com.clydecole.capask4ui.ui.SettingsDialog
import com.clydecole.capask4ui.ui.noRippleClickable
import com.clydecole.capask4ui.update.ReleaseNotes
import com.clydecole.capask4ui.update.UpdateCheckResult
import com.clydecole.capask4ui.update.UpdateChecker
import com.clydecole.capask4ui.update.UpdateManifest
import com.clydecole.capask4ui.update.UpdateStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 與設定／日誌相同的上方內距：浮動返回圓鈕位於內容上方。 */
private val UpdateBackInset = 16.dp + CircleButtonSize + 16.dp

/** 前往發布頁面所開啟的 GitHub Releases 頁面。 */
private const val ReleasePageUrl = "https://github.com/ClydeCole/CapAsk4UI/releases"

/** 更新面板在檢查狀態列顯示的內容。 */
internal sealed interface UpdateCheckStatus {
    data object Checking : UpdateCheckStatus
    data object UpToDate : UpdateCheckStatus
    data object Failed : UpdateCheckStatus
    data class Available(val manifest: UpdateManifest) : UpdateCheckStatus
}

/**
 * `更新` 面板：與設定同級的全螢幕頁面，從設定入口開啟，由 `MainActivity` 以相同的浮動返回
 * 圓鈕繪製。[autoCheckStatus] 是啟動檢查的結果；檢查更新會執行手動檢查，
 * 找到新版本後按鈕會變成立即更新，請 `MainActivity` 開啟既有的更新提示
 * （[onOpenUpdatePrompt]）。
 */
@Composable
internal fun UpdateScreen(
    autoCheckStatus: UpdateCheckStatus,
    onOpenUpdatePrompt: (UpdateManifest) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    CapAskTheme {
        val colors = LocalCapAskColors.current
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var updatePrefs by remember { mutableStateOf(SettingsStore.updatePreferences) }
        var manualStatus by remember { mutableStateOf<UpdateCheckStatus?>(null) }
        var checking by remember { mutableStateOf(false) }
        var notesOpen by remember { mutableStateOf(false) }
        val checkStatus = manualStatus ?: autoCheckStatus
        val lastManifest = remember(autoCheckStatus, manualStatus) {
            UpdateStore.lastManifest(context)
        }

        Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = UpdateBackInset,
                            bottom = 32.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.update_page_title),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                    )

                    SectionCard(title = stringResource(R.string.update_status_title)) {
                        UpdateInfoRow(
                            label = stringResource(R.string.update_current_version),
                            value = "v${BuildConfig.VERSION_NAME}",
                            emphasizeValue = true,
                        )
                        CardDivider()
                        UpdateInfoRow(
                            label = stringResource(R.string.update_check_status),
                            value = when (checkStatus) {
                                UpdateCheckStatus.Checking ->
                                    stringResource(R.string.update_status_checking)
                                UpdateCheckStatus.UpToDate ->
                                    stringResource(R.string.update_status_up_to_date)
                                UpdateCheckStatus.Failed ->
                                    stringResource(R.string.update_status_failed)
                                is UpdateCheckStatus.Available -> stringResource(
                                    R.string.update_status_available,
                                    checkStatus.manifest.versionName,
                                )
                            },
                            emphasizeValue = checkStatus is UpdateCheckStatus.Available,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        val availableManifest =
                            (checkStatus as? UpdateCheckStatus.Available)?.manifest
                        if (availableManifest != null) {
                            PrimaryButton(
                                text = stringResource(R.string.update_action_install),
                                onClick = { onOpenUpdatePrompt(availableManifest) },
                            )
                        } else {
                            SecondaryButton(
                                text = stringResource(R.string.update_action_check),
                                onClick = {
                                    if (checking) return@SecondaryButton
                                    checking = true
                                    manualStatus = UpdateCheckStatus.Checking
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            UpdateChecker.fetch(context)
                                        }
                                        manualStatus = when (result) {
                                            is UpdateCheckResult.UpdateAvailable ->
                                                UpdateCheckStatus.Available(result.manifest)
                                            is UpdateCheckResult.UpToDate ->
                                                UpdateCheckStatus.UpToDate
                                            is UpdateCheckResult.Failed,
                                            UpdateCheckResult.NotConfigured ->
                                                UpdateCheckStatus.Failed
                                        }
                                        checking = false
                                    }
                                },
                                enabled = !checking,
                            )
                        }
                    }

                    SectionCard(title = stringResource(R.string.update_preferences_title)) {
                        UpdatePreferenceRow(
                            label = stringResource(R.string.update_pref_auto_background),
                            checked = updatePrefs.autoBackground,
                            onCheckedChange = { checked ->
                                updatePrefs = updatePrefs.copy(autoBackground = checked)
                                SettingsStore.saveUpdatePreferences(updatePrefs)
                            },
                        )
                        CardDivider()
                        UpdatePreferenceRow(
                            label = stringResource(R.string.update_pref_accept_normal),
                            checked = updatePrefs.acceptNormal,
                            onCheckedChange = { checked ->
                                updatePrefs = updatePrefs.copy(acceptNormal = checked)
                                SettingsStore.saveUpdatePreferences(updatePrefs)
                            },
                        )
                        CardDivider()
                        UpdatePreferenceRow(
                            label = stringResource(R.string.update_pref_accept_important),
                            checked = updatePrefs.acceptImportant,
                            onCheckedChange = { checked ->
                                updatePrefs = updatePrefs.copy(acceptImportant = checked)
                                SettingsStore.saveUpdatePreferences(updatePrefs)
                            },
                        )
                    }

                    SectionCard(title = stringResource(R.string.update_about_title)) {
                        UpdateActionRow(
                            iconRes = R.drawable.ic_document,
                            iconBackground = colors.infoContainer,
                            iconTint = colors.onInfoContainer,
                            title = stringResource(R.string.update_changelog_title),
                            subtitle = stringResource(
                                R.string.update_changelog_subtitle,
                                lastManifest?.versionName ?: BuildConfig.VERSION_NAME,
                            ),
                            onClick = { notesOpen = true },
                        )
                        CardDivider()
                        UpdateActionRow(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            iconBackground = colors.control,
                            iconTint = colors.onControl,
                            title = stringResource(R.string.update_release_title),
                            subtitle = stringResource(R.string.update_release_subtitle),
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(ReleasePageUrl)),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }

        if (notesOpen) {
            val notes = remember(lastManifest?.changelog) {
                ReleaseNotes.parse(lastManifest?.changelog.orEmpty())
            }
            SettingsDialog(
                title = stringResource(R.string.update_changelog_title),
                subtitle = lastManifest?.versionName?.let { "v$it" },
                onDismissRequest = { notesOpen = false },
            ) {
                if (notes.raw.isBlank()) {
                    Text(
                        text = stringResource(R.string.update_changelog_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                    ) {
                        ReleaseNotesContent(notes)
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateInfoRow(
    label: String,
    value: String,
    emphasizeValue: Boolean = false,
) {
    val colors = LocalCapAskColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (emphasizeValue) FontWeight.Bold else FontWeight.Normal,
            color = if (emphasizeValue) MaterialTheme.colorScheme.onSurface else colors.muted,
        )
    }
}

@Composable
private fun UpdatePreferenceRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        MotionToggle(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun UpdateActionRow(
    @DrawableRes iconRes: Int? = null,
    imageVector: ImageVector? = null,
    iconBackground: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = LocalCapAskColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .noRippleClickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = iconTint,
                )
            } else if (imageVector != null) {
                Icon(
                    imageVector = imageVector,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = iconTint,
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Default.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.muted,
        )
    }
}
