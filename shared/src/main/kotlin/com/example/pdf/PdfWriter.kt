package com.example.pdf

import java.io.ByteArrayOutputStream
import java.text.Normalizer
import java.util.Locale
import java.util.zip.Deflater

/**
 * Escritor de PDF mínimo, sem biblioteca: páginas com texto, linhas e retângulos. Usa as fontes padrão do PDF
 * (Helvetica e Helvetica-Bold, que todo leitor tem), então nada é embutido e o mesmo código roda no Android e
 * no computador. Coordenadas em pontos (1/72 pol.), com a origem no canto de cima, à esquerda.
 */
enum class PdfFont(internal val resource: String, internal val baseFont: String, internal val widths: IntArray) {
    REGULAR("F1", "Helvetica", HELVETICA_WIDTHS),
    BOLD("F2", "Helvetica-Bold", HELVETICA_BOLD_WIDTHS);

    /** Largura do texto em pontos. */
    fun width(text: String, size: Float): Float = PdfText.encode(text).sumOf { widths[(it.toInt() and 0xFF) - 32].toLong() } * size / 1000f
}

/** Cor em RGB, de 0 a 255. */
data class PdfColor(val r: Int, val g: Int, val b: Int) {
    internal fun op() = "${n(r / 255f)} ${n(g / 255f)} ${n(b / 255f)}"
}

/** A4 em pé, em pontos. */
const val A4_WIDTH = 595.28f
const val A4_HEIGHT = 841.89f

class PdfPage internal constructor(val width: Float, val height: Float) {
    internal val content = StringBuilder()

    /** [y] é a linha de base do texto, medida do alto da página. */
    fun text(x: Float, y: Float, text: String, font: PdfFont = PdfFont.REGULAR, size: Float = 10f, color: PdfColor = PdfColor(0, 0, 0)) {
        if (text.isEmpty()) return
        content.append("BT /${font.resource} ${n(size)} Tf ${color.op()} rg ${n(x)} ${n(height - y)} Td ")
            .append(PdfText.literal(text)).append(" Tj ET\n")
    }

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float = 0.5f, color: PdfColor = PdfColor(0, 0, 0)) {
        content.append("${n(width)} w ${color.op()} RG ${n(x1)} ${n(height - y1)} m ${n(x2)} ${n(height - y2)} l S\n")
    }

    fun fillRect(x: Float, y: Float, w: Float, h: Float, color: PdfColor) {
        content.append("${color.op()} rg ${n(x)} ${n(height - y - h)} ${n(w)} ${n(h)} re f\n")
    }
}

class PdfDocument(private val title: String, private val author: String = "EducLib") {
    private val pages = mutableListOf<PdfPage>()
    val pageList: List<PdfPage> get() = pages

    fun addPage(width: Float = A4_WIDTH, height: Float = A4_HEIGHT): PdfPage = PdfPage(width, height).also { pages += it }

