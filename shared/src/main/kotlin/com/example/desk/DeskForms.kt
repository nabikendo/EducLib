package com.example.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.isBlocked
import com.example.data.isOf
import com.example.data.isOverdue
import com.example.data.overdueBlockReason
import com.example.data.DAY_MS
import com.example.data.ReservationEntity
import com.example.data.SchoolCalendar
import com.example.data.dayAt
import com.example.data.loanClassLabel
import com.example.data.loanDueDate
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.StatusOverdueRedBg
import com.example.ui.theme.StatusOverdueRedText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun Long.day() = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")).format(Date(this))

/** O que está sobre o balcão num empréstimo: um leitor, os livros e quantos de cada. */
@Stable
class LendState(initialBook: BookEntity? = null) {
    var reader by mutableStateOf<List<TokenOption>>(emptyList())
    var chosen by mutableStateOf(initialBook?.let { bookOptions(listOf(it)) }.orEmpty())
    var note by mutableStateOf<String?>(null)
    internal var readerQuery by mutableStateOf("")
    internal val quantities = mutableStateMapOf<Int, Int>()

    val items: List<DeskItem> by derivedStateOf { chosen.map { DeskItem(it.id, quantities[it.id] ?: 1) } }
    fun borrower(all: List<BorrowerEntity>) = reader.firstOrNull()?.let { r -> all.firstOrNull { it.id == r.id } }

    /** Põe no balcão o que a câmera leu. Devolve true se reconheceu. */
    fun scan(
        code: String, borrowers: List<BorrowerEntity>, books: List<BookEntity>, loans: List<LoanEntity>, now: Long,
        overdueBlockDays: Int = com.example.data.DEFAULT_OVERDUE_BLOCK_DAYS
    ): Boolean {
        when (val found = readCode(code, borrowers, books)) {
            is Scanned.Reader -> { reader = readerOptions(listOf(found.borrower), loans, now, overdueBlockDays); note = null; return true }
            is Scanned.Title -> {
                val option = bookOptions(listOf(found.book)).single()
                note = when {
                    chosen.any { it.id == option.id } -> "“${option.title}” já está na lista."
                    !option.enabled -> "“${option.title}” não tem exemplar disponível."
                    else -> { chosen = chosen + option; null }
                }
                return true
            }
            is Scanned.Ambiguous -> note = found.what
            Scanned.Unknown -> note = unknownCode(code)
        }
        return false
    }

    /** Por que o empréstimo não sai do jeito que está. Sem livro na lista, confere só o leitor. */
    internal fun refusal(
        borrower: BorrowerEntity, books: List<BookEntity>, loans: List<LoanEntity>, now: Long, studentLimit: Int,
        reservations: List<ReservationEntity>, overdueBlockDays: Int
    ): String? {
        if (items.isNotEmpty()) return deskRefusal(itemsFor(borrower), borrower, books, loans, now, studentLimit, reservations, overdueBlockDays)
        // Sem livro, a regra do livro para antes de olhar o bloqueio, e quem lê a carteirinha precisa saber já.
        if (borrower.isBlocked(now)) return "${borrower.name} está bloqueado(a) por atraso."
        overdueBlockReason(borrower, loans, now, overdueBlockDays)?.let { return it }
        return deskRefusal(listOf(DeskItem(-1)), borrower, books, loans, now, studentLimit, overdueBlockDays = overdueBlockDays)?.takeIf { it != "Livro não encontrado." }
    }

