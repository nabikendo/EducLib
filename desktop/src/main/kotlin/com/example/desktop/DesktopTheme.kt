package com.example.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*

internal fun schemeOf(p: EducPalette): ColorScheme = (if (p.isDark) darkColorScheme() else lightColorScheme()).copy(
    primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accentSoftStrong, onPrimaryContainer = p.accentDeep,
    secondary = p.accent, onSecondary = p.onAccent, secondaryContainer = p.accentSoft, onSecondaryContainer = p.accentDeep,
    tertiary = p.terracotta, onTertiary = p.paper, tertiaryContainer = p.apricot, onTertiaryContainer = p.ink,
    background = p.paper, onBackground = p.ink, surface = p.surface, onSurface = p.ink, surfaceVariant = p.surfaceAlt, onSurfaceVariant = p.muted,
    surfaceContainerLowest = p.surface, surfaceContainerLow = p.surface, surfaceContainer = p.surface, surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surfaceAlt,
    inverseSurface = p.ink, inverseOnSurface = p.paper, inversePrimary = p.accentSoftStrong,
    outline = p.controlOutline, outlineVariant = p.outline, error = p.dangerText, errorContainer = p.dangerBg, onErrorContainer = p.dangerText
)

@Composable
internal fun DesktopTheme(prefs: DesktopPreferences?, content: @Composable () -> Unit) {
    val dark = when (prefs?.mode ?: AppMode.SISTEMA) { AppMode.CLARO -> false; AppMode.ESCURO -> true; AppMode.SISTEMA -> isSystemInDarkTheme() }
    val expressive = prefs?.style == AppStyle.EXPRESSIVE
    val accent = prefs?.accent ?: EducAccent.VERDE
    val palette = remember(accent, dark, expressive) { EducColors.palette(accent, dark, expressive) }
    // As telas leem as cores de EducColors; escrever aqui, antes delas, evita um quadro com a paleta antiga.
    if (EducColors.current != palette) EducColors.current = palette
    val round = if (expressive) 1.5f else 1f
    // Letra maior: muda a escala de fonte da janela inteira. Diálogos e menus do Compose no computador
    // herdam a densidade de quem os abre, então a escolha chega a eles também (DesktopThemeTest).
    val base = LocalDensity.current
    val scale = prefs?.textSize?.scale ?: 1f
    val density = remember(base, scale) { if (scale == 1f) base else Density(base.density, base.fontScale * scale) }
    MaterialTheme(
        colorScheme = schemeOf(palette),
        shapes = Shapes(
            extraSmall = RoundedCornerShape((10 * round).dp), small = RoundedCornerShape((12 * round).dp), medium = RoundedCornerShape((16 * round).dp),
            large = RoundedCornerShape((20 * round).dp), extraLarge = RoundedCornerShape((26 * round).dp)
        )
    ) {
        CompositionLocalProvider(
            LocalReduceTransparency provides (prefs?.reduceTransparency == true || expressive),
            LocalDensity provides density,
            // Texto sem cor própria fora de cartões e diálogos: sem isto o Compose usa preto, que some no escuro.
            LocalContentColor provides palette.ink,
            content = content
        )
    }
}

@Composable
internal fun ThemeSettings(prefs: DesktopPreferences) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("Tema", fontWeight = FontWeight.Bold)
    SingleChoiceSegmentedButtonRow(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
        AppStyle.entries.forEachIndexed { i, s -> SegmentedButton(prefs.style == s, { prefs.style = s }, SegmentedButtonDefaults.itemShape(i, AppStyle.entries.size)) { Text(s.label, maxLines = 1) } }
    }
    SingleChoiceSegmentedButtonRow(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
        AppMode.entries.forEachIndexed { i, m -> SegmentedButton(prefs.mode == m, { prefs.mode = m }, SegmentedButtonDefaults.itemShape(i, AppMode.entries.size)) { Text(m.label, maxLines = 1) } }
    }
    Text("Tamanho da letra", color = LibraryMuted, style = MaterialTheme.typography.labelLarge)
    SingleChoiceSegmentedButtonRow(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
        TextSize.entries.forEachIndexed { i, t -> SegmentedButton(prefs.textSize == t, { prefs.textSize = t }, SegmentedButtonDefaults.itemShape(i, TextSize.entries.size)) { Text(t.label, maxLines = 1) } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        EducAccent.entries.forEach { a ->
            val p = EducColors.palette(a, EducColors.current.isDark, prefs.style == AppStyle.EXPRESSIVE)
            val active = prefs.accent == a
            Column(Modifier.width(84.dp).clip(RoundedCornerShape(14.dp)).selectable(active, role = Role.RadioButton) { prefs.accent = a }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(42.dp).border(3.dp, if (active) p.accent else Color.Transparent, CircleShape).padding(6.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) {
                    if (active) Icon(Icons.Filled.Check, contentDescription = null, tint = p.onAccent, modifier = Modifier.size(18.dp))
                }
                Text(a.label, style = MaterialTheme.typography.labelMedium, color = LibraryInk)
            }
        }
    }
    if (prefs.style == AppStyle.VIDRO) Row(Modifier.clickable { prefs.reduceTransparency = !prefs.reduceTransparency }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Reduzir transparência", color = LibraryInk, modifier = Modifier.weight(1f))
        Switch(prefs.reduceTransparency, null)
    }
}
