package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BorrowerLinkMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** Um arquivo de banco da versão 13, com dados, aberto pelo Room novo: nada se perde e os vínculos ficam certos. */
    @Test fun realVersion13File_opensWithRoom_andLinksReaders() = runBlocking {
        val name = "antigo.db"
        // O esquema 13 é o de hoje sem as colunas novas; parte dele para não copiar SQL à mão.
        val schema = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build().let { room ->
            val sql = mutableListOf<String>()
            room.openHelper.writableDatabase.query("SELECT sql FROM sqlite_master WHERE sql IS NOT NULL AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%' AND name <> 'room_master_table'").use { c -> while (c.moveToNext()) sql += c.getString(0) }
            room.close(); sql
        }.map { it.replace(Regex(", `(borrowerId|uid|updatedAt|summary|summarySource)` (INTEGER|TEXT)( NOT NULL)?"), "") }
        assertTrue(schema.none { "borrowerId" in it || "uid" in it || "updatedAt" in it || "summary" in it })
        val old = FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(object : SupportSQLiteOpenHelper.Callback(13) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                schema.sortedBy { it.startsWith("CREATE INDEX") }.forEach(db::execSQL)
                fun reader(id: Int, n: String, type: String, ident: String, room: String) = db.execSQL("INSERT INTO borrowers (id,name,type,identifier,phone,classRoom) VALUES (?,?,?,?,'',?)", arrayOf<Any>(id, n, type, ident, room))
                reader(1, "Ana Souza", "Aluno", "101", "8º A"); reader(2, "Ana Souza", "Aluno", "202", "6º B"); reader(3, "Rui", "Professor", "História", "")
                fun loan(id: Int, n: String, cls: String) = db.execSQL("INSERT INTO loans (id,bookId,bookTitle,bookAuthor,borrowerName,borrowerClass,loanDate,dueDate,quantity) VALUES (?,1,'L','A',?,?,0,1,1)", arrayOf<Any>(id, n, cls))
                loan(1, "Ana Souza", "Aluno - 6º B"); loan(2, "Rui", "Prof - Outra"); loan(3, "Ana Souza", "Aluno - 9º Z"); loan(4, "Saiu", "Aluno - 1º A")
                db.execSQL("INSERT INTO reservations (bookId,bookTitle,borrowerName,borrowerClass,requestDate,status) VALUES (1,'L','Ana Souza','Aluno - 8º A',5,'WAITING')")
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }).build())
        old.writableDatabase; old.close()

        val room = Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(*AppDatabase.MIGRATIONS).allowMainThreadQueries().build()
        assertEquals(mapOf(1 to 2, 2 to 3, 3 to null, 4 to null), room.loanDao().getAllLoansSnapshot().associate { it.id to it.borrowerId })
        assertEquals(1, room.reservationDao().getAllReservationsSnapshot().single().borrowerId)

        // Trocar o nome no cadastro leva os registros junto, e só os dele.
        val repository = LibraryRepository(room)
        repository.updateBorrower(room.borrowerDao().getAllBorrowersSnapshot().first { it.id == 2 }.copy(name = "Ana S. Lima"))
        assertEquals(listOf("Ana S. Lima", "Rui", "Ana Souza", "Saiu"), room.loanDao().getAllLoansSnapshot().sortedBy { it.id }.map { it.borrowerName })
        assertNotNull(repository.deleteBorrower(room.borrowerDao().getAllBorrowersSnapshot().first { it.id == 2 }))
        assertNull(repository.deleteBorrower(room.borrowerDao().getAllBorrowersSnapshot().first { it.id == 1 }))
        room.close()
    }

    @Test fun lateReturn_blocksOnlyWhoBorrowed() = runBlocking {
        var now = 1_000L * DAY_MS
        val room = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val repository = LibraryRepository(room, clock = { now })
        repository.insertBook(BookEntity(id = 1, title = "L", author = "A", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 3))
        repository.insertBorrower(BorrowerEntity(1, "Ana Souza", "Aluno", "101", classRoom = "8º A"))
        repository.insertBorrower(BorrowerEntity(2, "Ana Souza", "Aluno", "202", classRoom = "6º B"))
        assertNull(repository.lendAll(listOf(com.example.desk.DeskItem(1)), 2))
        now += 12 * DAY_MS
        assertNull("a outra Ana pode pegar", repository.lendAll(listOf(com.example.desk.DeskItem(1)), 1))
        assertTrue(repository.returnLoan(room.loanDao().getActiveLoansSnapshot().first { it.borrowerId == 2 }.id))
        val readers = room.borrowerDao().getAllBorrowersSnapshot().associateBy { it.id }
        assertNotNull(readers[2]!!.blockedUntil)
        assertNull(readers[1]!!.blockedUntil)
        room.close()
    }
}
