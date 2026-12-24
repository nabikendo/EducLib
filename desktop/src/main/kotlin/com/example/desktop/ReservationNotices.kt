package com.example.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notice.ReadyReservation
import com.example.notice.readyReservations
import com.example.notice.reservationNoticeText
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.StatusOverdueRedText

/**
 * Logo depois de uma devolução, em qualquer tela, abre a mensagem para o próximo da fila. Com mais de um
 * leitor a avisar, mostra a lista. As devoluções do modo balcão aparecem aqui quando alguém sai dele.
 */
@Composable
internal fun ReadyReservationsPrompt(data: LibraryData, store: LibraryStore, act: (String?, () -> Unit) -> Unit) {
    val reached by store.reached.collectAsState()
    if (reached.isEmpty()) return
    val ready = remember(data, reached) {
        readyReservations(data.books, data.reservations, data.borrowers, data.loans, System.currentTimeMillis(), store.overdueBlockDays).filter { it.id in reached }
    }
    var picked by remember { mutableStateOf<ReadyReservation?>(null) }
    val only = ready.singleOrNull()?.takeIf { it.blockReason == null }
    val current = picked ?: only
    when {
        current != null -> ReservationNoticeDialog(
            current, data, store, act,
            onOpened = { picked = null; store.dismissReached(setOf(current.id)) },
            onClose = { if (picked != null && only == null) picked = null else { picked = null; store.dismissReached(reached) } }
        )
        ready.isNotEmpty() -> ReadyReservationsDialog(ready, onPick = { picked = it }, onClose = { store.dismissReached(reached) })
    }
}

/** O aviso de uma reserva, pronto para enviar ao aluno ou ao responsável. */
@Composable
internal fun ReservationNoticeDialog(
    ready: ReadyReservation, data: LibraryData, store: LibraryStore, act: (String?, () -> Unit) -> Unit,
    onOpened: (() -> Unit)? = null, onClose: () -> Unit
) = key(ready.id) {
    // Outro leitor é outra mensagem e outro telefone: nada do anterior pode sobrar nos campos.
    WhatsAppNoticeDialog(
        target = ready,
        title = "Separe “${ready.title}” para ${ready.name}",
        text = { reservationNoticeText(ready, it) },
        onSavePhone = { phone ->
            val reader = ready.borrower?.let { b -> data.borrowers.firstOrNull { it.id == b.id } }
            if (reader != null) act("Telefone de ${reader.name} atualizado.") { store.saveBorrower(reader.copy(phone = phone)) }
        },
        onMessage = { act(it) {} },
        onClose = onClose,
        onOpened = onOpened ?: onClose
    )
}

/** Quem está na vez de cada livro. Cada um abre a sua mensagem; o bloqueado mostra o motivo no lugar do botão. */
@Composable
private fun ReadyReservationsDialog(ready: List<ReadyReservation>, onPick: (ReadyReservation) -> Unit, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text("Livros reservados") },
    text = {
        Column(
            Modifier.widthIn(min = 420.dp, max = 560.dp).heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Separe cada livro para quem está na vez. A mensagem já vem escrita, e nada é enviado sem você apertar enviar.", fontSize = 12.sp, color = LibraryMuted)
            ready.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title, fontWeight = FontWeight.SemiBold)
                        Text(listOfNotNull(item.name, item.loanClass, if (item.phone.isBlank()) "sem telefone" else null).joinToString(" · "), fontSize = 12.sp, color = LibraryMuted)
                        item.blockReason?.let { Text("$it Para passar a vez, cancele esta reserva em Reservas.", fontSize = 12.sp, color = StatusOverdueRedText) }
                    }
                    if (item.blockReason == null) TextButton(onClick = { onPick(item) }, modifier = Modifier.testTag("avisar_reserva_${item.id}")) { Text("Avisar") }
                }
            }
        }
    },
    confirmButton = { TextButton(onClick = onClose) { Text("Fechar") } }
)
