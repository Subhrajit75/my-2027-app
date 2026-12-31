package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.AccentColor
import com.example.data.model.ThemeMode

data class ExtendedColors(
    val isDark: Boolean,
    val upcoming: Color,
    val upcomingBg: Color,
    val inProgress: Color,
    val inProgressBg: Color,
    val completed: Color,
    val completedBg: Color,
    val pending: Color,
    val pendingBg: Color,
    val overdue: Color,
    val overdueBg: Color,
    val chartPalette: List<Color>,
    val softDivider: Color
)

private val LightExtended = ExtendedColors(
    isDark = false,
    upcoming = StatusUpcomingLight,
    upcomingBg = StatusUpcomingBgLight,
    inProgress = StatusInProgressLight,
    inProgressBg = StatusInProgressBgLight,
    completed = StatusCompletedLight,
    completedBg = StatusCompletedBgLight,
    pending = StatusPendingLight,
    pendingBg = StatusPendingBgLight,
    overdue = StatusOverdueLight,
    overdueBg = StatusOverdueBgLight,
    chartPalette = ChartPaletteLight,
    softDivider = SoftDividerLight
)

private val DarkExtended = ExtendedColors(
    isDark = true,
    upcoming = StatusUpcomingDark,
    upcomingBg = StatusUpcomingBgDark,
    inProgress = StatusInProgressDark,
    inProgressBg = StatusInProgressBgDark,
    completed = StatusCompletedDark,
    completedBg = StatusCompletedBgDark,
    pending = StatusPendingDark,
    pendingBg = StatusPendingBgDark,
    overdue = StatusOverdueDark,
    overdueBg = StatusOverdueBgDark,
    chartPalette = ChartPaletteDark,
    softDivider = SoftDividerDark
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtended }

val My2027Shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private fun buildLightColorScheme(accent: AccentColor): ColorScheme {
    val (primary, primaryContainer, onPrimaryContainer) = when (accent) {
        AccentColor.LAVENDER -> Triple(LavenderPrimary, LavenderSoftLight, Color(0xFF312673))
        AccentColor.PASTEL_BLUE -> Triple(PastelBluePrimary, PastelBlueSoftLight, Color(0xFF1A4366))
        AccentColor.SAGE_GREEN -> Triple(SageGreenPrimary, SageGreenSoftLight, Color(0xFF1E482A))
        AccentColor.MUTED_PEACH -> Triple(MutedPeachPrimary, MutedPeachSoftLight, Color(0xFF5D2717))
    }
    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = PastelBluePrimary,
        onSecondary = Color.White,
        secondaryContainer = PastelBlueSoftLight,
        onSecondaryContainer = Color(0xFF1B3B58),
        tertiary = SageGreenPrimary,
        onTertiary = Color.White,
        tertiaryContainer = SageGreenSoftLight,
        onTertiaryContainer = Color(0xFF1E482A),
        error = MutedPeachPrimary,
        onError = Color.White,
        errorContainer = MutedPeachSoftLight,
        onErrorContainer = Color(0xFF632818),
        background = WarmWhite,
        onBackground = InkDark,
        surface = WarmWhite,
        onSurface = InkDark,
        surfaceVariant = SoftBeige,
        onSurfaceVariant = InkMutedLight,
        surfaceContainerLowest = SoftPaper,
        surfaceContainerLow = Color(0xFFF6F4EF),
        surfaceContainer = SoftBeige,
        surfaceContainerHigh = LightGrey,
        surfaceContainerHighest = Color(0xFFE5E2DB),
        outline = SoftDividerLight,
        outlineVariant = Color(0xFFEBE8E1)
    )
}

private fun buildDarkColorScheme(accent: AccentColor): ColorScheme {
    val (primary, primaryContainer, onPrimaryContainer) = when (accent) {
        AccentColor.LAVENDER -> Triple(LavenderDarkAccent, LavenderSoftDark, Color(0xFFDDD7FF))
        AccentColor.PASTEL_BLUE -> Triple(PastelBlueDarkAccent, PastelBlueSoftDark, Color(0xFFCDE5FA))
        AccentColor.SAGE_GREEN -> Triple(SageGreenDarkAccent, SageGreenSoftDark, Color(0xFFCDEBD5))
        AccentColor.MUTED_PEACH -> Triple(MutedPeachDarkAccent, MutedPeachSoftDark, Color(0xFFFBD6CA))
    }
    return darkColorScheme(
        primary = primary,
        onPrimary = Color(0xFF191626),
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = PastelBlueDarkAccent,
        onSecondary = Color(0xFF132230),
        secondaryContainer = PastelBlueSoftDark,
        onSecondaryContainer = Color(0xFFCDE5FA),
        tertiary = SageGreenDarkAccent,
        onTertiary = Color(0xFF142419),
        tertiaryContainer = SageGreenSoftDark,
        onTertiaryContainer = Color(0xFFCDEBD5),
        error = MutedPeachDarkAccent,
        onError = Color(0xFF33150C),
        errorContainer = MutedPeachSoftDark,
        onErrorContainer = Color(0xFFFBD6CA),
        background = CharcoalBg,
        onBackground = InkLight,
        surface = CharcoalBg,
        onSurface = InkLight,
        surfaceVariant = CharcoalSurfaceHigh,
        onSurfaceVariant = InkMutedDark,
        surfaceContainerLowest = Color(0xFF111115),
        surfaceContainerLow = CharcoalSurface,
        surfaceContainer = CharcoalSurfaceHigh,
        surfaceContainerHigh = CharcoalSurfaceHighest,
        surfaceContainerHighest = Color(0xFF3A3A47),
        outline = SoftDividerDark,
        outlineVariant = Color(0xFF282832)
    )
}

object My2027Theme {
    val colors: ExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalExtendedColors.current
}

@Composable
fun My2027Theme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentColor: AccentColor = AccentColor.LAVENDER,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) buildDarkColorScheme(accentColor) else buildLightColorScheme(accentColor)
    val extended = if (darkTheme) DarkExtended else LightExtended

    CompositionLocalProvider(LocalExtendedColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = My2027Shapes,
            content = content
        )
    }
}
