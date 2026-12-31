package com.example.desktop

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.print.*
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryOutline
import com.example.ui.theme.StatusOverdueRedText
import java.awt.FileDialog
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.awt.print.Book
import java.awt.print.PageFormat
import java.awt.print.Pageable
import java.awt.print.Paper
import java.awt.print.Printable
import java.awt.print.PrinterJob
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** As folhas A4 prontas para a impressora. O Java pede a mesma página várias vezes; só a última fica na memória. */
internal fun sheetsOf(kind: SheetKind, total: Int, draw: DrawScope.(Int) -> Unit): Pageable {
    val pages = (0 until total).chunked(kind.perPage)
    val format = PageFormat().apply {
        paper = Paper().apply {
            setSize(PAGE_WIDTH_MM / 25.4 * 72, PAGE_HEIGHT_MM / 25.4 * 72)
            setImageableArea(0.0, 0.0, width, height)
        }
    }
    var last: Pair<Int, BufferedImage>? = null
    val printable = Printable { graphics, page, index ->
        val items = pages.getOrNull(index) ?: return@Printable Printable.NO_SUCH_PAGE
        val image = last?.takeIf { it.first == index }?.second
            ?: renderSheet(kind, items.size) { draw(items[it]) }.toAwtImage().also { last = index to it }
        (graphics as Graphics2D).run {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(image, 0, 0, page.width.toInt(), page.height.toInt(), null)
        }
        Printable.PAGE_EXISTS
    }
    return Book().apply { append(printable, format, pages.size) }
}

internal class DesktopPrinting(private val measurer: TextMeasurer) {
    /** Devolve false se a pessoa cancelou na janela da impressora. */
    suspend fun print(name: String, kind: SheetKind, total: Int, draw: DrawScope.(Int, TextMeasurer) -> Unit): Boolean {
        val job = PrinterJob.getPrinterJob()
        job.jobName = name
        job.setPageable(sheetsOf(kind, total) { draw(it, measurer) })
        if (!job.printDialog()) return false
        withContext(Dispatchers.IO) { job.print() }
        return true
    }

    /** Devolve o arquivo salvo, ou null se a pessoa cancelou. */
    suspend fun save(suggested: String, draw: (TextMeasurer) -> ImageBitmap): File? {
        val dialog = FileDialog(null as java.awt.Frame?, "Salvar imagem", FileDialog.SAVE).apply { file = "$suggested.png"; isVisible = true }
        val name = dialog.file ?: return null
        val target = File(dialog.directory, if (name.endsWith(".png", ignoreCase = true)) name else "$name.png")
        withContext(Dispatchers.IO) { check(ImageIO.write(draw(measurer).toAwtImage(), "png", target)) { "Este computador não gravou o PNG." } }
        return target
    }
}

/** Nome de arquivo aceito no Windows e no Linux. */
internal fun fileName(prefix: String, name: String): String =
    "$prefix-" + java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        .lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "sem-nome" }

/** Estado comum dos diálogos: o que está acontecendo e a última mensagem. */
private class JobState(private val scope: kotlinx.coroutines.CoroutineScope) {
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    fun run(work: suspend () -> String?) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            message = try { work() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                "Não deu certo: ${e.message ?: "a impressora ou o disco recusou o arquivo"}."
            }
            busy = false
        }
    }
}

@Composable
private fun rememberTools(): Pair<DesktopPrinting, JobState> {
    val fonts = LocalFontFamilyResolver.current
    val scope = rememberCoroutineScope()
    return remember(fonts) { DesktopPrinting(TextMeasurer(fonts, Density(1f), LayoutDirection.Ltr, 64)) to JobState(scope) }
}

@Composable
private fun PrintDialog(title: String, job: JobState, onDismiss: () -> Unit, onSave: (() -> Unit)?, onPrint: () -> Unit, saveText: String = "Salvar imagem", content: @Composable ColumnScope.() -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        // Numa janela baixa o conteúdo rola, em vez de sumir atrás dos botões.
        Column(Modifier.widthIn(min = 380.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            content()
            job.message?.let { Text(it, color = LibraryMuted, modifier = Modifier.padding(top = 12.dp)) }
        }
    },
    confirmButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onSave != null) OutlinedButton(onClick = onSave, enabled = !job.busy) { Text(saveText) }
            Button(onClick = onPrint, enabled = !job.busy) { Text(if (job.busy) "Enviando…" else "Imprimir") }
        }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Fechar") } }
)

