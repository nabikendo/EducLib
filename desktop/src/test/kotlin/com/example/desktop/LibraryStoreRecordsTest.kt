package com.example.desktop

import com.example.data.BackupFormat
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.ClosedPeriod
import com.example.data.DAY_MS
import com.example.data.dayAt
import com.example.data.dayLabel
import com.example.data.parseDate
import com.example.sync.SyncNetwork
import com.example.sync.SyncServer
import com.example.sync.SyncSession
import com.example.tools.ClosedDays
import com.example.tools.WriteOffReason
import java.nio.file.Files
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Calendário, metas e baixas gravados no computador. */
class LibraryStoreRecordsTest {
    private val dir = Files.createTempDirectory("educlib-anotacoes")
    private val other = Files.createTempDirectory("educlib-anotacoes-b")
    private var now = parseDate("25/06/2027")!! * DAY_MS + 15 * 60 * 60 * 1000
    private fun open(at: java.nio.file.Path = dir) = LibraryStore(at.resolve("biblioteca.json")) { now }

    @AfterTest fun cleanUp() { dir.toFile().deleteRecursively(); other.toFile().deleteRecursively() }

    private fun LibraryStore.book(total: Int = 3) = saveBook(BookEntity(title = "Dom Casmurro", author = "Machado", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = total, availableQuantity = total))
    private fun LibraryStore.reader() = saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", classRoom = "8º A"))
    private fun LibraryStore.closeJuly() = editRecords { r, t -> r.withRule(true, t).with(ClosedDays("julho", ClosedPeriod("Férias", parseDate("01/07/2027")!!, parseDate("30/07/2027")!!), t)) }
    private fun LibraryStore.due() = dayLabel(dayAt(data.value.loans.first { it.returnDate == null }.dueDate))
    private fun LibraryStore.copies() = data.value.books.single().let { it.availableQuantity to it.totalQuantity }

    @Test fun newLoansAndRenewalsSkipTheHolidays_andOldOnesMoveWhenAsked() {
        val s = open(); val book = s.book(); val ana = s.reader()
        s.lend(book, ana)
        assertEquals("02/07/2027", s.due())
        s.closeJuly()
        assertEquals("02/07/2027", s.due(), "ligar o calendário não muda prazo já combinado")
        assertEquals(1, s.moveDueDates())
        assertEquals("02/08/2027", s.due())
        assertEquals(0, s.moveDueDates())
        s.renewLoan(s.data.value.loans.single().id)
        assertEquals("09/08/2027", s.due())
        s.returnLoan(s.data.value.loans.single().id)
        s.lend(book, ana)
        assertEquals("02/08/2027", s.due())
        assertEquals(s.data.value, open().data.value)
    }

    @Test fun writingOffAndRecoveringKeepTheCount() {
        val s = open(); val book = s.book()
        s.lend(book, s.reader())
        assertFailsWith<StoreException> { s.writeOff(book, 3, WriteOffReason.DONATED, "") }
        s.writeOff(book, 2, WriteOffReason.DONATED, "  escola vizinha ")
        assertEquals(0 to 1, s.copies())
        val item = s.data.value.records.activeWriteOffs.single()
        assertEquals("escola vizinha", item.note)
        s.recoverWriteOff(item.uid)
        assertEquals(2 to 3, s.copies())
        assertTrue(s.data.value.records.activeWriteOffs.isEmpty())
        assertFailsWith<StoreException> { s.recoverWriteOff(item.uid) }
    }

    @Test fun aLostLoanIsClosedLikeALateReturn_andUndoBringsEverythingBack() {
        val s = open(); val book = s.book(1); val ana = s.reader()
        s.lend(book, ana)
        now += 10 * DAY_MS
        val before = s.data.value
        val step = assertNotNull(s.undoable("Baixa") { s.writeOffLoan(before.loans.single().id, 1, WriteOffReason.LOST, "") })
        assertEquals(0 to 0, s.copies())
        assertEquals(now, s.data.value.loans.single().returnDate)
        assertNotNull(s.data.value.borrowers.single().blockedUntil)
        assertEquals(1, s.data.value.records.activeWriteOffs.size)
        assertEquals(null, BackupFormat.validate(BackupFormat.fromJson(BackupFormat.toJson(s.data.value.toSnapshot()))!!))
        assertTrue(s.undo(step))
        assertEquals(before, s.data.value)
    }

    @Test fun undoOfAnotherActionDoesNotTouchTheGoals() {
        val s = open(); val book = s.book(); s.lend(book, s.reader())
        val step = assertNotNull(s.undoable("Devolução") { s.returnLoan(s.data.value.loans.single().id) })
        s.editRecords { r, t -> r.withGoal("8º A", 2027, 50, t) }
        assertTrue(s.undo(step))
        assertEquals(50, s.data.value.records.goal("8º A", 2027)?.books)
    }

    @Test fun twoComputersJoinWhatEachOneWrote() {
        val a = open(); val b = open(other)
        fun sync() {
            val done = LinkedBlockingQueue<Any>()
            SyncServer(
                SyncSession(a.syncState, "A", a.syncLibrary), "A", allowPairing = { true }, prompt = { _, _ -> true },
                onResult = { done.add(it) }, onError = { done.add(it) }, preferredPort = 0, discoveryPort = 0
            ).use { server ->
                SyncNetwork.sync("127.0.0.1", server.port, SyncSession(b.syncState, "B", b.syncLibrary)) { _, _ -> true }
                assertNotNull(done.poll(10, TimeUnit.SECONDS))
            }
        }
        val book = a.book()
        sync()
        now += 1000; a.writeOff(book, 1, WriteOffReason.DAMAGED, "")
        now += 1000; b.editRecords { r, t -> r.withGoal("8º A", 2027, 40, t) }; b.closeJuly()
        now += 1000; sync()
        assertEquals(a.data.value.records, b.data.value.records)
        assertEquals(1, b.data.value.records.activeWriteOffs.size)
        assertEquals(2 to 2, b.copies())
        assertTrue(a.data.value.records.rule.on)
        // Tirar num aparelho tira no outro.
        now += 1000; b.editRecords { r, t -> r.without(r.closedDays.single(), t) }
        now += 1000; b.recoverWriteOff(b.data.value.records.activeWriteOffs.single().uid)
        now += 1000; sync()
        assertTrue(a.data.value.records.closedDays.isEmpty() && a.data.value.records.activeWriteOffs.isEmpty())
        assertEquals(3 to 3, a.copies())
    }
}
