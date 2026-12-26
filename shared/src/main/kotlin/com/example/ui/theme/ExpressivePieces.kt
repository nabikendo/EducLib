package com.example.ui.theme

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/*
 * Peças do Material 3 Expressive usadas nas telas que o celular e o computador dividem. A biblioteca do
 * computador ainda não as traz, por isso são desenhadas aqui, com as medidas do Material 3. No estilo Liquid
 * Glass cada uma vira o controle simples de antes. O movimento para sozinho quando o Android está com
 * "Remover animações" ligado.
 */

/** Verdadeiro quando o estilo escolhido é o Material 3 Expressive. Cada tema informa o seu. */
val LocalExpressive = staticCompositionLocalOf { false }

private fun <T> settle() = spring<T>(dampingRatio = 0.8f, stiffness = 500f)

/** Uma escolha entre poucas opções. No Expressive, botões ligados: o escolhido fica redondo e com a cor cheia. */
@Composable
fun ChoiceGroup(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    if (!LocalExpressive.current) {
        SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                SegmentedButton(selected == i, { onSelect(i) }, SegmentedButtonDefaults.itemShape(i, options.size), Modifier.heightIn(min = 48.dp)) { Text(label, maxLines = 1) }
            }
        }
        return
    }
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEachIndexed { i, label ->
            val on = selected == i
            val touch = remember { MutableInteractionSource() }
            val pressed by touch.collectIsPressedAsState()
            val inner by animateDpAsState(if (on) 24.dp else if (pressed) 4.dp else 8.dp, settle(), label = "canto da opção")
            val start = if (i == 0) 24.dp else inner
            val end = if (i == options.lastIndex) 24.dp else inner
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end))
                    .background(if (on) LibraryForest else LibrarySurfaceAlt)
                    .selectable(on, touch, LocalIndication.current, role = Role.RadioButton) { onSelect(i) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    color = if (on) LibraryOnAccent else LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Botão dividido: o toque faz o mais comum, e a seta mostra as outras formas de fazer a mesma coisa.
 * [filled] é a ação principal da tela; sem ele, o botão fica no tom suave. [modifier] vale para o botão, não para a seta.
 */
@Composable
fun SplitButton(
    label: String, onClick: () -> Unit, moreLabel: String, more: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier, enabled: Boolean = true, filled: Boolean = true
) {
    var open by remember { mutableStateOf(false) }
    val inner by animateDpAsState(if (open) 24.dp else 4.dp, settle(), label = "canto da seta")
    val turn by animateFloatAsState(if (open) 180f else 0f, settle(), label = "seta")
    val colors = if (filled) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick, modifier.heightIn(min = 48.dp), enabled = enabled, colors = colors,
            shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp, topEnd = 4.dp, bottomEnd = 4.dp)
        ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Box {
            Button(
                { open = true }, Modifier.width(48.dp).heightIn(min = 48.dp).semantics { contentDescription = moreLabel }, colors = colors, contentPadding = PaddingValues(0.dp),
                shape = RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = 24.dp, bottomEnd = 24.dp)
            ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.rotate(turn)) }
            // cor própria: a do tema é igual à do fundo da página, e a lista se misturava com o texto de trás
            DropdownMenu(open, { open = false }, shape = RoundedCornerShape(16.dp), containerColor = LibrarySurfaceAlt) {
                more.forEach { (text, action) -> DropdownMenuItem({ Text(text) }, { open = false; action() }) }
            }
        }
    }
}

/** Andamento conhecido. No Expressive, a parte feita é uma onda parada; ela se alisa no começo e no fim. */
@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
    val value = progress.coerceIn(0f, 1f)
    if (!LocalExpressive.current) {
        LinearProgressIndicator(progress = { value }, color = LibraryForest, trackColor = LibrarySurfaceAlt, modifier = modifier.fillMaxWidth().height(8.dp))
        return
    }
    val done by animateFloatAsState(value, settle(), label = "andamento")
    val swell by animateFloatAsState(if (value <= 0.1f || value >= 0.95f) 0f else 1f, settle(), label = "altura da onda")
    val active = LibraryForest
    val rest = LibrarySurfaceAlt
    Canvas(modifier.fillMaxWidth().height(12.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f) }) {
        val stroke = 4.dp.toPx()
        val half = stroke / 2
        val y = size.height / 2
        val from = half
        val to = size.width - half
        val tip = from + (to - from) * done.coerceIn(0f, 1f)
        val gap = stroke + 4.dp.toPx()
        if (tip + gap < to) {
            drawLine(rest, Offset(tip + gap, y), Offset(to, y), stroke, StrokeCap.Round)
            drawCircle(active, half, Offset(to, y))
        }
        if (done <= 0f) return@Canvas
        val height = 3.dp.toPx() * swell
        val length = 40.dp.toPx()
        val wave = Path().apply {
            moveTo(from, y)
            var x = from
            while (x < tip) { x = minOf(x + 2f, tip); lineTo(x, y + height * sin(2 * PI * (x - from) / length).toFloat()) }
        }
        drawPath(wave, active, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Barra flutuante: as ações da tela numa pílula sobre o conteúdo. */
@Composable
fun FloatingBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Surface(
    modifier, shape = CircleShape, color = LibrarySurfaceAlt, contentColor = LibraryInk, shadowElevation = 4.dp
) {
    Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

/** Opção dentro de uma [FloatingBar]: a escolhida ganha a cor cheia. */
@Composable
fun FloatingBarChoice(label: String, selected: Boolean, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (selected) LibraryForest else LibrarySurfaceAlt)
        .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 18.dp),
    contentAlignment = Alignment.Center
) { Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = if (selected) LibraryOnAccent else LibraryInk, maxLines = 1) }
