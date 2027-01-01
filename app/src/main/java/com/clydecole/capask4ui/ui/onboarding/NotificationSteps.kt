package com.clydecole.capask4ui.ui.onboarding

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.ui.CardDivider
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.PrimaryButton
import com.clydecole.capask4ui.ui.SecondaryButton
import com.clydecole.capask4ui.ui.StatusRow

@Composable
internal fun PermissionStep(granted: Boolean, onRequest: () -> Unit) {
    OnboardingCard(
        iconContent = { OnboardingTileIcon(Icons.Default.Notifications) },
        title = stringResource(R.string.permission_allow_title),
        body = stringResource(R.string.permission_allow_body),
    ) {
        CardDivider()
        StatusRow(
            label = stringResource(R.string.main_notification_permission),
            enabled = granted,
        )
        if (!granted) {
            Spacer(modifier = Modifier.height(12.dp))
            PrimaryButton(
                text = stringResource(R.string.permission_allow_title),
                onClick = onRequest,
            )
        }
    }
}

@Composable
internal fun BannerStep(
    bannerOn: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onConfirmBanner: () -> Unit,
) {
    OnboardingCard(
        iconContent = { OnboardingTileIcon(Icons.Default.Notifications) },
        title = stringResource(R.string.banner_title),
        body = stringResource(R.string.banner_body),
    ) {
        CardDivider()
        StatusRow(
            label = stringResource(R.string.banner_label),
            enabled = bannerOn,
            actionLabel = if (bannerOn) null else stringResource(R.string.banner_done),
            onAction = onConfirmBanner,
        )
        Text(
            text = stringResource(R.string.banner_hint),
            style = MaterialTheme.typography.bodySmall,
            color = LocalCapAskColors.current.muted,
        )
        Spacer(modifier = Modifier.height(12.dp))
        SecondaryButton(
            text = stringResource(R.string.banner_open_settings),
            onClick = onOpenNotificationSettings,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = LocalCapAskColors.current.onControl,
                )
            },
        )
    }
}
