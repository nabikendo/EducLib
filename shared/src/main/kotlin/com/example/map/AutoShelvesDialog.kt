package com.example.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.BookEntity
import com.example.data.BookGenres
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.tools.SchoolRecords
import com.example.tools.ShelfColor
import com.example.ui.bookSpineTone
import com.example.ui.theme.EducSwitch
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.LibrarySage
import com.example.ui.theme.LibrarySurface
import com.example.ui.theme.StatusOverdueRedText
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** O que a montagem pede a quem a abriu. */
class AutoShelvesActions(
    /** Grava o plano e devolve quantos livros ganharam lugar, ou null se nada foi gravado. */
    val onBuild: (ShelfPlan, (Int?) -> Unit) -> Unit,
    /** O nome e os bytes de um PDF para a pessoa guardar ou imprimir. */
    val onPdf: (String, ByteArray) -> Unit,
    val onOpenRoom: () -> Unit
)

/** Monta as estantes pelos gêneros dos livros: confere, mostra a proposta e só grava quando a pessoa confirma. */
@Composable
fun AutoShelvesDialog(shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>, records: SchoolRecords, actions: AutoShelvesActions, onDismiss: () -> Unit) {
    val state = remember { AutoShelvesState(shelves, positions, books) }
    Dialog(onDismissRequest = { if (!state.back()) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = LibraryPaper) {
            AutoShelves(shelves, positions, books, records, actions, onDismiss, Modifier.fillMaxSize().safeDrawingPadding(), state)
        }
    }
}

internal class BuiltShelves(val shelves: Int, val placed: Set<Int>)

@Stable
class AutoShelvesState(shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>) {
    internal var checking by mutableStateOf(false)
    /** Gêneros trocados na conferência, por livro. Só são gravados junto com o plano. */
    internal var changes by mutableStateOf(emptyMap<Int, String>())
    internal var checked by mutableStateOf(emptySet<Int>())
    /** null enquanto a pessoa não mexe na sugestão. */
    internal var edited by mutableStateOf<List<ShelfGroup>?>(null)
    internal var built by mutableStateOf<BuiltShelves?>(null)
    // As medidas de partida são as mais comuns entre as estantes que ela já cadastrou.
    internal var options by mutableStateOf(
        PlanOptions(
            scope = PlanScope.entries.firstOrNull { booksInScope(it, shelves, positions, books).isNotEmpty() } ?: PlanScope.WITHOUT_PLACE,
            levels = shelves.common { it.levelCount }?.coerceIn(LEVELS) ?: ShelfEntity.DEFAULT_LEVEL_COUNT,
            widthM = shelves.common { (it.widthM * 10).roundToInt() }?.coerceIn(WIDTHS)?.let { it / 10.0 } ?: ShelfEntity.DEFAULT_WIDTH_M
        )
    )

    /** true se havia para onde voltar. */
    fun back(): Boolean = checking.also { checking = false }
}

private val LEVELS = 1..12
/** Em decímetros. */
private val WIDTHS = 4..30
private fun List<ShelfEntity>.common(measure: (ShelfEntity) -> Int) = groupingBy(measure).eachCount().maxWithOrNull(compareBy({ it.value }, { it.key }))?.key

private class Proposal(val groups: List<ShelfGroup>, val plan: ShelfPlan, val counts: Map<String, Int>)

private fun countBooks(n: Int) = if (n == 1) "1 livro" else "$n livros"
private fun countShelves(n: Int) = if (n == 1) "1 estante" else "$n estantes"

