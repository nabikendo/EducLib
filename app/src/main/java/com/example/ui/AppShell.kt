package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibrarySage

/** As quatro áreas do app. Os mesmos nomes no tablet e no celular. */
internal data class NavEntry(val label: String, val icon: ImageVector, val tab: Int)

internal val navEntries = listOf(
    NavEntry("Acervo", Icons.AutoMirrored.Outlined.MenuBook, 0),
    NavEntry("Empréstimos", Icons.Outlined.SwapHoriz, 1),
    NavEntry("Leitores", Icons.Outlined.People, 2),
    NavEntry("Ajustes", Icons.Outlined.Settings, 3)
)

/**
 * Barra lateral do tablet: um painel de vidro que flutua sobre o conteúdo, sem fundo escuro
 * sólido. Só o item atual leva cor; o resto fica em tinta.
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
        Row(
            modifier = Modifier.padding(start = 10.dp, top = 4.dp, bottom = 28.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(LibraryForest),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.LocalLibrary, contentDescription = null, tint = com.example.ui.theme.LibraryOnAccent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text("EducLib", style = MaterialTheme.typography.titleLarge, color = LibraryInk)
        }
        navEntries.forEach { entry ->
            val selected = selectedTab == entry.tab
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) com.example.ui.theme.LibrarySurface.copy(alpha = 0.85f) else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onSelect(entry.tab) }
                    .semantics { role = Role.Tab; this.selected = selected }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    entry.icon,
                    contentDescription = null,
                    tint = if (selected) LibraryForest else LibraryMuted,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    entry.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) LibraryForestDeep else LibraryInk
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "Dados salvos neste tablet, sem internet.",
            style = MaterialTheme.typography.bodySmall,
            color = LibraryMuted,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
    }
}

/**
 * Barra de abas do celular: uma pílula de vidro flutuando sobre a lista, que rola por baixo
 * dela. O item atual ganha cor e um fundo; os outros ficam em cinza.
 */
@Composable
internal fun GlassTabBar(
    glass: GlassState,
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .glass(glass, RoundedCornerShape(34.dp))
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        navEntries.forEach { entry ->
            val selected = selectedTab == entry.tab
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(28.dp))
                    .background(if (selected) com.example.ui.theme.LibrarySurface.copy(alpha = 0.85f) else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onSelect(entry.tab) }
                    .semantics { role = Role.Tab; this.selected = selected },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    entry.icon,
                    contentDescription = null,
                    tint = if (selected) LibraryForest else LibraryMuted,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    entry.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) LibraryForestDeep else LibraryMuted,
                    maxLines = 1,
                    softWrap = false,
                    letterSpacing = (-0.3).sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/** Barra inferior do Material 3 Expressive (celular). */
@Composable
internal fun ExpressiveTabBar(selectedTab: Int, onSelect: (Int) -> Unit) {
    androidx.compose.material3.NavigationBar(
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer
    ) {
        navEntries.forEach { entry ->
            NavigationBarItem(
                selected = selectedTab == entry.tab,
                onClick = { onSelect(entry.tab) },
                icon = { Icon(entry.icon, contentDescription = null) },
                label = { Text(entry.label, maxLines = 1, softWrap = false) },
                colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                    selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                    indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer
                )
            )
        }
    }
}

/** Trilho lateral do Material 3 Expressive (tablet), com o botão de adicionar livro no alto. */
@Composable
internal fun ExpressiveRail(selectedTab: Int, onSelect: (Int) -> Unit, onAddBook: () -> Unit) {
    androidx.compose.material3.NavigationRail(
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer,
        header = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier.padding(top = 8.dp, bottom = 12.dp).size(40.dp)
                        .clip(RoundedCornerShape(12.dp)).background(LibraryForest),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.LocalLibrary, contentDescription = "EducLib", tint = com.example.ui.theme.LibraryOnAccent, modifier = Modifier.size(22.dp))
                }
                androidx.compose.material3.FloatingActionButton(
                    onClick = onAddBook,
                    containerColor = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer,
                    contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(bottom = 16.dp)
                ) { Icon(Icons.Outlined.Add, contentDescription = "Adicionar livro") }
            }
        },
        modifier = Modifier.width(112.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        navEntries.forEach { entry ->
            androidx.compose.material3.NavigationRailItem(
                selected = selectedTab == entry.tab,
                onClick = { onSelect(entry.tab) },
                icon = { Icon(entry.icon, contentDescription = null) },
                label = { Text(entry.label, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
                colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                    selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                    indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer
                ),
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
    }
}
