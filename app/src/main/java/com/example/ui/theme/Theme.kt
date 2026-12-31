package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.local.UserRole

private fun buildLightRoleScheme(
    primary: Color,
    primaryContainer: Color,
    onPrimaryContainer: Color,
    secondary: Color,
    secondaryContainer: Color,
    onSecondaryContainer: Color,
    background: Color = IvoryBackground
): ColorScheme = lightColorScheme(
    primary = primary,
    onPrimary = Color.White,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = Color.White,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = RiskGreen,
    onTertiary = Color.White,
    tertiaryContainer = RiskGreenContainer,
    onTertiaryContainer = RiskGreenDarkContainer,
    background = background,
    onBackground = DeepInkText,
    surface = CrispWhiteSurface,
    onSurface = DeepInkText,
    surfaceVariant = CoolSlateVariant,
    onSurfaceVariant = MutedSlateText,
    outline = primary.copy(alpha = 0.82f),
    outlineVariant = primary.copy(alpha = 0.62f),
    error = RiskRed,
    onError = Color.White,
    errorContainer = RiskRedContainer,
    onErrorContainer = RiskRedDarkContainer
)

private fun buildDarkRoleScheme(
    primary: Color,
    onPrimary: Color,
    primaryContainer: Color,
    secondary: Color
): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = CrispLightText,
    secondary = secondary,
    onSecondary = Color.White,
    secondaryContainer = ObsidianSurfaceHigh,
    onSecondaryContainer = CrispLightText,
    tertiary = RiskGreen,
    onTertiary = Color.White,
    tertiaryContainer = RiskGreenDarkContainer,
    onTertiaryContainer = RiskGreenContainer,
    background = ObsidianBackground,
    onBackground = CrispLightText,
    surface = ObsidianSurface,
    onSurface = CrispLightText,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = SoftSlateText,
    outline = primary.copy(alpha = 0.85f),
    outlineVariant = primary.copy(alpha = 0.68f),
    error = RiskRed,
    onError = Color.White,
    errorContainer = RiskRedDarkContainer,
    onErrorContainer = RiskRedContainer
)

