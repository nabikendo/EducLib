package com.example.room

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.map.shelfPlaceText
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted

/** Com menos livros que isso, a lista logo abaixo já mostra tudo. */
const val CATALOG_SPINES_MIN = 4

/** A fila de lombadas no alto do Acervo, na mesma ordem e com os mesmos filtros da lista. Mudou o filtro ([order]), ela recomeça. */
@Composable
fun CatalogSpines(
    books: List<BookEntity>, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, art: CoverArt, order: Any,
    expanded: Boolean, onExpand: (Boolean) -> Unit, animate: Boolean, onOpen: (BookEntity) -> Unit, modifier: Modifier = Modifier,
    ink: Color = LibraryInk, muted: Color = LibraryMuted, titleStyle: TextStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    height: Dp = SPINE_ROW_HEIGHT, arriving: Boolean = false, onArrived: () -> Unit = {}
) = Column(modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Fila de livros", Modifier.weight(1f).semantics { heading() }, style = titleStyle, color = ink)
        IconButton(onClick = { onExpand(!expanded) }, Modifier.size(48.dp).testTag("catalog_spines_toggle")) {
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (expanded) "Recolher a fila de livros" else "Mostrar a fila de livros", tint = muted)
        }
    }
    if (expanded) key(order) {
        val items = remember(books, shelves, positions) {
            books.map { book -> SpineItem(book) { shelfPlaceText(book, shelves, positions) ?: book.location.trim() } }
        }
        SpineRow(items, art, startAt = null, animate = animate, onOpen = onOpen, alone = true, ink = ink, muted = muted, height = height, arriving = arriving, onArrived = onArrived)
    }
}
