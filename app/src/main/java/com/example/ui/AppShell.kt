package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryPaper


/** As quatro áreas do app. Os mesmos nomes no tablet e no celular. O ícone cheio marca a atual. */
internal data class NavEntry(val label: String, val icon: ImageVector, val selectedIcon: ImageVector, val tab: Int)

internal val navEntries = listOf(
    NavEntry("Acervo", Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Filled.MenuBook, 0),
    NavEntry("Empréstimos", Icons.Outlined.SwapHoriz, Icons.Outlined.SwapHoriz, 1),
    NavEntry("Leitores", Icons.Outlined.People, Icons.Filled.People, 2),
    NavEntry("Ajustes", Icons.Outlined.Settings, Icons.Filled.Settings, 3)
)

/** Nome da aba no idioma escolhido (a tradução cobre menus e telas novas). */
@Composable
internal fun navLabel(entry: NavEntry): String {
    val context = androidx.compose.ui.platform.LocalContext.current
    return when (entry.tab) {
        0 -> tr(context, "Acervo", "Catalog")
        1 -> tr(context, "Empréstimos", "Loans")
        2 -> tr(context, "Leitores", "Readers")
        else -> tr(context, "Ajustes", "Settings")
    }
}

private val capsuleSpring = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.72f, stiffness = 420f)

/** A gota que marca o item atual e escorrega até o próximo. Um só objeto se movendo, não dois piscando. */
@Composable
private fun Capsule(modifier: Modifier, shape: androidx.compose.ui.graphics.Shape) {
    val dark = com.example.ui.theme.EducColors.current.isDark
    Box(modifier.clip(shape).background(if (dark) Color.White.copy(alpha = 0.13f) else LibraryInk.copy(alpha = 0.08f)))
}

/**
 * Barra lateral do tablet: um painel de vidro que flutua sobre o conteúdo. Texto e ícones em tinta,
 * como o HIG pede sobre vidro; só o item atual leva a cor de destaque.
 */
@Composable
internal fun GlassSidebar(
    glass: GlassState,
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    width: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(width)
            .fillMaxHeight()
            .glass(glass, RoundedCornerShape(30.dp))
            .padding(horizontal = 12.dp, vertical = 20.dp)
    ) {
        Text(
            "EducLib",
            style = MaterialTheme.typography.headlineSmall,
            color = LibraryInk,
            modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 20.dp)
        )
        val step = 52.dp
        val y by androidx.compose.animation.core.animateDpAsState(step * selectedTab, capsuleSpring, label = "item atual")
        Box(Modifier.selectableGroup()) {
            Capsule(Modifier.offset { IntOffset(0, y.roundToPx()) }.fillMaxWidth().height(48.dp), RoundedCornerShape(18.dp))
            Column {
                navEntries.forEach { entry ->
                    val selected = selectedTab == entry.tab
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                            .height(48.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .selectable(selected = selected, role = Role.Tab) { onSelect(entry.tab) }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (selected) entry.selectedIcon else entry.icon, contentDescription = null,
                            tint = if (selected) LibraryForest else LibraryInk, modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            navLabel(entry),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) LibraryForestDeep else LibraryInk
                        )
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "Os dados ficam só neste tablet.",
            style = MaterialTheme.typography.bodySmall,
            color = LibraryInk,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
    }
}

