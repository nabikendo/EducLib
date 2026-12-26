package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.desk.DeskItem
import com.example.tools.ClosedDays
import com.example.tools.SchoolRecords
import com.example.tools.UndoStep
import com.example.tools.WriteOffReason
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Calendário, metas e baixas no banco do celular: as mesmas regras do computador. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SchoolRecordsRepositoryTest {
    private var now = parseDate("25/06/2027")!! * DAY_MS + 15 * 60 * 60 * 1000
    private val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
    private val repository = LibraryRepository(database, clock = { now })

    @Before fun seed() = runBlocking {
        repository.insertBook(BookEntity(id = 1, title = "Dom Casmurro", author = "Machado", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 3))
        repository.insertBorrower(BorrowerEntity(1, "Ana", "Aluno", "1", classRoom = "8º A"))
        Unit
    }
    @After fun close() = database.close()

    private suspend fun lend() = assertNull(repository.lendAll(listOf(DeskItem(1)), 1))
    private suspend fun open() = database.loanDao().getAllLoansSnapshot().single { it.returnDate == null }
    private suspend fun due() = dayLabel(dayAt(open().dueDate))
    private suspend fun copies() = database.bookDao().getBookById(1)!!.let { it.availableQuantity to it.totalQuantity }
    private suspend fun closeJuly() = repository.editRecords { r, t -> r.withRule(true, t).with(ClosedDays("julho", ClosedPeriod("Férias", parseDate("01/07/2027")!!, parseDate("30/07/2027")!!), t)) }

    @Test fun dueDatesSkipTheHolidays() = runBlocking {
        lend()
        closeJuly()
        assertEquals("02/07/2027", due())
        assertEquals(1, repository.moveDueDates())
        assertEquals("02/08/2027", due())
        assertNull(repository.renewLoan(open().id))
        assertEquals("09/08/2027", due())
        assertTrue(repository.returnLoan(open().id))
        lend()
        assertEquals("02/08/2027", due())
        assertTrue(repository.records.first().rule.on)
    }

    @Test fun lostLoanIsClosedAndUndone() = runBlocking {
        lend()
        now += 10 * DAY_MS
        val before = repository.createBackupSnapshot()
        assertEquals("Diga de 1 a 1.", repository.writeOffLoan(open().id, 2, WriteOffReason.LOST, ""))
        assertNull(repository.writeOffLoan(open().id, 1, WriteOffReason.LOST, "capa azul"))
        assertEquals(2 to 2, copies())
        assertNotNull(database.borrowerDao().getAllBorrowersSnapshot().single().blockedUntil)
        assertEquals(listOf("capa azul"), repository.records().activeWriteOffs.map { it.note })
        assertTrue(repository.undo(UndoStep("", before, repository.createBackupSnapshot())))
        assertEquals(before, repository.createBackupSnapshot())
    }

    @Test fun writeOffAndRecovery() = runBlocking {
        lend()
        assertNotNull(repository.writeOff(1, 3, WriteOffReason.DONATED, ""))
        assertNull(repository.writeOff(1, 2, WriteOffReason.DONATED, ""))
        assertEquals(0 to 1, copies())
        val item = repository.records().activeWriteOffs.single()
        assertNull(repository.recoverWriteOff(item.uid))
        assertEquals(2 to 3, copies())
        assertEquals("Esta baixa já foi desfeita.", repository.recoverWriteOff(item.uid))
    }

    @Test fun copyBringsThem_andAnOldCopyKeepsTheOnesHere() = runBlocking {
        val empty = BackupManager.fromJson(BackupFormat.toJson(repository.createBackupSnapshot()))!!
        closeJuly()
        repository.editRecords { r, t -> r.withGoal("8º A", 2027, 40, t) }
        val saved = repository.records()
        val full = BackupManager.fromJson(BackupFormat.toJson(repository.createBackupSnapshot()))!!
        repository.restoreBackup(empty)
        assertEquals(saved, repository.records())
        repository.editRecords { _, _ -> SchoolRecords.NONE }
        repository.mergeBackup(full, preferIncoming = false)
        assertEquals(saved, repository.records())
        repository.editRecords { _, _ -> SchoolRecords.NONE }
        repository.restoreBackup(full)
        assertEquals(saved, repository.records())
    }
}
