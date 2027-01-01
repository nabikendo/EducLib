package com.example.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DEFAULT_OVERDUE_BLOCK_DAYS
import com.example.data.LoanEntity
import com.example.data.ReservationEntity
import com.example.data.SchoolCalendar
import com.example.data.loanClassLabel
import com.example.data.loanDueDate
import com.example.notice.titlesToSetAside
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.LibrarySage
import com.example.ui.theme.LibrarySurface
import com.example.ui.theme.StatusOverdueRedBg
import com.example.ui.theme.StatusOverdueRedText
import kotlinx.coroutines.delay

/** O aviso do rodapé. Não é data class: o mesmo texto duas vezes são dois avisos, e o tempo recomeça. */
class DeskNotice(val text: String, val problem: Boolean = false, val canUndo: Boolean = false)

/**
 * O que está sobre a mesa no modo balcão. No Android mora no ViewModel, para virar a tela ou voltar da
 * câmera não apagar os livros já lidos.
 */
@Stable
class DeskModeState {
    var returning by mutableStateOf(false)
        private set
    var lend by mutableStateOf(LendState())
        private set
    var giveBack by mutableStateOf(ReturnState())
        private set
    var notice by mutableStateOf<DeskNotice?>(null)
    var saving by mutableStateOf(false)

    /** Muda a cada pessoa atendida: os campos nascem de novo, vazios e com o cursor no primeiro. */
    internal var round by mutableIntStateOf(0)
        private set

    val isEmpty: Boolean get() = if (returning) giveBack.reader.isEmpty() && giveBack.chosen.isEmpty() else lend.reader.isEmpty() && lend.chosen.isEmpty()

    fun show(returning: Boolean) {
        if (this.returning == returning || saving) return
        this.returning = returning
        next(null)
    }

    /** Limpa a mesa para a próxima pessoa e mostra [notice]. */
    fun next(notice: DeskNotice?) {
        lend = LendState()
        giveBack = ReturnState()
        this.notice = notice
        round++
    }

    /** Devolve o cursor ao primeiro campo, para o leitor USB ter onde escrever. Com algo na mesa, não mexe. */
    fun refocus() { if (isEmpty) next(notice) }

    /** Começo do modo: nada do que ficou de outra vez. */
    fun reset() {
        returning = false
        saving = false
        next(null)
    }
}

/** O que dizer depois do empréstimo: quem levou, quanto e até quando. */
internal fun lentNotice(borrower: BorrowerEntity, items: List<DeskItem>, now: Long, studentDays: Long, teacherDays: Long, calendar: SchoolCalendar = SchoolCalendar.ALWAYS_OPEN): String {
    val copies = items.sumOf { it.quantity }
    return "${borrower.name} levou $copies ${if (copies == 1) "livro" else "livros"}. Devolver até ${loanDueDate(borrower.loanClassLabel(), now, studentDays, teacherDays, calendar).day()}."
}

/**
 * O que dizer depois da devolução. Se o livro é de alguém da fila, quem está no balcão precisa separá-lo.
 * Sem o nome de quem reservou: avisar essa pessoa é com a biblioteca, fora do modo balcão.
 */
internal fun returnedNotice(count: Int, reserved: List<String>): String {
    val returned = if (count == 1) "Livro devolvido." else "$count livros devolvidos."
    if (reserved.isEmpty()) return returned
    val titles = reserved.map { "“$it”" }
    return if (titles.size == 1) "$returned Separe ${titles[0]}: está reservado."
    else "$returned Separe ${titles.dropLast(1).joinToString(", ")} e ${titles.last()}: estão reservados."
}

private const val NOTICE_MS = 15_000L
private const val CLOCK_MS = 30_000L

/**
 * Modo balcão: a tela inteira só com empréstimo e devolução, para um monitor usar. São os mesmos
 * formulários e as mesmas regras das janelas Emprestar e Devolver (bloqueio, limite, fila de reservas);
 * não há cadastro, busca do acervo, relatórios nem ajustes. Quem chama protege a saída em [onExit].
 *
 * [onLend], [onReturn] e [onUndo] gravam e devolvem o motivo se não deu certo, ou null.
 * [camera] desenha o botão da câmera, onde houver uma; ele recebe o que fazer com cada código lido e o que mostrar em seguida.
 */
