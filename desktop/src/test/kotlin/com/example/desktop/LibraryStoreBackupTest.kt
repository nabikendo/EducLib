package com.example.desktop

import com.example.data.BackupFormat
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.RENEWAL_DAYS
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Cobertura adicional do desktop (plano, seção "Testes JVM"):
 * round-trip do backup JSON v2 e regras de renovação.
 */
class LibraryStoreBackupTest {
    private val dirA: Path = Files.createTempDirectory("educlib-a")
    private val dirB: Path = Files.createTempDirectory("educlib-b")
    private val now = 1_000L * DAY_MS

    @AfterTest
    fun cleanUp() {
        dirA.toFile().deleteRecursively()
        dirB.toFile().deleteRecursively()
    }

    private fun storeA() = LibraryStore(dirA.resolve("biblioteca.json")) { now }
    private fun storeB() = LibraryStore(dirB.resolve("biblioteca.json")) { now }

    private fun book(title: String, total: Int = 2) = BookEntity(
        title = title, author = "Autor", genre = "Romance", year = 1899, location = "",
        photoPath = null, totalQuantity = total, availableQuantity = total
    )

    @Test
    fun renewalExtendsDueDateOnlyForOpenLoans() {
        val s = storeA()
        val bookId = s.saveBook(book("Dom Casmurro"))
        val ana = s.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1"))
        s.lend(bookId, ana)
        val loan = s.data.value.loans.single()

        s.renewLoan(loan.id)
        assertEquals(loan.dueDate + RENEWAL_DAYS * DAY_MS, s.data.value.loans.single().dueDate)

        s.returnLoan(loan.id)
        assertFailsWith<StoreException> { s.renewLoan(loan.id) }
    }

    @Test
    fun backupV2RoundTripRestoresEveryCollection() {
        val source = storeA()
        val shelfId = source.saveShelf(ShelfEntity(name = "Infantil"))
        val positionId = source.addPosition(shelfId, "Prateleira 2", 3)
        val bookId = source.saveBook(book("Dom Casmurro", total = 3))
        source.placeBook(bookId, positionId)
        val ana = source.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", classRoom = "7º A"))
        source.lend(bookId, ana, 2)
        source.returnLoan(source.data.value.loans.single().id, 1)

        val json = source.exportJson()
        assertNull(BackupFormat.validate(BackupFormat.fromJson(json)!!))

        val restored = storeB()
        restored.importBackup(BackupFormat.fromJson(json)!!)

        assertEquals(source.data.value.books, restored.data.value.books)
        assertEquals(source.data.value.loans, restored.data.value.loans)
        assertEquals(source.data.value.borrowers, restored.data.value.borrowers)
        assertEquals(source.data.value.shelves, restored.data.value.shelves)
        assertEquals(source.data.value.positions, restored.data.value.positions)
    }

    @Test
    fun importDropsPositionLinksThatNoLongerExist() {
        val source = storeA()
        val bookId = source.saveBook(book("Livro"))
        val shelfId = source.saveShelf(ShelfEntity(name = "Estante"))
        val positionId = source.addPosition(shelfId, "A1", 1)
        source.placeBook(bookId, positionId)
        source.deletePosition(positionId)

        val json = source.exportJson()
        val restored = storeB()
        restored.importBackup(BackupFormat.fromJson(json)!!)

        assertTrue(restored.data.value.books.all { it.posicaoEstanteId == null })
    }

    @Test
    fun mergeKeepsWhatIsHereAndUsesTheNewestEdit() {
        val a = storeA()
        val id = a.saveBook(book("Comum"))
        a.saveBook(book("Só no A"))
        val b = storeB()
        b.saveBook(book("Só no B"))
        b.mergeBackup(BackupFormat.fromJson(a.exportJson())!!, preferIncoming = false)
        assertEquals(setOf("Comum", "Só no A", "Só no B"), b.data.value.books.map { it.title }.toSet())

        val later = LibraryStore(dirA.resolve("biblioteca.json")) { now + 1 }
        later.saveBook(later.data.value.books.first { it.id == id }.copy(location = "Sala 2"))
        b.mergeBackup(BackupFormat.fromJson(later.exportJson())!!, preferIncoming = false)
        assertEquals("Sala 2", b.data.value.books.first { it.title == "Comum" }.location)
        assertTrue(b.previewMerge(BackupFormat.fromJson(later.exportJson())!!).changesNothing)
    }

    @Test
    fun fileFromAnOlderVersionGetsIdentifiersThatDoNotChange() {
        val file = dirA.resolve("biblioteca.json")
        Files.writeString(file, """{"formatVersion":2,"books":[{"id":1,"title":"L","author":"A","isbn":"","genre":"G","year":1,"location":"","totalQuantity":1,"availableQuantity":1}],"loans":[],"borrowers":[],"reservations":[],"shelves":[],"shelfPositions":[],"weeklySuggestions":[]}""")
        val uid = storeA().data.value.books.single().uid
        assertTrue(uid.isNotBlank())
        assertEquals(uid, storeA().data.value.books.single().uid)
    }
}
