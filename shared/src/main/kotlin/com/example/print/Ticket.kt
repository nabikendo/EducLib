package com.example.print

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.BorrowerEntity
import com.google.zxing.BarcodeFormat
import com.google.zxing.common.BitMatrix
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Papel e tinta da carteirinha. Não seguem o modo escuro: é um objeto de papel, e o leitor precisa do contraste. */
private val StudentPaper = Color(0xFFCDD9EC)
private val TeacherPaper = Color(0xFFF0DFC4)
internal val TicketInk = Color(0xFF14203A)

/** O que aparece numa carteirinha. O telefone fica de fora de propósito: ela circula de mão em mão. */
class TicketInfo(
    val name: String,
    val fields: List<Pair<String, String>>,
    val code: String,
    val paper: Color,
    val photo: ImageBitmap? = null
) {
    internal val matrix: BitMatrix? = encodeCode(code, BarcodeFormat.QR_CODE)
    internal val dots: List<Dot> = matrix?.let(::scatter).orEmpty()
}

fun ticketOf(borrower: BorrowerEntity, photo: ImageBitmap? = null): TicketInfo {
    val student = borrower.type == "Aluno"
    val code = borrowerCode(borrower)
    return TicketInfo(
        name = borrower.name.trim(),
        fields = if (student) listOfNotNull(
            "TURMA" to borrower.classRoom.ifBlank { "—" },
            ("MATRÍCULA" to code).takeIf { code != borrower.name.trim() }
        ) else listOfNotNull("PROFESSOR" to borrower.identifier.trim().ifBlank { "—" }),
        code = code, paper = if (student) StudentPaper else TeacherPaper, photo = photo
    )
}

/** Um módulo do QR: onde ele começa solto, onde termina e em que momento viaja. */
internal class Dot(val x: Int, val y: Int, val startX: Float, val startY: Float, val delay: Float)

/** Espalha os módulos num disco. Eles se juntam em grupos, a partir de três pontos, como tinta aparecendo. */
private fun scatter(m: BitMatrix): List<Dot> {
    val random = Random(m.width * 31 + 7)
    val seeds = listOf(0.72f to 0.45f, 0.20f to 0.55f, 0.50f to 0.12f)
    return buildList {
        for (y in 0 until m.height) for (x in 0 until m.width) if (m[x, y]) {
            val angle = random.nextFloat() * 2 * PI.toFloat()
            val radius = sqrt(random.nextFloat()) * 0.5f
            val near = seeds.minOf { (sx, sy) -> hypot(x / m.width.toFloat() - sx, y / m.height.toFloat() - sy) }
            add(Dot(x, y, 0.5f + cos(angle) * radius, 0.5f + sin(angle) * radius, (near * 1.25f + random.nextFloat() * 0.12f).coerceIn(0f, 1f)))
        }
    }
}

/**
 * Os dois tamanhos da carteirinha. As medidas do desenho são em centésimos da largura: [ratio] é altura ÷ largura e
 * [tear], a linha de pontos entre o nome e o QR.
 */
enum class CardFormat(
    val label: String, val hint: String, val sheet: SheetKind, val ratio: Float,
    internal val tear: Float, internal val orgY: Float, internal val nameY: Float, internal val nameSize: Float,
    internal val photoY: Float, internal val fieldsY: Float, internal val qr: Float, internal val small: Float
) {
    /** O bilhete com picote, maior e mais fácil de ler de longe. */
    TICKET("Bilhete", "5,8 × 10,8 cm, com as letras e o QR maiores.", SheetKind.TICKETS, TICKET_RATIO, 110f, 27f, 33f, 12.5f, 41f, 83f, 58f, 1f),
    /** O tamanho de um cartão de banco, com as letras miúdas um pouco maiores para compensar. */
    BANK("Cartão", "5,4 × 8,6 cm, como um cartão de banco: cabe na carteira.", SheetKind.CARDS, BANK_CARD_HEIGHT / BANK_CARD_WIDTH, 88f, 21.5f, 27.5f, 11f, 38f, 66f, 52f, 1.1f)
}

internal const val TICKET_RATIO = 1.86f
/** ISO/IEC 7810 ID-1, em milímetros e em pé. */
internal const val BANK_CARD_WIDTH = 53.98f
internal const val BANK_CARD_HEIGHT = 85.6f
/** O raio do canto de um cartão de banco (3,18 mm), em centésimos da largura. */
private const val CARD_CORNER = 5.9f

/** O contorno da carteirinha, para a sombra na tela. */
class CardShape(private val format: CardFormat) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Generic(cardPath(size, format))
}

