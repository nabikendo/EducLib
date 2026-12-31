package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibrarySageStrong
import kotlinx.coroutines.launch

/** Onde a lista da tela atual está. A barra de título fica fora do conteúdo, para o vidro ter o que mostrar por baixo. */
class ScrollTitle {
    internal var current by mutableStateOf<Entry?>(null)
    /** O que um painel ao lado da lista ocupa: o desfoque do topo e o título valem só para a lista. */
    internal var sidePanel by mutableStateOf(0.dp)
    internal class Entry(val title: String, val grid: LazyGridState)
}

val LocalScrollTitle = staticCompositionLocalOf { ScrollTitle() }

/** Avisa que esta tela tem o título [title] e a lista [grid]. */
@Composable
internal fun ReportScroll(title: String, grid: LazyGridState) {
    val holder = LocalScrollTitle.current
    val entry = remember(title, grid) { ScrollTitle.Entry(title, grid) }
    LaunchedEffect(entry) { snapshotFlow { grid.firstVisibleItemIndex > 0 }.collect { away -> if (away) holder.current = entry else if (holder.current === entry) holder.current = null } }
    DisposableEffect(entry) { onDispose { if (holder.current === entry) holder.current = null } }
}

/** Título que aparece quando o cabeçalho sai da tela. Tocar volta ao começo. */
@Composable
internal fun ScrollTitleBar(holder: ScrollTitle, glass: GlassState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val entry = holder.current
    var last by remember { mutableStateOf("") }
    LaunchedEffect(entry) { entry?.let { last = it.title } }
    AnimatedVisibility(entry != null, modifier, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
        val surface = if (isExpressive) Modifier.shadow(6.dp, CircleShape).clip(CircleShape).background(LibrarySageStrong) else Modifier.glass(glass, CircleShape, elevation = 8.dp).clip(CircleShape)
        Row(
            Modifier.testTag("titulo_ao_rolar").then(surface).clickable(onClickLabel = "Voltar ao começo") { holder.current?.grid?.let { g -> scope.launch { if (g.firstVisibleItemIndex > 12) g.scrollToItem(12); g.animateScrollToItem(0) } } }
                .heightIn(min = 44.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(entry?.title ?: last, style = MaterialTheme.typography.titleMedium, color = LibraryInk)
            Icon(Icons.Outlined.ArrowUpward, contentDescription = null, tint = LibraryMuted, modifier = Modifier.padding(start = 8.dp).size(16.dp))
        }
    }
}
