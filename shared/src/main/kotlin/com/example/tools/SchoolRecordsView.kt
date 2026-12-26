package com.example.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.ClosedPeriod
import com.example.data.LoanEntity
import com.example.data.dayAt
import com.example.data.dayLabel
import com.example.data.loansDueOnClosedDays
import com.example.data.newUid
import com.example.data.parseDate
import com.example.data.partsOf
import com.example.desk.TokenField
import com.example.desk.TokenOption
import com.example.desk.bookOptions
import com.example.ui.theme.*

private val TALL = Modifier.heightIn(min = 48.dp)

@Composable
private fun Problem(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = StatusOverdueRedText, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })

// ------------------------------------------------------------------ Dias sem aula

/** "20/12 a 31/01, todo ano" ou "01/07/2027 a 31/07/2027". */
fun ClosedPeriod.label(): String {
    fun short(day: Long) = if (yearly) partsOf(day).let { (_, m, d) -> "%02d/%02d".format(java.util.Locale.ROOT, d, m) } else dayLabel(day)
    return (if (from == to) short(from) else "${short(from)} a ${short(to)}") + if (yearly) ", todo ano" else ""
}

/**
 * Os dias em que a escola não abre. [onChange] recebe a mudança a aplicar nas anotações guardadas, e não o resultado:
 * a sincronização pode ter trazido outra enquanto a tela estava aberta. [onMoveDue] passa os prazos que caem nesses dias.
 */
