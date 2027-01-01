package com.example.tools

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.desk.ScanReply
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Modifier.onEnterKey(action: () -> Unit) =
    onPreviewKeyEvent { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) { action(); true } else false }

private fun day(time: Long) = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")).format(Date(time))

/**
 * Inventário do acervo ou de uma estante. [state] é o que está guardado no aparelho (nulo: nenhum inventário);
 * cada leitura chama [onChange], então dá para fechar o app e continuar outro dia.
 *
 * [scanButton] é a câmera, onde houver. Ela fica aberta e devolve cada código lido; recebe de volta a resposta para mostrar, e
 * espera enquanto a tela pergunta quantos exemplares há. No computador, o leitor USB digita direto no campo.
 */
@Composable
fun InventoryView(
    books: List<BookEntity>, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>,
    state: InventoryState?, onChange: (InventoryState?) -> Unit,
    onExport: (String, String) -> Unit, onExportPdf: (String, ByteArray) -> Unit, modifier: Modifier = Modifier,
    scanButton: (@Composable (reply: ScanReply?, waiting: Boolean, onCode: (String) -> Unit) -> Unit)? = null
) {
    if (state == null) { InventoryStart(books, shelves, positions, modifier) { onChange(InventoryState(shelf = it, startedAt = System.currentTimeMillis())) }; return }
    val inventory = remember(state, books, shelves, positions) { Inventory(state, books, shelves, positions) }
    val finished = state.finishedAt != null
    val scopeName = if (state.shelf == null) "Acervo inteiro" else shelves.firstOrNull { it.inventoryKey == state.shelf }?.name ?: "Estante apagada"
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var before by remember { mutableStateOf<InventoryState?>(null) }
    // Título que espera a pessoa dizer quantos exemplares há, e se a pergunta veio da câmera.
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    var fromCamera by rememberSaveable { mutableStateOf(false) }
    var reply by remember { mutableStateOf<ScanReply?>(null) }
    var discarding by rememberSaveable { mutableStateOf(false) }

    fun keep(next: InventoryState, text: String, good: Boolean) {
        before = state.takeIf { it != next }
        if (next != state) onChange(next)
        message = text to good
    }
    fun apply(result: Pair<InventoryState, InventoryHit>, camera: Boolean) {
        val (text, good) = when (val h = result.second) {
            is InventoryHit.Found -> when {
                h.count.found > h.count.expected -> "“${h.book.title}” está aqui, mas consta emprestado." to false
                h.count.expected > 1 -> "“${h.book.title}”: ${h.count.found} de ${h.count.expected} exemplares." to true
                else -> "“${h.book.title}” conferido." to true
            }
            is InventoryHit.Again -> "“${h.book.title}” já tinha sido conferido." to true
            is InventoryHit.WrongPlace -> "“${h.book.title}” não é desta estante." + (h.shelf?.let { " O lugar dele é $it." } ?: "") to false
            is InventoryHit.HowMany -> "“${h.book.title}” tem ${h.expected} exemplares para conferir." to true
            is InventoryHit.Unknown -> h.message to false
        }
        keep(result.first, text, good)
        val many = result.second as? InventoryHit.HowMany
        if (many != null) { fromCamera = camera; asking = many.book.inventoryKey }
        else if (camera) reply = result.second.reply(Inventory(result.first, books, shelves, positions).progress())
    }

    asking?.let { key ->
        val book = books.firstOrNull { it.inventoryKey == key }
        if (book == null) asking = null
        else {
            val expected = if (finished) state.counts[key]?.expected ?: 0 else book.availableQuantity.coerceAtLeast(0)
            CountDialog(book, expected, state.counts[key]?.found?.takeIf { it > 0 } ?: expected, onDismiss = { asking = null }) { n ->
                asking = null
                val counted = inventory.setCount(book, n)
                keep(counted, "“${book.title}”: $n de $expected exemplares.", n >= expected)
                if (fromCamera) reply = ScanReply(
                    book.title, "$n de $expected exemplares", if (n >= expected) ScanReply.Kind.OK else ScanReply.Kind.PROBLEM, book,
                    next = NEXT_BOOK, tally = Inventory(counted, books, shelves, positions).progress()
                )
            }
        }
    }
    if (discarding) AlertDialog(
        onDismissRequest = { discarding = false },
        title = { Text(if (finished) "Começar outro inventário?" else "Descartar este inventário?") },
        text = { Text(if (finished) "O resultado deste sai do app. Exporte antes se quiser guardar." else "O que já foi conferido se perde. Nenhum livro do acervo é apagado.") },
        confirmButton = { Button(onClick = { discarding = false; message = null; before = null; onChange(null) }, modifier = Modifier.testTag("confirmar_descarte")) { Text(if (finished) "Começar outro" else "Descartar") } },
        dismissButton = { TextButton(onClick = { discarding = false }) { Text("Cancelar") } }
    )

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        val total = inventory.total
        Column {
            Text(
                "$scopeName · " + (state.finishedAt?.let { "concluído em ${day(it)}" } ?: "começou em ${day(state.startedAt)}"),
                style = MaterialTheme.typography.bodyMedium, color = LibraryMuted
            )
            Text("${inventory.checked} de $total ${if (total == 1) "livro conferido" else "livros conferidos"}", style = MaterialTheme.typography.headlineSmall, color = LibraryInk)
            ProgressLine(if (total == 0) 0f else (inventory.checked / total.toFloat()).coerceAtMost(1f), Modifier.padding(top = 10.dp))
            if (finished) Text(
                when (val n = inventory.copiesMissing) { 0 -> "Nenhum exemplar faltou."; 1 -> "Falta 1 exemplar."; else -> "Faltam $n exemplares." },
                style = MaterialTheme.typography.titleMedium, color = if (inventory.copiesMissing == 0) StatusAvailableGreenText else StatusOverdueRedText, modifier = Modifier.padding(top = 12.dp)
            )
        }
        if (!finished) {
            if (state.shelf == null && shelves.isNotEmpty()) HerePicker(shelves, state.here) { onChange(state.copy(here = it)); message = null; before = null }
            fun submit() { if (code.isNotBlank()) { apply(inventory.scan(code), camera = false); code = "" } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    code, { code = it }, singleLine = true, label = { Text("Código do livro") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.weight(1f).testTag("codigo_inventario").onEnterKey(::submit)
                )
                scanButton?.invoke(reply, asking != null) { apply(inventory.scanByCamera(it), camera = true) }
            }
        }
        message?.let { (text, good) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text, style = MaterialTheme.typography.bodyLarge, color = if (good) StatusAvailableGreenText else StatusOverdueRedText, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
                before?.let { old -> TextButton(onClick = { before = null; message = null; onChange(old) }, modifier = Modifier.testTag("desfazer_leitura")) { Text("Desfazer") } }
            }
        }
        BookGroup("Fora do lugar", inventory.misplaced.map { it to inventory.place(it).ifEmpty { it.author } }, "Lidos em uma estante que não é a deles. Embaixo do título está o lugar certo.", { "Tirar" }) { keep(inventory.unmark(it), "“${it.title}” saiu da lista.", true) }
        BookGroup("Constam emprestados", inventory.stillLent.map { it to it.author }, "Estão na estante, mas a devolução não foi registrada.", null) {}
        val lacking = remember(inventory) { inventory.missing.associate { it.book.id to it } }
        BookGroup(
            if (finished) "Não encontrados" else "Falta conferir",
            inventory.missing.map { m -> m.book to listOf(if (m.expected > 1) "${if (m.lacking == 1) "Falta" else "Faltam"} ${m.lacking} de ${m.expected}" else "", inventory.place(m.book).ifEmpty { m.book.author }).filter { it.isNotEmpty() }.joinToString(" · ") },
            if (finished) "Se algum aparecer, marque aqui e exporte de novo." else "O que sobrar aqui quando você concluir está faltando na estante.",
            { if ((lacking[it.id]?.expected ?: 1) > 1) "Contar" else "Está aqui" }
        ) { b ->
            if ((lacking[b.id]?.expected ?: 1) > 1) { fromCamera = false; asking = b.inventoryKey }
            else keep(inventory.setCount(b, 1), "“${b.title}” conferido.", true)
        }
        BookGroup("Emprestados", inventory.away.map { it to it.author }, "Todos os exemplares estão com leitores. Não contam como falta.", null) {}
        InventoryActions(inventory, scopeName, finished, onExport, onExportPdf, onFinish = { message = null; before = null; onChange(inventory.finish(System.currentTimeMillis())) }, onResume = { message = null; before = null; onChange(inventory.resume()) }) { discarding = true }
    }
}

