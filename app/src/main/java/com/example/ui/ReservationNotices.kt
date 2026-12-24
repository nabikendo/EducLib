package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.notice.ReadyReservation
import com.example.notice.readyReservations
import com.example.notice.reservationNoticeText
import com.example.ui.theme.StatusAvailableGreenBg
import com.example.ui.theme.StatusAvailableGreenText
import com.example.ui.theme.StatusOverdueRedText
import com.example.ui.theme.ThemeBorder
import com.example.ui.theme.ThemeOnBackground
import com.example.ui.theme.ThemePurplePrimary
import com.example.ui.theme.ThemeSecondaryText

/** As reservas que têm exemplar guardado agora, inclusive as de leitores bloqueados, com o motivo. */
@Composable
internal fun rememberReadyReservations(viewModel: LibraryViewModel): List<ReadyReservation> {
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val reservations by viewModel.reservations.collectAsStateWithLifecycle()
    val borrowers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val overdueBlockDays by viewModel.overdueBlockDays.collectAsStateWithLifecycle()
    return remember(books, reservations, borrowers, loans, overdueBlockDays) {
        readyReservations(books, reservations, borrowers, loans, System.currentTimeMillis(), overdueBlockDays)
    }
}

/**
 * Logo depois de uma devolução, em qualquer tela, abre a mensagem para o próximo da fila. Com mais de um
 * leitor a avisar, mostra a lista. As devoluções do modo balcão aparecem aqui quando alguém sai dele.
 */
@Composable
internal fun ReadyReservationsPrompt(viewModel: LibraryViewModel) {
    val reached by viewModel.reached.collectAsStateWithLifecycle()
    if (reached.isEmpty()) return
    // Só o que continua com exemplar: desfazer a devolução ou emprestar o livro tira o aviso.
    val ready = rememberReadyReservations(viewModel).filter { it.id in reached }
    var picked by remember { mutableStateOf<ReadyReservation?>(null) }
    val only = ready.singleOrNull()?.takeIf { it.blockReason == null }
    val current = picked ?: only
    when {
        current != null -> ReservationWhatsAppDialog(
            current, viewModel,
            onDismiss = { if (picked != null && only == null) picked = null else { picked = null; viewModel.dismissReached(reached) } },
            onOpened = { picked = null; viewModel.dismissReached(setOf(current.id)) }
        )
        ready.isNotEmpty() -> ReadyReservationsDialog(ready, onDismiss = { viewModel.dismissReached(reached) }, onPick = { picked = it })
    }
}

/** O aviso de uma reserva, pronto para enviar ao aluno ou ao responsável. */
@Composable
internal fun ReservationWhatsAppDialog(ready: ReadyReservation, viewModel: LibraryViewModel, onDismiss: () -> Unit, onOpened: () -> Unit = onDismiss) {
    val context = LocalContext.current
    // Outro leitor é outra mensagem e outro telefone: nada do anterior pode sobrar nos campos.
    key(ready.id) {
        WhatsAppNoticeDialog(
            target = ready,
            title = "Avisar sobre a reserva",
            subtitle = "Separe “${ready.title}” para ${ready.name} · ${loanClassLabel(ready.loanClass)}",
            text = { reservationNoticeText(ready, it) },
            onDismiss = onDismiss,
            onSavePhone = { phone -> viewModel.updateBorrowerPhone(context, ready.borrower, phone) },
            onOpened = onOpened
        )
    }
}

/** Faixa da lista de reservas que abre os avisos, um leitor por vez. */
@Composable
internal fun ReadyReservationsBanner(count: Int, onOpen: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = StatusAvailableGreenBg),
        shape = EducShapes.card
    ) {
        Row(modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (count == 1) "1 livro reservado já chegou" else "$count livros reservados já chegaram",
                    style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = StatusAvailableGreenText
                )
                Text("O aviso fica pronto, e você envia pelo WhatsApp.", style = MaterialTheme.typography.bodySmall, color = StatusAvailableGreenText)
            }
            Button(
                onClick = onOpen,
                colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary),
                shape = EducShapes.control,
                modifier = Modifier.heightIn(min = 44.dp).testTag("ready_reservations_open")
            ) { Text("Avisar", maxLines = 1) }
        }
    }
}

/** Quem está na vez de cada livro. Cada um abre a sua mensagem; o bloqueado mostra o motivo no lugar do botão. */
@Composable
internal fun ReadyReservationsDialog(ready: List<ReadyReservation>, onDismiss: () -> Unit, onPick: (ReadyReservation) -> Unit) {
    EducDialog(
        onDismiss = onDismiss,
        title = "Livros reservados",
        subtitle = "Separe cada livro para quem está na vez. A mensagem já vem escrita, e nada é enviado sem você tocar em enviar.",
        actions = { TextButton(onClick = onDismiss) { Text("Fechar", color = ThemeSecondaryText) } }
    ) {
        if (ready.isEmpty()) Text("Nenhum livro reservado esperando retirada.", style = MaterialTheme.typography.bodyMedium, color = ThemeSecondaryText)
        ready.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = ThemeOnBackground)
                    Text(
                        listOfNotNull(item.name, loanClassLabel(item.loanClass), if (item.phone.isBlank()) "sem telefone" else null).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = ThemeSecondaryText
                    )
                    item.blockReason?.let {
                        Text("$it Para passar a vez, cancele esta reserva em Reservas.", style = MaterialTheme.typography.bodySmall, color = StatusOverdueRedText)
                    }
                }
                if (item.blockReason == null) OutlinedButton(
                    onClick = { onPick(item) },
                    shape = EducShapes.control,
                    border = BorderStroke(1.dp, ThemeBorder),
                    modifier = Modifier.padding(start = 8.dp).heightIn(min = 44.dp).testTag("avisar_reserva_${item.id}")
                ) { Text("Avisar", color = ThemePurplePrimary, maxLines = 1) }
            }
        }
    }
}
