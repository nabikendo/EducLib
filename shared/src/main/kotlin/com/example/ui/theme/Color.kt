package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Paleta do EducLib: dois estilos, cinco cores de destaque, claro e escuro.
 *
 * As telas usam sempre os mesmos nomes (LibraryForest, LibrarySurface…), e cada nome lê a paleta
 * atual em [EducColors.current]. Como é um estado do Compose, trocar a cor ou o modo redesenha o
 * app na hora, sem reiniciar.
 *
 * - Vidro: cinzas neutros. A cor vem das capas e do destaque, e o vidro das barras reflete isso.
 * - Expressive: tudo deriva do matiz do destaque, inclusive o fundo, como no Material 3.
 *
 * O contraste de todas as combinações é medido em PaletteContrastTest.
 */
enum class EducAccent(val label: String, internal val hue: Double, internal val chroma: Double) {
    VERDE("Verde", 160.0, 1.0),
    AZUL("Azul", 256.0, 1.0),
    TERRACOTA("Terracota", 38.0, 1.0),
    AMEIXA("Ameixa", 318.0, 1.0),
    GRAFITE("Grafite", 260.0, 0.15)
}

@Immutable
data class EducPalette(
    val isDark: Boolean,
    val accent: Color,          // botões e item selecionado
    val onAccent: Color,        // texto sobre o destaque
    val accentDeep: Color,      // texto sobre o destaque claro
    val accentSoft: Color,      // fundo de seleção
    val accentSoftStrong: Color,
    val paper: Color,           // fundo da tela
    val surface: Color,         // cartões e diálogos
    val surfaceAlt: Color,      // campos e superfícies secundárias
    val ink: Color,
    val muted: Color,
    val outline: Color,
    val controlOutline: Color,
    val terracotta: Color,
    val apricot: Color,
    val okText: Color,
    val okBg: Color,
    val warnText: Color,
    val warnBg: Color,
    val dangerText: Color,
    val dangerBg: Color
)

object EducColors {
    var current: EducPalette by mutableStateOf(palette(EducAccent.VERDE, dark = false))

    private data class Tones(
        val light: Color, val lightDeep: Color, val lightSoft: Color, val lightSoftStrong: Color,
        val dark: Color, val darkOn: Color, val darkDeep: Color, val darkSoft: Color, val darkSoftStrong: Color
    )

    private fun tones(accent: EducAccent): Tones = when (accent) {
        EducAccent.VERDE -> Tones(
            Color(0xFF1F6B4C), Color(0xFF14472F), Color(0xFFE2EDE6), Color(0xFFCADFD2),
            Color(0xFF7CCBA3), Color(0xFF0B2A1D), Color(0xFFBFE8D2), Color(0xFF1E3329), Color(0xFF27443A)
        )
        EducAccent.AZUL -> Tones(
            Color(0xFF1D5FA8), Color(0xFF103D70), Color(0xFFE1EAF6), Color(0xFFC9DAF0),
            Color(0xFF8DB8F0), Color(0xFF0B2344), Color(0xFFCFE0F7), Color(0xFF1B2738), Color(0xFF24344B)
        )
        EducAccent.TERRACOTA -> Tones(
            Color(0xFFA8462A), Color(0xFF6E2A16), Color(0xFFF6E4DC), Color(0xFFEDCDBF),
            Color(0xFFF0A285), Color(0xFF3D1608), Color(0xFFF8D3C4), Color(0xFF3A2520), Color(0xFF4A2E26)
        )
        EducAccent.AMEIXA -> Tones(
            Color(0xFF6A3F86), Color(0xFF452657), Color(0xFFECE3F2), Color(0xFFDCCBE7),
            Color(0xFFC9A6E3), Color(0xFF2B1438), Color(0xFFE8D8F3), Color(0xFF2E2436), Color(0xFF3C2F47)
        )
        EducAccent.GRAFITE -> Tones(
            Color(0xFF3D4450), Color(0xFF23272E), Color(0xFFE6E7EA), Color(0xFFD3D5DA),
            Color(0xFFB8C0CC), Color(0xFF1A1D22), Color(0xFFDDE2EA), Color(0xFF2A2D33), Color(0xFF363A41)
        )
    }

    fun palette(accent: EducAccent, dark: Boolean, expressive: Boolean = false, amoled: Boolean = false): EducPalette {
        val base = if (expressive) expressivePalette(accent, dark) else glassPalette(accent, dark)
        return if (dark && amoled) amoledPalette(base) else base
    }

    /** AMOLED: fundo preto puro e superfícies quase pretas, mantendo texto e destaque legíveis. */
    fun amoledPalette(base: EducPalette): EducPalette = base.copy(
        paper = Color(0xFF000000),
        surface = Color(0xFF0A0A0B),
        surfaceAlt = Color(0xFF16181B),
        outline = Color(0xFF26292E)
    )