private const val NEXT_BOOK = "Leia o próximo ou toque em Concluir"

private fun Inventory.progress() = "$checked de $total"

/** O que a câmera mostra depois de um livro. Ela vê um título de cada vez, então o nome dele já diz de quem é o aviso. */
private fun InventoryHit.reply(progress: String): ScanReply = when (this) {
    is InventoryHit.Found -> when {
        count.found > count.expected -> ScanReply(book.title, "Está aqui, mas consta emprestado", ScanReply.Kind.PROBLEM, book, NEXT_BOOK, progress)
        count.expected > 1 -> ScanReply(book.title, "${count.found} de ${count.expected} exemplares", book = book, next = NEXT_BOOK, tally = progress)
        else -> ScanReply(book.title, "Conferido", book = book, next = NEXT_BOOK, tally = progress)
    }
    is InventoryHit.Again -> ScanReply(book.title, "Já tinha sido conferido", ScanReply.Kind.AGAIN, book, NEXT_BOOK, progress)
    is InventoryHit.WrongPlace -> ScanReply(book.title, "Não é desta estante." + (shelf?.let { " O lugar dele é $it." } ?: ""), ScanReply.Kind.PROBLEM, book, NEXT_BOOK, progress)
    is InventoryHit.HowMany -> ScanReply(book.title, "$expected exemplares para conferir", ScanReply.Kind.AGAIN, book, NEXT_BOOK, progress)
    is InventoryHit.Unknown -> ScanReply("Não deu para conferir", message, ScanReply.Kind.PROBLEM, next = NEXT_BOOK, tally = progress)
}

