package com.example.tools

import com.example.data.*
import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Test

class ToolsTest {
    private val day = DAY_MS
    private val now = 20_000 * day
    private fun book(id: Int, title: String, copies: Int = 1, isbn: String = "") = BookEntity(id = id, title = title, author = "A$id", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = 2, availableQuantity = copies, isbn = isbn)
    private fun student(id: Int, name: String, room: String) = BorrowerEntity(id, name, "Aluno", "$id", classRoom = room)
    private fun loan(id: Int, book: BookEntity, who: BorrowerEntity, ago: Long, back: Boolean = false, qty: Int = 1) =
        LoanEntity(id, book.id, book.title, book.author, who.name, who.loanClassLabel(), now - ago * day, now - ago * day + 7 * day, if (back) now else null, qty, who.id)
    private val a = book(1, "Areia"); private val b = book(2, "Bruma"); private val c = book(3, "Casmurro", copies = 0)
    private val ana = student(1, "Ana", "8º A"); private val ana2 = student(2, "Ana", "9º B"); private val rui = BorrowerEntity(3, "Rui", "Professor", "História")

    @Test fun report_countsPeriod_butLateIsToday_andSeparatesNamesakes() {
        val loans = listOf(loan(1, a, ana, 100), loan(2, a, ana, 5, back = true), loan(3, b, ana2, 2), loan(4, a, rui, 1, qty = 3))
        val month = buildReport(loans, listOf(ana, ana2, rui), ReportPeriod.MES, now)
        assertEquals(ClassRow("8º A", 1, 1, 1, 1), month.classes.first { it.name == "8º A" })
        assertEquals(listOf("Areia" to 4, "Bruma" to 1), month.books.map { it.name to it.count })
        assertEquals(2, month.readers.count { it.name == "Ana" })
        assertEquals(6, buildReport(loans, listOf(ana, ana2, rui), ReportPeriod.TUDO, now).borrowed)
        assertTrue(ReportPeriod.ANO.start(now, TimeZone.getTimeZone("UTC")) <= now)
        assertTrue(month.classesCsv().contains("\"8º A\";\"1\";\"1\";\"1\";\"1\""))
    }

    @Test fun newYear_movesEveryoneOnce_andForgetsWhoLeft_exceptWithBooks() {
        assertEquals(listOf("9º A", "2ª série B", "Maternal", "10º"), listOf("8º A", "1ª série B", "Maternal", "9º").map(::nextClass))
        // Os códigos do ensino médio: a 3ª série se forma.
        assertEquals(listOf("23.01", "33.02", null, null, "Turma 23.01"), listOf("13.01", "23.02", "33.03", "3ª série B", "Turma 13.01").map(::nextClass))
        val eight = student(1, "Ana", "8º A"); val nine = student(2, "Bia", "9º A"); val owes = student(4, "Caio", "9º A")
        val loans = listOf(loan(1, a, nine, 30, back = true), loan(2, b, owes, 3), loan(3, a, eight, 1))
        val waiting = listOf(ReservationEntity(1, 1, "Areia", "Bia", nine.loanClassLabel(), borrowerId = 2), ReservationEntity(2, 1, "Areia", "Ana", eight.loanClassLabel(), borrowerId = 1))
        val y = turnYear(listOf(ClassMove("8º A", 1, "9º A"), ClassMove("9º A", 2, null)), listOf(eight, nine, owes, rui), loans, waiting)
        assertEquals(mapOf(1 to "9º A", 4 to "9º A", 3 to ""), y.borrowers.associate { it.id to it.classRoom })
        assertEquals(listOf("Bia"), y.left.map { it.name }); assertEquals(listOf("Caio"), y.kept.map { it.name }); assertEquals(1, y.moved)
        assertEquals(listOf(FORMER_READER, "Caio", "Ana"), y.loans.map { it.borrowerName })
        assertNull(y.loans[0].borrowerId)
        assertEquals(listOf("Ana"), y.reservations.map { it.borrowerName })
    }