@Composable
fun SchoolCalendarView(
    records: SchoolRecords, loans: List<LoanEntity>, onChange: ((SchoolRecords, Long) -> SchoolRecords) -> Unit, onMoveDue: () -> Unit, modifier: Modifier = Modifier
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val waiting = remember(records, loans) { loansDueOnClosedDays(loans, records.calendar, System.currentTimeMillis()).size }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Section("Prazo de devolução", "Vale para sábado, domingo, feriado nacional, Carnaval, Corpus Christi e os períodos abaixo. O prazo que cairia num desses dias passa para o próximo dia de aula.") {
            Row(
                Modifier.fillMaxWidth().toggleable(records.rule.on, role = Role.Switch) { on -> onChange { r, now -> r.withRule(on, now) } }.heightIn(min = 56.dp).padding(horizontal = 16.dp).testTag("pular_dias"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pular os dias sem aula", style = MaterialTheme.typography.bodyLarge, color = LibraryInk, modifier = Modifier.weight(1f))
                EducSwitch(records.rule.on, null)
            }
        }
        if (waiting > 0) Section("Empréstimos já feitos") {
            Text(
                if (waiting == 1) "1 empréstimo vence num dia sem aula." else "$waiting empréstimos vencem em dias sem aula.",
                style = MaterialTheme.typography.bodyLarge, color = LibraryInk, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            TextButton(onClick = onMoveDue, modifier = TALL.padding(horizontal = 4.dp).testTag("passar_prazos")) { Text(if (waiting == 1) "Passar para o próximo dia de aula" else "Passar todos para o próximo dia de aula") }
        }
        Section("Férias, recessos e feriados daqui", if (records.rule.on) null else "Só valem com a chave acima ligada.") {
            if (records.closedDays.isEmpty()) Text("Nenhum período ainda.", style = MaterialTheme.typography.bodyLarge, color = LibraryMuted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            records.closedDays.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
                        Text(c.period.name, style = MaterialTheme.typography.bodyLarge, color = LibraryInk)
                        Text(c.period.label(), style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
                    }
                    TextButton(onClick = { onChange { r, now -> r.closed.firstOrNull { it.uid == c.uid }?.let { r.without(it, now) } ?: r } }, modifier = TALL.semantics { contentDescription = "Tirar ${c.period.name}" }) { Text("Tirar") }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { adding = true }, modifier = TALL.testTag("novo_periodo")) { Text("Incluir período") }
            val known = records.closedDays.mapTo(HashSet()) { it.uid }
            if (tocantinsHolidays(0).any { it.uid !in known }) OutlinedButton(
                onClick = { onChange { r, now -> tocantinsHolidays(now).fold(r) { all, h -> if (all.closedDays.any { it.uid == h.uid }) all else all.with(h.copy(updatedAt = maxOf(now, (all.closed.firstOrNull { it.uid == h.uid }?.updatedAt ?: 0) + 1))) } } },
                modifier = TALL.testTag("feriados_to")
            ) { Text("Incluir feriados do Tocantins") }
        }
    }
    if (adding) PeriodDialog(onDismiss = { adding = false }) { period -> adding = false; onChange { r, now -> r.with(ClosedDays(newUid(), period, now)) } }
}

@Composable
private fun PeriodDialog(onDismiss: () -> Unit, onAdd: (ClosedPeriod) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var yearly by rememberSaveable { mutableStateOf(false) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val first = parseDate(from)
    // Um feriado de um dia só: o segundo campo pode ficar vazio.
    val last = if (to.isBlank()) first else parseDate(to)
    val problem = closedPeriodProblem(name, first, last, yearly)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Período sem aula") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it.take(SchoolRecords.MAX_NAME) }, singleLine = true, label = { Text("Nome") }, placeholder = { Text("Férias de julho") }, modifier = Modifier.fillMaxWidth().testTag("periodo_nome"))
                OutlinedTextField(from, { from = it.take(10) }, singleLine = true, label = { Text("Primeiro dia") }, placeholder = { Text("01/07/2027") }, modifier = Modifier.fillMaxWidth().testTag("periodo_inicio"))
                OutlinedTextField(to, { to = it.take(10) }, singleLine = true, label = { Text("Último dia") }, supportingText = { Text("Vazio se for um dia só") }, modifier = Modifier.fillMaxWidth().testTag("periodo_fim"))
                Row(Modifier.fillMaxWidth().toggleable(yearly, role = Role.Checkbox) { yearly = it }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(yearly, null)
                    Text("Repete todo ano na mesma data", style = MaterialTheme.typography.bodyLarge, color = LibraryInk, modifier = Modifier.padding(start = 10.dp))
                }
                if (tried && problem != null) Problem(problem)
            }
        },
        confirmButton = {
            Button(onClick = { if (problem == null && first != null && last != null) onAdd(ClosedPeriod(name.trim(), first, last, yearly)) else tried = true }, modifier = Modifier.testTag("guardar_periodo")) { Text("Incluir") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

// ------------------------------------------------------------------ Baixas

/** O que a pessoa disse sobre os exemplares que saíram. */
class WriteOffRequest(val bookId: Int, val copies: Int, val reason: WriteOffReason, val note: String)

/**
 * As baixas do acervo e o formulário para dar outra. [onRecover] desfaz uma delas quando o exemplar aparece.
 * As duas ações devolvem o motivo se não deu certo, ou null.
 */
@Composable
fun WriteOffsView(
    records: SchoolRecords, books: List<BookEntity>, onWriteOff: (WriteOffRequest, (String?) -> Unit) -> Unit, onRecover: (WriteOff, (String?) -> Unit) -> Unit,
    onExport: (String, String) -> Unit, modifier: Modifier = Modifier, scanButton: (@Composable () -> Unit)? = null
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var recovering by remember { mutableStateOf<WriteOff?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val all = records.activeWriteOffs
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text("Livros que saíram do acervo porque se perderam, estragaram ou foram doados. A baixa tira o exemplar da contagem e deixa o motivo registrado.", style = MaterialTheme.typography.bodyLarge, color = LibraryMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { adding = true }, enabled = books.any { it.availableQuantity > 0 }, modifier = TALL.testTag("dar_baixa")) { Text("Dar baixa") }
            if (all.isNotEmpty()) OutlinedButton(onClick = { onExport("educlib-baixas.csv", writeOffsCsv(all)) }, modifier = TALL) { Text("Exportar (CSV)") }
        }
        problem?.let { Problem(it) }
        if (all.isEmpty()) Text("Nenhuma baixa registrada.", style = MaterialTheme.typography.bodyLarge, color = LibraryMuted)
        all.groupBy { yearOf(it.date) }.forEach { (year, list) ->
            Section("$year", writeOffSummary(list)) {
                list.forEach { w ->
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
                            Text(w.title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("${w.reason.label} · ${if (w.copies == 1) "1 exemplar" else "${w.copies} exemplares"} · ${dayLabel(dayAt(w.date))}", style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
                            if (w.note.isNotEmpty()) Text(w.note, style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
                        }
                        TextButton(onClick = { recovering = w }, modifier = TALL.semantics { contentDescription = "“${w.title}” voltou ao acervo" }) { Text("Voltou") }
                    }
                }
            }
        }
    }
    if (adding) WriteOffDialog(books, null, onDismiss = { adding = false }, scanButton = scanButton) { request, done -> onWriteOff(request) { refusal -> done(refusal); if (refusal == null) { adding = false; problem = null } } }
    recovering?.let { w ->
        AlertDialog(
            onDismissRequest = { recovering = null },
            title = { Text("O livro voltou?") },
            text = { Text("“${w.title}” volta a contar com mais ${if (w.copies == 1) "1 exemplar" else "${w.copies} exemplares"}, e esta baixa sai da lista.") },
            confirmButton = { Button(onClick = { recovering = null; onRecover(w) { problem = it } }, modifier = Modifier.testTag("confirmar_volta")) { Text("Voltou ao acervo") } },
            dismissButton = { TextButton(onClick = { recovering = null }) { Text("Cancelar") } }
        )
    }
}

/** "3 perdidos, 1 doado" */
internal fun writeOffSummary(list: List<WriteOff>): String = WriteOffReason.entries.mapNotNull { reason ->
    list.filter { it.reason == reason }.sumOf { it.copies }.takeIf { it > 0 }?.let { n ->
        if (reason == WriteOffReason.OTHER) "$n por outro motivo" else "$n ${reason.label.lowercase()}${if (n == 1) "" else "s"}"
    }
}.joinToString(", ")

fun writeOffsCsv(list: List<WriteOff>): String = "\uFEFFData;Livro;Autor;Exemplares;Motivo;Observação\r\n" + list.joinToString("") { w ->
    listOf(dayLabel(dayAt(w.date)), w.title, w.author, "${w.copies}", w.reason.label, w.note).joinToString(";", postfix = "\r\n") { com.example.data.csvCell(it) }
}

/**
 * Baixa de um livro. Com [book] nulo, a pessoa escolhe; com ele, a janela já abre no livro. [lent] é quantos estão com o
 * leitor quando a baixa vem de um empréstimo: aí o que se conta são esses, e não os da estante.
 */
@Composable
fun WriteOffDialog(
    books: List<BookEntity>, book: BookEntity?, onDismiss: () -> Unit, lent: Int? = null, scanButton: (@Composable () -> Unit)? = null,
    onConfirm: (WriteOffRequest, (String?) -> Unit) -> Unit
) {
    var chosen by remember { mutableStateOf(emptyList<TokenOption>()) }
    var copies by rememberSaveable { mutableStateOf("${lent ?: 1}") }
    var reason by rememberSaveable { mutableStateOf(WriteOffReason.LOST) }
    var note by rememberSaveable { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val options = remember(books, book) { if (book == null) bookOptions(books) else emptyList() }
    val current = book ?: chosen.firstOrNull()?.let { c -> books.firstOrNull { it.id == c.id } }
    fun confirm() {
        val n = copies.toIntOrNull() ?: 0
        problem = if (lent != null) "Diga de 1 a $lent.".takeIf { n !in 1..lent } else writeOffRefusal(current, n)
        if (problem != null || current == null) return
        saving = true
        onConfirm(WriteOffRequest(current.id, n, reason, note)) { refusal -> saving = false; problem = refusal }
    }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(if (lent != null) "Livro perdido ou danificado" else "Dar baixa") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (book != null) Text("“${book.title}”" + if (lent != null) ". O empréstimo é encerrado e o exemplar sai do acervo." else "", style = MaterialTheme.typography.bodyLarge, color = LibraryInk)
                else TokenField("Livro", "Título, autor ou ISBN", options, chosen, { chosen = it; problem = null }, single = true, emptyText = "Nenhum livro com esse título.", tag = "livro_baixa", action = scanButton)
                Text("O que aconteceu", style = MaterialTheme.typography.titleSmall, color = LibraryInk)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WriteOffReason.entries.filter { lent == null || it != WriteOffReason.DONATED }.forEach { r -> FilterChip(reason == r, { reason = r }, label = { Text(r.label) }, modifier = Modifier.testTag("motivo_${r.code}")) }
                }
                val most = lent ?: current?.availableQuantity ?: 1
                if (most > 1) OutlinedTextField(
                    copies, { copies = it.filter(Char::isDigit).take(4); problem = null }, singleLine = true, label = { Text("Quantos exemplares (de $most)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth().testTag("baixa_quantos")
                )
                OutlinedTextField(note, { note = it.take(SchoolRecords.MAX_NOTE) }, label = { Text("Observação (opcional)") }, supportingText = { Text("Não escreva o nome do aluno: ela vai na planilha.") }, modifier = Modifier.fillMaxWidth().testTag("baixa_observacao"))
                problem?.let { Problem(it) }
            }
        },
        confirmButton = { Button(onClick = ::confirm, enabled = !saving, modifier = Modifier.testTag("confirmar_baixa")) { Text("Dar baixa") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancelar") } }
    )
}

// ------------------------------------------------------------------ Metas

/** O quanto já foi lido: a barra só aparece quando há meta. */
@Composable
internal fun GoalBar(progress: GoalProgress, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth()) {
    progress.share?.let { share ->
        Box(Modifier.padding(vertical = 5.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(LibrarySurfaceAlt)) {
            Box(Modifier.fillMaxWidth(share).fillMaxHeight().clip(CircleShape).background(LibraryForest))
        }
    }
    Text(progress.summary(), style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
}

/** A meta do ano de cada turma. [onGoal] recebe a turma, o ano e quantos livros; zero tira a meta. */
@Composable
internal fun GoalsSection(loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, records: SchoolRecords, onGoal: (String, Int, Int) -> Unit) {
    val year = remember { yearOf(System.currentTimeMillis()) }
    // Uma linha por turma, mesmo que ela esteja escrita de dois jeitos nos cadastros.
    val rooms = remember(borrowers) { borrowers.filter { it.type == "Aluno" && it.classRoom.isNotBlank() }.map { it.classRoom.trim() }.groupBy(::roomKey).values.map { it.groupingBy { r -> r }.eachCount().maxBy { e -> e.value }.key }
        .sortedWith(compareBy({ Regex("\\d+").find(it)?.value?.toIntOrNull() ?: Int.MAX_VALUE }, { it.lowercase() })) }
    val progress = remember(loans, borrowers, records, rooms) { rooms.map { it to goalProgress(it, year, loans, borrowers, records) } }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    if (rooms.isEmpty()) return
    Section("Metas de leitura de $year", "Conta os livros que os alunos da turma devolveram neste ano. A meta também aparece no painel do professor.") {
        progress.forEach { (room, p) ->
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
                    Text(room, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    GoalBar(p)
                }
                TextButton(onClick = { editing = room }, modifier = TALL.semantics { contentDescription = "${if (p.goal == null) "Criar" else "Mudar"} a meta da turma $room" }.testTag("meta_$room")) { Text(if (p.goal == null) "Criar meta" else "Mudar") }
            }
        }
    }
    editing?.let { room ->
        val current = progress.firstOrNull { it.first == room }?.second
        var text by rememberSaveable(room) { mutableStateOf(current?.goal?.toString().orEmpty()) }
        val books = text.toIntOrNull() ?: 0
        fun save() { onGoal(room, year, books); editing = null }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Meta da turma $room") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        text, { text = it.filter(Char::isDigit).take(5) }, singleLine = true, label = { Text("Livros em $year, a turma toda") },
                        supportingText = {
                            val students = current?.students ?: 0
                            Text(if (books > 0 && students > 0) "Dá ${String.format(java.util.Locale.forLanguageTag("pt-BR"), "%.1f", books / students.toFloat())} por aluno" else "Vazio para ficar sem meta")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }),
                        modifier = Modifier.fillMaxWidth().testTag("meta_livros")
                    )
                }
            },
            confirmButton = { Button(onClick = ::save, modifier = Modifier.testTag("guardar_meta")) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancelar") } }
        )
    }
}

// ------------------------------------------------------------------ Sugestões de leitura

/** Livros para oferecer ao leitor agora. Não aparece se não há o que sugerir. */
@Composable
internal fun ReadingTips(tips: List<ReadingTip>) {
    if (tips.isEmpty()) return
    Column(Modifier.fillMaxWidth().testTag("sugestoes_leitura")) {
        Section("Para ler em seguida", "Só livros que estão na biblioteca agora e que o leitor ainda não pegou.") {
            tips.forEach { t ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).semantics(mergeDescendants = true) {}) {
                    Text(t.book.title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOf(t.book.author.trim(), t.why).filter { it.isNotEmpty() && (it === t.why || it !in t.why) }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
