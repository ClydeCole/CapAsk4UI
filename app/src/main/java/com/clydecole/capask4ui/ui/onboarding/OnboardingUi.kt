package com.clydecole.capask4ui.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clydecole.capask4ui.ui.LocalCapAskColors

@Composable
internal fun OnboardingCard(
    iconContent: @Composable () -> Unit,
    title: String,
    body: String,
    content: @Composable () -> Unit,
) {
    val colors = LocalCapAskColors.current
    OnboardingCard(
        iconContent = iconContent,
        titleContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        bodyContent = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
        },
        content = content,
    )
}

@Composable
internal fun OnboardingCard(
    iconContent: (@Composable () -> Unit)? = null,
    titleContent: @Composable () -> Unit,
    bodyContent: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalCapAskColors.current

    // Every page reveals its body from under the title, growing downwards. The reveal starts on
    // the page's first frame (already true in the initial state) instead of on a state flip a
    // frame later, which would show one flat card and then animate.
    val reveal = remember { MutableTransitionState(false) }
    reveal.targetState = true

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.panel)
            .border(1.dp, colors.border, RoundedCornerShape(20.dp))
            .padding(20.dp),
    ) {
        if (iconContent != null) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.control),
                contentAlignment = Alignment.Center,
            ) {
                iconContent()
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
        titleContent()
        // Title and icon stay put; everything under them is clipped open from the top, so the
        // card looks like it unfolds downwards instead of appearing whole.
        AnimatedVisibility(
            visibleState = reveal,
            enter = expandVertically(
                animationSpec = tween(RevealMillis, easing = RevealEasing),
                expandFrom = Alignment.Top,
            ) + fadeIn(tween(RevealMillis, easing = RevealEasing)),
        ) {
            Column {
                Spacer(modifier = Modifier.height(8.dp))
                bodyContent()
                Spacer(modifier = Modifier.height(18.dp))
                content()
            }
        }
    }
}

/** The 22dp glyph inside an [OnboardingCard]'s 44dp tile. */
@Composable
internal fun OnboardingTileIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(22.dp),
        tint = LocalCapAskColors.current.onControl,
    )
}

internal val LicenseTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 11.sp,
    lineHeight = 17.sp,
)

/**
 * Ease-in-out: starts from rest, accelerates, is fastest around the middle, then decelerates.
 * Symmetric on purpose (0.5, 0, 0.5, 1) — `FastOutSlowInEasing` peaks early, which on a short
 * unfold reads as "jump then stop" instead of a visible build-up.
 */
private val RevealEasing = CubicBezierEasing(0.5f, 0f, 0.5f, 1f)

/** Slightly longer than the 220ms step slide, otherwise the curve is too quick to perceive. */
private const val RevealMillis = 260