@Composable
private fun InventoryStart(books: List<BookEntity>, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, modifier: Modifier, onStart: (String?) -> Unit) {
    var shelfId by rememberSaveable { mutableStateOf<Int?>(null) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text("Escolha o que conferir e leia o código de cada livro. Dá para parar e continuar outro dia. No fim, você vê o que falta e o que está fora do lugar.", style = MaterialTheme.typography.bodyLarge, color = LibraryMuted)
        Section("O que conferir") {
            (listOf<ShelfEntity?>(null) + shelves).forEach { s ->
                val ids = positions.filter { it.shelfId == s?.id }.map { it.id }.toSet()
                val count = if (s == null) books.size else books.count { it.posicaoEstanteId in ids }
                Row(
                    Modifier.fillMaxWidth().toggleable(shelfId == s?.id, role = Role.RadioButton) { shelfId = s?.id }.heightIn(min = 52.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(shelfId == s?.id, null)
                    Text(s?.name ?: "O acervo inteiro", style = MaterialTheme.typography.bodyLarge, color = LibraryInk, modifier = Modifier.weight(1f).padding(start = 10.dp))
                    Text(if (count == 1) "1 livro" else "$count livros", style = MaterialTheme.typography.bodyMedium, color = LibraryMuted)
                }
            }
        }
        Button(
            onClick = { onStart(shelves.firstOrNull { it.id == shelfId }?.inventoryKey) },
            enabled = books.isNotEmpty(), modifier = Modifier.heightIn(min = 50.dp).testTag("comecar_inventario")
        ) { Text("Começar") }
    }
}

/** No inventário do acervo inteiro, diz em que estante a pessoa está: a lista mostra só ela e acusa livro de outra. */
@Composable
private fun HerePicker(shelves: List<ShelfEntity>, here: String?, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("estante_agora")) {
            Text("Conferindo: " + (shelves.firstOrNull { it.inventoryKey == here }?.name ?: "todas as estantes"), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("▾")
        }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text("Todas as estantes") }, { open = false; onPick(null) })
            shelves.forEach { s -> DropdownMenuItem({ Text(s.name) }, { open = false; onPick(s.inventoryKey) }) }
        }
    }
}

