package com.clydecole.capask4ui.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.clydecole.capask4ui.config.ThemeColor

/**
 * Design tokens copied from Composables UI (composables.com/ui, MIT) so the app
 * looks like their card style without adding the library as a dependency.
 */
@Immutable
internal data class CapAskColors(
    val background: Color,
    val panel: Color,
    val border: Color,
    val muted: Color,
    val primary: Color,
    val onPrimary: Color,
    val control: Color,
    val onControl: Color,
    val danger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    /** Pale blue label, e.g. 可檢視明細 next to a card title. */
    val infoContainer: Color,
    val onInfoContainer: Color,
    val glow: Color,
    /** 震動時長 slider: pale grey in front of the ball, white behind it. */
    val trackFront: Color,
    val trackBack: Color,
)

private val LightColors = CapAskColors(
    background = Color(0xFFF2F3F5),
    panel = Color(0xFFFFFFFF),
    border = Color(0xFFE8EAEE),
    muted = Color(0xFF6B7280),
    primary = Color(0xFF16202E),
    onPrimary = Color(0xFFFFFFFF),
    control = Color(0xFFECEEF2),
    onControl = Color(0xFF111827),
    danger = Color(0xFFE5484D),
    dangerContainer = Color(0xFFFDECEC),
    onDangerContainer = Color(0xFFB42318),
    success = Color(0xFF1F9D55),
    successContainer = Color(0xFFE7F6EC),
    onSuccessContainer = Color(0xFF1B7F4B),
    infoContainer = Color(0xFFE7EEFC),
    onInfoContainer = Color(0xFF3F6FD9),
    glow = Color(0xFFDCE6FB),
    trackFront = Color(0xFFDDE1E8),
    trackBack = Color(0xFFFFFFFF),
)

private val DarkColors = CapAskColors(
    background = Color(0xFF0B0E14),
    panel = Color(0xFF151A22),
    border = Color(0xFF2A303B),
    muted = Color(0xFF9AA3B2),
    primary = Color(0xFFF2F5FA),
    onPrimary = Color(0xFF16202E),
    control = Color(0xFF232A35),
    onControl = Color(0xFFE5E9F0),
    danger = Color(0xFFF87171),
    dangerContainer = Color(0xFF3A1D1F),
    onDangerContainer = Color(0xFFFCA5A5),
    success = Color(0xFF4ADE80),
    successContainer = Color(0xFF13301F),
    onSuccessContainer = Color(0xFF7EE2A8),
    infoContainer = Color(0xFF1A2740),
    onInfoContainer = Color(0xFF9CB9F0),
    glow = Color(0xFF14213A),
    trackFront = Color(0xFF2A303B),
    trackBack = Color(0xFFF2F5FA),
)

internal val LocalCapAskColors = staticCompositionLocalOf { LightColors }

/** Selected button accent; nested [CapAskTheme] calls inherit it unless overridden. */
internal val LocalThemeColor = staticCompositionLocalOf { ThemeColor.Default }

private val CapAskTypography = Typography().let { base ->
    base.copy(
        headlineMedium = base.headlineMedium.copy(
            fontSize = 28.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.Bold,
        ),
        bodyLarge = base.bodyLarge.copy(fontSize = 17.sp, lineHeight = 24.sp),
        bodyMedium = base.bodyMedium.copy(fontSize = 15.sp, lineHeight = 22.sp),
        bodySmall = base.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = base.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
    )
}

/**
 * Card-style theme for every screen. Follows the system light/dark setting; [themeColor]
 * overrides only `primary` / `onPrimary` (buttons), leaving the rest of the palette alone.
 */
@Composable
fun CapAskTheme(
    themeColor: ThemeColor = LocalThemeColor.current,
    content: @Composable () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val base = if (dark) DarkColors else LightColors
    val tokens = when (themeColor) {
        ThemeColor.Default -> base
        ThemeColor.Blue -> base.copy(
            primary = Color(0xFF3B5BA9),
            onPrimary = Color(0xFFFFFFFF),
        )
    }

    val scheme = if (dark) {
        darkColorScheme(
            primary = tokens.primary,
            onPrimary = tokens.onPrimary,
            background = tokens.background,
            onBackground = Color(0xFFE5E5E5),
            surface = tokens.panel,
            onSurface = Color(0xFFE5E5E5),
            surfaceVariant = tokens.control,
            onSurfaceVariant = tokens.muted,
            outline = tokens.border,
            error = tokens.danger,
        )
    } else {
        lightColorScheme(
            primary = tokens.primary,
            onPrimary = tokens.onPrimary,
            background = tokens.background,
            onBackground = Color.Black,
            surface = tokens.panel,
            onSurface = Color.Black,
            surfaceVariant = tokens.control,
            onSurfaceVariant = tokens.muted,
            outline = tokens.border,
            error = tokens.danger,
        )
    }

    CompositionLocalProvider(
        LocalCapAskColors provides tokens,
        LocalThemeColor provides themeColor,
    ) {
        MaterialTheme(colorScheme = scheme, typography = CapAskTypography, content = content)
    }
}
