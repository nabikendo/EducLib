package com.example.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

/** Uma linha da planilha. [number] é o número que o Excel mostra (1 é a primeira). */
data class SheetRow(val number: Int, val cells: List<String>) {
    fun cell(index: Int?): String = if (index == null) "" else cells.getOrNull(index).orEmpty()
    val isBlank: Boolean get() = cells.all { it.isBlank() }
}

data class SheetData(val name: String, val rows: List<SheetRow>) {
    val columnCount: Int get() = rows.maxOfOrNull { it.cells.size } ?: 0
}

class SpreadsheetException(message: String) : Exception(message)

/**
 * Lê planilhas CSV e XLSX sem bibliotecas extras: o XLSX é um zip de XML, aberto com o que o Java e
 * o Android já trazem. Só os valores das células interessam; fórmulas valem pelo último resultado salvo.
 */
object SpreadsheetReader {
    const val MAX_FILE_BYTES = 20 * 1024 * 1024
    const val MAX_ROWS = 20_000
    const val MAX_COLUMNS = 200
    private const val MAX_XML_BYTES = 40 * 1024 * 1024
    private const val MAX_TOTAL_XML_BYTES = 80L * 1024 * 1024

    /** Detecta o formato pelo conteúdo; [fileName] só ajuda a explicar um formato não aceito. */
    fun read(fileName: String, bytes: ByteArray): List<SheetData> {
        if (bytes.size > MAX_FILE_BYTES) throw SpreadsheetException("O arquivo passa de 20 MB. Divida a planilha por turma e importe uma de cada vez.")
        val lower = fileName.lowercase()
        return when {
            bytes.startsWith(0x50, 0x4B, 0x03, 0x04) -> readXlsx(bytes)
            bytes.startsWith(0xD0, 0xCF, 0x11, 0xE0) ->
                throw SpreadsheetException("Este é o formato antigo do Excel (.xls). Abra no Excel ou no Planilhas e salve como .xlsx ou .csv.")
            lower.endsWith(".ods") || lower.endsWith(".numbers") || lower.endsWith(".pdf") ->
                throw SpreadsheetException("Esse formato não é aceito. Salve a planilha como .xlsx ou .csv.")
            else -> listOf(SheetData(fileName.substringBeforeLast('.').ifBlank { "Planilha" }, readCsv(bytes)))
        }
    }

    // ------------------------------------------------------------------ CSV

    fun readCsv(bytes: ByteArray): List<SheetRow> = parseCsv(decodeText(bytes))

