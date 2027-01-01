package com.example.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.BookEntity
import com.example.data.LoanEntity
import com.example.data.ReservationEntity
import com.example.data.borrowerIn
import com.example.ar.LibraryScanActivity
import com.example.map.LibraryMap3DDialog
import com.example.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/** O resumo na ficha, com o livro como está agora: quem abriu a ficha pode ter uma cópia de antes de o resumo chegar. */
@Composable
internal fun BookSummary(book: BookEntity, viewModel: LibraryViewModel) {
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val current = remember(books, book) { books.firstOrNull { it.id == book.id } ?: book }
    com.example.summary.SummarySection(current, AppPrefs.findSummaries, viewModel::findSummary, { viewModel.writeSummary(book.id, it) })
}

// ============================================
// NEW FEATURE: RICH BOOK DETAILS DIALOGUE
// ============================================

@Composable
fun BookDetailsDialog(
    book: BookEntity,
    viewModel: LibraryViewModel,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onLoan: () -> Unit
) {
    val context = LocalContext.current
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val readers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    val overdueBlockDays by viewModel.overdueBlockDays.collectAsStateWithLifecycle()
    val reservations by viewModel.reservations.collectAsStateWithLifecycle()
    
    val bookLoans = remember(loans, book.id) {
        loans.filter { it.bookId == book.id }
    }
    var writingOff by rememberSaveable(book.id) { mutableStateOf(false) }
    if (writingOff) com.example.tools.WriteOffDialog(listOf(book), book, onDismiss = { writingOff = false }) { request, done ->
        // A ficha fecha junto: ela ainda mostraria a quantidade de antes, e o "Desfazer" aparece na tela de trás.
        viewModel.writeOff(context, request) { refusal -> done(refusal); if (refusal == null) { writingOff = false; onDismiss() } }
    }
    // Fila na ordem de atendimento: aprovadas primeiro, depois as que esperam; rejeitadas ficam fora.
    val bookReservations = remember(reservations, book.id) {
        com.example.data.bookQueue(reservations, book.id)
    }
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    var showPartialReturnDialog by remember { mutableStateOf<LoanEntity?>(null) }
    var showReserveDialog by remember { mutableStateOf(false) }
    var showFichaEtiqueta by remember { mutableStateOf(false) }
    var showBookMap by remember { mutableStateOf(false) }

    val allShelves by viewModel.shelves.collectAsStateWithLifecycle()
    val allPositions by viewModel.positions.collectAsStateWithLifecycle()
    val placeText = com.example.map.bookPlaceText(book, allShelves, allPositions)

    var menuOpen by remember { mutableStateOf(false) }
    val shareBook: () -> Unit = {
                            val statusLabel = if (book.availableQuantity > 0) {
                                "${book.availableQuantity} de ${book.totalQuantity} disponíveis"
                            } else if (book.totalQuantity == 0) {
                                "Sem exemplares"
                            } else {
                                "Todos emprestados"
                            }
                            
                            val text = """
                                📖 *EducLib - Informações de Livro* 📖
                                
                                📌 *Título:* ${book.title}
                                👤 *Autor:* ${book.author}
                                🗄️ *Gênero:* ${book.genre.ifBlank { "Não informado" }}
                                📍 *Localização:* $placeText
                                📅 *Ano:* ${if (book.year > 0) book.year else "Não informado"}
                                📊 *Status:* $statusLabel
                                
                                _Consulte nosso catálogo local na biblioteca para realizar reserva ou retirada._
                            """.trimIndent()
                            
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, text)
                                type = "text/plain"
                            }
                            val shareIntent = Intent.createChooser(sendIntent, "Compartilhar Livro")
                            context.startActivity(shareIntent)
                        }
    val dueFormat = remember { SimpleDateFormat("dd/MM", Locale.getDefault()) }
    val openLoans = bookLoans.filter { it.returnDate == null }
    val pastLoans = bookLoans.filter { it.returnDate != null }.sortedByDescending { it.returnDate }.take(15)

    EducDialog(
        onDismiss = onDismiss,
        title = book.title,
        subtitle = book.author,
        maxWidth = 620.dp,
        modifier = Modifier.testTag("book_details_dialog"),
        headerTrailing = {
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Mais ações do livro", tint = ThemeSecondaryText)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Editar livro") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        onClick = { menuOpen = false; onEdit() }
                    )
                    DropdownMenuItem(
                        text = { Text("Compartilhar") },
                        leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                        onClick = { menuOpen = false; shareBook() }
                    )
                    DropdownMenuItem(
                        text = { Text("Ficha e etiquetas") },
                        leadingIcon = { Icon(Icons.Outlined.QrCode, contentDescription = null) },
                        onClick = { menuOpen = false; showFichaEtiqueta = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Ver no mapa 3D") },
                        leadingIcon = { Icon(Icons.Outlined.ViewInAr, contentDescription = null) },
                        onClick = { menuOpen = false; showBookMap = true }
                    )
                    if (book.availableQuantity > 0) DropdownMenuItem(
                        text = { Text("Dar baixa") },
                        leadingIcon = { Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = null) },
                        onClick = { menuOpen = false; writingOff = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Excluir livro", color = StatusOverdueRedText) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = StatusOverdueRedText) },
                        onClick = {
                            menuOpen = false
                            viewModel.deleteBook(context, book, onDeleted = onDismiss)
                        }
                    )
                }
            }
        },
        actions = {
            TextButton(onClick = onDismiss) { Text("Fechar", color = ThemeSecondaryText) }
            if (book.availableQuantity > 0) {
                Button(
                    onClick = { onDismiss(); onLoan() },
                    colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary),
                    shape = EducShapes.control,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Emprestar") }
            } else {
                Button(
                    onClick = { showReserveDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary),
                    shape = EducShapes.control,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Entrar na fila") }
            }
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                modifier = Modifier
                    .size(width = 96.dp, height = 128.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bookSpineTone(book.title, book.author))
            ) {
                val photoModel: Any? = if (!book.photoPath.isNullOrEmpty()) {
                    if (book.photoPath.startsWith("http")) book.photoPath
                    else {
                        val file = File(book.photoPath)
                        if (file.exists()) file else null
                    }
                } else null
                if (photoModel != null) {
                    AsyncImage(model = photoModel, contentDescription = book.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Text(
                        text = book.genre.ifBlank { "Livro" },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 4.dp, bottom = 8.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                Text(listOfNotNull(book.genre, book.year.takeIf { it > 0 }?.toString()).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyLarge, color = ThemeOnBackground)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Place, contentDescription = null, tint = ThemeSecondaryText, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(placeText, style = MaterialTheme.typography.bodyMedium, color = ThemeSecondaryText)
                }
                Text(
                    text = when {
                        book.totalQuantity == 0 -> "Sem exemplares"
                        book.availableQuantity <= 0 -> "Esgotado"
                        book.availableQuantity == book.totalQuantity -> "${book.availableQuantity} disponíveis"
                        else -> "${book.availableQuantity} de ${book.totalQuantity} disponíveis"
                    }.replace("1 disponíveis", "1 disponível"),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (book.availableQuantity > 0) StatusAvailableGreenText else StatusOverdueRedText
                )
            }
        }

        BookSummary(book, viewModel)

        if (bookReservations.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Fila de espera (${bookReservations.size})", style = MaterialTheme.typography.titleSmall, color = ThemeSecondaryText)
                bookReservations.forEachIndexed { index, reservation ->
                    val blockReason = reservation.borrowerIn(readers)?.let { com.example.data.readerBlockReason(it, loans, System.currentTimeMillis(), overdueBlockDays) }
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LibraryPaper).padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(reservation.borrowerName, style = MaterialTheme.typography.bodyLarge, color = ThemeOnBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val approved = reservation.status == ReservationEntity.STATUS_APPROVED
                            Text(
                                "${index + 1}º · ${if (approved) "aprovada, aguardando retirada" else "reservado em ${dueFormat.format(Date(reservation.requestDate))}"}",
                                style = MaterialTheme.typography.bodySmall, color = if (approved) StatusAvailableGreenText else ThemeSecondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (blockReason != null) Text(blockReason, style = MaterialTheme.typography.bodySmall, color = StatusOverdueRedText)
                        }
                        // Os exemplares disponíveis vão para quem está na frente da fila; leitor bloqueado não leva.
                        if (book.availableQuantity > index && blockReason == null) {
                            FilledTonalButton(
                                onClick = {
                                    viewModel.promoteReservationToLoan(context, reservation) { refusal ->
                                        Toast.makeText(context, refusal ?: "Empréstimo registrado.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(containerColor = LibrarySage, contentColor = LibraryForestDeep),
                                modifier = Modifier.heightIn(min = 40.dp)
                            ) { Text("Emprestar") }
                        }
                        IconButton(
                            onClick = {
                                viewModel.deleteReservation(context, reservation.id)
                            },
                            modifier = Modifier.size(44.dp)
                        ) { Icon(Icons.Outlined.Close, contentDescription = "Cancelar reserva de ${reservation.borrowerName}", tint = ThemeSecondaryText) }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Empréstimos", style = MaterialTheme.typography.titleSmall, color = ThemeSecondaryText)
            if (bookLoans.isEmpty()) {
                Text("Este livro ainda não foi emprestado.", style = MaterialTheme.typography.bodyMedium, color = ThemeSecondaryText)
            }
            (openLoans + pastLoans).forEach { loan ->
                val isLoanOverdue = loan.returnDate == null && loan.calculatedIsOverdue()
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LibraryPaper).padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(loan.borrowerName, style = MaterialTheme.typography.bodyLarge, color = ThemeOnBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = when {
                                loan.returnDate != null -> "Devolvido em ${dateFormat.format(Date(loan.returnDate))}"
                                isLoanOverdue -> "Atrasado · prazo era ${dateFormat.format(Date(loan.dueDate))}"
                                else -> "Devolver até ${dateFormat.format(Date(loan.dueDate))}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                loan.returnDate != null -> StatusAvailableGreenText
                                isLoanOverdue -> StatusOverdueRedText
                                else -> ThemeSecondaryText
                            }
                        )
                    }
                    if (loan.returnDate == null) {
                        FilledTonalButton(
                            onClick = {
                                if (loan.quantity > 1) {
                                    showPartialReturnDialog = loan
                                } else {
                                    viewModel.returnBook(context, loan.id, 1) { success ->
                                        if (success) Toast.makeText(context, "Livro recebido!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (isLoanOverdue) StatusOverdueRedBg else LibrarySage,
                                contentColor = if (isLoanOverdue) StatusOverdueRedText else LibraryForestDeep
                            ),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) { Text("Receber") }
                    }
                }
            }
        }
    }

    showPartialReturnDialog?.let { loan ->
        PartialReturnDialog(
            loan = loan,
            onDismiss = { showPartialReturnDialog = null },
            onConfirm = { quantityToReturn ->
                showPartialReturnDialog = null
                viewModel.returnBook(context, loan.id, quantityToReturn) { success ->
                    if (success) {
                        Toast.makeText(context, "Devolução parcial registrada!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showReserveDialog) {
        ReserveBookDialog(
            book = book,
            viewModel = viewModel,
            onDismiss = { showReserveDialog = false },
            onConfirmReserve = { reader ->
                viewModel.createReservation(context, book.id, reader) { refusal ->
                    Toast.makeText(context, refusal ?: "${reader.name} entrou na fila.", if (refusal == null) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
                }
                showReserveDialog = false
            }
        )
    }

    if (showFichaEtiqueta) {
        FichaEtiquetaDialog(
            book = book,
            onDismiss = { showFichaEtiqueta = false }
        )
    }

    if (showBookMap) {
        val mapBooks by viewModel.books.collectAsStateWithLifecycle()
        val mapShelves by viewModel.shelves.collectAsStateWithLifecycle()
        val mapPositions by viewModel.positions.collectAsStateWithLifecycle()
        LibraryMap3DDialog(
            shelves = mapShelves,
            positions = mapPositions,
            books = mapBooks,
            initialBookId = book.id,
            onSaveShelf = { viewModel.updateShelfLayout(it) },
            onScanRequest = { context.startActivity(Intent(context, LibraryScanActivity::class.java)) },
            onDismiss = { showBookMap = false }
        )
    }
}
