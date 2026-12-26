package com.example.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tudo o que [borrower] já leu, por ano, com o PDF para o boletim ou o portfólio. [borrowers] e [books] são a
 * lista inteira, sem o filtro da busca. O PDF só é criado quando a pessoa pede; [onExportPdf] recebe o nome e os
 * bytes, e quem chama deixa ela escolher onde salvar ou com quem compartilhar.
 */
@Composable
fun ReadingHistoryView(
    borrower: BorrowerEntity, loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, books: List<BookEntity>,
    onExportPdf: (String, ByteArray) -> Unit, modifier: Modifier = Modifier
) {
    val history = remember(borrower, loans, borrowers, books) { buildReadingHistory(borrower, loans, borrowers, books) }
    val tips = remember(borrower, loans, borrowers, books) { readingTips(borrower, loans, borrowers, books) }
    var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
    // Desfazer um empréstimo pode tirar o ano escolhido da lista.
    val year = chosen?.takeIf { it in history.years }
    val shown = remember(history, year) { history.of(year) }
    val date = remember { SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (history.entries.isEmpty()) {
            Text("Os livros aparecem aqui depois do primeiro empréstimo.", style = MaterialTheme.typography.bodyLarge, color = LibraryMuted)
            ReadingTips(tips)
            return@Column
        }
        Text(shown.summary(), style = MaterialTheme.typography.titleMedium, color = LibraryInk, modifier = Modifier.testTag("resumo_historico"))
        if (history.years.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(year == null, { chosen = null }, label = { Text("Tudo") })
            history.years.forEach { y -> FilterChip(year == y, { chosen = y }, label = { Text("$y") }, modifier = Modifier.testTag("historico_$y")) }
        }
        ReadingTips(tips)
        shown.entries.groupBy { it.year }.forEach { (y, list) ->
            Column(Modifier.fillMaxWidth()) {
                Text("$y", style = MaterialTheme.typography.titleSmall, color = LibraryMuted, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp).semantics { heading() })
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(LibraryPaper).padding(vertical = 4.dp)) {
                    list.forEach { e ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(e.title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (e.author.isNotBlank()) Text(e.author, style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                e.returned?.let { date.format(Date(it)) } ?: "Em leitura",
                                style = MaterialTheme.typography.bodySmall, color = if (e.returned == null) LibraryForest else LibraryMuted
                            )
                        }
                    }
                }
            }
        }
        Button(
            enabled = !busy,
            onClick = {
                busy = true; failed = false
                scope.launch {
                    val result = runCatching { withContext(Dispatchers.Default) { readingHistoryPdf(borrower, history, year, System.currentTimeMillis()) } }
                    busy = false
                    result.onSuccess { onExportPdf(readingHistoryFileName(borrower, year), it) }.onFailure { if (it is CancellationException) throw it; failed = true }
                }
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("historico_pdf")
        ) { Text(if (busy) "Gerando…" else if (year == null) "Gerar PDF" else "Gerar PDF de $year") }
        if (failed) Text("Não foi possível gerar o PDF.", style = MaterialTheme.typography.bodyMedium, color = StatusOverdueRedText, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Text(
            "A data é a da devolução. O PDF leva o nome, a turma e os livros, sem atrasos nem bloqueios. Ele só é criado agora, e você escolhe onde salvar ou com quem compartilhar.",
            style = MaterialTheme.typography.bodySmall, color = LibraryMuted
        )
    }
}