private const val SENT = "Enviado para a impressora."

/** Bilhete ou cartão. A escolha fica guardada para a próxima vez. */
@Composable
private fun CardFormatPicker(prefs: DesktopPreferences, modifier: Modifier = Modifier) = Column(modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CardFormat.entries.forEach { f -> FilterChip(selected = prefs.cardFormat == f, onClick = { prefs.cardFormat = f }, label = { Text(f.label) }) }
    }
    Text(prefs.cardFormat.hint, style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
}

@Composable
internal fun TicketDialog(borrower: BorrowerEntity, prefs: DesktopPreferences, onDismiss: () -> Unit) {
    val (printing, job) = rememberTools()
    val format = prefs.cardFormat
    val info = remember(borrower) { ticketOf(borrower) }
    PrintDialog(
        "Carteirinha", job, onDismiss,
        onSave = { job.run { printing.save(fileName("carteirinha", borrower.name)) { renderTicketImage(info, it, format) }?.let { "Imagem salva em ${it.path}." } } },
        onPrint = { job.run { if (printing.print("Carteirinha do EducLib", format.sheet, 1) { _, m -> drawPrintedTicket(info, m, format) }) SENT else null } }
    ) {
        AnimatedTicket(info, 210.dp, Modifier.padding(vertical = 8.dp), format)
        CardFormatPicker(prefs, Modifier.fillMaxWidth().padding(top = 6.dp))
    }
}

@Composable
internal fun LabelDialog(book: BookEntity, onDismiss: () -> Unit) {
    val (printing, job) = rememberTools()
    val info = remember(book) { labelOf(book) }
    PrintDialog(
        "Etiqueta", job, onDismiss,
        onSave = { job.run { printing.save(fileName("etiqueta", book.title)) { renderLabelImage(info, it) }?.let { "Imagem salva em ${it.path}." } } },
        onPrint = { job.run { if (printing.print("Etiqueta do EducLib", SheetKind.LABELS, 1) { _, m -> drawLabel(info, m) }) SENT else null } }
    ) {
        BookLabel(info, Modifier.fillMaxWidth().border(1.dp, LibraryOutline, RoundedCornerShape(8.dp)))
        Text(
            (if (info.code.isIsbn) "O código de barras é o ISBN. " else "Sem ISBN válido, o código leva o começo do título. ") +
                "A CDD e a notação de autor são sugestões: confira antes de colar.",
            style = MaterialTheme.typography.bodySmall, color = LibraryMuted, modifier = Modifier.padding(top = 10.dp)
        )
    }
}

/**
 * A etiqueta que vai no livro emprestado, uma por exemplar. A pessoa diz qual é a primeira etiqueta livre da folha, e o
 * EducLib lembra onde parou. [onSavePdf] escolhe onde gravar e devolve false se a pessoa desistiu.
 */
