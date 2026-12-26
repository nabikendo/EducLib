package com.example.ui.theme

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A chave de ligar do EducLib, no celular e no computador. Ligada, mostra um ✓ no botão: o estado não depende só da cor.
 * [onCheckedChange] fica nulo quando a linha inteira responde ao toque.
 */
@Composable
fun EducSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Switch(
        checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled,
        thumbContent = if (checked) { { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) } } else null,
        // o ✓ fica na cor do trilho, que já contrasta com o botão
        colors = SwitchDefaults.colors(checkedTrackColor = LibraryForest, checkedThumbColor = LibraryOnAccent, checkedIconColor = LibraryForest)
    )
}
