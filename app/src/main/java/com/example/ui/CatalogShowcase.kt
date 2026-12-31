package com.example.ui

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.data.BookEntity
import com.example.data.BookSort
import com.example.data.CatalogFilter
import java.io.File
import kotlin.math.max
import kotlin.math.min

/*
 * Vitrine do Acervo no tablet: os livros como pôsteres numa biblioteca de filmes.
 * Fundo escuro imersivo cuja cor ambiente acompanha o livro em destaque, carrossel de
 * destaques e fileiras montadas só com dados reais do acervo. Busca, filtros, detalhes,
 * empréstimo, edição e exclusão são os mesmos fluxos do catálogo comum — muda a vitrine,
 * não as regras. No celular o catálogo continua como era.
 */

/** O que o "Ver tudo" de uma fileira faz: liga o filtro de verdade e mostra a grade. */
internal sealed interface ShowcaseSeeAll {
    data class Genre(val genre: String) : ShowcaseSeeAll
    data object Available : ShowcaseSeeAll
    data class Sort(val sort: BookSort) : ShowcaseSeeAll
}

internal data class ShowcaseRow(val title: String, val books: List<BookEntity>, val seeAll: ShowcaseSeeAll?)

/** Destaques do carrossel: os mais emprestados primeiro; sem histórico, os disponíveis em ordem de título. */
internal fun featuredBooks(books: List<BookEntity>, loanCounts: Map<Int, Int>, limit: Int = 8): List<BookEntity> =
    books.sortedWith(
        compareByDescending<BookEntity> { loanCounts[it.id] ?: 0 }
            .thenByDescending { it.availableQuantity > 0 }
            .thenBy { it.title.lowercase() }
    ).take(limit)

/** Fileiras da vitrine, só com o que o acervo realmente tem; fileira vazia ou repetida não aparece. */
internal fun showcaseRows(books: List<BookEntity>, loanCounts: Map<Int, Int>): List<ShowcaseRow> {
    if (books.isEmpty()) return emptyList()
    val rows = mutableListOf<ShowcaseRow>()
    val inHigh = books.filter { (loanCounts[it.id] ?: 0) > 0 }
        .sortedWith(compareByDescending<BookEntity> { loanCounts[it.id] ?: 0 }.thenBy { it.title.lowercase() })
    if (inHigh.size >= 3) rows += ShowcaseRow("Em alta na biblioteca", inHigh.take(12), ShowcaseSeeAll.Sort(BookSort.MOST_LOANED))
    val newest = books.sortedByDescending { it.id }
    if (books.size >= 6) rows += ShowcaseRow("Chegaram por último", newest.take(12), ShowcaseSeeAll.Sort(BookSort.NEWEST))
    val available = books.filter { it.availableQuantity > 0 }.sortedBy { it.title.lowercase() }
    if (available.size >= 3 && available.size < books.size) {
        rows += ShowcaseRow("Disponíveis agora", available.take(12), ShowcaseSeeAll.Available)
    }
    books.map { it.genre.trim() }.filter { it.isNotBlank() }
        .groupingBy { it }.eachCount().entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
        .take(4)
        .forEach { (genre, count) ->
            if (count >= 3) {
                rows += ShowcaseRow(
                    genre,
                    books.filter { it.genre.trim() == genre }.sortedBy { it.title.lowercase() }.take(12),
                    ShowcaseSeeAll.Genre(genre)
                )
            }
        }
    return rows
}

/** Escurece uma cor até virar fundo: mantém o matiz da capa, garante texto branco legível por cima. */
internal fun ambientFrom(color: Color): Color {
    val dark = lerp(color, Color.Black, 0.62f)
    // Teto de luminosidade: capa clara não pode clarear o fundo a ponto de apagar o texto.
    val luminance = 0.2126f * dark.red + 0.7152f * dark.green + 0.0722f * dark.blue
    return if (luminance > 0.16f) lerp(dark, Color.Black, (luminance - 0.16f) / luminance) else dark
}

