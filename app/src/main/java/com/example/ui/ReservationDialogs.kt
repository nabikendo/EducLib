package com.example.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.ReservationEntity
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ReserveBookDialog(book: BookEntity, viewModel: LibraryViewModel, onDismiss: () -> Unit, onConfirmReserve: (BorrowerEntity) -> Unit) {
    val borrowers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val overdueBlockDays by viewModel.overdueBlockDays.collectAsStateWithLifecycle()
    val now = remember { System.currentTimeMillis() }
    val options = remember(borrowers, loans, overdueBlockDays) { com.example.desk.readerOptions(borrowers, loans, now, overdueBlockDays) }
    var chosen by remember { mutableStateOf<List<com.example.desk.TokenOption>>(emptyList()) }
    val reader = chosen.firstOrNull()?.let { c -> borrowers.firstOrNull { it.id == c.id } }
    val blockReason = reader?.let { com.example.data.readerBlockReason(it, loans, now, overdueBlockDays) }
    val blocked = blockReason != null
    EducDialog(
        onDismiss = onDismiss,
        title = "Entrar na fila",
        subtitle = "${book.title} está esgotado. A reserva guarda o lugar do leitor na fila.",
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = ThemeSecondaryText) }
            Button(onClick = { reader?.let(onConfirmReserve) }, enabled = reader != null && !blocked, shape = EducShapes.control, modifier = Modifier.heightIn(min = 48.dp)) { Text("Reservar") }
        }
    ) {
        com.example.desk.TokenField("Leitor", "Nome, turma ou matrícula", options, chosen, { chosen = it }, single = true, startOpen = true, emptyText = "Nenhum leitor com esse nome.", tag = "reserva")
        blockReason?.let { EducNotice(text = it, danger = true) }
    }
}

@Composable
fun ReservationCard(
    reservation: ReservationEntity,
    bookAvailable: Boolean,
    borrowerPhone: String? = null,
    position: Int? = null,
    /** Por que o leitor não pode levar o livro agora (bloqueio por atraso), ou null. */
    blockReason: String? = null,
    onPromote: () -> Unit,
    onApprove: () -> Unit = {},
    onReject: () -> Unit = {},
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val shareContext = LocalContext.current
    var menuOpen by remember(reservation.id) { mutableStateOf(false) }
    val notifyWhatsApp: () -> Unit = {
        try {
            val number = borrowerPhone.orEmpty().replace(Regex("[^0-9]"), "")
            val text = "Olá ${reservation.borrowerName}, o livro '${reservation.bookTitle}' que você reservou na EducLib já está disponível! Por favor, venha retirá-lo o mais breve possível para não perder a reserva."
            val url = "https://api.whatsapp.com/send?phone=55$number&text=${java.net.URLEncoder.encode(text, "UTF-8")}"
            shareContext.startActivity(Intent(Intent.ACTION_VIEW).apply { data = android.net.Uri.parse(url) })
        } catch (e: Exception) {
            Toast.makeText(shareContext, "Erro ao abrir o WhatsApp", Toast.LENGTH_SHORT).show()
        }
    }
    val rejected = reservation.status == ReservationEntity.STATUS_REJECTED
    val waiting = reservation.status == ReservationEntity.STATUS_WAITING
    // Reserva de leitor bloqueado não vira empréstimo: o motivo aparece no lugar do botão Emprestar.
    val blocked = blockReason != null && !rejected

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = LibraryCardSurface),
        border = BorderStroke(0.5.dp, ThemeBorder),
        shape = EducShapes.card
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(StatusBorrowedAmberBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = reservation.borrowerName.take(2).uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = StatusBorrowedAmberText
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(reservation.borrowerName, style = MaterialTheme.typography.titleMedium, color = ThemeOnBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(loanClassLabel(reservation.borrowerClass), style = MaterialTheme.typography.bodySmall, color = ThemeSecondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Mais ações da reserva", tint = ThemeSecondaryText)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (bookAvailable && !rejected && !borrowerPhone.isNullOrBlank()) {
                            DropdownMenuItem(
                                text = { Text("Avisar no WhatsApp") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null) },
                                onClick = { menuOpen = false; notifyWhatsApp() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Cancelar reserva", color = StatusOverdueRedText) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = StatusOverdueRedText) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Column(modifier = Modifier.padding(end = 8.dp)) {
                Text(reservation.bookTitle, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = ThemeOnBackground)
                Text(listOfNotNull(position?.let { "${it}º na fila" }, "reservado em ${dateFormat.format(Date(reservation.requestDate))}").joinToString(" · ").replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall, color = ThemeSecondaryText)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = when {
                        rejected -> "Reserva rejeitada"
                        blocked -> "Leitor bloqueado por atraso"
                        reservation.status == ReservationEntity.STATUS_APPROVED -> "Aprovada, aguardando retirada"
                        bookAvailable -> "Exemplar disponível"
                        position != null && position > 1 -> "Aguardando a vez na fila"
                        else -> "Aguardando devolução de um exemplar"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        rejected || blocked -> StatusOverdueRedText
                        bookAvailable || reservation.status == ReservationEntity.STATUS_APPROVED -> StatusAvailableGreenText
                        else -> StatusBorrowedAmberText
                    }
                )
                if (blocked) {
                    Spacer(Modifier.height(8.dp))
                    EducNotice(text = blockReason!!, danger = true)
                }
            }

            if (waiting || (bookAvailable && !rejected && !blocked)) {
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth().padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (waiting) {
                        OutlinedButton(
                            onClick = onReject,
                            shape = EducShapes.control,
                            border = BorderStroke(1.dp, ThemeBorder),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) { Text("Rejeitar", color = StatusOverdueRedText, maxLines = 1) }
                        OutlinedButton(
                            onClick = onApprove,
                            shape = EducShapes.control,
                            border = BorderStroke(1.dp, ThemeBorder),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) { Text("Aprovar", color = ThemePurplePrimary, maxLines = 1) }
                    }
                    if (bookAvailable && !rejected && !blocked) {
                        Button(
                            onClick = onPromote,
                            colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary),
                            shape = EducShapes.control,
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) { Text("Emprestar", maxLines = 1) }
                    }
                }
            }
        }
    }
}
