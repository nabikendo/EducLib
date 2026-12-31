package com.example.print

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.BookEntity
import kotlin.math.roundToInt

/** Etiqueta do livro: a parte da lombada à esquerda e o código de barras à direita. */
class LabelInfo(val title: String, val cdd: String, val notation: String, val place: String, val code: BookCode) {
    internal val matrix = encodeCode(code.text, code.format)
}

fun labelOf(book: BookEntity) = LabelInfo(book.title.trim(), suggestedCdd(book.genre), authorNotation(book.author, book.title), book.location.trim(), bookCode(book))

/** Largura ÷ altura da etiqueta, igual à das folhas de 24 (63,5 × 33,9 mm). */
const val LABEL_RATIO = 63.5f / 33.9f

fun DrawScope.drawLabel(info: LabelInfo, measurer: TextMeasurer) {
    val u = size.width / 100f
    drawRoundRect(Color.White, cornerRadius = CornerRadius(2.5f * u))
    fun put(value: String, px: Float, weight: FontWeight, x: Float, y: Float, width: Float, mono: Boolean = false) {
        val t = measurer.measure(
            value,
            TextStyle(TicketInk, px.toSp(), weight, fontFamily = if (mono) FontFamily.Monospace else FontFamily.SansSerif, textAlign = TextAlign.Center),
            overflow = TextOverflow.Ellipsis, maxLines = 1, density = this, layoutDirection = layoutDirection,
            constraints = Constraints.fixedWidth(width.roundToInt())
        )
        drawText(t, topLeft = Offset(x, y))
    }
    put(info.cdd, 7.2f * u, FontWeight.Bold, 3 * u, 9 * u, 25 * u)
    put(info.notation, 6.4f * u, FontWeight.Bold, 3 * u, 19 * u, 25 * u)
    put(info.place, 3.8f * u, FontWeight.Medium, 3 * u, 32 * u, 25 * u)
    // Linha tracejada: dá para recortar e colar só a parte da lombada.
    drawLine(TicketInk.copy(alpha = 0.4f), Offset(30.5f * u, 4 * u), Offset(30.5f * u, size.height - 4 * u), 0.4f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.6f * u, 1.4f * u)))
    put(info.title, 4.3f * u, FontWeight.SemiBold, 34 * u, 4.5f * u, 62 * u)
    info.matrix?.let { drawModules(it, Offset(34 * u, 13.5f * u), 62 * u, 26 * u) }
    put(info.code.text, 4.2f * u, FontWeight.Medium, 34 * u, 42.5f * u, 62 * u, mono = true)
}

private const val DPI = 300
private fun mm(value: Float) = value / 25.4f * DPI

/** Uma folha A4 em pé, em 300 dpi: quantas peças cabem e onde cada uma fica. */
enum class SheetKind(val columns: Int, val rows: Int, internal val itemW: Float, internal val itemH: Float, internal val gapX: Float, internal val gapY: Float) {
    /** 6 carteirinhas de 58 × 108 mm, com linha de corte. */
    TICKETS(3, 2, 58f, 58f * TICKET_RATIO, 5f, 8f),
    /** 9 carteirinhas do tamanho de um cartão de banco, com a linha de corte na beira. */
    CARDS(3, 3, BANK_CARD_WIDTH, BANK_CARD_HEIGHT, 5f, 6f),
    /** 24 etiquetas de 63,5 × 33,9 mm, a medida das folhas adesivas comuns. */
    LABELS(3, 8, 63.5f, 33.9f, 2.6f, 0f);

    val perPage: Int get() = columns * rows
}

const val PAGE_WIDTH_MM = 210f
const val PAGE_HEIGHT_MM = 297f

/** Desenha a folha com até [SheetKind.perPage] peças. Uma por vez: cada folha ocupa uns 35 MB de memória. */
fun renderSheet(kind: SheetKind, count: Int, draw: DrawScope.(Int) -> Unit): ImageBitmap {
    require(count in 1..kind.perPage)
    return renderBitmap(mm(PAGE_WIDTH_MM).roundToInt(), mm(PAGE_HEIGHT_MM).roundToInt()) {
        val w = mm(kind.itemW).roundToInt().toFloat()
        val h = mm(kind.itemH).roundToInt().toFloat()
        val left = (size.width - kind.columns * w - (kind.columns - 1) * mm(kind.gapX)) / 2
        val top = (size.height - kind.rows * h - (kind.rows - 1) * mm(kind.gapY)) / 2
        repeat(count) { i ->
            val x = (left + (i % kind.columns) * (w + mm(kind.gapX))).roundToInt().toFloat()
            val y = (top + (i / kind.columns) * (h + mm(kind.gapY))).roundToInt().toFloat()
            inset(x, y, size.width - x - w, size.height - y - h) { draw(i) }
            // No cartão a linha é a medida exata; no bilhete fica fora, para não cortar a serrilha.
            val gap = if (kind == SheetKind.TICKETS) mm(1.5f) else 0f
            if (kind != SheetKind.LABELS) drawRect(
                Color(0xFFB5B5B5), Offset(x - gap, y - gap), Size(w + 2 * gap, h + 2 * gap),
                style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)))
            )
        }
    }
}

/** A carteirinha como imagem, com margem branca, para enviar ou guardar. */
fun renderTicketImage(info: TicketInfo, measurer: TextMeasurer, format: CardFormat = CardFormat.TICKET, width: Int = 900): ImageBitmap {
    // Margem inteira: numa fração de pixel, as linhas do QR ficam com frestas e a câmera não lê.
    val margin = (width / 14).toFloat()
    return renderBitmap(width, ((width - 2 * margin) * format.ratio + 2 * margin).roundToInt()) {
        inset(margin, margin) { drawTicket(info, measurer, format = format) }
    }
}

fun renderLabelImage(info: LabelInfo, measurer: TextMeasurer, width: Int = 1000): ImageBitmap =
    renderBitmap(width, (width / LABEL_RATIO).roundToInt()) { drawLabel(info, measurer) }

private fun renderBitmap(width: Int, height: Int, draw: DrawScope.() -> Unit): ImageBitmap {
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(width.toFloat(), height.toFloat())) {
        drawRect(Color.White)
        draw()
    }
    return bitmap
}
