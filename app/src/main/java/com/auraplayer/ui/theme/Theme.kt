package com.auraplayer.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.auraplayer.data.repository.SettingsManager

// Cyberpunk, VIP Luxury & Mysterious Enigmatic Palettes
fun getAuraDarkPalette(accent: String): androidx.compose.material3.ColorScheme {
    val upper = accent.uppercase()

    val (primary, secondary, tertiary, bg, surf, surfVar, onSurf) = when (upper) {
        // ---  COLORES MISTERIOSOS & ENIGMÁTICOS (Default: Cursed Notebook) ---
        "MYSTIC_OBSIDIAN", "MYSTIC", "OBSIDIAN", "CURSED_NOTEBOOK", "DEATH_NOTE" -> PaletteDefinition(
            primary = CursedNotebookColors.Crimson,      // Blood Red #B31217 (actions/active/tension only)
            secondary = CursedNotebookColors.Bone,       // Aged Bone #E6DFD3
            tertiary = CursedNotebookColors.ColdTeal,    // Cold Teal #2A9D8F (HUD sparingly)
            background = CursedNotebookColors.Void,      // Base #050505
            surface = CursedNotebookColors.Panel,        // Panel #0E0E10
            surfaceVariant = CursedNotebookColors.Hover, // Hover #131316
            onSurface = CursedNotebookColors.Bone        // Bone #E6DFD3
        )
        // Modo L: acentos rojo -> teal frío / cian, arte monocromo, hex visible
        "L_MODE" -> PaletteDefinition(
            primary = CursedNotebookColors.ColdTeal,
            secondary = Color(0xFF7FE3DC),
            tertiary = CursedNotebookColors.HoloWhite,
            background = CursedNotebookColors.Void,
            surface = CursedNotebookColors.Panel,
            surfaceVariant = CursedNotebookColors.Hover,
            onSurface = CursedNotebookColors.Bone
        )
        "MIDNIGHT_ECLIPSE", "ECLIPSE" -> PaletteDefinition(
            primary = Color(0xFFFF2A55),      // Blood Moon Rose
            secondary = Color(0xFF6366F1),    // Astral Midnight Indigo
            tertiary = Color(0xFF38BDF8),     // Starlight Ice
            background = Color(0xFF04060C),   // Eclipse Void
            surface = Color(0xFF0A0F1D),      // Midnight Slate
            surfaceVariant = Color(0xFF131B32), // Twilight Blue
            onSurface = Color(0xFFF1F5F9)
        )
        "PHANTOM_SPECTER", "SPECTER", "PHANTOM" -> PaletteDefinition(
            primary = Color(0xFF00FF9D),      // Toxic Bioluminescent Green
            secondary = Color(0xFF00E5FF),    // Spectral Ghost Cyan
            tertiary = Color(0xFF7C3AED),     // Phantom Purple
            background = Color(0xFF020706),   // Abyssal Deep Swamp
            surface = Color(0xFF061512),      // Dark Jade
            surfaceVariant = Color(0xFF0C241E), // Phosphorescent Murk
            onSurface = Color(0xFFEEFFF7)
        )
        "NEBULA_ENIGMA", "NEBULA", "ENIGMA" -> PaletteDefinition(
            primary = Color(0xFFE040FB),      // Cosmic Ultraviolet Magenta
            secondary = Color(0xFF00F0FF),    // Deep Nebula Cyan
            tertiary = Color(0xFFFFB300),     // Stardust Amber
            background = Color(0xFF06030F),   // Cosmic Deep Void
            surface = Color(0xFF100724),      // Starlight Dust
            surfaceVariant = Color(0xFF1C0E3D), // Cosmic Dust Violet
            onSurface = Color(0xFFFDF4FF)
        )
        "ABYSSAL_GOLD" -> PaletteDefinition(
            primary = Color(0xFFFFD166),      // Ritual Antique Gold
            secondary = Color(0xFFC084FC),    // Arcane Violet
            tertiary = Color(0xFF38BDF8),     // Astral Mist
            background = Color(0xFF060409),   // Cathedral Shadow
            surface = Color(0xFF110D18),      // Dark Velvet Obsidian
            surfaceVariant = Color(0xFF1E162B), // Ritual Chamber
            onSurface = Color(0xFFFFF8E7)
        )
        "BLOOD_VELVET" -> PaletteDefinition(
            primary = Color(0xFFFF1E42),      // Crimson Vampire Rose
            secondary = Color(0xFFA855F7),    // Nocturne Purple
            tertiary = Color(0xFFFF758F),     // Velvet Ember
            background = Color(0xFF080205),   // Gothic Void
            surface = Color(0xFF14060D),      // Deep Crimson Velvet
            surfaceVariant = Color(0xFF240B18), // Shadow Wine
            onSurface = Color(0xFFFFF0F3)
        )
        "ASTRAL_TEAL" -> PaletteDefinition(
            primary = Color(0xFF14F1D9),      // Spectral Teal
            secondary = Color(0xFF818CF8),    // Deep Astral Indigo
            tertiary = Color(0xFFC084FC),     // Ethereal Lavender
            background = Color(0xFF03080C),   // Abyssal Ocean Void
            surface = Color(0xFF07131C),      // Spectral Glass
            surfaceVariant = Color(0xFF0E2130), // Deep Mist
            onSurface = Color(0xFFECFEFF)
        )
        "VOID_ECLIPSE" -> PaletteDefinition(
            primary = Color(0xFF6366F1),      // Spectral Void Indigo
            secondary = Color(0xFFCBD5E1),    // Lunar Silver
            tertiary = Color(0xFF8B5CF6),     // Deep Eclipse Violet
            background = Color(0xFF000000),   // Pure Abyssal Void
            surface = Color(0xFF08080E),      // Obsidian Glass
            surfaceVariant = Color(0xFF121220), // Shadow Veil
            onSurface = Color(0xFFF1F5F9)
        )
        "EMERALD_ALCHEMY" -> PaletteDefinition(
            primary = Color(0xFF10B981),      // Deep Alchemical Emerald
            secondary = Color(0xFFFBBF24),    // Ancient Alchemy Gold
            tertiary = Color(0xFF34D399),     // Mystic Jade
            background = Color(0xFF020705),   // Night Forest Void
            surface = Color(0xFF07130E),      // Dark Emerald Glass
            surfaceVariant = Color(0xFF0E241B), // Alchemical Chamber
            onSurface = Color(0xFFECFDF5)
        )
        "CRIMSON_ORACLE" -> PaletteDefinition(
            primary = Color(0xFFE11D48),      // Ritual Crimson
            secondary = Color(0xFF9333EA),    // Dark Oracle Amethyst
            tertiary = Color(0xFFFDA4AF),     // Blood Rose Mist
            background = Color(0xFF050206),   // Cathedral Shadow
            surface = Color(0xFF110510),      // Oracle Velvet
            surfaceVariant = Color(0xFF200A1D), // Crimson Sanctum
            onSurface = Color(0xFFFFF1F2)
        )

        // ---  NEÓN & CLÁSICOS ---
        "AMOLED", "AMOLED_BLACK" -> PaletteDefinition(
            primary = Color(0xFF38BDF8),
            secondary = Color(0xFFA855F7),
            tertiary = Color(0xFF22C55E),
            background = Color(0xFF000000),
            surface = Color(0xFF090909),
            surfaceVariant = Color(0xFF141414),
            onSurface = Color(0xFFF8FAFC)
        )
        "CYBERPUNK" -> PaletteDefinition(
            primary = Color(0xFF00F0FF),
            secondary = Color(0xFFFF0055),
            tertiary = Color(0xFFFFE500),
            background = Color(0xFF040711),
            surface = Color(0xFF080F21),
            surfaceVariant = Color(0xFF101E3D),
            onSurface = Color(0xFFF0FDF4)
        )
        "SUNSET_GOLD", "GOLD" -> PaletteDefinition(
            primary = Color(0xFFFFD700),
            secondary = Color(0xFFFF9100),
            tertiary = Color(0xFFF59E0B),
            background = Color(0xFF080602),
            surface = Color(0xFF140F05),
            surfaceVariant = Color(0xFF241C0A),
            onSurface = Color(0xFFFFFBEB)
        )
        "CYAN" -> PaletteDefinition(
            primary = Color(0xFF06B6D4),
            secondary = Color(0xFF3B82F6),
            tertiary = Color(0xFFA855F7),
            background = Color(0xFF02070B),
            surface = Color(0xFF05131C),
            surfaceVariant = Color(0xFF0B2130),
            onSurface = Color(0xFFECFEFF)
        )
        "MAGENTA" -> PaletteDefinition(
            primary = Color(0xFFF43F5E),
            secondary = Color(0xFFA855F7),
            tertiary = Color(0xFF06B6D4),
            background = Color(0xFF0A0306),
            surface = Color(0xFF16080E),
            surfaceVariant = Color(0xFF270F1A),
            onSurface = Color(0xFFFFF1F2)
        )
        "GREEN" -> PaletteDefinition(
            primary = Color(0xFF10B981),
            secondary = Color(0xFF06B6D4),
            tertiary = Color(0xFFF59E0B),
            background = Color(0xFF020905),
            surface = Color(0xFF05160D),
            surfaceVariant = Color(0xFF0B2717),
            onSurface = Color(0xFFECFDF5)
        )
        else -> PaletteDefinition( // Velvet Purple default
            primary = Color(0xFFA855F7),
            secondary = Color(0xFFEC4899),
            tertiary = Color(0xFF06B6D4),
            background = Color(0xFF06040C),
            surface = Color(0xFF100B20),
            surfaceVariant = Color(0xFF1B1333),
            onSurface = Color(0xFFFAF5FF)
        )
    }

    return darkColorScheme(
        primary = primary,
        secondary = secondary,
        tertiary = tertiary,
        background = bg,
        surface = surf,
        surfaceVariant = surfVar,
        onPrimary = CursedNotebookColors.Bone,
        onSecondary = CursedNotebookColors.Void,
        onTertiary = CursedNotebookColors.Void,
        onBackground = onSurf,
        onSurface = onSurf,
        onSurfaceVariant = CursedNotebookColors.Ash,
        outline = CursedNotebookColors.InkStroke,
        outlineVariant = CursedNotebookColors.RuledLine
    )
}

