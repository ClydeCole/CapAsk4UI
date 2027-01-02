package com.clydecole.capask4ui.ui.onboarding

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.PillButton
import com.clydecole.capask4ui.ui.PrimaryButton
import com.clydecole.capask4ui.ui.SettingsDialog
import com.clydecole.capask4ui.ui.noRippleClickable

/**
 * 第 1 頁：Apache 2.0 聲明。核取方塊是下一頁的門檻，讓每一份 APK 都帶著授權條文
 * （Apache 2.0 要求聲明隨軟體一同散布），也確保使用者至少看過一次。
 *
 * 卡片刻意不強制固定高度：與按鍵綁定列不同，它下面沒有會被推擠的東西，
 * 而且頁面本身可以捲動。
 */
@Composable
internal fun LicenseStep(accepted: Boolean, onAcceptedChange: (Boolean) -> Unit) {
    var showLicense by rememberSaveable { mutableStateOf(false) }
    val texts = rememberLicenseTexts()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        OnboardingCard(
            iconContent = {
                Icon(
                    painter = painterResource(R.drawable.ic_document),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = LocalCapAskColors.current.onControl,
                )
            },
            title = stringResource(R.string.license_title),
            body = stringResource(R.string.license_body),
        ) {
            LicensePreview(
                license = texts.license,
                notice = texts.notice,
                onExpand = { showLicense = true },
            )
            // 核取方塊放在摘錄下方，而不是裡面：下方的小字說明這只是確認，
            // 所以標籤不承諾任何契約。
            Spacer(modifier = Modifier.height(16.dp))
            AgreementRow(
                checked = accepted,
                onToggle = { onAcceptedChange(!accepted) },
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.license_note),
                style = MaterialTheme.typography.bodySmall,
                color = LocalCapAskColors.current.muted,
                // 與標籤對齊，越過 24dp 方塊及其 12dp 間距。
                modifier = Modifier.padding(start = 36.dp),
            )
        }
    }

    if (showLicense) {
        LicenseDialog(
            license = texts.license,
            notice = texts.notice,
            onDismiss = { showLicense = false },
        )
    }
}

/**
 * 固定高度、**可捲動**視窗中的授權 + NOTICE 摘錄：`LICENSE:` 標籤在有框方塊外，
 * 空一行，接著 `NOTICE:` 標籤也在自己的有框方塊外。
 *
 * 「閱讀完整條文」pill 浮在底部邊緣，捲動的最後 [LicensePillFade] 距離內會往下沉並淡出 —
 * 捲到最底時最後幾行毫無遮擋，pill 看起來就像沉到卡片邊緣後面。
 */
@Composable
private fun LicensePreview(
    license: String,
    notice: String,
    onExpand: () -> Unit,
) {
    val colors = LocalCapAskColors.current
    val scroll = rememberScrollState()
    val density = LocalDensity.current

    // 1 = pill 完整顯示，0 = 捲到最底。內容沒有超出版面時 maxValue == 0，
    // 所以起始值為 1，而不是在第一次 layout 後才閃現。
    val remaining = (scroll.maxValue - scroll.value).coerceAtLeast(0)
    val fade = if (scroll.maxValue == 0) {
        1f
    } else {
        with(density) { remaining.toDp() / LicensePillFade }.coerceIn(0f, 1f)
    }
    val sink = with(density) { (1f - fade) * LicensePillSink.toPx() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(LicensePreviewHeight),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LicenseSectionLabel(text = "LICENSE:")
            LicenseTextBox(text = license, color = colors.muted)
            Spacer(modifier = Modifier.height(8.dp))
            LicenseSectionLabel(text = "NOTICE:")
            LicenseTextBox(text = notice, color = colors.muted)
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(74.dp)
                .graphicsLayer { alpha = fade }
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, colors.panel),
                    )
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
                .graphicsLayer {
                    alpha = fade
                    translationY = sink
                },
        ) {
            // 不可見後就移除，讓點不到的 pill 無法吃掉點擊。
            if (fade > 0.02f) {
                PillButton(
                    text = stringResource(R.string.license_read_full),
                    onClick = onExpand,
                )
            }
        }
    }
}

/**
 * 24dp 勾選方塊 + 標籤，合併成一個點擊目標。只有邊框顏色與勾勾有動畫；
 * 沒有 ripple、沒有填色狀態，與全 App 的「純動效」回饋一致。
 */
