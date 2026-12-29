package br.ufop.campus.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val CampusCardRadius = 20.dp
val CampusGroupedRadius = 20.dp
val CampusControlRadius = 12.dp
val CampusSheetRadius = 28.dp
val CampusPillRadius = 999.dp

enum class CampusAccentColor(
    val storageKey: String,
    val displayName: String,
    val previewHex: String
) {
    GREEN("GREEN", "Mata", "#216B4A"),
    RED("RED", "Vinho", "#8C1D35"),
    ORANGE("ORANGE", "Terracota", "#B54717"),
    PURPLE("PURPLE", "Ametista", "#5F3DC4"),
    YELLOW("YELLOW", "Ouro Velho", "#94630C"),
    CYAN("CYAN", "Mineral", "#126E7B"),
    BROWN("BROWN", "Cacau", "#734A34"),
    PINK("PINK", "Rubi", "#A62660"),
    BLUE("BLUE", "Cobalto", "#2557B8"),
    ONYX("ONYX", "Ônix", "#18181B"),
    PAPER("PAPER", "Papel", "#F6F4F5");

    fun palette(isDark: Boolean): CampusTonalPalette = when (this to isDark) {
        GREEN to true -> CampusTonalPalette(
            canvas = Color(0xFF101513),
            surface1 = Color(0xFF1A2520),
            surface2 = DarkSelectedPillBg,
            primary = DarkPrimaryGreen,
            onPrimary = Color.White,
            highlight = DarkSelectedPillText,
            ink = DarkTextPrimary,
            onSurfaceVariant = DarkTextSecondary,
            outline = Color(0xFF43594F),
            outlineVariant = Color(0xFF2D3F36)
        )
        GREEN to false -> CampusTonalPalette(
            canvas = Color(0xFFF3F8F5),
            surface1 = Color.White,
            surface2 = LightSelectedPillBg,
            primary = LightPrimaryGreen,
            onPrimary = Color.White,
            highlight = LightSelectedPillText,
            ink = LightSelectedPillText,
            onSurfaceVariant = LightTextSecondary,
            outline = Color(0xFFB1C7BC),
            outlineVariant = Color(0xFFDCE7E1)
        )
        RED to true -> CampusTonalPalette(
            canvas = DarkBackground,
            surface1 = DarkSurface,
            surface2 = DarkPrimaryContainerRed,
            primary = DarkPrimaryRed,
            onPrimary = Color.White,
            highlight = DarkOnPrimaryContainerRed,
            ink = DarkTextPrimary,
            onSurfaceVariant = DarkTextSecondary,
            outline = DarkOutline,
            outlineVariant = DarkCardBorder
        )
        RED to false -> CampusTonalPalette(
            canvas = LightBackground,
            surface1 = Color.White,
            surface2 = LightPrimaryContainerRed,
            primary = LightPrimaryRed,
            onPrimary = Color.White,
            highlight = LightOnPrimaryContainerRed,
            ink = LightOnPrimaryContainerRed,
            onSurfaceVariant = LightTextSecondary,
            outline = LightOutline,
            outlineVariant = LightCardBorder
        )
        ORANGE to true -> CampusTonalPalette(
            canvas = Color(0xFF161210),
            surface1 = Color(0xFF261E19),
            surface2 = DarkPrimaryContainerOrange,
            primary = DarkPrimaryOrange,
            onPrimary = Color.White,
            highlight = DarkOnPrimaryContainerOrange,
            ink = DarkTextPrimary,
            onSurfaceVariant = DarkTextSecondary,
            outline = Color(0xFF614D41),
            outlineVariant = Color(0xFF45362D)
        )
        ORANGE to false -> CampusTonalPalette(
            canvas = Color(0xFFFAF5F2),
            surface1 = Color.White,
            surface2 = LightPrimaryContainerOrange,
            primary = LightPrimaryOrange,
            onPrimary = Color.White,
            highlight = LightOnPrimaryContainerOrange,
            ink = LightOnPrimaryContainerOrange,
            onSurfaceVariant = LightTextSecondary,
            outline = Color(0xFFD6C0B3),
            outlineVariant = Color(0xFFEDE2DA)
        )
        PURPLE to true -> CampusTonalPalette(
            canvas = Color(0xFF131117),
            surface1 = Color(0xFF201C29),
            surface2 = DarkPrimaryContainerPurple,
            primary = DarkPrimaryPurple,
            onPrimary = Color.White,
            highlight = DarkOnPrimaryContainerPurple,
            ink = DarkTextPrimary,
            onSurfaceVariant = DarkTextSecondary,
            outline = Color(0xFF53486B),
            outlineVariant = Color(0xFF3A324D)
        )
        PURPLE to false -> CampusTonalPalette(
            canvas = Color(0xFFF6F4FA),
            surface1 = Color.White,
            surface2 = LightPrimaryContainerPurple,
            primary = LightPrimaryPurple,
            onPrimary = Color.White,
            highlight = LightOnPrimaryContainerPurple,
            ink = LightOnPrimaryContainerPurple,
            onSurfaceVariant = LightTextSecondary,
            outline = Color(0xFFC5BCDC),
            outlineVariant = Color(0xFFE4DEF0)
        )
        YELLOW to true -> CampusTonalPalette(
            canvas = Color(0xFF15130F),
            surface1 = Color(0xFF242017),
            surface2 = DarkPrimaryContainerYellow,
            primary = DarkPrimaryYellow,
            onPrimary = DarkOnPrimaryYellow,
            highlight = DarkOnPrimaryContainerYellow,
            ink = DarkTextPrimary,
            onSurfaceVariant = DarkTextSecondary,
            outline = Color(0xFF5D533C),
            outlineVariant = Color(0xFF423A2A)
        )
        YELLOW to false -> CampusTonalPalette(
            canvas = Color(0xFFFAF6EE),
            surface1 = Color.White,
            surface2 = LightPrimaryContainerYellow,
            primary = LightPrimaryYellow,
            onPrimary = LightOnPrimaryYellow,
            highlight = LightOnPrimaryContainerYellow,
            ink = LightOnPrimaryContainerYellow,
            onSurfaceVariant = LightTextSecondary,
            outline = Color(0xFFD2C4A8),
            outlineVariant = Color(0xFFEAE2D0)
        )
        CYAN to true -> CampusTonalPalette(
            canvas = Color(0xFF101517),
            surface1 = Color(0xFF192428),
            surface2 = DarkPrimaryContainerCyan,
            primary = DarkPrimaryCyan,
            onPrimary = DarkOnPrimaryCyan,
            highlight = DarkOnPrimaryContainerCyan,
            ink = DarkTextPrimary,
            onSurfaceVariant = DarkTextSecondary,
            outline = Color(0xFF3F5963),
            outlineVariant = Color(0xFF2C4047)
        )
        CYAN to false -> CampusTonalPalette(
            canvas = Color(0xFFF2F8F9),
            surface1 = Color.White,
            surface2 = LightPrimaryContainerCyan,
            primary = LightPrimaryCyan,
            onPrimary = LightOnPrimaryCyan,
            highlight = LightOnPrimaryContainerCyan,
            ink = LightOnPrimaryContainerCyan,
            onSurfaceVariant = LightTextSecondary,
            outline = Color(0xFFB0CBD1),
            outlineVariant = Color(0xFFD9E7EA)
        )
        BROWN to true -> CampusTonalPalette(
            canvas = Color(0xFF151210),
            surface1 = Color(0xFF241E1B),
            surface2 = DarkPrimaryContainerBrown,
            primary = DarkPrimaryBrown,
            onPrimary = DarkOnPrimaryBrown,
            highlight = DarkOnPrimaryContainerBrown,
            ink = DarkTextPrimary,
            onSurfaceVariant = DarkTextSecondary,
            outline = Color(0xFF5C4E46),
            outlineVariant = Color(0xFF423832)
        )
        BROWN to false -> CampusTonalPalette(
            canvas = Color(0xFFF8F5F3),
            surface1 = Color.White,
            surface2 = LightPrimaryContainerBrown,
            primary = LightPrimaryBrown,
            onPrimary = LightOnPrimaryBrown,
            highlight = LightOnPrimaryContainerBrown,
            ink = LightOnPrimaryContainerBrown,
            onSurfaceVariant = LightTextSecondary,
            outline = Color(0xFFCFC1B6),
            outlineVariant = Color(0xFFE8DFD9)
        )
        PINK to true -> CampusTonalPalette(
            canvas = Color(0xFF161114),
            surface1 = Color(0xFF261B21),
            surface2 = DarkPrimaryContainerPink,
            primary = DarkPrimaryPink,
            onPrimary = DarkOnPrimaryPink,
            highlight = DarkOnPrimaryContainerPink,
            ink = DarkTextPrimary,
            onSurfaceVariant = DarkTextSecondary,
            outline = Color(0xFF614353),
            outlineVariant = Color(0xFF452F3B)
        )
        PINK to false -> CampusTonalPalette(
            canvas = Color(0xFFFAF3F6),
            surface1 = Color.White,
            surface2 = LightPrimaryContainerPink,
            primary = LightPrimaryPink,
            onPrimary = LightOnPrimaryPink,
            highlight = LightOnPrimaryContainerPink,
            ink = LightOnPrimaryContainerPink,
            onSurfaceVariant = LightTextSecondary,
            outline = Color(0xFFD7BAC8),
            outlineVariant = Color(0xFFEEDCE4)
        )
        BLUE to true -> CampusTonalPalette(
            canvas = Color(0xFF101318),
            surface1 = Color(0xFF1A212D),
            surface2 = DarkPrimaryContainerBlue,
            primary = DarkPrimaryBlue,
            onPrimary = DarkOnPrimaryBlue,
            highlight = DarkOnPrimaryContainerBlue,
            ink = DarkTextPrimary,
            onSurfaceVariant = DarkTextSecondary,
            outline = Color(0xFF435370),
            outlineVariant = Color(0xFF2E3A4F)
        )
        BLUE to false -> CampusTonalPalette(
            canvas = Color(0xFFF3F6FA),
            surface1 = Color.White,
            surface2 = LightPrimaryContainerBlue,
            primary = LightPrimaryBlue,
            onPrimary = LightOnPrimaryBlue,
            highlight = LightOnPrimaryContainerBlue,
            ink = LightOnPrimaryContainerBlue,
            onSurfaceVariant = LightTextSecondary,
            outline = Color(0xFFB5C3DF),
            outlineVariant = Color(0xFFDCE4F2)
        )
        ONYX to true -> CampusTonalPalette(
            canvas = Color(0xFF111110),
            surface1 = Color(0xFF1B1A18),
            surface2 = DarkPrimaryContainerOnyx,
            primary = DarkPrimaryOnyx,
            onPrimary = DarkOnPrimaryOnyx,
            highlight = DarkOnPrimaryContainerOnyx,
            ink = Color(0xFFECEAE4),
            onSurfaceVariant = Color(0xFFB5B2AA),
            outline = Color(0xFF4F4D47),
            outlineVariant = Color(0xFF31302C)
        )
        ONYX to false -> CampusTonalPalette(
            canvas = Color(0xFFECEEF1),
            surface1 = Color(0xFFF8F9FA),
            surface2 = LightPrimaryContainerOnyx,
            primary = LightPrimaryOnyx,
            onPrimary = LightOnPrimaryOnyx,
            highlight = LightOnPrimaryContainerOnyx,
            ink = LightOnPrimaryContainerOnyx,
            onSurfaceVariant = Color(0xFF4B505A),
            outline = Color(0xFF8C929E),
            outlineVariant = Color(0xFFD0D5DD)
        )
        PAPER to true -> CampusTonalPalette(
            canvas = Color(0xFF1F1C1A),
            surface1 = Color(0xFF2B2724),
            surface2 = DarkPrimaryContainerPaper,
            primary = DarkPrimaryPaper,
            onPrimary = DarkOnPrimaryPaper,
            highlight = DarkOnPrimaryContainerPaper,
            ink = Color(0xFFF7F2EC),
            onSurfaceVariant = Color(0xFFD0C6BD),
            outline = Color(0xFF6E655E),
            outlineVariant = Color(0xFF47403B)
        )
        else -> CampusTonalPalette(
            canvas = Color(0xFFF6F4EF),
            surface1 = Color(0xFFFFFFFF),
            surface2 = LightPrimaryContainerPaper,
            primary = LightPrimaryPaper,
            onPrimary = LightOnPrimaryPaper,
            highlight = LightPrimaryPaper,
            ink = LightOnPrimaryContainerPaper,
            onSurfaceVariant = Color(0xFF635D61),
            outline = Color(0xFFC5BFC4),
            outlineVariant = Color(0xFFE5E1DC)
        )
    }

    companion object {
        fun fromKey(raw: String?): CampusAccentColor =
            entries.firstOrNull { it.storageKey.equals(raw?.trim(), ignoreCase = true) } ?: RED
    }
}

