package com.example.ui

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EducColors
import com.example.ui.theme.LibraryOnAccent
import com.example.ui.theme.ThemePurplePrimary

/** Do lugar do botão + até o meio da barra de abas, de onde ele sai. */
private val DropTravel = 82.dp

/**
 * Botão de adicionar livro. Vidro com a cor do destaque: a única peça tingida, porque é a ação principal.
 * Ao entrar no Acervo ele se separa da barra de abas como uma gota; ao sair, volta para dentro dela.
 */
@Composable
internal fun BoxScope.AddBookDrop(glass: GlassState, visible: Boolean, onClick: () -> Unit) {
    val moves = rememberLiquidMotion()
    val rise = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) {
        val goal = if (visible) 1f else 0f
        if (moves) rise.animateTo(goal, spring(dampingRatio = 0.75f, stiffness = 260f)) else rise.snapTo(goal)
    }
    val present by remember { derivedStateOf { rise.value > 0.01f } }
    if (!visible && !present) return
    if (moves && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val colors = EducColors.current
        val bar = colors.surface.copy(alpha = if (colors.isDark) 0.62f else 0.64f)
        val accent = ThemePurplePrimary.copy(alpha = 0.86f)
        // Só o pescoço entre as duas peças: a barra e o botão são desenhados por cima.
        Box(
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).fillMaxWidth().height(170.dp)
                .liquidBodies(glass.page(), light = !colors.isDark, reach = { (110.dp * (1f - rise.value)).coerceIn(0.dp, 44.dp) }) {
                    val p = rise.value
                    if (p <= 0.01f || p >= 0.985f) emptyList() else {
                        val radius = 29.dp.toPx()
                        val center = Offset(size.width - 49.dp.toPx(), size.height - 125.dp.toPx() + DropTravel.toPx() * (1f - p))
                        listOf(
                            GlassBody(Rect(Offset(10.dp.toPx(), size.height - 76.dp.toPx()), Size(size.width - 20.dp.toPx(), 66.dp.toPx())), 33.dp.toPx(), bar),
                            GlassBody(Rect(center, radius), radius, accent),
                        )
                    }
                }
        )
    }
    Box(
        Modifier
            .align(Alignment.BottomEnd)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(end = 20.dp, bottom = 96.dp)
            .offset { IntOffset(0, (DropTravel.toPx() * (1f - rise.value)).toInt()) }
            .size(58.dp)
            .glass(glass, CircleShape, tint = ThemePurplePrimary)
            .clip(CircleShape)
            .clickable(enabled = visible, onClickLabel = "Adicionar livro", role = Role.Button, onClick = onClick)
            .testTag("fab_add_book"),
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Outlined.Add, contentDescription = "Adicionar livro", tint = LibraryOnAccent) }
}

/** Com a lista rolada, o que passa por baixo do topo perde o foco aos poucos. Só com o vidro ligado, no Android 13 ou mais novo. */
@Composable
internal fun TopEdge(glass: GlassState, title: ScrollTitle, modifier: Modifier = Modifier, tint: Color = Color.Transparent) {
    if (!rememberLiquid()) return
    val strength by animateFloatAsState(if (title.current != null) 1f else 0f, spring(stiffness = 400f), label = "topo")
    val inset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    Box(modifier.fillMaxWidth().height(inset + 68.dp).progressiveBlur(glass.page(tint), enabled = true) { strength })
}