private fun cardPath(size: Size, format: CardFormat): Path = when (format) {
    CardFormat.TICKET -> ticketPath(size)
    CardFormat.BANK -> Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(CARD_CORNER * size.width / 100f))) }
}

/** Bilhete com serrilha em cima e embaixo, cantos mordidos e dois furos na linha do picote. */

private fun ticketPath(size: Size): Path {
    val u = size.width / 100f
    val body = Path().apply { addRect(Rect(Offset.Zero, size)) }
    val bites = Path().apply {
        val count = 13
        val step = size.width / count
        for (i in 0..count) for (y in listOf(0f, size.height)) addOval(Rect(Offset(i * step, y), if (i == 0 || i == count) 5f * u else 1.9f * u))
        for (x in listOf(0f, size.width)) addOval(Rect(Offset(x, CardFormat.TICKET.tear * u), 3.2f * u))
    }
    return Path.combine(PathOperation.Difference, body, bites)
}

/** Moldura fina com os cantos recortados, como nos bilhetes antigos. */
private fun framePath(r: Rect, notch: Float) = Path().apply {
    moveTo(r.left + notch, r.top)
    lineTo(r.right - notch, r.top); quadraticTo(r.right - notch, r.top + notch, r.right, r.top + notch)
    lineTo(r.right, r.bottom - notch); quadraticTo(r.right - notch, r.bottom - notch, r.right - notch, r.bottom)
    lineTo(r.left + notch, r.bottom); quadraticTo(r.left + notch, r.bottom - notch, r.left, r.bottom - notch)
    lineTo(r.left, r.top + notch); quadraticTo(r.left + notch, r.top + notch, r.left + notch, r.top)
    close()
}

/**
 * Desenha a carteirinha inteira na área atual. [progress] vai de 0 (pontos soltos) a 1 (QR pronto); em 1 os
 * módulos são quadrados inteiros, sem frestas, que é o que a câmera lê.
 */
fun DrawScope.drawTicket(info: TicketInfo, measurer: TextMeasurer, progress: Float = 1f, format: CardFormat = CardFormat.TICKET) {
    val u = size.width / 100f
    val tear = format.tear
    val small = format.small
    drawPath(cardPath(size, format), info.paper)
    val line = TicketInk.copy(alpha = 0.28f)
    drawPath(framePath(Rect(6 * u, 6.5f * u, 94 * u, (tear - 5) * u), 5 * u), line, style = Stroke(0.4f * u))
    drawPath(framePath(Rect(6 * u, (tear + 5) * u, 94 * u, size.height - 6.5f * u), 5 * u), line, style = Stroke(0.4f * u))
    for (i in 0..19) drawCircle(Color.White, 0.75f * u, Offset((7.5f + i * 4.47f) * u, tear * u))

    fun text(value: String, px: Float, weight: FontWeight, width: Float, lines: Int = 1, mono: Boolean = false, spacing: Float = 0f): TextLayoutResult =
        measurer.measure(
            value,
            TextStyle(
                color = TicketInk, fontSize = px.toSp(), lineHeight = (px * 1.08f).toSp(), fontWeight = weight,
                letterSpacing = spacing.toSp(), fontFamily = if (mono) FontFamily.Monospace else FontFamily.SansSerif
            ),
            overflow = TextOverflow.Ellipsis, maxLines = lines, density = this, layoutDirection = layoutDirection,
            constraints = Constraints(maxWidth = width.roundToInt().coerceAtLeast(1))
        )

    /** Diminui a letra até o texto caber sem cortar palavra. Nome comprido não pode virar "Maria Edu…". */
    fun fit(value: String, from: Float, to: Float, weight: FontWeight, width: Float, lines: Int): TextLayoutResult {
        val longest = value.split(' ').maxByOrNull { it.length }.orEmpty()
        var px = from
        while (px > to) {
            val all = text(value, px, weight, width, lines)
            if (!all.hasVisualOverflow && !text(longest, px, weight, width).hasVisualOverflow) return all
            px *= 0.93f
        }
        return text(value, to, weight, width, lines)
    }

    drawText(text("CARTEIRINHA", 3.4f * small * u, FontWeight.Bold, 50 * u, spacing = 0.35f * u), topLeft = Offset(12 * u, 12 * u))
    // O número só aparece depois que o QR termina de se formar.
    val shown = ((progress - 0.88f) / 0.12f).coerceIn(0f, 1f)
    val hasNumber = info.code != info.name
    val number = text(if (hasNumber) info.code else "", 3.3f * small * u, FontWeight.SemiBold, 36 * u, mono = true)
    drawText(number, topLeft = Offset(88 * u - number.size.width, 12.1f * u), alpha = shown)
    if (hasNumber && shown < 1f) drawLine(TicketInk.copy(alpha = 0.45f * (1 - shown)), Offset(60 * u, 14.4f * u), Offset(88 * u, 14.4f * u), 0.4f * u)

    drawText(text("BIBLIOTECA ESCOLAR", 3.1f * small * u, FontWeight.SemiBold, 76 * u, spacing = 0.25f * u), topLeft = Offset(12 * u, format.orgY * u), alpha = 0.75f)
    val photo = info.photo
    val nameWidth = if (photo != null) 50 * u else 76 * u
    val name = fit(info.name, format.nameSize * u, 6f * u, FontWeight.Bold, nameWidth, 3)
    drawText(name, topLeft = Offset(12 * u, format.nameY * u))
    if (photo != null) {
        val side = minOf(photo.width, photo.height)
        val circle = Path().apply { addOval(Rect(Offset(77 * u, format.photoY * u), 11 * u)) }
        clipPath(circle) {
            drawImage(
                photo, IntOffset((photo.width - side) / 2, (photo.height - side) / 2), IntSize(side, side),
                IntOffset((66 * u).roundToInt(), ((format.photoY - 11) * u).roundToInt()), IntSize((22 * u).roundToInt(), (22 * u).roundToInt())
            )
        }
    }
    val column = 76 * u / info.fields.size.coerceAtLeast(1)
    info.fields.forEachIndexed { i, (label, value) ->
        val x = 12 * u + i * column
        drawText(text(label, 2.9f * small * u, FontWeight.SemiBold, column, spacing = 0.2f * u), topLeft = Offset(x, format.fieldsY * u), alpha = 0.75f)
        drawText(fit(value, 7f * u, 3.6f * u, FontWeight.Bold, column - 3 * u, 1), topLeft = Offset(x, (format.fieldsY + 4.5f) * u))
    }

    val top = (tear + 5) * u
    val side = format.qr * u
    drawDots(info, Offset((size.width - side) / 2, top + (size.height - 6.5f * u - top - side) / 2), side, progress)
}

