package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Paleta no estilo Apple (claro). Os valores seguem as cores de sistema do iOS:
 * fundo agrupado #F2F2F7, texto principal preto, texto secundário cinza,
 * azul de ação #0064D6 (versão escura do azul do sistema, para contraste de 5,5:1).
 * Os nomes antigos (Forest, Sage...) foram mantidos para não quebrar as telas;
 * o que importa são os valores.
 * Contrastes medidos: texto principal 18,8:1; texto secundário 4,7:1 sobre o fundo.
 */
val LibraryForest = Color(0xFF0064D6)        // ação principal (azul)
val LibraryForestDeep = Color(0xFF003F8C)    // azul escuro, texto sobre fundo azul claro
val LibrarySage = Color(0xFFE5F0FF)          // azul muito claro, seleção e indicadores
val LibrarySageStrong = Color(0xFFCFE3FF)
val LibraryPaper = Color(0xFFF2F2F7)         // fundo da tela (systemGroupedBackground)
val LibrarySurface = Color(0xFFFFFFFF)       // cartões (secondarySystemGroupedBackground)
val LibrarySurfaceAlt = Color(0xFFE5E5EA)    // superfícies secundárias (systemGray5)
val LibraryInk = Color(0xFF000000)           // texto principal (label)
val LibraryMuted = Color(0xFF6C6C70)         // texto secundário (4,7:1 sobre o fundo)
val LibraryOutline = Color(0xFFC6C6C8)       // separadores (systemGray3)
val LibraryControlOutline = Color(0xFF8E8E93) // contorno de controles (3,3:1 sobre branco)
val LibraryTerracotta = Color(0xFF1F7A36)    // verde do sistema (escurecido), destaque secundário
val LibraryApricot = Color(0xFFE4F4E8)       // verde muito claro

// Existing screen references are retained as aliases while features migrate to semantic tokens.
val ThemePurplePrimary = LibraryForest
val ThemePurpleLight = LibrarySage
val ThemeOnPrimary = Color.White
val ThemeBackground = LibraryPaper
val ThemeOnBackground = LibraryInk
val ThemeSecondaryText = LibraryMuted
val ThemeBorder = LibraryOutline

// Secondary layout accents, expressed with the softened EducLib palette.
val BentoPurpleActive = LibrarySageStrong
val BentoPurpleActiveOn = LibraryForestDeep
val BentoLilacSecondary = LibraryApricot
val BentoLilacSecondaryOn = LibraryInk

// Status is always conveyed with text as well as color.
val StatusAvailableGreenText = Color(0xFF1F7A36)  // 5,4:1 sobre branco
val StatusAvailableGreenBg = Color(0xFFE4F4E8)

val StatusBorrowedAmberText = Color(0xFF8A4B00)   // 6,2:1 sobre o fundo âmbar
val StatusBorrowedAmberBg = Color(0xFFFFF4DB)

val StatusOverdueRedText = Color(0xFFB00020)      // 7,3:1 sobre branco
val StatusOverdueRedBg = Color(0xFFFBE9EC)
