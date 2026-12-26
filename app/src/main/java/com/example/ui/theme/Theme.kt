package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Monta o esquema de cores do Material a partir da paleta atual (claro ou escuro). */
private fun educColorScheme(p: EducPalette) = if (p.isDark) darkColorScheme(
    primary = p.accent, onPrimary = p.onAccent,
    primaryContainer = p.accentSoft, onPrimaryContainer = p.accentDeep,
    secondary = p.accent, onSecondary = p.onAccent,
    tertiary = p.terracotta, onTertiary = p.paper, tertiaryContainer = p.apricot, onTertiaryContainer = p.ink,
    secondaryContainer = p.accentSoftStrong, onSecondaryContainer = p.accentDeep,
    background = p.paper, onBackground = p.ink,
    surface = p.surface, onSurface = p.ink,
    surfaceVariant = p.surfaceAlt, onSurfaceVariant = p.muted,
    surfaceContainerLowest = p.paper, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
    surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surfaceAlt,
    outline = p.controlOutline, outlineVariant = p.outline,
    error = p.dangerText, onError = p.paper, errorContainer = p.dangerBg, onErrorContainer = p.dangerText
) else lightColorScheme(
    primary = p.accent, onPrimary = p.onAccent,
    primaryContainer = p.accentSoft, onPrimaryContainer = p.accentDeep,
    secondary = p.accent, onSecondary = p.onAccent,
    tertiary = p.terracotta, onTertiary = Color.White, tertiaryContainer = p.apricot, onTertiaryContainer = p.ink,
    secondaryContainer = p.accentSoftStrong, onSecondaryContainer = p.accentDeep,
    background = p.paper, onBackground = p.ink,
    surface = p.surface, onSurface = p.ink,
    surfaceVariant = p.surfaceAlt, onSurfaceVariant = p.muted,
    surfaceContainerLowest = p.surface, surfaceContainerLow = p.surface, surfaceContainer = p.paper,
    surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surfaceAlt,
    outline = p.controlOutline, outlineVariant = p.outline,
    error = p.dangerText, onError = Color.White, errorContainer = p.dangerBg, onErrorContainer = p.dangerText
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

// Material 3 Expressive: títulos mais pesados e cantos maiores.
private val ExpressiveTypography = SchoolLibraryTypography.copy(
    headlineLarge = appleStyle(36, 42, FontWeight.ExtraBold, -0.4),
    headlineMedium = appleStyle(28, 34, FontWeight.ExtraBold, -0.2),
    headlineSmall = appleStyle(22, 28, FontWeight.Bold, 0.0),
    titleLarge = appleStyle(20, 26, FontWeight.Bold, 0.0),
    titleMedium = appleStyle(17, 23, FontWeight.Bold, 0.0),
    labelLarge = appleStyle(15, 20, FontWeight.Bold, 0.1)
)

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    val palette = EducColors.current
    val colorScheme = educColorScheme(palette)

    // Ícones da barra de status e de navegação: escuros no modo claro, claros no escuro.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !palette.isDark
                isAppearanceLightNavigationBars = !palette.isDark
            }
        }
    }

    // Uma chamada só para os dois estilos: com um if em volta, trocar de estilo recriaria o app inteiro
    // e a pessoa perderia a tela em que estava.
    val expressive = Appearance.style == AppStyle.EXPRESSIVE
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = if (expressive) MotionScheme.expressive() else MotionScheme.standard(),
        shapes = if (expressive) ExpressiveShapes else AppleShapes,
        typography = if (expressive) ExpressiveTypography else SchoolLibraryTypography
    ) {
        // Texto sem cor própria fora de Surface e cartões: sem isto o Compose usa preto, que some no modo escuro.
        CompositionLocalProvider(LocalContentColor provides palette.ink, LocalExpressive provides expressive, content = content)
    }
}