@Composable
fun AutoShelves(
    shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>, records: SchoolRecords, actions: AutoShelvesActions, onClose: () -> Unit, modifier: Modifier = Modifier,
    state: AutoShelvesState = remember { AutoShelvesState(shelves, positions, books) }
) {
    val options = state.options; val changes = state.changes; val edited = state.edited
    var proposal by remember { mutableStateOf<Proposal?>(null) }
    LaunchedEffect(shelves, positions, books, records, options, changes, edited) {
        if (state.built != null) return@LaunchedEffect
        proposal = withContext(Dispatchers.Default) {
            val suggested = suggestGroups(books, changes, shelves, positions, options)
            val groups = edited?.let { keepEdits(it, suggested) } ?: suggested
            val counts = booksInScope(options.scope, shelves, positions, books).groupingBy { shelfGenre(changes[it.id] ?: it.genre) }.eachCount()
            Proposal(groups, planShelves(books, changes, shelves, positions, records, groups, options), counts)
        }
    }
    val doubtful = remember(books, shelves, positions, options.scope) { booksToCheck(booksInScope(options.scope, shelves, positions, books)) }
    var saving by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun pdf(only: Set<Int>?) {
        scope.launch {
            runCatching { withContext(Dispatchers.Default) { shelfListPdf(shelves, positions, books, System.currentTimeMillis(), only) } }
                .onSuccess { actions.onPdf(SHELF_LIST_FILE, it) }.onFailure { if (it is CancellationException) throw it; problem = "Não foi possível gerar a lista." }
        }
    }

    Column(modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (!state.back()) onClose() }, Modifier.size(48.dp)) {
                if (state.checking) Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Voltar à proposta", tint = LibraryInk) else Icon(Icons.Outlined.Close, "Fechar", tint = LibraryInk)
            }
            Text(
                if (state.checking) "Conferir as categorias" else "Estantes por categoria", Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (!state.checking && state.built == null && books.any { it.posicaoEstanteId != null }) IconButton(onClick = { pdf(null) }, Modifier.size(48.dp)) { Icon(Icons.Outlined.Print, "Lista do que está em cada estante", tint = LibraryMuted) }
        }
        problem?.let { Text(it, Modifier.fillMaxWidth().padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = StatusOverdueRedText) }
        val page = Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth()
        val built = state.built; val current = proposal
        when {
            built != null -> Done(built, page, onPdf = { pdf(built.placed) }, onOpenRoom = actions.onOpenRoom, onClose = onClose)
            state.checking -> CheckGenres(doubtful, changes, books, page, onChange = { state.changes = it }) { state.checked += doubtful.map { it.id }; state.checking = false }
            current == null -> Box(page, contentAlignment = Alignment.Center) { CircularProgressIndicator(color = LibraryForest) }
            else -> ProposalPage(
                current, state, shelves, positions, books, records, doubtful, saving, page,
                onBuild = {
                    saving = true; problem = null
                    actions.onBuild(current.plan) { placed ->
                        saving = false
                        if (placed == null) problem = "Não foi possível gravar. Nada foi alterado."
                        else state.built = BuiltShelves(current.plan.newShelves, current.plan.shelves.flatMapTo(HashSet()) { s -> s.cells.values.flatten().map { it.id } })
                    }
                }
            )
        }
    }
}

// ------------------------------------------------------------------ Proposta