    /**
     * O mesmo que [scan], para a câmera: devolve o que ela mostra enquanto continua aberta. Quando há um problema, o motivo
     * inteiro fica em [note], para quem fecha a câmera ainda ver.
     */
    fun scanNext(
        code: String, borrowers: List<BorrowerEntity>, books: List<BookEntity>, loans: List<LoanEntity>, now: Long,
        studentLimit: Int = 0, reservations: List<ReservationEntity> = emptyList(),
        overdueBlockDays: Int = com.example.data.DEFAULT_OVERDUE_BLOCK_DAYS
    ): ScanReply {
        val before = chosen
        scan(code, borrowers, books, loans, now, overdueBlockDays)
        val read = readCode(code, borrowers, books)
        val book = (read as? Scanned.Title)?.book
        val who = this.borrower(borrowers)
        val next = when {
            who == null -> if (chosen.isEmpty()) null else "Leia a carteirinha ou outro livro"
            chosen.isEmpty() -> "Agora leia os livros"
            else -> "Leia outro livro ou toque em Concluir"
        }
        val tally = howManyBooks(chosen.size)
        fun reply(title: String, detail: String, kind: ScanReply.Kind = ScanReply.Kind.OK, then: String? = next) = ScanReply(title, detail, kind, book, then, tally)
        if (read is Scanned.Ambiguous) return problemReply(read.what, next, tally)
        if (read == Scanned.Unknown) return unknownReply(code, next, tally)
        // A câmera continua apontada para o mesmo livro: ler de novo o que já está na lista não é erro.
        val again = book != null && before.any { it.id == book.id }
        if (again) note = null
        if (note != null) return reply(book?.title.orEmpty(), "Não tem exemplar disponível", ScanReply.Kind.PROBLEM)
        // Isto não se resolve lendo mais livros.
        who?.let { refusal(it, books, loans, now, studentLimit, reservations, overdueBlockDays) }?.let { why ->
            return reply("Não dá para emprestar", why, ScanReply.Kind.PROBLEM, then = if (tally == null) "Leia outra carteirinha ou feche a câmera" else "Toque em Concluir para resolver na lista")
        }
        return when {
            again -> reply(book!!.title, "Já está na lista", ScanReply.Kind.AGAIN)
            book != null -> reply(book.title, if (who == null) "Na lista" else "Para ${who.name}")
            else -> reply(who!!.name, tally?.let { "$it na lista" } ?: readerOptions(listOf(who), loans, now, overdueBlockDays).single().detail)
        }
    }
}

/** "Mais de um livro tem este ISBN. Escolha pelo título." vira o título e a linha de baixo. */
private fun problemReply(text: String, next: String?, tally: String?): ScanReply =
    ScanReply(text.substringBefore(". ").removeSuffix("."), text.substringAfter(". ", ""), ScanReply.Kind.PROBLEM, next = next, tally = tally)

