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
    outline = SubtleBorderLight,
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
    outline = SubtleBorderDark,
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
    val forceDark: Boolean?
) {
    ROLE_DEFAULT(
        labelEs = "Predeterminado del Rol",
        subtitleEs = "Paleta oficial de Vendedor / Rotador",
        previewPrimary = SellerOcean,
        previewBg = Color(0xFFF3FAFA),
        previewAccent = BurnishedGold,
        forceDark = null
    ),
    LIGHT(
        labelEs = "Modo Claro",
        subtitleEs = "Fondo blanco nítido para alta visibilidad",
        previewPrimary = Color(0xFF0B5D6B),
        previewBg = Color(0xFFFFFFFF),
        previewAccent = Color(0xFF0F9D68),
        forceDark = false
    ),
    DARK(
        labelEs = "Modo Oscuro",
        subtitleEs = "Obsidiana de bajo brillo para sorteos nocturnos",
        previewPrimary = Color(0xFF38BDF8),
        previewBg = Color(0xFF0D141F),
        previewAccent = Color(0xFFE0B44E),
        forceDark = true
    ),
    GRAYSCALE(
        labelEs = "Escala de Grises",
        subtitleEs = "Monocromático tipo ticket térmico, sin fatiga",
        previewPrimary = Color(0xFF262626),
        previewBg = Color(0xFFF5F5F5),
        previewAccent = Color(0xFF525252),
        forceDark = false
    ),
    HIGH_CONTRAST(
        labelEs = "Alto Contraste",
        subtitleEs = "Marino profundo y dorado para exteriores",
        previewPrimary = Color(0xFF091B2E),
        previewBg = Color(0xFFFDFBF7),
        previewAccent = Color(0xFFC9962B),
        forceDark = false
    ),
    WARM_AMBER(
        labelEs = "Ámbar Cálido",
        subtitleEs = "Tono cálido antirreflejo para largas jornadas",
        previewPrimary = Color(0xFF9A3412),
        previewBg = Color(0xFFFFFBF5),
        previewAccent = Color(0xFFD97706),
        forceDark = false
    );

    companion object {
        fun fromKey(key: String): SellerThemePalette =
            entries.firstOrNull { it.name == key } ?: ROLE_DEFAULT
    }
}

private fun sellerCustomColorScheme(palette: SellerThemePalette): ColorScheme = when (palette) {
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
        outline = Color(0xFFA3A3A3),
        error = Color(0xFF404040),
        onError = Color.White,
        errorContainer = Color(0xFFD4D4D4),
        onErrorContainer = Color(0xFF171717)
    )
    SellerThemePalette.HIGH_CONTRAST -> buildLightRoleScheme(
        primary = MidnightNavyDeep,
        primaryContainer = BurnishedGoldContainer,
        onPrimaryContainer = MidnightNavyDeep,
        secondary = BurnishedGold,
        secondaryContainer = Color(0xFFFEF3C7),
        onSecondaryContainer = MidnightNavyDeep,
        background = Color(0xFFFDFBF7)
    )
    SellerThemePalette.WARM_AMBER -> buildLightRoleScheme(
        primary = Color(0xFF9A3412),
        primaryContainer = Color(0xFFFFEDD5),
        onPrimaryContainer = Color(0xFF7C2D12),
        secondary = Color(0xFFD97706),
        secondaryContainer = Color(0xFFFEF3C7),
        onSecondaryContainer = Color(0xFF78350F),
        background = Color(0xFFFFFBF5)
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
    val sellerPalette = if (userRole?.isStandardSeller == true) {
        SellerThemePalette.fromKey(sellerThemeKey)
    } else {
        SellerThemePalette.ROLE_DEFAULT
    }
    val effectiveDark = sellerPalette.forceDark ?: darkTheme
    val colorScheme = if (userRole?.isStandardSeller == true && sellerPalette != SellerThemePalette.ROLE_DEFAULT) {
        sellerCustomColorScheme(sellerPalette)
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
