package com.example.tools

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.ui.theme.*

@Composable
private fun Section(title: String, note: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth()) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = LibraryInk, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp).semantics { heading() })
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(LibrarySurface).padding(vertical = 6.dp), content = content)
    if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = LibraryMuted, modifier = Modifier.padding(start = 16.dp, top = 6.dp, end = 16.dp))
}

@Composable
private fun Choice(options: List<String>, selected: Int, onSelect: (Int) -> Unit) = SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
    options.forEachIndexed { i, label ->
        SegmentedButton(selected == i, { onSelect(i) }, SegmentedButtonDefaults.itemShape(i, options.size), Modifier.heightIn(min = 48.dp)) { Text(label, maxLines = 1) }
    }
}

// ------------------------------------------------------------------ Relatórios

/** [onExport] recebe o nome sugerido do arquivo e o conteúdo. */
@Composable
fun ReportsView(loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, onExport: (String, String) -> Unit, modifier: Modifier = Modifier) {
    var period by remember { mutableStateOf(ReportPeriod.ANO) }
    val report = remember(loans, borrowers, period) { buildReport(loans, borrowers, period, System.currentTimeMillis()) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Choice(ReportPeriod.entries.map { it.label }, period.ordinal) { period = ReportPeriod.entries[it] }
        if (report.classes.isEmpty()) Text("Os relatórios aparecem depois dos primeiros leitores e empréstimos.", color = LibraryMuted, style = MaterialTheme.typography.bodyLarge)
        else {
            Section("Por turma", "Emprestados conta o período escolhido. Em aberto e atrasados são de hoje.") {
                val most = report.classes.maxOf { it.borrowed }.coerceAtLeast(1)
                report.classes.forEach { row ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp).semantics(mergeDescendants = true) {}) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(row.name, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${row.borrowed}", style = MaterialTheme.typography.titleMedium, color = LibraryInk)
                        }
                        Box(Modifier.padding(vertical = 5.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(LibrarySurfaceAlt)) {
                            Box(Modifier.fillMaxWidth(row.borrowed / most.toFloat()).fillMaxHeight().clip(CircleShape).background(LibraryForest))
                        }
                        Text(
                            "${row.readers} ${if (row.readers == 1) "leitor" else "leitores"} · ${row.open} em aberto" + if (row.late > 0) " · ${row.late} ${if (row.late == 1) "atrasado" else "atrasados"}" else "",
                            style = MaterialTheme.typography.bodySmall, color = if (row.late > 0) StatusOverdueRedText else LibraryMuted
                        )
                    }
                }
            }
            if (report.books.isNotEmpty()) Section("Livros mais lidos") { report.books.forEachIndexed { i, r -> RankRow(i + 1, r) } }
            if (report.readers.isNotEmpty()) Section("Quem mais leu") { report.readers.forEachIndexed { i, r -> RankRow(i + 1, r) } }
            OutlinedButton(onClick = { onExport("educlib-turmas.csv", report.classesCsv()) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Exportar por turma (CSV)") }
        }
    }
}

