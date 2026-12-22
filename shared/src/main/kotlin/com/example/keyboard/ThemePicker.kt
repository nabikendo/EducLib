package com.example.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibrarySurface
import com.example.ui.theme.LibrarySurfaceAlt

@Composable
fun boardColor(theme: KeyboardTheme): Color = lookOf(theme).board

/** Escolha do teclado com três teclas de amostra em cada opção. */
@Composable
fun KeyboardThemePicker(selected: KeyboardTheme, modifier: Modifier = Modifier, onSelect: (KeyboardTheme) -> Unit) {
    Column(modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        KeyboardTheme.entries.forEach { theme ->
            val active = theme == selected
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(LibrarySurface)
                    .selectable(active, role = Role.RadioButton) { onSelect(theme) }
                    .border(3.dp, if (active) LibraryForest else Color.Transparent, RoundedCornerShape(18.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(118.dp, 54.dp).clip(RoundedCornerShape(12.dp)).background(if (theme == KeyboardTheme.SISTEMA) LibrarySurfaceAlt else boardColor(theme)), contentAlignment = Alignment.Center) {
                    if (theme == KeyboardTheme.SISTEMA) Icon(Icons.Outlined.Keyboard, contentDescription = null, tint = LibraryMuted, modifier = Modifier.size(28.dp))
                    else Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { "ABÇ".forEach { SampleKey(it.toString(), lookOf(theme)) } }
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(theme.label, style = MaterialTheme.typography.titleMedium, color = LibraryInk)
                    Text(theme.description, style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
                }
            }
        }
    }
}

@Composable
private fun SampleKey(letter: String, look: KeyLook) = Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
    androidx.compose.foundation.Canvas(Modifier.size(32.dp)) { drawKey(look, look.face, 0f) }
    Text(letter, style = TextStyle(color = look.letter, fontFamily = FontFamily.Serif, fontSize = 15.sp))
}
