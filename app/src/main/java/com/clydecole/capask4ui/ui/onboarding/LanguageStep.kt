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
 * Page 1: interface language. Choosing a language applies immediately so the rest of the guide
 * (and this card itself) switches on the spot; the choice is also saved for later launches.
 *
 * Each language is a full-width row: the flag sits unframed on the far left, while a bordered box
 * holds the native name + English subtitle on the left and a radio marker on the right. The
 * selected box gets a dark outline and a check that scales in; everything else stays motion-only
 * (no ripple, no filled checkbox). The title tile shows the same language-exchange icon for every
 * language instead of a per-language 文 / US / DE glyph.
 *
 * Text changes animate instead of snapping: the old copy fades out towards the direction of
 * travel, then the new title and body slide in one after the other with a subtle scale-up.
 */
@Composable
internal fun LanguageStep(selected: UiLanguage, onSelect: (UiLanguage) -> Unit) {
    val colors = LocalCapAskColors.current
    val context = LocalContext.current
    val options = UiLanguage.entries
    // Resolve each language's own title/body up front so the exiting copy still shows the old
    // language while the incoming copy is already localised to the new one.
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
 * Direction-aware copy transition: exiting text drifts and fades away to the trailing side,
 * while the incoming text slides in from the side the selection moved towards, with a slight
 * scale so it feels like it settles into place.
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
 * Reserve enough vertical space for the longest copy so switching languages does not resize the
 * card and make the language rows below jump.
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