    /** UTF-8 quando o arquivo é UTF-8 válido; senão o padrão do Excel no Brasil (Windows-1252). */
    fun decodeText(bytes: ByteArray): String {
        if (bytes.startsWith(0xEF, 0xBB, 0xBF)) return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        if (bytes.startsWith(0xFF, 0xFE)) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        if (bytes.startsWith(0xFE, 0xFF)) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            String(bytes, runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1))
        }
    }

    /** Aspas, quebras de linha dentro de aspas e separador ; , tab ou | (o que mais aparece na primeira linha). */
    fun parseCsv(text: String): List<SheetRow> {
        val separator = guessSeparator(text)
        val rows = ArrayList<SheetRow>()
        var cells = ArrayList<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var line = 1
        var rowStart = 1
        var i = 0
        fun endRow() {
            cells.add(cell.toString()); cell.setLength(0)
            if (cells.size > MAX_COLUMNS) cells = ArrayList(cells.subList(0, MAX_COLUMNS))
            rows.add(SheetRow(rowStart, cells.map { it.trim() }))
            if (rows.size > MAX_ROWS) throw SpreadsheetException(tooManyRows())
            cells = ArrayList()
        }
        while (i < text.length) {
            val c = text[i]
            when {
                inQuotes && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { cell.append('"'); i++ }
                c == '"' && (inQuotes || cell.isBlank()) -> { if (!inQuotes) cell.setLength(0); inQuotes = !inQuotes }
                inQuotes -> { if (c == '\n') line++; cell.append(c) }
                c == separator -> { cells.add(cell.toString()); cell.setLength(0) }
                c == '\r' -> Unit
                c == '\n' -> { endRow(); line++; rowStart = line }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || cells.isNotEmpty()) endRow()
        return rows
    }

    private fun guessSeparator(text: String): Char {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return ';'
        var inQuotes = false
        val counts = mutableMapOf(';' to 0, ',' to 0, '\t' to 0, '|' to 0)
        for (c in firstLine) {
            if (c == '"') inQuotes = !inQuotes
            else if (!inQuotes && c in counts) counts[c] = counts.getValue(c) + 1
        }
        val best = counts.maxByOrNull { it.value }!!
        return if (best.value == 0) ';' else best.key
    }

    // ------------------------------------------------------------------ XLSX

    fun readXlsx(bytes: ByteArray): List<SheetData> {
        val parts = unzip(bytes)
        if (parts.keys.none { it.startsWith("xl/worksheets/") }) {
            throw SpreadsheetException("Não encontrei planilhas dentro deste arquivo. Salve como .xlsx ou .csv e tente de novo.")
        }
        val shared = parts["xl/sharedStrings.xml"]?.let { readSharedStrings(parse(it)) } ?: emptyList()
        val sheets = sheetList(parts)
        return sheets.mapNotNull { (name, path) -> parts[path]?.let { SheetData(name, readSheet(parse(it), shared)) } }
            .ifEmpty { throw SpreadsheetException("A planilha está vazia.") }
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val out = HashMap<String, ByteArray>()
        var total = 0L
        var entries = 0
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (++entries > 5_000) throw SpreadsheetException("Este arquivo não parece uma planilha do Excel.")
                    val name = entry.name.trimStart('/')
                    val wanted = !entry.isDirectory && (name.endsWith(".xml") || name.endsWith(".rels")) &&
                        (name.startsWith("xl/") || name == "[Content_Types].xml") && !name.contains("..")
                    if (!wanted) continue
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(16 * 1024)
                    var size = 0
                    while (true) {
                        val n = zip.read(chunk)
                        if (n < 0) break
                        size += n; total += n
                        if (size > MAX_XML_BYTES || total > MAX_TOTAL_XML_BYTES) throw SpreadsheetException("A planilha é grande demais. Divida por turma e importe uma de cada vez.")
                        buffer.write(chunk, 0, n)
                    }
                    out[name] = buffer.toByteArray()
                }
            }
        } catch (e: SpreadsheetException) {
            throw e
        } catch (_: Exception) {
            throw SpreadsheetException("Não consegui abrir este arquivo. Ele pode estar corrompido; salve de novo como .xlsx ou .csv.")
        }
        return out
    }

    /** Abas na ordem do arquivo, com o caminho de cada uma. */
    private fun sheetList(parts: Map<String, ByteArray>): List<Pair<String, String>> {
        val fallback = parts.keys.filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") && !it.contains("/_rels/") }
            .sortedWith(compareBy({ it.length }, { it }))
            .mapIndexed { i, path -> "Aba ${i + 1}" to path }
        val workbook = parts["xl/workbook.xml"]?.let { runCatching { parse(it) }.getOrNull() } ?: return fallback
        val rels = parts["xl/_rels/workbook.xml.rels"]?.let { runCatching { parse(it) }.getOrNull() } ?: return fallback
        val targets = rels.documentElement.descendants("Relationship").associate { it.getAttribute("Id") to it.getAttribute("Target") }
        val listed = workbook.documentElement.descendants("sheet").mapNotNull { sheet ->
            val relId = sheet.attributeByLocalName("id") ?: return@mapNotNull null
            val target = targets[relId] ?: return@mapNotNull null
            val path = if (target.startsWith("/")) target.trimStart('/') else "xl/" + target.removePrefix("./")
            sheet.getAttribute("name").ifBlank { "Aba" } to path
        }.filter { it.second in parts }
        return listed.ifEmpty { fallback }
    }

    private fun readSharedStrings(doc: org.w3c.dom.Document): List<String> =
        doc.documentElement.children("si").map { textOf(it) }

    private fun readSheet(doc: org.w3c.dom.Document, shared: List<String>): List<SheetRow> {
        val data = doc.documentElement.children("sheetData").firstOrNull() ?: return emptyList()
        val rows = ArrayList<SheetRow>()
        var nextNumber = 1
        for (row in data.children("row")) {
            val number = row.getAttribute("r").toIntOrNull() ?: nextNumber
            nextNumber = number + 1
            val cells = ArrayList<String>()
            var nextColumn = 0
            for (c in row.children("c")) {
                val column = columnIndex(c.getAttribute("r")) ?: nextColumn
                nextColumn = column + 1
                if (column >= MAX_COLUMNS) continue
                while (cells.size < column) cells.add("")
                cells.add(cellValue(c, shared).trim())
            }
            rows.add(SheetRow(number, cells))
            if (rows.size > MAX_ROWS) throw SpreadsheetException(tooManyRows())
        }
        return rows
    }

    private fun cellValue(c: Element, shared: List<String>): String {
        val v = c.children("v").firstOrNull()?.textContent.orEmpty()
        return when (c.getAttribute("t")) {
            "s" -> v.trim().toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
            "inlineStr" -> c.children("is").firstOrNull()?.let { textOf(it) }.orEmpty()
            "str", "e" -> v
            "b" -> if (v == "1") "VERDADEIRO" else "FALSO"
            else -> plainNumber(v)
        }
    }

    /** Matrícula e telefone salvos como número: 85998765432, nunca 8.5998765432E10. */
    fun plainNumber(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return t
        return runCatching { BigDecimal(t).stripTrailingZeros().toPlainString() }.getOrDefault(t)
    }

    /** "BC12" → 54 (A é 0). */
    fun columnIndex(ref: String): Int? {
        val letters = ref.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty() || letters.length > 3) return null
        return letters.fold(0) { acc, ch -> acc * 26 + (ch - 'A' + 1) } - 1
    }

    /** Texto de um item, juntando os trechos formatados e ignorando a guia fonética (rPh). */
    private fun textOf(e: Element): String {
        val sb = StringBuilder()
        fun walk(n: Node) {
            if (n is Element) {
                when (n.localNameOrTag()) {
                    "rPh", "phoneticPr" -> return
                    "t" -> { sb.append(n.textContent); return }
                }
            }
            var child = n.firstChild
            while (child != null) { walk(child); child = child.nextSibling }
        }
        walk(e)
        return sb.toString()
    }

    /** XML sem DOCTYPE: nada de entidades externas, nem expansão de entidades. */
    private fun parse(bytes: ByteArray): org.w3c.dom.Document {
        val head = String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1)
        if (head.contains("<!DOCTYPE", ignoreCase = true) || head.contains("<!ENTITY", ignoreCase = true)) {
            throw SpreadsheetException("Este arquivo tem um conteúdo que o EducLib não abre por segurança. Salve de novo como .xlsx ou .csv.")
        }
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        runCatching { factory.isExpandEntityReferences = false }
        runCatching { factory.isXIncludeAware = false }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        return try {
            factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        } catch (_: Exception) {
            throw SpreadsheetException("Não consegui ler esta planilha. Salve de novo como .xlsx ou .csv e tente outra vez.")
        }
    }

    private fun Node.localNameOrTag(): String = (localName ?: nodeName).substringAfterLast(':')

    private fun Element.children(name: String): List<Element> {
        val out = ArrayList<Element>()
        var child = firstChild
        while (child != null) {
            if (child is Element && child.localNameOrTag() == name) out.add(child)
            child = child.nextSibling
        }
        return out
    }

    private fun Element.descendants(name: String): List<Element> {
        val out = ArrayList<Element>()
        fun walk(n: Node) {
            var child = n.firstChild
            while (child != null) {
                if (child is Element) { if (child.localNameOrTag() == name) out.add(child); walk(child) }
                child = child.nextSibling
            }
        }
        walk(this)
        return out
    }

    /** O atributo r:id do Excel, qualquer que seja o prefixo usado no arquivo. */
    private fun Element.attributeByLocalName(local: String): String? {
        val attrs = attributes
        for (i in 0 until attrs.length) {
            val a = attrs.item(i)
            if (a.nodeName.contains(':') && a.nodeName.substringAfterLast(':') == local) return a.nodeValue
        }
        return null
    }

    private fun tooManyRows() = "A planilha passa de ${MAX_ROWS} linhas. Divida por turma e importe uma de cada vez."

    private fun ByteArray.startsWith(vararg b: Int): Boolean = size >= b.size && b.indices.all { this[it] == b[it].toByte() }
}
