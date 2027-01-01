package com.clydecole.capask4ui.ui.logs

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.AppResources
import com.clydecole.capask4ui.config.UiLanguage
import com.clydecole.capask4ui.ui.CircleButtonSize
import com.clydecole.capask4ui.ui.LocalAppLanguage
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.noRippleClickable
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Same top inset as the settings page: the floating back circle lives above the content. */
internal val LogsBackInset = 16.dp + CircleButtonSize + 16.dp

/**
 * Shared full-screen shell for `日誌` and its subpages. The floating 返回 circle is drawn by
 * `MainActivity` outside the animated panel; this only reserves room for it.
 */
@Composable
internal fun LogsScaffold(content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalCapAskColors.current
    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        top = LogsBackInset,
                        bottom = 16.dp,
                    ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.logs_title),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.logs_local_storage),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted.copy(alpha = 0.55f),
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                content()
            }
        }
    }
}

/**
 * One line in a log group. Pass [onClick] for navigation; omit it for a read-only value such
 * as 目前日誌.
 */
@Composable
internal fun LogsInfoRow(
    label: String,
    value: String? = null,
    danger: Boolean = false,
    dimmed: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalCapAskColors.current
    val labelColor = when {
        dimmed && danger -> colors.danger.copy(alpha = 0.35f)
        dimmed -> colors.muted
        danger -> colors.danger
        else -> MaterialTheme.colorScheme.onSurface
    }
    val valueColor = when {
        dimmed && danger -> colors.danger.copy(alpha = 0.35f)
        dimmed -> colors.muted.copy(alpha = 0.55f)
        danger -> colors.danger
        else -> colors.muted
    }
    val base = Modifier.fillMaxWidth()
    val rowModifier = if (onClick != null) {
        base
            .clip(RoundedCornerShape(12.dp))
            .noRippleClickable(role = Role.Button, onClick = onClick)
    } else {
        base
    }
    Row(
        modifier = rowModifier.padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = labelColor,
        )
        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = valueColor,
            )
        }
        if (onClick != null && !danger) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Default.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.muted,
            )
        }
    }
}

/** Pale blue label used beside a card title, e.g. 可檢視明細. */
@Composable
internal fun InfoPill(text: String) {
    val colors = LocalCapAskColors.current
    Text(
        text = text,
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(colors.infoContainer)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        style = MaterialTheme.typography.bodySmall.copy(
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        color = colors.onInfoContainer,
    )
}

/** Leading rounded icon + title/subtitle + trailing slot, used by the 導出與刪除 rows. */
@Composable
private fun LogsActionRow(
    @DrawableRes iconRes: Int,
    iconTint: Color,
    iconBackground: Color,
    title: String,
    titleColor: Color,
    titleStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    titleWeight: FontWeight = FontWeight.Normal,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val colors = LocalCapAskColors.current
    val base = Modifier.fillMaxWidth()
    val rowModifier = if (onClick != null) {
        base
            .clip(RoundedCornerShape(12.dp))
            .noRippleClickable(role = Role.Button, onClick = onClick)
    } else {
        base
    }
    Row(
        modifier = rowModifier.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = iconTint,
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = titleStyle,
                fontWeight = titleWeight,
                color = titleColor,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        trailing()
    }
}

/** 導出診斷日誌 row: blue upload icon, description, chevron. */
@Composable
internal fun LogsExportRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalCapAskColors.current
    val alpha = if (enabled) 1f else 0.35f
    LogsActionRow(
        iconRes = R.drawable.ic_upload,
        iconTint = colors.onInfoContainer.copy(alpha = alpha),
        iconBackground = colors.infoContainer.copy(alpha = alpha),
        title = title,
        titleColor = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
        titleWeight = FontWeight.SemiBold,
        subtitle = subtitle,
        onClick = if (enabled) onClick else null,
        trailing = {
            if (enabled) {
                Icon(
                    imageVector = Icons.AutoMirrored.Default.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = colors.muted,
                )
            }
        },
    )
}

/** Delete row: red trash icon, red label and 不可復原. Dims when there is nothing to delete. */
@Composable
internal fun LogsDeleteRow(
    label: String,
    dimmed: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalCapAskColors.current
    val alpha = if (dimmed) 0.35f else 1f
    LogsActionRow(
        iconRes = R.drawable.ic_delete,
        iconTint = colors.danger.copy(alpha = alpha),
        iconBackground = colors.dangerContainer.copy(alpha = alpha),
        title = label,
        titleColor = colors.danger.copy(alpha = alpha),
        onClick = onClick,
        trailing = {
            Text(
                text = stringResource(R.string.logs_irreversible),
                style = MaterialTheme.typography.bodySmall,
                color = colors.danger.copy(alpha = alpha),
            )
        },
    )
}

@Composable
internal fun LogsCaptionRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapAskColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted.copy(alpha = 0.55f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted.copy(alpha = 0.55f),
        )
    }
}

internal fun shareDiagnosticLog(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, AppResources.string(context, R.string.logs_share_subject))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(
        Intent.createChooser(
            intent,
            AppResources.string(context, R.string.logs_share_chooser),
        )
    )
}

internal fun formatBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

internal fun formatDuration(millis: Long): String = when {
    millis <= 0L -> "—"
    millis < 1000L -> "$millis ms"
    else -> String.format(Locale.US, "%.2f s", millis / 1000.0)
}

internal fun formatTime(millis: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(millis))

@Composable
internal fun formatDateTime(millis: Long): String {
    val language = LocalAppLanguage.current
    val pattern = when (language) {
        UiLanguage.English -> "MMM d, yyyy HH:mm:ss"
        UiLanguage.German -> "d. MMM yyyy HH:mm:ss"
        else -> "yyyy年M月d日 HH:mm:ss"
    }
    return SimpleDateFormat(pattern, language.locale).format(Date(millis))
}

internal fun formatDayKey(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

@Composable
internal fun formatDayLabel(millis: Long): String {
    val language = LocalAppLanguage.current
    val pattern = when (language) {
        UiLanguage.English -> "MMM d, yyyy"
        UiLanguage.German -> "d. MMM yyyy"
        else -> "yyyy年M月d日"
    }
    return SimpleDateFormat(pattern, language.locale).format(Date(millis))
}
