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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppColorTheme

@Immutable
data class MasroofiFinanceColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val fabStart: Color,
    val fabEnd: Color
)

val LocalFinanceColors = staticCompositionLocalOf {
    MasroofiFinanceColors(
        income = IncomeGreenLight,
        incomeContainer = IncomeGreenContainerLight,
        expense = ExpenseRedLight,
        expenseContainer = ExpenseRedContainerLight,
        warning = WarningAmberLight,
        warningContainer = WarningAmberContainerLight,
        danger = DangerRedLight,
        heroStart = EmeraldPrimaryLight,
        heroEnd = Color(0xFF115E59),
        fabStart = Color(0xFF14B8A6),
        fabEnd = Color(0xFF0F766E)
    )
}

object MasroofiFinanceTheme {
    val colors: MasroofiFinanceColors
        @Composable
        get() = LocalFinanceColors.current
}

private fun resolveColorSchemeAndAccents(
    colorTheme: AppColorTheme,
    darkTheme: Boolean
): Pair<ColorScheme, MasroofiFinanceColors> {
    val baseSemanticLight = MasroofiFinanceColors(
        income = IncomeGreenLight,
        incomeContainer = IncomeGreenContainerLight,
        expense = ExpenseRedLight,
        expenseContainer = ExpenseRedContainerLight,
        warning = WarningAmberLight,
        warningContainer = WarningAmberContainerLight,
        danger = DangerRedLight,
        heroStart = EmeraldPrimaryLight,
        heroEnd = Color(0xFF115E59),
        fabStart = Color(0xFF14B8A6),
        fabEnd = Color(0xFF0F766E)
    )
    val baseSemanticDark = MasroofiFinanceColors(
        income = IncomeGreenDark,
        incomeContainer = IncomeGreenContainerDark,
        expense = ExpenseRedDark,
        expenseContainer = ExpenseRedContainerDark,
        warning = WarningAmberDark,
        warningContainer = WarningAmberContainerDark,
        danger = DangerRedDark,
        heroStart = Color(0xFF0F766E),
        heroEnd = Color(0xFF134E4A),
        fabStart = Color(0xFF14B8A6),
        fabEnd = Color(0xFF0F766E)
    )

    return when (colorTheme) {
        AppColorTheme.EMERALD -> {
            if (darkTheme) {
                darkColorScheme(
                    primary = EmeraldPrimaryDark,
                    onPrimary = OnEmeraldPrimaryDark,
                    primaryContainer = EmeraldPrimaryContainerDark,
                    onPrimaryContainer = OnEmeraldPrimaryContainerDark,
                    secondary = SlateSecondaryDark,
                    onSecondary = OnSlateSecondaryDark,
                    secondaryContainer = SlateSecondaryContainerDark,
                    onSecondaryContainer = OnSlateSecondaryContainerDark,
                    tertiary = IncomeGreenDark,
                    onTertiary = OnEmeraldPrimaryDark,
                    tertiaryContainer = IncomeGreenContainerDark,
                    onTertiaryContainer = IncomeGreenDark,
                    error = DangerRedDark,
                    background = BackgroundDark,
                    onBackground = OnBackgroundDark,
                    surface = Color(0xFF152033),
                    onSurface = OnSurfaceDark,
                    surfaceVariant = Color(0xFF1E2D45),
                    onSurfaceVariant = OnSurfaceVariantDark,
                    outline = OutlineDark
                ) to baseSemanticDark
            } else {
                lightColorScheme(
                    primary = EmeraldPrimaryLight,
                    onPrimary = OnEmeraldPrimaryLight,
                    primaryContainer = EmeraldPrimaryContainerLight,
                    onPrimaryContainer = OnEmeraldPrimaryContainerLight,
                    secondary = SlateSecondaryLight,
                    onSecondary = OnSlateSecondaryLight,
                    secondaryContainer = SlateSecondaryContainerLight,
                    onSecondaryContainer = OnSlateSecondaryContainerLight,
                    tertiary = IncomeGreenLight,
                    onTertiary = OnEmeraldPrimaryLight,
                    tertiaryContainer = IncomeGreenContainerLight,
                    onTertiaryContainer = IncomeGreenLight,
                    error = DangerRedLight,
                    background = BackgroundLight,
                    onBackground = OnBackgroundLight,
                    surface = SurfaceLight,
                    onSurface = OnSurfaceLight,
                    surfaceVariant = SurfaceVariantLight,
                    onSurfaceVariant = OnSurfaceVariantLight,
                    outline = OutlineLight
                ) to baseSemanticLight
            }
        }

        AppColorTheme.ROYAL_SAPPHIRE -> {
            if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFF60A5FA),
                    onPrimary = Color(0xFF082F49),
                    primaryContainer = Color(0xFF1E3A8A),
                    onPrimaryContainer = Color(0xFFDBEAFE),
                    secondary = Color(0xFF94A3B8),
                    onSecondary = Color(0xFF0F172A),
                    secondaryContainer = Color(0xFF1E293B),
                    onSecondaryContainer = Color(0xFFE2E8F0),
                    tertiary = IncomeGreenDark,
                    onTertiary = Color(0xFF052E16),
                    error = DangerRedDark,
                    background = Color(0xFF070D19),
                    onBackground = Color(0xFFF8FAFC),
                    surface = Color(0xFF111C33),
                    onSurface = Color(0xFFF8FAFC),
                    surfaceVariant = Color(0xFF1D2B4A),
                    onSurfaceVariant = Color(0xFFCBD5E1),
                    outline = Color(0xFF334155)
                ) to baseSemanticDark.copy(
                    heroStart = Color(0xFF1D4ED8),
                    heroEnd = Color(0xFF172554),
                    fabStart = Color(0xFF3B82F6),
                    fabEnd = Color(0xFF1D4ED8)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF1D4ED8),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFDBEAFE),
                    onPrimaryContainer = Color(0xFF1E3A8A),
                    secondary = SlateSecondaryLight,
                    onSecondary = Color.White,
                    secondaryContainer = Color(0xFFE2E8F0),
                    onSecondaryContainer = Color(0xFF0F172A),
                    tertiary = IncomeGreenLight,
                    onTertiary = Color.White,
                    error = DangerRedLight,
                    background = Color(0xFFF8FAFC),
                    onBackground = Color(0xFF0F172A),
                    surface = Color.White,
                    onSurface = Color(0xFF0F172A),
                    surfaceVariant = Color(0xFFEFF6FF),
                    onSurfaceVariant = Color(0xFF334155),
                    outline = Color(0xFFCBD5E1)
                ) to baseSemanticLight.copy(
                    heroStart = Color(0xFF1D4ED8),
                    heroEnd = Color(0xFF1E3A8A),
                    fabStart = Color(0xFF3B82F6),
                    fabEnd = Color(0xFF1D4ED8)
                )
            }
        }

        AppColorTheme.NILE_GOLD -> {
            if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFFBBF24),
                    onPrimary = Color(0xFF451A03),
                    primaryContainer = Color(0xFF78350F),
                    onPrimaryContainer = Color(0xFFFEF3C7),
                    secondary = Color(0xFFD6D3D1),
                    onSecondary = Color(0xFF1C1917),
                    secondaryContainer = Color(0xFF292524),
                    onSecondaryContainer = Color(0xFFF5F5F4),
                    tertiary = IncomeGreenDark,
                    onTertiary = Color(0xFF052E16),
                    error = DangerRedDark,
                    background = Color(0xFF0C0A09),
                    onBackground = Color(0xFFFAFAF9),
                    surface = Color(0xFF1C1917),
                    onSurface = Color(0xFFFAFAF9),
                    surfaceVariant = Color(0xFF292524),
                    onSurfaceVariant = Color(0xFFD6D3D1),
                    outline = Color(0xFF57534E)
                ) to baseSemanticDark.copy(
                    heroStart = Color(0xFF92400E),
                    heroEnd = Color(0xFF292524),
                    fabStart = Color(0xFFF59E0B),
                    fabEnd = Color(0xFFB45309)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFFB45309),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFFEF3C7),
                    onPrimaryContainer = Color(0xFF451A03),
                    secondary = Color(0xFF44403C),
                    onSecondary = Color.White,
                    secondaryContainer = Color(0xFFF5F5F4),
                    onSecondaryContainer = Color(0xFF1C1917),
                    tertiary = IncomeGreenLight,
                    onTertiary = Color.White,
                    error = DangerRedLight,
                    background = Color(0xFFFAF8F5),
                    onBackground = Color(0xFF1C1917),
                    surface = Color.White,
                    onSurface = Color(0xFF1C1917),
                    surfaceVariant = Color(0xFFF5F2EB),
                    onSurfaceVariant = Color(0xFF57534E),
                    outline = Color(0xFFD6D3D1)
                ) to baseSemanticLight.copy(
                    heroStart = Color(0xFFB45309),
                    heroEnd = Color(0xFF451A03),
                    fabStart = Color(0xFFD97706),
                    fabEnd = Color(0xFF92400E)
                )
            }
        }

        AppColorTheme.AMETHYST -> {
            if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFFC084FC),
                    onPrimary = Color(0xFF2E1065),
                    primaryContainer = Color(0xFF4C1D95),
                    onPrimaryContainer = Color(0xFFF3E8FF),
                    secondary = Color(0xFFCBD5E1),
                    onSecondary = Color(0xFF1E1B4B),
                    secondaryContainer = Color(0xFF2A2042),
                    onSecondaryContainer = Color(0xFFE9D5FF),
                    tertiary = IncomeGreenDark,
                    onTertiary = Color(0xFF052E16),
                    error = DangerRedDark,
                    background = Color(0xFF0D0917),
                    onBackground = Color(0xFFFAF5FF),
                    surface = Color(0xFF19122B),
                    onSurface = Color(0xFFFAF5FF),
                    surfaceVariant = Color(0xFF281E42),
                    onSurfaceVariant = Color(0xFFD8B4FE),
                    outline = Color(0xFF4C1D95)
                ) to baseSemanticDark.copy(
                    heroStart = Color(0xFF6D28D9),
                    heroEnd = Color(0xFF2E1065),
                    fabStart = Color(0xFFA855F7),
                    fabEnd = Color(0xFF6D28D9)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF6D28D9),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFEDE9FE),
                    onPrimaryContainer = Color(0xFF2E1065),
                    secondary = SlateSecondaryLight,
                    onSecondary = Color.White,
                    secondaryContainer = Color(0xFFF3E8FF),
                    onSecondaryContainer = Color(0xFF1E1B4B),
                    tertiary = IncomeGreenLight,
                    onTertiary = Color.White,
                    error = DangerRedLight,
                    background = Color(0xFFFAF8FF),
                    onBackground = Color(0xFF1E1B4B),
                    surface = Color.White,
                    onSurface = Color(0xFF1E1B4B),
                    surfaceVariant = Color(0xFFF3E8FF),
                    onSurfaceVariant = Color(0xFF4C1D95),
                    outline = Color(0xFFDDD6FE)
                ) to baseSemanticLight.copy(
                    heroStart = Color(0xFF6D28D9),
                    heroEnd = Color(0xFF3B0764),
                    fabStart = Color(0xFF8B5CF6),
                    fabEnd = Color(0xFF6D28D9)
                )
            }
        }

        AppColorTheme.AMOLED_MIDNIGHT -> {
            if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFF34D399),
                    onPrimary = Color(0xFF022C22),
                    primaryContainer = Color(0xFF064E3B),
                    onPrimaryContainer = Color(0xFFD1FAE5),
                    secondary = Color(0xFF94A3B8),
                    onSecondary = Color.Black,
                    secondaryContainer = Color(0xFF161F29),
                    onSecondaryContainer = Color(0xFFF1F5F9),
                    tertiary = IncomeGreenDark,
                    onTertiary = Color.Black,
                    error = DangerRedDark,
                    background = Color(0xFF000000),
                    onBackground = Color(0xFFFFFFFF),
                    surface = Color(0xFF0D1218),
                    onSurface = Color(0xFFFFFFFF),
                    surfaceVariant = Color(0xFF17202A),
                    onSurfaceVariant = Color(0xFFCBD5E1),
                    outline = Color(0xFF334155)
                ) to baseSemanticDark.copy(
                    heroStart = Color(0xFF065F46),
                    heroEnd = Color(0xFF022C22),
                    fabStart = Color(0xFF10B981),
                    fabEnd = Color(0xFF047857)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF047857),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFD1FAE5),
                    onPrimaryContainer = Color(0xFF022C22),
                    secondary = Color(0xFF1E293B),
                    onSecondary = Color.White,
                    secondaryContainer = Color(0xFFE2E8F0),
                    onSecondaryContainer = Color(0xFF0F172A),
                    tertiary = IncomeGreenLight,
                    onTertiary = Color.White,
                    error = DangerRedLight,
                    background = Color(0xFFF8FAFC),
                    onBackground = Color(0xFF090D16),
                    surface = Color.White,
                    onSurface = Color(0xFF090D16),
                    surfaceVariant = Color(0xFFF1F5F9),
                    onSurfaceVariant = Color(0xFF334155),
                    outline = Color(0xFFCBD5E1)
                ) to baseSemanticLight.copy(
                    heroStart = Color(0xFF047857),
                    heroEnd = Color(0xFF064E3B),
                    fabStart = Color(0xFF10B981),
                    fabEnd = Color(0xFF047857)
                )
            }
        }
    }
}

val MasroofiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MasroofiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colorTheme: AppColorTheme = AppColorTheme.EMERALD,
    layoutDirection: LayoutDirection = LayoutDirection.Rtl,
    content: @Composable () -> Unit
) {
    val (colorScheme, financeColors) = resolveColorSchemeAndAccents(colorTheme, darkTheme)

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalFinanceColors provides financeColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = MasroofiShapes,
            content = content
        )
    }
}
