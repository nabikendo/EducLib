package com.example.popup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BookEntity
import com.example.room.CoverArt
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.map.ShelfCell
import com.example.map.cellOf
import com.example.map.describeShelfCell
import com.example.map.shelfContents
import com.example.ui.isFuzzyMatch
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Onde um livro está guardado: a estante e, quando a posição tem prateleira, a célula. */
data class PlacedBook(val book: BookEntity, val shelf: ShelfEntity, val cell: ShelfCell?)

fun placeOf(book: BookEntity, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>): PlacedBook? {
    val position = positions.firstOrNull { it.id == book.posicaoEstanteId } ?: return null
    val shelf = shelves.firstOrNull { it.id == position.shelfId } ?: return null
    return PlacedBook(book, shelf, cellOf(position))
}

/**
 * As estantes como um livro pop-up: cada página abre um canto da biblioteca com a estante de verdade,
 * suas prateleiras e seus livros. Vira arrastando, pelas setas da tela ou do teclado.
 */
@Composable
fun ShelfBook(
    shelves: List<ShelfEntity>,
    positions: List<ShelfPositionEntity>,
    books: List<BookEntity>,
    shelfId: Int,
    onShelfChange: (Int) -> Unit,
    onCellClick: (ShelfEntity, ShelfCell) -> Unit,
    modifier: Modifier = Modifier,
    foundId: Int? = null,
    /** As capas dos livros. Sem elas, os livros viram lombadas coloridas. */
    art: CoverArt? = null
) {
    if (shelves.isEmpty()) return
    val pages = remember(shelves, positions, books) { shelves.map { ShelfPage(it, shelfContents(it, positions, books)) } }
    val target = shelves.indexOfFirst { it.id == shelfId }.coerceAtLeast(0)
    val turn = remember { Animatable(target.toFloat()) }
    val scope = rememberCoroutineScope()
    val currentPages by rememberUpdatedState(pages)
    val change by rememberUpdatedState(onShelfChange)
    val click by rememberUpdatedState(onCellClick)
    val settle = spring<Float>(dampingRatio = 0.82f, stiffness = 55f)
    LaunchedEffect(target, pages.size) { turn.animateTo(target.toFloat(), settle) }

    fun go(index: Int) { currentPages.getOrNull(index)?.let { change(it.shelf.id) } }

    val glow = if (foundId != null) {
        val pulse = rememberInfiniteTransition(label = "livro achado")
        pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "brilho").value
    } else 0f

    val page = pages[target]
    val place = foundId?.let { id -> books.firstOrNull { it.id == id } }?.let { placeOf(it, shelves, positions) }
    val count = page.contents.bookCount
    val caption = if (place != null && place.shelf.id == page.shelf.id) place.cell?.let { describeShelfCell(it, page.shelf.columnCount) } ?: "Fora da grade desta estante"
        else "${if (page.levels == 1) "1 prateleira" else "${page.levels} prateleiras"} · ${if (count == 1) "1 livro" else "$count livros"}"

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(
                Modifier
                    .heightIn(max = 460.dp)
                    .aspectRatio(1.06f)
                    .onKeyEvent {
                        if (it.type != KeyEventType.KeyDown) false else when (it.key) {
                            Key.DirectionLeft -> { go(target - 1); target > 0 }
                            Key.DirectionRight -> { go(target + 1); target < pages.lastIndex }
                            else -> false
                        }
                    }
                    .focusable()
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val nearest = turn.value.roundToInt().coerceIn(0, currentPages.lastIndex)
                                scope.launch { turn.animateTo(nearest.toFloat(), settle) }
                                change(currentPages[nearest].shelf.id)
                            },
                            onDragCancel = { scope.launch { turn.animateTo(turn.value.roundToInt().toFloat(), settle) } }
                        ) { event, dx ->
                            event.consume()
                            // Passar da primeira ou da última resiste, como um livro que não tem mais página.
                            val next = turn.value - dx / (size.width * 0.55f)
                            scope.launch { turn.snapTo(next.coerceIn(-0.12f, currentPages.lastIndex + 0.12f)) }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { tap ->
                            val index = turn.value.roundToInt().coerceIn(0, currentPages.lastIndex)
                            if (kotlin.math.abs(turn.value - index) > 0.05f) return@detectTapGestures
                            val open = currentPages[index]
                            cellAt(Stage(Size(size.width.toFloat(), size.height.toFloat())), Spread(index, turn.value), open, tap)?.let { click(open.shelf, it) }
                        }
                    }
                    .semantics { contentDescription = "Desenho da estante ${page.shelf.name}, página ${target + 1} de ${pages.size}. $caption." }
            ) { art?.let { it.version; it.newFrame() }; drawPopUpBook(pages, turn.value, foundId, glow, art) }
        // As setas ficam ao lado do nome, para o desenho usar a largura toda no celular.
        Row(Modifier.widthIn(max = 460.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PageArrow(Icons.AutoMirrored.Outlined.ArrowBack, "Estante anterior", target > 0) { go(target - 1) }
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(page.shelf.name, fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = LibraryInk, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(caption, style = MaterialTheme.typography.bodyMedium, fontWeight = if (place != null) FontWeight.SemiBold else FontWeight.Normal, color = if (place != null) LibraryForest else LibraryMuted, modifier = Modifier.padding(top = 2.dp))
        }
        PageArrow(Icons.AutoMirrored.Outlined.ArrowForward, "Próxima estante", target < pages.lastIndex) { go(target + 1) }
        }
    }
}

@Composable
private fun PageArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) =
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        Icon(icon, contentDescription = label, tint = if (enabled) LibraryForest else LibraryMuted.copy(alpha = 0.3f))
    }

/** Livros que combinam com a busca, os que já têm lugar primeiro. */
fun findOnShelves(query: String, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>, max: Int = 5): List<Pair<BookEntity, PlacedBook?>> {
    if (query.trim().length < 2) return emptyList()
    return books.filter { isFuzzyMatch(query, it.title) || isFuzzyMatch(query, it.author) }
        .map { it to placeOf(it, shelves, positions) }
        .sortedWith(compareBy({ it.second == null }, { !it.first.title.contains(query.trim(), ignoreCase = true) }, { it.first.title.lowercase() }))
        .take(max)
}

/** Resultado da busca: título e lugar. Tocar abre o livro pop-up na página certa. */
@Composable
fun ShelfSearchResults(results: List<Pair<BookEntity, PlacedBook?>>, onPick: (PlacedBook) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        results.forEach { (book, place) ->
            Box(Modifier.fillMaxWidth().clickable(enabled = place != null, onClickLabel = "Mostrar na estante") { place?.let(onPick) }.heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                Column {
                    Text(book.title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        place?.let { p -> listOfNotNull(p.shelf.name, p.cell?.let { describeShelfCell(it, p.shelf.columnCount) }).joinToString(" · ") } ?: "Ainda sem lugar marcado",
                        style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