private fun roleColorScheme(
    userRole: UserRole?,
    isExternalRental: Boolean,
    darkTheme: Boolean
): ColorScheme {
    return when (userRole) {
        UserRole.OWNER, null -> if (darkTheme) {
            buildDarkRoleScheme(
                primary = BurnishedGoldLight,
                onPrimary = MidnightNavyDeep,
                primaryContainer = SlateTeal,
                secondary = ImperialTeal
            )
        } else {
            buildLightRoleScheme(
                primary = MidnightNavy,
                primaryContainer = BurnishedGoldContainer,
                onPrimaryContainer = MidnightNavyDeep,
                secondary = ImperialTeal,
                secondaryContainer = CoolSlateVariant,
                onSecondaryContainer = MidnightNavy
            )
        }

        UserRole.MANAGEMENT -> if (darkTheme) {
            buildDarkRoleScheme(
                primary = MgmtIndigoLight,
                onPrimary = MgmtIndigoDarkContainer,
                primaryContainer = MgmtIndigoDarkContainer,
                secondary = MgmtAzure
            )
        } else {
            buildLightRoleScheme(
                primary = MgmtIndigo,
                primaryContainer = MgmtIndigoContainer,
                onPrimaryContainer = MgmtIndigo,
                secondary = MgmtAzure,
                secondaryContainer = Color(0xFFE0F2FE),
                onSecondaryContainer = MgmtIndigo,
                background = Color(0xFFF3F5FC)
            )
        }

        UserRole.ADMINISTRATOR -> if (isExternalRental) {
            if (darkTheme) {
                buildDarkRoleScheme(
                    primary = AdminExtPlumLight,
                    onPrimary = AdminExtDarkContainer,
                    primaryContainer = AdminExtDarkContainer,
                    secondary = AdminExtAmber
                )
            } else {
                buildLightRoleScheme(
                    primary = AdminExtPlum,
                    primaryContainer = AdminExtContainer,
                    onPrimaryContainer = AdminExtPlum,
                    secondary = AdminExtAmber,
                    secondaryContainer = Color(0xFFFEF3C7),
                    onSecondaryContainer = AdminExtPlum,
                    background = Color(0xFFF8F4FC)
                )
            }
        } else {
            if (darkTheme) {
                buildDarkRoleScheme(
                    primary = AdminIntTealLight,
                    onPrimary = AdminIntDarkContainer,
                    primaryContainer = AdminIntDarkContainer,
                    secondary = AdminIntDeepSea
                )
            } else {
                buildLightRoleScheme(
                    primary = AdminIntTeal,
                    primaryContainer = AdminIntContainer,
                    onPrimaryContainer = AdminIntDeepSea,
                    secondary = AdminIntDeepSea,
                    secondaryContainer = Color(0xFFE0F2F7),
                    onSecondaryContainer = AdminIntDeepSea,
                    background = Color(0xFFF2F9FA)
                )
            }
        }

        UserRole.CASHIER -> if (darkTheme) {
            buildDarkRoleScheme(
                primary = CashierEmeraldLight,
                onPrimary = CashierDarkContainer,
                primaryContainer = CashierDarkContainer,
                secondary = CashierMint
            )
        } else {
            buildLightRoleScheme(
                primary = CashierEmerald,
                primaryContainer = CashierContainer,
                onPrimaryContainer = CashierDarkContainer,
                secondary = CashierMint,
                secondaryContainer = Color(0xFFDCFCE7),
                onSecondaryContainer = CashierDarkContainer,
                background = Color(0xFFF2FAF6)
            )
        }

        UserRole.HR -> if (darkTheme) {
            buildDarkRoleScheme(
                primary = HrCobaltLight,
                onPrimary = HrDarkContainer,
                primaryContainer = HrDarkContainer,
                secondary = HrSky
            )
        } else {
            buildLightRoleScheme(
                primary = HrCobalt,
                primaryContainer = HrContainer,
                onPrimaryContainer = HrDarkContainer,
                secondary = HrSky,
                secondaryContainer = Color(0xFFE0F2FE),
                onSecondaryContainer = HrDarkContainer,
                background = Color(0xFFF2F6FC)
            )
        }

        UserRole.SELLER -> if (darkTheme) {
            buildDarkRoleScheme(
                primary = SellerOceanLight,
                onPrimary = SellerDarkContainer,
                primaryContainer = SellerDarkContainer,
                secondary = BurnishedGold
            )
        } else {
            buildLightRoleScheme(
                primary = SellerOcean,
                primaryContainer = SellerContainer,
                onPrimaryContainer = SellerDarkContainer,
                secondary = BurnishedGold,
                secondaryContainer = BurnishedGoldContainer,
                onSecondaryContainer = DeepInkText,
                background = Color(0xFFF3FAFA)
            )
        }

        UserRole.ROTATOR -> if (darkTheme) {
            buildDarkRoleScheme(
                primary = RotatorCopperLight,
                onPrimary = RotatorDarkContainer,
                primaryContainer = RotatorDarkContainer,
                secondary = RotatorAmber
            )
        } else {
            buildLightRoleScheme(
                primary = RotatorCopper,
                primaryContainer = RotatorContainer,
                onPrimaryContainer = RotatorDarkContainer,
                secondary = RotatorAmber,
                secondaryContainer = Color(0xFFFEF3C7),
                onSecondaryContainer = RotatorDarkContainer,
                background = Color(0xFFFCF7F2)
            )
        }
    }
}