@Composable
fun LendForm(
    state: LendState,
    borrowers: List<BorrowerEntity>,
    books: List<BookEntity>,
    loans: List<LoanEntity>,
    studentDays: Long,
    teacherDays: Long,
    studentLimit: Int = 0,
    reservations: List<ReservationEntity> = emptyList(),
    overdueBlockDays: Int = com.example.data.DEFAULT_OVERDUE_BLOCK_DAYS,
    scanButton: (@Composable () -> Unit)? = null,
    startFocused: Boolean = false,
    onRegister: ((String) -> Unit)? = null,
    calendar: SchoolCalendar = SchoolCalendar.ALWAYS_OPEN,
    /** Uma janela dura segundos; o modo balcão fica aberto o dia todo e passa a hora certa. */
    now: Long = remember { System.currentTimeMillis() }
) {
    val readers = remember(borrowers, loans, overdueBlockDays, now) { readerOptions(borrowers, loans, now, overdueBlockDays) }
    val titles = remember(books) { bookOptions(books) }
    val borrower = state.borrower(borrowers)
    // Leitor USB: cada código cai no campo certo, seja qual for o campo em que o cursor está.
    val onCode = { code: String -> isDeskCode(code, borrowers, books).also { if (it) state.scan(code, borrowers, books, loans, now, overdueBlockDays) } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TokenField(
            "Leitor", if (borrowers.isEmpty()) "Nenhum leitor cadastrado" else "Nome, turma ou matrícula", readers, state.reader,
            { state.reader = it; state.note = null }, single = true, startOpen = state.reader.isEmpty() && state.chosen.isNotEmpty(),
            emptyText = "Nenhum leitor com esse nome.", tag = "leitor", onQueryChange = { state.readerQuery = it }, onCode = onCode, startFocused = startFocused, action = scanButton
        )
        if (onRegister != null && borrower == null && state.readerQuery.trim().length >= 3 && filterOptions(state.readerQuery, readers).isEmpty()) {
            TextButton(onClick = { onRegister(state.readerQuery.trim()) }) { Text("Cadastrar “${state.readerQuery.trim()}”", maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        TokenField("Livros", "Título, autor ou ISBN", titles, state.chosen, { state.chosen = it; state.note = null }, emptyText = "Nenhum livro com esse título.", tag = "livros", onCode = onCode)

        // Mais de um exemplar só faz sentido para professor, que leva para a turma.
        if (borrower != null && borrower.type != "Aluno") state.items.forEach { item ->
            val book = books.firstOrNull { it.id == item.bookId }
            if (book != null && book.availableQuantity > 1) Quantity(book, item.quantity) { state.quantities[book.id] = it }
        }
        val problem = state.note ?: borrower?.let { state.refusal(it, books, loans, now, studentLimit, reservations, overdueBlockDays) }
        if (problem != null) Problem(problem)
        else if (borrower != null && state.chosen.isNotEmpty()) {
            val days = if (borrower.type == "Aluno") studentDays else teacherDays
            val due = loanDueDate(borrower.loanClassLabel(), now, studentDays, teacherDays, calendar)
            // Quando o prazo pula um dia sem aula, diz qual: senão a conta dos dias parece errada.
            val skipped = calendar.closedReason(dayAt(now + days * DAY_MS))
            Text("Devolver até ${due.day()} ($days dias${skipped?.let { ", pulando $it" }.orEmpty()})", style = MaterialTheme.typography.bodyLarge, color = LibraryInk)
        }
    }
}

fun LendState.canLend(
    borrowers: List<BorrowerEntity>,
    books: List<BookEntity>,
    loans: List<LoanEntity>,
    studentLimit: Int = 0,
    reservations: List<ReservationEntity> = emptyList(),
    overdueBlockDays: Int = com.example.data.DEFAULT_OVERDUE_BLOCK_DAYS
): Boolean =
    borrower(borrowers).let { it != null && deskRefusal(items.map { i -> if (it.type == "Aluno") i.copy(quantity = 1) else i }, it, books, loans, System.currentTimeMillis(), studentLimit, reservations, overdueBlockDays) == null }

/** O que gravar: aluno leva sempre um exemplar de cada, mesmo que a quantidade tenha sido mexida antes de trocar o leitor. */
fun LendState.itemsFor(borrower: BorrowerEntity): List<DeskItem> = if (borrower.type == "Aluno") items.map { it.copy(quantity = 1) } else items

@Composable
private fun Problem(text: String) = Text(
    text, style = MaterialTheme.typography.bodyMedium, color = StatusOverdueRedText,
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StatusOverdueRedBg).padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite }
)

@Composable
private fun Quantity(book: BookEntity, value: Int, onChange: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(book.title, style = MaterialTheme.typography.bodyMedium, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${book.availableQuantity} disponíveis", style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
    }
    IconButton(onClick = { onChange(value - 1) }, enabled = value > 1, modifier = Modifier.size(44.dp)) { Icon(Icons.Outlined.Remove, contentDescription = "Menos um de ${book.title}") }
    Text("$value", style = MaterialTheme.typography.titleMedium, color = LibraryInk, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 32.dp))
    IconButton(onClick = { onChange(value + 1) }, enabled = value < book.availableQuantity, modifier = Modifier.size(44.dp)) { Icon(Icons.Outlined.Add, contentDescription = "Mais um de ${book.title}") }
}

/** Devolução: o leitor filtra os empréstimos dele, ou os livros são escolhidos direto. */
@Stable
class ReturnState {
    var reader by mutableStateOf<List<TokenOption>>(emptyList())
    var chosen by mutableStateOf<List<TokenOption>>(emptyList())
    var note by mutableStateOf<String?>(null)

    /** Livro lido antes da carteirinha quando mais de uma pessoa está com ele: a carteirinha resolve de quem é. */
    private var waitingBook: Int? = null

