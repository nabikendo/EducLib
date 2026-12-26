package com.example.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.tools.BookCount
import com.example.tools.InventoryState
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Junção de cópias no banco do Android, migração 13 -> 15 e cópia parcial de fotos. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupMergeRoomTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val opened = mutableListOf<AppDatabase>()

    @After fun close() = opened.forEach { it.close() }

    private fun library(now: Long): LibraryRepository {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        opened += db
        return LibraryRepository(db) { now }
    }

    private fun book(title: String, photo: String? = null) = BookEntity(
        title = title, author = "Autor", genre = "Romance", year = 1900, location = "A", photoPath = photo, totalQuantity = 2, availableQuantity = 2
    )

    private fun BackupSnapshot.asCopy() = BackupFormat.fromJson(BackupFormat.toJson(this, 1_000))!!

    @Test fun twoTabletsExchangeCopiesAndEndUpWithTheSameLibrary() = runBlocking {
        val a = library(1_000)
        val shelf = a.insertShelf(ShelfEntity(name = "Infantil")).toInt()
        val place = a.insertPosition(ShelfPositionEntity(shelfId = shelf, accessibilityLevel = 1, coordinate = "P1")).toInt()
        a.insertBook(book("Comum").copy(posicaoEstanteId = place))
        a.insertBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "", classRoom = "7A"))
        val b = library(2_000)
        b.insertBook(book("Só no B"))
        b.mergeBackup(a.createBackupSnapshot().asCopy(), preferIncoming = false)
        val comum = b.createBackupSnapshot().books.first { it.title == "Comum" }
        assertTrue(b.createLoan(comum.id, "Ana", "Aluno - 7A"))
        b.updateShelf(b.createBackupSnapshot().shelves.single().copy(name = "Infantil 2"))

        val report = a.mergeBackup(b.createBackupSnapshot().asCopy(), preferIncoming = false)

        assertTrue(report.conflicts.isEmpty())
        val end = a.createBackupSnapshot()
        assertEquals(listOf("Comum", "Só no B"), end.books.map { it.title }.sorted())
        assertEquals("Infantil 2", end.shelves.single().name)
        // Atualizar a estante não pode apagar em cascata as posições dela.
        assertEquals(end.shelfPositions.single().id, end.books.first { it.title == "Comum" }.posicaoEstanteId)
        assertEquals(1, end.books.first { it.title == "Comum" }.availableQuantity)
        assertEquals(end.books.first { it.title == "Comum" }.id, end.loans.single().bookId)
        assertTrue(a.previewMerge(b.createBackupSnapshot().asCopy()).changesNothing)
    }

    @Test fun theInventoryGoesInTheCopyAndACopyWithoutOneKeepsTheCurrent() = runBlocking {
        val a = library(1_000)
        a.insertBook(book("Um"))
        val uid = a.createBackupSnapshot().books.single().uid
        val before = a.createBackupSnapshot().asCopy()
        val counting = InventoryState(startedAt = 10, here = "estante1", counts = mapOf(uid to BookCount(1, 2)))
        a.setInventory(null, counting)
        val copy = a.createBackupSnapshot().asCopy()

        // Num aparelho novo, o inventário continua de onde parou; onde a pessoa está não vai junto.
        val b = library(2_000)
        b.restoreBackup(copy)
        assertEquals(counting.copy(here = null), b.inventory())
        val c = library(3_000)
        c.mergeBackup(copy, preferIncoming = false)
        assertEquals(counting.copy(here = null), c.inventory())
        assertTrue(c.previewMerge(copy).changesNothing)

        // Uma cópia de antes do inventário não apaga a contagem que está em andamento.
        a.restoreBackup(before)
        assertEquals(counting, a.inventory())
        a.mergeBackup(before, preferIncoming = true)
        assertEquals(counting, a.inventory())
    }

    @Test fun invalidCopyChangesNothing() = runBlocking {
        val a = library(1)
        a.insertBook(book("Daqui"))
        val before = a.createBackupSnapshot()
        val bad = before.asCopy().let { it.copy(books = it.books!! + it.books!!) }
        assertTrue(runCatching { a.mergeBackup(bad, true) }.isFailure)
        assertEquals(before, a.createBackupSnapshot())
    }

    @Test fun fullReplacementStillGivesIdentityToOldRecords() = runBlocking {
        val a = library(1)
        a.insertBook(book("Some"))
        a.restoreBackup(BackupPayload(books = listOf(book("Antigo").copy(id = 4)), loans = emptyList()))
        val only = a.createBackupSnapshot().books.single()
        assertEquals("Antigo", only.title)
        assertTrue(only.uid.isNotBlank())
    }

    @Test fun partialCopyListsWhatIsMissingAndCanBeRead() {
        val dir = File(context.cacheDir, "partial_${System.nanoTime()}").apply { mkdirs() }
        val good = File(dir, "ok.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val snapshot = BackupSnapshot(
            listOf(book("Com foto", good.absolutePath).copy(id = 1), book("Sem foto", "$dir/sumiu.jpg").copy(id = 2)),
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()
        )
        assertEquals(listOf("Sem foto"), PortableMediaBackup.missingPhotos(context, snapshot).map { it.name })
        val zip = File(dir, "p.zip")
        val missing = zip.outputStream().use { PortableMediaBackup.write(context, snapshot, it, allowMissing = true) }
        assertEquals(listOf(2), missing.map { it.id })
        val read = PortableMediaBackup.read(context, Uri.fromFile(zip))
        assertEquals(setOf(1), read.bookPhotos.keys)
        assertEquals(1, read.missingPhotos)
        assertEquals(2, read.payload.books!!.size)
        read.stagingDir.deleteRecursively()
        dir.deleteRecursively()
    }

    @Test fun cancellingAnImportNeverDeletesThePersonsFile() {
        val theirs = File(context.filesDir, "minha.edulib.zip").apply { writeText("x") }
        val disguised = File(File(context.cacheDir, "outra").apply { mkdirs() }, "restore_1.zip").apply { writeText("x") }
        val temporary = File.createTempFile("restore_", ".zip", context.cacheDir)
        listOf(theirs, disguised, temporary).forEach { BackupManager.forgetTemporary(context, it) }
        assertEquals(listOf(true, true, false), listOf(theirs, disguised, temporary).map { it.exists() })
        theirs.delete(); disguised.delete()
    }

    @Test fun migration13To15KeepsRecordsAndOpensWithRoom() = runBlocking {
        val name = "migra_${System.nanoTime()}.db"
        val old = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(object : SupportSQLiteOpenHelper.Callback(13) {
                override fun onCreate(db: SupportSQLiteDatabase) = SCHEMA_13.forEach(db::execSQL)
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        )
        old.writableDatabase.apply {
            for (i in 1..2) execSQL(
                "INSERT INTO books (id,title,author,isbn,genre,year,location,totalQuantity,availableQuantity,totalLoans,useFrequency,category,tipoObra,publicoAlvo,pageCount) " +
                    "VALUES ($i,'Livro $i','Autor','','Romance',1900,'A',2,1,1,1,'','Literário','Geral',120)"
            )
            execSQL("INSERT INTO loans (id,bookId,bookTitle,bookAuthor,borrowerName,borrowerClass,loanDate,dueDate,quantity) VALUES (1,1,'Livro 1','Autor','Ana','Aluno - 7A',10,20,1)")
        }
        old.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15).allowMainThreadQueries().build()
        opened += db
        val data = LibraryRepository(db).createBackupSnapshot()
        assertEquals(listOf("Livro 1", "Livro 2"), data.books.map { it.title })
        assertEquals(120, data.books[0].pageCount)
        assertEquals(1, data.books[0].availableQuantity)
        assertNull(data.loans.single().returnDate)
        assertEquals(32, data.books[0].uid.length)
        assertNotEquals(data.books[0].uid, data.books[1].uid)
        assertTrue(data.books.all { it.updatedAt == 0L })
    }

    private companion object {
        /** Tabelas da versão 13, como o Room as criava na 16.11.0. */
        val SCHEMA_13 = listOf(
            "CREATE TABLE books (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, author TEXT NOT NULL, isbn TEXT NOT NULL, genre TEXT NOT NULL, year INTEGER NOT NULL, location TEXT NOT NULL, photoPath TEXT, totalQuantity INTEGER NOT NULL, availableQuantity INTEGER NOT NULL, lastLoanDate INTEGER, totalLoans INTEGER NOT NULL, useFrequency INTEGER NOT NULL, category TEXT NOT NULL, tipoObra TEXT NOT NULL, publicoAlvo TEXT NOT NULL, classificacaoJTA TEXT, textoJustificativa TEXT, posicaoEstanteId INTEGER, pageCount INTEGER)",
            "CREATE TABLE loans (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, bookId INTEGER NOT NULL, bookTitle TEXT NOT NULL, bookAuthor TEXT NOT NULL, borrowerName TEXT NOT NULL, borrowerClass TEXT NOT NULL, loanDate INTEGER NOT NULL, dueDate INTEGER NOT NULL, returnDate INTEGER, quantity INTEGER NOT NULL)",
            "CREATE TABLE configs (`key` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`key`))",
            "CREATE TABLE borrowers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, type TEXT NOT NULL, identifier TEXT NOT NULL, phone TEXT NOT NULL, classRoom TEXT NOT NULL, blockedUntil INTEGER, photoUri TEXT)",
            "CREATE TABLE reservations (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, bookId INTEGER NOT NULL, bookTitle TEXT NOT NULL, borrowerName TEXT NOT NULL, borrowerClass TEXT NOT NULL, requestDate INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'WAITING')",
            "CREATE TABLE shelves (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, mapX REAL, mapZ REAL, rotationDeg REAL NOT NULL, widthM REAL NOT NULL, depthM REAL NOT NULL, heightM REAL NOT NULL, levelCount INTEGER NOT NULL, columnCount INTEGER NOT NULL, layoutSource TEXT NOT NULL)",
            "CREATE TABLE shelf_positions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, shelfId INTEGER NOT NULL, accessibilityLevel INTEGER NOT NULL, coordinate TEXT NOT NULL, FOREIGN KEY(shelfId) REFERENCES shelves(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
            "CREATE INDEX index_shelf_positions_shelfId ON shelf_positions (shelfId)",
            "CREATE TABLE weekly_suggestions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, bookId INTEGER NOT NULL, bookTitle TEXT NOT NULL, bookAuthor TEXT NOT NULL, professorName TEXT NOT NULL, classRoom TEXT NOT NULL, recommendation TEXT NOT NULL, createdAt INTEGER NOT NULL)"
        )
    }
}
