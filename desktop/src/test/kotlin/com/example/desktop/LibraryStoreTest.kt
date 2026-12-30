package com.example.desktop

import com.example.data.BackupFormat
import com.example.data.BackupSnapshot
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.desk.DeskItem
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryStoreTest {
    private val dir: Path = Files.createTempDirectory("educlib-store")
    private var now = 1_000L * DAY_MS
    private fun store() = LibraryStore(dir.resolve("biblioteca.json")) { now }

    @AfterTest
    fun cleanUp() = dir.toFile().deleteRecursively().let { }

    private fun book(total: Int = 2) = BookEntity(title = "Dom Casmurro", author = "Machado de Assis", genre = "Romance", year = 1899, location = "", photoPath = null, totalQuantity = total, availableQuantity = total)

    @Test
    fun lendReturnAndPersistAcrossRestarts() {
        val s = store()
        val bookId = s.saveBook(book())
        val ana = s.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", classRoom = "7º A"))
        s.lend(bookId, ana, 2)
        assertEquals(0, s.data.value.books.single().availableQuantity)
        val loan = s.data.value.loans.single()
        assertEquals("Aluno - 7º A", loan.borrowerClass)
        assertEquals(now + 7 * DAY_MS, loan.dueDate)

        s.returnLoan(loan.id, 1) // devolução parcial
        assertEquals(1, s.data.value.books.single().availableQuantity)
        assertEquals(2, s.data.value.loans.size)

        val reopened = store()
        assertEquals(s.data.value, reopened.data.value)
        // O arquivo de dados é cifrado e, aberto com a chave deste computador, é um backup EducLib válido.
        val bytes = Files.readAllBytes(dir.resolve("biblioteca.json"))
        assertTrue(com.example.data.LocalCrypto.isSealed(bytes))
        assertNull(BackupFormat.validate(BackupFormat.fromJson(reopened.openLocalCopy(bytes))!!))
    }

    @Test
    fun numberOfADeletedBookIsNotReused() {
        val s = store()
        val ana = s.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", classRoom = "7º A"))
        val old = s.saveBook(book().copy(title = "Livro antigo", pageCount = 100))
        s.lend(old, ana); s.returnLoan(s.data.value.loans.single().id)
        s.deleteBook(old)

        val new = s.saveBook(book().copy(title = "Livro novo", pageCount = 500))
        s.lend(new, ana); s.returnLoan(s.data.value.loans.last().id)

        assertTrue(new != old)
        val d = s.data.value
        val history = com.example.tools.buildReadingHistory(d.borrowers.single(), d.loans, d.borrowers, d.books)
        assertEquals(setOf("Livro antigo", "Livro novo"), history.entries.map { it.title }.toSet())
        assertEquals(500, history.entries.single { it.title == "Livro novo" }.pages)
    }

    @Test
    fun newBookDoesNotGetTheCoverOfADeletedOne() {
        val s = store()
        val old = s.saveBook(book())
        s.setCover(old, byteArrayOf(1))
        s.deleteBook(old)
        assertNull(s.covers.find(s.saveBook(book())))
    }

    @Test
    fun theLastCopyGoesToOnlyOneReader() {
        // Como a sincronização e a tela ao mesmo tempo: conferir e gravar têm de ser um passo só.
        val s = store()
        val last = s.saveBook(book(total = 1))
        val readers = (1..8).map { s.saveBorrower(BorrowerEntity(name = "Leitor $it", type = "Aluno", identifier = "$it", classRoom = "7º A")) }
        val start = java.util.concurrent.CountDownLatch(1)
        val lent = java.util.concurrent.atomic.AtomicInteger()
        val threads = readers.map { reader ->
            Thread { start.await(); if (runCatching { s.lend(last, reader) }.isSuccess) lent.incrementAndGet() }.apply { start() }
        }
        start.countDown()
        threads.forEach { it.join() }
        assertEquals(1, lent.get())
        assertEquals(1, s.data.value.loans.size)
        assertEquals(0, s.data.value.books.single().availableQuantity)
    }

    @Test
    fun lateReturnBlocksReaderAndBlockedReaderCannotBorrow() {
        val s = store()
        val bookId = s.saveBook(book())
        val ana = s.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1"))
        s.lend(bookId, ana)
        now += 10 * DAY_MS // 3 dias de atraso
        s.returnLoan(s.data.value.loans.single().id)
        assertEquals(now + 3 * DAY_MS, s.data.value.borrowers.single().blockedUntil)
        assertFailsWith<StoreException> { s.lend(bookId, ana) }
        s.clearBlock(ana)
        s.lend(bookId, ana)
    }

    @Test
    fun cannotDeleteLentBookOrReaderButHistorySurvives() {
        val s = store()
        val bookId = s.saveBook(book())
        val ana = s.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1"))
        s.lend(bookId, ana)
        assertFailsWith<StoreException> { s.deleteBook(bookId) }
        assertFailsWith<StoreException> { s.deleteBorrower(ana) }
        s.returnLoan(s.data.value.loans.single().id)
        s.deleteBook(bookId)
        assertTrue(s.data.value.books.isEmpty())
        assertEquals(1, s.data.value.loans.size)
        assertNull(BackupFormat.validate(BackupFormat.fromJson(s.exportJson())!!))
    }

    @Test
    fun totalCannotDropBelowCopiesOnLoan() {
        val s = store()
        val bookId = s.saveBook(book(total = 3))
        val ana = s.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1"))
        s.lend(bookId, ana, 2)
        assertEquals(3, s.availableFor(bookId, 5))
        assertFailsWith<StoreException> { s.availableFor(bookId, 1) }
    }

    @Test
    fun sameNameIsAllowed_andNothingIsMixed() {
        val s = store()
        val bookId = s.saveBook(book())
        val first = s.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", classRoom = "7º A"))
        assertFailsWith<StoreException> { s.saveBorrower(BorrowerEntity(name = " ana ", type = "Aluno", identifier = "1", classRoom = "7º A")) }
        val second = s.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "2", classRoom = "7º A"))
        s.lend(bookId, first)
        now += 10 * DAY_MS
        s.lend(bookId, second)
        s.returnLoan(s.data.value.loans.first { it.borrowerId == first }.id)
        assertNotNull(s.data.value.borrowers.first { it.id == first }.blockedUntil)
        assertNull(s.data.value.borrowers.first { it.id == second }.blockedUntil)

        // Renomear leva os empréstimos; excluir não entrega o histórico a quem vier depois.
        s.saveBorrower(s.data.value.borrowers.first { it.id == second }.copy(name = "Ana Lima"))
        assertEquals("Ana Lima", s.data.value.loans.first { it.borrowerId == second }.borrowerName)
        assertFailsWith<StoreException> { s.deleteBorrower(second) }
        s.returnLoan(s.data.value.loans.first { it.borrowerId == second }.id)
        s.deleteBorrower(second)
        val third = s.saveBorrower(BorrowerEntity(name = "Caio", type = "Aluno", identifier = "3"))
        assertTrue(third > second)
        assertEquals(s.data.value, store().data.value)
    }

    @Test
    fun deletingShelfDetachesBooks() {
        val s = store()
        val shelf = s.saveShelf(ShelfEntity(name = "Infantil"))
        val pos = s.addPosition(shelf, "Prateleira 2", 3)
        val bookId = s.saveBook(book())
        s.placeBook(bookId, pos)
        s.deleteShelf(shelf)
        assertNull(s.data.value.books.single().posicaoEstanteId)
        assertTrue(s.data.value.positions.isEmpty())
    }

    @Test
    fun arrangingTheRoomSavesEveryShelfAtOnce_andAShelfSpotIsCreatedOnlyOnce() {
        val s = store()
        val a = s.saveShelf(ShelfEntity(name = "Norte", levelCount = 4)); val b = s.saveShelf(ShelfEntity(name = "Sul"))
        s.saveShelves(s.data.value.shelves.map { it.copy(mapX = it.id * 2.0, mapZ = 1.0) })
        assertEquals(listOf(a * 2.0, b * 2.0), store().data.value.shelves.map { it.mapX })
        assertFailsWith<StoreException> { s.saveShelves(listOf(s.data.value.shelves.first().copy(widthM = Double.NaN))) }

        val spot = s.positionFor(a, com.example.map.ShelfCell(3, 1))
        assertEquals(spot, s.positionFor(a, com.example.map.ShelfCell(3, 1)))
        assertEquals("Prateleira 3", s.data.value.positions.single().coordinate)
        assertFailsWith<StoreException> { s.positionFor(99, com.example.map.ShelfCell(1, 1)) }
    }

    @Test
    fun importsAnAndroidBackupAndDropsOrphanPositionLinks() {
        val android = BackupSnapshot(
            books = listOf(book().copy(id = 7, posicaoEstanteId = 99), book().copy(id = 8, title = "Iracema", posicaoEstanteId = 3)),
            loans = emptyList(),
            borrowers = listOf(BorrowerEntity(id = 4, name = "Ana", type = "Aluno", identifier = "1")),
            reservations = emptyList(),
            shelves = listOf(ShelfEntity(id = 2, name = "A", mapX = 1.0, mapZ = 2.0, layoutSource = "ar")),
            shelfPositions = listOf(ShelfPositionEntity(id = 3, shelfId = 2, accessibilityLevel = 3, coordinate = "Prateleira 1")),
            weeklySuggestions = emptyList()
        )
        val payload = BackupFormat.fromJson(BackupFormat.toJson(android))!!
        val s = store()
        s.saveBook(book()) // dados atuais serão substituídos
        s.importBackup(payload)
        val books = s.data.value.books.associateBy { it.id }
        assertEquals(setOf(7, 8), books.keys)
        assertNull(books.getValue(7).posicaoEstanteId)
        assertEquals(3, books.getValue(8).posicaoEstanteId)
        assertEquals("ar", s.data.value.shelves.single().layoutSource)
        // Novos registros continuam a numeração do backup.
        assertEquals(9, s.saveBook(book()))
    }

    @Test
    fun nonFiniteShelfMeasurementIsRefusedSoExportKeepsWorking() {
        val s = store()
        val id = s.saveShelf(ShelfEntity(name = "A"))
        assertFailsWith<StoreException> { s.saveShelf(s.data.value.shelves.single().copy(rotationDeg = Double.POSITIVE_INFINITY)) }
        assertEquals(0.0, s.data.value.shelves.single { it.id == id }.rotationDeg)
        assertNotNull(BackupFormat.fromJson(s.exportJson()))
    }

    @Test
    fun corruptDataFileIsReportedNotSilentlyReset() {
        Files.writeString(dir.resolve("biblioteca.json"), "{ isto não é json")
        val error = assertFailsWith<StoreException> { store() }
        assertNotNull(error.message)
        // O conteúdo fica como estava, só que cifrado.
        val key = LocalKeyStore.forThisComputer(dir).read()!!
        assertEquals("{ isto não é json", com.example.data.LocalCrypto.open(key, Files.readAllBytes(dir.resolve("biblioteca.json"))).toString(Charsets.UTF_8))
    }

    @Test
    fun severalBooksGoTogetherOrNotAtAll() {
        val s = store()
        val a = s.saveBook(book()); val b = s.saveBook(book(1).copy(title = "Iracema")); val c = s.saveBook(book(1).copy(title = "Sagarana"))
        val ana = s.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", classRoom = "7º A"))
        val rui = s.saveBorrower(BorrowerEntity(name = "Rui", type = "Professor", identifier = "História"))
        s.lend(c, rui)
        val before = s.data.value
        assertFailsWith<StoreException> { s.lendAll(listOf(DeskItem(a), DeskItem(b), DeskItem(c)), ana) }
        assertEquals(before, s.data.value)

        s.lendAll(listOf(DeskItem(a), DeskItem(b)), ana)
        val mine = s.data.value.loans.filter { it.borrowerName == "Ana" }.map { it.id }
        assertEquals(2, mine.toSet().size)
        assertEquals(listOf(1, 0, 0), listOf(a, b, c).map { id -> s.data.value.books.first { it.id == id }.availableQuantity })

        assertFailsWith<StoreException> { s.returnAll(mine + 999) }
        assertEquals(3, s.data.value.loans.count { it.returnDate == null })
        s.returnAll(mine)
        assertEquals(1, s.data.value.loans.count { it.returnDate == null })
        assertEquals(s.data.value, store().data.value)
    }

    @Test
    fun undoRestoresEverything_butNotOverNewerChanges() {
        val s = store()
        val a = s.saveBook(book()); val b = s.saveBook(book().copy(title = "Iracema"))
        val ana = s.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", classRoom = "8º A"))
        s.lend(a, ana)
        now += 20 * DAY_MS
        val before = s.data.value
        val step = s.undoable("devolvido") { s.returnLoan(before.loans.single().id) }!!
        assertNotNull(s.data.value.borrowers.single().blockedUntil)
        assertTrue(s.undo(step))
        assertEquals(before, s.data.value)

        val gone = s.undoable("excluído") { s.deleteBook(b) }!!
        s.saveBook(book().copy(title = "Outro"))
        assertEquals(false, s.undo(gone))
        assertNull(s.undoable("nada") {})
    }

    @Test
    fun limitSurvivesRestart_andStopsTheExtraBook() {
        val s = store()
        val a = s.saveBook(book()); val b = s.saveBook(book().copy(title = "Iracema"))
        val ana = s.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1"))
        s.setLoanDays(7, 15, 1)
        val again = store()
        assertEquals(1, again.studentLimit)
        again.lend(a, ana)
        assertFailsWith<StoreException> { again.lend(b, ana) }
    }
}
