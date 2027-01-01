package com.example.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.example.data.isOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.LoanEntity
import com.example.data.BorrowerEntity
import com.example.tools.ReadingHistoryView
import com.example.tools.TeacherPanelView
import com.example.tools.confirmLabel
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

// ============================================
// NEW FEATURE: STUDENTS & TEACHERS REGISTRATION (LEITORES)
// ============================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BorrowersTab(viewModel: LibraryViewModel) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isTablet = maxWidth >= 600.dp
    val gridCells = if (isTablet) GridCells.Adaptive(minSize = 340.dp) else GridCells.Fixed(1)
    val context = LocalContext.current
    val borrowers by viewModel.borrowers.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val borrowerSearchQuery by viewModel.borrowerSearchQuery.collectAsStateWithLifecycle()
    
    var showAddEditDialog by remember { mutableStateOf<BorrowerEntity?>(null) }
    var showDialogForNewBorrower by rememberSaveable { mutableStateOf(false) }
    var selectedBorrowerForDetails by remember { mutableStateOf<BorrowerEntity?>(null) }
    
    var printingTickets by remember { mutableStateOf(false) }
    var filterType by rememberSaveable { mutableStateOf("Todos") } // "Todos", "Aluno", "Professor"

    val filteredList = remember(borrowers, filterType) {
        borrowers.filter {
            filterType == "Todos" || it.type.lowercase() == filterType.lowercase()
        }
    }

    val groupedByTurma = remember(filteredList) {
        filteredList.groupBy { it.classRoom.trim().ifBlank { "Sem Turma" } }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    // Importar alunos de uma planilha (.xlsx ou .csv): lê, confere e só então grava.
    val importScope = rememberCoroutineScope()
    var importSheets by remember { mutableStateOf<List<com.example.data.SheetData>?>(null) }
    val spreadsheetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importScope.launch {
            val result = withContext(Dispatchers.IO) { readSpreadsheet(context, uri) }
            result.onSuccess { importSheets = it }.onFailure { Toast.makeText(context, it.message ?: "Não consegui ler a planilha.", Toast.LENGTH_LONG).show() }
        }
    }
    val everyone by viewModel.allBorrowers.collectAsStateWithLifecycle()
    if (printingTickets) PrintTicketsDialog(groupedByTurma.values.flatten(), everyone) { printingTickets = false }
    importSheets?.let { sheets ->
        StudentImportDialog(sheets, everyone, onDismiss = { importSheets = null }) { toAdd ->
            viewModel.importStudents(context, toAdd) { added ->
                val message = when (added) {
                    null -> "Não foi possível cadastrar os alunos. Nada foi gravado."
                    0 -> "Ninguém novo para cadastrar."
                    1 -> "1 aluno cadastrado."
                    else -> "$added alunos cadastrados."
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
            importSheets = null
        }
    }
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    ReportScroll("Leitores", grid)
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
        // 1. Header label & actions
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            ScreenHeader(
                title = "Leitores",
                subtitle = if (borrowers.size == 1) "1 leitor" else "${borrowers.size} leitores",
                trailing = {
                    IconButton(onClick = { spreadsheetLauncher.launch(SPREADSHEET_TYPES) }, modifier = Modifier.size(48.dp).testTag("import_students_button")) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = "Importar alunos de uma planilha", tint = ThemeSecondaryText)
                    }
                    if (filteredList.isNotEmpty()) IconButton(onClick = { printingTickets = true }, modifier = Modifier.size(48.dp).testTag("print_tickets_button")) {
                        Icon(Icons.Outlined.Print, contentDescription = "Imprimir carteirinhas", tint = ThemeSecondaryText)
                    }
                    // No celular o botão vira só o ícone: com o texto, o título da tela era cortado.
                    if (!isTablet) FilledIconButton(
                        onClick = { showDialogForNewBorrower = true },
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = ThemePurplePrimary, contentColor = LibraryOnAccent),
                        shape = EducShapes.control,
                        modifier = Modifier.size(48.dp).testTag("add_borrower_button")
                    ) { Icon(Icons.Outlined.Add, contentDescription = "Novo leitor") }
                    else Button(
                        onClick = { showDialogForNewBorrower = true },
                        colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary),
                        shape = EducShapes.control,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("add_borrower_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Novo leitor")
                    }
                }
            )
        }

        // 2. Search Field
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            EducSearchField(
                value = borrowerSearchQuery,
                onValueChange = { viewModel.searchBorrowers(it) },
                placeholder = "Nome, turma ou disciplina",
                modifier = Modifier.testTag("search_borrowers_input")
            )
        }

        // 3. Filter Chips selection
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            EducFilterRow(
                options = listOf("Todos", "Aluno", "Professor"),
                selected = filterType,
                onSelect = { filterType = it },
                tagPrefix = "filter_borrower_chip_"
            )
        }

        // 4. Content section
        if (filteredList.isEmpty()) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                val searching = borrowerSearchQuery.isNotBlank() || filterType != "Todos"
                EducEmptyState(
                    icon = Icons.Outlined.Person,
                    title = if (searching) "Nenhum leitor encontrado" else "Nenhum leitor cadastrado",
                    message = if (searching) "Tente outro nome ou turma, ou mude o filtro."
                              else "Toque em Novo leitor para cadastrar um aluno ou professor."
                )
            }
        } else {
            groupedByTurma.forEach { (turma, borrowersInTurma) ->
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "$turma  ·  ${if (borrowersInTurma.size == 1) "1 leitor" else "${borrowersInTurma.size} leitores"}",
                        style = MaterialTheme.typography.titleSmall,
                        color = ThemeSecondaryText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, top = 14.dp, bottom = 2.dp)
                            .semantics { heading() }
                    )
                }

                items(borrowersInTurma) { borrower ->
                    val totalActive = loans.count { it.isOf(borrower) && it.returnDate == null }
                    BorrowerCard(
                        borrower = borrower,
                        totalActiveLoans = totalActive,
                        onClick = { selectedBorrowerForDetails = borrower }
                    )
                }
            }
        }
    }

    // New Borrower registration dialogue
    if (showDialogForNewBorrower) {
        AddEditBorrowerDialog(
            borrowerToEdit = null,
            viewModel = viewModel,
            onDismiss = { showDialogForNewBorrower = false }
        )
    }

    // Edit Borrower dialogue
    showAddEditDialog?.let { borrower ->
        AddEditBorrowerDialog(
            borrowerToEdit = borrower,
            viewModel = viewModel,
            onDismiss = { showAddEditDialog = null }
        )
    }

    // Detail Drawer/Dialog for borrower history
    selectedBorrowerForDetails?.let { borrower ->
        BorrowerDetailsDialog(
            borrower = borrower,
            viewModel = viewModel,
            onDismiss = { selectedBorrowerForDetails = null },
            onEdit = {
                showAddEditDialog = borrower
                selectedBorrowerForDetails = null
            }
        )
    }
    }
}

