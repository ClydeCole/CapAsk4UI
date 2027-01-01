package com.clydecole.capask4ui.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.AppConfig
import com.clydecole.capask4ui.config.SettingsStore

/** 服務狀態 -> 「CapAsk 正在運行中」 cross-fade. */
private const val RunningTitleMillis = 240

/**
 * The main screen.
 *
 * @param resumeSignal changes every time the activity resumes, which collapses the
 *   test-notification buttons back into one after the user returns from system settings.
 */
@Composable
fun CapAskScreen(
    accessibilityEnabled: Boolean,
    notificationsEnabled: Boolean,
    resumeSignal: Int,
    onOpenAccessibility: () -> Unit,
    onNotificationClick: () -> Unit,
    onTestNotification: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    CapAskTheme {
        val colors = LocalCapAskColors.current
        var testExpanded by remember { mutableStateOf(false) }

        // Coming back from system settings always merges the two buttons again.
        LaunchedEffect(resumeSignal) { testExpanded = false }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
        ) {
            // Soft glow behind the header, like the reference design.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(colors.glow, colors.background),
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // The background and glow stay full-bleed; only the content is pushed
                    // below the status bar so nothing readable sits under the icons.
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.main_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    PillButton(
                        text = stringResource(R.string.action_settings),
                        onClick = onOpenSettings,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = colors.onControl,
                            )
                        },
                    )
                }

                // Both switches on = the service really is live, so the card stops reading
                // 「服務狀態」 and says so. Cross-fade + a slight scale so the retitle is not a
                // silent swap; the rows below stay put either way.
                val running = accessibilityEnabled && notificationsEnabled
                SectionCard(
                    title = stringResource(R.string.main_service_status),
                    titleContent = {
                        AnimatedContent(
                            targetState = running,
                            transitionSpec = {
                                (fadeIn(tween(RunningTitleMillis)) +
                                    scaleIn(
                                        initialScale = 0.9f,
                                        animationSpec = tween(RunningTitleMillis),
                                    )) togetherWith
                                    fadeOut(tween(RunningTitleMillis / 2))
                            },
                            label = "RunningTitle",
                        ) { isRunning ->
                            SectionCardTitle(
                                text = if (isRunning) {
                                    stringResource(R.string.main_service_running)
                                } else {
                                    stringResource(R.string.main_service_status)
                                },
                            )
                        }
                    },
                ) {
                    StatusRow(
                        label = stringResource(R.string.main_accessibility_service),
                        enabled = accessibilityEnabled,
                        actionLabel = if (accessibilityEnabled) {
                            null
                        } else {
                            stringResource(R.string.main_enable_now)
                        },
                        onAction = onOpenAccessibility,
                    )
                    CardDivider()
                    StatusRow(
                        label = stringResource(R.string.main_notification_permission),
                        enabled = notificationsEnabled,
                    )
                }

                SectionCard(title = stringResource(R.string.main_how_to_use)) {
                    StepStrip(
                        steps = listOf(
                            stringResource(R.string.main_step_enable_accessibility),
                            stringResource(R.string.main_step_allow_notifications),
                            stringResource(R.string.main_step_press_volume_keys),
                        ),
                    )
                }

                TestNotificationSwitch(
                    expanded = testExpanded,
                    // Send first, then split: the two buttons are the question
                    // "did the banner show?", so a notification must already exist.
                    onExpand = {
                        testExpanded = true
                        onTestNotification()
                    },
                    onCorrect = {
                        // Only merges back; the notification was already sent on expand.
                        testExpanded = false
                    },
                    onIncorrect = {
                        // Opens the system notification settings; resumed -> merged again.
                        onNotificationClick()
                    },
                )

                // A managed build keeps the endpoint / model / key inside the APK (see
                // AppConfig.aiLocked), so the whole card would only leak them.
                if (!AppConfig.aiLocked) {
                    // The card edits the AI settings in place: tapping it pops the same fields
                    // the settings screen shows, instead of walking the user to another screen.
                    // The state is read once: this screen is rebuilt whenever the settings
                    // screen closes, so stored values are already fresh.
                    val ai = remember {
                        AiSettingsState(AppConfig.apiKey, AppConfig.baseUrl, AppConfig.model)
                    }
                    var aiOpen by remember { mutableStateOf(false) }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .noRippleClickable { aiOpen = true },
                    ) {
                        SectionCard(title = stringResource(R.string.settings_ai)) {
                            val notSet = stringResource(R.string.status_not_set)
                            ChevronRow(
                                label = stringResource(R.string.label_model),
                                value = ai.model.trim().ifEmpty { notSet },
                            ) { aiOpen = true }
                            CardDivider()
                            ChevronRow(
                                label = stringResource(R.string.label_endpoint),
                                value = ai.baseUrl,
                            ) { aiOpen = true }
                            CardDivider()
                            ChevronRow(
                                label = stringResource(R.string.label_key),
                                value = if (ai.apiKey.isNotBlank()) {
                                    stringResource(R.string.status_set)
                                } else {
                                    notSet
                                },
                            ) { aiOpen = true }
                        }
                    }

                    if (aiOpen) {
                        AiSettingsDialog(
                            state = ai,
                            onDismiss = { aiOpen = false },
                            onSave = { key, url, model -> SettingsStore.save(key, url, model) },
                        )
                    }
                }
            }
        }
    }
}
