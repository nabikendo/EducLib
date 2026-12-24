package com.example.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BookEntity
import com.example.data.ReservationEntity
import com.example.data.queuePosition
import com.example.data.reservationRefusal
import com.example.data.readerBlockReason
import com.example.data.borrowerIn
import com.example.desk.TokenField
import com.example.desk.TokenOption
import com.example.desk.readerOptions
import com.example.notice.ReadyReservation
import com.example.ui.isFuzzyMatch
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.StatusAvailableGreenText
import com.example.ui.theme.StatusBorrowedAmberText
import com.example.ui.theme.StatusOverdueRedText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Fila de reservas no computador, com as mesmas regras do app Android (shared/ReservationRules.kt):
 * entrar na fila quando o livro está esgotado, aprovar, rejeitar e passar a reserva para empréstimo.
 */

private fun Long.day() = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")).format(Date(this))

/** Lista de reservas da tela de Empréstimos: aprovadas e em espera primeiro, rejeitadas no fim. */
@Composable
internal fun ReservationList(
    data: LibraryData,
    store: LibraryStore,
    query: String,
    act: (String?, () -> Unit) -> Unit,
    undoable: (String, () -> Unit) -> Unit
) {
    val booksById = remember(data.books) { data.books.associateBy { it.id } }
    var notice by remember { mutableStateOf<ReadyReservation?>(null) }
    notice?.let { ReservationNoticeDialog(it, data, store, act) { notice = null } }
    val shown = remember(data.reservations, query) {
        data.reservations
            .filter { query.isBlank() || isFuzzyMatch(query, it.bookTitle) || isFuzzyMatch(query, it.borrowerName) }
            .sortedWith(compareBy({ it.status == ReservationEntity.STATUS_REJECTED }, { it.bookTitle.lowercase() }, { queuePosition(it, data.reservations) ?: 0 }, { it.requestDate }))
    }
    if (shown.isEmpty()) {
        Text(
            if (data.reservations.isEmpty()) "Nenhuma reserva. Quando um livro estiver esgotado, use Reservar no Acervo para pôr o leitor na fila."
            else "Nada encontrado.",
            color = LibraryMuted
        )
        return
    }
    LazyColumn {
        items(shown, key = { it.id }) { r ->
            val position = queuePosition(r, data.reservations)
            val available = booksById[r.bookId]?.availableQuantity ?: 0
            // Há exemplar para esta reserva só se sobra um depois de atender quem está na frente.
            val hasCopy = position != null && available >= position
            // Reserva de leitor bloqueado por atraso não vira empréstimo: o motivo aparece no lugar do botão.
            val blockReason = if (r.status == ReservationEntity.STATUS_REJECTED) null
                else r.borrowerIn(data.borrowers)?.let { readerBlockReason(it, data.loans, System.currentTimeMillis(), store.overdueBlockDays) }
            val (state, color) = when {
                r.status == ReservationEntity.STATUS_REJECTED -> "Rejeitada" to StatusOverdueRedText
                blockReason != null -> "Leitor bloqueado por atraso" to StatusOverdueRedText
                r.status == ReservationEntity.STATUS_APPROVED -> (if (hasCopy) "Aprovada · exemplar disponível" else "Aprovada · aguardando devolução") to StatusAvailableGreenText
                hasCopy -> "Exemplar disponível" to StatusAvailableGreenText
                available > 0 -> "Aguardando a vez na fila" to StatusBorrowedAmberText
                else -> "Aguardando devolução de um exemplar" to StatusBorrowedAmberText
            }
            RowCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.bookTitle, fontWeight = FontWeight.SemiBold, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${r.borrowerName} · ${r.borrowerClass}", fontSize = 12.sp, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(position?.let { "${it}º na fila" }, "reservado em ${r.requestDate.day()}", state).joinToString(" · ").replaceFirstChar { it.uppercase() },
                            fontSize = 12.sp, color = color
                        )
                        blockReason?.let { Text(it, fontSize = 12.sp, color = StatusOverdueRedText) }
                    }
                    if (r.status == ReservationEntity.STATUS_WAITING) {
                        TextButton(onClick = { act("Reserva de ${r.borrowerName} rejeitada.") { store.setReservationStatus(r.id, ReservationEntity.STATUS_REJECTED) } }) {
                            Text("Rejeitar", color = StatusOverdueRedText)
                        }
                        TextButton(onClick = { act("Reserva de ${r.borrowerName} aprovada.") { store.setReservationStatus(r.id, ReservationEntity.STATUS_APPROVED) } }) {
                            Text("Aprovar")
                        }
                    }
                    if (hasCopy && blockReason == null) TextButton(onClick = { notice = ReadyReservation(r, r.borrowerIn(data.borrowers), book = booksById[r.bookId]) }) { Text("Avisar") }
                    if (hasCopy && blockReason == null) Button(onClick = { act("Empréstimo registrado para ${r.borrowerName}. Boa leitura!") { store.promoteReservation(r.id) } }) { Text("Emprestar") }
                    IconButton(onClick = { undoable("Reserva de ${r.borrowerName} cancelada.") { store.cancelReservation(r.id) } }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Cancelar reserva de ${r.borrowerName}")
                    }
                }
            }
        }
    }
}

/** Põe um leitor na fila de um livro esgotado. */
@Composable
internal fun ReserveDialog(book: BookEntity, data: LibraryData, store: LibraryStore, act: (String?, () -> Unit) -> Unit, onClose: () -> Unit) {
    val now = remember { System.currentTimeMillis() }
    val options = remember(data.borrowers, data.loans) { readerOptions(data.borrowers, data.loans, now, store.overdueBlockDays) }
    var chosen by remember { mutableStateOf<List<TokenOption>>(emptyList()) }
    val reader = chosen.firstOrNull()?.let { c -> data.borrowers.firstOrNull { it.id == c.id } }
    val problem = reader?.let { reservationRefusal(book, it, data.reservations, data.loans, now, store.overdueBlockDays) }
    val waiting = remember(data.reservations, book.id) { com.example.data.bookQueue(data.reservations, book.id).size }
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.padding(bottom = LocalKeyboardSpace.current),
        title = { Text("Reservar “${book.title}”") },
        text = {
            Column(Modifier.width(500.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (waiting == 0) "Não há exemplar disponível. A reserva guarda o primeiro lugar na fila."
                    else "Não há exemplar disponível. ${if (waiting == 1) "Já há 1 leitor" else "Já há $waiting leitores"} na fila; a reserva entra depois.",
                    color = LibraryMuted
                )
                TokenField("Leitor", if (data.borrowers.isEmpty()) "Nenhum leitor cadastrado" else "Nome, turma ou matrícula", options, chosen, { chosen = it }, single = true, startOpen = true, emptyText = "Nenhum leitor com esse nome.", tag = "reserva")
                problem?.let { Text(it, color = StatusOverdueRedText) }
            }
        },
        confirmButton = {
            Button(enabled = reader != null && problem == null, onClick = {
                act("${reader!!.name} entrou na fila de “${book.title}”.") { store.reserve(book.id, reader.id); onClose() }
            }) { Text("Reservar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}