@Composable
private fun RankRow(position: Int, item: Ranked) = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
    Text("$position", style = MaterialTheme.typography.titleMedium, color = if (position <= 3) LibraryForest else LibraryMuted, modifier = Modifier.width(34.dp))
    Column(Modifier.weight(1f)) {
        Text(item.name, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (item.detail.isNotBlank()) Text(item.detail, style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Text("${item.count}", style = MaterialTheme.typography.titleMedium, color = LibraryInk)
}

// ------------------------------------------------------------------ Inventário

/** [scanButton] recebe o que fazer com cada código; no computador, o leitor USB digita direto no campo. */
@Composable
fun InventoryView(
    books: List<BookEntity>, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, onExport: (String, String) -> Unit,
    modifier: Modifier = Modifier, scanButton: (@Composable (onCode: (String) -> String) -> Unit)? = null
) {
    var shelfId by rememberSaveable { mutableStateOf<Int?>(null) }
    var running by rememberSaveable { mutableStateOf(false) }
    // Só os números ficam guardados: a conferência sobrevive a girar a tela e acompanha o acervo de agora.
    var seen by rememberSaveable { mutableStateOf(intArrayOf()) }
    var elsewhere by rememberSaveable { mutableStateOf(intArrayOf()) }
    fun inventory(): Inventory {
        val ids = positions.filter { it.shelfId == shelfId }.map { it.id }.toSet()
        return Inventory(if (shelfId == null) books else books.filter { it.posicaoEstanteId in ids }, books, seen.toList(), elsewhere.toList())
    }
    fun keep(value: Inventory) { seen = value.seen.toIntArray(); elsewhere = value.elsewhere.toIntArray() }
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    fun apply(result: Pair<Inventory, InventoryHit>): String {
        keep(result.first)
        val (text, good) = when (val h = result.second) {
            is InventoryHit.Found -> "“${h.book.title}” conferido." to true
            is InventoryHit.Again -> "“${h.book.title}” já tinha sido conferido." to true
            is InventoryHit.WrongPlace -> "“${h.book.title}” não é desta estante." to false
            is InventoryHit.Unknown -> h.message to false
        }
        message = text to good
        return text
    }
    val current = if (running) remember(seen, elsewhere, shelfId, books, positions) { inventory() } else null
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (current == null) {
            Text("Escolha o que conferir e leia o código de cada livro. No fim, você vê o que falta e o que está fora do lugar.", style = MaterialTheme.typography.bodyLarge, color = LibraryMuted)
            Section("O que conferir") {
                (listOf<ShelfEntity?>(null) + shelves).forEach { s ->
                    val ids = positions.filter { it.shelfId == s?.id }.map { it.id }.toSet()
                    val count = if (s == null) books.size else books.count { it.posicaoEstanteId in ids }
                    Row(
                        Modifier.fillMaxWidth().toggleable(shelfId == s?.id, role = Role.RadioButton) { shelfId = s?.id }.heightIn(min = 52.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(shelfId == s?.id, null)
                        Text(s?.name ?: "O acervo inteiro", style = MaterialTheme.typography.bodyLarge, color = LibraryInk, modifier = Modifier.weight(1f).padding(start = 10.dp))
                        Text(if (count == 1) "1 livro" else "$count livros", style = MaterialTheme.typography.bodyMedium, color = LibraryMuted)
                    }
                }
            }
            Button(
                onClick = { seen = intArrayOf(); elsewhere = intArrayOf(); message = null; running = true },
                enabled = books.isNotEmpty(), modifier = Modifier.heightIn(min = 50.dp).testTag("comecar_inventario")
            ) { Text("Começar") }
            return@Column
        }
        val total = current.expected.size
        Column {
            Text("${current.found.size} de $total ${if (total == 1) "conferido" else "conferidos"}", style = MaterialTheme.typography.headlineSmall, color = LibraryInk)
            LinearProgressIndicator(progress = { if (total == 0) 0f else current.found.size / total.toFloat() }, color = LibraryForest, trackColor = LibrarySurfaceAlt, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(8.dp))
        }
        fun submit() { if (code.isNotBlank()) { apply(current.scan(code)); code = "" } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                code, { code = it }, singleLine = true, label = { Text("Código do livro") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.weight(1f).testTag("codigo_inventario").onPreviewKeyEvent { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) { submit(); true } else false }
            )
            scanButton?.invoke { c -> apply(inventory().scan(c)) }
        }
        message?.let { (text, good) ->
            Text(text, style = MaterialTheme.typography.bodyLarge, color = if (good) StatusAvailableGreenText else StatusOverdueRedText, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        BookGroup("Fora do lugar", current.misplaced, "Livros lidos aqui que têm outro lugar marcado.", "Tirar") { keep(current.unmark(it.id)) }
        BookGroup("Falta conferir", current.missing, "O que sobrar aqui no fim está faltando na estante.", "Está aqui") { apply(current.mark(it)) }
        BookGroup("Emprestados", current.away, null, null) {}
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { onExport("educlib-inventario.csv", current.csv()) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Exportar resultado (CSV)") }
            OutlinedButton(onClick = { running = false; message = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Encerrar") }
        }
    }
}

@Composable
private fun BookGroup(title: String, books: List<BookEntity>, note: String?, action: String?, onAction: (BookEntity) -> Unit) {
    if (books.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    Section("$title · ${books.size}", note) {
        Column(Modifier.animateContentSize()) {
            (if (all) books else books.take(8)).forEach { b ->
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(b.title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(b.author, style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (action != null) TextButton(onClick = { onAction(b) }) { Text(action) }
                }
            }
            if (!all && books.size > 8) TextButton(onClick = { all = true }, modifier = Modifier.padding(start = 6.dp)) { Text("Ver os ${books.size}") }
        }
    }
}

// ------------------------------------------------------------------ Virada de ano

@Composable
fun SchoolYearView(borrowers: List<BorrowerEntity>, loans: List<LoanEntity>, onApply: (List<ClassMove>) -> Unit, modifier: Modifier = Modifier) {
    val moves = remember(borrowers) { mutableStateListOf<ClassMove>().apply { addAll(proposeMoves(borrowers)) } }
    var confirming by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (moves.isEmpty()) { Text("Cadastre alunos com turma para usar a virada de ano.", style = MaterialTheme.typography.bodyLarge, color = LibraryMuted); return@Column }
        Text("Confira para onde vai cada turma. Marque “Sai da escola” nas que se formam.", style = MaterialTheme.typography.bodyLarge, color = LibraryMuted)
        Section("Turmas") {
            moves.forEachIndexed { i, m ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.from, style = MaterialTheme.typography.titleMedium, color = LibraryInk)
                            Text(if (m.students == 1) "1 aluno" else "${m.students} alunos", style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
                        }
                        OutlinedTextField(
                            m.to.orEmpty(), { moves[i] = m.copy(to = it) }, enabled = m.to != null, singleLine = true, label = { Text(if (m.to == null) "Sai da escola" else "Vai para") },
                            modifier = Modifier.width(170.dp).semantics { contentDescription = "Nova turma de ${m.from}" }
                        )
                    }
                    Row(Modifier.toggleable(m.to == null, role = Role.Checkbox) { moves[i] = m.copy(to = if (it) null else nextClass(m.from)) }.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(m.to == null, null)
                        Text("Sai da escola", style = MaterialTheme.typography.bodyMedium, color = LibraryInk, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
        Button(onClick = { confirming = true }, enabled = moves.none { it.to?.isBlank() == true }, modifier = Modifier.heightIn(min = 50.dp)) { Text("Revisar e aplicar") }
    }
    if (confirming) {
        val preview = remember(moves.toList()) { turnYear(moves.toList(), borrowers, loans, emptyList()) }
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Virar o ano?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${preview.moved} ${if (preview.moved == 1) "aluno muda" else "alunos mudam"} de turma.")
                    if (preview.left.isNotEmpty()) Text("${preview.left.size} ${if (preview.left.size == 1) "cadastro será apagado" else "cadastros serão apagados"}, com foto e telefone. No histórico, o nome vira “$FORMER_READER”.")
                    if (preview.kept.isNotEmpty()) Text("Ficam, porque ainda estão com livros: " + preview.kept.take(6).joinToString { it.name } + if (preview.kept.size > 6) " e mais ${preview.kept.size - 6}." else ".")
                    Text("Isto não pode ser desfeito. Salve uma cópia de segurança antes.", fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = { Button(onClick = { confirming = false; onApply(moves.toList()) }, colors = ButtonDefaults.buttonColors(containerColor = StatusOverdueRedText, contentColor = Color.White)) { Text("Virar o ano") } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancelar") } }
        )
    }
}
