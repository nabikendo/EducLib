package com.example.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.camera.CodeCamera
import com.example.desk.ScanReply
import com.example.data.SharedFiles
import com.example.tools.InventoryView
import com.example.catalog.CatalogView
import com.example.tools.ReportsView
import com.example.tools.SchoolCalendarView
import com.example.tools.WriteOffsView
import com.example.tools.SchoolYearView
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibrarySurfaceAlt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** O tempo de ler a frase. Quem pede mais tempo na acessibilidade do Android recebe mais. */
private const val UNDO_MS = 4_000L
private const val BIG_UNDO_MS = 9_000L

/**
 * Aviso com "Desfazer". O tempo só corre com esta janela em foco: se a devolução foi feita dentro de um
 * diálogo, o aviso espera a pessoa fechá-lo. Arrastar para o lado tira o aviso na hora.
 */
@Composable
internal fun UndoBar(viewModel: LibraryViewModel, glass: GlassState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val step by viewModel.undo.collectAsStateWithLifecycle()
    val focused = LocalWindowInfo.current.isWindowFocused
    val wanted = if (step?.big == true) BIG_UNDO_MS else UNDO_MS
    val stay = androidx.compose.ui.platform.LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(wanted, containsText = true, containsControls = true) ?: wanted
    LaunchedEffect(step, focused) { val s = step; if (s != null && focused) { delay(stay); viewModel.dismissUndo(s) } }
    // Guarda o último texto para ele não sumir antes de a barra terminar de sair.
    var text by remember { mutableStateOf("") }
    // Ação que deu certo confirma com som/vibração, se a pessoa deixou ligado em Ajustes.
    LaunchedEffect(step) { step?.let { text = it.message; AppPrefs.confirmFeedback(context) } }
    AnimatedVisibility(step != null, modifier, enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
        val surface = if (isExpressive) Modifier.clip(CircleShape).background(LibrarySurfaceAlt) else Modifier.glass(glass, CircleShape)
        var drag by remember { mutableStateOf(0f) }
        LaunchedEffect(step) { if (step != null) drag = 0f }
        val far = with(androidx.compose.ui.platform.LocalDensity.current) { 72.dp.toPx() }
        val swipe = Modifier.graphicsLayer { translationX = drag; alpha = 1f - (kotlin.math.abs(drag) / (far * 3)).coerceIn(0f, 0.7f) }.draggable(
            rememberDraggableState { drag += it }, androidx.compose.foundation.gestures.Orientation.Horizontal,
            onDragStopped = { if (kotlin.math.abs(drag) > far) step?.let(viewModel::dismissUndo) else drag = 0f }
        )
        Row(Modifier.then(swipe).padding(horizontal = 16.dp).widthIn(max = 460.dp).then(surface).heightIn(min = 56.dp).padding(start = 22.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite })
            TextButton(
                onClick = { viewModel.undoLast(context) { done -> if (!done) Toast.makeText(context, "Não deu para desfazer: a biblioteca mudou depois disso.", Toast.LENGTH_LONG).show() } },
                modifier = Modifier.padding(start = 6.dp).heightIn(min = 48.dp).testTag("desfazer")
            ) { Text("Desfazer", fontWeight = FontWeight.SemiBold, color = LibraryForest) }
        }
    }
}

internal fun shareCsv(context: Context, name: String, content: String) {
    runCatching {
        val file = SharedFiles.file(context, name).apply { writeText(content) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"; putExtra(Intent.EXTRA_STREAM, uri); clipData = ClipData.newRawUri(name, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, "Enviar planilha"))
    }.onFailure { Toast.makeText(context, "Não foi possível gerar a planilha.", Toast.LENGTH_LONG).show() }
}

@Composable
internal fun ReportsPage(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val borrowers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    val terms by viewModel.terms.collectAsStateWithLifecycle()
    val records by viewModel.records.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadTerms() }
    ReportsView(
        loans, borrowers, { name, csv -> shareCsv(context, name, csv) },
        onExportPdf = { name, pdf -> sharePdf(context, name, pdf) }, terms = terms, onTermsChange = viewModel::setTerms,
        records = records, onGoal = { room, year, books -> viewModel.editRecords(context) { r, now -> r.withGoal(room, year, books, now) } }
    )
}

@Composable
internal fun SchoolCalendarPage(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    val records by viewModel.records.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    SchoolCalendarView(records, loans, onChange = { viewModel.editRecords(context, it) }, onMoveDue = {
        viewModel.moveDueDates(context) { moved -> if (moved == null) Toast.makeText(context, "Não foi possível mudar os prazos.", Toast.LENGTH_LONG).show() }
    })
}

@Composable
internal fun WriteOffsPage(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    val records by viewModel.records.collectAsStateWithLifecycle()
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    WriteOffsView(
        records, books, onWriteOff = { w, done -> viewModel.writeOff(context, w, onResult = done) }, onRecover = { w, done -> viewModel.recoverWriteOff(context, w, done) },
        onExport = { name, csv -> shareCsv(context, name, csv) }
    )
}

