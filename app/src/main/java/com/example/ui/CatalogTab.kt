package com.example.ui

import androidx.compose.animation.*
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.BookEntity
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.*

// --- TAB 1: CATALOG ---
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun CatalogTab(
    viewModel: LibraryViewModel,
    onAddBookClick: () -> Unit,
    onEditBookClick: (BookEntity) -> Unit,
    onOpenShelves: () -> Unit = {}
) {
    val books by viewModel.books.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val positions by viewModel.positions.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDialogForLoanBook by remember { mutableStateOf<BookEntity?>(null) }
    var showBookDetailsDialog by remember { mutableStateOf<BookEntity?>(null) }
    var selectedCatalogFilter by rememberSaveable { mutableStateOf("Todos") }
    var catalogFilter by viewModel::catalogFilter
    var showCatalogFilters by remember { mutableStateOf(false) }
    var printingLabels by remember { mutableStateOf(false) }
    val loanCounts = remember(loans) { loans.groupingBy { it.bookId }.eachCount() }

    val scan = rememberCodeScanner { code -> viewModel.searchBooks(code) }
    val activeLoanBookIds = remember(loans) { loans.filter { it.returnDate == null }.map { it.bookId }.toSet() }
    val overdueBookIds = remember(loans) {
        loans.filter { it.returnDate == null && it.calculatedIsOverdue() }.map { it.bookId }.toSet()
    }
    val orderedBooks = remember(books, selectedCatalogFilter, activeLoanBookIds, overdueBookIds, catalogFilter, loanCounts) {
        com.example.data.applyCatalogFilter(
            books.filter { book ->
                when (selectedCatalogFilter) {
                    "Disponíveis" -> book.availableQuantity > 0
                    "Emprestados" -> book.id in activeLoanBookIds
                    "Atrasados" -> book.id in overdueBookIds
                    else -> true
                }
            },
            catalogFilter,
            loanCounts
        )
    }
    var selectedDetailBookId by rememberSaveable { mutableStateOf<Int?>(null) }
    val selectedDetailBook = books.firstOrNull { it.id == selectedDetailBookId }

    if (printingLabels) PrintLabelsDialog(orderedBooks) { printingLabels = false }
    if (showCatalogFilters) {
        CatalogFilterDialog(
            initial = catalogFilter,
            genres = remember(books) { books.map { it.genre }.filter { it.isNotBlank() }.distinct().sorted() },
            onDismiss = { showCatalogFilters = false },
            onApply = { catalogFilter = it; showCatalogFilters = false }
        )
    }

    SharedTransitionLayout {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isTablet = maxWidth >= 600.dp
    val gridCells = if (isTablet) GridCells.Adaptive(minSize = 300.dp) else GridCells.Fixed(1)
    val splitView = isTablet && maxWidth >= 850.dp
    val sideMenu = LocalSideMenu.current
    // No tablet, deitado ou em pé, a fila abre o Acervo, com os livros maiores. A altura é a da janela: o teclado aberto não a encolhe.
    val rowFirst = isTablet || sideMenu
    val spineHeight = if (rowFirst) (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * .36f).dp.coerceIn(com.example.room.SPINE_ROW_HEIGHT, 300.dp) else com.example.room.SPINE_ROW_HEIGHT
    val spineDetail = with(androidx.compose.ui.platform.LocalDensity.current) { if (rowFirst) (spineHeight.toPx() * com.example.room.SPINE_BOOK_SHARE / com.example.room.CoverArt.Kind.LARGE.height).coerceIn(1f, 1.6f) else 1f }
    val spineArt = com.example.room.rememberCoverArt(detail = spineDetail) { book, height -> loadShelfCover(context, book, height) }
    // Na busca, os resultados vêm primeiro.
    val showSpines = searchQuery.isBlank() && orderedBooks.size >= com.example.room.CATALOG_SPINES_MIN
    // Os avisos ficam no mesmo item do que vem antes deles: quando não há aviso, não sobra um vão na tela.
    val notices: @Composable () -> Unit = { if (searchQuery.isBlank()) { PhoneBooksCard(viewModel); PhoneCoversCard(viewModel) } }
    val spines: @Composable (androidx.compose.ui.text.TextStyle, (BookEntity) -> Unit) -> Unit = { title, open ->
        com.example.room.CatalogSpines(
            books = orderedBooks, shelves = shelves, positions = positions, art = spineArt, order = selectedCatalogFilter to catalogFilter,
            expanded = AppPrefs.spineRow, onExpand = { AppPrefs.setSpineRow(context, it) }, animate = !AppPrefs.motionReduced(context),
            onOpen = open, ink = LibraryInk, muted = LibraryMuted, titleStyle = title,
            height = spineHeight, arriving = rowFirst && !viewModel.spinesArrived, onArrived = { viewModel.spinesArrived = true }
        )
    }
    // Vitrine só ao navegar: busca ou filtro ligado mostra a grade de pôsteres com os resultados.
    val browsing = searchQuery.isBlank() && selectedCatalogFilter == "Todos" &&
        catalogFilter.activeCount == 0 && catalogFilter.sort == com.example.data.BookSort.TITLE
    val paneWidth = maxWidth
    Row(modifier = Modifier.fillMaxSize()) {
    if (isTablet) {
        TabletCatalogShowcase(
            books = books,
            orderedBooks = orderedBooks,
            browsing = browsing,
            searchQuery = searchQuery,
            onQueryChange = { viewModel.searchBooks(it) },
            onScan = { scan(ScanTarget("Aponte a câmera para o código do livro")) },
            status = selectedCatalogFilter,
            onStatus = { selectedCatalogFilter = it },
            catalogFilter = catalogFilter,
            onOpenFilters = { showCatalogFilters = true },
            onCatalogFilterChange = { catalogFilter = it },
            // Com a barra embaixo quem adiciona é o + junto dela; no estilo Expressive, o botão do trilho ou o menu de ações.
            onAddBook = if (sideMenu && !isExpressive) onAddBookClick else null,
            onOpenShelves = onOpenShelves,
            onPrintLabels = if (orderedBooks.isEmpty()) null else ({ printingLabels = true }),
            loanCounts = loanCounts,
            overdueIds = overdueBookIds,
            shelfTextFor = { book ->
                if (book.posicaoEstanteId != null) {
                    val position = positions.find { it.id == book.posicaoEstanteId }
                    val shelf = shelves.find { it.id == position?.shelfId }
                    if (shelf != null && position != null) "${shelf.name} • ${position.coordinate}" else null
                } else null
            },
            onBookClick = { book ->
                if (splitView) selectedDetailBookId = book.id
                else showBookDetailsDialog = book
            },
            spines = if (showSpines) spines else null,
            notices = notices,
            onLoan = { showDialogForLoanBook = it },
            onEdit = onEditBookClick,
            onDelete = { viewModel.deleteBook(context, it) },
            onClearFilters = {
                viewModel.searchBooks("")
                selectedCatalogFilter = "Todos"
                catalogFilter = com.example.data.CatalogFilter(sort = catalogFilter.sort)
            },
            modifier = Modifier.weight(1f)
        )
    } else {
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    ReportScroll("Acervo", grid)
    LazyVerticalGrid(
        state = grid,
        columns = gridCells,
        contentPadding = PaddingValues(top = 20.dp, bottom = barRoom()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(horizontal = 20.dp)
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            LibraryWelcomeHeader(
                bookCount = books.size,
                hasSearch = searchQuery.isNotBlank(),
                // No celular quem adiciona é o + flutuante; no estilo Expressive, o botão do trilho.
                onAddBook = if (sideMenu && !isExpressive) onAddBookClick else null,
                compact = paneWidth < 560.dp,
                onOpenShelves = onOpenShelves,
                onPrintLabels = if (orderedBooks.isEmpty()) null else ({ printingLabels = true })
            )
        }

        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            LibrarySearchToolbar(
                query = searchQuery,
                onQueryChange = { viewModel.searchBooks(it) },
                onScan = { scan(ScanTarget("Aponte a câmera para o código do livro")) }
            )
        }

        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CatalogFilterBar(
                    filter = catalogFilter,
                    shown = orderedBooks.size,
                    total = books.size,
                    onOpen = { showCatalogFilters = true },
                    onChange = { catalogFilter = it },
                    status = selectedCatalogFilter,
                    onStatus = { selectedCatalogFilter = it }
                )
                if (!rowFirst || !showSpines) notices()
            }
        }

        if (showSpines) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "catalog_spines") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                spines(MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)) { showBookDetailsDialog = it }
                if (rowFirst) notices()
            }
        }

        if (orderedBooks.isEmpty()) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                CatalogEmpty(
                    filtering = searchQuery.isNotBlank() || selectedCatalogFilter != "Todos" || catalogFilter.activeCount > 0,
                    searching = searchQuery.isNotBlank(),
                    onClear = {
                        viewModel.searchBooks("")
                        selectedCatalogFilter = "Todos"
                        catalogFilter = com.example.data.CatalogFilter(sort = catalogFilter.sort)
                    }
                )
            }
        } else {
            items(orderedBooks, key = { it.id }) { book ->
                val shelfLocationText = remember(book.posicaoEstanteId, shelves, positions) {
                    if (book.posicaoEstanteId != null) {
                        val position = positions.find { it.id == book.posicaoEstanteId }
                        val shelf = shelves.find { it.id == position?.shelfId }
                        if (shelf != null && position != null) "${shelf.name} • ${position.coordinate}" else null
                    } else null
                }
                val isOverdue = remember(loans, book.id) {
                    loans.any { it.bookId == book.id && it.returnDate == null && it.calculatedIsOverdue() }
                }
                BookCard(
                    uniformHeight = isTablet,
                    book = book,
                    sharedScope = this@SharedTransitionLayout,
                    coverVisible = !splitView || selectedDetailBookId != book.id,
                    shelfLocationText = shelfLocationText,
                    isOverdue = isOverdue,
                    onEdit = { onEditBookClick(book) },
                    onDelete = {
                        viewModel.deleteBook(context, book)
                    },
                    onLoan = { showDialogForLoanBook = book },
                    onCardClick = {
                        if (splitView) selectedDetailBookId = book.id
                        else showBookDetailsDialog = book
                    }
                )
            }
        }
    }
    }

    val scrollTitle = LocalScrollTitle.current
    val detailsOpen = splitView && selectedDetailBook != null
    DisposableEffect(scrollTitle, detailsOpen) { scrollTitle.sidePanel = if (detailsOpen) DetailsWidth else 0.dp; onDispose { scrollTitle.sidePanel = 0.dp } }
    androidx.compose.animation.AnimatedVisibility(
        visible = detailsOpen,
        enter = androidx.compose.animation.slideInHorizontally(
            animationSpec = androidx.compose.animation.core.tween(com.example.ui.ipad.IpadMotion.PanelMillis),
            initialOffsetX = { it / 3 }
        ) + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.slideOutHorizontally(
            animationSpec = androidx.compose.animation.core.tween(220),
            targetOffsetX = { it / 3 }
        ) + androidx.compose.animation.fadeOut()
    ) {
        selectedDetailBook?.let { book ->
            Surface(
                // Com a barra embaixo a tela vai até o fim da janela, e a ficha precisa parar antes dos botões do Android.
                modifier = Modifier.width(DetailsWidth).fillMaxHeight().then(if (sideMenu || isExpressive) Modifier else Modifier.navigationBarsPadding()).padding(12.dp),
                shape = RoundedCornerShape(28.dp),
                color = LibrarySurface,
                shadowElevation = 2.dp
            ) {
                // Outro livro começa do alto.
                val scroll = rememberSaveable(book.id, saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) }
                Column(Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Detalhes", modifier = Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                            color = ThemeOnBackground)
                        IconButton(onClick = { selectedDetailBookId = null }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Outlined.Close, contentDescription = "Fechar detalhes", tint = ThemeSecondaryText)
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = with(this@SharedTransitionLayout) {
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                // Num tablet baixo, a capa cede lugar para o resumo caber sem rolar.
                                .width(if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 900) 150.dp else 180.dp)
                                .aspectRatio(3f / 4f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(bookSpineTone(book.title, book.author))
                                .sharedElement(
                                    rememberSharedContentState(key = "book_cover_${book.id}"),
                                    this@AnimatedVisibility,
                                    boundsTransform = { _, _ -> androidx.compose.animation.core.tween(com.example.ui.ipad.IpadMotion.PanelMillis) }
                                )
                        }
                    ) {
                        val cover = book.photoPath?.takeIf { it.isNotBlank() }?.let { path ->
                            if (path.startsWith("https://") || path.startsWith("http://")) path
                            else File(path).takeIf { it.exists() }
                        }
                        if (cover != null) {
                            AsyncImage(
                                model = cover,
                                contentDescription = "Capa de ${book.title}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = book.genre.ifBlank { "Livro" },
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 14.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(book.title, style = MaterialTheme.typography.headlineSmall, color = ThemeOnBackground)
                        Text(book.author, style = MaterialTheme.typography.bodyLarge, color = ThemeSecondaryText)
                    }
                    Text(
                        text = when {
                            book.totalQuantity == 0 -> "Sem exemplares"
                            book.availableQuantity <= 0 -> "Esgotado"
                            book.availableQuantity == book.totalQuantity -> "${book.availableQuantity} disponíveis"
                            else -> "${book.availableQuantity} de ${book.totalQuantity} disponíveis"
                        }.replace("1 disponíveis", "1 disponível"),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (book.availableQuantity > 0) StatusAvailableGreenText else StatusOverdueRedText
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Place, contentDescription = null, tint = ThemeSecondaryText, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(listOfNotNull(com.example.map.bookPlaceText(book, shelves, positions), book.year.takeIf { it > 0 }).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = ThemeSecondaryText)
                    }
                    BookSummary(book, viewModel)
                    OutlinedButton(
                        onClick = { onEditBookClick(book) },
                        shape = EducShapes.control,
                        border = BorderStroke(1.dp, ThemeBorder),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) { Text("Editar livro", color = ThemePurplePrimary) }
                    TextButton(
                        onClick = { showBookDetailsDialog = book },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) { Text("Ver histórico e reservas") }
                }
                // Fora da parte que rola: um resumo comprido não pode empurrar o empréstimo para fora da tela.
                if (scroll.canScrollForward) androidx.compose.material3.HorizontalDivider(color = ThemeBorder)
                Button(
                    onClick = { showDialogForLoanBook = book },
                    enabled = book.availableQuantity > 0,
                    shape = EducShapes.control,
                    modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 16.dp).heightIn(min = 50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary)
                ) { Text("Emprestar") }
                }
            }
        }
    }
    }
    }
    }

    showDialogForLoanBook?.let { book -> LendDialog(viewModel, book) { showDialogForLoanBook = null } }

    showBookDetailsDialog?.let { book ->
        BookDetailsDialog(
            book = book,
            viewModel = viewModel,
            onDismiss = { showBookDetailsDialog = null },
            onEdit = {
                onEditBookClick(book)
                showBookDetailsDialog = null
            },
            onLoan = { showDialogForLoanBook = book }
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun BookCard(
    book: BookEntity,
    sharedScope: SharedTransitionScope? = null,
    coverVisible: Boolean = true,
    shelfLocationText: String? = null,
    isOverdue: Boolean = false,
    uniformHeight: Boolean = false,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onLoan: () -> Unit,
    onCardClick: () -> Unit
) {
    var showBookActions by remember(book.id) { mutableStateOf(false) }
    var titleLines by remember(book.title) { mutableStateOf(1) }
    // Sem lugar, o cartão mostra só o ano: o aviso se repetia em cada livro. O detalhe do livro ainda diz.
    val place = shelfLocationText?.takeIf { it.isNotBlank() } ?: book.location.trim().ifEmpty { null }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable(onClickLabel = "Ver detalhes de ${book.title}") { onCardClick() }
            .testTag("book_card_${book.title}"),
        colors = CardDefaults.cardColors(containerColor = LibraryCardSurface),
        border = BorderStroke(0.5.dp, ThemeBorder),
        shape = EducShapes.card
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            // Capa: foto quando existe; senão uma lombada de cor, sempre a mesma para o mesmo livro.
            Box(
                modifier = Modifier
                    .width(92.dp)
                    .height(128.dp)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                androidx.compose.animation.AnimatedVisibility(visible = coverVisible) {
                    val coverModifier = if (sharedScope != null) with(sharedScope) {
                        Modifier.fillMaxSize().sharedElement(
                            rememberSharedContentState(key = "book_cover_${book.id}"),
                            this@AnimatedVisibility,
                            boundsTransform = { _, _ -> androidx.compose.animation.core.tween(com.example.ui.ipad.IpadMotion.PanelMillis) }
                        )
                    } else Modifier.fillMaxSize()
                    val photoModel: Any? = if (!book.photoPath.isNullOrEmpty()) {
                        if (book.photoPath.startsWith("http")) book.photoPath
                        else {
                            val file = File(book.photoPath)
                            if (file.exists()) file else null
                        }
                    } else null
                    if (photoModel != null) {
                        AsyncImage(
                            model = photoModel,
                            contentDescription = book.title,
                            contentScale = ContentScale.Crop,
                            modifier = coverModifier
                        )
                    } else {
                        val tone = remember(book.title, book.author) { bookSpineTone(book.title, book.author) }
                        Box(modifier = coverModifier.background(tone)) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .width(7.dp)
                                    .fillMaxHeight()
                                    .background(Color.Black.copy(alpha = 0.18f))
                            )
                            // O título na capa ajuda a achar o livro; o cartão ao lado já o diz ao leitor de tela.
                            Text(
                                text = book.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 15.dp, end = 6.dp, top = if (isOverdue) 34.dp else 12.dp)
                                    .clearAndSetSemantics {}
                            )
                        }
                    }
                }
                if (isOverdue) {
                    Text(
                        text = "Atrasado",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusOverdueRedText,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(StatusOverdueRedBg)
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                            .semantics { contentDescription = "Possui cópias em atraso" }
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f).heightIn(min = 128.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = ThemeOnBackground,
                        maxLines = 2,
                        onTextLayout = { titleLines = it.lineCount },
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(top = 2.dp)
                    )
                    // O botão tem 40 dp de toque, mas só ocupa a altura do título, para não abrir um vão antes do autor.
                    Box(Modifier.height(24.dp).wrapContentHeight(unbounded = true)) {
                        IconButton(
                            onClick = { showBookActions = true },
                            modifier = Modifier.size(40.dp).offset(x = 8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.MoreVert,
                                contentDescription = "Mais opções para ${book.title}",
                                tint = ThemeSecondaryText
                            )
                        }
                        DropdownMenu(
                            expanded = showBookActions,
                            onDismissRequest = { showBookActions = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Editar livro") },
                                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                onClick = { showBookActions = false; onEdit() }
                            )
                            DropdownMenuItem(
                                text = { Text("Excluir livro") },
                                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                                onClick = { showBookActions = false; onDelete() }
                            )
                        }
                    }
                }

                Text(
                    text = book.author,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ThemeSecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(place, book.year.takeIf { it > 0 }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = ThemeSecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )

                // Na grade, um título de uma linha guarda o espaço da segunda: os cartões vizinhos ficam alinhados.
                if (uniformHeight && titleLines == 1) {
                    Spacer(Modifier.height(with(androidx.compose.ui.platform.LocalDensity.current) { MaterialTheme.typography.titleMedium.lineHeight.toDp() }))
                }
                Spacer(Modifier.weight(1f).heightIn(min = 8.dp))

                // Estado em texto e cor juntos: a cor sozinha não pode carregar a informação.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = when {
                            book.totalQuantity == 0 -> "Sem exemplares"
                            book.availableQuantity <= 0 -> "Esgotado"
                            book.availableQuantity == book.totalQuantity -> "${book.availableQuantity} disponíveis"
                            else -> "${book.availableQuantity} de ${book.totalQuantity} disponíveis"
                        }.replace("1 disponíveis", "1 disponível"),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (book.availableQuantity > 0) StatusAvailableGreenText else StatusOverdueRedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                if (book.availableQuantity > 0) {
                    FilledTonalButton(
                        onClick = onLoan,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = LibrarySage,
                            contentColor = LibraryForestDeep
                        ),
                        shape = EducShapes.control,
                        // Só a largura do texto: na largura toda, o botão + flutuante ficava por cima dele.
                        modifier = Modifier.padding(top = 8.dp).widthIn(min = 132.dp).heightIn(min = 44.dp)
                    ) {
                        Text("Emprestar", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/** Linha do Acervo com o botão Filtros, a contagem e os filtros ligados, cada um com um × para tirar. */
@Composable
internal fun CatalogFilterBar(
    filter: com.example.data.CatalogFilter,
    shown: Int,
    total: Int,
    onOpen: () -> Unit,
    onChange: (com.example.data.CatalogFilter) -> Unit,
    status: String,
    onStatus: (String) -> Unit
) {
    val chips = buildList<Pair<String, com.example.data.CatalogFilter>> {
        filter.audiences.forEach { add(com.example.data.BookAudiences.label(it) to filter.copy(audiences = filter.audiences - it)) }
        filter.genres.forEach { add(it to filter.copy(genres = filter.genres - it)) }
        filter.workTypes.forEach { add(it to filter.copy(workTypes = filter.workTypes - it)) }
        filter.lengths.forEach { add(it.label to filter.copy(lengths = filter.lengths - it)) }
    }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onOpen,
            shape = CircleShape,
            color = if (filter.activeCount > 0) LibrarySage else LibrarySurfaceAlt,
            contentColor = if (filter.activeCount > 0) LibraryForestDeep else LibraryInk,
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
            EducFilterPill(label = option, selected = option == status, onClick = { onStatus(option) })
        }
        if (filter.sort != com.example.data.BookSort.TITLE) {
            Text(
                filter.sort.label,
                style = MaterialTheme.typography.labelLarge,
                color = LibraryMuted
            )
        }
        chips.forEach { (label, without) ->
            Surface(
                onClick = { onChange(without) },
                shape = CircleShape,
                color = LibrarySurfaceAlt,
                contentColor = LibraryInk,
                modifier = Modifier.minimumInteractiveComponentSize().semantics { contentDescription = "Tirar filtro $label" }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge)
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
        if (filter.activeCount > 0) {
            Text(
                "$shown de $total livros",
                style = MaterialTheme.typography.labelLarge,
                color = LibraryMuted,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

/** Painel de filtros do Acervo. As escolhas só valem ao tocar em Mostrar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogFilterDialog(
    initial: com.example.data.CatalogFilter,
    genres: List<String>,
    onDismiss: () -> Unit,
    onApply: (com.example.data.CatalogFilter) -> Unit
) {
    var draft by remember { mutableStateOf(initial) }
    EducDialog(
        onDismiss = onDismiss,
        title = "Filtros",
        subtitle = "Livros sem público definido aparecem em qualquer idade, e livros sem páginas, em qualquer tamanho.",
        actions = {
            TextButton(
                onClick = { draft = com.example.data.CatalogFilter() },
                enabled = draft != com.example.data.CatalogFilter()
            ) { Text("Limpar") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(onClick = { onApply(draft) }, modifier = Modifier.testTag("catalog_filters_apply")) { Text("Mostrar") }
        }
    ) {
        @Composable
        fun <T> section(title: String, options: List<T>, label: (T) -> String, selected: (T) -> Boolean, toggle: (T) -> Unit) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = ThemeSecondaryText, modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { o -> EducFilterPill(label = label(o), selected = selected(o), onClick = { toggle(o) }) }
            }
        }
        section("Público", com.example.data.BookAudiences.all.drop(1), { com.example.data.BookAudiences.label(it) },
            { it in draft.audiences }) { a -> draft = draft.copy(audiences = draft.audiences.toggle(a)) }
        section("Tamanho", com.example.data.BookLength.entries,
            { "${it.label} · " + when (it) {
                com.example.data.BookLength.SHORT -> "até ${com.example.data.BookLength.SHORT_MAX} p."
                com.example.data.BookLength.MEDIUM -> "até ${com.example.data.BookLength.MEDIUM_MAX} p."
                com.example.data.BookLength.LONG -> "mais de ${com.example.data.BookLength.MEDIUM_MAX} p."
            } }, { it in draft.lengths }) { l -> draft = draft.copy(lengths = draft.lengths.toggle(l)) }
        if (genres.isNotEmpty()) {
            section("Gênero", genres, { it }, { it in draft.genres }) { g -> draft = draft.copy(genres = draft.genres.toggle(g)) }
        }
        section("Tipo", com.example.data.BookWorkTypes.all, { it }, { it in draft.workTypes }) { t -> draft = draft.copy(workTypes = draft.workTypes.toggle(t)) }
        section("Ordenar por", com.example.data.BookSort.entries, { it.label }, { it == draft.sort }) { o -> draft = draft.copy(sort = o) }
    }
}

private fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

private val DetailsWidth = 360.dp

/** Nenhum livro para mostrar: diz se é o acervo, a busca ou o filtro, e oferece limpar. */
@Composable
internal fun CatalogEmpty(filtering: Boolean, searching: Boolean, onClear: () -> Unit) = EducEmptyState(
    icon = Icons.AutoMirrored.Outlined.MenuBook,
    title = when {
        searching -> "Nenhum livro encontrado"
        filtering -> "Nenhum livro aqui"
        else -> "Seu acervo está vazio"
    },
    message = when {
        searching -> "Tente outro título ou autor, ou limpe a busca."
        filtering -> "Nenhum livro se encaixa nestes filtros."
        else -> "Toque em + para cadastrar o primeiro."
    },
    actionLabel = if (filtering) "Limpar busca e filtros" else null,
    onAction = if (filtering) onClear else null
)
