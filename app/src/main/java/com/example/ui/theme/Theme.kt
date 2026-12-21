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
    headlineLarge = appleStyle(30, 36, FontWeight.Bold, 0.3),     // título de tela
    headlineMedium = appleStyle(24, 30, FontWeight.Bold, 0.3),    // título de detalhe
    headlineSmall = appleStyle(20, 25, FontWeight.SemiBold, 0.3), // Title 3
    // Escala em torno do corpo de 16 sp (o app é denso, com cartões de livros e empréstimos):
    // nada abaixo de 12 sp, e cada degrau muda pelo menos 2 sp para a hierarquia aparecer.
    titleLarge = appleStyle(20, 26, FontWeight.SemiBold, 0.2),    // título de seção e estado vazio
    titleMedium = appleStyle(17, 23, FontWeight.SemiBold, -0.1),  // título de cartão
    titleSmall = appleStyle(15, 20, FontWeight.SemiBold, -0.1),
    bodyLarge = appleStyle(17, 23, FontWeight.Normal, -0.2),      // Body
    bodyMedium = appleStyle(15, 21, FontWeight.Normal, -0.1),
    bodySmall = appleStyle(13, 18, FontWeight.Normal, 0.0),       // nota de rodapé
    labelLarge = appleStyle(15, 20, FontWeight.SemiBold, -0.1),   // botões e filtros
    labelMedium = appleStyle(13, 17, FontWeight.Medium, 0.0),
    labelSmall = appleStyle(12, 16, FontWeight.Medium, 0.0)       // menor texto do app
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
