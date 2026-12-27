package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class OsThemePalette(
    val id: String,
    val displayName: String,
    val swatch: Color,
    val secondarySwatch: Color
) {
    OBSIDIAN_INDIGO("obsidian_indigo", "Obsidian Indigo", ObsidianIndigo, PrivacyEmerald),
    EMERALD_VAULT("emerald_vault", "Emerald Vault", VaultPrimary, ObsidianIndigo),
    AMBER_SAND("amber_sand", "Amber Sand", AmberPrimary, PrivacyEmerald),
    NORDIC_SLATE("nordic_slate", "Nordic Slate", SlatePrimary, ObsidianIndigo),
    ROSE_QUARTZ("rose_quartz", "Rose Quartz", RosePrimary, PrivacyEmerald);

    companion object {
        fun fromId(id: String): OsThemePalette =
            entries.firstOrNull { it.id == id } ?: OBSIDIAN_INDIGO
    }
}

enum class OsCornerStyle(val id: String, val label: String, val baseDp: Int) {
    SHARP("sharp", "Crisp", 10),
    BALANCED("balanced", "Balanced", 18),
    PILL("pill", "Soft", 26);

    companion object {
        fun fromId(id: String): OsCornerStyle =
            entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

fun buildColorScheme(palette: OsThemePalette, darkTheme: Boolean): ColorScheme {
    if (!darkTheme) {
        val primary = when (palette) {
            OsThemePalette.OBSIDIAN_INDIGO -> LightIndigoPrimary
            OsThemePalette.EMERALD_VAULT -> Color(0xFF0A7C59)
            OsThemePalette.AMBER_SAND -> Color(0xFF9A5B06)
            OsThemePalette.NORDIC_SLATE -> Color(0xFF0369A1)
            OsThemePalette.ROSE_QUARTZ -> Color(0xFFBE185D)
        }
        return lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primary.copy(alpha = 0.14f),
            onPrimaryContainer = primary,
            secondary = PrivacyEmeraldDark,
            onSecondary = Color.White,
            secondaryContainer = PrivacyEmeraldDark.copy(alpha = 0.14f),
            onSecondaryContainer = PrivacyEmeraldDark,
            tertiary = AlertAmberDark,
            error = ThreatCrimsonDark,
            background = LightIndigoBg,
            onBackground = LightIndigoText,
            surface = LightIndigoSurface,
            onSurface = LightIndigoText,
            surfaceVariant = LightIndigoCard,
            onSurfaceVariant = LightIndigoMuted,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF9FAFD),
            surfaceContainer = LightIndigoCard,
            surfaceContainerHigh = Color(0xFFE3E8F4),
            surfaceContainerHighest = Color(0xFFD9DFEE),
            outline = LightIndigoOutline,
            outlineVariant = LightIndigoOutline.copy(alpha = 0.6f)
        )
    }