@Composable
internal fun LoanLabelsDialog(loans: List<LoanEntity>, books: List<BookEntity>, prefs: DesktopPreferences, onSavePdf: (String, ByteArray) -> Boolean, onDismiss: () -> Unit) {
    val (printing, job) = rememberTools()
    val labels = remember(loans, books) { loanLabelsOf(loans, books) }
    val sheet = SheetKind.LABELS
    var start by remember { mutableStateOf(prefs.labelStart) }
    fun used() { prefs.labelStart = (start + labels.size) % sheet.perPage }
    PrintDialog(
        if (labels.size == 1) "Etiqueta do empréstimo" else "${labels.size} etiquetas do empréstimo", job, onDismiss,
        saveText = "Salvar PDF", onSave = { if (onSavePdf(LOAN_LABEL_FILE, loanLabelsPdf(labels, start))) used() },
        onPrint = {
            job.run {
                val from = start
                if (printing.print("Etiqueta de empréstimo do EducLib", sheet, from + labels.size) { i, m -> if (i >= from) drawLoanLabel(labels[i - from], m) }) { used(); SENT } else null
            }
        }
    ) {
        labels.firstOrNull()?.let { LoanLabel(it, Modifier.width(420.dp).border(1.dp, LibraryOutline, RoundedCornerShape(8.dp))) }
        if (labels.size > 1) Text("As outras saem na sequência, uma por exemplar.", style = MaterialTheme.typography.bodySmall, color = LibraryMuted, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.width(420.dp).padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Começar na etiqueta ${start + 1} de ${sheet.perPage}", style = MaterialTheme.typography.titleSmall)
                Text("Linha ${start / sheet.columns + 1}, coluna ${start % sheet.columns + 1} da folha", style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
            }
            IconButton(onClick = { start = (start + sheet.perPage - 1) % sheet.perPage }) { Icon(Icons.Outlined.Remove, contentDescription = "Etiqueta anterior da folha") }
            IconButton(onClick = { start = (start + 1) % sheet.perPage }) { Icon(Icons.Outlined.Add, contentDescription = "Próxima etiqueta da folha") }
        }
        Text(
            "A folha é a de 24 etiquetas adesivas (63,5 × 33,9 mm); imprima em tamanho real. Em papel comum, recorte pela moldura.",
            style = MaterialTheme.typography.bodySmall, color = LibraryMuted, modifier = Modifier.width(420.dp).padding(top = 8.dp)
        )
    }
}

/** [everyone] é o cadastro inteiro, para avisar de matrícula repetida mesmo com a lista filtrada. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrintAllDialog(cards: Boolean, borrowers: List<BorrowerEntity>, books: List<BookEntity>, prefs: DesktopPreferences, everyone: List<BorrowerEntity> = borrowers, onDismiss: () -> Unit) {
    val (printing, job) = rememberTools()
    val format = prefs.cardFormat
    val kind = if (cards) format.sheet else SheetKind.LABELS
    val groups = remember(borrowers) { ticketGroups(borrowers) }
    var group by remember { mutableStateOf<String?>(null) }
    val people = remember(borrowers, group) { ticketsOf(borrowers, group) }
    val warning = remember(people, everyone) { repeatedCodeWarning(people, everyone) }
    val count = if (cards) people.size else books.size
    val pages = (count + kind.perPage - 1) / kind.perPage
    PrintDialog(
        if (cards) "Imprimir carteirinhas" else "Imprimir etiquetas", job, onDismiss, onSave = null,
        onPrint = {
            job.run {
                val sent = if (cards) {
                    val infos = withContext(Dispatchers.Default) { people.map { ticketOf(it) } }
                    printing.print("Carteirinhas do EducLib", kind, count) { i, m -> drawPrintedTicket(infos[i], m, format) }
                } else {
                    val infos = withContext(Dispatchers.Default) { books.map(::labelOf) }
                    printing.print("Etiquetas do EducLib", kind, count) { i, m -> drawLabel(infos[i], m) }
                }
                if (sent) SENT else null
            }
        }
    ) {
        if (cards && groups.size > 1) FlowRow(
            Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = group == null, onClick = { group = null }, label = { Text("Todos") })
            groups.forEach { g -> FilterChip(selected = group == g, onClick = { group = g }, label = { Text(g) }) }
        }
        if (cards) CardFormatPicker(prefs, Modifier.fillMaxWidth().padding(bottom = 12.dp))
        Text(
            "$count ${if (cards) "carteirinha(s)" else "etiqueta(s)"} em $pages folha(s) A4. " +
                (if (cards) "Entram os leitores que aparecem na lista. Imprima em tamanho real."
                else "Entram os livros que aparecem na lista. A medida é a das folhas de 24 etiquetas (63,5 × 33,9 mm); imprima em tamanho real."),
            color = LibraryMuted
        )
        if (cards) warning?.let { Text(it, color = StatusOverdueRedText, modifier = Modifier.padding(top = 12.dp)) }
    }
}
