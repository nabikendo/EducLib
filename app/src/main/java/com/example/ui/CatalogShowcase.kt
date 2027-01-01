package com.example.ui

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.data.BookEntity
import com.example.data.BookSort
import com.example.data.CatalogFilter
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibrarySage
import java.io.File
import kotlin.math.max
import kotlin.math.min

/*
 * Vitrine do Acervo no tablet: os livros como pôsteres numa biblioteca de filmes.
 * O fundo é o do tema, com um tom do livro em destaque, carrossel de destaques e fileiras
 * montadas só com dados reais do acervo. Cabeçalho, busca, filtros e tela vazia são os mesmos
 * do catálogo comum, para o Acervo combinar com o menu e com as outras abas.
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

/** Sobre as capas o texto é sempre claro: há um degradê escuro por baixo dele, em qualquer tema. */
private val OnCover = Color.White
private val OnCoverMuted = Color.White.copy(alpha = 0.72f)
private val CoverGlass = Color.White.copy(alpha = 0.13f)
private val CoverGlassStrong = Color.White.copy(alpha = 0.22f)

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
    /** A fila de lombadas, com a letra daqui e o que fazer ao abrir um livro. */
    spines: (@Composable (TextStyle, (BookEntity) -> Unit) -> Unit)? = null,
    /** O aviso das capas que faltam. */
    notices: @Composable () -> Unit = {}
) {
    val featured = remember(books, loanCounts) { featuredBooks(books, loanCounts) }
    val rows = remember(books, loanCounts) { showcaseRows(books, loanCounts) }
    val heroState = rememberLazyListState()
    val heroIndex by remember(featured.size) {
        derivedStateOf { heroState.firstVisibleItemIndex.coerceIn(0, max(0, featured.size - 1)) }
    }
    val heroBook = if (browsing) featured.getOrNull(heroIndex) else orderedBooks.firstOrNull()
    val pageTint = LocalPageTint.current
    val palette = com.example.ui.theme.EducColors.current
    val cover = heroBook?.let { rememberCoverColor(it) }
    // Acervo vazio ou busca sem resultado: fundo liso, igual ao das outras abas.
    LaunchedEffect(cover, palette) { if (cover != null) pageTint.show(coverTint(cover, palette)) else pageTint.clear() }
    DisposableEffect(pageTint) { onDispose { pageTint.clear() } }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .testTag("catalog_showcase")
    ) {
        val wide = maxWidth >= 850.dp
        val heroWidth = if (wide) 300.dp else 248.dp
        val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        ReportScroll("Acervo", gridState)
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = 168.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = if (LocalSideMenu.current) 40.dp else barRoom()),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LibraryWelcomeHeader(
                    bookCount = if (browsing) books.size else orderedBooks.size,
                    hasSearch = !browsing,
                    onAddBook = onAddBook,
                    onOpenShelves = onOpenShelves,
                    onPrintLabels = onPrintLabels
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                LibrarySearchToolbar(query = searchQuery, onQueryChange = onQueryChange, onScan = onScan)
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    CatalogFilterBar(
                        filter = catalogFilter,
                        shown = orderedBooks.size,
                        total = books.size,
                        status = status,
                        onStatus = onStatus,
                        onOpen = onOpenFilters,
                        onChange = onCatalogFilterChange
                    )
                    if (spines == null) notices()
                }
            }

            // A fila abre o Acervo: até o aviso das capas que faltam vem depois dela.
            if (spines != null) item(span = { GridItemSpan(maxLineSpan) }, key = "catalog_spines") {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    spines(MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif), onBookClick)
                    notices()
                }
            }
            if (orderedBooks.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    CatalogEmpty(filtering = !browsing, searching = searchQuery.isNotBlank(), onClear = onClearFilters)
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
                                        color = LibrarySage,
                                        contentColor = LibraryForestDeep,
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
private fun ShowcaseSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        fontFamily = FontFamily.Serif,
        color = LibraryInk,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { heading() }
    )
}

/** A foto da capa, ou null quando o livro não tem uma que abra. */
@Composable
private fun rememberPhoto(book: BookEntity): Any? = remember(book.photoPath) {
    val path = book.photoPath
    when {
        path.isNullOrBlank() -> null
        path.startsWith("http") -> path
        else -> File(path).takeIf { it.exists() }
    }
}