    return when (palette) {
        OsThemePalette.OBSIDIAN_INDIGO -> darkColorScheme(
            primary = ObsidianIndigo,
            onPrimary = ObsidianOnPrimary,
            primaryContainer = Color(0xFF232B52),
            onPrimaryContainer = Color(0xFFDCE1FF),
            secondary = PrivacyEmerald,
            onSecondary = Color(0xFF04261C),
            secondaryContainer = Color(0xFF10382D),
            onSecondaryContainer = Color(0xFFA7F3D0),
            tertiary = AlertAmber,
            error = ThreatCrimson,
            background = ObsidianBg,
            onBackground = ObsidianText,
            surface = ObsidianSurface,
            onSurface = ObsidianText,
            surfaceVariant = ObsidianCard,
            onSurfaceVariant = ObsidianTextMuted,
            surfaceContainerLowest = Color(0xFF0A0C11),
            surfaceContainerLow = ObsidianSurface,
            surfaceContainer = ObsidianCard,
            surfaceContainerHigh = ObsidianCardHigh,
            surfaceContainerHighest = Color(0xFF303952),
            outline = ObsidianOutline,
            outlineVariant = ObsidianOutline.copy(alpha = 0.55f)
        )
        OsThemePalette.EMERALD_VAULT -> darkColorScheme(
            primary = VaultPrimary,
            onPrimary = VaultOnPrimary,
            primaryContainer = Color(0xFF134235),
            onPrimaryContainer = Color(0xFFBDF8E5),
            secondary = ObsidianIndigo,
            onSecondary = ObsidianOnPrimary,
            secondaryContainer = Color(0xFF1E2647),
            onSecondaryContainer = Color(0xFFD8DFFF),
            tertiary = AlertAmber,
            error = ThreatCrimson,
            background = VaultBg,
            onBackground = ObsidianText,
            surface = VaultSurface,
            onSurface = ObsidianText,
            surfaceVariant = VaultCard,
            onSurfaceVariant = Color(0xFF91B3A9),
            surfaceContainerLowest = Color(0xFF060E0C),
            surfaceContainerLow = VaultSurface,
            surfaceContainer = VaultCard,
            surfaceContainerHigh = Color(0xFF223D36),
            surfaceContainerHighest = Color(0xFF2B4C43),
            outline = Color(0xFF27443C),
            outlineVariant = Color(0xFF1E362F)
        )
        OsThemePalette.AMBER_SAND -> darkColorScheme(
            primary = AmberPrimary,
            onPrimary = AmberOnPrimary,
            primaryContainer = Color(0xFF473112),
            onPrimaryContainer = Color(0xFFFFE5B8),
            secondary = PrivacyEmerald,
            onSecondary = Color(0xFF04261C),
            secondaryContainer = Color(0xFF10382D),
            onSecondaryContainer = Color(0xFFA7F3D0),
            tertiary = ObsidianIndigo,
            error = ThreatCrimson,
            background = AmberBg,
            onBackground = Color(0xFFF6F1E9),
            surface = AmberSurface,
            onSurface = Color(0xFFF6F1E9),
            surfaceVariant = AmberCard,
            onSurfaceVariant = Color(0xFFB6A58D),
            surfaceContainerLowest = Color(0xFF0E0B07),
            surfaceContainerLow = AmberSurface,
            surfaceContainer = AmberCard,
            surfaceContainerHigh = Color(0xFF392E21),
            surfaceContainerHighest = Color(0xFF46392A),
            outline = Color(0xFF443728),
            outlineVariant = Color(0xFF33291E)
        )
        OsThemePalette.NORDIC_SLATE -> darkColorScheme(
            primary = SlatePrimary,
            onPrimary = SlateOnPrimary,
            primaryContainer = Color(0xFF12384C),
            onPrimaryContainer = Color(0xFFCFF1FE),
            secondary = PrivacyEmerald,
            onSecondary = Color(0xFF04261C),
            secondaryContainer = Color(0xFF10382D),
            onSecondaryContainer = Color(0xFFA7F3D0),
            tertiary = AlertAmber,
            error = ThreatCrimson,
            background = SlateBg,
            onBackground = Color(0xFFEAF2F8),
            surface = SlateSurface,
            onSurface = Color(0xFFEAF2F8),
            surfaceVariant = SlateCard,
            onSurfaceVariant = Color(0xFF93AABB),
            surfaceContainerLowest = Color(0xFF090D11),
            surfaceContainerLow = SlateSurface,
            surfaceContainer = SlateCard,
            surfaceContainerHigh = Color(0xFF253745),
            surfaceContainerHighest = Color(0xFF2F4454),
            outline = Color(0xFF2C4050),
            outlineVariant = Color(0xFF22323F)
        )
        OsThemePalette.ROSE_QUARTZ -> darkColorScheme(
            primary = RosePrimary,
            onPrimary = RoseOnPrimary,
            primaryContainer = Color(0xFF4B2139),
            onPrimaryContainer = Color(0xFFFFD8E7),
            secondary = PrivacyEmerald,
            onSecondary = Color(0xFF04261C),
            secondaryContainer = Color(0xFF10382D),
            onSecondaryContainer = Color(0xFFA7F3D0),
            tertiary = AlertAmber,
            error = ThreatCrimson,
            background = RoseBg,
            onBackground = Color(0xFFF6EDF4),
            surface = RoseSurface,
            onSurface = Color(0xFFF6EDF4),
            surfaceVariant = RoseCard,
            onSurfaceVariant = Color(0xFFB89CB2),
            surfaceContainerLowest = Color(0xFF0E090D),
            surfaceContainerLow = RoseSurface,
            surfaceContainer = RoseCard,
            surfaceContainerHigh = Color(0xFF3A2938),
            surfaceContainerHighest = Color(0xFF483446),
            outline = Color(0xFF443142),
            outlineVariant = Color(0xFF342432)
        )
    }
}

@Composable
fun ExperimentOsTheme(
    palette: OsThemePalette = OsThemePalette.OBSIDIAN_INDIGO,
    darkTheme: Boolean = true,
    cornerStyle: OsCornerStyle = OsCornerStyle.BALANCED,
    content: @Composable () -> Unit
) {
    val colorScheme = buildColorScheme(palette, darkTheme)
    val base = cornerStyle.baseDp
    val shapes = Shapes(
        small = RoundedCornerShape((base * 0.55f).dp),
        medium = RoundedCornerShape(base.dp),
        large = RoundedCornerShape((base + 6).dp),
        extraLarge = RoundedCornerShape((base + 12).dp)
    )
    MaterialTheme(
        colorScheme = colorScheme,
        typography = ExperimentOsTypography,
        shapes = shapes,
        content = content
    )
}
