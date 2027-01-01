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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.readableWith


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

/** Abaixo desta altura a barra embaixo tomaria o lugar da lista. É o caso do celular deitado. */
private const val LOW_SCREEN = 480

/**
 * No tablet, diz se o menu fica ao lado: por escolha ou porque a tela é baixa. A altura é a da janela, que o
 * teclado aberto não muda.
 */
@Composable
internal fun menuGoesAside(): Boolean = AppPrefs.sideMenu || androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < LOW_SCREEN

/** A janela aceita o menu nos dois lugares? Estreita, ele só cabe embaixo; baixa, só ao lado. */
@Composable
internal fun menuHasTwoPlaces(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > 600 && it.screenHeightDp >= LOW_SCREEN }

/** O espaço que uma lista deixa no fim, para o último item não parar atrás da barra de baixo. */
@Composable
internal fun barRoom(): androidx.compose.ui.unit.Dp =
    if (LocalSideMenu.current || isExpressive) 112.dp
    else maxOf(112.dp, 96.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())

/**
 * As margens da tela quando a barra fica embaixo. No tablet o teclado aberto encolhe o conteúdo, como já acontecia
 * com o menu ao lado; [bar] é o que a barra já ocupa fora dele.
 */
@Composable
internal fun Modifier.aboveTheBar(tablet: Boolean, bar: androidx.compose.ui.unit.Dp = 0.dp): Modifier =
    if (!tablet) windowInsetsPadding(WindowInsets.statusBars)
    else windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).consumeWindowInsets(PaddingValues(bottom = bar)).imePadding()

private val capsuleSpring = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.72f, stiffness = 420f)

/** A gota que marca o item atual e escorrega até o próximo. Um só objeto se movendo, não dois piscando. */
@Composable
private fun Capsule(modifier: Modifier, shape: androidx.compose.ui.graphics.Shape) {
    Box(modifier.clip(shape).background(capsuleTint(com.example.ui.theme.EducColors.current)))
}

private fun capsuleTint(colors: com.example.ui.theme.EducPalette) = if (colors.isDark) Color.White.copy(alpha = 0.13f) else colors.ink.copy(alpha = 0.08f)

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
            .testTag("menu_ao_lado")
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
            "Os dados ficam só neste aparelho.",
            style = MaterialTheme.typography.bodySmall,
            color = LibraryInk,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
    }
}

/** Vidro da barra de abas: denso o bastante para ler o nome da aba por cima da capa mais escura ou mais clara. */
internal val barVeil: Float @Composable get() = if (com.example.ui.theme.EducColors.current.isDark) 0.80f else 0.72f

/**
 * [color] mudada só o necessário para ter contraste [min] na aba escolhida, com uma capa branca ou uma preta passando por baixo do vidro.
 * O destaque foi feito para o fundo dele, e nem toda cor que a pessoa escolhe se lê sobre o vidro, ainda mais as do papel de parede.
 * O [min] fica um pouco acima do pedido, 4,5 na letra e 3 no ícone, porque a tela arredonda as cores.
 */
@Composable
private fun onLitTab(color: Color, min: Double): Color {
    val colors = com.example.ui.theme.EducColors.current
    val veil = barVeil
    return androidx.compose.runtime.remember(color, colors, veil) {
        color.readableWith(listOf(Color.White, Color.Black).map { cover -> capsuleTint(colors).compositeOver(colors.surface.copy(alpha = veil).compositeOver(cover)) }, min)
    }
}

/** Na altura do nome, a curva dos dois lados da aba já tomou isto da largura. */
internal val TAB_ROUNDING = 14.dp

/** Barra de abas de baixo: uma pílula de vidro sobre a lista, que rola por baixo dela. */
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
    Box(modifier.fillMaxWidth().height(66.dp).testTag("menu_embaixo")) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .dropletBar(droplet, selectedTab, enabled = rememberLiquidMotion(), onPick = onSelect)
            .glass(glass, RoundedCornerShape(33.dp), veil = barVeil)
            .padding(5.dp)
    ) {
        val step = maxWidth / navEntries.size
        // No tablet sobra lugar, e a letra pode ser um pouco maior. Com a letra do aparelho muito grande, os quatro
        // nomes encolhem juntos até caber: cortado, "Empréstimos" não se lê. A folga é a dos cantos redondos da aba.
        val roomy = maxWidth >= 420.dp
        val label = if (roomy) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall.copy(letterSpacing = (-0.3).sp)
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val widest = navEntries.maxOf { measurer.measure(navLabel(it), label.copy(fontWeight = FontWeight.SemiBold), softWrap = false, maxLines = 1).size.width }
        val fit = (with(androidx.compose.ui.platform.LocalDensity.current) { (step - TAB_ROUNDING).toPx() } / widest).coerceAtMost(1f)
        val x by androidx.compose.animation.core.animateDpAsState(step * selectedTab, capsuleSpring, label = "aba atual")
        val litName = onLitTab(LibraryForestDeep, 4.6)
        val litIcon = onLitTab(LibraryForest, 3.1)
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
                        tint = if (shown) litIcon else LibraryInk, modifier = Modifier.size(24.dp)
                    )
                    Text(
                        navLabel(entry),
                        style = label,
                        fontSize = label.fontSize * fit,
                        fontWeight = if (shown) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (shown) litName else LibraryInk,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
    DropletLens(droplet, glass.page(), light = !com.example.ui.theme.EducColors.current.isDark)
    }
}

/** Altura da barra curta do Material 3, sem a margem do sistema. */
internal val ExpressiveBarHeight = 64.dp

/** Barra curta do Material 3 Expressive. Com espaço, no tablet, as abas ficam juntas no meio, com o ícone ao lado do nome. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveTabBar(selectedTab: Int, onSelect: (Int) -> Unit, wide: Boolean = false) {
    androidx.compose.material3.ShortNavigationBar(
        modifier = Modifier.testTag("menu_embaixo"),
        containerColor = MaterialTheme.colorScheme.surface,
        arrangement = if (wide) androidx.compose.material3.ShortNavigationBarArrangement.Centered else androidx.compose.material3.ShortNavigationBarArrangement.EqualWeight
    ) {
        navEntries.forEach { entry ->
            val selected = selectedTab == entry.tab
            androidx.compose.material3.ShortNavigationBarItem(
                selected = selected,
                onClick = { onSelect(entry.tab) },
                iconPosition = if (wide) androidx.compose.material3.NavigationItemIconPosition.Start else androidx.compose.material3.NavigationItemIconPosition.Top,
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
            modifier = Modifier.testTag("menu_ao_lado"),
            state = state,
            colors = androidx.compose.material3.WideNavigationRailDefaults.colors(containerColor = Color.Transparent),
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
