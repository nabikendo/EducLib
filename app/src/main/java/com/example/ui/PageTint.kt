package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.example.ui.theme.EducPalette
import com.example.ui.theme.contrastRatio

/**
 * A cor que a tela atual espalha pelo fundo. Quem pinta é o app, na janela inteira: se a tela pintasse só a
 * parte dela, o menu ao lado ficaria com outro fundo e apareceria a emenda.
 */
class PageTint {
    internal var color by mutableStateOf(Color.Transparent)
        private set
    internal fun show(tint: Color) { color = tint }
    internal fun clear() { color = color.copy(alpha = 0f) }
}

val LocalPageTint = staticCompositionLocalOf { PageTint() }

/** true quando há menu ao lado (tablet). Aí não existe o botão + flutuante do celular, e a tela precisa trazer o dela. */
val LocalSideMenu = staticCompositionLocalOf { false }

/** O tom de uma capa sobre o fundo do tema: o mais forte em que o texto secundário ainda se lê bem. */
internal fun coverTint(cover: Color, palette: EducPalette): Color {
    val strongest = if (palette.isDark) 0.28f else 0.16f
    return generateSequence(strongest) { it - 0.02f }.takeWhile { it > 0f }.map { cover.copy(alpha = it) }
        .firstOrNull { contrastRatio(palette.muted, it.compositeOver(palette.paper)) >= 4.5 } ?: cover.copy(alpha = 0f)
}

/** Pinta o tom do alto da tela até sumir. */
@Composable
internal fun Modifier.pageTint(tint: PageTint): Modifier {
    val color by animateColorAsState(tint.color, tween(650), label = "tom do fundo")
    return drawBehind { if (color.alpha > 0f) drawRect(Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), endY = size.height * 0.85f)) }
}
