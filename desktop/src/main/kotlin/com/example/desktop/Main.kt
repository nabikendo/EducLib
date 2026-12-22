package com.example.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ImportContacts
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.example.data.BackupFormat
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.ShelfEntity
import com.example.data.isBlocked
import com.example.desk.LendForm
import com.example.desk.LendState
import com.example.desk.ReturnForm
import com.example.desk.ReturnState
import com.example.desk.canLend
import com.example.desk.itemsFor
import com.example.map.LibraryMap3DDialog
import com.example.map.describeCell
import com.example.map.formatCellCoordinate
import com.example.desktop.update.AvailableUpdate
import com.example.desktop.update.DesktopUpdateChecker
import com.example.desktop.update.InstallerPlatform
import com.example.desktop.update.JdkUpdateHttp
import com.example.desktop.update.SemVer
import com.example.desktop.update.UpdateCheck
import com.example.map.ShelfCell
import com.example.map.accessibilityForLevel
import com.example.map.describeShelfCell
import com.example.map.findPositionForCell
import com.example.map.locateBook
import com.example.map.shelfContents
import com.example.popup.ShelfBook
import com.example.popup.ShelfSearchResults
import com.example.popup.findOnShelves
import com.example.ui.DeckCard
import com.example.ui.WelcomeDeck
import com.example.ui.isFuzzyMatch
import com.example.ui.theme.StatusBorrowedAmberText
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.Role
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryOutline
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.LibrarySage
import com.example.ui.theme.LibraryTerracotta
import com.example.ui.theme.StatusOverdueRedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.awt.FileDialog
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Pasta de dados: %APPDATA%\EducLib no Windows, $XDG_DATA_HOME/educlib (ou ~/.local/share/educlib) no Linux. */
fun defaultDataDir(): Path {
    val os = System.getProperty("os.name").lowercase()
    val home = System.getProperty("user.home")
    return when {
        os.contains("win") -> Path.of(System.getenv("APPDATA") ?: "$home\\AppData\\Roaming", "EducLib")
        os.contains("mac") -> Path.of(home, "Library", "Application Support", "EducLib")
        else -> Path.of(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share", "educlib")
    }
}

private val EducLibColors = lightColorScheme(
    primary = LibraryForest,
    onPrimary = Color.White,
    primaryContainer = LibrarySage,
    onPrimaryContainer = LibraryForestDeep,
    secondary = LibraryTerracotta,
    secondaryContainer = LibrarySage,
    onSecondaryContainer = LibraryForestDeep,
    background = LibraryPaper,
    surface = Color.White,
    onSurface = LibraryInk,
    onSurfaceVariant = LibraryMuted,
    outline = LibraryOutline,
    error = StatusOverdueRedText
)

private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))
private fun Long.asDate() = dateFormat.format(Date(this))

fun main() {
    val dataDir = defaultDataDir()
    val startup = runCatching { LibraryStore(dataDir.resolve("biblioteca.json")) }
    application {
        val physical = remember { PhysicalKeys() }
        Window(
            onPreviewKeyEvent = { physical.handle(it); false },
            onCloseRequest = ::exitApplication,
            title = "EducLib — Biblioteca Escolar",
            state = rememberWindowState(width = 1280.dp, height = 820.dp)
        ) {
            MaterialTheme(colorScheme = EducLibColors) {
                startup.fold(
                    onSuccess = { DesktopRoot(it, dataDir, physical) },
                    onFailure = { e ->
                        Box(Modifier.fillMaxSize().background(LibraryPaper).padding(32.dp)) {
                            Text("Não foi possível abrir os dados da biblioteca.\n\n${e.message}\n\nPasta: $dataDir", color = LibraryInk)
                        }
                    }
                )
            }
        }
    }
}

private enum class Section(val label: String) { BOOKS("Acervo"), READERS("Leitores"), LOANS("Empréstimos"), SHELVES("Estantes"), SETTINGS("Ajustes") }

/** Mostra a apresentação na primeira abertura e, depois, o app com o que foi ligado nela. */
@Composable
internal fun DesktopRoot(store: LibraryStore, dataDir: Path, physical: PhysicalKeys = remember { PhysicalKeys() }) {
    val prefs = remember { DesktopPreferences(dataDir) }
    if (prefs.welcomeDone) {
        DesktopKeyboardHost(prefs.keyboard, physical) { App(store, dataDir, prefs) }
        return
    }
    val cards = remember {
        listOf(
            DeckCard(
                "atrasos", Icons.Outlined.Schedule, StatusBorrowedAmberText, "Avisar dos atrasos",
                "Ao abrir o EducLib, um aviso diz quantos livros estão atrasados e leva direto a eles.",
                "Ligar aviso", "Aviso ligado", "Não foi possível salvar esta escolha. Tente de novo em Ajustes."
            ),
            DeckCard(
                "copia", Icons.Outlined.Inventory2, LibraryForest, "Guardar uma cópia por dia",
                "A primeira abertura do dia salva a biblioteca na pasta de cópias, com as ${DailyCopies.KEEP} mais recentes. O arquivo não tem senha.",
                "Ligar cópia diária", "Cópia diária ligada", "Não foi possível gravar na pasta de cópias. Confira o espaço e a permissão da pasta."
            ),
            DeckCard(
                "atualizacao", Icons.Outlined.SystemUpdateAlt, LibraryTerracotta, "Procurar versões novas",
                "Ao abrir, o EducLib pergunta ao GitHub se há versão nova. Nada é baixado nem instalado sem você pedir.",
                "Ligar", "Busca ligada", "Não foi possível salvar esta escolha. Tente de novo em Ajustes."
            )
        )
    }
    WelcomeDeck(
        cards = cards,
        onAccept = { card ->
            runCatching {
                when (card.id) {
                    "atrasos" -> prefs.overdueNotice = true
                    "copia" -> {
                        withContext(Dispatchers.IO) { DailyCopies.run(dataDir, store.exportJson()) }
                        prefs.dailyCopy = true
                    }
                    else -> prefs.updateCheck = true
                }
            }.isSuccess
        },
        // Se não der para gravar, a apresentação volta na próxima vez, mas o app abre mesmo assim.
        onFinished = { runCatching { prefs.welcomeDone = true } }
    )
}