/** Consulta do acervo pelo celular do aluno. A partir do Android 17, responder na rede local pede permissão. */
@Composable
internal fun CatalogPage(viewModel: LibraryViewModel) {
    val open by viewModel.openCatalog.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val view = LocalView.current
    // Com a tela apagada o Android corta a rede do app, e quem está procurando fica sem resposta.
    DisposableEffect(open != null) { view.keepScreenOn = open != null; onDispose { view.keepScreenOn = false } }
    val withNetwork = rememberLocalNetwork { problem = "Sem a permissão de dispositivos próximos, os celulares não conseguem abrir a consulta. Ela pode ser dada em Configurações > Apps > EducLib > Permissões." }
    fun start() = withNetwork { busy = true; problem = null; viewModel.startCatalog { busy = false; problem = it } }
    CatalogView(
        open, busy, problem, "Deixe o EducLib aberto: se o app sair da tela por muito tempo, o Android para a consulta.",
        onStart = ::start, onStop = { problem = null; viewModel.stopCatalog {} }, onRefresh = ::start
    )
}

/**
 * Abre o seletor do Android para a pessoa escolher onde o PDF vai (Drive, e-mail, WhatsApp, Arquivos...). A cópia
 * fica no cache do app e é apagada por [SharedFiles.cleanUp]; nenhum outro app recebe o arquivo sem a escolha dela.
 */
internal fun sharePdf(context: Context, name: String, pdf: ByteArray) {
    runCatching {
        val file = SharedFiles.file(context, name).apply { writeBytes(pdf) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, uri); clipData = ClipData.newRawUri(name, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, "Enviar relatório em PDF"))
    }.onFailure { Toast.makeText(context, "Não foi possível abrir o relatório.", Toast.LENGTH_LONG).show() }
}

@Composable
internal fun InventoryPage(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val positions by viewModel.positions.collectAsStateWithLifecycle()
    val saved by viewModel.inventory.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadInventory() }
    val inventory = saved ?: return // ainda lendo o que está guardado
    InventoryView(
        books, shelves, positions, inventory.state, viewModel::setInventory,
        onExport = { name, csv -> shareCsv(context, name, csv) }, onExportPdf = { name, pdf -> sharePdf(context, name, pdf) },
        scanButton = { reply, waiting, onCode -> InventoryCamera(reply, waiting, onCode) }
    )
}

/** A câmera do inventário, aberta de um livro ao outro. Quando há vários exemplares, a pergunta aparece por cima dela. */
@Composable
internal fun InventoryCamera(reply: ScanReply?, waiting: Boolean, onCode: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    // A resposta da vez passada não vale para a câmera que acabou de abrir.
    var old by remember { mutableStateOf<ScanReply?>(null) }
    IconButton(onClick = { old = reply; open = true }, modifier = Modifier.padding(start = 6.dp).size(56.dp)) {
        Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Ler com a câmera", tint = LibraryForest)
    }
    if (open) CodeCamera(ScanTarget.INVENTORY, reply.takeIf { it !== old }, onCode, onClose = { open = false }, waiting = waiting)
}

/** Grava no arquivo que a pessoa escolheu. Só devolve true com tudo escrito e o arquivo fechado sem erro. */
internal fun writeDocument(context: Context, uri: Uri, content: ByteArray): Boolean = runCatching {
    val output = context.contentResolver.openOutputStream(uri, "wt") ?: error("sem acesso ao arquivo")
    output.use { it.write(content) }
}.isSuccess

@Composable
internal fun SchoolYearPage(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val borrowers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    // Aqui não basta a folha de compartilhar: ela não diz se o arquivo foi mesmo guardado.
    var waiting by remember { mutableStateOf<Pair<ByteArray, () -> Unit>?>(null) }
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        // Nulo se o Android fechou a tela enquanto a pessoa escolhia o lugar: o arquivo fica vazio e não conta como salvo.
        val request = waiting
        waiting = null
        if (uri != null) scope.launch {
            val done = request != null && withContext(Dispatchers.IO) { writeDocument(context, uri, request.first) }
            if (done) request?.second?.invoke()
            Toast.makeText(context, if (done) "Histórico salvo." else "O PDF não foi gravado. Salve de novo.", Toast.LENGTH_LONG).show()
        }
    }
    SchoolYearView(borrowers, loans, books, onSavePdf = { name, pdf, onSaved ->
        waiting = pdf to onSaved
        runCatching { save.launch(name) }.onFailure { waiting = null; Toast.makeText(context, "Não foi possível abrir a tela de salvar.", Toast.LENGTH_LONG).show() }
    }, onApply = { moves ->
        viewModel.turnYear(context, moves) { year ->
            Toast.makeText(context, if (year == null) "Não foi possível virar o ano. Nada foi alterado." else "Ano virado: ${year.moved} mudaram de turma e ${year.left.size} saíram.", Toast.LENGTH_LONG).show()
        }
    })
}