enum class SellerThemePalette(
    val labelEs: String,
    val subtitleEs: String,
    val previewPrimary: Color,
    val previewBg: Color,
    val previewAccent: Color,
    val forceDark: Boolean?,
    val previewExtra: Color? = null
) {
    ROLE_DEFAULT(
        labelEs = "Predeterminado del Rol",
        subtitleEs = "Paleta oficial de cada departamento",
        previewPrimary = SellerOcean,
        previewBg = Color(0xFFF3FAFA),
        previewAccent = BurnishedGold,
        forceDark = null
    ),
    GRAY_ZAPOTE_WHITE(
        labelEs = "Gris • Rojo Zapote • Blanco",
        subtitleEs = "Gris pizarra moderno, rojo zapote vivo y paneles blancos",
        previewPrimary = Color(0xFFD94E28),
        previewBg = Color(0xFFFFFFFF),
        previewAccent = Color(0xFF4B5563),
        forceDark = false
    ),
    DARK_GRAY_ZAPOTE_WHITE(
        labelEs = "Oscuro • Gris • Rojo Zapote • Blanco",
        subtitleEs = "Gris oscuro profundo, escala de grises, rojo zapote y blanco",
        previewPrimary = Color(0xFFEA582A),
        previewBg = Color(0xFF121416),
        previewAccent = Color(0xFF6B7280),
        forceDark = true,
        previewExtra = Color(0xFFFFFFFF)
    ),
    DARK(
        labelEs = "Modo Oscuro",
        subtitleEs = "Obsidiana de bajo brillo para jornadas nocturnas",
        previewPrimary = Color(0xFF38BDF8),
        previewBg = Color(0xFF0D141F),
        previewAccent = Color(0xFFE0B44E),
        forceDark = true
    ),
    SAPPHIRE_CORAL_PEARL(
        labelEs = "Zafiro • Coral • Perla",
        subtitleEs = "Azul zafiro brillante con acentos coral sobre perla",
        previewPrimary = Color(0xFF1D4ED8),
        previewBg = Color(0xFFF8FAFC),
        previewAccent = Color(0xFFE11D48),
        forceDark = false
    ),
    EMERALD_GOLD_IVORY(
        labelEs = "Esmeralda • Oro • Marfil",
        subtitleEs = "Verde esmeralda elegante con detalles dorados y marfil",
        previewPrimary = Color(0xFF047857),
        previewBg = Color(0xFFFAF8F3),
        previewAccent = Color(0xFFC9962B),
        forceDark = false
    ),
    WINE_AMBER_CREAM(
        labelEs = "Vino • Ámbar • Crema",
        subtitleEs = "Borgoña distinguido con ámbar cálido sobre fondo crema",
        previewPrimary = Color(0xFF881337),
        previewBg = Color(0xFFFFFBF5),
        previewAccent = Color(0xFFD97706),
        forceDark = false
    ),
    PETROL_TURQUOISE_WHITE(
        labelEs = "Petróleo • Turquesa • Blanco",
        subtitleEs = "Azul petróleo corporativo con turquesa fresco y blanco",
        previewPrimary = Color(0xFF0F4C5C),
        previewBg = Color(0xFFFFFFFF),
        previewAccent = Color(0xFF0D9488),
        forceDark = false
    ),
    LIGHT(
        labelEs = "Modo Claro Clásico",
        subtitleEs = "Fondo blanco nítido con océano y verde esmeralda",
        previewPrimary = Color(0xFF0B5D6B),
        previewBg = Color(0xFFFFFFFF),
        previewAccent = Color(0xFF0F9D68),
        forceDark = false
    ),
    GRAYSCALE(
        labelEs = "Escala de Grises",
        subtitleEs = "Monocromático tipo ticket térmico, sin fatiga visual",
        previewPrimary = Color(0xFF262626),
        previewBg = Color(0xFFF5F5F5),
        previewAccent = Color(0xFF525252),
        forceDark = false
    );

    companion object {
        fun fromKey(key: String): SellerThemePalette = when (key) {
            "WARM_AMBER" -> WINE_AMBER_CREAM
            else -> entries.firstOrNull { it.name == key } ?: ROLE_DEFAULT
        }
    }
}

