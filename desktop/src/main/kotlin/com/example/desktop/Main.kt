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
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.ImportContacts
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.example.data.BackupFormat
import com.example.data.conflictLines
import com.example.data.isOverdue
import com.example.data.summaryLines
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.borrowerIn
import com.example.data.renewalRefusal
import com.example.data.renewedDueDate
import com.example.data.LoanEntity
import com.example.data.ShelfEntity
import com.example.data.isBlocked
import com.example.data.isOf
import com.example.notice.OverdueGroup
import com.example.notice.overdueGroupFor
import com.example.notice.overdueGroups
import com.example.desk.LendForm
import com.example.network.BulkSearch
import com.example.network.BulkResult
import com.example.network.findCover
import com.example.print.justLent
import com.example.desk.LendState
import com.example.desk.ReturnForm
import com.example.desk.ReturnState
import com.example.desk.canLend
import com.example.desk.itemsFor
import com.example.glass.GlassState
import com.example.glass.glassSource
import com.example.glass.rememberGlassState
import com.example.map.LibraryMap3DDialog
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import com.example.map.describeCell
import com.example.map.formatCellCoordinate
import com.example.desktop.update.AvailableUpdate
import com.example.desktop.update.DesktopUpdateChecker
import com.example.desktop.update.InstallerPlatform
import com.example.desktop.update.JdkUpdateHttp
import com.example.desktop.update.SemVer
import com.example.desktop.update.UpdateCheck
import com.example.map.ShelfCell
import com.example.map.describeShelfCell
import com.example.map.locateBook
import com.example.map.shelfContents
import com.example.popup.ShelfBook
import com.example.popup.ShelfSearchResults
import com.example.popup.findOnShelves
import com.example.catalog.CatalogData
import com.example.catalog.CatalogHost
import com.example.catalog.CatalogView
import com.example.tools.InventoryView
import com.example.tools.SchoolCalendarView
import com.example.tools.WriteOffDialog
import com.example.tools.WriteOffsView
import com.example.tools.ReadingHistoryView
import com.example.tools.ReportsView
import com.example.tools.TeacherPanelView
import com.example.tools.StudentImportForm
import com.example.tools.confirmLabel
import com.example.tools.rememberStudentImportState
import com.example.data.SheetData
import com.example.data.SpreadsheetException
import com.example.data.SpreadsheetReader
import com.example.ui.DeckCard
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Checklist
import com.example.ui.WelcomeDeck
import com.example.ui.isFuzzyMatch
import com.example.ui.theme.EducSwitch
import com.example.ui.theme.StatusBorrowedAmberText
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.Role
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryOutline
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.LibrarySage
import com.example.ui.theme.LibrarySurface
import com.example.ui.theme.LibraryTerracotta
import com.example.ui.theme.StatusOverdueRedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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

private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))
private fun Long.asDate() = dateFormat.format(Date(this))

fun main() {
    val dataDir = defaultDataDir()
    val dataFile = dataDir.resolve("biblioteca.json")
    fun open() = runCatching { LibraryStore(dataFile) }
    val first = open()
    application {
        var startup by remember { mutableStateOf(first) }
        val physical = remember { PhysicalKeys() }
        val windowState = rememberWindowState(width = 1280.dp, height = 820.dp)
        Window(
            onPreviewKeyEvent = { physical.handle(it); false },
            onCloseRequest = ::exitApplication,
            title = "EducLib — Biblioteca Escolar",
            state = windowState
        ) {
            val prefs = remember { DesktopPreferences(dataDir) }
            // O modo balcão ocupa a tela inteira e, na saída, a janela volta a ser como estava.
            var before by remember { mutableStateOf(WindowPlacement.Floating) }
            LaunchedEffect(prefs.deskMode) {
                if (prefs.deskMode) { before = windowState.placement; windowState.placement = WindowPlacement.Fullscreen }
                else if (windowState.placement == WindowPlacement.Fullscreen) windowState.placement = before
            }
            DesktopTheme(prefs) {
                startup.fold(
                    onSuccess = { DesktopRoot(it, dataDir, physical, prefs) },
                    onFailure = { e ->
                        // Só quando o arquivo está danificado: sem a chave ou com uma versão antiga do app, voltar atrás não resolve.
                        val earlier = remember(e) { if (e is DamagedDataException) DataRecovery.find(dataFile) else null }
                        StartupProblem(e, dataDir, earlier) { version ->
                            startup = runCatching { DataRecovery.restore(dataFile, version) }.fold({ open() }, { Result.failure(it) })
                        }
                    }
                )
            }
        }
    }
}

private enum class Section(val label: String) { BOOKS("Acervo"), READERS("Leitores"), LOANS("Empréstimos"), SHELVES("Estantes"), REPORTS("Relatórios"), INVENTORY("Inventário"), WRITE_OFFS("Baixas"), SETTINGS("Ajustes") }

/** Mostra a apresentação na primeira abertura e, depois, o app com o que foi ligado nela. */
@Composable
internal fun DesktopRoot(store: LibraryStore, dataDir: Path, physical: PhysicalKeys = remember { PhysicalKeys() }, prefs: DesktopPreferences = remember { DesktopPreferences(dataDir) }) {
    remember(store) { runCatching { prefs.moveInventory { old -> if (store.data.value.inventory == null) store.setInventory(null, old) } } }
    LaunchedEffect(store) { withContext(Dispatchers.IO) { runCatching { store.sealOldPhotos() } } }
    // Aqui, e não na tela: a consulta continua no ar com o programa no modo balcão.
    val catalog = remember(store) { CatalogHost({ store.data.value.let { CatalogData(it.books, it.loans, it.shelves, it.positions) } }) }
    DisposableEffect(catalog) { onDispose { catalog.close() } }
    if (prefs.welcomeDone) {
        DesktopKeyboardHost(prefs.keyboard, physical) { if (prefs.deskMode) DesktopDeskMode(store, dataDir, prefs) else App(store, dataDir, prefs, catalog) }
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
                "A primeira abertura do dia salva a biblioteca na pasta de cópias, com as ${DailyCopies.KEEP} mais recentes. A cópia fica cifrada e só abre no EducLib deste computador.",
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
                        withContext(Dispatchers.IO) { DailyCopies.run(dataDir, store.sealedCopy()) }
                        prefs.dailyCopy = true
                    }
                    else -> prefs.updateCheck = true
                }
            }.isSuccess
        },
        // Se não der para gravar, a apresentação volta na próxima vez, mas o app abre mesmo assim.
        // Quem acabou de instalar não tem "novidades" a ver: a versão já fica marcada como vista.
        onFinished = { runCatching { prefs.lastSeenNews = AppVersion.NAME; prefs.welcomeDone = true } }
    )
}