@Composable
private fun ProposalPage(
    proposal: Proposal, state: AutoShelvesState, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>, records: SchoolRecords,
    doubtful: List<BookEntity>, saving: Boolean, modifier: Modifier, onBuild: () -> Unit
) = Column(modifier) {
    val plan = proposal.plan; val options = state.options
    val scopes = remember(books, shelves, positions) { PlanScope.entries.map { it to booksInScope(it, shelves, positions, books).size } }
    val offered = scopes.filterIndexed { i, (_, n) -> n > 0 && (i == 0 || n > scopes[i - 1].second) }
    val spare = remember(shelves, positions, books) { shelves.count { shelfContents(it, positions, books).bookCount == 0 } }
    val written = remember(books, shelves, positions, options.scope) { booksInScope(options.scope, shelves, positions, books).count { it.location.isNotBlank() } }
    val toCheck = doubtful.count { it.id !in state.checked }
    var renaming by remember { mutableStateOf<Int?>(null) }
    var joining by remember { mutableStateOf<Int?>(null) }
    fun edit(change: (List<ShelfGroup>) -> List<ShelfGroup>) { state.edited = change(proposal.groups) }

    LazyColumn(Modifier.weight(1f).testTag("auto_list"), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "sum") {
            Column {
                Text(summary(plan), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LibraryInk, modifier = Modifier.testTag("auto_summary").semantics { liveRegion = LiveRegionMode.Polite })
                Text("Os livros vão em ordem de autor. Nada muda até você confirmar.", style = MaterialTheme.typography.bodyMedium, color = LibraryMuted, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (doubtful.isNotEmpty()) item(key = "check") {
            Surface(onClick = { state.checking = true }, shape = RoundedCornerShape(20.dp), color = LibrarySage, modifier = Modifier.fillMaxWidth().testTag("auto_check")) {
                Column(Modifier.padding(16.dp)) {
                    Text(if (toCheck > 0) "Confira a categoria de ${countBooks(doubtful.size)}" else "Categorias conferidas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = LibraryForestDeep)
                    Text(checkReason(doubtful), style = MaterialTheme.typography.bodyMedium, color = LibraryForestDeep)
                }
            }
        }
        if (offered.size > 1) item(key = "scope") {
            Section("Quais livros") {
                offered.forEach { (choice, n) ->
                    val on = options.scope == choice
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).selectable(on, role = Role.RadioButton) { state.options = options.copy(scope = choice) }.heightIn(min = 48.dp).testTag("auto_scope_${choice.name}"), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(on, onClick = null, Modifier.padding(horizontal = 8.dp))
                        Text(when (choice) { PlanScope.WITHOUT_PLACE -> "Só os que estão sem lugar"; PlanScope.WRITTEN -> "Também os que têm o lugar só escrito"; PlanScope.ALL -> "Todos, refazendo as estantes" }, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = LibraryInk)
                        Text(countBooks(n), style = MaterialTheme.typography.bodyMedium, color = LibraryMuted, modifier = Modifier.padding(horizontal = 8.dp))
                    }
                }
                if (options.scope == PlanScope.ALL && offered.size > 1) Hint("Todos os livros saem de onde estão agora e entram na ordem nova.")
            }
        }
        if (options.scope != PlanScope.WITHOUT_PLACE && written > 0) item(key = "written") {
            Section(null) { SwitchLine("Apagar o lugar escrito à mão", "${if (written == 1) "1 livro tem" else "$written livros têm"} um texto como “Corredor B”. Ele aparece junto com a estante nova.", options.clearWritten) { state.options = options.copy(clearWritten = it) } }
        }
        if (plan.newShelves > 0 || spare > 0) item(key = "size") {
            Section("As estantes da biblioteca") {
                Stepper("Prateleiras", "${options.levels}", options.levels > LEVELS.first, options.levels < LEVELS.last, "prateleira") { state.options = options.copy(levels = options.levels + it) }
                val width = (options.widthM * 10).roundToInt()
                Stepper("Largura", if (width < 10) "${width * 10} cm" else "${width / 10},${width % 10} m", width > WIDTHS.first, width < WIDTHS.last, "largura") { state.options = options.copy(widthM = (width + it) / 10.0) }
                Hint("Meça uma estante sua. Assim cabem uns ${booksPerShelf(options.levels, options.widthM)} livros comuns em cada, com folga para os próximos.")
                if (spare > 0) SwitchLine("Usar antes as que estão vazias", if (spare == 1) "Você já cadastrou 1 estante sem livros." else "Você já cadastrou $spare estantes sem livros.", options.useEmpty) { state.options = options.copy(useEmpty = it) }
            }
        }
        itemsIndexed(proposal.groups, key = { _, g -> "g" + g.genres.joinToString("|") }) { i, group ->
            GroupCard(
                group, plan.shelves.filter { it.group == i }, group.genres.sumOf { proposal.counts[it] ?: 0 }, records, proposal.groups.size > 1,
                onInclude = { on -> edit { it.with(i, group.copy(included = on)) } }, onRename = { renaming = i }, onJoin = { joining = i },
                onSplit = { edit { list -> list.take(i) + group.genres.map { ShelfGroup(listOf(it)) } + list.drop(i + 1) } }
            )
        }
        if (plan.wide.isNotEmpty() || plan.emptied.isNotEmpty()) item(key = "notes") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (plan.wide.isNotEmpty()) Hint("${if (plan.wide.size == 1) "“${plan.wide[0].title}” tem" else "${plan.wide.size} títulos têm"} mais exemplares do que cabem numa prateleira. A lista mostra onde ${if (plan.wide.size == 1) "ele começa" else "eles começam"}; o resto segue nas de baixo.")
                if (plan.emptied.isNotEmpty()) Hint("${if (plan.emptied.size == 1) "Fica vazia" else "Ficam vazias"}: ${plan.emptied.joinToString(", ") { it.name }}. Você pode excluir depois, em Estantes.")
            }
        }
    }
    Button(
        onClick = { if (toCheck > 0) state.checking = true else onBuild() }, enabled = !saving && (toCheck > 0 || plan.bookCount > 0), modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 52.dp).testTag("auto_build")
    ) {
        Text(if (saving) "Gravando…" else if (toCheck > 0) "Conferir as categorias" else if (plan.newShelves > 0) "Montar ${countShelves(plan.newShelves)}" else "Colocar ${countBooks(plan.bookCount)}")
    }

    renaming?.let { i -> proposal.groups.getOrNull(i)?.let { group -> RenameDialog(group, onDismiss = { renaming = null }) { name -> edit { it.with(i, group.copy(name = name.ifBlank { null })) }; renaming = null } } }
    joining?.let { i ->
        proposal.groups.getOrNull(i)?.let { group ->
            AlertDialog(
                onDismissRequest = { joining = null }, title = { Text("Juntar “${group.title}” com…") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        proposal.groups.forEachIndexed { j, other ->
                            if (j != i) TextButton(onClick = {
                                // O grupo junto fica no lugar do primeiro dos dois e perde o nome escolhido só se nenhum tinha.
                                edit { list -> list.with(minOf(i, j), ShelfGroup(list[minOf(i, j)].genres + list[maxOf(i, j)].genres, list[minOf(i, j)].name ?: list[maxOf(i, j)].name)).filterIndexed { k, _ -> k != maxOf(i, j) } }
                                joining = null
                            }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto_with_${other.genres[0]}")) { Text(other.title, Modifier.fillMaxWidth(), textAlign = TextAlign.Start) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { joining = null }) { Text("Cancelar") } }
            )
        }
    }
}

private fun List<ShelfGroup>.with(index: Int, group: ShelfGroup) = mapIndexed { i, g -> if (i == index) group else g }

private fun summary(plan: ShelfPlan): String = when {
    plan.bookCount == 0 -> "Nenhum livro para colocar"
    plan.newShelves == 0 -> "${countBooks(plan.bookCount)} nas estantes que você já tem"
    else -> "${countShelves(plan.newShelves)} ${if (plan.newShelves == 1) "nova" else "novas"} para ${countBooks(plan.bookCount)}"
}

private fun checkReason(doubtful: List<BookEntity>): String {
    val none = doubtful.count { it.genre.isBlank() }; val old = doubtful.size - none
    return listOfNotNull(
        if (none == 0) null else "${if (none == 1) "1 está" else "$none estão"} sem gênero.",
        if (old == 0) null else "${if (old == 1) "1 está" else "$old estão"} em ${BookGenres.OLD_DEFAULT}, que o celular punha sozinho em todo livro novo."
    ).joinToString(" ")
}

@Composable
private fun GroupCard(
    group: ShelfGroup, shelves: List<PlannedShelf>, books: Int, records: SchoolRecords, canJoin: Boolean, onInclude: (Boolean) -> Unit, onRename: () -> Unit, onJoin: () -> Unit, onSplit: () -> Unit
) = Section(null) {
    Row(Modifier.fillMaxWidth().toggleable(group.included, role = Role.Switch, onValueChange = onInclude).testTag("auto_group_${group.genres[0]}"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(group.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = if (group.included) LibraryInk else LibraryMuted)
            Text(if (group.included) "${countBooks(books)} · ${countShelves(shelves.size)}" else "${countBooks(books)} · de fora, sem lugar", style = MaterialTheme.typography.bodyMedium, color = LibraryMuted)
        }
        EducSwitch(group.included, onCheckedChange = null)
    }
    if (group.included) {
        // O nome curto esconde parte dos gêneros.
        if (group.genres.size > 3 || group.name != null && group.genres.size > 1) Hint("De cima para baixo: ${group.genres.joinToString(", ") { it.ifEmpty { NO_GENRE_LABEL } }}.")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            shelves.forEach { MiniShelf(it, it.color ?: records.colorOf(it.shelf.uid)) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (shelves.any { it.isNew }) TextButton(onClick = onRename, Modifier.heightIn(min = 48.dp).testTag("auto_rename_${group.genres[0]}")) { Text("Renomear") }
            if (canJoin) TextButton(onClick = onJoin, Modifier.heightIn(min = 48.dp).testTag("auto_join_${group.genres[0]}")) { Text("Juntar") }
            if (group.genres.size > 1) TextButton(onClick = onSplit, Modifier.heightIn(min = 48.dp)) { Text("Separar") }
        }
    }
}

/** A estante em miniatura, com cada prateleira tão cheia quanto vai ficar. */
@Composable
private fun MiniShelf(planned: PlannedShelf, color: ShelfColor) = Column(
    Modifier.width(96.dp).clearAndSetSemantics { contentDescription = "${planned.shelf.name}, ${if (planned.isNew) "estante nova" else "estante que você já tem"}, ${countBooks(planned.bookCount)}" }
) {
    val case = Color(color.argb); val inside = LibraryInk.copy(alpha = .14f)
    val rows = remember(planned) {
        (planned.shelf.levelCount downTo 1).map { level ->
            val list = planned.cells.filterKeys { it.level == level }.values.flatten(); var x = 0.0
            val spines = list.map { b -> shelfSpace(b.pageCount, b.totalQuantity).let { w -> Triple(x, w, bookSpineTone(b.title, b.author)).also { x += w } } }
            // Muitos livros finos viram poucos traços: a miniatura mostra o quanto enche, não cada um.
            val step = (planned.shelf.widthM / 16).coerceAtLeast(.01); spines.groupBy { (it.first / step).toInt() }.toSortedMap().map { (i, g) -> Triple(i * step, minOf(maxOf(step, g.sumOf { it.second }), planned.shelf.widthM - i * step), g.first().third) }.filter { it.second > 0 }
        }
    }
    Canvas(Modifier.fillMaxWidth().height(112.dp)) {
        val edge = 4.dp.toPx(); val board = 3.dp.toPx()
        drawRoundRect(case, cornerRadius = CornerRadius(6.dp.toPx()))
        val h = (size.height - 2 * edge - board * (rows.size - 1)) / rows.size; val w = size.width - 2 * edge
        rows.forEachIndexed { i, spines ->
            val top = edge + i * (h + board)
            drawRect(LibraryPaper, Offset(edge, top), Size(w, h)); drawRect(inside, Offset(edge, top), Size(w, h))
            spines.forEachIndexed { n, (from, wide, tone) ->
                val tall = h * (if (n % 3 == 1) .74f else if (n % 3 == 2) .86f else .8f); val left = (from / planned.shelf.widthM).toFloat() * w
                drawRect(tone, Offset(edge + left, top + h - tall), Size(((wide / planned.shelf.widthM).toFloat() * w - .75.dp.toPx()).coerceAtLeast(1f), tall))
            }
        }
    }
    Text(planned.shelf.name, style = MaterialTheme.typography.labelMedium, color = LibraryInk, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    Text("${countBooks(planned.bookCount)}${if (planned.isNew) "" else " · já existe"}", style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
}

@Composable
private fun RenameDialog(group: ShelfGroup, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(group.title) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Nome da estante") },
        text = { OutlinedTextField(name, { name = it.take(60) }, singleLine = true, supportingText = { Text("Se forem várias, o número entra sozinho.") }, modifier = Modifier.fillMaxWidth().testTag("auto_name")) },
        confirmButton = { Button(onClick = { onSave(name.trim()) }) { Text("Salvar") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

// ------------------------------------------------------------------ Conferência

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckGenres(doubtful: List<BookEntity>, changes: Map<Int, String>, books: List<BookEntity>, modifier: Modifier, onChange: (Map<Int, String>) -> Unit, onReady: () -> Unit) = Column(modifier) {
    var marked by remember { mutableStateOf(emptySet<Int>()) }
    val choices = remember(books) { (BookGenres.all + books.map { shelfGenre(it.genre) }.filter { it.isNotEmpty() }).distinct() }
    LazyColumn(Modifier.weight(1f)) {
        item(key = "why") {
            Text("Marque os livros que são de outra categoria e escolha a certa. Os que já estão certos, deixe como estão.", style = MaterialTheme.typography.bodyMedium, color = LibraryMuted, modifier = Modifier.padding(bottom = 8.dp))
        }
        item(key = "all") {
            val all = marked.size == doubtful.size && doubtful.isNotEmpty()
            MarkRow(all, { marked = if (it) doubtful.mapTo(HashSet()) { b -> b.id } else emptySet() }) { Text("Marcar todos", style = MaterialTheme.typography.labelLarge, color = LibraryInk) }
        }
        items(doubtful, key = { it.id }) { book ->
            val changed = changes[book.id]
            MarkRow(book.id in marked, { on -> marked = if (on) marked + book.id else marked - book.id }) {
                Text(book.title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOf(book.author, changed ?: shelfGenre(book.genre).ifEmpty { NO_GENRE_LABEL }).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, fontWeight = if (changed != null) FontWeight.SemiBold else null, color = if (changed != null) LibraryForest else LibraryMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (marked.isNotEmpty()) {
        Text("Mudar ${countBooks(marked.size)} para", style = MaterialTheme.typography.labelLarge, color = LibraryInk, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp).semantics { liveRegion = LiveRegionMode.Polite })
        FlowRow(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { genre -> FilledTonalButton(onClick = { onChange(changes + marked.associateWith { genre }); marked = emptySet() }, Modifier.heightIn(min = 48.dp).testTag("auto_genre_$genre")) { Text(genre) } }
        }
    }
    Button(onClick = onReady, Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 52.dp).testTag("auto_checked")) { Text("Pronto") }
}

@Composable
private fun MarkRow(on: Boolean, onChange: (Boolean) -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).toggleable(on, role = Role.Checkbox, onValueChange = onChange).heightIn(min = 52.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(on, onCheckedChange = null, Modifier.padding(horizontal = 12.dp)); Column(Modifier.weight(1f), content = content)
    }

// ------------------------------------------------------------------ Pronto

@Composable
private fun Done(built: BuiltShelves, modifier: Modifier, onPdf: () -> Unit, onOpenRoom: () -> Unit, onClose: () -> Unit) = Column(
    modifier.verticalScroll(rememberScrollState()).padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
) {
    Icon(Icons.Outlined.CheckCircle, null, Modifier.size(56.dp), tint = LibraryForest)
    Text(
        "${if (built.shelves > 0) "${countShelves(built.shelves)} ${if (built.shelves == 1) "montada" else "montadas"} e " else ""}${countBooks(built.placed.size)} com lugar", Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LibraryInk, textAlign = TextAlign.Center
    )
    Text("Agora falta guardar os livros de verdade. A lista em PDF mostra o que vai em cada prateleira, com espaço para marcar.", Modifier.widthIn(max = 460.dp), style = MaterialTheme.typography.bodyLarge, color = LibraryMuted, textAlign = TextAlign.Center)
    val wide = Modifier.widthIn(max = 360.dp).fillMaxWidth().heightIn(min = 52.dp)
    Spacer(Modifier.height(4.dp))
    Button(onClick = onPdf, wide.testTag("auto_pdf")) { Text("Lista em PDF") }
    FilledTonalButton(onClick = onOpenRoom, wide) { Text("Ver a sala virtual") }
    TextButton(onClick = onClose, wide.testTag("auto_close")) { Text("Fechar") }
}

// ------------------------------------------------------------------ Peças

@Composable
private fun Section(title: String?, content: @Composable ColumnScope.() -> Unit) = Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = LibrarySurface) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = LibraryInk, modifier = Modifier.padding(bottom = 4.dp).semantics { heading() })
        content()
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = LibraryMuted)

@Composable
private fun SwitchLine(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk); Hint(detail) }
    EducSwitch(on, onCheckedChange = null)
}

@Composable
private fun Stepper(label: String, value: String, canLess: Boolean, canMore: Boolean, what: String, onStep: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = LibraryInk)
    FilledTonalIconButton(onClick = { onStep(-1) }, Modifier.size(48.dp), enabled = canLess) { Icon(Icons.Outlined.Remove, "Diminuir $what") }
    Text(value, Modifier.widthIn(min = 64.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium, color = LibraryInk, textAlign = TextAlign.Center)
    FilledTonalIconButton(onClick = { onStep(1) }, Modifier.size(48.dp), enabled = canMore) { Icon(Icons.Outlined.Add, "Aumentar $what") }
}