    private fun glassPalette(accent: EducAccent, dark: Boolean): EducPalette {
        val t = tones(accent)
        return if (!dark) EducPalette(
            isDark = false,
            accent = t.light, onAccent = Color.White, accentDeep = t.lightDeep,
            accentSoft = t.lightSoft, accentSoftStrong = t.lightSoftStrong,
            paper = Color(0xFFF1F2F4), surface = Color(0xFFFFFFFF), surfaceAlt = Color(0xFFE4E6E9),
            ink = Color(0xFF17191C), muted = Color(0xFF565B62),
            outline = Color(0xFFD5D8DC), controlOutline = Color(0xFF7F858D),
            terracotta = Color(0xFFB4532A), apricot = Color(0xFFF6E6DC),
            okText = Color(0xFF1B7032), okBg = Color(0xFFE0F3E5),
            warnText = Color(0xFF8A4B00), warnBg = Color(0xFFFFF1D2),
            dangerText = Color(0xFFB00020), dangerBg = Color(0xFFFBE7EA)
        ) else EducPalette(
            isDark = true,
            accent = t.dark, onAccent = t.darkOn, accentDeep = t.darkDeep,
            accentSoft = t.darkSoft, accentSoftStrong = t.darkSoftStrong,
            paper = Color(0xFF0E0F11), surface = Color(0xFF1B1D20), surfaceAlt = Color(0xFF292C30),
            ink = Color(0xFFECEDEF), muted = Color(0xFFA6ABB2),
            outline = Color(0xFF34373C), controlOutline = Color(0xFF7C8189),
            terracotta = Color(0xFFF0A285), apricot = Color(0xFF3A2520),
            okText = Color(0xFF86D69A), okBg = Color(0xFF1A3322),
            warnText = Color(0xFFF2C27A), warnBg = Color(0xFF3A2C14),
            dangerText = Color(0xFFFF9C9C), dangerBg = Color(0xFF3D1C1F)
        )
    }

    private fun expressivePalette(accent: EducAccent, dark: Boolean): EducPalette {
        val base = glassPalette(accent, dark)
        val h = accent.hue
        fun tone(l: Double, c: Double, hue: Double = h) = oklch(l, c * accent.chroma, hue)
        // A terceira cor fica a 70 graus do destaque: aparentada, mas claramente outra.
        val third = (h + 70) % 360
        return if (!dark) base.copy(
            accent = tone(0.47, 0.15), onAccent = Color.White, accentDeep = tone(0.30, 0.10),
            accentSoft = tone(0.915, 0.055), accentSoftStrong = tone(0.87, 0.11),
            paper = tone(0.950, 0.020), surface = tone(0.992, 0.006), surfaceAlt = tone(0.905, 0.030),
            ink = tone(0.22, 0.025), muted = tone(0.42, 0.030),
            outline = tone(0.85, 0.030), controlOutline = tone(0.56, 0.035),
            terracotta = tone(0.47, 0.13, third), apricot = tone(0.91, 0.06, third)
        ) else base.copy(
            accent = tone(0.83, 0.13), onAccent = tone(0.25, 0.07), accentDeep = tone(0.93, 0.06),
            accentSoft = tone(0.33, 0.050), accentSoftStrong = tone(0.40, 0.095),
            paper = tone(0.175, 0.014), surface = tone(0.235, 0.020), surfaceAlt = tone(0.300, 0.026),
            ink = tone(0.93, 0.012), muted = tone(0.79, 0.025),
            outline = tone(0.38, 0.030), controlOutline = tone(0.63, 0.030),
            terracotta = tone(0.83, 0.11, third), apricot = tone(0.36, 0.07, third)
        )
    }
}

private val p: EducPalette get() = EducColors.current

val LibraryForest: Color get() = p.accent                 // ação principal
val LibraryOnAccent: Color get() = p.onAccent
val LibraryForestDeep: Color get() = p.accentDeep
val LibrarySage: Color get() = p.accentSoft
val LibrarySageStrong: Color get() = p.accentSoftStrong
val LibraryPaper: Color get() = p.paper
val LibrarySurface: Color get() = p.surface
val LibrarySurfaceAlt: Color get() = p.surfaceAlt
val LibraryInk: Color get() = p.ink
val LibraryMuted: Color get() = p.muted
val LibraryOutline: Color get() = p.outline
val LibraryControlOutline: Color get() = p.controlOutline
val LibraryTerracotta: Color get() = p.terracotta
val LibraryApricot: Color get() = p.apricot

// Nomes antigos usados pelas telas.
val ThemePurplePrimary: Color get() = LibraryForest
val ThemePurpleLight: Color get() = LibrarySage
val ThemeOnPrimary: Color get() = LibraryOnAccent
val ThemeBackground: Color get() = LibraryPaper
val ThemeOnBackground: Color get() = LibraryInk
val ThemeSecondaryText: Color get() = LibraryMuted
val ThemeBorder: Color get() = LibraryOutline

val BentoPurpleActive: Color get() = LibrarySageStrong
val BentoPurpleActiveOn: Color get() = LibraryForestDeep
val BentoLilacSecondary: Color get() = LibrarySurfaceAlt
val BentoLilacSecondaryOn: Color get() = LibraryInk

// A situação sempre vem com texto, além da cor.
val StatusAvailableGreenText: Color get() = p.okText
val StatusAvailableGreenBg: Color get() = p.okBg
val StatusBorrowedAmberText: Color get() = p.warnText
val StatusBorrowedAmberBg: Color get() = p.warnBg
val StatusOverdueRedText: Color get() = p.dangerText
val StatusOverdueRedBg: Color get() = p.dangerBg