/**
 * Alinha automaticamente o modo Claro/Escuro ao escolher os temas monocromáticos explícitos:
 * - [CampusAccentColor.ONYX] (Preto/Ônix) → ativa Modo Escuro (OLED).
 * - [CampusAccentColor.PAPER] (Branco/Papel) → ativa Modo Claro (editorial).
 * Demais cores preservam o modo atual escolhido pelo usuário.
 */
fun resolveDarkThemeForAccentSelection(
    accent: CampusAccentColor,
    currentIsDark: Boolean
): Boolean = when (accent) {
    CampusAccentColor.ONYX -> true
    CampusAccentColor.PAPER -> false
    else -> currentIsDark
}

/**
 * Configurações do Sistema Global de Acessibilidade UFOP.
 */
data class CampusAccessibilitySettings(
    val screenReaderOptimized: Boolean = false,
    val fontScaleMultiplier: Float = 1.0f,
    val highContrastMode: Boolean = false,
    val reduceMotion: Boolean = false,
    val largeTouchTargets: Boolean = false,
    val boldTextBoost: Boolean = false
)

data class CampusAccessibilityController(
    val settings: CampusAccessibilitySettings = CampusAccessibilitySettings(),
    val updateSettings: (CampusAccessibilitySettings) -> Unit = {}
)