/** A carteirinha para o papel: a cor vai até a linha de corte, para o canto não ficar branco quando a tesoura corta reto. */
fun DrawScope.drawPrintedTicket(info: TicketInfo, measurer: TextMeasurer, format: CardFormat) {
    if (format == CardFormat.BANK) drawRect(info.paper)
    drawTicket(info, measurer, format = format)
}

private fun DrawScope.drawDots(info: TicketInfo, origin: Offset, side: Float, progress: Float) {
    val m = info.matrix ?: return
    if (progress >= 1f) {
        drawModules(m, origin, side)
        return
    }
    val cell = side / m.width
    val appear = (progress / 0.12f).coerceIn(0f, 1f)
    val square = ((progress - 0.86f) / 0.14f).coerceIn(0f, 1f)
    info.dots.forEach { d ->
        val t = FastOutSlowInEasing.transform(((progress - 0.10f - d.delay * 0.52f) / 0.24f).coerceIn(0f, 1f))
        val cx = origin.x + ((d.startX * side) * (1 - t) + ((d.x + 0.5f) * cell) * t)
        val cy = origin.y + ((d.startY * side) * (1 - t) + ((d.y + 0.5f) * cell) * t)
        val s = cell * (0.34f + 0.52f * t + 0.14f * square)
        drawRoundRect(TicketInk.copy(alpha = appear * (0.6f + 0.4f * t)), Offset(cx - s / 2, cy - s / 2), Size(s, s), CornerRadius(s / 2 * (1 - square)))
    }
}

/** Módulos em pixels inteiros e sem frestas: barras de larguras desiguais atrapalham o leitor. */
internal fun DrawScope.drawModules(m: BitMatrix, origin: Offset, width: Float, height: Float = width) {
    val square = m.height > 1
    val cw = floor(width / m.width).takeIf { it >= 1f } ?: (width / m.width)
    val ch = if (square) cw else height
    val left = (origin.x + (width - cw * m.width) / 2).roundToInt().toFloat()
    val top = (origin.y + (height - ch * m.height) / 2).roundToInt().toFloat()
    for (y in 0 until m.height) {
        var x = 0
        while (x < m.width) {
            if (!m[x, y]) { x++; continue }
            var end = x
            while (end < m.width && m[end, y]) end++
            drawRect(TicketInk, Offset(left + x * cw, top + y * ch), Size((end - x) * cw, ch))
            x = end
        }
    }
}
