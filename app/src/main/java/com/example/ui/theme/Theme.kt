package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val EducLibColorScheme = lightColorScheme(
    primary = LibraryForest,
    onPrimary = Color.White,
    primaryContainer = LibrarySage,
    onPrimaryContainer = LibraryForestDeep,
    secondary = LibraryTerracotta,
    onSecondary = Color.White,
    secondaryContainer = LibraryApricot,
    onSecondaryContainer = LibraryInk,
    background = LibraryPaper,
    onBackground = LibraryInk,
    surface = LibrarySurface,
    onSurface = LibraryInk,
    surfaceVariant = LibrarySurfaceAlt,
    onSurfaceVariant = LibraryMuted,
    outline = LibraryControlOutline,
    error = StatusOverdueRedText,
    onError = Color.White,
    errorContainer = StatusOverdueRedBg,
    onErrorContainer = StatusOverdueRedText
)

// Escala tipográfica do iOS (tamanhos padrão em pontos, de typography.md › Large (default)).
// Sem fontes com serifa: o Apple usa sans-serif em toda a interface.
// No Android a fonte do sistema é a Roboto, porque a SF não pode ser embutida no app.
private fun appleStyle(size: Int, leading: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = leading.sp,
    letterSpacing = tracking.sp
)

val SchoolLibraryTypography = Typography(
    displayLarge = appleStyle(34, 41, FontWeight.Bold, 0.37),     // Large Title
    displayMedium = appleStyle(28, 34, FontWeight.Bold, 0.36),    // Title 1
    displaySmall = appleStyle(22, 28, FontWeight.Bold, 0.35),     // Title 2
    headlineLarge = appleStyle(28, 34, FontWeight.Bold, 0.36),    // Title 1
    headlineMedium = appleStyle(22, 28, FontWeight.Bold, 0.35),   // Title 2
    headlineSmall = appleStyle(20, 25, FontWeight.SemiBold, 0.38), // Title 3
    // Corpo e rótulos ficam nos tamanhos originais do app (16, 14, 12, 11). O app tem telas densas,
    // com mais de 110 textos fixos em 11 sp, então a escala padrão do iPhone (17/15/13) estourava os cartões.
    titleLarge = appleStyle(18, 24, FontWeight.SemiBold, -0.2),   // Headline
    titleMedium = appleStyle(16, 22, FontWeight.SemiBold, -0.2),  // Subhead
    titleSmall = appleStyle(14, 20, FontWeight.SemiBold, -0.1),   // Footnote
    bodyLarge = appleStyle(16, 22, FontWeight.Normal, -0.2),      // Body
    bodyMedium = appleStyle(14, 20, FontWeight.Normal, -0.1),     // Subhead
    bodySmall = appleStyle(12, 17, FontWeight.Normal, 0.0),       // Footnote
    labelLarge = appleStyle(14, 20, FontWeight.SemiBold, -0.1),   // Botões
    labelMedium = appleStyle(12, 16, FontWeight.Medium, 0.0),     // Botões menores
    labelSmall = appleStyle(11, 16, FontWeight.Medium, 0.0)       // Caption 2 (mínimo do iOS: 11 pt)
)

// Cantos arredondados contínuos, como nos cartões e folhas do iOS.
private val AppleShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = EducLibColorScheme,
        typography = SchoolLibraryTypography,
        shapes = AppleShapes,
        content = content
    )
}