    fun toByteArray(): ByteArray {
        if (pages.isEmpty()) addPage()
        val out = ByteArrayOutputStream()
        val offsets = mutableListOf<Int>()
        fun ascii(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))
        fun obj(body: () -> Unit) { offsets += out.size(); ascii("${offsets.size} 0 obj\n"); body(); ascii("\nendobj\n") }
        ascii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
        // 1 catálogo, 2 árvore de páginas, 3 e 4 fontes, 5 informações; depois, página e conteúdo de cada página.
        val first = 6
        obj { ascii("<< /Type /Catalog /Pages 2 0 R >>") }
        obj { ascii("<< /Type /Pages /Kids [" + pages.indices.joinToString(" ") { "${first + 2 * it} 0 R" } + "] /Count ${pages.size} >>") }
        PdfFont.entries.forEach { f -> obj { ascii("<< /Type /Font /Subtype /Type1 /BaseFont /${f.baseFont} /Encoding /WinAnsiEncoding >>") } }
        obj { ascii("<< /Title ${PdfText.textString(title)} /Author ${PdfText.textString(author)} /Producer (EducLib) >>") }
        pages.forEachIndexed { i, p ->
            obj {
                ascii("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${n(p.width)} ${n(p.height)}] ")
                ascii("/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents ${first + 2 * i + 1} 0 R >>")
            }
            val data = deflate(p.content.toString().toByteArray(Charsets.ISO_8859_1))
            obj { ascii("<< /Length ${data.size} /Filter /FlateDecode >>\nstream\n"); out.write(data); ascii("\nendstream") }
        }
        val xref = out.size()
        ascii("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { ascii(String.format(Locale.ROOT, "%010d 00000 n \n", it)) }
        ascii("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R /Info 5 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return out.toByteArray()
    }

    private fun deflate(bytes: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        return try {
            deflater.setInput(bytes)
            deflater.finish()
            val out = ByteArrayOutputStream(bytes.size / 2 + 64)
            val buffer = ByteArray(8192)
            while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
            out.toByteArray()
        } finally { deflater.end() }
    }
}

/** Conversão de texto para a codificação WinAnsi das fontes padrão, medida e quebra de linhas. */
object PdfText {
    // 0x80 a 0x9F do Windows-1252; o resto de 0xA0 a 0xFF é igual ao Latin-1.
    private val cp1252 = mapOf(
        '€' to 0x80, '‚' to 0x82, 'ƒ' to 0x83, '„' to 0x84, '…' to 0x85, '†' to 0x86, '‡' to 0x87, 'ˆ' to 0x88, '‰' to 0x89,
        'Š' to 0x8A, '‹' to 0x8B, 'Œ' to 0x8C, 'Ž' to 0x8E, '‘' to 0x91, '’' to 0x92, '“' to 0x93, '”' to 0x94, '•' to 0x95,
        '–' to 0x96, '—' to 0x97, '˜' to 0x98, '™' to 0x99, 'š' to 0x9A, '›' to 0x9B, 'œ' to 0x9C, 'ž' to 0x9E, 'Ÿ' to 0x9F
    )

    /** Bytes na codificação da fonte. O que ela não tem vira "?"; quebras de linha e tabulações viram espaço. */
    fun encode(text: String): ByteArray {
        val normal = Normalizer.normalize(text, Normalizer.Form.NFC)
        val out = ByteArrayOutputStream(normal.length)
        var i = 0
        while (i < normal.length) {
            val cp = normal.codePointAt(i)
            i += Character.charCount(cp)
            out.write(
                when {
                    cp == '\t'.code || cp == '\n'.code || cp == '\r'.code || cp == 0xA0 -> 0x20
                    cp in 0x20..0x7E || cp in 0xA1..0xFF -> cp
                    cp < 0x20 || cp == 0x7F -> continue
                    cp <= 0xFFFF && cp.toChar() in cp1252 -> cp1252.getValue(cp.toChar())
                    else -> '?'.code
                }
            )
        }
        return out.toByteArray()
    }

    /** String literal do PDF, só com ASCII: o resto vai em octal. */
    internal fun literal(text: String): String = buildString {
        append('(')
        for (b in encode(text)) {
            val c = b.toInt() and 0xFF
            when {
                c == '('.code || c == ')'.code || c == '\\'.code -> append('\\').append(c.toChar())
                c in 0x20..0x7E -> append(c.toChar())
                else -> append('\\').append(Integer.toOctalString(c).padStart(3, '0'))
            }
        }
        append(')')
    }

    /** Texto de metadados (título do documento): UTF-16 com marca de ordem, em hexadecimal. */
    internal fun textString(text: String): String =
        "<FEFF" + text.filter { it >= ' ' }.toCharArray().joinToString("") { String.format(Locale.ROOT, "%04X", it.code) } + ">"

    /** Corta o texto com reticências para caber em [maxWidth]. */
    fun fit(text: String, font: PdfFont, size: Float, maxWidth: Float): String {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (font.width(clean, size) <= maxWidth) return clean
        var end = clean.length
        while (end > 0 && font.width(clean.substring(0, end).trimEnd() + "…", size) > maxWidth) end--
        return if (end == 0) "" else clean.substring(0, end).trimEnd() + "…"
    }

