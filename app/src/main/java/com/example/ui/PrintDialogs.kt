package com.example.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.print.PrintAttributes
import android.print.PrintManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.SharedFiles
import com.example.data.isBlocked
import com.example.print.*
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryOutline
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Transforma os desenhos compartilhados em imagem para enviar e em PDF para imprimir. */
internal class Printing(private val context: Context, private val measurer: TextMeasurer) {
    /** [message] vai junto da imagem: vira a legenda no WhatsApp e o texto do e-mail, e dá para mudar antes de enviar. */
    suspend fun share(name: String, chooser: String, message: String? = null, draw: (TextMeasurer) -> ImageBitmap) {
        val file = withContext(Dispatchers.IO) {
            SharedFiles.file(context, name).also { f ->
                f.outputStream().use { draw(measurer).asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        send(file, "image/png", chooser, message)
    }

    /** As mesmas folhas da impressora, num PDF para mandar à gráfica ou a quem vai imprimir. */
    suspend fun sharePdf(name: String, chooser: String, kind: SheetKind, total: Int, draw: DrawScope.(Int, TextMeasurer) -> Unit) {
        val file = withContext(Dispatchers.IO) { writePdf(SharedFiles.file(context, name), kind, total) { draw(it, measurer) } }
        send(file, "application/pdf", chooser)
    }

    /** Um PDF que já vem pronto, como o das etiquetas de empréstimo. */
    suspend fun sharePdf(name: String, chooser: String, pdf: () -> ByteArray) =
        send(withContext(Dispatchers.IO) { SharedFiles.file(context, name).also { it.writeBytes(pdf()) } }, "application/pdf", chooser)

    suspend fun printPdf(job: String, pdf: () -> ByteArray) = print(job, withContext(Dispatchers.IO) { SharedFiles.file(context, "impressao.pdf").also { it.writeBytes(pdf()) } })

    private fun send(file: File, mime: String, chooser: String, message: String? = null) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            if (message != null) putExtra(Intent.EXTRA_TEXT, message)
            clipData = ClipData.newRawUri(chooser, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, chooser))
    }

    suspend fun print(job: String, kind: SheetKind, total: Int, draw: DrawScope.(Int, TextMeasurer) -> Unit) {
        print(job, withContext(Dispatchers.IO) { writePdf(SharedFiles.file(context, "impressao.pdf"), kind, total) { draw(it, measurer) } })
    }

    private fun print(job: String, file: File) {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        manager.print(job, FilePrintDocumentAdapter(file), PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).setMinMargins(PrintAttributes.Margins.NO_MARGINS).build())
    }
}

/** Uma folha por vez na memória; a anterior é liberada antes de desenhar a próxima. */
internal fun writePdf(target: File, kind: SheetKind, total: Int, draw: DrawScope.(Int) -> Unit): File {
    val pdf = PdfDocument()
    try {
        (0 until total).chunked(kind.perPage).forEachIndexed { index, items ->
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
            val bitmap = renderSheet(kind, items.size) { draw(items[it]) }.asAndroidBitmap()
            page.canvas.drawBitmap(bitmap, null, Rect(0, 0, 595, 842), Paint(Paint.FILTER_BITMAP_FLAG))
            pdf.finishPage(page)
            bitmap.recycle()
        }
        target.outputStream().use(pdf::writeTo)
    } finally {
        pdf.close()
    }
    return target
}

@Composable
internal fun rememberPrinting(): Printing {
    val context = LocalContext.current
    val fonts = LocalFontFamilyResolver.current
    return remember(context, fonts) { Printing(context, TextMeasurer(fonts, Density(1f), LayoutDirection.Ltr, 64)) }
}

/** Foto guardada no aparelho, reduzida ao que a carteirinha usa. Avatares desenhados e endereços ficam de fora. */
private fun ticketPhoto(context: Context, path: String?): ImageBitmap? {
    if (path.isNullOrBlank() || path.startsWith("avatar:") || path.startsWith("http")) return null
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val bytes = com.example.data.PhotoVault.of(context).read(File(path.removePrefix("file://"))) ?: return null
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
    if (size.outWidth <= 0) return null
    var sample = 1
    while (minOf(size.outWidth, size.outHeight) / (sample * 2) >= 400) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}