private val ShowcaseInk = Color(0xFF0B1512)
private val ShowcaseText = Color.White
private val ShowcaseMuted = Color.White.copy(alpha = 0.72f)
private val ShowcaseGlass = Color.White.copy(alpha = 0.13f)
private val ShowcaseGlassStrong = Color.White.copy(alpha = 0.22f)
private val ShowcaseCovers = com.example.tools.CoversColors(ShowcaseGlass, ShowcaseGlass, ShowcaseText, ShowcaseMuted, ShowcaseText, ShowcaseInk)

@Composable
internal fun TabletCatalogShowcase(
    books: List<BookEntity>,
    orderedBooks: List<BookEntity>,
    browsing: Boolean,
    searchQuery: String,
    onQueryChange: (String) -> Unit,
    onScan: () -> Unit,
    status: String,
    onStatus: (String) -> Unit,
    catalogFilter: CatalogFilter,
    onOpenFilters: () -> Unit,
    onCatalogFilterChange: (CatalogFilter) -> Unit,
    onAddBook: (() -> Unit)?,
    onOpenShelves: () -> Unit,
    onPrintLabels: (() -> Unit)?,
    loanCounts: Map<Int, Int>,
    overdueIds: Set<Int>,
    shelfTextFor: (BookEntity) -> String?,
    onBookClick: (BookEntity) -> Unit,
    onLoan: (BookEntity) -> Unit,
    onEdit: (BookEntity) -> Unit,
    onDelete: (BookEntity) -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
    /** A fila de lombadas, com as cores e a letra daqui e o que fazer ao abrir um livro. */
    spines: (@Composable (Color, Color, TextStyle, (BookEntity) -> Unit) -> Unit)? = null,
    /** O aviso das capas que faltam. */
    covers: (@Composable (com.example.tools.CoversColors) -> Unit)? = null
) {
    val featured = remember(books, loanCounts) { featuredBooks(books, loanCounts) }
    val rows = remember(books, loanCounts) { showcaseRows(books, loanCounts) }
    val heroState = rememberLazyListState()
    val heroIndex by remember(featured.size) {
        derivedStateOf { heroState.firstVisibleItemIndex.coerceIn(0, max(0, featured.size - 1)) }
    }
    val heroBook = if (browsing) featured.getOrNull(heroIndex) else orderedBooks.firstOrNull()
    val ambientTarget = rememberCoverAmbient(heroBook)
    val ambient by animateColorAsState(ambientTarget, tween(650), label = "cor ambiente da vitrine")

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .background(Brush.verticalGradient(listOf(ambient, lerp(ambient, ShowcaseInk, 0.72f), ShowcaseInk)))
            .testTag("catalog_showcase")
    ) {
        val wide = maxWidth >= 850.dp
        val heroWidth = if (wide) 300.dp else 248.dp
        val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        ReportScroll("Acervo", gridState)
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = 168.dp),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ShowcaseHeader(
                    count = if (browsing) books.size else orderedBooks.size,
                    browsing = browsing,
                    onAddBook = onAddBook,
                    onOpenShelves = onOpenShelves,
                    onPrintLabels = onPrintLabels
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                ShowcaseSearch(query = searchQuery, onQueryChange = onQueryChange, onScan = onScan)
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                ShowcaseFilterBar(
                    filter = catalogFilter,
                    shown = orderedBooks.size,
                    total = books.size,
                    status = status,
                    onStatus = onStatus,
                    onOpen = onOpenFilters,
                    onChange = onCatalogFilterChange
                )
            }

            if (covers != null) item(span = { GridItemSpan(maxLineSpan) }, key = "catalog_covers") { covers(ShowcaseCovers) }
            fun spineRow() { if (spines != null) item(span = { GridItemSpan(maxLineSpan) }, key = "catalog_spines") {
                spines(ShowcaseText, ShowcaseMuted, MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif), onBookClick)
            } }
            if (!browsing) spineRow()
            if (orderedBooks.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ShowcaseEmpty(
                        filtering = !browsing,
                        searching = searchQuery.isNotBlank(),
                        onClearFilters = onClearFilters
                    )
                }
            } else if (browsing) {
                if (featured.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ShowcaseSectionTitle("Destaques")
                            LazyRow(
                                state = heroState,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                contentPadding = PaddingValues(end = 8.dp),
                                modifier = Modifier.testTag("showcase_hero")
                            ) {
                                items(featured, key = { it.id }) { book ->
                                    HeroPosterCard(
                                        book = book,
                                        isOverdue = book.id in overdueIds,
                                        width = heroWidth,
                                        onClick = { onBookClick(book) },
                                        onLoan = { onLoan(book) },
                                        onEdit = { onEdit(book) },
                                        onDelete = { onDelete(book) }
                                    )
                                }
                            }
                        }
                    }
                }
                spineRow()
                rows.forEach { row ->
                    item(span = { GridItemSpan(maxLineSpan) }, key = "row_${row.title}") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ShowcaseSectionTitle(row.title, modifier = Modifier.weight(1f))
                                val seeAll = row.seeAll
                                if (seeAll != null) {
                                    Surface(
                                        onClick = {
                                            when (val action = seeAll) {
                                                null -> Unit
                                                is ShowcaseSeeAll.Genre ->
                                                    onCatalogFilterChange(catalogFilter.copy(genres = setOf(action.genre)))
                                                ShowcaseSeeAll.Available -> onStatus("Disponíveis")
                                                is ShowcaseSeeAll.Sort ->
                                                    onCatalogFilterChange(catalogFilter.copy(sort = action.sort))
                                            }
                                        },
                                        shape = CircleShape,
                                        color = ShowcaseGlass,
                                        contentColor = ShowcaseText,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                            .semantics { contentDescription = "Ver tudo de ${row.title}" }
                                    ) {
                                        Text(
                                            "Ver tudo",
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                contentPadding = PaddingValues(end = 8.dp)
                            ) {
                                items(row.books, key = { it.id }) { book ->
                                    PosterCard(
                                        book = book,
                                        isOverdue = book.id in overdueIds,
                                        width = 148.dp,
                                        onClick = { onBookClick(book) }
                                    )
                                }
                            }
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ShowcaseSectionTitle("Todo o acervo")
                }
                items(orderedBooks, key = { it.id }) { book ->
                    PosterCard(
                        book = book,
                        isOverdue = book.id in overdueIds,
                        shelfText = shelfTextFor(book),
                        onClick = { onBookClick(book) }
                    )
                }
            } else {
                items(orderedBooks, key = { it.id }) { book ->
                    PosterCard(
                        book = book,
                        isOverdue = book.id in overdueIds,
                        shelfText = shelfTextFor(book),
                        onClick = { onBookClick(book) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ShowcaseHeader(
    count: Int,
    browsing: Boolean,
    onAddBook: (() -> Unit)?,
    onOpenShelves: () -> Unit,
    onPrintLabels: (() -> Unit)?
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Acervo",
                style = MaterialTheme.typography.headlineLarge,
                fontFamily = FontFamily.Serif,
                color = ShowcaseText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                when {
                    browsing && count == 1 -> "1 livro na biblioteca"
                    browsing -> "$count livros na biblioteca"
                    count == 1 -> "1 resultado"
                    else -> "$count resultados"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = ShowcaseMuted
            )
        }
        GlassIconButton(Icons.Outlined.GridView, "Estantes", onOpenShelves, "open_shelves_button")
        if (onPrintLabels != null) {
            Spacer(Modifier.width(8.dp))
            GlassIconButton(Icons.Outlined.Print, "Imprimir etiquetas", onPrintLabels, "print_labels_button")
        }
        if (onAddBook != null) {
            Spacer(Modifier.width(10.dp))
            Surface(
                onClick = onAddBook,
                shape = CircleShape,
                color = ShowcaseGlassStrong,
                contentColor = ShowcaseText,
                modifier = Modifier.heightIn(min = 48.dp).testTag("add_book_button_header")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Adicionar livro", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun GlassIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    tag: String
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp).clip(CircleShape).background(ShowcaseGlass).testTag(tag)
    ) {
        Icon(icon, contentDescription = description, tint = ShowcaseText)
    }
}

@Composable
private fun ShowcaseSearch(query: String, onQueryChange: (String) -> Unit, onScan: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        TextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = {
                Text("Título ou autor", style = MaterialTheme.typography.bodyLarge, color = ShowcaseMuted, maxLines = 1)
            },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = ShowcaseMuted) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Limpar busca", tint = ShowcaseMuted)
                    }
                }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = ShowcaseText),
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = ShowcaseGlassStrong,
                unfocusedContainerColor = ShowcaseGlass,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                cursorColor = ShowcaseText
            ),
            modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("search_books_input")
        )
        Surface(
            onClick = onScan,
            shape = CircleShape,
            color = ShowcaseGlass,
            contentColor = ShowcaseText,
            modifier = Modifier.heightIn(min = 52.dp).testTag("scanner_station_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 13.dp)
            ) {
                Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(6.dp))
                Text("Escanear", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** A pílula de vidro com os filtros, no mesmo gesto do catálogo comum, em versão escura. */
@Composable
private fun ShowcaseFilterBar(
    filter: CatalogFilter,
    shown: Int,
    total: Int,
    status: String,
    onStatus: (String) -> Unit,
    onOpen: () -> Unit,
    onChange: (CatalogFilter) -> Unit
) {
    val chips = buildList<Pair<String, CatalogFilter>> {
        filter.audiences.forEach { add(com.example.data.BookAudiences.label(it) to filter.copy(audiences = filter.audiences - it)) }
        filter.genres.forEach { add(it to filter.copy(genres = filter.genres - it)) }
        filter.workTypes.forEach { add(it to filter.copy(workTypes = filter.workTypes - it)) }
        filter.lengths.forEach { add(it.label to filter.copy(lengths = filter.lengths - it)) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(ShowcaseGlass)
            .border(0.5.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onOpen,
            shape = CircleShape,
            color = if (filter.activeCount > 0) ShowcaseGlassStrong else Color.Transparent,
            contentColor = ShowcaseText,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("catalog_filters_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    if (filter.activeCount > 0) "Filtros · ${filter.activeCount}" else "Filtros",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        listOf("Todos", "Disponíveis", "Emprestados", "Atrasados").forEach { option ->
            val selected = option == status
            Surface(
                onClick = { onStatus(option) },
                shape = CircleShape,
                color = if (selected) ShowcaseGlassStrong else Color.Transparent,
                contentColor = if (selected) ShowcaseText else ShowcaseMuted,
                modifier = Modifier.minimumInteractiveComponentSize()
                    .semantics { role = Role.Tab; this.selected = selected }
            ) {
                Text(
                    option,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
        if (filter.sort != BookSort.TITLE) {
            Text(filter.sort.label, style = MaterialTheme.typography.labelLarge, color = ShowcaseMuted)
        }
        chips.forEach { (label, without) ->
            Surface(
                onClick = { onChange(without) },
                shape = CircleShape,
                color = ShowcaseGlassStrong,
                contentColor = ShowcaseText,
                modifier = Modifier.minimumInteractiveComponentSize()
                    .semantics { contentDescription = "Tirar filtro $label" }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
        if (filter.activeCount > 0) {
            Text("$shown de $total livros", style = MaterialTheme.typography.labelLarge, color = ShowcaseMuted)
        }
    }
}

@Composable
private fun ShowcaseSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        fontFamily = FontFamily.Serif,
        color = ShowcaseText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { heading() }
    )
}

@Composable
private fun ShowcaseEmpty(filtering: Boolean, searching: Boolean, onClearFilters: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.size(64.dp).clip(CircleShape).background(ShowcaseGlass),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, tint = ShowcaseText, modifier = Modifier.size(30.dp))
        }
        Text(
            when {
                searching -> "Nenhum livro encontrado"
                filtering -> "Nenhum livro aqui"
                else -> "Seu acervo está vazio"
            },
            style = MaterialTheme.typography.titleLarge,
            fontFamily = FontFamily.Serif,
            color = ShowcaseText,
            textAlign = TextAlign.Center
        )
        Text(
            when {
                searching -> "Tente outro título ou autor, ou limpe a busca."
                filtering -> "Nenhum livro se encaixa nestes filtros."
                else -> "Toque em Adicionar livro para cadastrar o primeiro."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = ShowcaseMuted,
            textAlign = TextAlign.Center
        )
        if (filtering) {
            Spacer(Modifier.height(6.dp))
            Surface(
                onClick = onClearFilters,
                shape = CircleShape,
                color = ShowcaseGlassStrong,
                contentColor = ShowcaseText,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    "Limpar busca e filtros",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 13.dp)
                )
            }
        }
    }
}

/** Capa do pôster: a foto real quando existe; senão, capa tipográfica na cor da lombada do livro. */
@Composable
private fun PosterCover(book: BookEntity, modifier: Modifier = Modifier, large: Boolean = false) {
    val tone = remember(book.title, book.author) { bookSpineTone(book.title, book.author) }
    val photoModel: Any? = remember(book.photoPath) {
        val path = book.photoPath
        when {
            path.isNullOrBlank() -> null
            path.startsWith("http") -> path
            else -> File(path).takeIf { it.exists() }
        }
    }
    Box(modifier = modifier.background(Brush.verticalGradient(listOf(lerp(tone, Color.White, 0.14f), tone, lerp(tone, Color.Black, 0.3f))))) {
        if (photoModel != null) {
            AsyncImage(
                model = photoModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Lombada à esquerda e título serifado: a capa sem foto continua sendo uma capa.
            Box(
                modifier = Modifier.align(Alignment.CenterStart).width(if (large) 10.dp else 7.dp)
                    .fillMaxHeight().background(Color.Black.copy(alpha = 0.22f))
            )
            Column(
                modifier = Modifier.fillMaxSize()
                    .padding(start = if (large) 26.dp else 18.dp, end = 14.dp, top = if (large) 24.dp else 16.dp, bottom = 14.dp)
                    .clearAndSetSemantics {}
            ) {
                if (book.genre.isNotBlank()) {
                    Text(
                        book.genre.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    book.title,
                    style = if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = if (large) 5 else 4,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    book.author,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun availabilityLabel(book: BookEntity): String = when {
    book.totalQuantity == 0 -> "Sem exemplares"
    book.availableQuantity <= 0 -> "Esgotado"
    book.availableQuantity == 1 -> "1 disponível"
    book.availableQuantity == book.totalQuantity -> "${book.availableQuantity} disponíveis"
    else -> "${book.availableQuantity} de ${book.totalQuantity} disponíveis"
}

@Composable
private fun OverdueBadge(modifier: Modifier = Modifier) {
    Text(
        "Atrasado",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFF9E2B25).copy(alpha = 0.92f))
            .padding(horizontal = 9.dp, vertical = 4.dp)
            .semantics { contentDescription = "Possui cópias em atraso" }
    )
}

/** Cartão grande do carrossel: pôster, título sobre a capa e a ação principal em pílula de vidro. */
@Composable
private fun HeroPosterCard(
    book: BookEntity,
    isOverdue: Boolean,
    width: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    onLoan: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var showActions by remember(book.id) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(width)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClickLabel = "Ver detalhes de ${book.title}") { onClick() }
            .testTag("book_card_${book.title}")
    ) {
        PosterCover(book, modifier = Modifier.fillMaxSize(), large = true)
        // Gradiente sob o texto: título legível sobre qualquer capa, clara ou escura.
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.42f to Color.Transparent,
                    0.72f to Color.Black.copy(alpha = 0.55f),
                    1f to Color.Black.copy(alpha = 0.88f)
                )
            )
        )
        if (isOverdue) OverdueBadge(Modifier.align(Alignment.TopStart).padding(14.dp))
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                book.title,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                color = ShowcaseText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                listOf(book.author, book.year.takeIf { it > 0 }?.toString(), book.genre.ifBlank { null })
                    .filterNotNull().joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = ShowcaseMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                availabilityLabel(book),
                style = MaterialTheme.typography.labelLarge,
                color = if (book.availableQuantity > 0) Color(0xFF9BD8B4) else Color(0xFFF0B4AC),
                maxLines = 1
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = if (book.availableQuantity > 0) onLoan else onClick,
                    shape = CircleShape,
                    color = ShowcaseGlassStrong,
                    contentColor = ShowcaseText,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .border(0.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                ) {
                    Text(
                        if (book.availableQuantity > 0) "Emprestar" else "Detalhes",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = { showActions = true },
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(ShowcaseGlass)
                    ) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Mais opções para ${book.title}", tint = ShowcaseText)
                    }
                    DropdownMenu(expanded = showActions, onDismissRequest = { showActions = false }) {
                        DropdownMenuItem(
                            text = { Text("Editar livro") },
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                            onClick = { showActions = false; onEdit() }
                        )
                        DropdownMenuItem(
                            text = { Text("Excluir livro") },
                            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                            onClick = { showActions = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}

/** Pôster das fileiras e da grade: capa, título e disponibilidade sobre o gradiente. */
@Composable
private fun PosterCard(
    book: BookEntity,
    isOverdue: Boolean,
    width: androidx.compose.ui.unit.Dp? = null,
    shelfText: String? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClickLabel = "Ver detalhes de ${book.title}") { onClick() }
            .testTag("book_card_${book.title}")
    ) {
        PosterCover(book, modifier = Modifier.fillMaxSize())
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.45f to Color.Transparent,
                    0.75f to Color.Black.copy(alpha = 0.5f),
                    1f to Color.Black.copy(alpha = 0.86f)
                )
            )
        )
        if (isOverdue) OverdueBadge(Modifier.align(Alignment.TopStart).padding(10.dp))
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                book.title,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                color = ShowcaseText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                book.author,
                style = MaterialTheme.typography.bodySmall,
                color = ShowcaseMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                listOf(availabilityLabel(book), shelfText).filterNotNull().joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = if (book.availableQuantity > 0) Color(0xFF9BD8B4) else Color(0xFFF0B4AC),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Cor ambiente do fundo: média da capa real quando há foto; sem foto (ou se a leitura falhar),
 * a cor da lombada do livro. Sempre escurecida por [ambientFrom] para o texto continuar legível.
 */
@Composable
private fun rememberCoverAmbient(book: BookEntity?): Color {
    val context = LocalContext.current
    val fallback = remember(book?.title, book?.author) {
        if (book == null) ambientFrom(Color(0xFF2F5D50)) else ambientFrom(bookSpineTone(book.title, book.author))
    }
    var ambient by remember(book?.id, book?.photoPath) { mutableStateOf(fallback) }
    LaunchedEffect(book?.id, book?.photoPath) {
        ambient = fallback
        val path = book?.photoPath?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val model: Any = if (path.startsWith("http")) path else File(path).takeIf { it.exists() } ?: return@LaunchedEffect
        runCatching {
            val result = ImageLoader(context).execute(
                ImageRequest.Builder(context).data(model).allowHardware(false).size(48, 72).build()
            )
            val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching
            ambient = ambientFrom(averageColor(bitmap))
        }
    }
    return ambient
}

private fun averageColor(bitmap: Bitmap): Color {
    val stepX = max(1, bitmap.width / 16)
    val stepY = max(1, bitmap.height / 16)
    var r = 0L; var g = 0L; var b = 0L; var n = 0L
    var y = 0
    while (y < bitmap.height) {
        var x = 0
        while (x < bitmap.width) {
            val pixel = bitmap.getPixel(x, y)
            r += android.graphics.Color.red(pixel)
            g += android.graphics.Color.green(pixel)
            b += android.graphics.Color.blue(pixel)
            n++
            x += stepX
        }
        y += stepY
    }
    if (n == 0L) return Color(0xFF2F5D50)
    // Um empurrão de saturação: média de capa tende ao cinza, e o fundo pede um matiz presente.
    val avg = Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    val maxChannel = max(avg.red, max(avg.green, avg.blue))
    val minChannel = min(avg.red, min(avg.green, avg.blue))
    if (maxChannel - minChannel < 0.04f) return avg
    fun boost(channel: Float) = (0.5f + (channel - 0.5f) * 1.35f).coerceIn(0f, 1f)
    return Color(boost(avg.red), boost(avg.green), boost(avg.blue))
}