@Composable
fun App(store: LibraryStore, dataDir: Path, prefs: DesktopPreferences, catalog: CatalogHost) {
    val data by store.data.collectAsState()
    var section by remember { mutableStateOf(Section.BOOKS) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var mapBookId by remember { mutableStateOf<Int?>(null) }
    var showMap by remember { mutableStateOf(false) }
    var openOverdue by remember { mutableStateOf(false) }
    var openingDesk by remember { mutableStateOf(false) }
    if (openingDesk) DeskStartDialog(prefs) { openingDesk = false }
    // Na primeira abertura depois de instalar uma versão nova, mostra uma vez o que mudou.
    var news by remember { mutableStateOf(DesktopNews.pending(prefs)) }
    if (news.isNotEmpty()) NewsDialog(news) {
        runCatching { prefs.lastSeenNews = AppVersion.NAME }
        news = emptyList()
    }

    /** Executa uma ação da loja e mostra o erro (regra de negócio ou disco) sem derrubar o app. */
    fun act(success: String? = null, block: () -> Unit) {
        val message = try {
            block(); success
        } catch (e: StoreException) {
            e.message
        } catch (e: com.example.data.BackupTooBigException) {
            e.message
        } catch (e: Exception) {
            "Erro: ${e.message ?: e.javaClass.simpleName}"
        }
        if (message != null) scope.launch { snackbar.showSnackbar(message) }
    }

    /** Mostra o botão "Desfazer" para algo que acabou de ser feito. */
    fun offerUndo(done: com.example.tools.UndoStep) {
        scope.launch {
            // Com o aviso de reserva aberto por cima, o tempo do "Desfazer" só começa quando ele fecha.
            store.reached.first { it.isEmpty() }
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(done.message, actionLabel = "Desfazer", duration = if (done.big) SnackbarDuration.Long else SnackbarDuration.Short) == SnackbarResult.ActionPerformed)
                act(null) { if (!store.undo(done)) throw StoreException("Não deu para desfazer: a biblioteca mudou depois disso.") }
        }
    }

    /** Executa uma ação que pode ser desfeita. */
    fun undoable(message: String, block: () -> Unit) {
        var step: com.example.tools.UndoStep? = null
        act(null) { step = store.undoable(message, action = block) }
        step?.let(::offerUndo)
    }

    val withUndo: Undoable = ::undoable

    LaunchedEffect(Unit) {
        if (prefs.dailyCopy) {
            val failed = withContext(Dispatchers.IO) { runCatching { DailyCopies.run(dataDir, store.sealedCopy()) }.isFailure }
            if (failed) snackbar.showSnackbar("A cópia de hoje não foi salva. Confira o espaço em disco.", withDismissAction = true)
        }
        if (prefs.overdueNotice) {
            val now = System.currentTimeMillis()
            val late = store.data.value.loans.count { it.isOverdue(now) }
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

    ReadyReservationsPrompt(data, store, ::act)

    // Aqui, e não na tela do acervo: trocar de tela não pode parar a busca.
    val covers = remember {
        BulkSearch<BookEntity>(scope, { it.id }) { book ->
            withContext(Dispatchers.IO) {
                val answer = findCover(book) { DesktopCovers.download(it) }
                if (answer.cover?.let { store.fillCover(book.id, it) } == true) BulkResult.Saved else BulkResult.NotFound(answer.bases)
            }
        }
    }

    val glass = rememberGlassState()
    Box(Modifier.fillMaxSize().background(LibraryPaper)) {
        // O conteúdo passa por baixo da barra lateral, que é vidro; a margem deixa o texto livre dela.
        Box(Modifier.fillMaxSize().glassSource(glass).background(LibraryPaper).padding(start = 224.dp, end = 24.dp, top = 24.dp)) {
                when (section) {
                    Section.BOOKS -> BooksScreen(data, store, prefs, ::act, ::undoable, catalog, covers, onShowOnMap = { mapBookId = it; showMap = true })
                    Section.READERS -> ReadersScreen(data, store, prefs, ::act, ::undoable)
                    Section.LOANS -> LoansScreen(data, store, prefs, ::act, ::undoable, startOverdue = openOverdue, onOpenDesk = { openingDesk = true })
                    Section.SHELVES -> ShelvesScreen(data, store, prefs, ::act, ::offerUndo, onOpenMap = { mapBookId = null; showMap = true })
                    Section.REPORTS -> ToolScreen("Relatórios", "Leitura por turma, livros e leitores") { ReportsView(
                        data.loans, data.borrowers, { name, csv -> saveCsv(name, csv, ::act) },
                        onExportPdf = { name, pdf -> savePdf(name, pdf, ::act) }, terms = prefs.terms, onTermsChange = { t -> act(null) { prefs.terms = t } },
                        records = data.records, onGoal = { room, year, books -> act(null) { store.editRecords { r, now -> r.withGoal(room, year, books, now) } } }
                    ) }
                    Section.INVENTORY -> ToolScreen("Inventário", "Use um leitor de código de barras USB ou digite o ISBN") { InventoryView(
                        data.books, data.shelves, data.positions, data.inventory, { next -> act(null) { store.setInventory(data.inventory, next) } },
                        onExport = { name, csv -> saveCsv(name, csv, ::act) }, onExportPdf = { name, pdf -> savePdf(name, pdf, ::act) }
                    ) }
                    Section.WRITE_OFFS -> ToolScreen("Baixas", "Livros perdidos, danificados e doados") { WriteOffsView(
                        data.records, data.books,
                        onWriteOff = { w, done -> done(withUndo.orRefusal("Baixa registrada.") { store.writeOff(w.bookId, w.copies, w.reason, w.note) }) },
                        onRecover = { w, done -> done(withUndo.orRefusal("“${w.title}” voltou ao acervo.") { store.recoverWriteOff(w.uid) }) },
                        onExport = { name, csv -> saveCsv(name, csv, ::act) }
                    ) }
                    Section.SETTINGS -> SettingsScreen(store, dataDir, ::act, prefs, onOpenDesk = { openingDesk = true })
                }
        }
        Sidebar(glass, section, Modifier.align(Alignment.CenterStart).padding(14.dp)) { section = it; openOverdue = false }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(start = 210.dp, bottom = 18.dp)) { notice ->
            Row(Modifier.widthIn(max = 620.dp).glass(glass, androidx.compose.foundation.shape.CircleShape).padding(start = 22.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(notice.visuals.message, color = LibraryInk, modifier = Modifier.weight(1f, fill = false).padding(vertical = 8.dp))
                notice.visuals.actionLabel?.let { TextButton(onClick = { notice.performAction() }) { Text(it, fontWeight = FontWeight.SemiBold) } } ?: Spacer(Modifier.width(12.dp))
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

/** Grava a etiqueta onde a pessoa escolher; false se ela desistiu. */
private fun saveLabel(name: String, content: ByteArray, act: Act): Boolean {
    var saved = false
    savePdf(name, content, act, "Etiqueta salva em") { saved = true }
    return saved
}

@Composable
private fun Sidebar(glass: GlassState, section: Section, modifier: Modifier, onSelect: (Section) -> Unit) {
    val step = 46.dp
    val y by androidx.compose.animation.core.animateDpAsState(step * section.ordinal, androidx.compose.animation.core.spring(0.72f, 420f), label = "item atual")
    Column(modifier.width(192.dp).fillMaxHeight().glass(glass, RoundedCornerShape(26.dp)).padding(horizontal = 10.dp, vertical = 18.dp)) {
        Text("EducLib", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = LibraryInk, modifier = Modifier.padding(start = 12.dp, bottom = 16.dp))
        Box {
            Box(Modifier.offset(y = y).fillMaxWidth().height(42.dp).background(LibraryInk.copy(alpha = 0.09f), RoundedCornerShape(15.dp)))
            Column {
                Section.entries.forEach { s ->
                    val on = s == section
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 4.dp).height(42.dp).clip(RoundedCornerShape(15.dp)).selectable(on, role = Role.Tab) { onSelect(s) }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                                when (s) {
                                    Section.BOOKS -> Icons.AutoMirrored.Outlined.LibraryBooks
                                    Section.READERS -> Icons.Outlined.People
                                    Section.LOANS -> Icons.Outlined.ImportContacts
                                    Section.SHELVES -> Icons.Outlined.ViewModule
                                    Section.REPORTS -> Icons.Outlined.BarChart
                                    Section.INVENTORY -> Icons.Outlined.Checklist
                                    Section.WRITE_OFFS -> Icons.Outlined.RemoveCircleOutline
                                    Section.SETTINGS -> Icons.Outlined.Settings
                                },
                            contentDescription = null, tint = if (on) LibraryForest else LibraryInk, modifier = Modifier.size(20.dp)
                        )
                        Text(s.label, color = if (on) LibraryForestDeep else LibraryInk, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, modifier = Modifier.padding(start = 11.dp))
                    }
                }
            }
        }
    }
}

private typealias Act = (String?, () -> Unit) -> Unit
private typealias Undoable = (String, () -> Unit) -> Unit

/** Faz a ação com "Desfazer" e devolve o motivo da recusa, para a janela aberta mostrar nela mesma; null se deu certo. */
private fun Undoable.orRefusal(message: String, block: () -> Unit): String? {
    var refusal: String? = null
    this(message) { try { block() } catch (e: StoreException) { refusal = e.message } }
    return refusal
}

@Composable
private fun ToolScreen(title: String, subtitle: String, content: @Composable () -> Unit) = Column(Modifier.verticalScroll(rememberScrollState()).widthIn(max = 820.dp)) {
    ScreenHeader(title, subtitle)
    content()
    Spacer(Modifier.height(24.dp))
}

private fun saveCsv(name: String, content: String, act: Act) {
    val file = chooseFile(save = true, suggested = name) ?: return
    act("Planilha salva em ${file.name}.") { Files.writeString(file.toPath(), content) }
}

/** A pessoa escolhe a pasta e o nome; o PDF não é gravado em nenhum outro lugar. */
private fun savePdf(name: String, content: ByteArray, act: Act, done: String = "Relatório salvo em", onSaved: () -> Unit = {}) {
    val chosen = chooseFile(save = true, suggested = name) ?: return
    val file = if (chosen.name.endsWith(".pdf", ignoreCase = true)) chosen else File(chosen.parentFile, chosen.name + ".pdf")
    act("$done ${file.name}.") { Files.write(file.toPath(), content); onSaved() }
}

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
internal fun RowCard(content: @Composable () -> Unit) = Card(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    colors = CardDefaults.cardColors(containerColor = LibrarySurface),
    border = BorderStroke(1.dp, LibraryOutline.copy(alpha = 0.35f))
) { Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { content() } }

// ==================================================================== Acervo

@Composable
internal fun BooksScreen(data: LibraryData, store: LibraryStore, prefs: DesktopPreferences, act: Act, undoable: Undoable, catalog: CatalogHost, coverFiller: BulkSearch<BookEntity>, onShowOnMap: (Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<BookEntity?>(null) }
    var lending by remember { mutableStateOf<BookEntity?>(null) }
    var reserving by remember { mutableStateOf<BookEntity?>(null) }
    var labeling by remember { mutableStateOf<BookEntity?>(null) }
    var printingAll by remember { mutableStateOf(false) }
    var sharingCatalog by remember { mutableStateOf(false) }
    var writingOff by remember { mutableStateOf<BookEntity?>(null) }
    val positionsById = remember(data.positions) { data.positions.associateBy { it.id } }
    val shelvesById = remember(data.shelves) { data.shelves.associateBy { it.id } }
    val coverChanges by store.coverChanges.collectAsState()
    val coverRun by coverFiller.run.collectAsState()
    val coverless by produceState(emptyList<BookEntity>(), data.books, coverChanges) {
        value = withContext(Dispatchers.IO) { store.covers.ids().toSet().let { have -> data.books.filter { it.id !in have } } }
    }
    var coversDismissed by remember { mutableStateOf(prefs.coversDismissed) }
    val spineArt = com.example.room.rememberCoverArt({ coverChanges[it.id] }) { book, _ -> withContext(Dispatchers.IO) { store.covers.read(book.id)?.toBitmap() } }
    val filtered = remember(query, data.books) {
        data.books.filter { query.isBlank() || isFuzzyMatch(query, it.title) || isFuzzyMatch(query, it.author) || it.isbn.contains(query.trim()) }
            .sortedBy { it.title.lowercase() }
    }

    Column {
        ScreenHeader("Acervo", "${data.books.size} títulos · ${data.books.sumOf { it.availableQuantity }} exemplares disponíveis") {
            val sharing by catalog.open.collectAsState()
            TextButton(onClick = { sharingCatalog = true }, modifier = Modifier.padding(end = 8.dp)) { Text(if (sharing == null) "Consulta pelo celular" else "Consulta ligada") }
            if (filtered.isNotEmpty()) OutlinedButton(onClick = { printingAll = true }, modifier = Modifier.padding(end = 8.dp)) { Text("Imprimir etiquetas") }
            Button(onClick = { editing = BookEntity(title = "", author = "", genre = "", year = 0, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1) }) {
                Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text("Novo livro")
            }
        }
        SearchField(query, { query = it }, "Buscar por título, autor ou ISBN")
        Spacer(Modifier.height(12.dp))
        if (filtered.isEmpty()) Text(if (data.books.isEmpty()) "Nenhum livro cadastrado. Cadastre o primeiro ou importe um backup do celular em Ajustes." else "Nada encontrado.", color = LibraryMuted)
        LazyColumn {
            if (query.isBlank() && com.example.tools.offersCovers(coverless.size, coverRun, coversDismissed)) item(key = "catalog_covers") {
                com.example.tools.MissingCoversCard(
                    coverless.size, coverRun, onStart = { coverFiller.start(coverless) }, onStop = coverFiller::stop,
                    onDismiss = { coverFiller.dismiss(); prefs.coversDismissed = coverless.size; coversDismissed = coverless.size }, modifier = Modifier.padding(bottom = 10.dp)
                )
            }
            if (query.isBlank() && filtered.size >= com.example.room.CATALOG_SPINES_MIN) item(key = "catalog_spines") {
                com.example.room.CatalogSpines(
                    books = filtered, shelves = data.shelves, positions = data.positions, art = spineArt, order = Unit,
                    expanded = !prefs.spinesHidden, onExpand = { prefs.spinesHidden = !it }, animate = true, onOpen = { editing = it }, modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            items(filtered, key = { it.id }) { book ->
                val loc = locateBook(book, positionsById)
                RowCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, book, coverChanges[book.id]) { value = withContext(Dispatchers.IO) { store.covers.find(book.id)?.let { Files.readAllBytes(it).toBitmap() } } }
                        if (image != null) Cover(image, Modifier.padding(end = 12.dp).size(38.dp, 56.dp))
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
                        val inQueue = data.reservations.count { it.bookId == book.id && it.status != com.example.data.ReservationEntity.STATUS_REJECTED }
                        Text(
                            "${book.availableQuantity}/${book.totalQuantity} disponíveis" + if (inQueue > 0) " · $inQueue na fila" else "",
                            fontSize = 12.sp,
                            color = if (book.availableQuantity == 0) StatusOverdueRedText else LibraryMuted,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        // Esgotado: o leitor entra na fila. A fila é atendida em Empréstimos > Reservas.
                        if (book.availableQuantity > 0) TextButton(onClick = { lending = book }) { Text("Emprestar") }
                        else TextButton(onClick = { reserving = book }, enabled = book.totalQuantity > 0) { Text("Reservar") }
                        IconButton(onClick = { labeling = book }) { Icon(Icons.Outlined.QrCode2, contentDescription = "Etiqueta") }
                        IconButton(onClick = { onShowOnMap(book.id) }) { Icon(Icons.Outlined.ViewInAr, contentDescription = "Ver no mapa 3D") }
                        IconButton(onClick = { editing = book }) { Icon(Icons.Outlined.Edit, contentDescription = "Editar") }
                        IconButton(onClick = { writingOff = book }, enabled = book.availableQuantity > 0) { Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = "Dar baixa") }
                        IconButton(onClick = { undoable("“${book.title}” excluído.") { store.deleteBook(book.id) } }) { Icon(Icons.Outlined.Delete, contentDescription = "Excluir") }
                    }
                }
            }
        }
    }

    editing?.let { book -> BookEditor(book, data, store, prefs, act) { editing = null } }
    labeling?.let { LabelDialog(it) { labeling = null } }
    if (printingAll) PrintAllDialog(cards = false, emptyList(), filtered, prefs) { printingAll = false }
    lending?.let { book -> LendDialog(book, data, store, prefs, act) { lending = null } }
    reserving?.let { book -> ReserveDialog(book, data, store, act) { reserving = null } }
    writingOff?.let { book ->
        WriteOffDialog(data.books, book, onDismiss = { writingOff = null }) { w, done ->
            val refusal = undoable.orRefusal("Baixa registrada.") { store.writeOff(w.bookId, w.copies, w.reason, w.note) }
            if (refusal == null) writingOff = null else done(refusal)
        }
    }
    if (sharingCatalog) CatalogDialog(catalog) { sharingCatalog = false }
}

/** Liga a consulta do acervo e mostra o QR code. Fechar a janela não desliga. */
@Composable
private fun CatalogDialog(catalog: CatalogHost, onClose: () -> Unit) {
    val open by catalog.open.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun run(action: () -> Unit) {
        busy = true; problem = null
        scope.launch {
            withContext(Dispatchers.IO) { runCatching(action) }.onFailure { problem = "Não foi possível ligar a consulta: ${it.message ?: it.javaClass.simpleName}" }
            busy = false
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Consulta pelo celular") },
        text = {
            Column(Modifier.width(460.dp).heightIn(max = 620.dp).verticalScroll(rememberScrollState())) {
                CatalogView(
                    open, busy, problem, "Pode fechar esta janela: a consulta fica no ar até você desligar ou fechar o EducLib. Se o Windows perguntar, permita o acesso em redes privadas.",
                    onStart = { run(catalog::start) }, onStop = { run(catalog::close) }, onRefresh = { run(catalog::refresh) }
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Fechar") } }
    )
}

@Composable
internal fun BookEditor(book: BookEntity, data: LibraryData, store: LibraryStore, prefs: DesktopPreferences, act: Act, onClose: () -> Unit) {
    var title by remember { mutableStateOf(book.title) }
    var author by remember { mutableStateOf(book.author) }
    var isbn by remember { mutableStateOf(book.isbn) }
    var genre by remember { mutableStateOf(book.genre) }
    var year by remember { mutableStateOf(if (book.year > 0) book.year.toString() else "") }
    var location by remember { mutableStateOf(book.location) }
    var total by remember { mutableStateOf(book.totalQuantity.toString()) }
    val sortedShelves = remember(data.shelves) { data.shelves.sortedBy { it.name.lowercase() } }
    var place by remember { mutableStateOf(data.positions.firstOrNull { it.id == book.posicaoEstanteId }?.let { p -> com.example.map.BookPlace(data.shelves.firstOrNull { it.id == p.shelfId }, com.example.map.cellOf(p)) } ?: com.example.map.BookPlace()) }
    // Sem mexer aqui, a posição que o livro já tinha fica como está, até as de texto livre.
    var placeChanged by remember { mutableStateOf(false) }
    var placeProblem by remember { mutableStateOf(false) }
    var pages by remember { mutableStateOf(book.pageCount) }
    // Pela categoria. Num livro novo já vem escolhido; num que já existe, só se oferece quando ele está sem lugar.
    val hints = remember(data) { com.example.map.PlaceHints(sortedShelves, data.positions, data.books, exclude = book.id) }
    val hint = remember(hints, genre, author, title, pages, total) { if (book.posicaoEstanteId != null) null else hints.of(genre, author, title, pages, total.toIntOrNull() ?: 1) }
    val chosen = if (placeChanged || book.id != 0) place else (hint as? com.example.map.PlaceHint.At)?.place ?: place
    var finding by remember { mutableStateOf(false) }
    val firstCover = remember { store.covers.find(book.id)?.takeIf { book.id != 0 }?.let { Files.readAllBytes(it) } }
    var cover by remember { mutableStateOf(firstCover) }
    val fill: (com.example.network.BookMatch, ByteArray?) -> Unit = { m, image ->
        // Ao editar, a busca só completa o que está vazio.
        val new = book.id == 0
        if (new || title.isBlank()) title = m.title
        if (m.authors.isNotBlank() && (new || com.example.data.knownAuthor(author).isEmpty())) author = m.authors
        if (m.year != null && (new || year.isBlank())) year = m.year.toString()
        if (m.isbn13 != null && (new || isbn.isBlank())) isbn = m.isbn13
        if (new) com.example.network.genreFromSubjects(m.subjects)?.let { genre = it }
        if (m.pages != null && (new || pages == null)) pages = m.pages
        if (image != null) cover = image
        finding = false
    }
    if (finding) FinderDialog(onPick = fill, onDismiss = { finding = false })
    // Leitor de código de barras USB no campo ISBN: ele digita o código e tecla Enter, e os dados vêm sozinhos.
    // Sem internet ou sem resultado, o ISBN fica e o resto é preenchido à mão.
    val scope = rememberCoroutineScope()
    var readingIsbn by remember { mutableStateOf(false) }
    var isbnNote by remember { mutableStateOf<String?>(null) }
    val fillFromIsbn: () -> Unit = {
        val code = isbn
        val clean = com.example.network.IsbnLookup.isbnFrom(code)
        if (clean == null) {
            isbnNote = com.example.network.IsbnLookup.message(com.example.network.IsbnLookup.Result.NotIsbn(code))
        } else if (!readingIsbn) {
            isbn = clean
            isbnNote = null
            readingIsbn = true
            scope.launch {
                val result = com.example.network.IsbnLookup.lookup(clean)
                if (result is com.example.network.IsbnLookup.Result.Found) fill(result.match, downloadCover(result.match))
                val existing = com.example.network.IsbnLookup.inCollection(clean, data.books, editingId = book.id.takeIf { it != 0 })
                isbnNote = com.example.network.IsbnLookup.message(result, existing)
                readingIsbn = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.padding(bottom = LocalKeyboardSpace.current),
        title = { Text(if (book.id == 0) "Novo livro" else "Editar livro") },
        text = {
            Column(Modifier.widthIn(min = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val shown = cover
                    Cover(remember(shown) { shown?.toBitmap() }, Modifier.size(64.dp, 94.dp))
                    Column {
                        OutlinedButton(onClick = { finding = true }) { Text(if (book.id == 0) "Buscar e preencher" else "Buscar dados e capa") }
                        if (cover != null) TextButton(onClick = { cover = null }) { Text("Tirar a capa") }
                    }
                }
                // Gravado na hora, à parte do "Salvar": não depende dos outros campos.
                if (book.id != 0) com.example.summary.SummarySection(
                    data.books.firstOrNull { it.id == book.id } ?: book, !prefs.summarySearchOff, store.summaries::find,
                    onSave = { text -> act(if (text.isBlank()) "Resumo retirado." else "Resumo salvo.") { store.writeSummary(book.id, text) } },
                    dialogModifier = Modifier.padding(bottom = LocalKeyboardSpace.current)
                )
                OutlinedTextField(title, { title = it }, label = { Text("Título") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(author, { author = it }, label = { Text("Autoria") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        isbn, { isbn = it.filter { c -> c.isDigit() || c == 'X' || c == 'x' || c == '-' } }, label = { Text("ISBN") },
                        placeholder = { Text("Leia com o leitor ou digite e tecle Enter") }, singleLine = true, enabled = !readingIsbn,
                        modifier = Modifier.weight(1f).onEnter(fillFromIsbn)
                    )
                    OutlinedTextField(year, { year = it.filter(Char::isDigit).take(4) }, label = { Text("Ano") }, singleLine = true, modifier = Modifier.weight(0.5f))
                }
                if (readingIsbn) Text("Buscando o livro pelo ISBN…", style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
                isbnNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LibraryMuted) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(genre, { genre = it }, label = { Text("Gênero") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(total, { total = it.filter(Char::isDigit).take(4) }, label = { Text("Exemplares") }, singleLine = true, modifier = Modifier.weight(0.5f))
                }
                OutlinedTextField(location, { location = it }, label = { Text("Onde fica (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                com.example.map.ShelfPlacePicker(sortedShelves, data.positions, data.books, chosen, onPick = { place = it; placeChanged = true }, hint = hint)
                if (placeProblem && place.unfinished) Text("Falta tocar na prateleira. Se preferir, escolha “Sem lugar”.", color = StatusOverdueRedText)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (placeChanged && place.unfinished) placeProblem = true
                else act(if (book.id != 0) "Livro atualizado." else com.example.map.describePlace(chosen)?.let { "Livro cadastrado. Guarde em $it." } ?: "Livro cadastrado.") {
                    val newTotal = total.toIntOrNull() ?: throw StoreException("Informe a quantidade de exemplares.")
                    val available = if (book.id == 0) newTotal else store.availableFor(book.id, newTotal)
                    val id = store.saveBook(
                        book.copy(
                            title = title, author = author, isbn = isbn.trim(), genre = genre.trim(),
                            year = year.toIntOrNull() ?: 0, location = location.trim(),
                            totalQuantity = newTotal, availableQuantity = available, posicaoEstanteId = if (!placeChanged && chosen == place) book.posicaoEstanteId else chosen.shelf?.let { store.positionFor(it.id, chosen.cell!!) }, pageCount = pages
                        )
                    )
                    // Com a ficha aberta, a busca das capas que faltam pode ter dado uma a este livro.
                    if (cover !== firstCover) store.setCover(id, cover)
                    onClose()
                }
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}

@Composable
internal fun LendDialog(book: BookEntity?, data: LibraryData, store: LibraryStore, prefs: DesktopPreferences, act: Act, onClose: () -> Unit) {
    // Depois de emprestar, a janela dá lugar à etiqueta.
    var lent by remember { mutableStateOf<List<LoanEntity>>(emptyList()) }
    if (lent.isNotEmpty()) { LoanLabelsDialog(lent, data.books, prefs, onSavePdf = { name, pdf -> saveLabel(name, pdf, act) }, onDismiss = onClose); return }
    val state = remember { LendState(book) }
    var problem by remember { mutableStateOf<String?>(null) }
    val borrower = state.borrower(data.borrowers)
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.padding(bottom = LocalKeyboardSpace.current),
        title = { Text("Emprestar") },
        text = {
            Column(Modifier.width(500.dp).verticalScroll(rememberScrollState())) {
                LendForm(state, data.borrowers, data.books, data.loans, store.studentLoanDays, store.teacherLoanDays, store.studentLimit, data.reservations, store.overdueBlockDays, calendar = data.records.calendar, startFocused = true)
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 40.dp).toggleable(!prefs.loanLabelOff, role = Role.Checkbox) { on -> act(null) { prefs.loanLabelOff = !on } },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = !prefs.loanLabelOff, onCheckedChange = null)
                    Text("Fazer a etiqueta com a data de devolução", modifier = Modifier.padding(start = 10.dp))
                }
                problem?.let { Text(it, color = StatusOverdueRedText, modifier = Modifier.padding(top = 12.dp)) }
            }
        },
        confirmButton = {
            Button(enabled = state.canLend(data.borrowers, data.books, data.loans, store.studentLimit, data.reservations, store.overdueBlockDays), onClick = {
                val items = state.itemsFor(borrower!!)
                try {
                    store.lendAll(items, borrower.id)
                    act(if (items.size == 1) "Empréstimo registrado. Boa leitura!" else "${items.size} empréstimos registrados. Boa leitura!") {}
                    if (!prefs.loanLabelOff) lent = store.data.value.loans.justLent(borrower.id, items.map { it.bookId })
                    if (lent.isEmpty()) onClose()
                } catch (e: StoreException) { problem = e.message }
            }) { Text(if (state.items.size > 1) "Emprestar ${state.items.size} livros" else "Emprestar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}

@Composable
private fun ReturnDialog(data: LibraryData, store: LibraryStore, undoable: Undoable, onClose: () -> Unit) {
    val state = remember { ReturnState() }
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.padding(bottom = LocalKeyboardSpace.current),
        title = { Text("Devolver") },
        text = {
            Column(Modifier.width(500.dp).verticalScroll(rememberScrollState())) {
                ReturnForm(state, data.borrowers, data.books, data.loans, startFocused = true)
            }
        },
        confirmButton = {
            Button(enabled = state.chosen.isNotEmpty(), onClick = {
                val ids = state.chosen.map { it.id }
                undoable(if (ids.size == 1) "Livro devolvido." else "${ids.size} livros devolvidos.") { store.returnAll(ids) }
                onClose()
            }) { Text(if (state.chosen.size > 1) "Devolver ${state.chosen.size} livros" else "Devolver") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}

// ==================================================================== Leitores

@Composable
private fun ReadersScreen(data: LibraryData, store: LibraryStore, prefs: DesktopPreferences, act: Act, undoable: Undoable) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<BorrowerEntity?>(null) }
    var card by remember { mutableStateOf<BorrowerEntity?>(null) }
    var history by remember { mutableStateOf<BorrowerEntity?>(null) }
    var panel by remember { mutableStateOf<BorrowerEntity?>(null) }
    var printingAll by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf<List<SheetData>?>(null) }
    val now = System.currentTimeMillis()
    val filtered = data.borrowers.filter { query.isBlank() || isFuzzyMatch(query, it.name) || isFuzzyMatch(query, it.classRoom) }.sortedBy { it.name.lowercase() }
    Column {
        ScreenHeader("Leitores", "${data.borrowers.size} cadastrados") {
            if (filtered.isNotEmpty()) OutlinedButton(onClick = { printingAll = true }, modifier = Modifier.padding(end = 8.dp)) { Text("Imprimir carteirinhas") }
            OutlinedButton(onClick = { act(null) { chooseSpreadsheet()?.let { importing = readSpreadsheet(it) } } }, modifier = Modifier.padding(end = 8.dp)) { Text("Importar planilha") }
            Button(onClick = { editing = BorrowerEntity(name = "", type = "Aluno", identifier = "") }) { Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text("Novo leitor") }
        }
        SearchField(query, { query = it }, "Buscar por nome ou turma")
        Spacer(Modifier.height(12.dp))
        LazyColumn {
            items(filtered, key = { it.id }) { b ->
                val active = data.loans.count { it.isOf(b) && it.returnDate == null }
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
                            // Livro em atraso acima do limite de Ajustes: sai sozinho quando o livro volta.
                            com.example.data.overdueBlockReason(b, data.loans, now, store.overdueBlockDays)?.let { Text(it, fontSize = 12.sp, color = StatusOverdueRedText) }
                        }
                        if (b.isBlocked(now)) TextButton(onClick = { act("Bloqueio removido.") { store.clearBlock(b.id) } }) { Text("Desbloquear") }
                        if (b.type != "Aluno") IconButton(onClick = { panel = b }) { Icon(Icons.Outlined.Groups, contentDescription = "Painel do professor") }
                        IconButton(onClick = { history = b }) { Icon(Icons.AutoMirrored.Outlined.LibraryBooks, contentDescription = "Histórico de leitura") }
                        IconButton(onClick = { card = b }) { Icon(Icons.Outlined.QrCode2, contentDescription = "Carteirinha") }
                        IconButton(onClick = { editing = b }) { Icon(Icons.Outlined.Edit, contentDescription = "Editar") }
                        IconButton(onClick = { undoable("Cadastro de ${b.name} excluído.") { store.deleteBorrower(b.id) } }) { Icon(Icons.Outlined.Delete, contentDescription = "Excluir") }
                    }
                }
            }
        }
    }
    card?.let { TicketDialog(it, prefs) { card = null } }
    history?.let { b ->
        AlertDialog(
            onDismissRequest = { history = null },
            title = { Text("Histórico de leitura de ${b.name}") },
            text = {
                Column(Modifier.widthIn(min = 480.dp, max = 640.dp).heightIn(max = 620.dp).verticalScroll(rememberScrollState())) {
                    ReadingHistoryView(b, data.loans, data.borrowers, data.books, onExportPdf = { name, pdf -> savePdf(name, pdf, act) })
                }
            },
            confirmButton = { TextButton(onClick = { history = null }) { Text("Fechar") } }
        )
    }
    panel?.let { b ->
        AlertDialog(
            onDismissRequest = { panel = null },
            title = { Text("Painel do professor: ${b.name}") },
            text = {
                Column(Modifier.widthIn(min = 480.dp, max = 640.dp).heightIn(max = 620.dp).verticalScroll(rememberScrollState())) {
                    TeacherPanelView(b, data.loans, data.borrowers, onExportPdf = { name, pdf -> savePdf(name, pdf, act) }, records = data.records)
                }
            },
            confirmButton = { TextButton(onClick = { panel = null }) { Text("Fechar") } }
        )
    }
    if (printingAll) PrintAllDialog(cards = true, filtered, emptyList(), prefs, data.borrowers) { printingAll = false }
    editing?.let { b -> ReaderEditor(b, store, act) { editing = null } }
    importing?.let { sheets -> StudentImportDialog(sheets, data.borrowers, store, undoable) { importing = null } }
}

/** Conferência da planilha antes de cadastrar. Gravar pode ser desfeito pelo aviso. */
@Composable
private fun StudentImportDialog(sheets: List<SheetData>, borrowers: List<BorrowerEntity>, store: LibraryStore, undoable: Undoable, onClose: () -> Unit) {
    val state = rememberStudentImportState(sheets, borrowers)
    val plan = state.plan
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Importar alunos") },
        text = {
            Column(Modifier.widthIn(min = 480.dp, max = 640.dp).heightIn(max = 620.dp).verticalScroll(rememberScrollState())) {
                StudentImportForm(state)
            }
        },
        confirmButton = {
            val label = plan.confirmLabel()
            Button(enabled = label != null, onClick = {
                val toAdd = plan.toBorrowers()
                undoable(if (toAdd.size == 1) "1 aluno cadastrado." else "${toAdd.size} alunos cadastrados.") { store.importBorrowers(toAdd) }
                onClose()
            }) { Text(label ?: "Ninguém novo para cadastrar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}

private fun chooseSpreadsheet(): File? {
    val dialog = FileDialog(null as java.awt.Frame?, "Escolher planilha de alunos (.xlsx ou .csv)", FileDialog.LOAD)
    dialog.setFilenameFilter { _, name -> listOf(".xlsx", ".csv", ".txt", ".xls").any { name.endsWith(it, ignoreCase = true) } }
    dialog.isVisible = true
    val name = dialog.file ?: return null
    return File(dialog.directory, name)
}

/** Lê a planilha; um problema no arquivo vira um aviso claro, não um erro técnico. */
private fun readSpreadsheet(file: File): List<SheetData> {
    if (file.length() > SpreadsheetReader.MAX_FILE_BYTES) throw StoreException("O arquivo passa de 20 MB. Divida a planilha por turma e importe uma de cada vez.")
    val sheets = try {
        SpreadsheetReader.read(file.name, file.readBytes())
    } catch (e: SpreadsheetException) {
        throw StoreException(e.message ?: "Não consegui ler a planilha.")
    }
    if (sheets.all { s -> s.rows.all { it.isBlank } }) throw StoreException("A planilha está vazia.")
    return sheets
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

private enum class LoanFilter(val label: String) { ACTIVE("Ativos"), OVERDUE("Atrasados"), HISTORY("Histórico"), RESERVATIONS("Reservas") }

@Composable
internal fun LoansScreen(data: LibraryData, store: LibraryStore, prefs: DesktopPreferences, act: Act, undoable: Undoable, startOverdue: Boolean = false, onOpenDesk: () -> Unit = {}) {
    var filter by remember(startOverdue) { mutableStateOf(if (startOverdue) LoanFilter.OVERDUE else LoanFilter.ACTIVE) }
    var query by remember { mutableStateOf("") }
    var returning by remember { mutableStateOf<LoanEntity?>(null) }
    var labeling by remember { mutableStateOf<LoanEntity?>(null) }
    var lost by remember { mutableStateOf<LoanEntity?>(null) }
    var lending by remember { mutableStateOf(false) }
    var receiving by remember { mutableStateOf(false) }
    var noticeGroup by remember { mutableStateOf<OverdueGroup?>(null) }
    var noticeList by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val loans = data.loans.filter {
        when (filter) {
            LoanFilter.ACTIVE -> it.returnDate == null
            LoanFilter.OVERDUE -> it.isOverdue(now)
            LoanFilter.HISTORY -> it.returnDate != null
            LoanFilter.RESERVATIONS -> false
        }
    }.filter { query.isBlank() || isFuzzyMatch(query, it.bookTitle) || isFuzzyMatch(query, it.borrowerName) }
        .sortedBy { if (filter == LoanFilter.HISTORY) -(it.returnDate ?: 0) else it.dueDate }
    val overdueCount = data.loans.count { it.isOverdue(now) }
    val booksById = remember(data.books) { data.books.associateBy { it.id } }

    Column {
        ScreenHeader("Empréstimos", "${data.loans.count { it.returnDate == null }} em aberto · $overdueCount ${if (overdueCount == 1) "atrasado" else "atrasados"} · prazo ${store.studentLoanDays} dias (alunos) e ${store.teacherLoanDays} (professores)") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpenDesk) { Text("Modo balcão") }
                if (overdueCount > 0) TextButton(onClick = { noticeList = true }) { Text("Avisar atrasados", color = StatusOverdueRedText) }
                OutlinedButton(onClick = { receiving = true }, enabled = data.loans.any { it.returnDate == null }) { Text("Devolver") }
                Button(onClick = { lending = true }) { Text("Emprestar") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LoanFilter.entries.forEach { f ->
                val waiting = data.reservations.count { it.status != com.example.data.ReservationEntity.STATUS_REJECTED }
                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(if (f == LoanFilter.RESERVATIONS && waiting > 0) "${f.label} ($waiting)" else f.label) })
            }
            Spacer(Modifier.width(12.dp))
            SearchField(query, { query = it }, "Buscar por livro ou leitor")
        }
        Spacer(Modifier.height(12.dp))
        if (filter == LoanFilter.RESERVATIONS) ReservationList(data, store, query, act, undoable)
        else LazyColumn {
            items(loans, key = { it.id }) { loan ->
                val late = loan.isOverdue(now)
                // O motivo de não renovar aparece no lugar do botão, como nas reservas de leitor bloqueado.
                val refusal = if (loan.returnDate != null) null
                    else renewalRefusal(loan, booksById[loan.bookId], loan.borrowerIn(data.borrowers), data.reservations, now)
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
                            if (refusal != null) Text(refusal, fontSize = 12.sp, color = if (late) LibraryMuted else StatusBorrowedAmberText)
                        }
                        if (loan.returnDate == null) {
                            if (late) TextButton(onClick = { noticeGroup = overdueGroupFor(loan, data.loans, data.borrowers, System.currentTimeMillis()) }) { Text("Avisar", color = StatusOverdueRedText) }
                            if (refusal == null) TextButton(onClick = { act("Prazo renovado até ${renewedDueDate(loan.dueDate, data.records.calendar).asDate()}.") { store.renewLoan(loan.id) } }) { Text("Renovar") }
                            IconButton(onClick = { labeling = loan }) { Icon(Icons.Outlined.QrCode2, contentDescription = "Etiqueta do empréstimo") }
                            IconButton(onClick = { lost = loan }, enabled = loan.bookId in booksById) { Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = "Perdido ou danificado") }
                            Button(onClick = { if (loan.quantity > 1) returning = loan else undoable("“${loan.bookTitle}” devolvido.") { store.returnLoan(loan.id) } }) { Text("Devolver") }
                        }
                    }
                }
            }
        }
    }

    if (lending) LendDialog(null, data, store, prefs, act) { lending = false }
    labeling?.let { loan -> LoanLabelsDialog(listOf(loan), data.books, prefs, onSavePdf = { name, pdf -> saveLabel(name, pdf, act) }) { labeling = null } }
    if (receiving) ReturnDialog(data, store, undoable) { receiving = false }
    noticeGroup?.let { group ->
        OverdueNoticeDialog(
            group = group,
            onSavePhone = { phone ->
                val current = group.borrower?.let { b -> data.borrowers.firstOrNull { it.id == b.id } }
                if (current != null) act("Telefone de ${current.name} atualizado.") { store.saveBorrower(current.copy(phone = phone)) }
            },
            onMessage = { act(it) {} },
            onClose = { noticeGroup = null }
        )
    }
    if (noticeList && noticeGroup == null) {
        OverdueNoticesDialog(overdueGroups(data.loans, data.borrowers, now), onPick = { noticeGroup = it }, onClose = { noticeList = false })
    }
    lost?.let { loan ->
        WriteOffDialog(data.books, booksById[loan.bookId], onDismiss = { lost = null }, lent = loan.quantity) { w, done ->
            val refusal = undoable.orRefusal("Baixa registrada.") { store.writeOffLoan(loan.id, w.copies, w.reason, w.note) }
            if (refusal == null) lost = null else done(refusal)
        }
    }
    returning?.let { loan ->
        var qty by remember(loan.id) { mutableStateOf(loan.quantity.toString()) }
        AlertDialog(
            onDismissRequest = { returning = null },
            title = { Text("Devolver “${loan.bookTitle}”") },
            text = { OutlinedTextField(qty, { qty = it.filter(Char::isDigit).take(3) }, label = { Text("Quantos exemplares? (de ${loan.quantity})") }, singleLine = true) },
            confirmButton = { Button(onClick = { undoable("Devolução registrada.") { store.returnLoan(loan.id, qty.toIntOrNull() ?: loan.quantity) }; returning = null }) { Text("Devolver") } },
            dismissButton = { TextButton(onClick = { returning = null }) { Text("Cancelar") } }
        )
    }
}

// ==================================================================== Estantes

@Composable
internal fun ShelvesScreen(data: LibraryData, store: LibraryStore, prefs: DesktopPreferences, act: (String?, () -> Unit) -> Unit, offerUndo: (com.example.tools.UndoStep) -> Unit, onOpenMap: () -> Unit) {
    var newShelf by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<ShelfEntity?>(null) }
    var query by remember { mutableStateOf("") }
    var foundId by remember { mutableStateOf<Int?>(null) }
    var openShelfId by remember { mutableStateOf<Int?>(null) }
    var openCell by remember { mutableStateOf<Pair<ShelfEntity, ShelfCell>?>(null) }
    val sorted = remember(data.shelves) { data.shelves.sortedBy { it.name.lowercase() } }
    var roomOpen by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<BookEntity?>(null) }
    val loadCover: suspend (BookEntity, Int) -> androidx.compose.ui.graphics.ImageBitmap? = { book, _ -> withContext(Dispatchers.IO) { store.covers.read(book.id)?.toBitmap() } }
    val coverChanges by store.coverChanges.collectAsState()
    val art = com.example.room.rememberCoverArt({ coverChanges[it.id] }, load = loadCover)
    if (roomOpen) com.example.room.LibraryRoomDialog(
        shelves = sorted, positions = data.positions, books = data.books, records = data.records, loadCover = loadCover, coverChanged = { coverChanges[it.id] },
        actions = com.example.room.RoomActions(
            onSaveShelves = { list -> act(null) { store.saveShelves(list) } },
            onRecords = { change -> act(null) { store.editRecords(change) } },
            onMoveBook = { book, shelf, cell -> act(null) { store.placeBook(book.id, store.positionFor(shelf.id, cell)) } },
            onOpenBook = { opened = it }, onOpenCell = { shelf, cell -> openCell = shelf to cell }
        ),
        onDismiss = { roomOpen = false }
    )
    opened?.let { book -> BookEditor(book, data, store, prefs, act) { opened = null } }
    var autoOpen by remember { mutableStateOf(false) }
    // O "Desfazer" fica no aviso de baixo, que uma janela aberta esconderia: ele espera a montagem e a sala fecharem.
    var built by remember { mutableStateOf<com.example.tools.UndoStep?>(null) }
    LaunchedEffect(built, autoOpen, roomOpen) { if (!autoOpen && !roomOpen) built?.let { built = null; offerUndo(it) } }
    if (autoOpen) com.example.map.AutoShelvesDialog(
        sorted, data.positions, data.books, data.records,
        com.example.map.AutoShelvesActions(
            onBuild = { plan, done ->
                var placed: Int? = null
                act(null) { built = store.undoable(if (plan.newShelves > 0) "Estantes montadas." else "Livros colocados nas estantes.", big = true) { placed = store.buildShelves(plan) } }
                done(placed)
            },
            onPdf = { name, pdf -> savePdf(name, pdf, act) }, onOpenRoom = { autoOpen = false; roomOpen = true }
        ),
        onDismiss = { autoOpen = false }
    )
    Column(Modifier.verticalScroll(rememberScrollState())) {
        ScreenHeader("Estantes", "${data.shelves.size} estantes · ${data.positions.size} posições") {
            OutlinedButton(onClick = onOpenMap, enabled = data.shelves.isNotEmpty()) { Icon(Icons.Outlined.ViewInAr, null); Spacer(Modifier.width(6.dp)); Text("Mapa 3D") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { roomOpen = true }, enabled = data.shelves.isNotEmpty()) { Icon(Icons.Outlined.MeetingRoom, null); Spacer(Modifier.width(6.dp)); Text("Sala virtual") }
        }
        if (data.books.isNotEmpty()) RowCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Estantes por categoria", fontWeight = FontWeight.Bold, color = LibraryInk)
                    Text(remember(data) { com.example.map.autoShelvesInvite(sorted, data.positions, data.books) }, fontSize = 13.sp, color = LibraryMuted)
                }
                Button(onClick = { autoOpen = true }) { Text(if (sorted.isEmpty()) "Montar" else "Abrir") }
            }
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
                onShelfChange = { openShelfId = it }, onCellClick = { shelf, cell -> openShelfId = shelf.id; openCell = shelf to cell }, art = art,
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
                                store.placeBook(b.id, store.positionFor(shelf.id, cell))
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
private fun SettingsScreen(store: LibraryStore, dataDir: Path, act: Act, prefs: DesktopPreferences, onOpenDesk: () -> Unit) {
    var pending by remember { mutableStateOf<Triple<File, OpenedCopy, com.example.data.MergeReport>?>(null) }
    var creatingPassword by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf<File?>(null) }
    var lockedProblem by remember { mutableStateOf<String?>(null) }
    val work = rememberBusyWork()
    /** Abre e confere a cópia inteira e calcula o que mudaria ao juntá-la. */
    fun read(file: File, password: String?, done: (Result<Triple<File, OpenedCopy, com.example.data.MergeReport>>) -> Unit) = work.run("Abrindo a cópia…", {
        PortableCopy.open(file.toPath(), password, local = store::openLocalCopy).let { Triple(file, it, store.previewMerge(it.payload)) }
    }, done)
    BusyDialog(work)
    var student by remember { mutableStateOf(store.studentLoanDays.toString()) }
    var teacher by remember { mutableStateOf(store.teacherLoanDays.toString()) }
    var limit by remember { mutableStateOf(store.studentLimit.toString()) }
    Column(Modifier.verticalScroll(rememberScrollState()).widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("Ajustes", "Os dados ficam só neste computador, cifrados, em $dataDir")
        RowCard {
            Column {
                Text("Ao abrir o EducLib", fontWeight = FontWeight.Bold)
                PreferenceRow("Avisar dos atrasos", null, prefs.overdueNotice) { act(null) { prefs.overdueNotice = it } }
                PreferenceRow("Guardar uma cópia por dia", "Em ${DailyCopies.folder(dataDir)}", prefs.dailyCopy) { act(null) { prefs.dailyCopy = it } }
                PreferenceRow("Procurar versões novas", null, prefs.updateCheck) { act(null) { prefs.updateCheck = it } }
                TextButton(onClick = { act(null) { prefs.welcomeDone = false } }) { Text("Rever apresentação") }
            }
        }
        RowCard { PreferenceRow("Buscar resumos na internet", "Ao abrir um livro que não tem um. Vai só o título e o autor.", !prefs.summarySearchOff) { act(null) { prefs.summarySearchOff = !it } } }
        RowCard { ThemeSettings(prefs) }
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
                Text("Cópia de segurança e celular", fontWeight = FontWeight.Bold)
                Text(
                    "A cópia protegida leva tudo, com as fotos, e abre no celular e no computador com a senha que você criar. " +
                        "O .json leva só os dados e não tem senha. Ao importar uma cópia, você escolhe entre juntar com o que já existe e substituir tudo.",
                    fontSize = 13.sp, color = LibraryMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { creatingPassword = true }) { Text("Salvar cópia protegida") }
                    OutlinedButton(onClick = {
                        val file = chooseFile(save = true, suggested = "educlib-backup-${SimpleDateFormat("yyyy-MM-dd").format(Date())}.json") ?: return@OutlinedButton
                        act("Backup exportado para ${file.name}.") { store.saveJson(file.toPath()) }
                    }) { Text("Salvar .json") }
                    OutlinedButton(onClick = {
                        val file = chooseFile(save = true, suggested = "educlib-atrasos-${SimpleDateFormat("yyyy-MM-dd").format(Date())}.csv") ?: return@OutlinedButton
                        act("Relatório de atrasos salvo em ${file.name}.") { Files.writeString(file.toPath(), store.overdueLoansCsv()) }
                    }) { Text("Relatório de atrasos (CSV)") }
                    OutlinedButton(onClick = {
                        val file = chooseFile(save = false) ?: return@OutlinedButton
                        act(null) {
                            if (PortableCopy.needsPassword(file.toPath())) { lockedProblem = null; locked = file }
                            else read(file, null) { opened -> act(null) { pending = opened.getOrThrow() } }
                        }
                    }) { Text("Importar cópia") }
                }
            }
        }
        RowCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sincronizar com o celular", fontWeight = FontWeight.Bold)
                Text(
                    "Junta os dados deste computador e do celular pelo Wi-Fi, sem internet e sem nuvem. Na primeira vez, os dois mostram um código para você conferir.",
                    fontSize = 13.sp, color = LibraryMuted
                )
                Button(onClick = { syncing = true }) { Text("Abrir sincronização") }
            }
        }
        RowCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Prazos (dias) e limite por aluno", fontWeight = FontWeight.Bold)
                Text("Limite 0 quer dizer sem limite. Professores não têm limite.", fontSize = 13.sp, color = LibraryMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(student, { student = it.filter(Char::isDigit).take(3) }, label = { Text("Alunos") }, singleLine = true, modifier = Modifier.width(140.dp))
                    OutlinedTextField(teacher, { teacher = it.filter(Char::isDigit).take(3) }, label = { Text("Professores") }, singleLine = true, modifier = Modifier.width(140.dp))
                    OutlinedTextField(limit, { limit = it.filter(Char::isDigit).take(3) }, label = { Text("Limite") }, singleLine = true, modifier = Modifier.width(120.dp))
                    Button(onClick = { act("Prazos e limite salvos.") { store.setLoanDays(student.toLongOrNull() ?: 0, teacher.toLongOrNull() ?: 0, limit.toIntOrNull() ?: 0) } }) { Text("Salvar") }
                }
            }
        }
        RowCard { OverdueBlockSettings(store, act) }
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val library by store.data.collectAsState()
            Text("Dias sem aula", style = MaterialTheme.typography.titleLarge, color = LibraryInk)
            SchoolCalendarView(
                library.records, library.loans, onChange = { change -> act(null) { store.editRecords(change) } },
                onMoveDue = { act("Prazos passados para o próximo dia de aula.") { store.moveDueDates() } }
            )
        }
        RowCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Modo balcão", fontWeight = FontWeight.Bold)
                Text("Tela cheia só com empréstimo e devolução, para um monitor usar. A saída pede uma senha, que você cria ou troca ao abrir.", fontSize = 13.sp, color = LibraryMuted)
                Button(onClick = onOpenDesk) { Text("Abrir modo balcão") }
            }
        }
        RowCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Virada de ano", fontWeight = FontWeight.Bold)
                val library by store.data.collectAsState()
                com.example.tools.SchoolYearView(library.borrowers, library.loans, library.books, onSavePdf = { name, pdf, onSaved -> savePdf(name, pdf, act, onSaved = onSaved) }, onApply = { moves ->
                    act("Ano virado.") { store.turnYear(moves) }
                })
            }
        }
        Text("EducLib é software livre sob a licença GPL-3.0-or-later.", fontSize = 12.sp, color = LibraryMuted)
    }

    if (syncing) SyncDialog(store) { syncing = false }
    if (creatingPassword) PasswordDialog(creating = true, problem = null, onDismiss = { creatingPassword = false }) { password ->
        creatingPassword = false
        val file = chooseFile(save = true, suggested = "EducLib_${SimpleDateFormat("yyyy-MM-dd").format(Date())}.educlib")
        if (file != null) work.run("Salvando a cópia…", { store.saveProtected(password, file.toPath()) }) { saved ->
            act("Cópia protegida salva em ${file.name}.") { saved.getOrThrow() }
        }
    }
    locked?.let { file ->
        PasswordDialog(creating = false, problem = lockedProblem, onDismiss = { locked = null }) { password ->
            read(file, password) { opened -> opened.onSuccess { locked = null; pending = it }.onFailure { lockedProblem = it.message ?: "Não foi possível abrir." } }
        }
    }
    pending?.let { (file, copy, report) ->
        ImportCopyDialog(file.name, BackupFormat.preview(copy.payload), report, onDismiss = { pending = null }) { replace, preferIncoming ->
            pending = null
            work.run("Importando a cópia…", { if (replace) store.restore(copy) else store.mergeBackup(copy, preferIncoming) }) { imported ->
                act(if (replace) "Dados substituídos pelos da cópia." else "Cópia juntada aos dados daqui.") { imported.getOrThrow() }
            }
        }
    }
}