@Composable
private fun PrintActions(onDismiss: () -> Unit, busy: Boolean, onPrint: () -> Unit, onShare: () -> Unit) = FlowRow(
    // Com letra grande os três não cabem lado a lado: o que sobra desce, em vez de se espremer.
    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically
) {
    TextButton(onClick = onDismiss) { Text("Fechar", color = LibraryMuted) }
    OutlinedButton(onClick = onPrint, enabled = !busy, shape = EducShapes.control, modifier = Modifier.heightIn(min = 48.dp)) { Text("Imprimir") }
    Button(onClick = onShare, enabled = !busy, shape = EducShapes.control, modifier = Modifier.heightIn(min = 48.dp)) { Text("Enviar") }
}

/** Executa uma impressão ou envio e mostra o problema, se houver, sem fechar o diálogo. */
@Composable
private fun rememberJob(): Pair<Boolean, (suspend () -> Unit) -> Unit> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    return busy to { work ->
        if (!busy) {
            busy = true
            scope.launch {
                try { work() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                    Toast.makeText(context, "Não foi possível gerar o arquivo. Confira o espaço livre e tente de novo.", Toast.LENGTH_LONG).show()
                } finally { busy = false }
            }
        }
    }
}

/** Bilhete ou cartão. A escolha fica guardada: quem imprime uma turma por mês não precisa lembrar dela. */
@Composable
private fun CardFormatPicker(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val format = AppPrefs.cardFormat
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EducFilterRow(
            options = CardFormat.entries.map { it.label }, selected = format.label, tagPrefix = "card_format_",
            onSelect = { chosen -> AppPrefs.setCardFormat(context, CardFormat.entries.first { it.label == chosen }) }
        )
        Text(format.hint, style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
    }
}

@Composable
fun CarteirinhaDialog(borrower: BorrowerEntity, onDismiss: () -> Unit) {
    val format = AppPrefs.cardFormat
    val context = LocalContext.current
    val printing = rememberPrinting()
    val (busy, run) = rememberJob()
    val info by produceState<TicketInfo?>(null, borrower) {
        value = withContext(Dispatchers.IO) { ticketOf(borrower, runCatching { ticketPhoto(context, borrower.photoUri) }.getOrNull()) }
    }
    EducDialog(
        onDismiss = onDismiss,
        title = "Carteirinha",
        maxWidth = 460.dp,
        actions = {
            PrintActions(
                onDismiss, busy || info == null,
                onPrint = { info?.let { t -> run { printing.print("Carteirinha do EducLib", format.sheet, 1) { _, m -> drawPrintedTicket(t, m, format) } } } },
                onShare = { info?.let { t -> run { printing.share("carteirinha.png", "Enviar carteirinha", cardMessage(t)) { m -> renderTicketImage(t, m, format) } } } }
            )
        }
    ) {
        if (borrower.isBlocked(System.currentTimeMillis())) EducNotice(text = "Leitor bloqueado por atraso.", danger = true, icon = Icons.Outlined.Block)
        Box(Modifier.fillMaxWidth().heightIn(min = 200.dp).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            info?.let { AnimatedTicket(it, width = 230.dp, format = format) }
        }
        // Embaixo, perto de Imprimir e Enviar: em cima, empurraria o QR para fora da tela num celular baixo.
        CardFormatPicker()
        Text(
            "Ao enviar, vai junto um passo a passo para guardar na carteira do celular.",
            style = MaterialTheme.typography.bodySmall, color = LibraryMuted
        )
    }
}

/**
 * Várias de uma vez, 6 bilhetes ou 9 cartões por folha A4: uma turma ou todos os leitores que aparecem na lista. [everyone] é o
 * cadastro inteiro, para avisar de matrícula repetida mesmo com a lista filtrada.
 */
@Composable
fun PrintTicketsDialog(borrowers: List<BorrowerEntity>, everyone: List<BorrowerEntity>, onDismiss: () -> Unit) {
    val all = "Todos"
    val groups = remember(borrowers) { ticketGroups(borrowers) }
    var group by remember { mutableStateOf(all) }
    val chosen = remember(borrowers, group) { ticketsOf(borrowers, group.takeIf { it != all }) }
    val warning = remember(chosen, everyone) { repeatedCodeWarning(chosen, everyone) }
    val format = AppPrefs.cardFormat
    BatchDialog(
        title = "Imprimir carteirinhas", count = chosen.size, one = "carteirinha", many = "carteirinhas", kind = format.sheet,
        note = "Entram os leitores que aparecem na lista agora. As fotos não saem nesta impressão. Imprima em tamanho real, sem ajustar à página.",
        onDismiss = onDismiss,
        onShare = { printing ->
            val infos = withContext(Dispatchers.Default) { chosen.map { ticketOf(it) } }
            printing.sharePdf("carteirinhas.pdf", "Enviar carteirinhas em PDF", format.sheet, infos.size) { i, m -> drawPrintedTicket(infos[i], m, format) }
        },
        header = {
            if (groups.size > 1) EducFilterRow(options = listOf(all) + groups, selected = group, onSelect = { group = it }, tagPrefix = "ticket_group_")
            CardFormatPicker()
            warning?.let { EducNotice(text = it, danger = true, icon = Icons.Outlined.Block) }
        }
    ) { printing ->
        val infos = withContext(Dispatchers.Default) { chosen.map { ticketOf(it) } }
        printing.print("Carteirinhas do EducLib", format.sheet, infos.size) { i, m -> drawPrintedTicket(infos[i], m, format) }
    }
}

