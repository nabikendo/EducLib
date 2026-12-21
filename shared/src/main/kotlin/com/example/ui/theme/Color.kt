package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Paleta "papel e tinta" do EducLib, agora com modo claro e escuro e cinco cores de destaque.
 *
 * As telas continuam usando os mesmos nomes (LibraryForest, LibrarySurface…), mas cada nome lê a
 * paleta atual em [EducColors.current]. Como é um estado do Compose, trocar a cor ou o modo
 * redesenha o app na hora, sem reiniciar.
 *
 * Contrastes medidos (texto sobre o fundo de cada modo): todos os destaques passam de 5:1 no claro
 * e de 8:1 no escuro; texto secundário 5,3:1 (claro) e 7,6:1 (escuro).
 */
enum class EducAccent(val label: String) {
    VERDE("Verde"),
    AZUL("Azul"),
    TERRACOTA("Terracota"),
    AMEIXA("Ameixa"),
    GRAFITE("Grafite")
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
    val dangerBg: Color,
    /** Luzes suaves do fundo no estilo vidro: é o que aparece desfocado atrás das barras. */
    val glowA: Color,
    val glowB: Color
)

object EducColors {
    var current: EducPalette by mutableStateOf(palette(EducAccent.VERDE, dark = false))

    private data class Tones(
        val light: Color, val lightDeep: Color, val lightSoft: Color, val lightSoftStrong: Color,
        val dark: Color, val darkOn: Color, val darkDeep: Color, val darkSoft: Color, val darkSoftStrong: Color,
        val glowLight: Color, val glowDark: Color
    )

    private fun tones(accent: EducAccent): Tones = when (accent) {
        EducAccent.VERDE -> Tones(
            Color(0xFF1F6B4C), Color(0xFF14472F), Color(0xFFE2EDE6), Color(0xFFCADFD2),
            Color(0xFF7CCBA3), Color(0xFF0B2A1D), Color(0xFFBFE8D2), Color(0xFF1E3329), Color(0xFF27443A),
            Color(0xFFB9D9C4), Color(0xFF1F4A37)
        )
        EducAccent.AZUL -> Tones(
            Color(0xFF1D5FA8), Color(0xFF103D70), Color(0xFFE1EAF6), Color(0xFFC9DAF0),
            Color(0xFF8DB8F0), Color(0xFF0B2344), Color(0xFFCFE0F7), Color(0xFF1B2738), Color(0xFF24344B),
            Color(0xFFBCD2EE), Color(0xFF1E3A5E)
        )
        EducAccent.TERRACOTA -> Tones(
            Color(0xFFA8462A), Color(0xFF6E2A16), Color(0xFFF6E4DC), Color(0xFFEDCDBF),
            Color(0xFFF0A285), Color(0xFF3D1608), Color(0xFFF8D3C4), Color(0xFF3A2520), Color(0xFF4A2E26),
            Color(0xFFF1CDBE), Color(0xFF5A2E20)
        )
        EducAccent.AMEIXA -> Tones(
            Color(0xFF6A3F86), Color(0xFF452657), Color(0xFFECE3F2), Color(0xFFDCCBE7),
            Color(0xFFC9A6E3), Color(0xFF2B1438), Color(0xFFE8D8F3), Color(0xFF2E2436), Color(0xFF3C2F47),
            Color(0xFFDCC8EA), Color(0xFF3F2A52)
        )
        EducAccent.GRAFITE -> Tones(
            Color(0xFF3D4450), Color(0xFF23272E), Color(0xFFE6E7EA), Color(0xFFD3D5DA),
            Color(0xFFB8C0CC), Color(0xFF1A1D22), Color(0xFFDDE2EA), Color(0xFF2A2D33), Color(0xFF363A41),
            Color(0xFFD5D8DE), Color(0xFF30343C)
        )
    }

    fun palette(accent: EducAccent, dark: Boolean): EducPalette {
        val t = tones(accent)
        return if (!dark) EducPalette(
            isDark = false,
            accent = t.light, onAccent = Color.White, accentDeep = t.lightDeep,
            accentSoft = t.lightSoft, accentSoftStrong = t.lightSoftStrong,
            paper = Color(0xFFF4F2EC), surface = Color(0xFFFFFFFF), surfaceAlt = Color(0xFFE8E5DD),
            ink = Color(0xFF1B1B19), muted = Color(0xFF66645E),
            outline = Color(0xFFDAD7CD), controlOutline = Color(0xFF8A877E),
            terracotta = Color(0xFFB4532A), apricot = Color(0xFFF6E6DC),
            okText = Color(0xFF1F7A36), okBg = Color(0xFFE4F4E8),
            warnText = Color(0xFF8A4B00), warnBg = Color(0xFFFFF4DB),
            dangerText = Color(0xFFB00020), dangerBg = Color(0xFFFBE9EC),
            glowA = t.glowLight, glowB = Color(0xFFF1DFCB)
        ) else EducPalette(
            isDark = true,
            accent = t.dark, onAccent = t.darkOn, accentDeep = t.darkDeep,
            accentSoft = t.darkSoft, accentSoftStrong = t.darkSoftStrong,
            paper = Color(0xFF141412), surface = Color(0xFF1F1F1C), surfaceAlt = Color(0xFF2B2A26),
            ink = Color(0xFFECEAE4), muted = Color(0xFFA9A69E),
            outline = Color(0xFF3A3934), controlOutline = Color(0xFF7D7A72),
            terracotta = Color(0xFFF0A285), apricot = Color(0xFF3A2520),
            okText = Color(0xFF86D69A), okBg = Color(0xFF1A3322),
            warnText = Color(0xFFF2C27A), warnBg = Color(0xFF3A2C14),
            dangerText = Color(0xFFFF8F8F), dangerBg = Color(0xFF3D1C1F),
            glowA = t.glowDark, glowB = Color(0xFF3A2A1E)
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
