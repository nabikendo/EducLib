package com.example.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBackIos
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.map.ShelfCell
import com.example.map.ShelfContents
import com.example.map.accessibilityForLevel
import com.example.map.accessibilityLabel
import com.example.map.cellOf
import com.example.map.describeShelfCell
import com.example.map.eyeLevelSuggestions
import com.example.map.findPositionForCell
import com.example.map.formatCellCoordinate
import com.example.map.shelfContents
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryOutline
import com.example.ui.theme.LibrarySage
import com.example.ui.theme.LibrarySurface
import com.example.ui.theme.LibrarySurfaceAlt
import com.example.ui.theme.StatusOverdueRedText

/**
 * Estantes: onde cada livro fica na biblioteca. A estante é desenhada como ela é — prateleiras de
 * baixo para cima, colunas da esquerda para a direita — e tocar numa prateleira mostra o que está
 * guardada ali e deixa colocar ou tirar livros. É esta posição que o mapa 3D usa para achar o livro.
 */
@Composable
fun ShelvesScreen(viewModel: LibraryViewModel, onEditBook: (BookEntity) -> Unit = {}, onBack: () -> Unit) {
    val context = LocalContext.current
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val positions by viewModel.positions.collectAsStateWithLifecycle()
    val books by viewModel.allBooks.collectAsStateWithLifecycle()

    var selectedShelfId by rememberSaveable { mutableStateOf<Int?>(null) }
    var showNewShelf by rememberSaveable { mutableStateOf(false) }
    var shelfPendingDelete by remember { mutableStateOf<ShelfEntity?>(null) }
    var openCell by remember { mutableStateOf<ShelfCell?>(null) }
    var showMap by rememberSaveable { mutableStateOf(false) }
    var showRoom by rememberSaveable { mutableStateOf(false) }
    var showAuto by remember { mutableStateOf(false) }
    val art = com.example.room.rememberCoverArt { book, height -> loadShelfCover(context, book, height) }
    var query by rememberSaveable { mutableStateOf("") }
    var foundId by rememberSaveable { mutableStateOf<Int?>(null) }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    val shelf = shelves.firstOrNull { it.id == selectedShelfId } ?: shelves.firstOrNull()
    BackHandler(enabled = true) { onBack() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val split = maxWidth >= 840.dp
        val compact = maxWidth < 600.dp
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBackIos,
                        contentDescription = "Voltar ao acervo",
                        tint = LibraryForest,
                        modifier = Modifier.size(18.dp)
                    )
                }
                ScreenHeader(
                title = "Estantes",
                subtitle = when {
                    shelves.isEmpty() -> "Nenhuma estante"
                    shelves.size == 1 -> "1 estante"
                    else -> "${shelves.size} estantes"
                },
                trailing = {
                    IconButton(onClick = { showMap = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.ViewInAr, contentDescription = "Ver o mapa 3D", tint = LibraryMuted)
                    }
                    if (compact) {
                        // No celular o botão vira só o ícone, para o título não ficar cortado.
                        IconButton(
                            onClick = { showNewShelf = true },
                            modifier = Modifier.size(48.dp).testTag("add_shelf_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "Nova estante", tint = LibraryForest)
                        }
                    } else {
                        Button(
                            onClick = { showNewShelf = true },
                            shape = EducShapes.control,
                            colors = ButtonDefaults.buttonColors(containerColor = LibraryForest),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("add_shelf_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Nova estante")
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            )
            }

            if (shelves.isEmpty()) {
                EducEmptyState(
                    icon = Icons.Outlined.GridView,
                    title = "Nenhuma estante",
                    message = if (books.isEmpty()) "Cadastre as estantes da sua biblioteca para marcar em que prateleira cada livro fica. O mapa 3D usa essa marcação para achar o livro."
                    else "O EducLib pode montar as estantes pelas categorias dos livros. Se preferir cadastrar uma por uma, use Nova estante, no alto.",
                    actionLabel = if (books.isEmpty()) "Nova estante" else "Montar por categoria",
                    onAction = { if (books.isEmpty()) showNewShelf = true else showAuto = true }
                )
            } else if (shelf != null) {
                val contents = remember(shelf, positions, books) { shelfContents(shelf, positions, books) }
                val results = remember(query, shelves, positions, books) { com.example.popup.findOnShelves(query, shelves, positions, books) }
                val book: @Composable () -> Unit = {
                    Column(Modifier.fillMaxWidth()) {
                        EntryCard(Icons.Outlined.MeetingRoom, "Sala virtual", "Veja a biblioteca inteira, com as capas nas estantes.", Modifier.testTag("open_virtual_room")) { showRoom = true }
                        if (books.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            EntryCard(Icons.Outlined.AutoAwesomeMotion, "Estantes por categoria", com.example.map.autoShelvesInvite(shelves, positions, books), Modifier.testTag("open_auto_shelves")) { showAuto = true }
                        }
                        Spacer(Modifier.height(12.dp))
                        EducSearchField(
                            value = query, onValueChange = { query = it; foundId = null }, placeholder = "Onde está o livro?",
                            modifier = Modifier.testTag("shelf_search")
                        )
                        if (query.trim().length >= 2 && foundId == null) {
                            if (results.isEmpty()) Text("Nenhum livro com esse título ou autor.", style = MaterialTheme.typography.bodyMedium, color = LibraryMuted, modifier = Modifier.padding(12.dp))
                            else Surface(shape = EducShapes.card, color = LibraryCardSurface, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                com.example.popup.ShelfSearchResults(results, onPick = { place ->
                                    keyboard?.hide()
                                    foundId = place.book.id
                                    selectedShelfId = place.shelf.id
                                })
                            }
                        }
                        com.example.popup.ShelfBook(
                            shelves = shelves, positions = positions, books = books, shelfId = shelf.id, foundId = foundId,
                            onShelfChange = { selectedShelfId = it },
                            onCellClick = { opened, cell -> selectedShelfId = opened.id; openCell = cell },
                            art = art,
                            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
                        )
                    }
                }
                if (split) {
                    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        ShelfList(
                            shelves = shelves,
                            positions = positions,
                            books = books,
                            selectedId = shelf.id,
                            onSelect = { selectedShelfId = it },
                            modifier = Modifier.width(260.dp).fillMaxHeight()
                        )
                        ShelfDetail(
                            shelf = shelf,
                            contents = contents,
                            header = book,
                            onCellClick = { openCell = it },
                            onResize = { viewModel.updateShelfLayout(it) },
                            onDelete = { shelfPendingDelete = shelf },
                            art = art,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        ShelfChips(
                            shelves = shelves,
                            selectedId = shelf.id,
                            onSelect = { selectedShelfId = it }
                        )
                        Spacer(Modifier.height(14.dp))
                        ShelfDetail(
                            shelf = shelf,
                            contents = contents,
                            header = book,
                            onCellClick = { openCell = it },
                            onResize = { viewModel.updateShelfLayout(it) },
                            onDelete = { shelfPendingDelete = shelf },
                            art = art,
                            scrollable = false,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(96.dp))
                    }
                }
            }
        }
    }

    if (showNewShelf) {
        NewShelfDialog(
            onDismiss = { showNewShelf = false },
            onCreate = { name, levels, columns ->
                viewModel.addShelf(name, levels, columns)
                showNewShelf = false
                Toast.makeText(context, "Estante criada.", Toast.LENGTH_SHORT).show()
            }
        )
    }

    shelfPendingDelete?.let { target ->
        val affected = remember(target, positions, books) {
            val ids = positions.filter { it.shelfId == target.id }.map { it.id }.toSet()
            books.count { it.posicaoEstanteId in ids }
        }
        EducDialog(
            onDismiss = { shelfPendingDelete = null },
            title = "Excluir “${target.name}”?",
            maxWidth = 440.dp,
            actions = {
                TextButton(onClick = { shelfPendingDelete = null }) { Text("Cancelar", color = LibraryMuted) }
                Button(
                    onClick = {
                        viewModel.deleteShelf(target)
                        if (selectedShelfId == target.id) selectedShelfId = null
                        shelfPendingDelete = null
                        Toast.makeText(context, "Estante excluída.", Toast.LENGTH_SHORT).show()
                    },
                    shape = EducShapes.control,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusOverdueRedText)
                ) { Text("Excluir") }
            }
        ) {
            Text(
                if (affected > 0) {
                    "$affected ${if (affected == 1) "livro fica" else "livros ficam"} sem posição marcada. Os livros continuam no acervo. Esta ação não pode ser desfeita."
                } else {
                    "A estante não tem livros marcados. Esta ação não pode ser desfeita."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = LibraryInk
            )
        }
    }

    val cell = openCell
    if (cell != null && shelf != null) {
        CellBooksDialog(
            shelf = shelf,
            cell = cell,
            positions = positions,
            books = books,
            viewModel = viewModel,
            onDismiss = { openCell = null }
        )
    }

    if (showRoom && shelves.isNotEmpty()) VirtualRoom(viewModel, onEditBook = { showRoom = false; onEditBook(it) }, onDismiss = { showRoom = false })

    if (showAuto) {
        val records by viewModel.records.collectAsStateWithLifecycle()
        com.example.map.AutoShelvesDialog(
            shelves, positions, books, records,
            com.example.map.AutoShelvesActions(
                onBuild = { plan, done -> viewModel.buildShelves(context, plan, done) }, onPdf = { name, pdf -> sharePdf(context, name, pdf) }, onOpenRoom = { showAuto = false; showRoom = true }
            ),
            onDismiss = { showAuto = false }
        )
    }

    if (showMap) {
        com.example.map.LibraryMap3DDialog(
            shelves = shelves,
            positions = positions,
            books = books,
            onSaveShelf = { viewModel.updateShelfLayout(it) },
            onDismiss = { showMap = false }
        )
    }
}