private data class PaletteDefinition(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val onSurface: Color
)

// Acentos canónicos de la Suite Misteriosa: activan la ambientación arcano en toda la app
val MysteriousAccents = setOf(
    "MYSTIC_OBSIDIAN", "MIDNIGHT_ECLIPSE", "PHANTOM_SPECTER", "NEBULA_ENIGMA",
    "ABYSSAL_GOLD", "BLOOD_VELVET", "ASTRAL_TEAL",
    "VOID_ECLIPSE", "EMERALD_ALCHEMY", "CRIMSON_ORACLE"
)

fun isMysteriousAccent(accent: String): Boolean {
    val key = accent.uppercase()
    // Modo L (Phase 3) comparte la ambientación Death Note sin alterar el set canónico (10 acentos)
    return key in MysteriousAccents || key == "L_MODE"
}

/** Preferencias visuales globales reactivas para componentes compartidos. */
val LocalHighContrast = staticCompositionLocalOf { false }
val LocalReduceTransparency = staticCompositionLocalOf { false }
val LocalCompactDensity = staticCompositionLocalOf { false }
val LocalLimitedHudAccent = staticCompositionLocalOf { false }

private val OledSurfaceVariant = Color(0xFF0A0A0A)
private val HighContrastOnSurfaceVariant = Color(0xFFF5F5F5)
private val HighContrastOutline = Color(0xFFB8B8B8)
private val HighContrastOutlineVariant = Color(0xFF8A8A8A)
private val NeutralHudPrimary = Color(0xFFE6DFD3)
private val NeutralHudOnPrimary = Color(0xFF141312)
private val NeutralHudPrimaryContainer = Color(0xFF2A2824)
private val NeutralHudSecondary = Color(0xFFA8A29A)
private val NeutralHudSecondaryContainer = Color(0xFF24221F)
private val NeutralHudTertiary = Color(0xFF8F8A82)
private val NeutralHudTertiaryContainer = Color(0xFF1F1E1C)

