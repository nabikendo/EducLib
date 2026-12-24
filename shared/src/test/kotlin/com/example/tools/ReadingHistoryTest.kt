package com.example.tools

import com.example.data.*
import java.io.ByteArrayInputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.InflaterInputStream
import org.junit.Assert.*
import org.junit.Test

class ReadingHistoryTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private fun at(y: Int, m: Int, d: Int) = Calendar.getInstance(utc).apply { clear(); set(y, m - 1, d, 10, 0) }.timeInMillis
    private fun book(id: Int, title: String, author: String, pages: Int?) =
        BookEntity(id = id, title = title, author = author, genre = "", year = 1900, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 3, pageCount = pages)
    private val dom = book(1, "Dom Casmurro", "Machado de Assis", 256)
    private val bras = book(2, "Brás Cubas", "machado de assis ", 200)
    private val iracema = book(3, "Iracema", "José de Alencar", null)
    private val books = listOf(dom, bras, iracema)
    private fun student(id: Int, name: String, room: String) = BorrowerEntity(id, name, "Aluno", "$id", classRoom = room)
    private fun loan(id: Int, b: BookEntity, who: BorrowerEntity, taken: Long, back: Long?, quantity: Int = 1) =
        LoanEntity(id, b.id, b.title, b.author, who.name, who.loanClassLabel(), taken, taken + 7 * DAY_MS, back, quantity, who.id)

    private val ana = student(1, "Ana Souza", "8º A")
    private val otherAna = student(2, "Ana Souza", "9º B")
    private val all = listOf(ana, otherAna)
    private val loans = listOf(
        loan(1, dom, ana, at(2025, 3, 1), at(2025, 3, 9)),
        loan(2, bras, ana, at(2026, 4, 1), at(2026, 6, 1)), // devolvido com atraso
        loan(3, dom, ana, at(2026, 8, 1), at(2026, 8, 5)), // releitura
        loan(4, iracema, ana, at(2026, 12, 10), null),
        loan(5, iracema, otherAna, at(2026, 5, 1), at(2026, 5, 3))
    )

    /** O que está escrito nas páginas, que o PDF guarda comprimido. */
    private fun pageText(pdf: ByteArray): String = Regex("/FlateDecode >>\nstream\n").findAll(String(pdf, Charsets.ISO_8859_1)).joinToString("") { m ->
        val from = m.range.last + 1
        String(InflaterInputStream(ByteArrayInputStream(pdf, from, pdf.size - from)).readBytes(), Charsets.ISO_8859_1)
    }

    @Test fun history_isOnlyThisReader_newestFirst_andCountsEachBookOnce() {
        val h = buildReadingHistory(ana, loans, all, books, utc)
        assertEquals(listOf("Iracema", "Dom Casmurro", "Brás Cubas", "Dom Casmurro"), h.entries.map { it.title })
        assertEquals(listOf(2026, 2025), h.years)
        assertEquals(2, h.booksRead)
        assertEquals(1, h.authors) // o mesmo autor escrito com outra caixa
        assertEquals(456, h.pages)
        assertEquals(1, h.reading)
        assertEquals("2 livros lidos · 1 autor · 456 páginas · 1 em leitura", h.summary())
        assertEquals("1 livro lido · 1 autor · 256 páginas", h.of(2025).summary())
        assertEquals(listOf("Iracema"), buildReadingHistory(otherAna, loans, all, books, utc).entries.map { it.title })
    }

    @Test fun oldLoansWithoutId_followTheReader_onlyWhenThereIsNoDoubt() {
        val old = loans[0].copy(borrowerId = null, borrowerClass = "Aluno - 7º A")
        // Só há uma Ana: o empréstimo antigo é dela, mesmo depois de mudar de turma.
        assertEquals(1, buildReadingHistory(ana, listOf(old), listOf(ana), books, utc).entries.size)
        // Com duas, não dá para saber de quem é.
        assertTrue(buildReadingHistory(ana, listOf(old), all, books, utc).entries.isEmpty())
    }

    @Test fun partialReturn_isOneReading() {
        val taken = at(2026, 5, 1)
        val open = loan(1, dom, ana, taken, null)
        val back = loan(2, dom, ana, taken, at(2026, 5, 4), quantity = 2)
        val h = buildReadingHistory(ana, listOf(open, back), all, books, utc)
        assertNull(h.entries.single().returned)
        val done = buildReadingHistory(ana, listOf(open.copy(returnDate = at(2026, 5, 9)), back), all, books, utc)
        assertEquals(at(2026, 5, 9), done.entries.single().returned)
    }

    @Test fun yearFollowsTheTimeZone() {
        val newYear = Calendar.getInstance(utc).apply { clear(); set(2026, 0, 1, 1, 0) }.timeInMillis
        val h = buildReadingHistory(ana, listOf(loan(1, dom, ana, newYear, null)), all, books, TimeZone.getTimeZone("America/Araguaina"))
        assertEquals(listOf(2025), h.years)
    }

    @Test fun pdf_hasTheReader_breaksPages_andLeavesLatenessOut() {
        val now = at(2026, 12, 24)
        val many = (1..80).map { loan(it, book(it, "Livro $it", "Autor $it", 100), ana, at(2020 + it % 6, 1 + it % 12, 1 + it % 28), at(2026, 12, 1)) }
        val history = buildReadingHistory(ana, many, all, emptyList(), utc)
        val bytes = readingHistoryPdf(ana, history, null, now, utc)
        val pdf = String(bytes, Charsets.ISO_8859_1)
        assertTrue(pdf.startsWith("%PDF-1.4"))
        assertTrue(Regex("/Count (\\d+)").find(pdf)!!.groupValues[1].toInt() >= 3)
        val text = pageText(bytes)
        assertTrue(text.contains("Ana Souza"))
        assertTrue(text.contains("Livro 80"))
        assertFalse(text.contains("atras", ignoreCase = true))
        // Sem empréstimo no ano, o PDF ainda abre.
        assertTrue(readingHistoryPdf(ana, history, 1999, now, utc).isNotEmpty())
        assertEquals("educlib-historico-ana-souza.pdf", readingHistoryFileName(ana, null))
        assertEquals("educlib-historico-joao-d-avila-2026.pdf", readingHistoryFileName(student(3, "João d'Ávila", ""), 2026))
        assertEquals("educlib-historico-leitor.pdf", readingHistoryFileName(student(3, "李", ""), null))
    }

    @Test fun pdfOfManyReaders_startsEachOnANewSheet_withItsOwnNumbers() {
        val now = at(2026, 12, 24)
        val alvaro = student(3, "Álvaro", "9º A"); val bia = student(4, "Bia", "9º A"); val ze = student(5, "Zé", "8º A")
        val many = (1..80).map { loan(it, book(it, "Livro $it", "Autor $it", 100), bia, at(2026, 1 + it % 12, 1 + it % 28), at(2026, 12, 1)) }
        val more = listOf(loan(90, dom, alvaro, at(2025, 3, 1), at(2025, 3, 9)), loan(91, iracema, ze, at(2026, 3, 1), at(2026, 3, 9)))
        val people = listOf(bia, alvaro, ze)
        val bytes = readingHistoriesPdf(buildReadingHistories(people, many + more, people, books, utc), now, utc)
        val pages = Regex("/Count (\\d+)").find(String(bytes, Charsets.ISO_8859_1))!!.groupValues[1].toInt()
        // Fora do ASCII, o texto do PDF vai em octal.
        val text = pageText(bytes).replace(Regex("\\\\([0-7]{3})")) { it.groupValues[1].toInt(8).toChar().toString() }
        // Zé, Álvaro e Bia: por turma e depois pelo nome, com o acento na ordem do português.
        val order = listOf("Zé · Turma 8º A", "Álvaro · Turma 9º A", "Bia · Turma 9º A").map { text.indexOf(it) }
        assertTrue(order.toString(), order.all { it >= 0 } && order == order.sorted())
        assertEquals(2, Regex("Página 1 de 1\\b").findAll(text).count())
        assertTrue(text.contains("Página 1 de ${pages - 2}") && text.contains("Página ${pages - 2} de ${pages - 2}"))
        assertTrue(text.contains("Dom Casmurro") && text.contains("Iracema") && text.contains("Livro 80"))
    }
}