@Composable
fun PrintLabelsDialog(books: List<BookEntity>, onDismiss: () -> Unit) = BatchDialog(
    title = "Imprimir etiquetas", count = books.size, one = "etiqueta", many = "etiquetas", kind = SheetKind.LABELS,
    note = "Entram os livros que aparecem na lista agora. A folha segue a medida de 24 etiquetas adesivas (63,5 × 33,9 mm); imprima em tamanho real, sem ajustar à página.",
    onDismiss = onDismiss
) { printing ->
    val infos = withContext(Dispatchers.Default) { books.map(::labelOf) }
    printing.print("Etiquetas do EducLib", SheetKind.LABELS, infos.size) { i, m -> drawLabel(infos[i], m) }
}

@Composable
private fun BatchDialog(
    title: String, count: Int, one: String, many: String, kind: SheetKind, note: String, onDismiss: () -> Unit,
    onShare: (suspend (Printing) -> Unit)? = null, header: @Composable () -> Unit = {}, work: suspend (Printing) -> Unit
) {
    val printing = rememberPrinting()
    val (busy, run) = rememberJob()
    val pages = (count + kind.perPage - 1) / kind.perPage
    EducDialog(
        onDismiss = onDismiss, title = title, maxWidth = 460.dp,
        subtitle = "$count ${if (count == 1) one else many} em $pages ${if (pages == 1) "folha" else "folhas"} A4",
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = LibraryMuted) }
            Button(onClick = { run { work(printing) } }, enabled = !busy && count > 0, shape = EducShapes.control, modifier = Modifier.heightIn(min = 48.dp)) {
                if (busy) EducLoading(size = 18.dp) else Text("Imprimir")
            }
        }
    ) {
        header()
        Text(note, style = MaterialTheme.typography.bodyMedium, color = LibraryMuted)
        // No corpo, e não no rodapé: três botões lado a lado não cabem num celular estreito.
        if (onShare != null) OutlinedButton(
            onClick = { run { onShare(printing) } }, enabled = !busy && count > 0, shape = EducShapes.control,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("share_tickets_pdf")
        ) { Text("Enviar em PDF") }
    }
}

/**
 * A etiqueta que vai no livro emprestado, uma por exemplar. As folhas adesivas têm 24: a pessoa diz qual é a primeira livre, e
 * o EducLib lembra onde parou.
 */
@Composable
fun LoanLabelsDialog(loans: List<LoanEntity>, books: List<BookEntity>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val printing = rememberPrinting()
    val (busy, run) = rememberJob()
    val labels = remember(loans, books) { loanLabelsOf(loans, books) }
    val perPage = SheetKind.LABELS.perPage
    var start by remember { mutableStateOf(AppPrefs.labelStart) }
    val used = { AppPrefs.setLabelStart(context, (start + labels.size) % perPage) }
    EducDialog(
        onDismiss = onDismiss, title = if (labels.size == 1) "Etiqueta do empréstimo" else "${labels.size} etiquetas do empréstimo", maxWidth = 460.dp,
        actions = {
            PrintActions(
                onDismiss, busy || labels.isEmpty(),
                onPrint = { run { printing.printPdf("Etiqueta de empréstimo do EducLib") { loanLabelsPdf(labels, start) }; used() } },
                onShare = { run { printing.sharePdf(LOAN_LABEL_FILE, "Enviar etiqueta em PDF") { loanLabelsPdf(labels, start) }; used() } }
            )
        }
    ) {
        labels.firstOrNull()?.let { LoanLabel(it, Modifier.fillMaxWidth().testTag("loan_label")) }
        if (labels.size > 1) Text("As outras saem na sequência, uma por exemplar.", style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Começar na etiqueta ${start + 1} de $perPage", style = MaterialTheme.typography.titleSmall, color = LibraryInk, modifier = Modifier.testTag("label_start"))
                Text("Linha ${start / SheetKind.LABELS.columns + 1}, coluna ${start % SheetKind.LABELS.columns + 1} da folha", style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
            }
            IconButton(onClick = { start = (start + perPage - 1) % perPage }, modifier = Modifier.size(48.dp).testTag("label_before")) { Icon(Icons.Outlined.Remove, contentDescription = "Etiqueta anterior da folha", tint = LibraryInk) }
            IconButton(onClick = { start = (start + 1) % perPage }, modifier = Modifier.size(48.dp).testTag("label_after")) { Icon(Icons.Outlined.Add, contentDescription = "Próxima etiqueta da folha", tint = LibraryInk) }
        }
        Text(
            "A folha é a de 24 etiquetas adesivas (63,5 × 33,9 mm); imprima em tamanho real. Em papel comum, recorte pela moldura.",
            style = MaterialTheme.typography.bodySmall, color = LibraryMuted
        )
    }
}