@Composable
private fun CountDialog(book: BookEntity, expected: Int, start: Int, onDismiss: () -> Unit, onCount: (Int) -> Unit) {
    var text by rememberSaveable(book.id) { mutableStateOf("$start") }
    val most = maxOf(book.totalQuantity, expected)
    val number = text.toIntOrNull()
    val valid = number != null && number in 0..most
    fun confirm() { if (valid) onCount(number!!) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quantos estão na estante?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("“${book.title}” devia ter $expected ${if (expected == 1) "exemplar" else "exemplares"} aqui, sem contar os emprestados.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    text, { text = it.filter(Char::isDigit).take(13) }, singleLine = true, label = { Text("Exemplares") }, isError = !valid,
                    supportingText = if (number != null && number > most) { { Text("O cadastro tem só $most.") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { confirm() }),
                    modifier = Modifier.testTag("contagem").onEnterKey(::confirm)
                )
            }
        },
        confirmButton = { Button(onClick = ::confirm, enabled = valid, modifier = Modifier.testTag("confirmar_contagem")) { Text("Confirmar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun InventoryActions(
    inventory: Inventory, scopeName: String, finished: Boolean, onExport: (String, String) -> Unit, onExportPdf: (String, ByteArray) -> Unit,
    onFinish: () -> Unit, onResume: () -> Unit, onDiscard: () -> Unit
) {
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val tall = Modifier.heightIn(min = 48.dp)
    fun pdf() {
        busy = true; failed = false
        scope.launch {
            val result = runCatching { withContext(Dispatchers.Default) { inventoryPdf(inventory, scopeName, System.currentTimeMillis()) } }
            busy = false
            result.onSuccess { onExportPdf("educlib-inventario-${inventoryYear(inventory.state)}.pdf", it) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; failed = true }
        }
    }
    val pdfLabel = if (busy) "Gerando…" else "Resultado em PDF"
    val pdfButton: @Composable () -> Unit = { Text(pdfLabel) }
    val spreadsheet = { onExport("educlib-inventario.csv", inventory.csv()) }
    val expressive = LocalExpressive.current
    if (failed) Text("Não foi possível gerar o PDF.", style = MaterialTheme.typography.bodyMedium, color = StatusOverdueRedText)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (expressive) {
            if (!finished) Button(onClick = onFinish, modifier = tall.testTag("concluir_inventario")) { Text("Concluir") }
            SplitButton(pdfLabel, ::pdf, "Outras formas de exportar", listOf("Planilha (CSV)" to spreadsheet), Modifier.testTag("inventario_pdf"), enabled = !busy, filled = finished)
        } else if (finished) Button(onClick = ::pdf, enabled = !busy, modifier = tall.testTag("inventario_pdf")) { pdfButton() }
        else {
            Button(onClick = onFinish, modifier = tall.testTag("concluir_inventario")) { Text("Concluir") }
            OutlinedButton(onClick = ::pdf, enabled = !busy, modifier = tall.testTag("inventario_pdf")) { pdfButton() }
        }
        if (!expressive) OutlinedButton(onClick = spreadsheet, modifier = tall) { Text("Planilha (CSV)") }
        if (finished) OutlinedButton(onClick = onResume, modifier = tall.testTag("continuar_inventario")) { Text("Continuar conferindo") }
        TextButton(onClick = onDiscard, modifier = tall.testTag("descartar_inventario")) { Text(if (finished) "Começar outro" else "Descartar") }
    }
}

/** [books] vem com a linha de baixo de cada um: o lugar, o autor ou quantos faltam. */
@Composable
private fun BookGroup(title: String, books: List<Pair<BookEntity, String>>, note: String?, action: ((BookEntity) -> String)?, onAction: (BookEntity) -> Unit) {
    if (books.isEmpty()) return
    var limit by remember { mutableStateOf(8) }
    Section("$title · ${books.size}", note) {
        Column(Modifier.animateContentSize()) {
            books.take(limit).forEach { (b, detail) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(b.title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (action != null) TextButton(onClick = { onAction(b) }) { Text(action(b)) }
                }
            }
            // De 50 em 50: um acervo grande inteiro na tela de uma vez trava aparelho simples.
            if (books.size > limit) TextButton(onClick = { limit += 50 }, modifier = Modifier.padding(start = 6.dp)) { Text(if (books.size - limit <= 50) "Ver os ${books.size}" else "Ver mais 50") }
        }
    }
}
