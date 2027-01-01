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
 * Page 1: the Apache 2.0 notice. The checkbox is the gate for 下一頁, so every copy of the APK
 * carries the licence text (Apache 2.0 requires the notice to travel with the software) and the
 * user has seen it at least once.
 *
 * The card is deliberately not forced to a fixed height: unlike the key-binding rows there is
 * nothing below it that could be pushed, and the page itself scrolls.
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
            // The checkbox sits under the excerpt, not inside it: the small print below says it
            // is an acknowledgement, which is why the label does not promise a contract.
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
                // Lined up with the label, past the 24dp box and its 12dp gap.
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
 * Licence + NOTICE excerpt in a fixed-height, **scrollable** viewport: `LICENSE:` label outside
 * its bordered box, a blank line, then `NOTICE:` label outside its own bordered box.
 *
 * The 「閱讀完整條文」 pill floats over the bottom edge and, in the last [LicensePillFade]
 * of scrolling, sinks down and fades out — at the very end the last lines are unobstructed and
 * the pill reads as if it disappeared behind the card's edge.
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

    // 1 = pill fully shown, 0 = scrolled to the end. A non-overflowing text has maxValue == 0,
    // so it starts at 1 instead of flashing in after the first layout pass.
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
            // Removed once invisible so an unreachable pill cannot swallow taps.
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
 * 24dp tick box + label in one tap target. Only the border tint and the tick animate; there is
 * no ripple and no filled state, matching the rest of the app's "motion only" feedback.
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
                // Undrawn (not a cleared colour) when off, so the tick can never flash white.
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
 * Licence + NOTICE text, read from `res/raw/license_apache.txt` and `res/raw/notice.txt` so the
 * preview and the dialog cannot drift.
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
 * The file is hard-wrapped at ~80 columns but the card is only ~40 monospace characters wide,
 * so keeping the original newlines wraps every line twice and leaves ragged half-lines.
 * Join each paragraph back into one line and let `Text` do the wrapping.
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

/** Keep in sync with the copyright line of `NOTICE`. */
private const val LicenseCopyright = "Copyright Clyde Cole"

/** Licence excerpt box height. This is the only knob for "show more of the terms". */
private val LicensePreviewHeight = 300.dp

/** Scrolling distance over which the 「閱讀完整條文」 pill sinks and fades out. */
private val LicensePillFade = 56.dp

/** How far down the pill travels while it dissolves, reading as "sinking behind the edge". */
private val LicensePillSink = 24.dp

/** Tick-box border / checkmark animation. */
private const val CheckMillis = 180

/** Blank-line paragraph split in `license_apache.txt` / `notice.txt`; see [reflowLicense]. */
private val ParagraphBreak = Regex("\\n\\s*\\n")
private val SpaceRun = Regex(" {2,}")