@Composable
private fun AgreementRow(checked: Boolean, onToggle: () -> Unit) {
    val colors = LocalCapAskColors.current
    val borderColor by animateColorAsState(
        targetValue = if (checked) colors.onControl else colors.border,
        animationSpec = tween(CheckMillis),
        label = "AgreementBorder",
    )
    val tick by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(CheckMillis),
        label = "AgreementTick",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .noRippleClickable(role = Role.Checkbox, onClick = onToggle)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(colors.panel)
                .border(1.5.dp, borderColor, RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                // 關閉時是不繪製（不是清除顏色），讓勾勾絕不會閃白。
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer {
                        alpha = tick
                        scaleX = 0.7f + 0.3f * tick
                        scaleY = 0.7f + 0.3f * tick
                    },
                tint = colors.onControl,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.license_agree),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private data class LicenseTexts(val license: String, val notice: String)

/**
 * 授權 + NOTICE 文字，讀自 `res/raw/license_apache.txt` 與 `res/raw/notice.txt`，
 * 讓預覽與對話框不會走樣。
 */
@Composable
private fun rememberLicenseTexts(): LicenseTexts {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            LicenseTexts(
                license = readRawText(context, R.raw.license_apache),
                notice = readRawText(context, R.raw.notice),
            )
        }.getOrDefault(LicenseTexts("", ""))
    }
}

private fun readRawText(context: Context, resId: Int): String =
    context.resources.openRawResource(resId)
        .bufferedReader()
        .use { it.readText() }
        .trim()
        .let(::reflowLicense)

@Composable
private fun LicenseSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = LocalCapAskColors.current.muted,
    )
}

@Composable
private fun LicenseTextBox(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    selectable: Boolean = false,
) {
    val colors = LocalCapAskColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.background)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        if (selectable) {
            SelectionContainer {
                Text(
                    text = text,
                    style = LicenseTextStyle,
                    color = color,
                )
            }
        } else {
            Text(
                text = text,
                style = LicenseTextStyle,
                color = color,
            )
        }
    }
}

/**
 * 檔案在約 80 欄處硬換行，但卡片只有約 40 個等寬字元寬，
 * 保留原本的換行會讓每一行再折一次，留下參差不齊的半行。
 * 把每個段落接回一行，交給 `Text` 自己換行。
 */
private fun reflowLicense(text: String): String =
    text.split(ParagraphBreak)
        .joinToString("\n\n") { paragraph ->
            paragraph.lines()
                .joinToString(" ") { it.trim() }
                .replace(SpaceRun, " ")
                .trim()
        }

@Composable
private fun LicenseDialog(license: String, notice: String, onDismiss: () -> Unit) {
    val colors = LocalCapAskColors.current
    SettingsDialog(
        title = stringResource(R.string.license_title),
        subtitle = LicenseCopyright,
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LicenseSectionLabel(text = "LICENSE:")
                LicenseTextBox(text = license, color = colors.onControl, selectable = true)
                Spacer(modifier = Modifier.height(8.dp))
                LicenseSectionLabel(text = "NOTICE:")
                LicenseTextBox(text = notice, color = colors.onControl, selectable = true)
            }
            Spacer(modifier = Modifier.height(16.dp))
            PrimaryButton(text = stringResource(R.string.action_close), onClick = onDismiss)
        }
    }
}

/** 必須與 `NOTICE` 的著作權行保持同步。 */
private const val LicenseCopyright = "Copyright Clyde Cole"

/** 授權摘錄方塊高度。這是「多顯示一些條文」唯一的旋鈕。 */
private val LicensePreviewHeight = 300.dp

/** 「閱讀完整條文」pill 下沉淡出所對應的捲動距離。 */
private val LicensePillFade = 56.dp

/** pill 消散時往下移動的距離，讀起來像「沉到邊緣後面」。 */
private val LicensePillSink = 24.dp

/** 勾選方塊邊框／勾勾動畫。 */
private const val CheckMillis = 180

/** `license_apache.txt` / `notice.txt` 以空行分段；見 [reflowLicense]。 */
private val ParagraphBreak = Regex("\\n\\s*\\n")
private val SpaceRun = Regex(" {2,}")