@Composable
fun DeskModeScreen(
    state: DeskModeState,
    borrowers: List<BorrowerEntity>,
    books: List<BookEntity>,
    loans: List<LoanEntity>,
    reservations: List<ReservationEntity>,
    studentDays: Long,
    teacherDays: Long,
    studentLimit: Int = 0,
    overdueBlockDays: Int = DEFAULT_OVERDUE_BLOCK_DAYS,
    onLend: (List<DeskItem>, Int, (String?) -> Unit) -> Unit,
    onReturn: (List<Int>, (String?) -> Unit) -> Unit,
    onUndo: ((String?) -> Unit) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    startFocused: Boolean = false,
    calendar: SchoolCalendar = SchoolCalendar.ALWAYS_OPEN,
    camera: (@Composable (onCode: (String) -> ScanReply) -> Unit)? = null
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(CLOCK_MS); now = System.currentTimeMillis() } }
    // O aviso traz o nome de um aluno: não fica na tela até a próxima pessoa chegar.
    LaunchedEffect(state.notice) { state.notice?.let { shown -> delay(NOTICE_MS); if (state.notice === shown) state.notice = null } }

    fun lend() {
        val borrower = state.lend.borrower(borrowers) ?: return
        val items = state.lend.itemsFor(borrower)
        state.saving = true
        onLend(items, borrower.id) { refusal ->
            state.saving = false
            if (refusal != null) state.lend.note = refusal
            else state.next(DeskNotice(lentNotice(borrower, items, System.currentTimeMillis(), studentDays, teacherDays, calendar)))
        }
    }
    fun giveBack() {
        val ids = state.giveBack.chosen.map { it.id }
        val reserved = titlesToSetAside(ids, loans, books, reservations)
        state.saving = true
        onReturn(ids) { refusal ->
            state.saving = false
            if (refusal != null) state.giveBack.note = refusal
            else state.next(DeskNotice(returnedNotice(ids.size, reserved), canUndo = true))
        }
    }

    Box(modifier.fillMaxSize().background(LibraryPaper), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
            // O título rola junto: num celular deitado, ou com o teclado aberto, a altura é dos campos.
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Balcão", style = MaterialTheme.typography.headlineLarge, color = LibraryInk, modifier = Modifier.weight(1f).semantics { heading() })
                    TextButton(onClick = onExit, enabled = !state.saving, modifier = Modifier.heightIn(min = 48.dp).testTag("sair_balcao")) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Sair", modifier = Modifier.padding(start = 8.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ModeCard("Emprestar", Icons.Outlined.ArrowUpward, !state.returning, "balcao_emprestar", Modifier.weight(1f)) { state.show(returning = false) }
                    ModeCard("Devolver", Icons.Outlined.ArrowDownward, state.returning, "balcao_devolver", Modifier.weight(1f)) { state.show(returning = true) }
                }
                camera?.invoke { code ->
                    val read = System.currentTimeMillis()
                    if (state.returning) state.giveBack.scanNext(code, borrowers, books, loans, read)
                    else state.lend.scanNext(code, borrowers, books, loans, read, studentLimit, reservations, overdueBlockDays)
                }
                key(state.round) {
                    if (state.returning) ReturnForm(state.giveBack, borrowers, books, loans, startFocused = startFocused, now = now)
                    else LendForm(state.lend, borrowers, books, loans, studentDays, teacherDays, studentLimit, reservations, overdueBlockDays, startFocused = startFocused, calendar = calendar, now = now)
                }
            }
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                state.notice?.let { shown ->
                    Notice(shown) {
                        onUndo { problem ->
                            state.notice = DeskNotice(problem ?: "Devolução desfeita.", problem = problem != null)
                            state.refocus()
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!state.isEmpty) OutlinedButton(onClick = { state.next(null) }, enabled = !state.saving, modifier = Modifier.heightIn(min = 56.dp).testTag("limpar_balcao")) { Text("Limpar") }
                    if (state.returning) {
                        val count = state.giveBack.chosen.size
                        Confirm(if (count > 1) "Devolver $count livros" else "Devolver", !state.saving && count > 0, "confirmar_devolucao", Modifier.weight(1f), ::giveBack)
                    } else {
                        val count = state.lend.items.size
                        Confirm(
                            if (count > 1) "Emprestar $count livros" else "Emprestar",
                            !state.saving && state.lend.canLend(borrowers, books, loans, studentLimit, reservations, overdueBlockDays), "confirmar_emprestimo", Modifier.weight(1f), ::lend
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Confirm(text: String, enabled: Boolean, tag: String, modifier: Modifier, onClick: () -> Unit) =
    Button(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 56.dp).testTag(tag)) { Text(text, style = MaterialTheme.typography.titleMedium) }

@Composable
private fun ModeCard(title: String, icon: ImageVector, selected: Boolean, tag: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.fillMaxHeight().clip(shape).background(if (selected) LibrarySage else LibrarySurface)
            .border(2.dp, if (selected) LibraryForest else Color.Transparent, shape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .testTag(tag).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) LibraryForestDeep else LibraryMuted, modifier = Modifier.size(26.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = if (selected) LibraryForestDeep else LibraryInk)
    }
}

@Composable
private fun Notice(notice: DeskNotice, onUndo: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (notice.problem) StatusOverdueRedBg else LibrarySage).heightIn(min = 52.dp).padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(
        notice.text, style = MaterialTheme.typography.bodyLarge, color = if (notice.problem) StatusOverdueRedText else LibraryForestDeep,
        modifier = Modifier.weight(1f).padding(vertical = 10.dp).testTag("aviso_balcao").semantics { liveRegion = LiveRegionMode.Polite }
    )
    if (notice.canUndo) TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = 48.dp).testTag("desfazer_balcao")) { Text("Desfazer", color = LibraryForestDeep) }
}
