package com.example.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryOnAccent
import com.example.ui.theme.LibraryOutline
import com.example.ui.theme.LibrarySurface

/** O lugar escolhido no cadastro do livro. Sem estante, o livro fica sem lugar marcado. */
data class BookPlace(val shelf: ShelfEntity? = null, val cell: ShelfCell? = null) {
    /** Escolheu a estante e ainda não tocou na prateleira. */
    val unfinished get() = shelf != null && cell == null
}

/** "Romance, prateleira 3". */
fun describePlace(place: BookPlace): String? = place.shelf?.let { s -> place.cell?.let { "${s.name}, ${describeShelfCell(it, s.columnCount).lowercase()}" } }

/**
 * Escolhe em que estante e prateleira o livro fica. Só aparece quando há estante cadastrada, e nunca é obrigatório.
 * [hint] é o lugar pela categoria do livro: se já é o escolhido, diz de onde veio; se não, vira um toque para usar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShelfPlacePicker(
    shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>, place: BookPlace, onPick: (BookPlace) -> Unit, modifier: Modifier = Modifier, hint: PlaceHint? = null
) {
    if (shelves.isEmpty()) return
    val shelf = place.shelf
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Lugar na estante (opcional)", style = MaterialTheme.typography.labelLarge, color = LibraryMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("Sem lugar", shelf == null, Modifier.testTag("place_none")) { onPick(BookPlace()) }
            shelves.forEach { s -> Choice(s.name, shelf?.id == s.id, Modifier.testTag("place_shelf_${s.id}")) { if (shelf?.id != s.id) onPick(BookPlace(s)) } }
        }
        when (hint) {
            is PlaceHint.At -> if (hint.place.shelf?.id == shelf?.id && hint.place.cell == place.cell) Text("Sugerido pela categoria do livro.", Modifier.testTag("place_hinted"), style = MaterialTheme.typography.bodyMedium, color = LibraryMuted)
                else TextButton(onClick = { onPick(hint.place) }, Modifier.heightIn(min = 48.dp).testTag("place_hint")) { Text("Usar a sugestão: ${describePlace(hint.place)}", color = LibraryForest) }
            is PlaceHint.Full -> if (shelf == null) Text("A estante de ${hint.genre} está cheia. Em Estantes, o EducLib monta mais uma.", style = MaterialTheme.typography.bodyMedium, color = LibraryMuted)
            null -> Unit
        }
        if (shelf != null) {
            val contents = remember(shelf, positions, books) { shelfContents(shelf, positions, books) }
            Text(place.cell?.let { "Fica em ${shelf.name}, ${describeShelfCell(it, shelf.columnCount).lowercase()}." } ?: "Agora toque na prateleira.", style = MaterialTheme.typography.bodyMedium, color = LibraryInk)
            // A estante como ela é: a prateleira 1 embaixo.
            val columns = shelf.columnCount.coerceAtLeast(1); val wide = columns > 4
            Column(if (wide) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (level in shelf.levelCount.coerceAtLeast(1) downTo 1) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Prat. $level", Modifier.width(58.dp), style = MaterialTheme.typography.labelLarge, color = LibraryInk, maxLines = 1)
                    for (column in 1..columns) {
                        val cell = ShelfCell(level, column); val on = place.cell == cell; val count = contents.byCell[cell].orEmpty().size
                        Box(
                            (if (wide) Modifier.width(76.dp) else Modifier.weight(1f)).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (on) LibraryForest else LibrarySurface).border(1.dp, if (on) LibraryForest else LibraryOutline, RoundedCornerShape(12.dp))
                                .selectable(on, role = Role.RadioButton) { onPick(BookPlace(shelf, cell)) }.testTag("place_${level}_$column")
                                .semantics { contentDescription = "${describeShelfCell(cell, columns)}, ${if (count == 0) "vazia" else if (count == 1) "1 livro" else "$count livros"}" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (on) "Aqui" else if (count == 0) "Vazia" else if (count == 1) "1 livro" else "$count livros", style = MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.Bold else null, color = if (on) LibraryOnAccent else LibraryMuted, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Choice(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(if (on) LibraryForest else LibrarySurface).border(1.dp, if (on) LibraryForest else LibraryOutline, RoundedCornerShape(24.dp))
        .selectable(on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center
) { Text(text, style = MaterialTheme.typography.labelLarge, color = if (on) LibraryOnAccent else LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis) }
