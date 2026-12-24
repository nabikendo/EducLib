package com.example.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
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
import com.example.data.SharedFiles
import com.example.tools.InventoryView
import com.example.tools.ReportsView
import com.example.tools.SchoolYearView
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibrarySurfaceAlt
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.delay

private const val UNDO_MS = 9_000L

/**
 * Aviso com "Desfazer". O tempo só corre com esta janela em foco: se a devolução foi feita dentro de um
 * diálogo, o aviso espera a pessoa fechá-lo.
 */
@Composable
internal fun UndoBar(viewModel: LibraryViewModel, glass: GlassState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val step by viewModel.undo.collectAsStateWithLifecycle()
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(step, focused) { val s = step; if (s != null && focused) { delay(UNDO_MS); viewModel.dismissUndo(s) } }
    // Guarda o último texto para ele não sumir antes de a barra terminar de sair.
    var text by remember { mutableStateOf("") }
    LaunchedEffect(step) { step?.let { text = it.message } }
    AnimatedVisibility(step != null, modifier, enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
        val surface = if (isExpressive) Modifier.clip(CircleShape).background(LibrarySurfaceAlt) else Modifier.glass(glass, CircleShape)
        Row(Modifier.padding(horizontal = 16.dp).widthIn(max = 460.dp).then(surface).heightIn(min = 56.dp).padding(start = 22.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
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
    LaunchedEffect(Unit) { viewModel.loadTerms() }
    ReportsView(
        loans, borrowers, { name, csv -> shareCsv(context, name, csv) },
        onExportPdf = { name, pdf -> sharePdf(context, name, pdf) }, terms = terms, onTermsChange = viewModel::setTerms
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
    InventoryView(books, shelves, positions, { name, csv -> shareCsv(context, name, csv) }, scanButton = { ContinuousScan(it) })
}

/** Lê um livro atrás do outro: a câmera reabre sozinha até a pessoa voltar. */
@Composable
private fun ContinuousScan(onCode: (String) -> String) {
    val latest by rememberUpdatedState(onCode)
    var prompt by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ScanContract()) { result -> prompt = result.contents?.let { latest(it) } }
    fun options(text: String) = ScanOptions().setOrientationLocked(false).setBeepEnabled(true).setPrompt(text)
    LaunchedEffect(prompt) { prompt?.let { prompt = null; launcher.launch(options("$it\nLeia o próximo ou volte para terminar.")) } }
    IconButton(onClick = { launcher.launch(options("Aponte para o código do livro")) }, modifier = Modifier.padding(start = 6.dp).size(56.dp)) {
        Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Ler com a câmera", tint = LibraryForest)
    }
}

@Composable
internal fun SchoolYearPage(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val borrowers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    SchoolYearView(borrowers, loans, onApply = { moves ->
        viewModel.turnYear(context, moves) { year ->
            Toast.makeText(context, if (year == null) "Não foi possível virar o ano. Nada foi alterado." else "Ano virado: ${year.moved} mudaram de turma e ${year.left.size} saíram.", Toast.LENGTH_LONG).show()
        }
    })
}