    /** Quebra em linhas de até [maxWidth]; com [maxLines], a última leva reticências se faltar espaço. */
    fun wrap(text: String, font: PdfFont, size: Float, maxWidth: Float, maxLines: Int = Int.MAX_VALUE): List<String> {
        val words = text.replace(Regex("\\s+"), " ").trim().split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        var current = ""
        var index = 0
        while (index < words.size) {
            val word = words[index]
            val candidate = if (current.isEmpty()) word else "$current $word"
            when {
                font.width(candidate, size) <= maxWidth -> { current = candidate; index++ }
                current.isEmpty() -> { lines += fit(word, font, size, maxWidth); index++ }
                else -> { lines += current; current = "" }
            }
            if (lines.size == maxLines) {
                val rest = (listOf(lines.removeAt(lines.size - 1)) + words.drop(index)).joinToString(" ")
                lines += fit(rest, font, size, maxWidth)
                return lines
            }
        }
        if (current.isNotEmpty()) lines += current
        return lines
    }
}

private fun n(value: Float): String {
    val r = Math.round(value * 100) / 100.0
    return if (r == Math.floor(r)) r.toLong().toString() else String.format(Locale.ROOT, "%.2f", r).trimEnd('0')
}

// Larguras das fontes padrão (métricas AFM da Adobe), de 32 a 255 na codificação WinAnsi.
private val HELVETICA_WIDTHS = intArrayOf(
    278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278, 556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556,
    1015, 667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778, 667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556,
    333, 556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556, 556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584, 350,
    556, 350, 222, 556, 333, 1000, 556, 556, 333, 1000, 667, 333, 1000, 350, 611, 350, 350, 222, 222, 333, 333, 350, 556, 1000, 333, 1000, 500, 333, 944, 350, 500, 667,
    278, 333, 556, 556, 556, 556, 260, 556, 333, 737, 370, 556, 584, 333, 737, 333, 400, 584, 333, 333, 333, 556, 537, 278, 333, 333, 365, 556, 834, 834, 834, 611,
    667, 667, 667, 667, 667, 667, 1000, 722, 667, 667, 667, 667, 278, 278, 278, 278, 722, 722, 778, 778, 778, 778, 778, 584, 778, 722, 722, 722, 722, 667, 667, 611,
    556, 556, 556, 556, 556, 556, 889, 500, 556, 556, 556, 556, 278, 278, 278, 278, 556, 556, 556, 556, 556, 556, 556, 584, 611, 556, 556, 556, 556, 500, 556, 500
)

private val HELVETICA_BOLD_WIDTHS = intArrayOf(
    278, 333, 474, 556, 556, 889, 722, 238, 333, 333, 389, 584, 278, 333, 278, 278, 556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 333, 333, 584, 584, 584, 611,
    975, 722, 722, 722, 722, 667, 611, 778, 722, 278, 556, 722, 611, 833, 722, 778, 667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 333, 278, 333, 584, 556,
    333, 556, 611, 556, 611, 556, 333, 611, 611, 278, 278, 556, 278, 889, 611, 611, 611, 611, 389, 556, 333, 611, 556, 778, 556, 556, 500, 389, 280, 389, 584, 350,
    556, 350, 278, 556, 500, 1000, 556, 556, 333, 1000, 667, 333, 1000, 350, 611, 350, 350, 278, 278, 500, 500, 350, 556, 1000, 333, 1000, 556, 333, 944, 350, 500, 667,
    278, 333, 556, 556, 556, 556, 280, 556, 333, 737, 370, 556, 584, 333, 737, 333, 400, 584, 333, 333, 333, 611, 556, 278, 333, 333, 365, 556, 834, 834, 834, 611,
    722, 722, 722, 722, 722, 722, 1000, 722, 667, 667, 667, 667, 278, 278, 278, 278, 722, 722, 778, 778, 778, 778, 778, 584, 778, 722, 722, 722, 722, 667, 667, 611,
    556, 556, 556, 556, 556, 556, 889, 556, 556, 556, 556, 556, 278, 278, 278, 278, 611, 611, 611, 611, 611, 611, 611, 584, 611, 611, 611, 611, 611, 556, 611, 556
)
