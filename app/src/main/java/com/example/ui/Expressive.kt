package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AssignmentReturn
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibrarySage

/*
 * O que é próprio do Material 3 Expressive, seguindo as táticas de "Start building with Material 3
 * Expressive": formas variadas, ação principal em contraste, agrupamento, movimento com mola e no máximo
 * um ou dois momentos de destaque. Os do EducLib são o número do acervo e a carteirinha que se forma.
 */

/** Forma dos retratos: um biscoito de nove pontas, que quebra a fileira de retângulos. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun avatarShape(): Shape = if (isExpressive) MaterialShapes.Cookie9Sided.toShape() else CircleShape

/** O tamanho do acervo dentro de uma flor: o momento de destaque da tela inicial. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CollectionBadge(count: Int, modifier: Modifier = Modifier) = Box(
    modifier.size(86.dp).clip(MaterialShapes.Flower.toShape()).background(MaterialTheme.colorScheme.tertiaryContainer).semantics { contentDescription = if (count == 1) "1 livro no acervo" else "$count livros no acervo" },
    contentAlignment = Alignment.Center
) {
    Text(
        if (count > 9999) "${count / 1000}mil" else "$count", maxLines = 1,
        style = if (count > 999) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onTertiaryContainer
    )
}

/** Duas ações ligadas: os cantos de dentro são retos, e o botão apertado muda de forma. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DeskButtons(canReturn: Boolean, onLend: () -> Unit, onReturn: () -> Unit) {
    val expressive = isExpressive
    val first = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 8.dp, bottomEnd = 8.dp)
    val last = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 28.dp, bottomEnd = 28.dp)
    val pressed = RoundedCornerShape(10.dp)
    fun RowScope.size() = Modifier.weight(1f).widthIn(max = 260.dp).heightIn(min = if (expressive) 60.dp else 50.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (expressive) 3.dp else 10.dp)) {
        if (expressive) {
            Button(onClick = onLend, shapes = ButtonDefaults.shapes(first, pressed), modifier = size().testTag("abrir_emprestar")) { Text("Emprestar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            FilledTonalButton(onClick = onReturn, enabled = canReturn, shapes = ButtonDefaults.shapes(last, pressed), modifier = size().testTag("abrir_devolver")) { Text("Devolver", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        } else {
            Button(onClick = onLend, shape = EducShapes.control, modifier = size().testTag("abrir_emprestar")) { Text("Emprestar") }
            FilledTonalButton(onClick = onReturn, enabled = canReturn, shape = EducShapes.control, colors = ButtonDefaults.filledTonalButtonColors(containerColor = LibrarySage, contentColor = LibraryForestDeep), modifier = size().testTag("abrir_devolver")) { Text("Devolver") }
        }
    }
}

/** Botão flutuante que se abre nas três tarefas do balcão. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DeskFabMenu(onAddBook: () -> Unit, onLend: () -> Unit, onReturn: () -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(open) { open = false }
    FloatingActionButtonMenu(
        expanded = open, modifier = modifier,
        button = {
            ToggleFloatingActionButton(open, { open = !open }, Modifier.testTag("fab_menu").semantics { contentDescription = if (open) "Fechar ações" else "Abrir ações" }) {
                Icon(if (checkedProgress > 0.5f) Icons.Filled.Close else Icons.Outlined.Add, contentDescription = null, tint = if (checkedProgress > 0.5f) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    ) {
        FloatingActionButtonMenuItem({ open = false; onReturn() }, { Text("Devolver") }, { Icon(Icons.Outlined.AssignmentReturn, null) })
        FloatingActionButtonMenuItem({ open = false; onLend() }, { Text("Emprestar") }, { Icon(Icons.Outlined.SwapHoriz, null) })
        FloatingActionButtonMenuItem({ open = false; onAddBook() }, { Text("Novo livro") }, { Icon(Icons.AutoMirrored.Outlined.MenuBook, null) })
    }
}