@Composable
fun FichaEtiquetaDialog(book: BookEntity, onDismiss: () -> Unit) {
    val printing = rememberPrinting()
    val (busy, run) = rememberJob()
    var tab by remember { mutableStateOf("Etiqueta") }
    val label = remember(book) { labelOf(book) }
    EducDialog(
        onDismiss = onDismiss, title = "Etiqueta e ficha", subtitle = book.title, maxWidth = 560.dp,
        actions = {
            if (tab == "Etiqueta") PrintActions(
                onDismiss, busy,
                onPrint = { run { printing.print("Etiqueta do EducLib", SheetKind.LABELS, 1) { _, m -> drawLabel(label, m) } } },
                onShare = { run { printing.share("etiqueta.png", "Enviar etiqueta") { m -> renderLabelImage(label, m) } } }
            ) else TextButton(onClick = onDismiss) { Text("Fechar", color = LibraryMuted) }
        }
    ) {
        EducFilterRow(options = listOf("Etiqueta", "Ficha catalográfica"), selected = tab, onSelect = { tab = it })
        if (tab == "Etiqueta") {
            BookLabel(label, Modifier.fillMaxWidth().border(0.5.dp, LibraryOutline, RoundedCornerShape(10.dp)))
            Text(
                (if (label.code.isIsbn) "O código de barras é o ISBN. " else "Sem ISBN válido, o código leva o começo do título. ") +
                    "Recorte na linha tracejada para colar a parte da esquerda na lombada.",
                style = MaterialTheme.typography.bodySmall, color = LibraryMuted
            )
        } else CatalogCard(book, label)
        Text(
            "A CDD vem do gênero e a notação de autor é simplificada: são sugestões para conferir, não a classificação oficial.",
            style = MaterialTheme.typography.bodySmall, color = LibraryMuted
        )
    }
}

/** A ficha é papel: fundo branco e texto preto, também no modo escuro. */
@Composable
private fun CatalogCard(book: BookEntity, label: LabelInfo) {
    val ink = Color(0xFF111111)
    val author = remember(book.author) {
        val parts = com.example.data.knownAuthor(book.author).split(" ")
        if (parts.size > 1) "${parts.last().uppercase()}, ${parts.dropLast(1).joinToString(" ")}" else parts.single().uppercase()
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).border(0.5.dp, LibraryOutline, RoundedCornerShape(12.dp)).padding(18.dp)
    ) {
        HorizontalDivider(color = ink, thickness = 1.dp)
        Row(Modifier.padding(vertical = 12.dp)) {
            Column(Modifier.width(64.dp)) {
                Text(label.cdd, style = MaterialTheme.typography.labelLarge, color = ink)
                Text(label.notation, style = MaterialTheme.typography.labelLarge, color = ink)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (author.isNotEmpty()) Text(author, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = ink)
                Text(book.title + (if (author.isNotEmpty()) " / ${book.author}" else "") + "." + (if (book.year > 0) " — ${book.year}." else ""), style = MaterialTheme.typography.bodyMedium, color = ink)
                if (book.isbn.isNotBlank()) Text("ISBN ${book.isbn.trim()}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.SansSerif, color = ink)
                Text(if (book.genre.isBlank()) "I. Título." else "1. ${book.genre}. I. Título.", style = MaterialTheme.typography.bodySmall, color = ink)
            }
        }
        HorizontalDivider(color = ink, thickness = 1.dp)
    }
}