@Composable
fun BorrowerCard(
    borrower: BorrowerEntity,
    totalActiveLoans: Int,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("borrower_card_${borrower.name}"),
        colors = CardDefaults.cardColors(containerColor = LibraryCardSurface),
        border = BorderStroke(0.5.dp, ThemeBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(14.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BorrowerAvatar(
                photoUri = borrower.photoUri,
                name = borrower.name,
                size = 44.dp
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = borrower.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = ThemeOnBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (borrower.type == "Aluno") {
                        "Aluno · " + borrower.classRoom.ifBlank { borrower.identifier }
                    } else {
                        val specSec = if (borrower.classRoom.isNotBlank()) " · turmas ${borrower.classRoom}" else ""
                        "Professor · ${borrower.identifier}$specSec"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ThemeSecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Empréstimos em aberto; sem empréstimo, nada a mostrar.
            if (totalActiveLoans > 0) {
                Text(
                    text = if (totalActiveLoans == 1) "1 empréstimo" else "$totalActiveLoans empréstimos",
                    style = MaterialTheme.typography.labelMedium,
                    color = LibraryForestDeep,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(LibrarySage)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun BorrowerAvatar(
    photoUri: String?,
    name: String,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 72.dp,
    borderWidth: androidx.compose.ui.unit.Dp = 1.5.dp
) {
    val portrait = avatarShape()
    val initials = if (name.isNotBlank()) name.take(2).uppercase() else "LE"
    val avatarColorAndIcon = remember(photoUri) {
        when (photoUri) {
            "avatar:blue" -> Pair(Color(0xFF2196F3), Icons.Outlined.School)
            "avatar:green" -> Pair(Color(0xFF4CAF50), Icons.Outlined.AutoStories)
            "avatar:orange" -> Pair(Color(0xFFFF9800), Icons.Outlined.Mood)
            "avatar:red" -> Pair(Color(0xFFE91E63), Icons.Outlined.LocalLibrary)
            "avatar:indigo" -> Pair(Color(0xFF3F51B5), Icons.Outlined.Star)
            else -> null
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(portrait)
            .background(LibrarySurface)
            .border(borderWidth, ThemePurplePrimary, portrait),
        contentAlignment = Alignment.Center
    ) {
        if (avatarColorAndIcon != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(avatarColorAndIcon.first.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = avatarColorAndIcon.second,
                    contentDescription = null,
                    tint = avatarColorAndIcon.first,
                    modifier = Modifier.fillMaxSize(0.55f)
                )
            }
        } else if (!photoUri.isNullOrEmpty() && !photoUri.startsWith("avatar:")) {
            val photoModel: Any? = when {
                photoUri.startsWith("content://") || photoUri.startsWith("http") -> photoUri
                else -> LocalContext.current.let { context ->
                    remember(photoUri) { File(photoUri.removePrefix("file://")).takeIf { it.isFile }?.let { readerPhotoRequest(context, it) } }
                }
            }
            if (photoModel != null) {
                AsyncImage(
                    model = photoModel,
                    contentDescription = "Foto do Leitor",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    error = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Outlined.Person)
                )
            } else {
                Text(
                    text = initials,
                    fontSize = (size.value * 0.33).sp,
                    fontWeight = FontWeight.Bold,
                    color = ThemePurplePrimary
                )
            }
        } else {
            // Initials Fallback
            Text(
                text = initials,
                fontSize = (size.value * 0.33).sp,
                fontWeight = FontWeight.Bold,
                color = ThemePurplePrimary
            )
        }
    }
}

@Composable
fun AddEditBorrowerDialog(
    borrowerToEdit: BorrowerEntity?,
    viewModel: LibraryViewModel,
    onDismiss: () -> Unit,
    prefilledName: String = ""
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(borrowerToEdit?.name ?: prefilledName) }
    var type by remember { mutableStateOf(borrowerToEdit?.type ?: "Aluno") } // "Aluno" or "Professor"
    var classRoom by remember { mutableStateOf(borrowerToEdit?.classRoom ?: "") }
    var identifier by remember { mutableStateOf(borrowerToEdit?.identifier ?: "") }
    var phone by remember { mutableStateOf(borrowerToEdit?.phone ?: "") }
    var errorText by remember { mutableStateOf("") }
    var photoUri by remember { mutableStateOf<String?>(borrowerToEdit?.photoUri) }

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val savedPath = withContext(Dispatchers.IO) {
                    ImageStorageHelper.saveImageToInternalStorage(
                        context,
                        uri,
                        directoryName = "reader_photos",
                        filePrefix = "reader",
                        vault = com.example.data.PhotoVault.of(context)
                    )
                }
                if (savedPath != null) {
                    photoUri = savedPath
                } else {
                    Toast.makeText(context, "Não foi possível guardar a foto do leitor.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val saveBorrower: () -> Unit = saver@{
                            val classRoomOk = classRoom.isNotBlank()
                            val isIdentifierRequired = type == "Professor"
                            val identifierOk = !isIdentifierRequired || identifier.isNotBlank()

                            if (name.isBlank() || !classRoomOk || !identifierOk) {
                                errorText = if (type == "Aluno") {
                                    "Por favor, preencha o Nome Completo e a Série / Turma."
                                } else {
                                    "Por favor, preencha o Nome Completo, Disciplina e as Turmas."
                                }
                            } else {
                                val finalClassRoom = classRoom.trim()
                                val finalIdentifier = identifier.trim().ifBlank { "Sem Matrícula" }
                                val candidate = BorrowerEntity(id = borrowerToEdit?.id ?: 0, name = name.trim(), type = type, identifier = finalIdentifier, classRoom = finalClassRoom)
                                val refusal = com.example.data.duplicateRefusal(candidate, viewModel.allBorrowers.value)
                                if (refusal != null) {
                                    errorText = refusal
                                    return@saver
                                }

                                if (borrowerToEdit == null) {
                                    viewModel.addBorrower(context, name.trim(), type, finalIdentifier, phone.trim(), finalClassRoom, photoUri)
                                    Toast.makeText(context, "$type cadastrado com sucesso!", Toast.LENGTH_SHORT).show()
                                } else {
                                    viewModel.updateBorrower(context, borrowerToEdit, name.trim(), type, finalIdentifier, phone.trim(), finalClassRoom, photoUri)
                                    Toast.makeText(context, "Cadastro atualizado!", Toast.LENGTH_SHORT).show()
                                }
                                onDismiss()
                            }
                        }

    EducDialog(
        onDismiss = onDismiss,
        title = if (borrowerToEdit == null) "Novo leitor" else "Editar leitor",
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = ThemeSecondaryText) }
            Button(
                onClick = saveBorrower,
                colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary),
                shape = EducShapes.control,
                modifier = Modifier.heightIn(min = 48.dp).testTag("submit_borrower_button")
            ) { Text("Salvar") }
        }
    ) {
        // Foto: a escolhida, ou uma cor de avatar
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BorrowerAvatar(photoUri = photoUri, name = name, size = 72.dp, borderWidth = 2.dp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(
                    onClick = { photoLauncher.launch("image/*") },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ThemeBorder),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = ThemePurplePrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Escolher foto", color = ThemePurplePrimary, maxLines = 1)
                }
                if (photoUri != null) {
                    TextButton(onClick = { photoUri = null }) { Text("Remover foto", color = StatusOverdueRedText) }
                }
            }
        }
        Column {
            Text("Ou uma cor", style = MaterialTheme.typography.labelLarge, color = ThemeSecondaryText, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val avatarOptions = listOf(
                    "avatar:blue" to Color(0xFF2196F3),
                    "avatar:green" to Color(0xFF4CAF50),
                    "avatar:orange" to Color(0xFFFF9800),
                    "avatar:red" to Color(0xFFE91E63),
                    "avatar:indigo" to Color(0xFF3F51B5)
                )
                avatarOptions.forEach { (optionId, color) ->
                    val isSelected = photoUri == optionId
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(width = if (isSelected) 3.dp else 0.dp, color = if (isSelected) ThemeOnBackground else Color.Transparent, shape = CircleShape)
                            .clickable(onClickLabel = "Usar esta cor") { photoUri = optionId },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) Icon(Icons.Outlined.Check, contentDescription = "Selecionado", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        Column {
            Text("Tipo", style = MaterialTheme.typography.labelLarge, color = ThemeSecondaryText, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Aluno", "Professor").forEach { role ->
                    EducFilterPill(
                        label = role,
                        selected = type == role,
                        onClick = { type = role; errorText = "" },
                        modifier = Modifier.testTag("role_select_$role")
                    )
                }
            }
        }

        EducField(
            label = "Nome completo",
            value = name,
            onValueChange = { name = it },
            placeholder = "Ex.: Mariana Souza Santos",
            container = LibraryPaper,
            modifier = Modifier.testTag("borrower_form_name")
        )
        EducField(
            label = if (type == "Aluno") "Série ou turma" else "Turmas",
            value = classRoom,
            onValueChange = { classRoom = it },
            placeholder = if (type == "Aluno") "Ex.: 8º A" else "Ex.: 6º ao 9º ano",
            container = LibraryPaper,
            modifier = Modifier.testTag("borrower_form_classroom")
        )
        EducField(
            label = if (type == "Aluno") "Matrícula (opcional)" else "Disciplina",
            value = identifier,
            onValueChange = { identifier = it },
            placeholder = if (type == "Aluno") "Ex.: 202488102" else "Ex.: Língua Portuguesa",
            container = LibraryPaper,
            modifier = Modifier.testTag("borrower_form_identifier")
        )
        EducField(
            label = "Telefone (opcional)",
            value = phone,
            onValueChange = { phone = it },
            placeholder = "Ex.: (63) 98888-7777",
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
            container = LibraryPaper,
            modifier = Modifier.testTag("borrower_form_phone")
        )
        if (errorText.isNotEmpty()) EducNotice(text = errorText, danger = true)
    }
}

@Composable
fun BorrowerDetailsDialog(
    borrower: BorrowerEntity,
    viewModel: LibraryViewModel,
    onDismiss: () -> Unit,
    onEdit: () -> Unit
) {
    val context = LocalContext.current
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val books by viewModel.books.collectAsStateWithLifecycle()
    
    val userLoans = remember(loans, borrower) {
        loans.filter { it.isOf(borrower) }
    }
    val overdueBlockDays by viewModel.overdueBlockDays.collectAsStateWithLifecycle()
    val overdueBlock = remember(userLoans, borrower, overdueBlockDays) {
        com.example.data.overdueBlockReason(borrower, userLoans, System.currentTimeMillis(), overdueBlockDays)
    }
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    var showPartialReturnDialog by remember { mutableStateOf<LoanEntity?>(null) }
    var showCarteirinha by remember { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showPanel by rememberSaveable { mutableStateOf(false) }

    var menuOpen by remember { mutableStateOf(false) }
    val shareStatement: () -> Unit = {
                            val activePending = userLoans.filter { it.returnDate == null }
                            val pendingText = if (activePending.isEmpty()) {
                                "Nenhum livro pendente de devolução! Status regularizado. ✅"
                            } else {
                                "Livros Pendentes de Devolução:\n" + activePending.mapIndexed { idx, loan ->
                                    val isOver = loan.calculatedIsOverdue()
                                    val dueStr = dateFormat.format(Date(loan.dueDate))
                                    "   ${idx + 1}. \"${loan.bookTitle}\" (Prazo: $dueStr)${if (isOver) " ⚠️ ATRASADO!" else ""}"
                                }.joinToString("\n")
                            }
                            
                            val text = """
                                📝 *EducLib - Situação de Leitor* 📝
                                
                                👤 *Nome:* ${borrower.name}
                                🏢 *Tipo/Vínculo:* ${borrower.type}
                                🏫 *Turma/Contato:* ${borrower.classRoom}
                                Matrícula/ID: ${borrower.identifier}
                                
                                📊 *Histórico:* ${userLoans.size} empréstimo(s) no total.
                                
                                📌 *Situação:*
                                $pendingText
                                
                                _Colabore devolvendo os livros no prazo correto para permitir que outros leitores tenham acesso!_
                            """.trimIndent()
                            
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, text)
                                type = "text/plain"
                            }
                            val shareIntent = Intent.createChooser(sendIntent, "Enviar Extrato para Leitor")
                            context.startActivity(shareIntent)
                        }
    val openWhatsApp: () -> Unit = {
                                    try {
                                        val number = borrower.phone.replace(Regex("[^0-9]"), "")
                                        val text = "Olá ${borrower.name},"
                                        val url = "https://api.whatsapp.com/send?phone=55$number&text=${java.net.URLEncoder.encode(text, "UTF-8")}"
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            data = android.net.Uri.parse(url)
                                        }
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Erro ao abrir o WhatsApp", Toast.LENGTH_SHORT).show()
                                    }
                                }
    val loanFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    EducDialog(
        onDismiss = onDismiss,
        title = borrower.name,
        subtitle = if (borrower.type == "Aluno") {
            "Aluno · ${borrower.classRoom.ifBlank { borrower.identifier }}" + if (borrower.identifier.isNotBlank() && borrower.classRoom.isNotBlank()) " · matrícula ${borrower.identifier}" else ""
        } else {
            "Professor · ${borrower.identifier}" + if (borrower.classRoom.isNotBlank()) " · turmas ${borrower.classRoom}" else ""
        },
        maxWidth = 620.dp,
        modifier = Modifier.testTag("borrower_details_dialog"),
        headerTrailing = {
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Mais ações do leitor", tint = ThemeSecondaryText)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Editar cadastro") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        onClick = { menuOpen = false; onEdit() }
                    )
                    DropdownMenuItem(
                        text = { Text("Ver carteirinha") },
                        leadingIcon = { Icon(Icons.Outlined.QrCode, contentDescription = null) },
                        onClick = { menuOpen = false; showCarteirinha = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Compartilhar extrato") },
                        leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                        onClick = { menuOpen = false; shareStatement() }
                    )
                    DropdownMenuItem(
                        text = { Text("Excluir cadastro", color = StatusOverdueRedText) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = StatusOverdueRedText) },
                        onClick = {
                            menuOpen = false
                            AlertDialogHelper.showConfirmDialog(
                                context = context,
                                title = "Excluir Cadastro",
                                message = "Deseja realmente remover o leitor \"${borrower.name}\" do banco de dados local?",
                                onConfirm = {
                                    viewModel.deleteBorrower(context, borrower) { refusal ->
                                        if (refusal != null) Toast.makeText(context, refusal, Toast.LENGTH_LONG).show() else onDismiss()
                                    }
                                }
                            )
                        }
                    )
                }
            }
        },
        actions = {
            TextButton(onClick = onDismiss) { Text("Fechar", color = ThemeSecondaryText) }
        }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            BorrowerAvatar(photoUri = borrower.photoUri, name = borrower.name, size = 56.dp)
            if (borrower.phone.isNotEmpty()) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Phone, contentDescription = null, modifier = Modifier.size(18.dp), tint = ThemeSecondaryText)
                    Spacer(Modifier.width(6.dp))
                    Text(borrower.phone, style = MaterialTheme.typography.bodyLarge, color = ThemeOnBackground, modifier = Modifier.weight(1f))
                    FilledTonalButton(
                        onClick = openWhatsApp,
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = LibrarySage, contentColor = LibraryForestDeep),
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) { Text("WhatsApp") }
                }
            } else {
                Text("Sem telefone cadastrado", style = MaterialTheme.typography.bodyMedium, color = ThemeSecondaryText)
            }
        }

        // Livro em atraso acima do limite de Ajustes: sai sozinho quando o livro é devolvido.
        overdueBlock?.let { EducNotice(danger = true, icon = Icons.Outlined.Block, text = it) }

        borrower.blockedUntil?.let { blockTimestamp ->
            if (blockTimestamp > System.currentTimeMillis()) {
                val dateFormatBlock = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault())
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    EducNotice(
                        danger = true,
                        icon = Icons.Outlined.Block,
                        text = "Bloqueado por atraso até ${dateFormatBlock.format(java.util.Date(blockTimestamp))}."
                    )
                    TextButton(onClick = {
                        AlertDialogHelper.showConfirmDialog(
                            context = context,
                            title = "Remover Bloqueio",
                            message = "Deseja remover a penalidade manualmente e liberar o usuário para novos empréstimos?",
                            onConfirm = { viewModel.unblockBorrower(context, borrower) }
                        )
                    }) { Text("Retirar bloqueio", color = StatusOverdueRedText) }
                }
            }
        }

        if (borrower.type != "Aluno") FilledTonalButton(
            onClick = { showPanel = true },
            shape = EducShapes.control,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = LibrarySage, contentColor = LibraryForestDeep),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("teacher_panel_button")
        ) {
            Icon(Icons.Outlined.Groups, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Painel do professor")
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (userLoans.isEmpty()) "Empréstimos" else "Empréstimos (${userLoans.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = ThemeSecondaryText,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { showHistory = true }, modifier = Modifier.heightIn(min = 48.dp).testTag("reading_history_button")) { Text("Histórico de leitura") }
            }
            if (userLoans.isEmpty()) {
                Text("Este leitor ainda não pegou livros emprestados.", style = MaterialTheme.typography.bodyMedium, color = ThemeSecondaryText)
            }
            userLoans.sortedWith(compareBy<LoanEntity> { it.returnDate != null }.thenByDescending { it.loanDate }).take(30).forEach { loan ->
                val matchingBook = books.find { it.id == loan.bookId }
                val isOverdue = loan.returnDate == null && loan.calculatedIsOverdue()
                var rowMenu by remember(loan.id) { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LibraryPaper).padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(loan.bookTitle, style = MaterialTheme.typography.bodyLarge, color = ThemeOnBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = when {
                                loan.returnDate != null -> "Devolvido em ${loanFormat.format(Date(loan.returnDate))}"
                                isOverdue -> "Atrasado · prazo era ${loanFormat.format(Date(loan.dueDate))}"
                                else -> "Devolver até ${loanFormat.format(Date(loan.dueDate))}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                loan.returnDate != null -> StatusAvailableGreenText
                                isOverdue -> StatusOverdueRedText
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
                                        if (success) Toast.makeText(context, "Livro devolvido!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (isOverdue) StatusOverdueRedBg else LibrarySage,
                                contentColor = if (isOverdue) StatusOverdueRedText else LibraryForestDeep
                            ),
                            modifier = Modifier.heightIn(min = 40.dp).testTag("receive_borrower_loan_${loan.id}")
                        ) { Text("Receber") }
                    }
                    Box {
                        IconButton(onClick = { rowMenu = true }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "Comprovante de ${loan.bookTitle}", tint = ThemeSecondaryText)
                        }
                        DropdownMenu(expanded = rowMenu, onDismissRequest = { rowMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Imprimir comprovante") },
                                leadingIcon = { Icon(Icons.Outlined.Print, contentDescription = null) },
                                modifier = Modifier.testTag("print_borrower_loan_${loan.id}"),
                                onClick = { rowMenu = false; PdfPrintHelper.printLoanPdf(context, loan, matchingBook, borrower) }
                            )
                            DropdownMenuItem(
                                text = { Text("Compartilhar comprovante") },
                                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                modifier = Modifier.testTag("share_borrower_loan_${loan.id}"),
                                onClick = {
                                    rowMenu = false
                                    val shareIntent = PdfPrintHelper.shareLoanPdf(context, loan, matchingBook, borrower)
                                    if (shareIntent != null) {
                                        context.startActivity(Intent.createChooser(shareIntent, "Compartilhar PDF"))
                                    } else {
                                        Toast.makeText(context, "Erro ao gerar PDF", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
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

    if (showCarteirinha) {
        CarteirinhaDialog(
            borrower = borrower,
            onDismiss = { showCarteirinha = false }
        )
    }

    if (showPanel) {
        val records by viewModel.records.collectAsStateWithLifecycle()
        // Lista inteira: a da tela segue a busca e esconderia alunos da turma.
        val everyone by viewModel.allBorrowers.collectAsStateWithLifecycle()
        EducDialog(
            onDismiss = { showPanel = false },
            title = "Painel do professor",
            subtitle = "Livros que estão com os alunos de ${borrower.name}",
            maxWidth = 620.dp,
            modifier = Modifier.testTag("teacher_panel_dialog"),
            actions = { TextButton(onClick = { showPanel = false }) { Text("Fechar", color = ThemeSecondaryText) } }
        ) {
            TeacherPanelView(borrower, loans, everyone, onExportPdf = { name, pdf -> sharePdf(context, name, pdf) }, records = records)
        }
    }

    if (showHistory) {
        // Listas inteiras: as da tela seguem a busca e esconderiam livros e leitores.
        val everyone by viewModel.allBorrowers.collectAsStateWithLifecycle()
        val allBooks by viewModel.allBooks.collectAsStateWithLifecycle()
        EducDialog(
            onDismiss = { showHistory = false },
            title = "Histórico de leitura",
            subtitle = borrower.name + if (borrower.classRoom.isNotBlank()) " · ${borrower.classRoom}" else "",
            maxWidth = 620.dp,
            modifier = Modifier.testTag("reading_history_dialog"),
            actions = { TextButton(onClick = { showHistory = false }) { Text("Fechar", color = ThemeSecondaryText) } }
        ) {
            ReadingHistoryView(borrower, loans, everyone, allBooks, onExportPdf = { name, pdf -> sharePdf(context, name, pdf) })
        }
    }
}

/** Tipos oferecidos no seletor de arquivos. Alguns gerenciadores marcam o CSV como texto ou binário. */
internal val SPREADSHEET_TYPES = arrayOf(
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-excel",
    "text/csv", "text/comma-separated-values", "text/plain", "application/csv", "application/octet-stream"
)

/** Lê a planilha escolhida, com o mesmo limite de tamanho do computador. Os erros já vêm explicados. */
internal fun readSpreadsheet(context: android.content.Context, uri: Uri): Result<List<com.example.data.SheetData>> = runCatching {
    val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: "planilha"
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > com.example.data.SpreadsheetReader.MAX_FILE_BYTES) throw com.example.data.SpreadsheetException("O arquivo passa de 20 MB. Divida a planilha e importe uma parte de cada vez.")
            out.write(buffer, 0, n)
        }
        out.toByteArray()
    } ?: throw com.example.data.SpreadsheetException("Não consegui abrir o arquivo.")
    val sheets = com.example.data.SpreadsheetReader.read(name, bytes)
    if (sheets.all { s -> s.rows.all { it.isBlank } }) throw com.example.data.SpreadsheetException("A planilha está vazia.")
    sheets
}.recoverCatching { e ->
    throw if (e is com.example.data.SpreadsheetException) e else com.example.data.SpreadsheetException("Não consegui ler a planilha. Salve como .xlsx ou .csv e tente de novo.")
}

/** Conferência antes de gravar: colunas, turma para todos e prévia de quem entra. */
@Composable
private fun StudentImportDialog(
    sheets: List<com.example.data.SheetData>,
    borrowers: List<BorrowerEntity>,
    onDismiss: () -> Unit,
    onConfirm: (List<BorrowerEntity>) -> Unit
) {
    val state = com.example.tools.rememberStudentImportState(sheets, borrowers)
    val plan = state.plan
    EducDialog(
        onDismiss = onDismiss,
        title = "Importar alunos",
        subtitle = "Confira as colunas antes de cadastrar.",
        maxWidth = 640.dp,
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = ThemeSecondaryText) }
            val label = plan.confirmLabel() ?: "Ninguém novo"
            Button(
                onClick = { onConfirm(plan.toBorrowers()) },
                enabled = plan.newOnes.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary),
                shape = EducShapes.control,
                modifier = Modifier.heightIn(min = 48.dp).testTag("import_students_confirm")
            ) { Text(label) }
        }
    ) {
        com.example.tools.StudentImportForm(state)
    }
}
