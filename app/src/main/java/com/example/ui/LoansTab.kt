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
import com.example.data.renewals
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    val books by viewModel.books.collectAsStateWithLifecycle()
    val reservations by viewModel.reservations.collectAsStateWithLifecycle()
    val allBorrowers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    val context = LocalContext.current
    
    // "Todos", "Pendentes", "Atrasados", "Reservas"
    var loanFilter by rememberSaveable { mutableStateOf("Pendentes") }
    var loanSearchQuery by rememberSaveable { mutableStateOf("") }
    val studentDays by viewModel.studentLoanDays.collectAsStateWithLifecycle()
    val teacherDays by viewModel.teacherLoanDays.collectAsStateWithLifecycle()
    var lending by remember { mutableStateOf(false) }
    var receiving by remember { mutableStateOf(false) }
    var showPartialReturnDialog by remember { mutableStateOf<LoanEntity?>(null) }
    var showWhatsAppDialogForLoan by remember { mutableStateOf<LoanEntity?>(null) }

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

    if (lending) LendDialog(viewModel) { lending = false }
    if (receiving) ReturnDialog(viewModel) { receiving = false }
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    ReportScroll("Empréstimos", grid)
    LazyVerticalGrid(
        state = grid,
        columns = gridCells,
        contentPadding = PaddingValues(top = 20.dp, bottom = 112.dp),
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
                }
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
                items(reservations, key = { it.id }) { reservation ->
                    val book = books.find { it.id == reservation.bookId }
                    val borrowerPhone = reservation.borrowerIn(allBorrowers)?.phone
                    ReservationCard(
                        reservation = reservation,
                        bookAvailable = (book?.availableQuantity ?: 0) > 0,
                        borrowerPhone = borrowerPhone,
                        onPromote = {
                            viewModel.promoteReservationToLoan(context, reservation) { refusal ->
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
                items(filteredLoans, key = { it.id }) { loan ->
                    val matchingBorrower = loan.borrowerIn(allBorrowers)
                    val borrowerPhone = matchingBorrower?.phone
                    val matchingBook = books.find { it.id == loan.bookId }
                    LoanCard(
                        loan = loan,
                        renewalCount = loan.renewals(studentDays, teacherDays),
                        book = matchingBook,
                        borrower = matchingBorrower,
                        borrowerPhone = borrowerPhone,
                        onRenew = {
                            viewModel.renewLoan(context, loan.id) { success ->
                                if (success) {
                                    Toast.makeText(context, "Empréstimo renovado com sucesso! (+1 semana)", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Não foi possível renovar o empréstimo.", Toast.LENGTH_SHORT).show()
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
                        onAlertWhatsApp = {
                            showWhatsAppDialogForLoan = loan
                        }
                    )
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
                    if (!success) {
                        Toast.makeText(context, "Não foi possível registrar a devolução parcial.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    showWhatsAppDialogForLoan?.let { loan ->
        val owner = loan.borrowerIn(allBorrowers)
        val borrowerPhone = owner?.phone
        OverdueWhatsAppDialog(
            loan = loan,
            initialPhone = borrowerPhone,
            onDismiss = { showWhatsAppDialogForLoan = null },
            onSubmit = { finalPhone, finalMessage ->
                showWhatsAppDialogForLoan = null
                viewModel.updateBorrowerPhone(context, owner, finalPhone)
                
                try {
                    val parsedNumber = finalPhone.replace(Regex("[^0-9]"), "")
                    val ddiNumber = if (parsedNumber.length >= 12) parsedNumber else "55$parsedNumber"
                    val url = "https://api.whatsapp.com/send?phone=$ddiNumber&text=${java.net.URLEncoder.encode(finalMessage, "UTF-8")}"
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        data = android.net.Uri.parse(url)
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(context, "Erro ao abrir o WhatsApp", Toast.LENGTH_SHORT).show()
                }
            }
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

@Composable
fun LoanCard(
    loan: LoanEntity,
    renewalCount: Int,
    book: BookEntity? = null,
    borrower: BorrowerEntity? = null,
    borrowerPhone: String? = null,
    onRenew: () -> Unit,
    onReturn: () -> Unit,
    onDelete: () -> Unit,
    onAlertWhatsApp: (() -> Unit)? = null
) {
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val shortFormat = remember { SimpleDateFormat("dd/MM", Locale.getDefault()) }
    val isOverdue = loan.calculatedIsOverdue()
    val shareContext = LocalContext.current
    var menuOpen by remember(loan.id) { mutableStateOf(false) }
    val daysLate = remember(loan.dueDate) {
        ((System.currentTimeMillis() - loan.dueDate) / (24L * 60 * 60 * 1000)).toInt().coerceAtLeast(1)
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
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (isOverdue) StatusOverdueRedBg else LibrarySage),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = loan.borrowerName.take(2).uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isOverdue) StatusOverdueRedText else LibraryForestDeep
                    )
                }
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
                        DropdownMenuItem(
                            text = { Text("Imprimir ou salvar PDF") },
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
                        if (isOverdue && onAlertWhatsApp != null) {
                            DropdownMenuItem(
                                text = { Text("Avisar no WhatsApp") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null) },
                                onClick = { menuOpen = false; onAlertWhatsApp() }
                            )
                        }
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
                        text = if (daysLate == 1) "Atrasado há 1 dia" else "Atrasado há $daysLate dias",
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
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRenew,
                        shape = EducShapes.control,
                        border = BorderStroke(1.dp, ThemeBorder),
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                    ) {
                        Text("Renovar", color = ThemePurplePrimary, maxLines = 1)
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
            }
        }
    }
}

@Composable
fun OverdueWhatsAppDialog(
    loan: LoanEntity,
    initialPhone: String?,
    onDismiss: () -> Unit,
    onSubmit: (String, String) -> Unit
) {
    var phone by remember { mutableStateOf(initialPhone ?: "") }
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val defaultMsg = "Olá ${loan.borrowerName}, o livro '${loan.bookTitle}' emprestado em ${dateFormat.format(Date(loan.loanDate))} está com o prazo de devolução vencido (vencimento em ${dateFormat.format(Date(loan.dueDate))}). Por favor, regularize sua situação na biblioteca assim que possível. Obrigado! 📚"
    var message by remember { mutableStateOf(defaultMsg) }
    val context = LocalContext.current

    val copyMessage: () -> Unit = {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Alerta de Livro", message))
            Toast.makeText(context, "Mensagem copiada.", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Erro ao copiar mensagem", Toast.LENGTH_SHORT).show()
        }
    }

    EducDialog(
        onDismiss = onDismiss,
        title = "Avisar sobre o atraso",
        subtitle = "${loan.borrowerName} · ${loan.bookTitle}",
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = ThemeSecondaryText) }
            TextButton(onClick = copyMessage) { Text("Copiar", color = ThemePurplePrimary) }
            Button(
                onClick = {
                    if (phone.isBlank()) {
                        Toast.makeText(context, "Informe o telefone do leitor.", Toast.LENGTH_SHORT).show()
                    } else {
                        onSubmit(phone, message)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary),
                shape = EducShapes.control,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Enviar pelo WhatsApp") }
        }
    ) {
        EducField(
            label = "Telefone",
            value = phone,
            onValueChange = { phone = it },
            placeholder = "Ex.: (63) 98888-7777",
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
            container = LibraryPaper,
            supportingText = "Se mudar o número aqui, o cadastro do leitor é atualizado."
        )
        EducField(
            label = "Mensagem",
            value = message,
            onValueChange = { message = it },
            singleLine = false,
            minLines = 4,
            container = LibraryPaper
        )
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