    fun scan(code: String, borrowers: List<BorrowerEntity>, books: List<BookEntity>, loans: List<LoanEntity>, now: Long): Boolean {
        when (val found = readCode(code, borrowers, books)) {
            is Scanned.Reader -> {
                val wasEmpty = chosen.isEmpty()
                val waiting = waitingBook
                pickReader(readerOptions(listOf(found.borrower), loans, now), loans, borrowers)
                val theirs = loans.filter { it.returnDate == null && it.isOf(found.borrower) }
                val read = theirs.filter { it.bookId == waiting && chosen.none { c -> c.id == it.id } }
                when {
                    theirs.isEmpty() -> note = "${found.borrower.name} não está com nenhum livro."
                    read.size == 1 -> chosen = chosen + loanOptions(read, now)
                    // Só um livro com a pessoa: já vem marcado, e quem confere aperta Devolver.
                    wasEmpty && theirs.size == 1 -> chosen = loanOptions(theirs, now)
                }
                return true
            }
            is Scanned.Title -> {
                val open = loans.filter { it.returnDate == null && it.bookId == found.book.id && (reader.isEmpty() || it.belongsTo(reader[0].id, borrowers)) }
                val fresh = open.filter { l -> chosen.none { it.id == l.id } }
                note = when {
                    open.isEmpty() -> "“${found.book.title}” não está emprestado" + (if (reader.isEmpty()) "." else " para este leitor.")
                    fresh.isEmpty() -> "“${found.book.title}” já está na lista."
                    // Dois alunos com o mesmo título: só quem devolve sabe de quem é este exemplar.
                    fresh.size > 1 -> { waitingBook = found.book.id; "Mais de um leitor está com “${found.book.title}”. Escolha o leitor primeiro ou leia a carteirinha." }
                    else -> { chosen = chosen + loanOptions(fresh, now); null }
                }
                return open.isNotEmpty()
            }
            is Scanned.Ambiguous -> note = found.what
            Scanned.Unknown -> note = unknownCode(code)
        }
        return false
    }

    /** Como em [LendState.scanNext]. Com tudo o que a pessoa tinha já marcado, a resposta encerra a câmera: falta só confirmar. */
    fun scanNext(code: String, borrowers: List<BorrowerEntity>, books: List<BookEntity>, loans: List<LoanEntity>, now: Long): ScanReply {
        val before = chosen
        val open = scan(code, borrowers, books, loans, now)
        val read = readCode(code, borrowers, books)
        val book = (read as? Scanned.Title)?.book
        val who = reader.firstOrNull()
        val left = if (who == null) -1 else loans.count { it.returnDate == null && it.belongsTo(who.id, borrowers) && chosen.none { c -> c.id == it.id } }
        val tally = howManyBooks(chosen.size)
        val next = when {
            who != null && left > 0 -> if (chosen.isEmpty()) "Leia os livros devolvidos" else "Leia os livros devolvidos ou toque em Concluir"
            chosen.isNotEmpty() -> "Leia o próximo ou toque em Concluir"
            else -> null
        }
        fun reply(title: String, detail: String, kind: ScanReply.Kind = ScanReply.Kind.OK, then: String? = next, done: Boolean = false) =
            ScanReply(title, detail, kind, book, then, tally, done)
        if (read is Scanned.Ambiguous) return problemReply(read.what, next, tally)
        if (read == Scanned.Unknown) return unknownReply(code, next, tally)
        if (book != null && !open) return reply(book.title, if (who == null) "Não está emprestado" else "Não está emprestado para ${who.title}", ScanReply.Kind.PROBLEM)
        if (book != null && waitingBook == book.id && note != null) {
            note = null
            return reply(book.title, "Mais de um leitor está com este livro.", ScanReply.Kind.AGAIN, then = "Leia a carteirinha de quem devolve")
        }
        val again = book != null && chosen.size == before.size && before.any { c -> loans.any { it.id == c.id && it.bookId == book.id } }
        if (again) note = null
        if (note != null) return reply(who?.title.orEmpty(), "Não está com nenhum livro", ScanReply.Kind.PROBLEM)
        return when {
            book == null -> reply(who!!.title, if (left == 0) marked(chosen.size) else if (chosen.isEmpty()) "Está com ${howManyBooks(left)}" else "${marked(chosen.size)}, ${if (left == 1) "falta 1" else "faltam $left"}", done = left == 0)
            again -> reply(book.title, "Já está marcado", ScanReply.Kind.AGAIN, done = left == 0)
            who == null -> reply(book.title, "De " + loans.first { it.id == chosen.last().id }.borrowerName)
            left == 0 -> reply(book.title, "Era o último livro de ${who.title}", done = true)
            else -> reply(book.title, (if (left == 1) "Falta 1 livro" else "Faltam $left livros") + " de ${who.title}")
        }
    }