/** Capa do pôster: a foto real quando existe; senão, a cor da lombada do livro, e o cartão escreve o título em [CoverText]. */
@Composable
private fun PosterCover(book: BookEntity, photoModel: Any?, modifier: Modifier = Modifier, large: Boolean = false) {
    val tone = remember(book.title, book.author) { bookSpineTone(book.title, book.author) }
    Box(modifier = modifier.background(Brush.verticalGradient(listOf(lerp(tone, Color.White, 0.14f), tone, lerp(tone, Color.Black, 0.3f))))) {
        if (photoModel != null) {
            AsyncImage(
                model = photoModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Lombada à esquerda: a capa sem foto continua sendo uma capa.
            Box(
                modifier = Modifier.align(Alignment.CenterStart).width(if (large) 10.dp else 7.dp)
                    .fillMaxHeight().background(Color.Black.copy(alpha = 0.22f))
            )
        }
    }
}

/** O título sobre a capa. Uma palavra mais larga que o cartão diminui a letra, em vez de quebrar no meio. */
@Composable
private fun CoverTitle(title: String, style: TextStyle, maxLines: Int, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val bold = style.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val fit = remember(title, bold, maxWidth, LocalDensity.current) {
        val widest = title.split(' ').maxOf { measurer.measure(it, bold, softWrap = false, maxLines = 1).size.width }
        (constraints.maxWidth * 0.99f / widest.coerceAtLeast(1)).coerceIn(0.6f, 1f)
    }
    Text(
        title,
        style = if (fit < 1f) bold.copy(fontSize = bold.fontSize * fit, lineHeight = bold.lineHeight * fit) else bold,
        color = OnCover,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * O que a capa sem foto traz escrito: gênero, título e autor. Ocupa o espaço que sobra acima do rodapé do cartão, e o
 * título encurta antes de encostar nele, mesmo com a letra do aparelho grande. [genre] é false quando o selo de atraso
 * está naquele canto.
 */
@Composable
private fun CoverText(book: BookEntity, byline: String, genre: Boolean, modifier: Modifier = Modifier, large: Boolean = false) {
    Column(modifier.fillMaxWidth()) {
        Text(
            if (genre) book.genre.uppercase() else "",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.75f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        CoverTitle(
            book.title,
            style = if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
            maxLines = if (large) 5 else 4,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            byline,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.85f),
            maxLines = if (large) 2 else 1,
            overflow = TextOverflow.Ellipsis
        )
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
    val photo = rememberPhoto(book)
    Box(
        modifier = Modifier
            .width(width)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClickLabel = "Ver detalhes de ${book.title}") { onClick() }
            .testTag("book_card_${book.title}")
    ) {
        PosterCover(book, photo, modifier = Modifier.fillMaxSize(), large = true)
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
            if (photo == null) CoverText(
                book, listOfNotNull(book.author, book.year.takeIf { it > 0 }?.toString()).joinToString(" · "), genre = !isOverdue,
                Modifier.weight(1f).padding(top = 6.dp), large = true
            ) else {
                CoverTitle(book.title, MaterialTheme.typography.headlineSmall, maxLines = 2)
                Text(
                    listOf(book.author, book.year.takeIf { it > 0 }?.toString(), book.genre.ifBlank { null })
                        .filterNotNull().joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnCoverMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
                    color = CoverGlassStrong,
                    contentColor = OnCover,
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
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(CoverGlass)
                    ) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Mais opções para ${book.title}", tint = OnCover)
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
    val photo = rememberPhoto(book)
    Box(
        modifier = Modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClickLabel = "Ver detalhes de ${book.title}") { onClick() }
            .testTag("book_card_${book.title}")
    ) {
        PosterCover(book, photo, modifier = Modifier.fillMaxSize())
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
            if (photo == null) CoverText(book, book.author, genre = !isOverdue, Modifier.weight(1f).padding(top = 4.dp)) else {
                CoverTitle(book.title, MaterialTheme.typography.titleSmall, maxLines = 2)
                Text(
                    book.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = OnCoverMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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

/** A cor do livro: a média da capa real quando há foto; sem foto, ou se a leitura falhar, a da lombada. */
@Composable
private fun rememberCoverColor(book: BookEntity): Color {
    val context = LocalContext.current
    val fallback = remember(book.title, book.author) { bookSpineTone(book.title, book.author) }
    var color by remember(book.id, book.photoPath) { mutableStateOf(fallback) }
    LaunchedEffect(book.id, book.photoPath) {
        color = fallback
        val path = book.photoPath?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val model: Any = if (path.startsWith("http")) path else File(path).takeIf { it.exists() } ?: return@LaunchedEffect
        runCatching {
            val result = ImageLoader(context).execute(
                ImageRequest.Builder(context).data(model).allowHardware(false).size(48, 72).build()
            )
            val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching
            color = averageColor(bitmap)
        }
    }
    return color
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
