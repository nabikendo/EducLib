package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.CircleShape
import com.example.data.borrowerIn
import com.example.data.daysLate
import com.example.data.renewalRefusal
import com.example.data.renewals
import com.example.data.renewedDueDate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BookEntity
import com.example.data.LoanEntity
import com.example.data.BorrowerEntity
import com.example.data.ReservationEntity
import com.example.notice.NoticeRecipient
import com.example.notice.NoticeTarget
import com.example.notice.OverdueGroup
import com.example.notice.ReadyReservation
import com.example.notice.overdueGroupFor
import com.example.notice.overdueGroups
import com.example.notice.overdueNoticeText
import com.example.notice.phoneProblem
import com.example.notice.savesPhoneToCadastro
import com.example.notice.whatsAppLink
import com.example.notice.whatsAppNumber
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

// --- TAB 2: CIRCULATION/LOANS ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoansTab(viewModel: LibraryViewModel) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isTablet = maxWidth >= 600.dp
    val gridCells = if (isTablet) GridCells.Adaptive(minSize = 340.dp) else GridCells.Fixed(1)
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    // O acervo inteiro: uma busca aberta no Acervo esconderia daqui os exemplares livres.
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val records by viewModel.records.collectAsStateWithLifecycle()
    var lost by remember { mutableStateOf<LoanEntity?>(null) }
    val reservations by viewModel.reservations.collectAsStateWithLifecycle()
    val allBorrowers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    val overdueBlockDays by viewModel.overdueBlockDays.collectAsStateWithLifecycle()
    val context = LocalContext.current
    
    // "Todos", "Pendentes", "Atrasados", "Reservas"
    var loanFilter by rememberSaveable { mutableStateOf("Pendentes") }
    var loanSearchQuery by rememberSaveable { mutableStateOf("") }
    val studentDays by viewModel.studentLoanDays.collectAsStateWithLifecycle()
    val teacherDays by viewModel.teacherLoanDays.collectAsStateWithLifecycle()
    var lending by remember { mutableStateOf(false) }
    var lent by remember { mutableStateOf<List<LoanEntity>>(emptyList()) }
    if (lent.isNotEmpty()) LoanLabelsDialog(lent, books) { lent = emptyList() }
    var receiving by remember { mutableStateOf(false) }
    var openingDesk by remember { mutableStateOf(false) }
    var showPartialReturnDialog by remember { mutableStateOf<LoanEntity?>(null) }
    var noticeGroup by remember { mutableStateOf<OverdueGroup?>(null) }
    var noticeList by remember { mutableStateOf(false) }
    var readyList by remember { mutableStateOf(false) }
    var noticeReady by remember { mutableStateOf<ReadyReservation?>(null) }
    val ready by viewModel.readyReservations.collectAsStateWithLifecycle()
    val overdueReaders = remember(loans, allBorrowers) { overdueGroups(loans, allBorrowers, System.currentTimeMillis()) }

    val filteredLoans = remember(loans, loanFilter, loanSearchQuery) {
        val baseList = when (loanFilter) {
            "Atrasados" -> loans.filter { it.calculatedIsOverdue() }
            "Pendentes" -> loans.filter { it.returnDate == null }
            else -> loans
        }
        if (loanSearchQuery.isBlank()) {
            baseList
        } else {
            baseList.filter {
                it.bookTitle.contains(loanSearchQuery, ignoreCase = true) ||
                it.borrowerName.contains(loanSearchQuery, ignoreCase = true) ||
                it.borrowerClass.contains(loanSearchQuery, ignoreCase = true)
            }
        }
    }

    if (openingDesk) DeskModeStartDialog(viewModel) { openingDesk = false }
    if (lending) LendDialog(viewModel) { lending = false }
    if (receiving) ReturnDialog(viewModel) { receiving = false }
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    ReportScroll("Empréstimos", grid)
    LazyVerticalGrid(
        state = grid,
        columns = gridCells,
        contentPadding = PaddingValues(top = 20.dp, bottom = barRoom()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        // 1. Header label
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            ScreenHeader(
                title = "Empréstimos",
                subtitle = run {
                    val open = loans.count { it.returnDate == null }
                    val late = loans.count { it.returnDate == null && it.calculatedIsOverdue() }
                    when {
                        open == 0 -> "Nenhum livro emprestado"
                        late == 1 -> "$open em aberto, 1 atrasado"
                        late > 1 -> "$open em aberto, $late atrasados"
                        else -> "$open em aberto, todos em dia"
                    }
                },
                // No celular o título ocupa a linha: lá o modo balcão abre por Ajustes.
                trailing = if (isTablet) ({
                    TextButton(onClick = { openingDesk = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Modo balcão") }
                }) else null
            )
        }

        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            DeskButtons(loans.any { it.returnDate == null }, { lending = true }, { receiving = true })
        }

        // 3. Search Bar
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            EducSearchField(
                value = loanSearchQuery,
                onValueChange = { loanSearchQuery = it },
                placeholder = "Livro, leitor ou turma",
                modifier = Modifier.testTag("search_loans_input")
            )
        }

        // 4. Dynamic Filter Chips
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            EducFilterRow(
                options = listOf("Pendentes", "Atrasados", "Reservas", "Todos"),
                selected = loanFilter,
                onSelect = { loanFilter = it },
                labelFor = {
                    when (it) {
                        "Pendentes" -> "Em aberto"
                        "Reservas" -> "Reservas"
                        "Todos" -> "Histórico"
                        else -> it
                    }
                }
            )
        }

        // 5. Lists or Empty States
        if (loanFilter == "Reservas") {
            if (reservations.isEmpty()) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    EducEmptyState(
                        icon = Icons.Outlined.Schedule,
                        title = "Nenhuma reserva",
                        message = "Uma reserva é criada quando o livro procurado está emprestado."
                    )
                }
            } else {
                val toCall = ready.count { it.blockReason == null }
                if (toCall > 0) {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        ReadyReservationsBanner(count = toCall, onOpen = { readyList = true })
                    }
                }
                items(reservations, key = { it.id }) { reservation ->
                    val book = books.find { it.id == reservation.bookId }
                    val reader = reservation.borrowerIn(allBorrowers)
                    val position = com.example.data.queuePosition(reservation, reservations)
                    ReservationCard(
                        reservation = reservation,
                        // Há exemplar para esta reserva só se sobra um depois de atender quem está na frente.
                        bookAvailable = position != null && (book?.availableQuantity ?: 0) >= position,
                        position = position,
                        reader = reader,
                        onNotify = ready.firstOrNull { it.id == reservation.id && it.blockReason == null }?.let { r -> { noticeReady = r } },
                        blockReason = reader?.let { com.example.data.readerBlockReason(it, loans, System.currentTimeMillis(), overdueBlockDays) },
                        onPromote = {
                            viewModel.promoteReservationToLoan(context, reservation, onLent = { if (AppPrefs.loanLabel) lent = it }) { refusal ->
                                Toast.makeText(context, refusal ?: "Empréstimo registrado.", Toast.LENGTH_LONG).show()
                            }
                        },
                        onApprove = {
                            viewModel.setReservationStatus(context, reservation, ReservationEntity.STATUS_APPROVED) { success ->
                                if (!success) Toast.makeText(context, "Não foi possível aprovar esta reserva.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onReject = {
                            viewModel.setReservationStatus(context, reservation, ReservationEntity.STATUS_REJECTED) { success ->
                                if (!success) Toast.makeText(context, "Não foi possível rejeitar esta reserva.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDelete = {
                            viewModel.deleteReservation(context, reservation.id)
                        }
                    )
                }
            }
        } else {
            if (filteredLoans.isEmpty()) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    EducEmptyState(
                        icon = Icons.Outlined.SwapHoriz,
                        title = when (loanFilter) {
                            "Atrasados" -> "Nenhum atraso"
                            "Pendentes" -> "Nenhum livro emprestado"
                            else -> "Nenhum empréstimo registrado"
                        },
                        message = when (loanFilter) {
                            "Atrasados" -> "Todos os leitores estão em dia."
                            "Pendentes" -> "Os empréstimos em aberto aparecem aqui."
                            else -> "Toque em Emprestar para registrar o primeiro."
                        }
                    )
                }
            } else {
                if (loanFilter == "Atrasados" && overdueReaders.isNotEmpty()) {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        OverdueNoticeBanner(readers = overdueReaders.size, onOpen = { noticeList = true })
                    }
                }
                items(filteredLoans, key = { it.id }) { loan ->
                    val matchingBorrower = loan.borrowerIn(allBorrowers)
                    val borrowerPhone = matchingBorrower?.phone
                    val matchingBook = books.find { it.id == loan.bookId }
                    LoanCard(
                        loan = loan,
                        renewalCount = loan.renewals(studentDays, teacherDays, records.calendar),
                        book = matchingBook,
                        borrower = matchingBorrower,
                        borrowerPhone = borrowerPhone,
                        renewalRefusal = renewalRefusal(loan, matchingBook, matchingBorrower, reservations, System.currentTimeMillis()),
                        onRenew = {
                            viewModel.renewLoan(context, loan.id) { refusal ->
                                if (refusal == null) {
                                    Toast.makeText(context, "Empréstimo renovado até ${SimpleDateFormat("dd/MM", Locale.getDefault()).format(Date(renewedDueDate(loan.dueDate, records.calendar)))}.", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, refusal, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onReturn = {
                            if (loan.quantity > 1) {
                                showPartialReturnDialog = loan
                            } else {
                                viewModel.returnBook(context, loan.id, 1) { success ->
                                    if (!success) {
                                        Toast.makeText(context, "Não foi possível registrar a devolução.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        onDelete = {
                            viewModel.deleteLoan(context, loan)
                        },
                        onWriteOff = { lost = loan }.takeIf { matchingBook != null },
                        onAlertWhatsApp = {
                            noticeGroup = overdueGroupFor(loan, loans, allBorrowers, System.currentTimeMillis())
                        }
                    )
                }
            }
        }
    }

    lost?.let { loan ->
        com.example.tools.WriteOffDialog(books, books.find { it.id == loan.bookId }, onDismiss = { lost = null }, lent = loan.quantity) { request, done ->
            viewModel.writeOff(context, request, loan.id) { refusal -> done(refusal); if (refusal == null) lost = null }
        }
    }

    showPartialReturnDialog?.let { loan ->
        PartialReturnDialog(
            loan = loan,
            onDismiss = { showPartialReturnDialog = null },
            onConfirm = { quantityToReturn ->
                showPartialReturnDialog = null
                viewModel.returnBook(context, loan.id, quantityToReturn) { success ->
                    if (!success) {
                        Toast.makeText(context, "Não foi possível registrar a devolução parcial.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    noticeGroup?.let { group ->
        OverdueWhatsAppDialog(
            group = group,
            onDismiss = { noticeGroup = null },
            onSavePhone = { phone -> viewModel.updateBorrowerPhone(context, group.borrower, phone) }
        )
    }
    noticeReady?.let { r -> ReservationWhatsAppDialog(r, viewModel, onDismiss = { noticeReady = null }) }
    if (readyList && noticeReady == null) ReadyReservationsDialog(ready, onDismiss = { readyList = false }, onPick = { noticeReady = it })
    if (noticeList && noticeGroup == null) {
        OverdueNoticesDialog(
            groups = overdueReaders,
            onDismiss = { noticeList = false },
            onPick = { noticeGroup = it }
        )
    }
    }
}

/**
 * O empréstimo guarda a turma com o vínculo na frente ("Aluno - 8º A", "Prof - 6º ao 9º ano").
 * Na tela mostramos só o que ajuda a achar a pessoa, sem repetir "Turma Aluno - …".
 */
internal fun loanClassLabel(borrowerClass: String): String = when {
    borrowerClass.startsWith("Aluno - ") -> "Turma ${borrowerClass.removePrefix("Aluno - ")}"
    borrowerClass.startsWith("Prof - ") -> "Professor · ${borrowerClass.removePrefix("Prof - ")}"
    else -> "Turma $borrowerClass"
}

/** A foto do leitor no cartão; sem foto, as iniciais. */
@Composable
internal fun ReaderBadge(borrower: BorrowerEntity?, name: String, background: Color, ink: Color) {
    if (!borrower?.photoUri.isNullOrBlank()) BorrowerAvatar(photoUri = borrower?.photoUri, name = name, size = 40.dp, borderWidth = 1.dp)
    else Box(Modifier.size(40.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
        Text(name.take(2).uppercase(), style = MaterialTheme.typography.labelLarge, color = ink)
    }
}

@Composable
fun LoanCard(
    loan: LoanEntity,
    renewalCount: Int,
    book: BookEntity? = null,
    borrower: BorrowerEntity? = null,
    borrowerPhone: String? = null,
    /** Por que não dá para renovar agora, ou null. O motivo aparece no lugar do botão Renovar. */
    renewalRefusal: String? = null,
    onRenew: () -> Unit,
    onReturn: () -> Unit,
    onDelete: () -> Unit,
    /** O livro se perdeu ou estragou com o leitor. */
    onWriteOff: (() -> Unit)? = null,
    onAlertWhatsApp: (() -> Unit)? = null
) {
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val shortFormat = remember { SimpleDateFormat("dd/MM", Locale.getDefault()) }
    val isOverdue = loan.calculatedIsOverdue()
    val shareContext = LocalContext.current
    var menuOpen by remember(loan.id) { mutableStateOf(false) }
    var labeling by remember(loan.id) { mutableStateOf(false) }
    if (labeling) LoanLabelsDialog(listOf(loan), listOfNotNull(book)) { labeling = false }
    val daysLate = remember(loan.dueDate) {
        loan.daysLate(System.currentTimeMillis())
    }


    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = LibraryCardSurface),
        border = BorderStroke(if (isOverdue) 1.dp else 0.5.dp, if (isOverdue) StatusOverdueRedText.copy(alpha = 0.55f) else ThemeBorder),
        shape = EducShapes.card
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp)) {
            // Leitor + menu de ações
            Row(verticalAlignment = Alignment.CenterVertically) {
                ReaderBadge(borrower, loan.borrowerName, if (isOverdue) StatusOverdueRedBg else LibrarySage, if (isOverdue) StatusOverdueRedText else LibraryForestDeep)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = loan.borrowerName,
                        style = MaterialTheme.typography.titleMedium,
                        color = ThemeOnBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val extra = buildList {
                        add(loanClassLabel(loan.borrowerClass))
                        if (loan.quantity > 1) add("${loan.quantity} exemplares")
                        if (renewalCount > 0 && loan.returnDate == null) add("renovado ${renewalCount}x")
                    }.joinToString(" · ")
                    Text(
                        text = extra,
                        style = MaterialTheme.typography.bodySmall,
                        color = ThemeSecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Mais ações deste empréstimo", tint = ThemeSecondaryText)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (loan.returnDate == null) DropdownMenuItem(
                            text = { Text("Etiqueta para o livro") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, contentDescription = null) },
                            modifier = Modifier.testTag("loan_label_btn_${loan.id}"),
                            onClick = { menuOpen = false; labeling = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Imprimir comprovante (PDF)") },
                            leadingIcon = { Icon(Icons.Outlined.Print, contentDescription = null) },
                            modifier = Modifier.testTag("print_loan_pdf_btn_${loan.id}"),
                            onClick = {
                                menuOpen = false
                                PdfPrintHelper.printLoanPdf(shareContext, loan, book, borrower)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Compartilhar comprovante (PDF)") },
                            leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                            modifier = Modifier.testTag("share_loan_pdf_btn_${loan.id}"),
                            onClick = {
                                menuOpen = false
                                val shareIntent = PdfPrintHelper.shareLoanPdf(shareContext, loan, book, borrower)
                                if (shareIntent != null) {
                                    shareContext.startActivity(Intent.createChooser(shareIntent, "Compartilhar Comprovante PDF"))
                                } else {
                                    Toast.makeText(shareContext, "Erro ao gerar comprovante PDF", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Compartilhar comprovante (texto)") },
                            leadingIcon = { Icon(Icons.Outlined.Assignment, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                val statusLabel = if (loan.returnDate != null) {
                                    "DEVOLVIDO em ${dateFormat.format(Date(loan.returnDate))}"
                                } else if (isOverdue) {
                                    "ATRASADO (Prazo era ${dateFormat.format(Date(loan.dueDate))})"
                                } else {
                                    "ATIVO (Prazo de devolução: ${dateFormat.format(Date(loan.dueDate))})"
                                }
                                val text = """
                                    📚 *EducLib - Comprovante de Empréstimo* 📚

                                    👤 *Leitor:* ${loan.borrowerName} (${loan.borrowerClass})
                                    📖 *Livro:* "${loan.bookTitle}" (por ${loan.bookAuthor})
                                    🔢 *Quantidade:* ${loan.quantity} exemplar(es)
                                    📅 *Data de Retirada:* ${dateFormat.format(Date(loan.loanDate))}
                                    📌 *Status:* $statusLabel

                                    _Por favor, conserve o livro e respeite a data de entrega. Obrigado!_
                                """.trimIndent()
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, text)
                                    type = "text/plain"
                                }
                                shareContext.startActivity(Intent.createChooser(sendIntent, "Compartilhar Comprovante"))
                            }
                        )
                        if (loan.returnDate == null && onWriteOff != null) DropdownMenuItem(
                            text = { Text("Perdido ou danificado") },
                            leadingIcon = { Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = null) },
                            onClick = { menuOpen = false; onWriteOff() }
                        )
                        DropdownMenuItem(
                            text = { Text("Excluir registro", color = StatusOverdueRedText) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = StatusOverdueRedText) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Livro
            Column(modifier = Modifier.padding(end = 8.dp)) {
                Text(
                    text = loan.bookTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = ThemeOnBackground
                )
                Text(
                    text = loan.bookAuthor,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ThemeSecondaryText
                )
            }

            Spacer(Modifier.height(10.dp))

            // Datas e situação: texto e cor juntos
            Column(modifier = Modifier.padding(end = 8.dp)) {
                when {
                    loan.returnDate != null -> Text(
                        text = "Entregue em ${dateFormat.format(Date(loan.returnDate))}",
                        style = MaterialTheme.typography.labelLarge,
                        color = StatusAvailableGreenText
                    )
                    isOverdue -> Text(
                        text = if (daysLate == 1L) "Atrasado há 1 dia" else "Atrasado há $daysLate dias",
                        style = MaterialTheme.typography.labelLarge,
                        color = StatusOverdueRedText
                    )
                    else -> Text(
                        text = "Devolver até ${dateFormat.format(Date(loan.dueDate))}",
                        style = MaterialTheme.typography.labelLarge,
                        color = ThemeOnBackground
                    )
                }
                Text(
                    text = if (loan.returnDate != null) "Retirado em ${dateFormat.format(Date(loan.loanDate))}"
                    else "Retirado em ${shortFormat.format(Date(loan.loanDate))}" +
                        if (isOverdue) " · prazo era ${dateFormat.format(Date(loan.dueDate))}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = ThemeSecondaryText
                )
            }

            if (loan.returnDate == null) {
                if (renewalRefusal != null) {
                    Text(
                        text = renewalRefusal,
                        style = MaterialTheme.typography.bodySmall,
                        // No atraso, o cartão já está em vermelho; com gente esperando, este é o único aviso.
                        color = if (isOverdue) ThemeSecondaryText else StatusBorrowedAmberText,
                        modifier = Modifier.padding(top = 8.dp, end = 8.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (renewalRefusal == null) {
                        OutlinedButton(
                            onClick = onRenew,
                            shape = EducShapes.control,
                            border = BorderStroke(1.dp, ThemeBorder),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) {
                            Text("Renovar", color = ThemePurplePrimary, maxLines = 1)
                        }
                    }
                    Button(
                        onClick = onReturn,
                        colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                    ) {
                        Text("Devolver", maxLines = 1)
                    }
                }
                if (isOverdue && onAlertWhatsApp != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onAlertWhatsApp,
                        shape = EducShapes.control,
                        border = BorderStroke(1.dp, StatusOverdueRedText.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().padding(end = 8.dp).heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, tint = StatusOverdueRedText, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Avisar sobre o atraso", color = StatusOverdueRedText, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Faixa da lista de atrasados que abre os avisos, um leitor por vez. */
@Composable
private fun OverdueNoticeBanner(readers: Int, onOpen: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = StatusOverdueRedBg),
        shape = EducShapes.card
    ) {
        Row(modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (readers == 1) "1 leitor com atraso" else "$readers leitores com atraso",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = StatusOverdueRedText
                )
                Text(
                    text = "O aviso fica pronto, e você envia pelo WhatsApp.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusOverdueRedText
                )
            }
            Button(
                onClick = onOpen,
                colors = ButtonDefaults.buttonColors(containerColor = StatusOverdueRedText),
                shape = EducShapes.control,
                modifier = Modifier.heightIn(min = 44.dp).testTag("overdue_notices_open")
            ) { Text("Avisar", maxLines = 1) }
        }
    }
}

/** Lista de leitores com atraso, do maior atraso para o menor. Cada um abre o seu aviso. */
@Composable
fun OverdueNoticesDialog(groups: List<OverdueGroup>, onDismiss: () -> Unit, onPick: (OverdueGroup) -> Unit) {
    val now = remember { System.currentTimeMillis() }
    EducDialog(
        onDismiss = onDismiss,
        title = "Avisar atrasados",
        subtitle = "Escolha um leitor. A mensagem já vem escrita, e nada é enviado sem você tocar em enviar.",
        actions = { TextButton(onClick = onDismiss) { Text("Fechar", color = ThemeSecondaryText) } }
    ) {
        if (groups.isEmpty()) {
            Text("Ninguém está com atraso agora.", style = MaterialTheme.typography.bodyMedium, color = ThemeSecondaryText)
        }
        groups.forEach { group ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(group.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = ThemeOnBackground)
                    val late = group.daysLate(now)
                    Text(
                        text = listOfNotNull(
                            loanClassLabel(group.loanClass),
                            if (group.books == 1) "1 livro" else "${group.books} livros",
                            if (late == 1) "1 dia de atraso" else "$late dias de atraso",
                            if (group.phone.isBlank()) "sem telefone" else null
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = ThemeSecondaryText
                    )
                }
                OutlinedButton(
                    onClick = { onPick(group) },
                    shape = EducShapes.control,
                    border = BorderStroke(1.dp, ThemeBorder),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) { Text("Avisar", color = ThemePurplePrimary, maxLines = 1) }
            }
        }
    }
}

/** Aviso de atraso pronto: junta todos os livros atrasados do leitor numa mensagem. */
@Composable
fun OverdueWhatsAppDialog(
    group: OverdueGroup,
    onDismiss: () -> Unit,
    onSavePhone: (String) -> Unit
) {
    val now = remember { System.currentTimeMillis() }
    WhatsAppNoticeDialog(
        target = group,
        title = "Avisar sobre o atraso",
        subtitle = "${group.name} · " + if (group.books == 1) "1 livro atrasado" else "${group.books} livros atrasados",
        text = { overdueNoticeText(group, it, now) },
        onDismiss = onDismiss,
        onSavePhone = onSavePhone
    )
}

/**
 * Um aviso pronto, de atraso ou de reserva, para o leitor ou para o responsável. O app só abre o WhatsApp
 * (ou outro app) com o texto; quem envia é a pessoa. [onOpened] roda quando a conversa abriu.
 */
@Composable
internal fun WhatsAppNoticeDialog(
    target: NoticeTarget,
    title: String,
    subtitle: String,
    text: (NoticeRecipient) -> String,
    onDismiss: () -> Unit,
    onSavePhone: (String) -> Unit,
    onOpened: () -> Unit = onDismiss
) {
    val context = LocalContext.current
    var recipient by rememberSaveable { mutableStateOf(NoticeRecipient.READER) }
    var phone by remember { mutableStateOf(target.phone) }
    var message by remember(recipient) { mutableStateOf(text(recipient)) }
    val problem = phoneProblem(phone)

    val savePhoneIfChanged: () -> Unit = {
        val typed = phone.trim()
        if (savesPhoneToCadastro(target, recipient) && typed.isNotEmpty() && problem == null && typed != target.phone.trim()) onSavePhone(typed)
    }
    val copyMessage: () -> Unit = {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText(title, message))
            Toast.makeText(context, "Mensagem copiada.", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Não foi possível copiar a mensagem.", Toast.LENGTH_SHORT).show()
        }
    }
    val shareMessage: () -> Unit = {
        try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(send, title))
        } catch (e: Exception) {
            Toast.makeText(context, "Nenhum app para enviar a mensagem.", Toast.LENGTH_SHORT).show()
        }
    }
    val openWhatsApp: () -> Unit = {
        savePhoneIfChanged()
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(whatsAppLink(whatsAppNumber(phone), message))))
            onOpened()
        } catch (e: Exception) {
            Toast.makeText(context, "Não foi possível abrir o WhatsApp. Use Outro app.", Toast.LENGTH_LONG).show()
        }
    }

    EducDialog(
        onDismiss = onDismiss,
        title = title,
        subtitle = subtitle,
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = ThemeSecondaryText) }
            Button(
                onClick = openWhatsApp,
                enabled = problem == null && message.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary),
                shape = EducShapes.control,
                modifier = Modifier.heightIn(min = 48.dp).testTag("overdue_notice_whatsapp")
            ) { Text("Abrir no WhatsApp", maxLines = 1) }
        }
    ) {
        if (target.isStudent) {
            EducFilterRow(
                options = NoticeRecipient.entries.map { it.name },
                selected = recipient.name,
                onSelect = { recipient = NoticeRecipient.valueOf(it) },
                tagPrefix = "notice_to_",
                labelFor = { if (it == NoticeRecipient.GUARDIAN.name) "Para o responsável" else "Para o aluno" }
            )
        }
        EducField(
            label = if (recipient == NoticeRecipient.GUARDIAN && target.isStudent) "Telefone do responsável" else "Telefone",
            value = phone,
            onValueChange = { phone = it },
            placeholder = "Ex.: (63) 98888-7777",
            keyboardType = KeyboardType.Phone,
            container = LibraryPaper,
            isError = problem != null,
            supportingText = problem ?: when {
                phone.isBlank() -> "Sem número, o WhatsApp abre para você escolher o contato."
                savesPhoneToCadastro(target, recipient) -> "Se mudar o número aqui, o cadastro do leitor é atualizado."
                target.isStudent && recipient == NoticeRecipient.GUARDIAN -> "Este número não muda o cadastro do aluno."
                else -> null
            }
        )
        EducField(
            label = "Mensagem",
            value = message,
            onValueChange = { message = it },
            singleLine = false,
            minLines = 5,
            container = LibraryPaper
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = copyMessage) { Text("Copiar", color = ThemePurplePrimary) }
            TextButton(onClick = shareMessage) { Text("Outro app", color = ThemePurplePrimary) }
        }
    }
}

@Composable
fun PartialReturnDialog(
    loan: LoanEntity,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var quantityToReturn by remember { mutableStateOf(loan.quantity) }

    EducDialog(
        onDismiss = onDismiss,
        title = "Receber exemplares",
        subtitle = "${loan.bookTitle} · ${loan.borrowerName}",
        maxWidth = 440.dp,
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = ThemeSecondaryText) }
            if (quantityToReturn < loan.quantity) {
                TextButton(onClick = { onConfirm(loan.quantity) }) { Text("Receber todos (${loan.quantity})", color = ThemePurplePrimary) }
            }
            Button(
                onClick = { onConfirm(quantityToReturn) },
                colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary),
                shape = EducShapes.control,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Receber") }
        }
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Exemplares a receber", style = MaterialTheme.typography.bodyLarge, color = ThemeOnBackground)
                Text("Em aberto neste empréstimo: ${loan.quantity}", style = MaterialTheme.typography.bodySmall, color = ThemeSecondaryText)
            }
            IconButton(
                onClick = { if (quantityToReturn > 1) quantityToReturn-- },
                enabled = quantityToReturn > 1,
                colors = IconButtonDefaults.iconButtonColors(containerColor = LibrarySurfaceAlt, contentColor = ThemeOnBackground),
                modifier = Modifier.size(44.dp)
            ) { Icon(Icons.Outlined.Remove, contentDescription = "Diminuir quantidade") }
            Text(
                "$quantityToReturn",
                style = MaterialTheme.typography.titleLarge,
                color = ThemeOnBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(44.dp)
            )
            IconButton(
                onClick = { if (quantityToReturn < loan.quantity) quantityToReturn++ },
                enabled = quantityToReturn < loan.quantity,
                colors = IconButtonDefaults.iconButtonColors(containerColor = LibrarySurfaceAlt, contentColor = ThemeOnBackground),
                modifier = Modifier.size(44.dp)
            ) { Icon(Icons.Outlined.Add, contentDescription = "Aumentar quantidade") }
        }
    }
}
