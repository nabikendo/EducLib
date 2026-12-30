package com.example.tools

import com.example.data.BackupFormat
import com.example.data.BackupMerge
import com.example.data.BackupSnapshot
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.ClosedPeriod
import com.example.data.LoanEntity
import com.example.data.parseDate
import com.example.data.summaryLines
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolRecordsTest {
    private val july = ClosedPeriod("Férias “de” julho; \"ok\"", parseDate("01/07/2027")!!, parseDate("31/07/2027")!!)
    private fun closed(uid: String, at: Long, gone: Boolean = false, name: String = "Férias") = ClosedDays(uid, july.copy(name = name), at, gone)
    private fun off(uid: String, book: String = "b1", at: Long = 5, gone: Boolean = false) = WriteOff(uid, book, "Dom Casmurro", "Machado", 2, WriteOffReason.LOST, 1_700_000_000_123, "capa\nrasgada", at, gone)
    private val full = SchoolRecords(CalendarRule(true, 9)).with(ClosedDays("c1", july, 3)).with(off("w1")).withGoal("8º A", 2027, 120, 7)
    private fun book(id: Int, uid: String, isbn: String = "", total: Int = 3) = BookEntity(
        id = id, title = "Livro $id", author = "Autor", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = total, availableQuantity = total, isbn = isbn, uid = uid, updatedAt = 10
    )
    private fun library(books: List<BookEntity> = emptyList(), records: SchoolRecords = SchoolRecords.NONE) =
        BackupSnapshot(books, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), records = records)
    private fun copyOf(data: BackupSnapshot) = BackupFormat.fromJson(BackupFormat.toJson(data))!!

    @Test fun textGoesAndComesBackTheSame() {
        assertEquals(full, SchoolRecords.decode(full.encode()))
        assertEquals(SchoolRecords.NONE, SchoolRecords.decode(SchoolRecords.NONE.encode()))
        assertEquals("2027-8a", full.goals.single().uid)
        assertEquals(120, full.goal("8º ano A", 2027)?.books)
    }

    @Test fun textFromOutsideOnlyBringsWhatMakesSense() {
        listOf(null, "", "x", "[]", "{\"v\":2}", "{}").forEach { assertNull(it, SchoolRecords.decode(it)) }
        val odd = """{"v":1,"skip":"sim","closed":[7,{"uid":"a","at":1,"from":30000,"to":20000,"name":"x"},{"uid":"","at":1,"from":20000,"to":20000}],
            "goals":[{"uid":"g","at":1,"year":2027,"books":-3}],"off":[{"uid":"w","at":1,"copies":0,"why":"perdido","date":1},{"uid":"z","at":1.5,"copies":1,"why":"perdido","date":1},{"uid":"k","at":1,"copies":1,"why":"queimado","date":1}]}"""
        assertEquals(SchoolRecords.NONE, SchoolRecords.decode(odd))
    }

    private fun chair(uid: String, x: Double = 1.0, z: Double = -2.5, turn: Int = 90) = Furniture(uid, FurnitureKind.CHAIR, x, z, turn, 0)
    private fun shelf(id: Int, uid: String, name: String, at: Long = 10) = com.example.data.ShelfEntity(id = id, name = name, uid = uid, updatedAt = at)

    @Test fun theRoomIsKept_andWithoutItTheTextIsTheSameAsBefore() {
        val room = full.withColor("e1", ShelfColor.BLUE, 20).with(chair("m1"), 21).with(chair("m2", x = 0.126, turn = -90), 22)
        assertEquals(room, SchoolRecords.decode(room.encode()))
        assertEquals(ShelfColor.BLUE, room.colorOf("e1"))
        assertEquals(ShelfColor.WOOD, room.colorOf("outra"))
        assertEquals(0.13, room.activeFurniture.last().x, 0.0); assertEquals(270, room.activeFurniture.last().rotationDeg)
        assertFalse("paint" in full.encode() || "room" in full.encode().substringAfter("goals").substringAfter("]"))
        assertEquals(1, room.without(room.furniture.first(), 30).activeFurniture.size)
        assertEquals(full, full.withColor("", ShelfColor.RED, 5))
        // O que não faz sentido fica de fora, sem perder o resto.
        val odd = """{"v":1,"paint":[{"uid":"a","at":1,"color":"roxa"},{"uid":"b","at":1,"color":"azul"}],"room":[{"uid":"x","at":1,"kind":"sofá","x":1,"z":1,"turn":0},
            {"uid":"y","at":1,"kind":"mesa","x":5000,"z":1,"turn":0},{"uid":"w","at":1,"kind":"mesa","x":-1.5,"z":2,"turn":45}]}"""
        SchoolRecords.decode(odd)!!.let { assertEquals(listOf("b"), it.paints.map { p -> p.uid }); assertEquals(-1.5, it.furniture.single().x, 0.0) }
        var crowded = SchoolRecords.NONE
        repeat(SchoolRecords.MAX_FURNITURE + 5) { crowded = crowded.with(chair("m$it"), 1) }
        assertEquals(SchoolRecords.MAX_FURNITURE, crowded.activeFurniture.size)
    }

    @Test fun theRoomJoinsInAnyOrder_andTheColorFollowsAShelfThatChangedUid() {
        val a = SchoolRecords.NONE.withColor("e1", ShelfColor.BLUE, 5).with(chair("m1"), 5)
        val b = SchoolRecords.NONE.withColor("e1", ShelfColor.RED, 9).with(chair("m1", x = 3.0), 3).with(chair("m2"), 4)
        val joined = SchoolRecords.join(a, b)
        assertEquals(joined, SchoolRecords.join(b, a))
        assertEquals(ShelfColor.RED, joined.colorOf("e1")); assertEquals(1.0, joined.furniture.first { it.uid == "m1" }.x, 0.0); assertEquals(2, joined.activeFurniture.size)

        // A mesma estante cadastrada nos dois aparelhos fica com um uid só, e a cor acompanha.
        val here = library(records = SchoolRecords.NONE.withColor("z", ShelfColor.GREEN, 5)).copy(shelves = listOf(shelf(1, "z", "Literatura")))
        val there = library(records = SchoolRecords.NONE.withColor("k", ShelfColor.YELLOW, 8)).copy(shelves = listOf(shelf(7, "k", "literatura")))
        val merged = BackupMerge.merge(here, copyOf(there), preferIncoming = false, now = 50).snapshot
        assertEquals(ShelfColor.YELLOW, merged.records.colorOf(merged.shelves.single().uid))
        assertEquals(1, merged.records.paints.size)
    }

    @Test fun joiningIsTheSameInAnyOrder_newestEditWins_andErasingStays() {
        val a = SchoolRecords(CalendarRule(true, 5)).with(closed("c1", 3)).with(closed("c2", 1)).with(off("w1"))
        val b = SchoolRecords(CalendarRule(false, 9)).with(closed("c1", 8, name = "Recesso")).with(closed("c2", 6, gone = true)).with(off("w2"))
        val joined = SchoolRecords.join(a, b)
        assertEquals(joined, SchoolRecords.join(b, a))
        assertEquals(joined, SchoolRecords.join(joined, a))
        assertEquals(joined, SchoolRecords.join(joined, b))
        assertFalse(joined.rule.on)
        assertEquals(listOf("Recesso"), joined.closedDays.map { it.period.name })
        assertEquals(setOf("w1", "w2"), joined.activeWriteOffs.map { it.uid }.toSet())
        // Mesma hora nos dois: os dois aparelhos escolhem o mesmo.
        val x = SchoolRecords().with(closed("c", 4, name = "A")); val y = SchoolRecords().with(closed("c", 4, name = "B"))
        assertEquals(SchoolRecords.join(x, y), SchoolRecords.join(y, x))
        assertEquals(a, SchoolRecords.join(a, null))
    }

    @Test fun aSlowClockDoesNotLoseTheEditMadeNow() {
        val later = full.withGoal("8º A", 2027, 90, now = 1).withRule(false, now = 1).without(full.closed.single(), now = 1)
        val joined = SchoolRecords.join(full, later)
        assertEquals(90, joined.goal("8º A", 2027)?.books)
        assertFalse(joined.rule.on)
        assertTrue(joined.closedDays.isEmpty())
        assertNull(full.withGoal("8º A", 2027, 0, 20).goal("8º A", 2027))
        assertEquals(SchoolRecords.NONE, SchoolRecords.NONE.withGoal("8º A", 2027, 0, 20))
    }

    @Test fun copyCarriesThem_andAnOldCopyKeepsWhatIsHere() {
        val here = library(listOf(book(1, "b1")), full)
        assertEquals(full, copyOf(here).schoolRecords())
        assertTrue("\"records\":null" in BackupFormat.toJson(library()))
        val old = copyOf(library(listOf(book(1, "b1"))))
        val same = BackupMerge.merge(here, old, preferIncoming = false, now = 50)
        assertEquals(full, same.snapshot.records)
        assertTrue(same.report.changesNothing)
        val report = BackupMerge.merge(library(listOf(book(1, "b1"))), copyOf(here), preferIncoming = false, now = 50)
        assertEquals(full, report.snapshot.records)
        assertFalse(report.report.changesNothing)
        assertTrue(report.report.summaryLines().toString(), "Calendário, metas, baixas e sala: 3 a incluir, 1 a atualizar" in report.report.summaryLines())
    }

    @Test fun writeOffFollowsTheBookWhenTheJoinChangesItsUid() {
        val here = library(listOf(book(1, "aaa", isbn = "9788535910667")), SchoolRecords().with(off("w1", "aaa")))
        val there = library(listOf(book(7, "bbb", isbn = "9788535910667")), SchoolRecords().with(off("w2", "bbb")))
        val joined = BackupMerge.merge(here, copyOf(there), preferIncoming = false, now = 50).snapshot
        assertEquals(setOf(joined.books.single().uid), joined.records.writeOffs.map { it.bookUid }.toSet())
    }

    @Test fun writeOffOnlyTakesWhatIsInTheLibrary() {
        val book = book(1, "b1").copy(availableQuantity = 1)
        assertNull(writeOffRefusal(book, 1))
        assertTrue(writeOffRefusal(book, 2)!!.startsWith("Só há 1"))
        assertTrue(writeOffRefusal(book.copy(availableQuantity = 0), 1)!!.contains("pelo empréstimo"))
        assertEquals("Escolha o livro.", writeOffRefusal(null, 1))
        assertEquals(2 to 0, book.afterWriteOff(1).let { it.totalQuantity to it.availableQuantity })
        assertEquals(book, book.afterWriteOff(1).afterRecovery(1))
        val csv = writeOffsCsv(listOf(off("w1").copy(title = "=1+1; \"x\"")))
        assertTrue(csv, csv.lines()[1].contains("Perdido") && !csv.contains(";=1"))
        assertEquals("4 perdidos, 1 doado", writeOffSummary(listOf(off("a"), off("b"), off("c").copy(copies = 1, reason = WriteOffReason.DONATED))))
    }

    @Test fun periodMistakesAreExplained() {
        val day = parseDate("01/07/2027")!!
        assertNull(closedPeriodProblem("Férias", day, day + 30))
        listOf(closedPeriodProblem(" ", day, day), closedPeriodProblem("F", null, day), closedPeriodProblem("F", day, null), closedPeriodProblem("F", day, day - 1), closedPeriodProblem("F", day, day + 366)).forEach { assertTrue(it != null) }
        assertEquals("01/07/2027 a 31/07/2027", july.label())
        assertEquals(listOf("18/03, todo ano", "08/09, todo ano", "05/10, todo ano"), tocantinsHolidays(1).map { it.period.label() })
    }

    // ------------------------------------------------------------------ Sugestões e metas

    private val utc = TimeZone.getTimeZone("UTC")
    private fun reader(id: Int, room: String = "8º A") = BorrowerEntity(id = id, name = "Aluno $id", type = "Aluno", identifier = "$id", classRoom = room, phone = "")
    private fun loan(id: Int, book: BookEntity, who: BorrowerEntity, back: String? = "10/05/2027") = LoanEntity(
        id, book.id, book.title, book.author, who.name, "Aluno - ${who.classRoom}", parseDate("01/05/2027")!! * 86_400_000L + id, parseDate("08/05/2027")!! * 86_400_000L,
        back?.let { parseDate(it)!! * 86_400_000L }, borrowerId = who.id
    )

    @Test fun tipsComeFromAuthorClassAndGenre_andNeverFromWhatWasRead() {
        val read = book(1, "1").copy(author = "Machado de Assis", genre = "Romance")
        val sameAuthor = book(2, "2").copy(author = "machado de assis", genre = "Conto")
        val classmates = book(3, "3").copy(author = "Outra", genre = "Poesia")
        val sameGenre = book(4, "4").copy(author = "Mais uma", genre = "romance")
        val nothing = book(5, "5").copy(author = "Ninguém", genre = "Técnico")
        val out = book(6, "6").copy(author = "Machado de Assis", availableQuantity = 0)
        val sameTitle = book(7, "7").copy(title = "LIVRO 1", author = "Machado de Assis")
        val (ana, bia, caio, other) = listOf(reader(1), reader(2, "8º ano A"), reader(3), reader(4, "9º B"))
        val everyone = listOf(ana, bia, caio, other)
        val books = listOf(read, sameAuthor, classmates, sameGenre, nothing, out, sameTitle)
        val loans = listOf(loan(1, read, ana), loan(2, classmates, bia), loan(3, classmates, caio, back = null), loan(4, nothing, other))
        val tips = readingTips(ana, loans, everyone, books)
        assertEquals(listOf(2, 3, 4), tips.map { it.book.id })
        assertEquals("2 colegas da turma já leram", tips[1].why)
        assertTrue(tips.none { t -> everyone.any { it.name in t.why } })
        // Quem ainda não leu nada, numa turma sem leituras, recebe o que mais sai.
        val new = reader(9, "7º C")
        assertEquals(listOf(3), readingTips(new, loans, everyone + new, listOf(classmates.copy(totalLoans = 8), nothing)).map { it.book.id })
    }

    @Test fun goalCountsWhatTheClassReturnedInTheYear() {
        val b1 = book(1, "1"); val b2 = book(2, "2")
        val everyone = listOf(reader(1), reader(2, "8º ano A"), reader(3, "9º B"))
        val split = loan(5, b2, everyone[1])
        val loans = listOf(
            loan(1, b1, everyone[0]), loan(2, b2, everyone[0], back = "20/12/2026"), loan(3, b2, everyone[0], back = null), loan(4, b1, everyone[2]),
            split, split.copy(id = 6)
        )
        val p = goalProgress("8º A", 2027, loans, everyone, SchoolRecords.NONE.withGoal("8ºA", 2027, 4, 1), utc)
        assertEquals(GoalProgress(read = 2, readers = 2, students = 2, goal = 4), p)
        assertEquals(0.5f, p.share)
        assertEquals("2 de 4 livros · 2 de 2 alunos leram", p.summary())
        assertEquals("1 livro lido · 1 de 1 aluno leu", goalProgress("9º B", 2027, loans, everyone, SchoolRecords.NONE, utc).summary())
    }
}