    private fun marked(count: Int) = if (count == 1) "1 livro marcado" else "$count livros marcados"

    /** Trocar o leitor tira da lista o que não é dele, para não devolver o livro de outra pessoa. */
    fun pickReader(option: List<TokenOption>, loans: List<LoanEntity>, borrowers: List<BorrowerEntity>) {
        reader = option
        note = null
        waitingBook = null
        option.firstOrNull()?.let { r -> chosen = chosen.filter { c -> loans.firstOrNull { it.id == c.id }?.belongsTo(r.id, borrowers) == true } }
    }
}

private fun LoanEntity.belongsTo(readerId: Int, borrowers: List<BorrowerEntity>) = borrowers.firstOrNull { it.id == readerId }?.let { isOf(it) } == true

fun loanOptions(loans: List<LoanEntity>, now: Long): List<TokenOption> = loans.filter { it.returnDate == null }.sortedBy { it.dueDate }.map { l ->
    TokenOption(
        l.id, l.bookTitle + if (l.quantity > 1) " (${l.quantity})" else "", "${l.borrowerName} · até ${l.dueDate.day()}",
        alert = if (l.isOverdue(now)) "Atrasado" else null, keywords = l.borrowerClass
    )
}

@Composable
fun ReturnForm(
    state: ReturnState, borrowers: List<BorrowerEntity>, books: List<BookEntity>, loans: List<LoanEntity>,
    scanButton: (@Composable () -> Unit)? = null, startFocused: Boolean = false,
    now: Long = remember { System.currentTimeMillis() }
) {
    val onCode = { code: String -> isDeskCode(code, borrowers, books).also { if (it) state.scan(code, borrowers, books, loans, now) } }
    val active = remember(loans) { loans.filter { it.returnDate == null } }
    val readers = remember(borrowers, loans, now) { readerOptions(borrowers.filter { b -> active.any { it.isOf(b) } }, loans, now) }
    val options = remember(active, state.reader, now) { loanOptions(active.filter { state.reader.isEmpty() || it.belongsTo(state.reader[0].id, borrowers) }, now) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TokenField(
            "Leitor (opcional)", "Mostrar só os livros de alguém", readers, state.reader, { state.pickReader(it, loans, borrowers) },
            single = true, emptyText = "Ninguém com esse nome está com livros.", tag = "leitor", onCode = onCode, action = scanButton
        )
        TokenField("Livros devolvidos", "Título ou leitor", options, state.chosen, { state.chosen = it; state.note = null }, startOpen = true, emptyText = if (active.isEmpty()) "Nenhum livro emprestado." else "Nada encontrado.", tag = "devolvidos", onCode = onCode, startFocused = startFocused)
        if (options.size > 1 && state.reader.isNotEmpty() && state.chosen.size < options.size) {
            TextButton(onClick = { state.chosen = options }) { Text("Marcar os ${options.size} livros de ${state.reader[0].title}", maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        state.note?.let { Problem(it) }
        val late = state.chosen.count { it.alert != null }
        if (late > 0) Text(
            if (late == 1) "1 livro está atrasado: a devolução bloqueia o leitor pelos dias de atraso." else "$late livros estão atrasados: a devolução bloqueia os leitores pelos dias de atraso.",
            style = MaterialTheme.typography.bodyMedium, color = LibraryMuted
        )
    }
}
