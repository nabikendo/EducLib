package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Paleta "papel e tinta": fundo de papel morno, tinta quase preta e um único verde-musgo
 * de ação. Estrutura e hierarquia seguem o HIG da Apple; a cor é do EducLib.
 * Os nomes antigos (Forest, Sage...) foram mantidos para não quebrar as telas;
 * o que importa são os valores.
 * Contrastes medidos: texto principal 15,4:1; texto secundário 5,3:1 sobre o papel; verde de ação 5,7:1 sobre o papel.
 */
val LibraryForest = Color(0xFF1F6B4C)        // ação principal (verde-musgo, 6,4:1 sobre branco)
val LibraryForestDeep = Color(0xFF14472F)    // verde escuro, texto sobre fundo verde claro
val LibrarySage = Color(0xFFE2EDE6)          // verde muito claro, seleção e indicadores
val LibrarySageStrong = Color(0xFFCADFD2)
val LibraryPaper = Color(0xFFF4F2EC)         // fundo da tela: papel morno, em vez do cinza frio do iOS
val LibrarySurface = Color(0xFFFFFFFF)       // cartões (secondarySystemGroupedBackground)
val LibrarySurfaceAlt = Color(0xFFE8E5DD)    // superfícies secundárias
val LibraryInk = Color(0xFF1B1B19)           // texto principal (15,4:1 sobre o papel)
val LibraryMuted = Color(0xFF66645E)         // texto secundário (5,3:1 sobre o papel)
val LibraryOutline = Color(0xFFDAD7CD)       // separadores
val LibraryControlOutline = Color(0xFF8A877E) // contorno de controles (3,6:1 sobre branco)
val LibraryTerracotta = Color(0xFFB4532A)    // terracota, usada só em detalhes pequenos
val LibraryApricot = Color(0xFFF6E6DC)       // terracota muito claro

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
val BentoLilacSecondary = LibrarySurfaceAlt
val BentoLilacSecondaryOn = LibraryInk

// Status is always conveyed with text as well as color.
val StatusAvailableGreenText = Color(0xFF1F7A36)  // 5,4:1 sobre branco
val StatusAvailableGreenBg = Color(0xFFE4F4E8)

val StatusBorrowedAmberText = Color(0xFF8A4B00)   // 6,2:1 sobre o fundo âmbar
val StatusBorrowedAmberBg = Color(0xFFFFF4DB)

val StatusOverdueRedText = Color(0xFFB00020)      // 7,3:1 sobre branco
val StatusOverdueRedBg = Color(0xFFFBE9EC)