/** A entrada de uma tela cheia: a sala virtual ou a montagem por categoria. */
@Composable
private fun EntryCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = EducShapes.card, color = LibrarySage, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = LibraryForestDeep, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = LibraryForestDeep)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = LibraryForestDeep)
            }
        }
    }
}

@Composable
private fun ShelfList(
    shelves: List<ShelfEntity>,
    positions: List<ShelfPositionEntity>,
    books: List<BookEntity>,
    selectedId: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        shelves.forEach { item ->
            val count = remember(item, positions, books) { shelfContents(item, positions, books).bookCount }
            Surface(
                onClick = { onSelect(item.id) },
                shape = EducShapes.card,
                color = if (item.id == selectedId) LibrarySage else LibraryCardSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (item.id == selectedId) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (item.id == selectedId) LibraryForestDeep else LibraryInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${item.levelCount} ${if (item.levelCount == 1) "prateleira" else "prateleiras"} · ${if (count == 1) "1 livro" else "$count livros"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LibraryMuted
                    )
                }
            }
        }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun ShelfChips(shelves: List<ShelfEntity>, selectedId: Int, onSelect: (Int) -> Unit) {
    EducFilterRow(
        options = shelves.map { it.id.toString() },
        selected = selectedId.toString(),
        onSelect = { onSelect(it.toInt()) },
        labelFor = { id -> shelves.firstOrNull { it.id.toString() == id }?.name ?: id }
    )
}