/**
 * Bloqueio por atraso: quem está com livro atrasado além do limite não pega outro, nem entra na fila,
 * até devolver. Muda na hora, como no celular.
 */
@Composable
private fun OverdueBlockSettings(store: LibraryStore, act: Act) {
    var days by remember { mutableStateOf(store.overdueBlockDays) }
    val set: (Int) -> Unit = { value -> act(null) { store.setOverdueBlockDays(value); days = value } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Bloqueio por atraso", fontWeight = FontWeight.Bold)
        Text(
            if (days < 0) "Desligado: quem está com livro atrasado continua pegando livros. O bloqueio depois de uma devolução atrasada continua valendo."
            else "Quem está com um livro atrasado além disso não pega outro, nem entra na fila de reservas, até devolver. Vale para professores também.",
            fontSize = 13.sp, color = LibraryMuted
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { set(days - 1) }, enabled = days > com.example.data.OVERDUE_BLOCK_OFF) { Text("−") }
            Text(com.example.data.overdueBlockLabel(days), color = LibraryInk, modifier = Modifier.widthIn(min = 240.dp))
            OutlinedButton(onClick = { set(days + 1) }, enabled = days < com.example.data.MAX_OVERDUE_BLOCK_DAYS) { Text("+") }
        }
    }
}

