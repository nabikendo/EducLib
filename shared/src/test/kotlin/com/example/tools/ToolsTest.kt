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

    @Test fun inventory_tellsMissingFromBorrowed_andWrongShelf() {
        val isbn = book(4, "Dom", isbn = "9788535914061")
        var inv = Inventory(listOf(a, c, isbn), listOf(a, b, c, isbn))
        inv = inv.scan("9788535914061").also { assertTrue(it.second is InventoryHit.Found) }.first
        assertTrue(inv.scan("9788535914061").second is InventoryHit.Again)
        inv = inv.mark(b).also { assertTrue(it.second is InventoryHit.WrongPlace) }.first
        assertTrue(inv.scan("zzz").second is InventoryHit.Unknown)
        assertEquals(listOf("Areia"), inv.missing.map { it.title })
        assertEquals(listOf("Casmurro"), inv.away.map { it.title })
        assertEquals(listOf("Bruma"), inv.misplaced.map { it.title })
        assertEquals(1, inv.unmark(4).unmark(2).let { it.found.size + it.misplaced.size + 1 })
        assertTrue(inv.csv().contains("\"Faltando\";\"Areia\""))
    }

    @Test fun newYear_movesEveryoneOnce_andForgetsWhoLeft_exceptWithBooks() {
        assertEquals(listOf("9º A", "2ª série B", "Maternal", "10º"), listOf("8º A", "1ª série B", "Maternal", "9º").map(::nextClass))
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

    @Test fun undo_knowsExactlyWhatToPutBack_andRefusesAfterOtherChanges() {
        val before = BackupSnapshot(listOf(a, b), listOf(loan(1, a, ana, 1)), listOf(ana, rui), emptyList(), emptyList(), emptyList(), emptyList())
        val after = before.copy(books = listOf(b, a.copy(availableQuantity = 2)), loans = listOf(before.loans[0].copy(returnDate = now), before.loans[0].copy(id = 9)), borrowers = listOf(rui))
        val u = UndoStep("x", before, after)
        assertEquals(listOf(a), u.books.put); assertEquals(listOf(9), u.loans.remove.map { it.id }); assertEquals(before.loans, u.loans.put); assertEquals(listOf(ana), u.borrowers.put)
        assertTrue(u.stillApplies(after.copy(books = after.books.reversed())))
        assertFalse(u.stillApplies(after.copy(books = listOf(b))))
    }

    @Test fun limit_countsWhatTheStudentAlreadyHas_andIgnoresTeachers() {
        val loans = listOf(loan(1, a, ana, 1, qty = 2), loan(2, a, ana, 50, back = true))
        val books = listOf(a, b)
        fun ask(who: BorrowerEntity, limit: Int) = com.example.desk.deskRefusal(listOf(com.example.desk.DeskItem(2)), who, books, loans, now, limit)
        assertNull(ask(ana, 0)); assertNull(ask(ana, 3)); assertNotNull(ask(ana, 2)); assertNull(ask(rui, 1)); assertNull(ask(ana2, 1))
    }
}
