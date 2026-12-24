package com.example.pdf

import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import org.junit.Assert.*
import org.junit.Test

class PdfWriterTest {
    private fun latin(bytes: ByteArray) = String(bytes, Charsets.ISO_8859_1)

    /** O texto de cada página, já descomprimido. */
    private fun streams(pdf: ByteArray): List<String> {
        val text = latin(pdf)
        return Regex("(?<!end)stream\n").findAll(text).map { m ->
            val start = m.range.last + 1
            val length = Regex("/Length (\\d+)").findAll(text.substring(0, m.range.first)).last().groupValues[1].toInt()
            val inflater = Inflater()
            inflater.setInput(pdf, start, length)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inflater.finished()) { val n = inflater.inflate(buf); if (n == 0 && inflater.needsInput()) break; out.write(buf, 0, n) }
            inflater.end()
            latin(out.toByteArray())
        }.toList()
    }

    @Test fun document_hasValidStructure_andXrefPointsAtObjects() {
        val doc = PdfDocument("Relatório")
        doc.addPage().text(40f, 60f, "Olá (mundo) \\ teste")
        doc.addPage().line(0f, 0f, 100f, 100f)
        val pdf = doc.toByteArray()
        val text = latin(pdf)
        assertTrue(text.startsWith("%PDF-1.4"))
        assertTrue(text.trimEnd().endsWith("%%EOF"))
        assertTrue(text.contains("/Count 2"))
        val xref = Regex("startxref\n(\\d+)").find(text)!!.groupValues[1].toInt()
        assertTrue(text.startsWith("xref", xref))
        val entries = Regex("(\\d{10}) 00000 n ").findAll(text.substring(xref)).map { it.groupValues[1].toInt() }.toList()
        entries.forEachIndexed { i, offset -> assertTrue("objeto ${i + 1}", text.startsWith("${i + 1} 0 obj", offset)) }
        // Parênteses e barra invertida escapados; acento em octal (á = 0xE1 = 341).
        assertTrue(streams(pdf)[0].contains("(Ol\\341 \\(mundo\\) \\\\ teste) Tj"))
    }

    @Test fun encode_keepsPortuguese_andReplacesWhatTheFontLacks() {
        assertArrayEquals(byteArrayOf(0x61, 0xE7.toByte(), 0xE3.toByte(), 0x6F), PdfText.encode("ação"))
        // Acento separado da letra (NFD) vira a letra acentuada.
        assertArrayEquals(PdfText.encode("é"), PdfText.encode("e\u0301"))
        assertEquals("?", latin(PdfText.encode("→")))
        assertEquals(0x85, PdfText.encode("…")[0].toInt() and 0xFF)
        assertEquals("a b", latin(PdfText.encode("a\nb")))
        assertEquals("", latin(PdfText.encode("\u0007")))
    }

    @Test fun measure_fit_and_wrap() {
        assertEquals(5.56f, PdfFont.REGULAR.width("a", 10f), 0.001f)
        assertEquals(6.11f, PdfFont.BOLD.width("b", 10f), 0.001f)
        val long = "Memórias Póstumas de Brás Cubas"
        val fitted = PdfText.fit(long, PdfFont.REGULAR, 10f, 60f)
        assertTrue(fitted.endsWith("…"))
        assertTrue(PdfFont.REGULAR.width(fitted, 10f) <= 60f)
        val lines = PdfText.wrap("um dois três quatro cinco seis sete oito nove dez", PdfFont.REGULAR, 10f, 60f)
        assertTrue(lines.size > 1)
        lines.forEach { assertTrue(PdfFont.REGULAR.width(it, 10f) <= 60f) }
        assertEquals("um dois três quatro cinco seis sete oito nove dez", lines.joinToString(" "))
        val two = PdfText.wrap("um dois três quatro cinco seis sete oito nove dez", PdfFont.REGULAR, 10f, 60f, maxLines = 2)
        assertEquals(2, two.size)
        assertTrue(two[1].endsWith("…"))
        assertEquals(listOf(""), PdfText.wrap("   ", PdfFont.REGULAR, 10f, 60f))
    }

    @Test fun reportDocument_breaksPages_repeatsHeader_andNumbersPages() {
        val doc = ReportDocument("Relatório de teste", "Subtítulo", "Rodapé")
        doc.figures(listOf("12" to "livros", "3" to "leitores"))
        doc.heading("Tabela")
        doc.table(listOf(ReportDocument.Column("Nome", 3f), ReportDocument.Column("Qtd", 1f, true)), (1..120).map { listOf("Leitor $it", "$it") })
        val pdf = doc.build()
        val pages = streams(pdf)
        assertTrue(pages.size >= 3)
        pages.forEachIndexed { i, p -> assertTrue(p.contains("(P\\341gina ${i + 1} de ${pages.size}) Tj")) }
        // O cabeçalho da tabela aparece em todas as páginas por onde ela passa.
        assertTrue(pages.all { it.contains("(Nome) Tj") })
        assertTrue(pages.last().contains("(Leitor 120) Tj"))
    }
}