val LocalCampusAccessibility = staticCompositionLocalOf { CampusAccessibilityController() }

data class CampusThemeController(
    val isDark: Boolean = false,
    val toggleTheme: () -> Unit = {},
    val accentColor: CampusAccentColor = CampusAccentColor.RED,
    val selectAccentColor: (CampusAccentColor) -> Unit = {},
    val attendanceIndicatorStyle: String = "BADGE",
    val selectAttendanceIndicatorStyle: (String) -> Unit = {}
)

val LocalCampusThemeController = staticCompositionLocalOf { CampusThemeController() }

/**
 * Retorna borda editorial ultra-sutil (`1.dp`) no modo padrão (`outlineVariant`)
 * e borda reforçada (`1.5.dp`) quando `highContrastMode == true` (WCAG AAA).
 */
@Composable
fun campusCardBorder(strokeWidth: Dp = 1.5.dp): BorderStroke {
    val highContrast = LocalCampusAccessibility.current.settings.highContrastMode
    return if (highContrast) {
        BorderStroke(strokeWidth, MaterialTheme.colorScheme.outline)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f))
    }
}

/**
 * Elevação tonal sutil no Modo Claro (`1.dp`) sobre o Canvas pastel.
 */
@Composable
fun campusCardElevation(lightElevation: Dp = 1.dp): Dp {
    val isDark = LocalCampusThemeController.current.isDark
    val highContrast = LocalCampusAccessibility.current.settings.highContrastMode
    return if (!isDark && !highContrast) lightElevation else 0.dp
}