@Composable
fun App(store: LibraryStore, dataDir: Path, prefs: DesktopPreferences) {
    val data by store.data.collectAsState()
    var section by remember { mutableStateOf(Section.BOOKS) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var mapBookId by remember { mutableStateOf<Int?>(null) }
    var showMap by remember { mutableStateOf(false) }
    var openOverdue by remember { mutableStateOf(false) }

    /** Executa uma ação da loja e mostra o erro (regra de negócio ou disco) sem derrubar o app. */
    fun act(success: String? = null, block: () -> Unit) {
        val message = try {
            block(); success
        } catch (e: StoreException) {
            e.message
        } catch (e: Exception) {
            "Erro: ${e.message ?: e.javaClass.simpleName}"
        }
        if (message != null) scope.launch { snackbar.showSnackbar(message) }
    }

    LaunchedEffect(Unit) {
        if (prefs.dailyCopy) {
            val failed = withContext(Dispatchers.IO) { runCatching { DailyCopies.run(dataDir, store.exportJson()) }.isFailure }
            if (failed) snackbar.showSnackbar("A cópia de hoje não foi salva. Confira o espaço em disco.", withDismissAction = true)
        }
        if (prefs.overdueNotice) {
            val now = System.currentTimeMillis()
            val late = store.data.value.loans.count { it.returnDate == null && it.dueDate < now }
            if (late > 0) {
                val answer = snackbar.showSnackbar(
                    if (late == 1) "1 empréstimo está atrasado." else "$late empréstimos estão atrasados.",
                    actionLabel = "Ver", duration = SnackbarDuration.Long
                )
                if (answer == SnackbarResult.ActionPerformed) { openOverdue = true; section = Section.LOANS }
            }
        }
        if (prefs.updateCheck) {
            val result = withContext(Dispatchers.IO) {
                runCatching { DesktopUpdateChecker(JdkUpdateHttp(), SemVer.parse(AppVersion.NAME)!!, InstallerPlatform.current()).check() }.getOrNull()
            }
            if (result is UpdateCheck.Available) {
                val answer = snackbar.showSnackbar("A versão ${result.update.version} está disponível.", actionLabel = "Ver", duration = SnackbarDuration.Long)
                if (answer == SnackbarResult.ActionPerformed) section = Section.SETTINGS
            }
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = LibraryPaper) { padding ->
        Row(Modifier.fillMaxSize().padding(padding)) {
            NavigationRail(containerColor = Color.White) {
                Spacer(Modifier.height(12.dp))
                Text("EducLib", fontWeight = FontWeight.Bold, color = LibraryForestDeep, modifier = Modifier.padding(8.dp))
                Section.entries.forEach { s ->
                    NavigationRailItem(
                        selected = section == s,
                        onClick = { section = s; openOverdue = false },
                        label = { Text(s.label) },
                        icon = {
                            Icon(
                                when (s) {
                                    Section.BOOKS -> Icons.AutoMirrored.Outlined.LibraryBooks
                                    Section.READERS -> Icons.Outlined.People
                                    Section.LOANS -> Icons.Outlined.ImportContacts
                                    Section.SHELVES -> Icons.Outlined.ViewModule
                                    Section.SETTINGS -> Icons.Outlined.Settings
                                },
                                contentDescription = null
                            )
                        }
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxSize().padding(24.dp)) {
                when (section) {
                    Section.BOOKS -> BooksScreen(data, store, ::act, onShowOnMap = { mapBookId = it; showMap = true })
                    Section.READERS -> ReadersScreen(data, store, ::act)
                    Section.LOANS -> LoansScreen(data, store, ::act, startOverdue = openOverdue)
                    Section.SHELVES -> ShelvesScreen(data, store, ::act, onOpenMap = { mapBookId = null; showMap = true })
                    Section.SETTINGS -> SettingsScreen(store, dataDir, ::act, prefs)
                }
            }
        }
    }

    if (showMap) {
        LibraryMap3DDialog(
            shelves = data.shelves,
            positions = data.positions,
            books = data.books,
            initialBookId = mapBookId,
            onSaveShelf = { shelf -> act("Medidas salvas.") { store.saveShelf(shelf) } },
            onScanRequest = null,
            onDismiss = { showMap = false }
        )
    }
}

private typealias Act = (String?, () -> Unit) -> Unit

@Composable
private fun ScreenHeader(title: String, subtitle: String, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LibraryInk)
            Text(subtitle, color = LibraryMuted, fontSize = 13.sp)
        }
        action?.invoke()
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
    placeholder = { Text(placeholder) },
    singleLine = true,
    modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
)

@Composable
private fun RowCard(content: @Composable () -> Unit) = Card(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    colors = CardDefaults.cardColors(containerColor = Color.White),
    border = BorderStroke(1.dp, LibraryOutline.copy(alpha = 0.35f))
) { Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { content() } }

// ==================================================================== Acervo

@Composable
private fun BooksScreen(data: LibraryData, store: LibraryStore, act: Act, onShowOnMap: (Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<BookEntity?>(null) }
    var lending by remember { mutableStateOf<BookEntity?>(null) }
    var deleting by remember { mutableStateOf<BookEntity?>(null) }
    var labeling by remember { mutableStateOf<BookEntity?>(null) }
    var printingAll by remember { mutableStateOf(false) }
    val positionsById = remember(data.positions) { data.positions.associateBy { it.id } }
    val shelvesById = remember(data.shelves) { data.shelves.associateBy { it.id } }
    val filtered = remember(query, data.books) {
        data.books.filter { query.isBlank() || isFuzzyMatch(query, it.title) || isFuzzyMatch(query, it.author) || it.isbn.contains(query.trim()) }
            .sortedBy { it.title.lowercase() }
    }

    Column {
        ScreenHeader("Acervo", "${data.books.size} títulos · ${data.books.sumOf { it.availableQuantity }} exemplares disponíveis") {
            if (filtered.isNotEmpty()) OutlinedButton(onClick = { printingAll = true }, modifier = Modifier.padding(end = 8.dp)) { Text("Imprimir etiquetas") }
            Button(onClick = { editing = BookEntity(title = "", author = "", genre = "", year = 0, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1) }) {
                Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text("Novo livro")
            }
        }
        SearchField(query, { query = it }, "Buscar por título, autor ou ISBN")
        Spacer(Modifier.height(12.dp))
        if (filtered.isEmpty()) Text(if (data.books.isEmpty()) "Nenhum livro cadastrado. Cadastre o primeiro ou importe um backup do celular em Ajustes." else "Nada encontrado.", color = LibraryMuted)
        LazyColumn {
            items(filtered, key = { it.id }) { book ->
                val loc = locateBook(book, positionsById)
                RowCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(book.title, fontWeight = FontWeight.SemiBold, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(book.author, book.genre.takeIf { it.isNotBlank() }, book.year.takeIf { it > 0 }?.toString(), book.isbn.takeIf { it.isNotBlank() }?.let { "ISBN $it" }).joinToString(" · "),
                                fontSize = 12.sp, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                loc?.let { "${shelvesById[it.shelfId]?.name ?: "Estante"} · ${describeCell(it.cell)}" } ?: book.location.ifBlank { "Sem posição na estante" },
                                fontSize = 12.sp, color = LibraryForestDeep
                            )
                        }
                        Text(
                            "${book.availableQuantity}/${book.totalQuantity} disponíveis",
                            fontSize = 12.sp,
                            color = if (book.availableQuantity == 0) StatusOverdueRedText else LibraryMuted,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        TextButton(onClick = { lending = book }, enabled = book.availableQuantity > 0) { Text("Emprestar") }
                        IconButton(onClick = { labeling = book }) { Icon(Icons.Outlined.QrCode2, contentDescription = "Etiqueta") }
                        IconButton(onClick = { onShowOnMap(book.id) }) { Icon(Icons.Outlined.ViewInAr, contentDescription = "Ver no mapa 3D") }
                        IconButton(onClick = { editing = book }) { Icon(Icons.Outlined.Edit, contentDescription = "Editar") }
                        IconButton(onClick = { deleting = book }) { Icon(Icons.Outlined.Delete, contentDescription = "Excluir") }
                    }
                }
            }
        }
    }

    editing?.let { book -> BookEditor(book, data, store, act) { editing = null } }
    labeling?.let { LabelDialog(it) { labeling = null } }
    if (printingAll) PrintAllDialog(com.example.print.SheetKind.LABELS, emptyList(), filtered) { printingAll = false }
    lending?.let { book -> LendDialog(book, data, store, act) { lending = null } }
    deleting?.let { book ->
        ConfirmDialog(
            title = "Excluir “${book.title}”?",
            text = "O histórico de empréstimos devolvidos é mantido e as reservas deste livro são removidas. Livros com exemplares emprestados não podem ser excluídos.",
            confirm = "Excluir",
            onConfirm = { act("Livro excluído.") { store.deleteBook(book.id) }; deleting = null },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun BookEditor(book: BookEntity, data: LibraryData, store: LibraryStore, act: Act, onClose: () -> Unit) {
    var title by remember { mutableStateOf(book.title) }
    var author by remember { mutableStateOf(book.author) }
    var isbn by remember { mutableStateOf(book.isbn) }
    var genre by remember { mutableStateOf(book.genre) }
    var year by remember { mutableStateOf(if (book.year > 0) book.year.toString() else "") }
    var location by remember { mutableStateOf(book.location) }
    var total by remember { mutableStateOf(book.totalQuantity.toString()) }
    var positionId by remember { mutableStateOf(book.posicaoEstanteId) }
    var positionMenu by remember { mutableStateOf(false) }
    val shelvesById = data.shelves.associateBy { it.id }
    fun positionLabel(id: Int?) = data.positions.firstOrNull { it.id == id }?.let { "${shelvesById[it.shelfId]?.name ?: "Estante"} — ${it.coordinate}" } ?: "Sem posição"

    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.padding(bottom = LocalKeyboardSpace.current),
        title = { Text(if (book.id == 0) "Novo livro" else "Editar livro") },
        text = {
            Column(Modifier.widthIn(min = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Título") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(author, { author = it }, label = { Text("Autoria") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(isbn, { isbn = it.filter { c -> c.isDigit() || c == 'X' || c == 'x' || c == '-' } }, label = { Text("ISBN") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(year, { year = it.filter(Char::isDigit).take(4) }, label = { Text("Ano") }, singleLine = true, modifier = Modifier.weight(0.5f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(genre, { genre = it }, label = { Text("Gênero") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(total, { total = it.filter(Char::isDigit).take(4) }, label = { Text("Exemplares") }, singleLine = true, modifier = Modifier.weight(0.5f))
                }
                OutlinedTextField(location, { location = it }, label = { Text("Localização (texto livre)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Box {
                    OutlinedButton(onClick = { positionMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Posição na estante: ${positionLabel(positionId)}") }
                    DropdownMenu(expanded = positionMenu, onDismissRequest = { positionMenu = false }) {
                        DropdownMenuItem(text = { Text("Sem posição") }, onClick = { positionId = null; positionMenu = false })
                        data.positions.sortedWith(compareBy({ shelvesById[it.shelfId]?.name }, { it.coordinate })).forEach { p ->
                            DropdownMenuItem(text = { Text(positionLabel(p.id)) }, onClick = { positionId = p.id; positionMenu = false })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                act(if (book.id == 0) "Livro cadastrado." else "Livro atualizado.") {
                    val newTotal = total.toIntOrNull() ?: throw StoreException("Informe a quantidade de exemplares.")
                    val available = if (book.id == 0) newTotal else store.availableFor(book.id, newTotal)
                    store.saveBook(
                        book.copy(
                            title = title, author = author, isbn = isbn.trim(), genre = genre.trim(),
                            year = year.toIntOrNull() ?: 0, location = location.trim(),
                            totalQuantity = newTotal, availableQuantity = available, posicaoEstanteId = positionId
                        )
                    )
                    onClose()
                }
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}

@Composable
private fun LendDialog(book: BookEntity?, data: LibraryData, store: LibraryStore, act: Act, onClose: () -> Unit) {
    val state = remember { LendState(book) }
    var problem by remember { mutableStateOf<String?>(null) }
    val borrower = state.borrower(data.borrowers)
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.padding(bottom = LocalKeyboardSpace.current),
        title = { Text("Emprestar") },
        text = {
            Column(Modifier.width(500.dp).verticalScroll(rememberScrollState())) {
                LendForm(state, data.borrowers, data.books, data.loans, store.studentLoanDays, store.teacherLoanDays)
                problem?.let { Text(it, color = StatusOverdueRedText, modifier = Modifier.padding(top = 12.dp)) }
            }
        },
        confirmButton = {
            Button(enabled = state.canLend(data.borrowers, data.books, data.loans), onClick = {
                val items = state.itemsFor(borrower!!)
                try {
                    store.lendAll(items, borrower.id)
                    act(if (items.size == 1) "Empréstimo registrado. Boa leitura!" else "${items.size} empréstimos registrados. Boa leitura!") {}
                    onClose()
                } catch (e: StoreException) { problem = e.message }
            }) { Text(if (state.items.size > 1) "Emprestar ${state.items.size} livros" else "Emprestar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}

@Composable
private fun ReturnDialog(data: LibraryData, store: LibraryStore, act: Act, onClose: () -> Unit) {
    val state = remember { ReturnState() }
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.padding(bottom = LocalKeyboardSpace.current),
        title = { Text("Devolver") },
        text = {
            Column(Modifier.width(500.dp).verticalScroll(rememberScrollState())) {
                ReturnForm(state, data.borrowers, data.loans)
                problem?.let { Text(it, color = StatusOverdueRedText, modifier = Modifier.padding(top = 12.dp)) }
            }
        },
        confirmButton = {
            Button(enabled = state.chosen.isNotEmpty(), onClick = {
                val ids = state.chosen.map { it.id }
                try {
                    store.returnAll(ids)
                    act(if (ids.size == 1) "Devolução registrada." else "${ids.size} devoluções registradas.") {}
                    onClose()
                } catch (e: StoreException) { problem = e.message }
            }) { Text(if (state.chosen.size > 1) "Devolver ${state.chosen.size} livros" else "Devolver") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}

// ==================================================================== Leitores

@Composable
private fun ReadersScreen(data: LibraryData, store: LibraryStore, act: Act) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<BorrowerEntity?>(null) }
    var deleting by remember { mutableStateOf<BorrowerEntity?>(null) }
    var card by remember { mutableStateOf<BorrowerEntity?>(null) }
    var printingAll by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val filtered = data.borrowers.filter { query.isBlank() || isFuzzyMatch(query, it.name) || isFuzzyMatch(query, it.classRoom) }.sortedBy { it.name.lowercase() }
    Column {
        ScreenHeader("Leitores", "${data.borrowers.size} cadastrados") {
            if (filtered.isNotEmpty()) OutlinedButton(onClick = { printingAll = true }, modifier = Modifier.padding(end = 8.dp)) { Text("Imprimir carteirinhas") }
            Button(onClick = { editing = BorrowerEntity(name = "", type = "Aluno", identifier = "") }) { Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text("Novo leitor") }
        }
        SearchField(query, { query = it }, "Buscar por nome ou turma")
        Spacer(Modifier.height(12.dp))
        LazyColumn {
            items(filtered, key = { it.id }) { b ->
                val active = data.loans.count { it.borrowerName == b.name && it.returnDate == null }
                RowCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(b.name, fontWeight = FontWeight.SemiBold, color = LibraryInk)
                            Text(
                                listOf(b.type, b.classRoom.ifBlank { b.identifier }, b.phone).filter { it.isNotBlank() }.joinToString(" · ") +
                                    " · $active empréstimo(s) ativo(s)",
                                fontSize = 12.sp, color = LibraryMuted
                            )
                            if (b.isBlocked(now)) Text("Bloqueado por atraso até ${b.blockedUntil!!.asDate()}", fontSize = 12.sp, color = StatusOverdueRedText)
                        }
                        if (b.isBlocked(now)) TextButton(onClick = { act("Bloqueio removido.") { store.clearBlock(b.id) } }) { Text("Desbloquear") }
                        IconButton(onClick = { card = b }) { Icon(Icons.Outlined.QrCode2, contentDescription = "Carteirinha") }
                        IconButton(onClick = { editing = b }) { Icon(Icons.Outlined.Edit, contentDescription = "Editar") }
                        IconButton(onClick = { deleting = b }) { Icon(Icons.Outlined.Delete, contentDescription = "Excluir") }
                    }
                }
            }
        }
    }
    card?.let { TicketDialog(it) { card = null } }
    if (printingAll) PrintAllDialog(com.example.print.SheetKind.TICKETS, filtered, emptyList()) { printingAll = false }
    editing?.let { b -> ReaderEditor(b, store, act) { editing = null } }
    deleting?.let { b ->
        ConfirmDialog("Excluir ${b.name}?", "O histórico de empréstimos é mantido.", "Excluir",
            onConfirm = { act("Leitor excluído.") { store.deleteBorrower(b.id) }; deleting = null }, onDismiss = { deleting = null })
    }
}

@Composable
private fun ReaderEditor(borrower: BorrowerEntity, store: LibraryStore, act: Act, onClose: () -> Unit) {
    var name by remember { mutableStateOf(borrower.name) }
    var type by remember { mutableStateOf(borrower.type.ifBlank { "Aluno" }) }
    var classRoom by remember { mutableStateOf(borrower.classRoom) }
    var identifier by remember { mutableStateOf(borrower.identifier) }
    var phone by remember { mutableStateOf(borrower.phone) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (borrower.id == 0) "Novo leitor" else "Editar leitor") },
        text = {
            Column(Modifier.widthIn(min = 400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    listOf("Aluno", "Professor").forEach { t ->
                        RadioButton(selected = type == t, onClick = { type = t }); Text(t, Modifier.padding(end = 16.dp))
                    }
                }
                OutlinedTextField(classRoom, { classRoom = it }, label = { Text("Turma") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(identifier, { identifier = it }, label = { Text(if (type == "Aluno") "Matrícula" else "Matéria") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it }, label = { Text("Telefone (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                act("Leitor salvo.") {
                    store.saveBorrower(borrower.copy(name = name, type = type, classRoom = classRoom.trim(), identifier = identifier.trim(), phone = phone.trim()))
                    onClose()
                }
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}

// ==================================================================== Empréstimos

private enum class LoanFilter(val label: String) { ACTIVE("Ativos"), OVERDUE("Atrasados"), HISTORY("Histórico") }

@Composable
private fun LoansScreen(data: LibraryData, store: LibraryStore, act: Act, startOverdue: Boolean = false) {
    var filter by remember(startOverdue) { mutableStateOf(if (startOverdue) LoanFilter.OVERDUE else LoanFilter.ACTIVE) }
    var query by remember { mutableStateOf("") }
    var returning by remember { mutableStateOf<LoanEntity?>(null) }
    var lending by remember { mutableStateOf(false) }
    var receiving by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val loans = data.loans.filter {
        when (filter) {
            LoanFilter.ACTIVE -> it.returnDate == null
            LoanFilter.OVERDUE -> it.returnDate == null && now > it.dueDate
            LoanFilter.HISTORY -> it.returnDate != null
        }
    }.filter { query.isBlank() || isFuzzyMatch(query, it.bookTitle) || isFuzzyMatch(query, it.borrowerName) }
        .sortedBy { if (filter == LoanFilter.HISTORY) -(it.returnDate ?: 0) else it.dueDate }
    val overdueCount = data.loans.count { it.returnDate == null && now > it.dueDate }

    Column {
        ScreenHeader("Empréstimos", "${data.loans.count { it.returnDate == null }} ativos · $overdueCount atrasados · prazo ${store.studentLoanDays} dias (alunos) e ${store.teacherLoanDays} (professores)") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { receiving = true }, enabled = data.loans.any { it.returnDate == null }) { Text("Devolver") }
                Button(onClick = { lending = true }) { Text("Emprestar") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LoanFilter.entries.forEach { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) }) }
            Spacer(Modifier.width(12.dp))
            SearchField(query, { query = it }, "Buscar por livro ou leitor")
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn {
            items(loans, key = { it.id }) { loan ->
                val late = loan.returnDate == null && now > loan.dueDate
                RowCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(loan.bookTitle + if (loan.quantity > 1) " (${loan.quantity} exemplares)" else "", fontWeight = FontWeight.SemiBold, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${loan.borrowerName} · ${loan.borrowerClass}", fontSize = 12.sp, color = LibraryMuted)
                            Text(
                                if (loan.returnDate != null) "Emprestado em ${loan.loanDate.asDate()} · devolvido em ${loan.returnDate.asDate()}"
                                else "Emprestado em ${loan.loanDate.asDate()} · devolver até ${loan.dueDate.asDate()}" + if (late) " · ATRASADO" else "",
                                fontSize = 12.sp,
                                color = if (late) StatusOverdueRedText else LibraryMuted,
                                fontWeight = if (late) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                        if (loan.returnDate == null) {
                            TextButton(onClick = { act("Prazo renovado por 7 dias.") { store.renewLoan(loan.id) } }) { Text("Renovar") }
                            Button(onClick = { if (loan.quantity > 1) returning = loan else act("Devolução registrada.") { store.returnLoan(loan.id) } }) { Text("Devolver") }
                        }
                    }
                }
            }
        }
    }

    if (lending) LendDialog(null, data, store, act) { lending = false }
    if (receiving) ReturnDialog(data, store, act) { receiving = false }
    returning?.let { loan ->
        var qty by remember(loan.id) { mutableStateOf(loan.quantity.toString()) }
        AlertDialog(
            onDismissRequest = { returning = null },
            title = { Text("Devolver “${loan.bookTitle}”") },
            text = { OutlinedTextField(qty, { qty = it.filter(Char::isDigit).take(3) }, label = { Text("Quantos exemplares? (de ${loan.quantity})") }, singleLine = true) },
            confirmButton = { Button(onClick = { act("Devolução registrada.") { store.returnLoan(loan.id, qty.toIntOrNull() ?: loan.quantity) }; returning = null }) { Text("Devolver") } },
            dismissButton = { TextButton(onClick = { returning = null }) { Text("Cancelar") } }
        )
    }
}

// ==================================================================== Estantes

@Composable
private fun ShelvesScreen(data: LibraryData, store: LibraryStore, act: Act, onOpenMap: () -> Unit) {
    var newShelf by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<ShelfEntity?>(null) }
    var query by remember { mutableStateOf("") }
    var foundId by remember { mutableStateOf<Int?>(null) }
    var openShelfId by remember { mutableStateOf<Int?>(null) }
    var openCell by remember { mutableStateOf<Pair<ShelfEntity, ShelfCell>?>(null) }
    val sorted = remember(data.shelves) { data.shelves.sortedBy { it.name.lowercase() } }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        ScreenHeader("Estantes", "${data.shelves.size} estantes · ${data.positions.size} posições") {
            Button(onClick = onOpenMap, enabled = data.shelves.isNotEmpty()) { Icon(Icons.Outlined.ViewInAr, null); Spacer(Modifier.width(6.dp)); Text("Mapa 3D") }
        }
        if (sorted.isNotEmpty()) {
            SearchField(query, { query = it; foundId = null }, "Onde está o livro?")
            if (query.trim().length >= 2 && foundId == null) {
                val results = remember(query, data) { findOnShelves(query, sorted, data.positions, data.books) }
                if (results.isEmpty()) Text("Nenhum livro com esse título ou autor.", color = LibraryMuted, modifier = Modifier.padding(12.dp))
                else RowCard { ShelfSearchResults(results, onPick = { foundId = it.book.id; openShelfId = it.shelf.id }) }
            }
            ShelfBook(
                shelves = sorted, positions = data.positions, books = data.books, shelfId = openShelfId ?: sorted.first().id, foundId = foundId,
                onShelfChange = { openShelfId = it }, onCellClick = { shelf, cell -> openShelfId = shelf.id; openCell = shelf to cell },
                modifier = Modifier.padding(vertical = 16.dp)
            )
        }
        Text("A medição com realidade aumentada é feita no app Android. Aqui você pode digitar as medidas no mapa 3D (toque na estante → Medidas).", fontSize = 12.sp, color = LibraryMuted)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(newShelf, { newShelf = it }, label = { Text("Nova estante") }, singleLine = true, modifier = Modifier.width(320.dp))
            Spacer(Modifier.width(8.dp))
            Button(enabled = newShelf.isNotBlank(), onClick = { act("Estante criada.") { store.saveShelf(ShelfEntity(name = newShelf)); newShelf = "" } }) { Text("Criar") }
        }
        Spacer(Modifier.height(12.dp))
        sorted.forEach { shelf ->
            val positions = data.positions.filter { it.shelfId == shelf.id }.sortedBy { it.coordinate }
            var level by remember(shelf.id) { mutableStateOf("") }
            var column by remember(shelf.id) { mutableStateOf("") }
            RowCard {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(shelf.name, fontWeight = FontWeight.Bold, color = LibraryInk)
                            Text("${shelf.levelCount} prateleiras · ${shelf.columnCount} coluna(s) · " + if (shelf.mapX == null) "sem posição na planta" else "posicionada na planta (${if (shelf.layoutSource == "ar") "RA" else "manual"})", fontSize = 12.sp, color = LibraryMuted)
                        }
                        IconButton(onClick = { deleting = shelf }) { Icon(Icons.Outlined.Delete, contentDescription = "Excluir estante") }
                    }
                    positions.forEach { p ->
                        val books = data.books.filter { it.posicaoEstanteId == p.id }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp)) {
                            Text("• ${p.coordinate}", modifier = Modifier.weight(1f), color = LibraryInk, fontSize = 13.sp)
                            Text(if (books.isEmpty()) "vazia" else books.joinToString { it.title }, fontSize = 12.sp, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(2f))
                            IconButton(onClick = { act("Posição removida; livros desvinculados.") { store.deletePosition(p.id) } }) { Icon(Icons.Outlined.Delete, contentDescription = "Excluir posição", modifier = Modifier.size(18.dp)) }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 6.dp), color = LibraryOutline.copy(alpha = 0.2f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(level, { level = it.filter(Char::isDigit).take(2) }, label = { Text("Prateleira nº") }, singleLine = true, modifier = Modifier.width(140.dp))
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(column, { column = it.filter(Char::isDigit).take(2) }, label = { Text("Coluna nº") }, singleLine = true, modifier = Modifier.width(140.dp))
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(enabled = level.toIntOrNull() != null, onClick = {
                            val l = level.toInt(); val c = column.toIntOrNull()
                            act("Posição criada.") {
                                // Amplia a grade da estante para a célula aparecer certa no mapa 3D.
                                shelf.expandedToFit(l, c).let { grown -> if (grown != shelf) store.saveShelf(grown) }
                                store.addPosition(shelf.id, formatCellCoordinate(l, c, maxOf(shelf.columnCount, c ?: 1)), accessibilityLevel = 2)
                                level = ""; column = ""
                            }
                        }) { Text("Adicionar posição") }
                    }
                }
            }
        }
    }
    openCell?.let { (shelf, cell) -> CellDialog(shelf, cell, data, store, act) { openCell = null } }
    deleting?.let { s ->
        ConfirmDialog("Excluir “${s.name}”?", "As posições desta estante serão removidas e os livros ficarão sem posição (o cadastro dos livros é mantido).", "Excluir",
            onConfirm = { act("Estante excluída.") { store.deleteShelf(s.id) }; deleting = null }, onDismiss = { deleting = null })
    }
}

/** O que está guardado numa prateleira, com como colocar e tirar livros dali. */
@Composable
private fun CellDialog(shelf: ShelfEntity, cell: ShelfCell, data: LibraryData, store: LibraryStore, act: Act, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val here = shelfContents(shelf, data.positions, data.books).byCell[cell].orEmpty()
    val found = if (query.trim().length < 2) emptyList() else data.books.filter { b -> here.none { it.id == b.id } && (isFuzzyMatch(query, b.title) || isFuzzyMatch(query, b.author)) }.take(5)
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.padding(bottom = LocalKeyboardSpace.current),
        title = { Text("${shelf.name} · ${describeShelfCell(cell, shelf.columnCount)}") },
        text = {
            Column(Modifier.widthIn(min = 420.dp).verticalScroll(rememberScrollState())) {
                if (here.isEmpty()) Text("Nenhum livro aqui ainda.", color = LibraryMuted)
                here.forEach { b ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(b.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { act("“${b.title}” ficou sem lugar marcado.") { store.placeBook(b.id, null) } }) { Text("Tirar") }
                    }
                }
                Spacer(Modifier.height(12.dp))
                SearchField(query, { query = it }, "Colocar um livro aqui")
                found.forEach { b ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(b.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = {
                            act("“${b.title}” guardado aqui.") {
                                val position = findPositionForCell(data.positions, shelf, cell)?.id
                                    ?: store.addPosition(shelf.id, formatCellCoordinate(cell.level, cell.column, shelf.columnCount), accessibilityForLevel(shelf, cell.level))
                                store.placeBook(b.id, position)
                            }
                            query = ""
                        }) { Text("Colocar") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Fechar") } }
    )
}

// ==================================================================== Backup e configurações

@Composable
private fun SettingsScreen(store: LibraryStore, dataDir: Path, act: Act, prefs: DesktopPreferences) {
    var pending by remember { mutableStateOf<Pair<File, com.example.data.BackupPayload>?>(null) }
    var student by remember { mutableStateOf(store.studentLoanDays.toString()) }
    var teacher by remember { mutableStateOf(store.teacherLoanDays.toString()) }
    Column(Modifier.verticalScroll(rememberScrollState()).widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("Ajustes", "Os dados ficam só neste computador, em $dataDir")
        RowCard {
            Column {
                Text("Ao abrir o EducLib", fontWeight = FontWeight.Bold)
                PreferenceRow("Avisar dos atrasos", null, prefs.overdueNotice) { act(null) { prefs.overdueNotice = it } }
                PreferenceRow("Guardar uma cópia por dia", "Em ${DailyCopies.folder(dataDir)}", prefs.dailyCopy) { act(null) { prefs.dailyCopy = it } }
                PreferenceRow("Procurar versões novas", null, prefs.updateCheck) { act(null) { prefs.updateCheck = it } }
                TextButton(onClick = { act(null) { prefs.welcomeDone = false } }) { Text("Rever apresentação") }
            }
        }
        UpdateCard(dataDir)
        RowCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Teclado na tela", fontWeight = FontWeight.Bold)
                Text("Para computadores com toque. As teclas também afundam quando você digita no teclado de verdade.", fontSize = 13.sp, color = LibraryMuted)
                com.example.keyboard.KeyboardThemePicker(prefs.keyboard) { choice -> act(null) { prefs.keyboard = choice } }
            }
        }
        RowCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Trocar dados com o celular", fontWeight = FontWeight.Bold)
                Text(
                    "No app Android, exporte o backup JSON e copie o arquivo para este computador; depois use Importar. " +
                        "Para levar os dados daqui para o celular, use Exportar e restaure o arquivo no app Android. " +
                        "A importação substitui todos os dados atuais. Fotos não são transferidas pelo JSON.",
                    fontSize = 13.sp, color = LibraryMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val file = chooseFile(save = true, suggested = "educlib-backup-${SimpleDateFormat("yyyy-MM-dd").format(Date())}.json") ?: return@Button
                        act("Backup exportado para ${file.name}.") { Files.writeString(file.toPath(), store.exportJson()) }
                    }) { Text("Exportar backup") }
                    OutlinedButton(onClick = {
                        val file = chooseFile(save = true, suggested = "educlib-atrasos-${SimpleDateFormat("yyyy-MM-dd").format(Date())}.csv") ?: return@OutlinedButton
                        act("Relatório de atrasos salvo em ${file.name}.") { Files.writeString(file.toPath(), store.overdueLoansCsv()) }
                    }) { Text("Relatório de atrasos (CSV)") }
                    OutlinedButton(onClick = {
                        val file = chooseFile(save = false) ?: return@OutlinedButton
                        act(null) {
                            if (file.length() > BackupFormat.MAX_BACKUP_BYTES) throw StoreException("O arquivo é maior que 10 MB.")
                            val payload = BackupFormat.fromJson(file.readText()) ?: throw StoreException("O arquivo não é um backup JSON do EducLib.")
                            BackupFormat.validate(payload)?.let { throw StoreException(it) }
                            pending = file to payload
                        }
                    }) { Text("Importar backup") }
                }
            }
        }
        RowCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Prazos de empréstimo (dias)", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(student, { student = it.filter(Char::isDigit).take(3) }, label = { Text("Alunos") }, singleLine = true, modifier = Modifier.width(140.dp))
                    OutlinedTextField(teacher, { teacher = it.filter(Char::isDigit).take(3) }, label = { Text("Professores") }, singleLine = true, modifier = Modifier.width(140.dp))
                    Button(onClick = { act("Prazos salvos.") { store.setLoanDays(student.toLongOrNull() ?: 0, teacher.toLongOrNull() ?: 0) } }) { Text("Salvar") }
                }
            }
        }
        Text("EducLib é software livre sob a licença GPL-3.0-or-later.", fontSize = 12.sp, color = LibraryMuted)
    }

    pending?.let { (file, payload) ->
        val preview = BackupFormat.preview(payload)
        ConfirmDialog(
            title = "Importar ${file.name}?",
            text = "O backup tem ${preview.bookCount} livros, ${preview.borrowerCount} leitores, ${preview.loanCount} empréstimos e ${preview.shelfCount} estantes" +
                (preview.createdAt?.let { ", criado em ${it.asDate()}" } ?: "") +
                ". Todos os dados atuais deste computador serão substituídos. Exporte um backup antes, se quiser guardar os atuais." +
                if (preview.isLegacy) " (Backup antigo: só livros e empréstimos serão substituídos.)" else "",
            confirm = "Substituir dados",
            onConfirm = { act("Backup importado.") { store.importBackup(payload) }; pending = null },
            onDismiss = { pending = null }
        )
    }
}

@Composable
private fun PreferenceRow(title: String, note: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (note != null) Text(note, fontSize = 12.sp, color = LibraryMuted)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

private fun chooseFile(save: Boolean, suggested: String? = null): File? {
    val dialog = FileDialog(null as java.awt.Frame?, if (save) "Exportar backup do EducLib" else "Importar backup do EducLib", if (save) FileDialog.SAVE else FileDialog.LOAD)
    if (suggested != null) dialog.file = suggested
    if (!save) dialog.setFilenameFilter { _, name -> name.endsWith(".json", ignoreCase = true) }
    dialog.isVisible = true
    val name = dialog.file ?: return null
    return File(dialog.directory, name)
}

/**
 * Verifica releases de desktop no GitHub. Baixa o instalador só com o SHA-256 conferido e
 * deixa a instalação para o usuário; nada é executado sem ele clicar.
 */
@Composable
private fun UpdateCard(dataDir: Path) {
    val scope = rememberCoroutineScope()
    val checker = remember {
        DesktopUpdateChecker(JdkUpdateHttp(), SemVer.parse(AppVersion.NAME)!!, InstallerPlatform.current())
    }
    var status by remember { mutableStateOf("Versão instalada: ${AppVersion.NAME}.") }
    var update by remember { mutableStateOf<AvailableUpdate?>(null) }
    var installer by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    RowCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Atualização", fontWeight = FontWeight.Bold)
            Text(status, fontSize = 13.sp, color = LibraryMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, onClick = {
                    busy = true
                    status = "Verificando atualizações..."
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { checker.check() }
                        busy = false
                        when (result) {
                            is UpdateCheck.UpToDate -> {
                                update = null
                                status = "Você já tem a versão mais recente (${AppVersion.NAME})."
                            }
                            is UpdateCheck.Available -> {
                                update = result.update
                                installer = null
                                status = "Versão ${result.update.version} disponível."
                            }
                            is UpdateCheck.Failed -> status = result.reason
                        }
                    }
                }) { Text("Verificar atualização") }
                update?.let { available ->
                    Button(enabled = !busy, onClick = {
                        busy = true
                        status = "Baixando e conferindo o instalador..."
                        scope.launch {
                            val result = runCatching {
                                withContext(Dispatchers.IO) { checker.download(available, dataDir.resolve("atualizacoes")) }
                            }
                            busy = false
                            result.onSuccess { path ->
                                installer = path.toFile()
                                status = "Instalador ${available.version} baixado e conferido em ${path.toFile().parentFile.path}."
                            }.onFailure { e ->
                                status = "Não foi possível concluir a atualização: ${e.message ?: "erro desconhecido"}"
                            }
                        }
                    }) { Text("Baixar e conferir") }
                }
                installer?.let { file ->
                    OutlinedButton(onClick = {
                        status = runCatching { Desktop.getDesktop().open(file); "Instalador aberto. Siga as instruções na tela." }
                            .getOrElse { "Abra manualmente: ${file.path}" }
                    }) { Text("Abrir instalador") }
                }
            }
        }
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = { Button(onClick = onConfirm) { Text(confirm) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
)
