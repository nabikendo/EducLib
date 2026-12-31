package com.example.print

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.example.data.BookEntity
import com.example.data.LoanEntity
import com.example.pdf.PdfColor
import com.example.pdf.PdfDocument
import com.example.pdf.PdfFont
import com.example.pdf.PdfPage
import com.example.pdf.PdfText
import com.google.zxing.BarcodeFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val LOAN_LABEL_FILE = "educlib-etiqueta-emprestimo.pdf"

/** A etiqueta que vai no livro emprestado: o que é, com quem está e até quando. */
class LoanLabelInfo(val title: String, val reader: String, val group: String, val lent: String, val due: String, val copy: String, val code: String?) {
    internal val matrix = code?.let { encodeCode(it, BarcodeFormat.QR_CODE) }
}

/** Uma etiqueta por exemplar. O QR é o código do livro: no balcão, ler a etiqueta acha o empréstimo. */
fun loanLabelsOf(loans: List<LoanEntity>, books: List<BookEntity>): List<LoanLabelInfo> {
    val day = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))
    return loans.flatMap { loan ->
        val code = books.firstOrNull { it.id == loan.bookId }?.let { bookCode(it).text }
        List(loan.quantity.coerceAtLeast(1)) { i ->
            LoanLabelInfo(
                loan.bookTitle.trim(), loan.borrowerName.trim(), readerGroup(loan.borrowerClass),
                day.format(Date(loan.loanDate)), day.format(Date(loan.dueDate)), if (loan.quantity > 1) "exemplar ${i + 1} de ${loan.quantity}" else "", code
            )
        }
    }
}

/** O empréstimo guarda "Aluno - 7º A" ou "Prof - 7º A"; na etiqueta, o aluno leva só a turma. */
private fun readerGroup(saved: String): String = when {
    saved.startsWith("Aluno - ") -> saved.removePrefix("Aluno - ").trim()
    saved.startsWith("Prof - ") -> listOf("Professor", saved.removePrefix("Prof - ").trim()).filter { it.isNotEmpty() && it != "Sem Turma" }.joinToString(" ")
    else -> saved.trim()
}

/** Os empréstimos que acabaram de sair para [borrowerId]: o mais novo de cada livro. */
fun List<LoanEntity>.justLent(borrowerId: Int, bookIds: Collection<Int>): List<LoanEntity> =
    bookIds.distinct().mapNotNull { book -> filter { it.returnDate == null && it.bookId == book && it.borrowerId == borrowerId }.maxWithOrNull(compareBy({ it.loanDate }, { it.id })) }

/** Quem desenha a etiqueta: o PDF ou a tela. As medidas são em pontos, a partir do canto de cima da etiqueta. */
private interface LabelPen {
    fun text(x: Float, baseline: Float, text: String, font: PdfFont, size: Float, soft: Boolean = false)
    fun bar(x: Float, y: Float, w: Float, h: Float, soft: Boolean = false)
}

private const val POINTS = 72 / 25.4f
private val LABEL_W = SheetKind.LABELS.itemW * POINTS
private val LABEL_H = SheetKind.LABELS.itemH * POINTS
private const val EDGE = 10f
private const val QR = 40f

private fun LoanLabelInfo.draw(pen: LabelPen) {
    val width = LABEL_W - 2 * EDGE
    // A moldura ajuda a recortar quando a folha é comum.
    val inset = 3f; val line = 0.4f
    pen.bar(inset, inset, LABEL_W - 2 * inset, line, true); pen.bar(inset, LABEL_H - inset - line, LABEL_W - 2 * inset, line, true)
    pen.bar(inset, inset, line, LABEL_H - 2 * inset, true); pen.bar(LABEL_W - inset - line, inset, line, LABEL_H - 2 * inset, true)

    if (PdfFont.BOLD.width(title, 13f) <= width) pen.text(EDGE, 23f, title, PdfFont.BOLD, 13f)
    else PdfText.wrap(title, PdfFont.BOLD, 9.5f, width, 2).forEachIndexed { i, part -> pen.text(EDGE, 17f + 10.5f * i, part, PdfFont.BOLD, 9.5f) }
    // Num nome comprido, quem encurta é o nome: a turma é o que diz aonde levar o livro.
    val tail = if (group.isEmpty()) "" else " · $group"
    val name = PdfText.fit(reader, PdfFont.REGULAR, 8f, (width - PdfFont.REGULAR.width(tail, 8f)).coerceAtLeast(width / 3))
    pen.text(EDGE, 40f, PdfText.fit(name + tail, PdfFont.REGULAR, 8f, width), PdfFont.REGULAR, 8f)
    pen.text(EDGE, 55f, "DEVOLVER ATÉ", PdfFont.BOLD, 6f, soft = true)
    pen.text(EDGE + PdfFont.BOLD.width("DEVOLVER ATÉ", 6f) + 5f, 55f, copy, PdfFont.REGULAR, 6f, soft = true)
    pen.text(EDGE, 73f, due, PdfFont.BOLD, 19f)
    pen.text(EDGE, 85.5f, "Emprestado em $lent", PdfFont.REGULAR, 6.2f, soft = true)

    val m = matrix ?: return
    val dot = QR / m.width
    val x0 = LABEL_W - EDGE - QR; val y0 = LABEL_H - EDGE - QR
    for (row in 0 until m.height) {
        var col = 0
        while (col < m.width) {
            if (!m[col, row]) { col++; continue }
            var end = col
            while (end < m.width && m[end, row]) end++
            pen.bar(x0 + col * dot, y0 + row * dot, (end - col) * dot, dot)
            col = end
        }
    }
}