/**
 * Cor de destaque segura para texto/ícones pequenos sobre Surface 1 / Canvas.
 */
@Composable
fun campusAccentTextColor(): Color {
    val controller = LocalCampusThemeController.current
    val highContrast = LocalCampusAccessibility.current.settings.highContrastMode
    val palette = controller.accentColor.palette(controller.isDark)
    return when {
        controller.isDark && highContrast -> accessibleTextColor(
            baseColor = palette.highlight,
            isDarkSurface = true,
            surfaceColor = HighContrastDarkSurface,
            minContrast = 7.0
        )
        controller.isDark -> palette.highlight
        highContrast -> accessibleTextColor(
            baseColor = palette.primary,
            isDarkSurface = false,
            surfaceColor = HighContrastLightBackground,
            minContrast = 7.0
        )
        else -> palette.primary
    }
}

internal fun campusColorSchemeFor(
    darkTheme: Boolean,
    accentColor: CampusAccentColor,
    highContrast: Boolean = false
): ColorScheme {
    val pal = accentColor.palette(darkTheme)
    val inverse = accentColor.palette(!darkTheme).primary

    return if (darkTheme) {
        darkColorScheme(
            primary = pal.primary,
            onPrimary = pal.onPrimary,
            primaryContainer = pal.surface2,
            onPrimaryContainer = pal.highlight,
            inversePrimary = inverse,
            secondary = pal.primary,
            onSecondary = pal.onPrimary,
            secondaryContainer = pal.surface2,
            onSecondaryContainer = pal.highlight,
            tertiary = DepartmentCompPurple,
            onTertiary = Color.White,
            background = if (highContrast) HighContrastDarkBackground else pal.canvas,
            onBackground = if (highContrast) HighContrastDarkTextPrimary else pal.ink,
            surface = if (highContrast) HighContrastDarkSurface else pal.surface1,
            onSurface = if (highContrast) HighContrastDarkTextPrimary else pal.ink,
            surfaceVariant = if (highContrast) HighContrastDarkSurfaceVariant else pal.surface2,
            onSurfaceVariant = if (highContrast) HighContrastDarkTextSecondary else pal.onSurfaceVariant,
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = if (highContrast) HighContrastDarkBackground else pal.canvas,
            surfaceContainerLow = if (highContrast) HighContrastDarkBackground else pal.surface1,
            surfaceContainer = if (highContrast) HighContrastDarkSurface else pal.surface1,
            surfaceContainerHigh = if (highContrast) HighContrastDarkSurfaceVariant else pal.surface2,
            surfaceContainerHighest = if (highContrast) HighContrastDarkSurfaceVariant else pal.surface2,
            outline = if (highContrast) HighContrastDarkOutline else pal.outline,
            outlineVariant = if (highContrast) HighContrastDarkOutlineVariant else pal.outlineVariant
        )
    } else {
        val resolvedPrimary = if (highContrast) {
            accessibleTextColor(
                baseColor = pal.primary,
                isDarkSurface = false,
                surfaceColor = HighContrastLightBackground,
                minContrast = 7.0
            )
        } else {
            pal.primary
        }
        val resolvedOnPrimary = if (highContrast) {
            accessibleContentColorOn(resolvedPrimary)
        } else {
            pal.onPrimary
        }
        lightColorScheme(
            primary = resolvedPrimary,
            onPrimary = resolvedOnPrimary,
            primaryContainer = pal.surface2,
            onPrimaryContainer = pal.ink,
            inversePrimary = inverse,
            secondary = resolvedPrimary,
            onSecondary = resolvedOnPrimary,
            secondaryContainer = pal.surface2,
            onSecondaryContainer = pal.ink,
            tertiary = DepartmentCompPurple,
            onTertiary = Color.White,
            background = if (highContrast) HighContrastLightBackground else pal.canvas,
            onBackground = if (highContrast) HighContrastLightTextPrimary else pal.ink,
            surface = if (highContrast) HighContrastLightSurface else pal.surface1,
            onSurface = if (highContrast) HighContrastLightTextPrimary else pal.ink,
            surfaceVariant = if (highContrast) HighContrastLightSurfaceVariant else pal.surface2,
            onSurfaceVariant = if (highContrast) HighContrastLightTextSecondary else pal.onSurfaceVariant,
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = if (highContrast) HighContrastLightSurface else pal.surface1,
            surfaceContainerLow = if (highContrast) HighContrastLightSurface else pal.canvas,
            surfaceContainer = if (highContrast) HighContrastLightSurface else pal.surface1,
            surfaceContainerHigh = if (highContrast) HighContrastLightSurfaceVariant else pal.surface2,
            surfaceContainerHighest = if (highContrast) HighContrastLightSurfaceVariant else pal.surface2,
            outline = if (highContrast) HighContrastLightOutline else pal.outline,
            outlineVariant = if (highContrast) HighContrastLightOutlineVariant else pal.outlineVariant
        )
    }
}