    @Test fun leaversHistories_haveOnlyWhoLosesTheName_andSomethingToKeep() {
        val dora = student(10, "Dora", "33.01"); val beto = student(11, "Beto", "33.01")
        val never = student(12, "Nina", "33.01"); val owes = student(13, "Caio", "33.01"); val stays = student(14, "Ana", "13.01")
        val people = listOf(dora, beto, never, owes, stays)
        val old = loan(3, b, beto, 400, back = true).copy(borrowerId = null)
        val loans = listOf(loan(1, a, dora, 30, back = true), loan(2, b, dora, 20, back = true), old, loan(4, a, owes, 3), loan(5, a, stays, 9, back = true))
        val moves = proposeMoves(people)
        assertEquals(listOf("13.01" to "23.01", "33.01" to null), moves.map { it.from to it.to })
        val histories = leaversHistories(moves, people, loans, listOf(a, b))
        assertEquals(listOf("Dora" to 2, "Beto" to 1), histories.map { it.reader.name to it.history.entries.size })
        // O mesmo que a ficha de cada um mostra.
        histories.forEach { assertEquals(buildReadingHistory(it.reader, loans, people, listOf(a, b)).entries, it.history.entries) }
        // Todo empréstimo que perde o nome na virada está no PDF.
        val lost = turnYear(moves, people, loans, emptyList()).loans.count { it.borrowerName == FORMER_READER }
        assertEquals(lost, histories.sumOf { it.history.entries.size })
        assertTrue(leaversHistories(moves.map { it.copy(to = "x") }, people, loans, listOf(a, b)).isEmpty())
        assertEquals("educlib-historico-de-quem-sai-2024.pdf", leaversPdfName(now, TimeZone.getTimeZone("UTC")))
    }

    @Test fun undo_knowsExactlyWhatToPutBack_andRefusesAfterOtherChanges() {
        val before = BackupSnapshot(listOf(a, b), listOf(loan(1, a, ana, 1)), listOf(ana, rui), emptyList(), emptyList(), emptyList(), emptyList())
        val after = before.copy(books = listOf(b, a.copy(availableQuantity = 2)), loans = listOf(before.loans[0].copy(returnDate = now), before.loans[0].copy(id = 9)), borrowers = listOf(rui))
        val u = UndoStep("x", before, after)
        assertEquals(before, u.undone(after, emptyList(), 9))
        assertTrue(u.stillApplies(after.copy(books = after.books.reversed())))
        assertFalse(u.stillApplies(after.copy(books = listOf(b))))
    }

    @Test fun undo_keepsTheCoverThatArrivedMeanwhile() {
        val before = BackupSnapshot(listOf(a, b), emptyList(), listOf(ana), emptyList(), emptyList(), emptyList(), emptyList())
        val after = before.copy(books = listOf(a))
        val withCover = after.copy(books = listOf(a.copy(photoPath = "/capa.jpg")))
        val u = UndoStep("x", before, after)
        assertTrue(u.stillApplies(withCover))
        assertEquals(listOf("/capa.jpg", b.photoPath), u.undone(withCover, emptyList(), 9).books.map { it.photoPath })
        assertFalse(u.stillApplies(withCover.copy(books = listOf(a.copy(title = "Outro")))))
        // O resumo também chega da internet sem ninguém mexer no livro.
        val withSummary = after.copy(books = listOf(a.copy(summary = "Uma história.", summarySource = "Google Livros")))
        assertTrue(u.stillApplies(withSummary)); assertEquals(listOf("Uma história.", b.summary), u.undone(withSummary, emptyList(), 9).books.map { it.summary })
    }

    @Test fun limit_countsWhatTheStudentAlreadyHas_andIgnoresTeachers() {
        val loans = listOf(loan(1, a, ana, 1, qty = 2), loan(2, a, ana, 50, back = true))
        val books = listOf(a, b)
        fun ask(who: BorrowerEntity, limit: Int) = com.example.desk.deskRefusal(listOf(com.example.desk.DeskItem(2)), who, books, loans, now, limit)
        assertNull(ask(ana, 0)); assertNull(ask(ana, 3)); assertNotNull(ask(ana, 2)); assertNull(ask(rui, 1)); assertNull(ask(ana2, 1))
    }
}