@Composable
fun AuraTheme(
    accent: String = "MYSTIC_OBSIDIAN",
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val settings = remember(context) { SettingsManager.getInstance(context) }
    var colorScheme = when {
        dynamicColor && accent.equals("DYNAMIC", ignoreCase = true) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> getAuraDarkPalette(accent)
    }
    if (settings.oledPureBlack) {
        colorScheme = colorScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceVariant = OledSurfaceVariant
        )
    }
    if (settings.highContrastEnabled) {
        colorScheme = colorScheme.copy(
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = HighContrastOnSurfaceVariant,
            outline = HighContrastOutline,
            outlineVariant = HighContrastOutlineVariant
        )
    }
    if (settings.limitedHudAccentEnabled) {
        colorScheme = colorScheme.copy(
            primary = NeutralHudPrimary,
            onPrimary = NeutralHudOnPrimary,
            primaryContainer = NeutralHudPrimaryContainer,
            onPrimaryContainer = NeutralHudPrimary,
            secondary = NeutralHudSecondary,
            onSecondary = NeutralHudOnPrimary,
            secondaryContainer = NeutralHudSecondaryContainer,
            onSecondaryContainer = NeutralHudPrimary,
            tertiary = NeutralHudTertiary,
            onTertiary = NeutralHudOnPrimary,
            tertiaryContainer = NeutralHudTertiaryContainer,
            onTertiaryContainer = NeutralHudPrimary
        )
    }

    CompositionLocalProvider(
        LocalHighContrast provides settings.highContrastEnabled,
        LocalReduceTransparency provides settings.reduceTransparencyEnabled,
        LocalCompactDensity provides settings.compactDensity,
        LocalLimitedHudAccent provides settings.limitedHudAccentEnabled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CursedTypography,
            content = content
        )
    }
}