@Composable
fun CampusTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentColor: CampusAccentColor = CampusAccentColor.RED,
    attendanceIndicatorStyle: String = "BADGE",
    accessibility: CampusAccessibilitySettings = CampusAccessibilitySettings(),
    onToggleDarkTheme: () -> Unit = {},
    onSelectAccentColor: (CampusAccentColor) -> Unit = {},
    onSelectAttendanceIndicatorStyle: (String) -> Unit = {},
    onUpdateAccessibility: (CampusAccessibilitySettings) -> Unit = {},
    content: @Composable () -> Unit
) {
    val colorScheme = campusColorSchemeFor(
        darkTheme = darkTheme,
        accentColor = accentColor,
        highContrast = accessibility.highContrastMode
    )
    val controller = CampusThemeController(
        isDark = darkTheme,
        toggleTheme = onToggleDarkTheme,
        accentColor = accentColor,
        selectAccentColor = onSelectAccentColor,
        attendanceIndicatorStyle = attendanceIndicatorStyle,
        selectAttendanceIndicatorStyle = onSelectAttendanceIndicatorStyle
    )
    val accessibilityController = CampusAccessibilityController(
        settings = accessibility,
        updateSettings = onUpdateAccessibility
    )

    val currentDensity = LocalDensity.current
    val effectiveFontScaleMultiplier = accessibility.fontScaleMultiplier.coerceIn(0.85f, 1.5f)
    val modifiedDensity = Density(
        density = currentDensity.density,
        fontScale = currentDensity.fontScale * effectiveFontScaleMultiplier
    )
    val typography = buildCampusTypography(boldTextBoost = accessibility.boldTextBoost)

    CompositionLocalProvider(
        LocalCampusThemeController provides controller,
        LocalCampusAccessibility provides accessibilityController,
        LocalDensity provides modifiedDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