/** Prévia da importação. Juntar é o padrão; substituir precisa ser escolhido. */
@Composable
internal fun ImportCopyDialog(
    fileName: String, copy: com.example.data.BackupPreview, report: com.example.data.MergeReport,
    onDismiss: () -> Unit, onConfirm: (replace: Boolean, preferIncoming: Boolean) -> Unit
) {
    var replace by remember { mutableStateOf(false) }
    var preferIncoming by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Importar $fileName?") },
        text = {
            Column(Modifier.widthIn(min = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                copy.createdAt?.let { Text("Feita em ${it.asDate()}", color = LibraryMuted) }
                ChoiceRow("Juntar com o que já existe", "Nada é apagado.", !replace) { replace = false }
                ChoiceRow("Substituir tudo", "Os dados deste computador são apagados.", replace) { replace = true }
                if (replace) {
                    Text(
                        if (copy.isLegacy) "Livros e empréstimos serão trocados por ${copy.bookCount} livros e ${copy.loanCount} empréstimos. O resto fica como está."
                        else "A biblioteca será trocada por ${copy.bookCount} livros, ${copy.borrowerCount} leitores, ${copy.loanCount} empréstimos, ${copy.reservationCount} reservas e ${copy.shelfCount} estantes. A versão anterior fica no arquivo .bak até a próxima alteração."
                    )
                } else {
                    report.summaryLines().forEach { Text(it) }
                    val conflicts = report.conflictLines()
                    if (conflicts.isNotEmpty()) {
                        Text("Diferentes nos dois lados", fontWeight = FontWeight.Bold)
                        conflicts.forEach { Text(it, fontSize = 13.sp) }
                        ChoiceRow("Manter os daqui", null, !preferIncoming) { preferIncoming = false }
                        ChoiceRow("Usar os da cópia", null, preferIncoming) { preferIncoming = true }
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = replace || !report.changesNothing, onClick = { onConfirm(replace, preferIncoming) }) { Text(if (replace) "Substituir tudo" else "Juntar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun ChoiceRow(title: String, note: String?, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RadioButton(selected, onClick = null)
        Column {
            Text(title)
            if (note != null) Text(note, fontSize = 12.sp, color = LibraryMuted)
        }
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
        EducSwitch(checked = checked, onCheckedChange = null)
    }
}

private fun chooseFile(save: Boolean, suggested: String? = null): File? {
    val dialog = FileDialog(null as java.awt.Frame?, if (save) "Salvar arquivo do EducLib" else "Abrir uma cópia do EducLib", if (save) FileDialog.SAVE else FileDialog.LOAD)
    if (suggested != null) dialog.file = suggested
    if (!save) dialog.setFilenameFilter { _, name -> listOf(".json", ".educlib", ".zip").any { name.endsWith(it, ignoreCase = true) } }
    dialog.isVisible = true
    val name = dialog.file ?: return null
    return File(dialog.directory, name)
}

/**
 * Verifica releases de desktop no GitHub. Baixa o instalador só com a assinatura da lista de
 * hashes e o SHA-256 conferidos, e deixa a instalação para o usuário; nada é executado sem ele clicar.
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
    var showNews by remember { mutableStateOf(false) }
    if (showNews) {
        val notes = remember { DesktopNews.installed() }
        if (notes != null) NewsDialog(listOf(notes)) { showNews = false }
        else LaunchedEffect(Unit) { status = "Esta versão não tem novidades registradas."; showNews = false }
    }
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
                OutlinedButton(onClick = { showNews = true }) { Text("Ver novidades") }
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