private fun sellerCustomColorScheme(palette: SellerThemePalette): ColorScheme = when (palette) {
    SellerThemePalette.GRAY_ZAPOTE_WHITE -> lightColorScheme(
        primary = Color(0xFFD94E28),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFE4DA),
        onPrimaryContainer = Color(0xFF7A220B),
        secondary = Color(0xFF4B5563),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE5E7EB),
        onSecondaryContainer = Color(0xFF1F2937),
        tertiary = RiskGreen,
        onTertiary = Color.White,
        tertiaryContainer = RiskGreenContainer,
        onTertiaryContainer = RiskGreenDarkContainer,
        background = Color(0xFFF3F4F6),
        onBackground = Color(0xFF1F2937),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1F2937),
        surfaceVariant = Color(0xFFE5E7EB),
        onSurfaceVariant = Color(0xFF4B5563),
        outline = Color(0xFFD94E28).copy(alpha = 0.85f),
        outlineVariant = Color(0xFFD94E28).copy(alpha = 0.65f),
        error = RiskRed,
        onError = Color.White,
        errorContainer = RiskRedContainer,
        onErrorContainer = RiskRedDarkContainer
    )
    SellerThemePalette.DARK_GRAY_ZAPOTE_WHITE -> darkColorScheme(
        primary = Color(0xFFEA582A),
        onPrimary = Color.White,
        primaryContainer = Color(0xFF4A2115),
        onPrimaryContainer = Color(0xFFFFE4DA),
        secondary = Color(0xFF9CA3AF),
        onSecondary = Color(0xFF111315),
        secondaryContainer = Color(0xFF32363B),
        onSecondaryContainer = Color.White,
        tertiary = Color(0xFF34D399),
        onTertiary = Color(0xFF052E16),
        tertiaryContainer = Color(0xFF14382A),
        onTertiaryContainer = Color(0xFFD1FAE5),
        background = Color(0xFF121416),
        onBackground = Color.White,
        surface = Color(0xFF1C1F22),
        onSurface = Color(0xFFF9FAFB),
        surfaceVariant = Color(0xFF2B2F34),
        onSurfaceVariant = Color(0xFFD1D5DB),
        surfaceContainerLowest = Color(0xFF0E1012),
        surfaceContainerLow = Color(0xFF181A1D),
        surfaceContainer = Color(0xFF202327),
        surfaceContainerHigh = Color(0xFF282C31),
        surfaceContainerHighest = Color(0xFF343940),
        outline = Color(0xFFEA582A).copy(alpha = 0.85f),
        outlineVariant = Color(0xFF4B5563),
        error = Color(0xFFF87171),
        onError = Color(0xFF450A0A),
        errorContainer = Color(0xFF5C1919),
        onErrorContainer = Color(0xFFFEE2E2)
    )
    SellerThemePalette.SAPPHIRE_CORAL_PEARL -> buildLightRoleScheme(
        primary = Color(0xFF1D4ED8),
        primaryContainer = Color(0xFFDBEAFE),
        onPrimaryContainer = Color(0xFF1E3A8A),
        secondary = Color(0xFFE11D48),
        secondaryContainer = Color(0xFFFFE4E6),
        onSecondaryContainer = Color(0xFF881337),
        background = Color(0xFFF8FAFC)
    )
    SellerThemePalette.EMERALD_GOLD_IVORY -> buildLightRoleScheme(
        primary = Color(0xFF047857),
        primaryContainer = Color(0xFFD1FAE5),
        onPrimaryContainer = Color(0xFF064E3B),
        secondary = Color(0xFFC9962B),
        secondaryContainer = Color(0xFFFEF3C7),
        onSecondaryContainer = Color(0xFF78350F),
        background = Color(0xFFFAF8F3)
    )
    SellerThemePalette.WINE_AMBER_CREAM -> buildLightRoleScheme(
        primary = Color(0xFF881337),
        primaryContainer = Color(0xFFFFE4E6),
        onPrimaryContainer = Color(0xFF4C0519),
        secondary = Color(0xFFD97706),
        secondaryContainer = Color(0xFFFEF3C7),
        onSecondaryContainer = Color(0xFF78350F),
        background = Color(0xFFFFFBF5)
    )
    SellerThemePalette.PETROL_TURQUOISE_WHITE -> buildLightRoleScheme(
        primary = Color(0xFF0F4C5C),
        primaryContainer = Color(0xFFCFFAFE),
        onPrimaryContainer = Color(0xFF164E63),
        secondary = Color(0xFF0D9488),
        secondaryContainer = Color(0xFFCCFBF1),
        onSecondaryContainer = Color(0xFF115E59),
        background = Color(0xFFF4FBFB)
    )
    SellerThemePalette.LIGHT -> buildLightRoleScheme(
        primary = Color(0xFF0B5D6B),
        primaryContainer = Color(0xFFD9F3F7),
        onPrimaryContainer = Color(0xFF073B44),
        secondary = Color(0xFF0F9D68),
        secondaryContainer = Color(0xFFDCFCE7),
        onSecondaryContainer = Color(0xFF064E3B),
        background = Color(0xFFFFFFFF)
    )
    SellerThemePalette.DARK -> buildDarkRoleScheme(
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF082F49),
        primaryContainer = Color(0xFF163347),
        secondary = BurnishedGoldLight
    )
    SellerThemePalette.GRAYSCALE -> lightColorScheme(
        primary = Color(0xFF262626),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE5E5E5),
        onPrimaryContainer = Color(0xFF171717),
        secondary = Color(0xFF525252),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFD4D4D4),
        onSecondaryContainer = Color(0xFF171717),
        tertiary = Color(0xFF404040),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFE5E5E5),
        onTertiaryContainer = Color(0xFF171717),
        background = Color(0xFFF5F5F5),
        onBackground = Color(0xFF171717),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF171717),
        surfaceVariant = Color(0xFFE5E5E5),
        onSurfaceVariant = Color(0xFF525252),
        outline = Color(0xFF262626).copy(alpha = 0.82f),
        outlineVariant = Color(0xFF262626).copy(alpha = 0.62f),
        error = Color(0xFF404040),
        onError = Color.White,
        errorContainer = Color(0xFFD4D4D4),
        onErrorContainer = Color(0xFF171717)
    )
    SellerThemePalette.ROLE_DEFAULT -> roleColorScheme(UserRole.SELLER, false, false)
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun Prueba2Theme(
    userRole: UserRole? = null,
    isExternalRental: Boolean = false,
    sellerThemeKey: String = SellerThemePalette.ROLE_DEFAULT.name,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val activePalette = SellerThemePalette.fromKey(sellerThemeKey)
    val effectiveDark = activePalette.forceDark ?: darkTheme
    val colorScheme = if (activePalette != SellerThemePalette.ROLE_DEFAULT) {
        sellerCustomColorScheme(activePalette)
    } else {
        roleColorScheme(
            userRole = userRole,
            isExternalRental = isExternalRental,
            darkTheme = effectiveDark
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !effectiveDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