/** Desenho da estante: a prateleira de cima fica em cima, como na estante de verdade. */
@Composable
private fun ShelfDetail(
    shelf: ShelfEntity,
    contents: ShelfContents,
    header: @Composable () -> Unit,
    onCellClick: (ShelfCell) -> Unit,
    onResize: (ShelfEntity) -> Unit,
    onDelete: () -> Unit,
    art: com.example.room.CoverArt,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true
) {
    val suggestions = remember(shelf, contents) { eyeLevelSuggestions(shelf, contents) }
    val base = if (scrollable) modifier.verticalScroll(rememberScrollState()) else modifier
    Column(modifier = base, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        header()
        FormSectionTitle("Prateleiras de ${shelf.name}")

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (level in shelf.levelCount downTo 1) {
                val access = accessibilityForLevel(shelf, level)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.width(76.dp)) {
                        Text("Prat. $level", style = MaterialTheme.typography.labelLarge, color = LibraryInk)
                        Text(accessibilityLabel(access), style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 2)
                    }
                    for (column in 1..shelf.columnCount.coerceAtLeast(1)) {
                        val cell = ShelfCell(level, column)
                        val here = contents.byCell[cell].orEmpty()
                        CellBox(
                            cell = cell,
                            books = here,
                            art = art,
                            highlighted = access == 3,
                            onClick = { onCellClick(cell) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        SizeStepper(
            label = "Prateleiras",
            value = shelf.levelCount,
            range = 1..ShelfEntity.MAX_LEVELS,
            onChange = { onResize(shelf.copy(levelCount = it)) }
        )
        SizeStepper(
            label = "Colunas",
            value = shelf.columnCount.coerceAtLeast(1),
            range = 1..8,
            onChange = { onResize(shelf.copy(columnCount = it)) }
        )

        if (suggestions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FormSectionTitle("Sugestões de arrumação")
                suggestions.forEach { s ->
                    EducNotice(
                        text = "“${s.book.title}” sai bastante (${s.book.useFrequency} ${if (s.book.useFrequency == 1) "empréstimo" else "empréstimos"}) e está em ${describeShelfCell(s.from, shelf.columnCount).lowercase()}, difícil de alcançar. Fica melhor em ${describeShelfCell(s.to, shelf.columnCount).lowercase()}, na altura dos olhos."
                    )
                }
            }
        }

        if (contents.elsewhere.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FormSectionTitle("Fora da grade")
                contents.elsewhere.forEach { (position, here) ->
                    Text(
                        "${position.coordinate}: ${here.joinToString { it.title }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LibraryMuted
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onDelete,
            shape = EducShapes.control,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Icon(Icons.Outlined.Delete, contentDescription = null, tint = StatusOverdueRedText, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Excluir estante", color = StatusOverdueRedText)
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun CellBox(
    cell: ShelfCell,
    books: List<BookEntity>,
    art: com.example.room.CoverArt,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = if (books.isEmpty()) "vazia" else books.joinToString(" · ") { it.title }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (books.isEmpty()) LibrarySurfaceAlt.copy(alpha = 0.55f) else LibrarySurface,
        modifier = modifier
            .heightIn(min = 64.dp)
            .border(
                width = if (highlighted) 1.5.dp else 1.dp,
                color = if (highlighted) LibraryForest.copy(alpha = 0.55f) else LibraryOutline,
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("cell_${cell.level}_${cell.column}")
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (books.isEmpty()) "Vazia" else "${books.size} ${if (books.size == 1) "livro" else "livros"}",
                style = MaterialTheme.typography.labelLarge,
                color = if (books.isEmpty()) LibraryMuted else LibraryForestDeep
            )
            if (books.isNotEmpty()) {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    // As capas que cabem numa fileira; o número acima diz quantos livros são ao todo.
                    val fit = ((maxWidth + 4.dp) / 34.dp).toInt().coerceAtLeast(1)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { books.take(fit).forEach { com.example.room.CoverThumb(art, it, Modifier.width(30.dp)) } }
                }
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = LibraryMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SizeStepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, modifier = Modifier.weight(1f))
        IconButton(
            onClick = { if (value > range.first) onChange(value - 1) },
            enabled = value > range.first,
            modifier = Modifier.size(44.dp)
        ) { Icon(Icons.Outlined.Remove, contentDescription = "Menos $label", tint = LibraryForest) }
        Text(
            value.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = LibraryInk,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(40.dp)
        )
        IconButton(
            onClick = { if (value < range.last) onChange(value + 1) },
            enabled = value < range.last,
            modifier = Modifier.size(44.dp)
        ) { Icon(Icons.Outlined.Add, contentDescription = "Mais $label", tint = LibraryForest) }
    }
}

@Composable
private fun NewShelfDialog(onDismiss: () -> Unit, onCreate: (String, Int, Int) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var levels by rememberSaveable { mutableStateOf(5) }
    var columns by rememberSaveable { mutableStateOf(1) }
    EducDialog(
        onDismiss = onDismiss,
        title = "Nova estante",
        subtitle = "O nome é o que você usa para falar dela no dia a dia.",
        maxWidth = 460.dp,
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = LibraryMuted) }
            Button(
                onClick = { onCreate(name.trim(), levels, columns) },
                enabled = name.isNotBlank(),
                shape = EducShapes.control,
                colors = ButtonDefaults.buttonColors(containerColor = LibraryForest),
                modifier = Modifier.heightIn(min = 48.dp).testTag("save_shelf_button")
            ) { Text("Criar") }
        }
    ) {
        EducField(
            label = "Nome",
            value = name,
            onValueChange = { name = it },
            placeholder = "Ex.: Estante infantil",
            container = com.example.ui.theme.LibraryPaper,
            modifier = Modifier.testTag("shelf_name_input")
        )
        SizeStepper("Prateleiras", levels, 1..ShelfEntity.MAX_LEVELS) { levels = it }
        SizeStepper("Colunas", columns, 1..8) { columns = it }
        Text(
            "A prateleira 1 é a de baixo e a coluna 1 é a da esquerda, olhando de frente. Dá para mudar depois.",
            style = MaterialTheme.typography.bodySmall,
            color = LibraryMuted
        )
    }
}

/** O que está guardado numa prateleira, e de onde se coloca ou tira livro dela. */
@Composable
internal fun CellBooksDialog(
    shelf: ShelfEntity,
    cell: ShelfCell,
    positions: List<ShelfPositionEntity>,
    books: List<BookEntity>,
    viewModel: LibraryViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val position = remember(positions, shelf, cell) { findPositionForCell(positions, shelf, cell) }
    val here = remember(books, position) { books.filter { position != null && it.posicaoEstanteId == position.id }.sortedBy { it.title.lowercase() } }
    val candidates = remember(books, query, position) {
        books.filter { book ->
            (position == null || book.posicaoEstanteId != position.id) &&
                (query.isBlank() || book.title.contains(query, true) || book.author.contains(query, true))
        }.sortedBy { it.title.lowercase() }.take(30)
    }

    EducDialog(
        onDismiss = onDismiss,
        title = describeShelfCell(cell, shelf.columnCount),
        subtitle = "${shelf.name} · ${accessibilityLabel(accessibilityForLevel(shelf, cell.level))}",
        actions = { TextButton(onClick = onDismiss) { Text("Fechar", color = LibraryMuted) } }
    ) {
        if (here.isEmpty()) {
            Text("Nenhum livro marcado nesta prateleira.", style = MaterialTheme.typography.bodyLarge, color = LibraryMuted)
        } else {
            FormSectionTitle("Aqui")
            here.forEach { book ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(book.title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(book.author, style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1)
                    }
                    TextButton(onClick = { viewModel.associateBookToPosition(book, null) }) {
                        Text("Tirar", color = StatusOverdueRedText)
                    }
                }
            }
        }

        FormSectionTitle("Colocar um livro aqui")
        EducSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = "Título ou autor",
            modifier = Modifier.testTag("cell_book_search")
        )
        candidates.forEach { book ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        viewModel.placeBookOnCell(book, shelf, cell.level, cell.column)
                        Toast.makeText(context, "“${book.title}” marcado nesta prateleira.", Toast.LENGTH_SHORT).show()
                    }
                    .padding(vertical = 10.dp, horizontal = 4.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(book.title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(book.author, style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1)
                }
                Icon(Icons.Outlined.Add, contentDescription = "Colocar aqui", tint = LibraryForest, modifier = Modifier.size(20.dp))
            }
        }
        if (candidates.isEmpty()) {
            Text("Nenhum livro encontrado.", style = MaterialTheme.typography.bodyMedium, color = LibraryMuted)
        }
    }
}