/** Barra de abas do celular: uma pílula de vidro sobre a lista, que rola por baixo dela. */
@Composable
internal fun GlassTabBar(
    glass: GlassState,
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val droplet = rememberDroplet()
    // Com o dedo segurando a barra, a cor passa para a aba debaixo da gota.
    val lit = if (droplet.over >= 0) droplet.over else selectedTab
    Box(modifier.fillMaxWidth().height(66.dp)) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .dropletBar(droplet, selectedTab, enabled = rememberLiquidMotion(), onPick = onSelect)
            .glass(glass, RoundedCornerShape(33.dp))
            .padding(5.dp)
    ) {
        val step = maxWidth / navEntries.size
        val x by androidx.compose.animation.core.animateDpAsState(step * selectedTab, capsuleSpring, label = "aba atual")
        Capsule(Modifier.graphicsLayer { alpha = 1f - droplet.lift }.offset { IntOffset(x.roundToPx(), 0) }.width(step).fillMaxHeight(), RoundedCornerShape(28.dp))
        Row(Modifier.fillMaxSize().selectableGroup()) {
            navEntries.forEach { entry ->
                val selected = selectedTab == entry.tab
                val shown = lit == entry.tab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .dropletSlot(droplet, entry.tab)
                        .clip(RoundedCornerShape(28.dp))
                        .selectable(selected = selected, role = Role.Tab) { onSelect(entry.tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        if (shown) entry.selectedIcon else entry.icon, contentDescription = null,
                        tint = if (shown) LibraryForest else LibraryInk, modifier = Modifier.size(24.dp)
                    )
                    Text(
                        navLabel(entry),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (shown) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (shown) LibraryForestDeep else LibraryInk,
                        maxLines = 1,
                        softWrap = false,
                        letterSpacing = (-0.3).sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
    DropletLens(droplet, glass.page(), light = !com.example.ui.theme.EducColors.current.isDark)
    }
}

/** Barra curta do Material 3 Expressive (celular). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveTabBar(selectedTab: Int, onSelect: (Int) -> Unit) {
    androidx.compose.material3.ShortNavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        navEntries.forEach { entry ->
            val selected = selectedTab == entry.tab
            androidx.compose.material3.ShortNavigationBarItem(
                selected = selected,
                onClick = { onSelect(entry.tab) },
                icon = { Icon(if (selected) entry.selectedIcon else entry.icon, contentDescription = null) },
                label = { Text(navLabel(entry), maxLines = 1, softWrap = false) }
            )
        }
    }
}

/** Trilho largo do Material 3 Expressive (tablet): com espaço, mostra ícone e nome lado a lado. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveRail(expanded: Boolean, selectedTab: Int, onSelect: (Int) -> Unit, onAddBook: () -> Unit) {
    androidx.compose.runtime.key(expanded) {
        val state = androidx.compose.material3.rememberWideNavigationRailState(
            if (expanded) androidx.compose.material3.WideNavigationRailValue.Expanded else androidx.compose.material3.WideNavigationRailValue.Collapsed
        )
        androidx.compose.material3.WideNavigationRail(
            state = state,
            colors = androidx.compose.material3.WideNavigationRailDefaults.colors(containerColor = LibraryPaper),
            header = {
                Column(Modifier.padding(start = if (expanded) 20.dp else 0.dp)) {
                    if (expanded) Text("EducLib", style = MaterialTheme.typography.headlineMedium, color = LibraryInk, modifier = Modifier.padding(start = 4.dp, bottom = 20.dp))
                    androidx.compose.material3.ExtendedFloatingActionButton(
                        text = { Text("Novo livro") },
                        icon = { Icon(Icons.Outlined.Add, contentDescription = if (expanded) null else "Novo livro") },
                        onClick = onAddBook,
                        expanded = expanded,
                        elevation = androidx.compose.material3.FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                        modifier = Modifier.padding(bottom = 12.dp).then(if (expanded) Modifier else Modifier.padding(start = 20.dp))
                    )
                }
            }
        ) {
            navEntries.forEach { entry ->
                val selected = selectedTab == entry.tab
                androidx.compose.material3.WideNavigationRailItem(
                    railExpanded = expanded,
                    selected = selected,
                    onClick = { onSelect(entry.tab) },
                    icon = { Icon(if (selected) entry.selectedIcon else entry.icon, contentDescription = null) },
                    label = { Text(navLabel(entry), maxLines = 1, softWrap = false) }
                )
            }
        }
    }
}
