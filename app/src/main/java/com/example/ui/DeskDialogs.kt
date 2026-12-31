package com.example.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BookEntity
import com.example.desk.LendForm
import com.example.desk.LendState
import com.example.desk.ReturnForm
import com.example.desk.ReturnState
import com.example.desk.canLend
import com.example.desk.itemsFor
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted

/**
 * A câmera do balcão: lê a carteirinha do leitor e os livros, um atrás do outro. [onCode] devolve o que
 * mostrar na próxima leitura; com null a câmera não reabre e a tela mostra o resultado.
 */
@Composable
internal fun rememberSequentialScan(onCode: (String) -> String?): () -> Unit {
    var next by remember { mutableStateOf<String?>(null) }
    val scan = rememberCodeScanner { next = onCode(it) }
    LaunchedEffect(next) { next?.let { next = null; scan(ScanTarget(it, beep = true)) } }
    return { scan(ScanTarget.ANY_CODE.copy(beep = true)) }
}

/** O botão da câmera dentro do campo. */
@Composable
private fun ScanButton(onCode: (String) -> String?) {
    IconButton(
        onClick = rememberSequentialScan(onCode),
        modifier = Modifier.size(48.dp)
    ) { Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Ler carteirinha ou livro", tint = LibraryForest) }
}

/** Balcão de empréstimo: um leitor e um ou mais livros. [book] já entra na lista quando vem do Acervo. */
@Composable
fun LendDialog(viewModel: LibraryViewModel, book: BookEntity? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    // O acervo da tela pode estar filtrado pela busca; o balcão precisa de todos os livros.
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val borrowers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val studentDays by viewModel.studentLoanDays.collectAsStateWithLifecycle()
    val teacherDays by viewModel.teacherLoanDays.collectAsStateWithLifecycle()
    val limit by viewModel.studentLimit.collectAsStateWithLifecycle()
    val overdueBlockDays by viewModel.overdueBlockDays.collectAsStateWithLifecycle()
    val reservations by viewModel.reservations.collectAsStateWithLifecycle()
    val records by viewModel.records.collectAsStateWithLifecycle()
    val state = remember { LendState(book) }
    // Depois de emprestar, a janela dá lugar à etiqueta.
    var lent by remember { mutableStateOf<List<com.example.data.LoanEntity>>(emptyList()) }
    if (lent.isNotEmpty()) { LoanLabelsDialog(lent, books, onDismiss); return }
    var saving by remember { mutableStateOf(false) }
    var registering by remember { mutableStateOf<String?>(null) }
    EducDialog(
        onDismiss = onDismiss, title = "Emprestar",
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = LibraryMuted) }
            Button(
                onClick = {
                    val borrower = state.borrower(borrowers) ?: return@Button
                    val items = state.itemsFor(borrower)
                    saving = true
                    viewModel.lendAll(context, items, borrower.id, onLent = { if (AppPrefs.loanLabel) lent = it }) { refusal ->
                        saving = false
                        if (refusal != null) state.note = refusal
                        else {
                            Toast.makeText(context, if (items.size == 1) "Empréstimo registrado. Boa leitura!" else "${items.size} empréstimos registrados. Boa leitura!", Toast.LENGTH_SHORT).show()
                            if (lent.isEmpty()) onDismiss()
                        }
                    }
                },
                enabled = !saving && state.canLend(borrowers, books, loans, limit, reservations, overdueBlockDays), shape = EducShapes.control,
                modifier = Modifier.heightIn(min = 48.dp).testTag("confirmar_emprestimo")
            ) { Text(if (state.items.size > 1) "Emprestar ${state.items.size} livros" else "Emprestar") }
        }
    ) {
        LendForm(
            state, borrowers, books, loans, studentDays, teacherDays, limit, reservations, overdueBlockDays,
            scanButton = { ScanButton { state.scanNext(it, borrowers, books, loans, System.currentTimeMillis(), limit, reservations, overdueBlockDays) } },
            onRegister = { registering = it }, calendar = records.calendar
        )
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(AppPrefs.loanLabel, role = Role.Checkbox) { AppPrefs.setLoanLabel(context, it) }.testTag("lend_label"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = AppPrefs.loanLabel, onCheckedChange = null)
            Text("Fazer a etiqueta com a data de devolução", style = MaterialTheme.typography.bodyMedium, color = LibraryInk, modifier = Modifier.padding(start = 12.dp))
        }
    }
    registering?.let { name -> AddEditBorrowerDialog(borrowerToEdit = null, viewModel = viewModel, onDismiss = { registering = null }, prefilledName = name) }
}

@Composable
fun ReturnDialog(viewModel: LibraryViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val borrowers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val state = remember { ReturnState() }
    var saving by remember { mutableStateOf(false) }
    EducDialog(
        onDismiss = onDismiss, title = "Devolver",
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = LibraryMuted) }
            Button(
                onClick = {
                    val ids = state.chosen.map { it.id }
                    saving = true
                    viewModel.returnAll(context, ids) { done ->
                        saving = false
                        if (!done) state.note = "Não foi possível registrar. Nada foi alterado; feche, abra de novo e confira a lista."
                        else {
                            onDismiss()
                        }
                    }
                },
                enabled = !saving && state.chosen.isNotEmpty(), shape = EducShapes.control,
                modifier = Modifier.heightIn(min = 48.dp).testTag("confirmar_devolucao")
            ) { Text(if (state.chosen.size > 1) "Devolver ${state.chosen.size} livros" else "Devolver") }
        }
    ) {
        ReturnForm(state, borrowers, books, loans, scanButton = { ScanButton { state.scanNext(it, borrowers, books, loans, System.currentTimeMillis()) } })
    }
}
