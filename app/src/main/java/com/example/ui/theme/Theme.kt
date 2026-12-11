package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class VaultSemanticColors(
    val verified: Color,
    val warning: Color,
    val urgent: Color,
    val queued: Color,
    val gold: Color,
    val goldContainer: Color,
    val deepHero: Color,
    val deepHeroAccent: Color,
)

private val LightVaultSemanticColors = VaultSemanticColors(
    verified = StatusVerifiedGreen,
    warning = StatusWarningAmber,
    urgent = StatusUrgentRose,
    queued = StatusQueuedIndigo,
    gold = VaultGold,
    goldContainer = VaultGoldContainer,
    deepHero = VaultEmeraldDeep,
    deepHeroAccent = VaultMintGlow,
)

private val DarkVaultSemanticColors = VaultSemanticColors(
    verified = StatusVerifiedGreenDark,
    warning = StatusWarningAmberDark,
    urgent = StatusUrgentRoseDark,
    queued = StatusQueuedIndigoDark,
    gold = VaultGold,
    goldContainer = Color(0xFF332914),
    deepHero = Color(0xFF0A2622),
    deepHeroAccent = VaultMintGlow,
)

val LocalVaultColors = staticCompositionLocalOf { LightVaultSemanticColors }

private val DarkColorScheme = darkColorScheme(
    primary = VaultEmeraldBright,
    onPrimary = VaultEmeraldDeep,
    primaryContainer = Color(0xFF114B44),
    onPrimaryContainer = VaultMintContainer,
    secondary = VaultGold,
    onSecondary = Color(0xFF281D05),
    secondaryContainer = Color(0xFF382C11),
    onSecondaryContainer = VaultGoldContainer,
    tertiary = VaultMintGlow,
    onTertiary = VaultEmeraldDeep,
    background = ObsidianBg,
    onBackground = ObsidianInk,
    surface = ObsidianSurface,
    onSurface = ObsidianInk,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianMuted,
    outline = ObsidianOutline,
    error = StatusUrgentRoseDark,
    onError = Color(0xFF3D0310),
)

private val LightColorScheme = lightColorScheme(
    primary = VaultEmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = VaultMintContainer,
    onPrimaryContainer = VaultEmeraldDeep,
    secondary = VaultGold,
    onSecondary = Color(0xFF241A04),
    secondaryContainer = VaultGoldContainer,
    onSecondaryContainer = Color(0xFF3E2D08),
    tertiary = VaultEmeraldDeep,
    onTertiary = Color.White,
    background = AlabasterBg,
    onBackground = SlateInk,
    surface = AlabasterSurface,
    onSurface = SlateInk,
    surfaceVariant = AlabasterSurfaceVariant,
    onSurfaceVariant = SlateMuted,
    outline = SlateOutline,
    error = StatusUrgentRose,
    onError = Color.White,
)

enum class AppThemeMode {
    SYSTEM, LIGHT, DARK
}

@Composable
fun ReceiptVaultTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    forceDarkSystemBars: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkVaultSemanticColors else LightVaultSemanticColors

    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as? android.app.Activity)?.window
            if (window != null) {
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
                val useLightBars = !darkTheme && !forceDarkSystemBars
                controller.isAppearanceLightStatusBars = useLightBars
                controller.isAppearanceLightNavigationBars = useLightBars
            }
        }
    }

    CompositionLocalProvider(LocalVaultColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VaultTypography,
            content = content,
        )
    }
}
