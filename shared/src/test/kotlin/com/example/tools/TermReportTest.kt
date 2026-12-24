package com.example.tools

import com.example.data.*
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Test

class TermReportTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private fun at(y: Int, m: Int, d: Int) = Calendar.getInstance(utc).apply { clear(); set(y, m - 1, d, 10, 0) }.timeInMillis
    private val book1 = BookEntity(id = 1, title = "Dom Casmurro", author = "Machado de Assis", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 3)
    private val book2 = BookEntity(id = 2, title = "Iracema", author = "José de Alencar", genre = "", year = 1865, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 3)
    private fun student(id: Int, name: String, room: String) = BorrowerEntity(id, name, "Aluno", "$id", classRoom = room)
    private fun loan(id: Int, b: BookEntity, who: BorrowerEntity, taken: Long, days: Int = 7, back: Long? = null) =
        LoanEntity(id, b.id, b.title, b.author, who.name, who.loanClassLabel(), taken, taken + days * DAY_MS, back, 1, who.id)

    private val ana = student(1, "Ana", "8º A")
    private val bia = student(2, "Bia", "8º A")
    private val caio = student(3, "Caio", "9º B")

    @Test fun terms_parse_validate_encode_andFallBack() {
        assertEquals(MonthDay(2, 1), Terms.parseDay("1/2"))
        assertEquals(MonthDay(2, 29), Terms.parseDay("29/02"))
        assertNull(Terms.parseDay("31/04"))
        assertNull(Terms.parseDay("abc"))
        assertEquals(Terms.DEFAULT, Terms.decode(Terms.encode(Terms.DEFAULT)))
        assertEquals(Terms.DEFAULT, Terms.decode(null))
        assertEquals(Terms.DEFAULT, Terms.decode("lixo"))
        val swapped = Terms.DEFAULT.toMutableList().also { it[1] = Term(2, MonthDay(4, 10), MonthDay(7, 31)) }
        assertNotNull(Terms.problem(swapped))
        assertEquals(Terms.DEFAULT, Terms.decode(Terms.encode(swapped)))
        val custom = Terms.DEFAULT.toMutableList().also { it[3] = Term(4, MonthDay(10, 5), MonthDay(12, 15)) }
        assertEquals(custom, Terms.decode(Terms.encode(custom)))
    }

    @Test fun term_range_includesLastDay_andCurrentHandlesHolidays() {
        val (start, end) = Terms.DEFAULT[3].range(2026, utc)
        assertEquals(Calendar.getInstance(utc).apply { clear(); set(2026, 9, 1) }.timeInMillis, start)
        assertTrue(at(2026, 12, 20) in start until end)
        assertFalse(at(2026, 12, 21) in start until end)
        assertEquals(2026 to Terms.DEFAULT[3], Terms.current(Terms.DEFAULT, at(2026, 12, 24), utc))
        assertEquals(2026 to Terms.DEFAULT[1], Terms.current(Terms.DEFAULT, at(2026, 6, 1), utc))
        assertEquals(2025 to Terms.DEFAULT[3], Terms.current(Terms.DEFAULT, at(2026, 1, 15), utc))
    }

    @Test fun term_range_leapDay_staysInsideFebruary_whenTheYearHasNone() {
        fun day(y: Int, m: Int, d: Int) = Calendar.getInstance(utc).apply { clear(); set(y, m - 1, d) }.timeInMillis
        val first = Term(1, MonthDay(2, 1), MonthDay(2, 29))
        assertEquals(day(2026, 2, 1) to day(2026, 3, 1), first.range(2026, utc)) // termina em 28/02
        assertEquals(day(2028, 2, 1) to day(2028, 3, 1), first.range(2028, utc)) // bissexto: 29/02 entra
        val second = Term(2, MonthDay(2, 29), MonthDay(4, 30))
        assertEquals(day(2026, 3, 1), second.range(2026, utc).first)
        assertEquals(day(2028, 2, 29), second.range(2028, utc).first)
        // Bimestres vizinhos não dividem nem perdem dia.
        val before = Term(1, MonthDay(2, 1), MonthDay(2, 28))
        assertEquals(before.range(2026, utc).second, second.range(2026, utc).first)
        assertEquals(before.range(2028, utc).second, second.range(2028, utc).first)
    }

    @Test fun report_countsOnlyTheTerm_participation_andLate() {
        val now = at(2026, 12, 24)
        val loans = listOf(
            loan(1, book1, ana, at(2026, 10, 2), back = at(2026, 10, 5)),
            loan(2, book2, ana, at(2026, 11, 1), back = at(2026, 11, 20)), // devolvido com atraso
            loan(3, book1, caio, at(2026, 12, 1)), // ainda fora, vencido
            loan(4, book2, bia, at(2026, 9, 1), back = at(2026, 9, 3)) // 3º bimestre: fica de fora
        )
        val (start, end) = Terms.DEFAULT[3].range(2026, utc)
        val all = buildTermReport(loans, listOf(ana, bia, caio), start, end, now)
        val a8 = all.classes.first { it.name == "8º A" }
        assertEquals(ClassTermRow("8º A", 2, 1, 2, 2, 1), a8)
        assertEquals(ClassTermRow("9º B", 1, 1, 1, 0, 1), all.classes.first { it.name == "9º B" })
        assertEquals(3, all.borrowed)
        assertTrue(all.readers.isEmpty())

        val one = buildTermReport(loans, listOf(ana, bia, caio), start, end, now, room = "8º A")
        assertEquals(listOf("Ana", "Bia"), one.readers.map { it.name })
        assertEquals(ReaderTermRow("Ana", 2, 1, listOf("Dom Casmurro", "Iracema")), one.readers[0])
        assertEquals(ReaderTermRow("Bia", 0, 0, emptyList()), one.readers[1])
        assertEquals(listOf("Dom Casmurro", "Iracema"), one.books.map { it.name })
    }

    @Test fun pdf_isGenerated_forAllClasses_andForOneClassWithManyReaders() {
        val now = at(2026, 12, 24)
        val many = (1..90).map { student(100 + it, "Aluno número $it", "7º C") }
        val loans = many.mapIndexed { i, s -> loan(1000 + i, if (i % 2 == 0) book1 else book2, s, at(2026, 10, 10)) }
        val all = termReportPdf(loans, many + ana, Terms.DEFAULT[3], 2026, null, now, utc)
        assertTrue(String(all, Charsets.ISO_8859_1).startsWith("%PDF-1.4"))
        val one = termReportPdf(loans, many + ana, Terms.DEFAULT[3], 2026, "7º C", now, utc)
        assertTrue(Regex("/Count (\\d+)").find(String(one, Charsets.ISO_8859_1))!!.groupValues[1].toInt() >= 2)
        assertEquals("educlib-relatorio-2026-4bim-7-c.pdf", termReportFileName(Terms.DEFAULT[3], 2026, "7º C"))
        assertEquals("educlib-relatorio-2026-1bim-todas-as-turmas.pdf", termReportFileName(Terms.DEFAULT[0], 2026, null))
    }
}
