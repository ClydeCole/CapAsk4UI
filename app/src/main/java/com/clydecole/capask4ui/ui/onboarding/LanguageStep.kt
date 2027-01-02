package com.clydecole.capask4ui.ui.onboarding

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.AppResources
import com.clydecole.capask4ui.config.UiLanguage
import com.clydecole.capask4ui.feedback.Haptics
import com.clydecole.capask4ui.ui.CardDivider
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.noRippleClickable

/**
 * 第 1 頁：介面語言。選擇語言會立即套用，讓引導的其餘部分（以及這張卡片本身）當場切換；
 * 選擇也會儲存供之後啟動使用。
 *
 * 每個語言是一整列：國旗不帶外框放在最左邊，右邊的有框方塊左側放母語名稱 + 英文副標題，
 * 右側放單選標記。選中的方塊會加上深色外框與縮放出現的勾勾；其餘維持純動效
 * （沒有 ripple、沒有填色核取方塊）。標題磚對每個語言都顯示相同的語言交換圖示，
 * 而不是各語言的 文／US／DE 字形。
 *
 * 文字變更以動畫呈現而不是直接跳換：舊文案朝行進方向淡出，接著新標題與內容
 * 一前一後滑入，並帶一點縮放。
 */
@Composable
internal fun LanguageStep(selected: UiLanguage, onSelect: (UiLanguage) -> Unit) {
    val colors = LocalCapAskColors.current
    val context = LocalContext.current
    val options = UiLanguage.entries
    // 事先解析每個語言自己的標題／內容，讓退場文案仍顯示舊語言，
    // 而進場文案已經是新的語言。
    val copy = remember(context) {
        options.associateWith { language ->
            val resources = AppResources.resources(context, language)
            LanguageCopy(
                title = resources.getString(R.string.onboarding_language_title),
                body = resources.getString(R.string.onboarding_language_body),
            )
        }
    }

    OnboardingCard(
        iconContent = {
            Icon(
                painter = painterResource(R.drawable.ic_language_exchange),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = colors.onControl,
            )
        },
        titleContent = {
            AnimatedContent(
                targetState = selected,
//                modifier = Modifier.heightIn(min = LanguageTitleMinHeight),
                transitionSpec = {
                    languageTextTransition(
                        forward = targetState.ordinal > initialState.ordinal,
                        delayMillis = TitleDelayMillis,
                        scale = TitleScaleFrom,
                    )
                },
                contentAlignment = Alignment.TopStart,
                label = "LanguageTitle",
            ) { language ->
                Text(
                    text = copy.getValue(language).title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        },
        bodyContent = {
            AnimatedContent(
                targetState = selected,
                modifier = Modifier.heightIn(min = LanguageBodyMinHeight),
                transitionSpec = {
                    languageTextTransition(
                        forward = targetState.ordinal > initialState.ordinal,
                        delayMillis = BodyDelayMillis,
                        scale = BodyScaleFrom,
                    )
                },
                contentAlignment = Alignment.TopStart,
                label = "LanguageBody",
            ) { language ->
                Text(
                    text = copy.getValue(language).body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            }
        },
    ) {
        CardDivider()
        Spacer(modifier = Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            options.forEach { language ->
                LanguageOptionRow(
                    selected = language == selected,
                    language = language,
                    onClick = {
                        Haptics.click(context, Haptics.ClickKind.Segment)
                        onSelect(language)
                    },
                )
            }
        }
    }
}

@Composable
private fun LanguageOptionRow(
    selected: Boolean,
    language: UiLanguage,
    onClick: () -> Unit,
) {
    val colors = LocalCapAskColors.current
    val shape = RoundedCornerShape(16.dp)
    val rowColor by animateColorAsState(
        targetValue = if (selected) colors.control else colors.panel,
        animationSpec = tween(RowAnimMillis, easing = FastOutSlowInEasing),
        label = "LanguageRowBackground",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.onControl else colors.border,
        animationSpec = tween(RowAnimMillis, easing = FastOutSlowInEasing),
        label = "LanguageRowBorder",
    )
    val markerFill by animateColorAsState(
        targetValue = if (selected) colors.onControl else Color.Transparent,
        animationSpec = tween(RowAnimMillis, easing = FastOutSlowInEasing),
        label = "LanguageMarkerFill",
    )
    val tick by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(RowAnimMillis, easing = FastOutSlowInEasing),
        label = "LanguageMarkerTick",
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LanguageFlag(language)
        Spacer(modifier = Modifier.width(12.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(shape)
                .background(rowColor)
                .border(1.25.dp, borderColor, shape)
                .noRippleClickable(role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = language.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = language.subtitle(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(markerFill)
                    .border(1.5.dp, borderColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (tick > 0.01f) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer {
                                alpha = tick
                                scaleX = 0.6f + 0.4f * tick
                                scaleY = 0.6f + 0.4f * tick
                            },
                        tint = colors.panel,
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguageFlag(language: UiLanguage) {
    Image(
        painter = painterResource(language.flagRes()),
        contentDescription = null,
        modifier = Modifier.size(42.dp),
        contentScale = ContentScale.Crop,
    )
}

@DrawableRes
private fun UiLanguage.flagRes(): Int = when (tag) {
    "zh-TW" -> R.drawable.language_flag_taiwan
    "zh-CN" -> R.drawable.language_flag_china
    "en-US" -> R.drawable.language_flag_us
    "de-DE" -> R.drawable.language_flag_germany
    else -> R.drawable.ic_language
}

private fun UiLanguage.subtitle(): String = when (this) {
    UiLanguage.TraditionalChinese -> "Traditional Chinese"
    UiLanguage.SimplifiedChinese -> "Simplified Chinese"
    UiLanguage.English -> "English"
    UiLanguage.German -> "German"
}

/**
 * 方向感知的文案轉場：退場文字朝尾端方向飄移並淡出，進場文字則從選擇移動的方向
 * 滑入，並帶輕微縮放，讓它像穩穩落定。
 */
private fun languageTextTransition(
    forward: Boolean,
    delayMillis: Int,
    scale: Float,
): ContentTransform {
    val sign = if (forward) 1 else -1
    val enter = fadeIn(
        tween(TextEnterMillis, delayMillis = delayMillis, easing = FastOutSlowInEasing),
    ) + slideInHorizontally(
        animationSpec = tween(
            TextEnterMillis,
            delayMillis = delayMillis,
            easing = FastOutSlowInEasing,
        ),
        initialOffsetX = { sign * it / 12 },
    ) + scaleIn(
        animationSpec = tween(
            TextEnterMillis,
            delayMillis = delayMillis,
            easing = FastOutSlowInEasing,
        ),
        initialScale = scale,
        transformOrigin = TransformOrigin(0f, 0.5f),
    )
    val exit = fadeOut(
        tween(TextExitMillis, easing = FastOutLinearInEasing),
    ) + slideOutHorizontally(
        animationSpec = tween(TextExitMillis, easing = FastOutLinearInEasing),
        targetOffsetX = { -sign * it / 16 },
    ) + scaleOut(
        animationSpec = tween(TextExitMillis, easing = FastOutLinearInEasing),
        targetScale = 1f - (1f - scale) / 2f,
        transformOrigin = TransformOrigin(0f, 0.5f),
    )
    return ContentTransform(
        targetContentEnter = enter,
        initialContentExit = exit,
        sizeTransform = SizeTransform(clip = false),
    )
}

private data class LanguageCopy(val title: String, val body: String)

/**
 * 為最長的文案預留足夠的垂直空間，讓切換語言時卡片不會改變高度、
 * 下方的語言列也不會跳動。
 */
//private val LanguageTitleMinHeight = 36.dp
private val LanguageBodyMinHeight = 40.dp

private const val TextEnterMillis = 300
private const val TextExitMillis = 130
private const val TitleDelayMillis = 40
private const val BodyDelayMillis = 80
private const val TitleScaleFrom = 0.94f
private const val BodyScaleFrom = 0.98f
private const val RowAnimMillis = 200