private class PdfPen(private val page: PdfPage, private val x0: Float, private val y0: Float) : LabelPen {
    private val black = PdfColor(0, 0, 0); private val gray = PdfColor(95, 95, 95); private val hair = PdfColor(190, 190, 190)
    override fun text(x: Float, baseline: Float, text: String, font: PdfFont, size: Float, soft: Boolean) = page.text(x0 + x, y0 + baseline, text, font, size, if (soft) gray else black)
    override fun bar(x: Float, y: Float, w: Float, h: Float, soft: Boolean) = page.fillRect(x0 + x, y0 + y, w, h, if (soft) hair else black)
}

/** O arquivo para imprimir, na medida das folhas de 24 etiquetas. [start] é a primeira etiqueta livre da folha, a partir de 0. */
fun loanLabelsPdf(labels: List<LoanLabelInfo>, start: Int = 0): ByteArray {
    val kind = SheetKind.LABELS
    val document = PdfDocument("Etiquetas de empréstimo")
    val gapX = kind.gapX * POINTS; val gapY = kind.gapY * POINTS
    labels.withIndex().groupBy { (it.index + start) / kind.perPage }.toSortedMap().values.forEach { onPage ->
        val page = document.addPage()
        val left = (page.width - kind.columns * LABEL_W - (kind.columns - 1) * gapX) / 2
        val top = (page.height - kind.rows * LABEL_H - (kind.rows - 1) * gapY) / 2
        onPage.forEach { (i, label) ->
            val slot = (i + start) % kind.perPage
            label.draw(PdfPen(page, left + slot % kind.columns * (LABEL_W + gapX), top + slot / kind.columns * (LABEL_H + gapY)))
        }
    }
    return document.toByteArray()
}

/** A mesma etiqueta na tela e na impressora do computador. */
fun DrawScope.drawLoanLabel(info: LoanLabelInfo, measurer: TextMeasurer) {
    val u = size.width / LABEL_W
    drawRect(Color.White)
    info.draw(object : LabelPen {
        override fun text(x: Float, baseline: Float, text: String, font: PdfFont, size: Float, soft: Boolean) {
            if (text.isEmpty()) return
            fun measure(points: Float) = measurer.measure(
                text, TextStyle(if (soft) Color(0xFF5F5F5F) else Color.Black, (points * u).toSp(), if (font == PdfFont.BOLD) FontWeight.Bold else FontWeight.Normal, fontFamily = FontFamily.SansSerif),
                softWrap = false, maxLines = 1, density = this@drawLoanLabel, layoutDirection = layoutDirection
            )
            // As linhas foram medidas com a letra do PDF; uma letra mais larga encolhe em vez de sair da etiqueta.
            val room = font.width(text, size) * u
            val t = measure(size).let { if (it.size.width <= room) it else measure(size * room / it.size.width) }
            drawText(t, topLeft = Offset(x * u, baseline * u - t.firstBaseline))
        }
        override fun bar(x: Float, y: Float, w: Float, h: Float, soft: Boolean) =
            drawRect(if (soft) Color(0xFFBEBEBE) else Color.Black, Offset(x * u, y * u), Size(w * u, h * u))
    })
}

@Composable
fun LoanLabel(info: LoanLabelInfo, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.aspectRatio(LABEL_RATIO).semantics { contentDescription = "Etiqueta de ${info.title}, com ${info.reader}${if (info.group.isEmpty()) "" else ", ${info.group}"}, devolver até ${info.due}" }) { drawLoanLabel(info, measurer) }
}
