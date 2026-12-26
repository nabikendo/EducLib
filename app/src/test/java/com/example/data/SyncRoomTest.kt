package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.sync.InventorySync
import com.example.sync.MemoryLibrary
import com.example.sync.MemoryState
import com.example.sync.PhoneLibrary
import com.example.sync.Seen
import com.example.sync.SyncBase
import com.example.sync.SyncKey
import com.example.sync.SyncKind
import com.example.sync.SyncPrompt
import com.example.sync.SyncResult
import com.example.sync.SyncSession
import com.example.sync.SyncWrite
import com.example.sync.connect
import com.example.tools.BookCount
import com.example.tools.ClassMove
import com.example.tools.InventoryState
import com.example.tools.UndoStep
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A sincronização completa com o banco e as fotos do Android de um lado e um computador em memória do outro. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncRoomTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private var time = 1_000_000L
    private lateinit var db: AppDatabase
    private lateinit var phone: LibraryRepository
    private lateinit var files: File
    private val vault = PhotoVault { ByteArray(32) { it.toByte() } }
    private val phoneState = MemoryState()
    private val pcState = MemoryState()
    private val pc = MemoryLibrary(BackupSnapshot(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())) { time }

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        phone = LibraryRepository(db) { ++time }
        files = File(context.filesDir, "sync_${System.nanoTime()}").apply { mkdirs() }
    }

    @After fun close() {
        db.close()
        files.deleteRecursively()
    }

    private fun sync(): SyncResult {
        time += 1000
        val yes = object : SyncPrompt {
            override fun confirmPairing(peerName: String, code: String) = true
            override fun confirmRemoval(peerName: String, what: String) = true
        }
        val run = connect(
            { i, o -> SyncSession(phoneState, "Celular", PhoneLibrary(phone, files, vault), { time }).asClient(i, o, yes) },
            { i, o -> SyncSession(pcState, "Computador", pc, { time }).asServer(i, o, true, yes) }
        )
        run.computer.getOrThrow()
        return run.phone.getOrThrow().also { assertNull(it.photoProblem) }
    }

    private val peer get() = phoneState.state!!.peers.single().fingerprint
    private fun data() = runBlocking { phone.createBackupSnapshot() }
    private fun book(title: String, photo: String? = null) = BookEntity(
        title = title, author = "Autor", genre = "Romance", year = 1900, location = "A", photoPath = photo, totalQuantity = 2, availableQuantity = 2
    )
    private fun photo(vararg bytes: Byte) = File(files, "foto_${System.nanoTime()}.jpg").apply { writeBytes(bytes) }

    @Test fun deletionsLeaveAndArriveInTheDatabase() = runBlocking {
        val shelf = phone.insertShelf(ShelfEntity(name = "Infantil")).toInt()
        val place = phone.insertPosition(ShelfPositionEntity(shelfId = shelf, accessibilityLevel = 1, coordinate = "P1")).toInt()
        phone.insertBook(book("Um").copy(posicaoEstanteId = place))
        phone.insertBook(book("Dois"))
        phone.insertBook(book("Três"))
        phone.insertBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", classRoom = "7A"))
        sync()
        assertEquals(3, pc.data.books.size)

        // O celular apaga a estante (as posições vão em cascata) e um livro; o computador apaga outro livro e a leitora.
        phone.deleteShelf(data().shelves.single())
        assertNull(phone.deleteBook(data().books.first { it.title == "Dois" }))
        pc.data = pc.data.copy(books = pc.data.books.filter { it.title != "Três" }, borrowers = emptyList())
        val result = sync()
        assertEquals(2, result.removedHere)
        assertEquals(3, result.thereRemoved)
        assertEquals(listOf("Um"), data().books.map { it.title })
        assertEquals(listOf("Um"), pc.data.books.map { it.title })
        assertNull(pc.data.books.single().posicaoEstanteId)
        assertTrue(data().borrowers.isEmpty() && pc.data.shelves.isEmpty() && pc.data.shelfPositions.isEmpty())
        assertTrue(sync().here.changesNothing)
    }

    @Test fun aBookLentHereSurvivesTheDeletionThere() = runBlocking {
        phone.insertBook(book("Um"))
        phone.insertBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", classRoom = "7A"))
        sync()
        val ana = data().borrowers.single()
        assertNull(phone.lendAll(listOf(com.example.desk.DeskItem(data().books.single().id)), ana.id))
        pc.data = pc.data.copy(books = emptyList(), borrowers = emptyList())
        assertEquals(2, sync().kept)
        assertEquals("Um", data().books.single().title)
        assertEquals(ana, data().borrowers.single())
        assertEquals(1, pc.data.books.single().availableQuantity)
        assertEquals(pc.data.borrowers.single().id, pc.data.loans.single().borrowerId)
    }

    @Test fun theNewSchoolYearIsNotUndoneByTheComputer() = runBlocking {
        phone.insertBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", classRoom = "9A"))
        phone.insertBorrower(BorrowerEntity(name = "Bia", type = "Aluno", identifier = "2", classRoom = "8A"))
        sync()
        phone.turnYear(listOf(ClassMove("8A", 1, "9A"), ClassMove("9A", 1, null)))
        sync()
        assertEquals(listOf("Bia" to "9A"), pc.data.borrowers.map { it.name to it.classRoom })
        assertEquals(listOf("Bia"), data().borrowers.map { it.name })
    }

    @Test fun undoingADeletionAfterTheSyncBringsItBack() = runBlocking {
        phone.insertBook(book("Um"))
        sync()
        val before = data()
        assertNull(phone.deleteBook(before.books.single()))
        val step = UndoStep("", before, data())
        sync()
        assertTrue(pc.data.books.isEmpty())
        assertTrue(phone.undo(step))
        sync()
        assertEquals(listOf("Um"), pc.data.books.map { it.title })
        assertEquals(listOf("Um"), data().books.map { it.title })
    }

    @Test fun replacingEverythingWithACopyDeletesNothingOnTheComputer() = runBlocking {
        phone.insertBook(book("Um"))
        val copy = BackupFormat.fromJson(BackupFormat.toJson(data(), 1))!!
        phone.insertBook(book("Dois"))
        sync()
        assertFalse(phone.syncView(peer).base.isEmpty)
        phone.restoreBackup(copy)
        assertTrue(phone.syncView(peer).base.isEmpty)
        sync()
        assertEquals(setOf("Um", "Dois"), pc.data.books.map { it.title }.toSet())
        assertEquals(setOf("Um", "Dois"), data().books.map { it.title }.toSet())
    }

    @Test fun photosArriveChangeAndLeaveWithTheirFiles() = runBlocking {
        phone.insertBook(book("Um", photo(1, 2).absolutePath))
        phone.insertBook(book("Dois"))
        phone.insertBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", photoUri = photo(3).absolutePath))
        phone.insertBorrower(BorrowerEntity(name = "Bia", type = "Aluno", identifier = "2", photoUri = "avatar:azul"))
        fun key(title: String) = SyncKey(SyncKind.BOOK, data().books.first { it.title == title }.uid)
        val ana = SyncKey(SyncKind.READER, data().borrowers.first { it.name == "Ana" }.uid)
        assertEquals(2, sync().photos!!.sent)
        assertArrayEquals(byteArrayOf(1, 2), pc.photos[key("Um")])
        assertEquals("avatar:azul", pc.data.borrowers.first { it.name == "Bia" }.photoUri)

        val stamps = data().books.associate { it.uid to it.updatedAt }
        val old = File(data().books.first { it.title == "Um" }.photoPath!!)
        pc.photos[key("Um")] = byteArrayOf(9)
        pc.photos[key("Dois")] = byteArrayOf(8)
        assertEquals(2, sync().photos!!.received)
        val now = File(data().books.first { it.title == "Um" }.photoPath!!)
        assertArrayEquals(byteArrayOf(9), now.readBytes())
        assertArrayEquals(byteArrayOf(8), File(data().books.first { it.title == "Dois" }.photoPath!!).readBytes())
        assertFalse(old.exists())
        // Receber uma foto não conta como edição do livro.
        assertEquals(stamps, data().books.associate { it.uid to it.updatedAt })

        // A foto da Ana é tirada aqui e sai do computador; a leitora apagada lá leva o arquivo daqui.
        val face = File(data().borrowers.first { it.name == "Ana" }.photoUri!!)
        phone.updateBorrower(data().borrowers.first { it.name == "Ana" }.copy(photoUri = null))
        assertEquals(1, sync().photos!!.removedThere)
        assertFalse(ana in pc.photos)
        phone.updateBorrower(data().borrowers.first { it.name == "Ana" }.copy(photoUri = face.absolutePath))
        sync()
        assertTrue(ana in pc.photos)
        pc.data = pc.data.copy(borrowers = pc.data.borrowers.filter { it.name != "Ana" })
        sync()
        assertFalse(face.exists())
        assertTrue(now.exists())
    }

    @Test fun readerPhotosTravelReadableAndStayEncryptedHere() = runBlocking {
        phone.insertBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", photoUri = File(files, "ana.jpg").also { vault.save(it, byteArrayOf(3)) }.absolutePath))
        phone.insertBorrower(BorrowerEntity(name = "Bia", type = "Aluno", identifier = "2"))
        fun key(name: String) = SyncKey(SyncKind.READER, data().borrowers.first { it.name == name }.uid)
        assertEquals(1, sync().photos!!.sent)
        assertArrayEquals(byteArrayOf(3), pc.photos[key("Ana")])

        pc.photos[key("Bia")] = byteArrayOf(8)
        assertEquals(1, sync().photos!!.received)
        val stored = File(data().borrowers.first { it.name == "Bia" }.photoUri!!)
        assertTrue(LocalCrypto.isSealed(stored.readBytes()))
        assertArrayEquals(byteArrayOf(8), vault.read(stored))
        // Cifrada, ela continua sendo a mesma foto: nada vai nem volta de novo.
        val again = sync().photos!!
        assertEquals(0, again.sent + again.received)

        // Danificada aqui, ela volta do computador, onde está boa.
        stored.writeBytes(stored.readBytes().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() })
        assertEquals(1, sync().photos!!.received)
        assertArrayEquals(byteArrayOf(8), vault.read(File(data().borrowers.first { it.name == "Bia" }.photoUri!!)))
    }

    @Test fun theInventoryIsCountedOnBothSides() = runBlocking {
        phone.insertBook(book("Um"))
        phone.insertBook(book("Dois"))
        sync()
        fun uid(title: String) = data().books.first { it.title == title }.uid
        phone.setInventory(null, InventoryState(startedAt = 10, here = "estante1", counts = mapOf(uid("Um") to BookCount(1, 2))))
        assertEquals(InventorySync.SHARED, sync().inventory)
        // O lugar onde a pessoa está é só deste aparelho.
        assertNull(pc.data.inventory!!.here)
        assertEquals("estante1", phone.inventory()!!.here)

        pc.data = pc.data.copy(inventory = pc.data.inventory!!.copy(counts = pc.data.inventory!!.counts + (uid("Dois") to BookCount(2, 2))))
        phone.setInventory(phone.inventory(), phone.inventory()!!.copy(counts = mapOf(uid("Um") to BookCount(2, 2))))
        sync()
        val both = mapOf(uid("Um") to BookCount(2, 2), uid("Dois") to BookCount(2, 2))
        assertEquals(both, phone.inventory()!!.counts)
        assertEquals(both, pc.data.inventory!!.counts)

        // Descartado no celular, sai do computador também.
        phone.setInventory(phone.inventory(), null)
        sync()
        assertNull(pc.data.inventory)
        assertNull(phone.inventory())
    }

    @Test fun aMissingFileIsRestoredAndAPathOutsideTheAppIsNeverRead() = runBlocking {
        val file = photo(1)
        val outside = File(context.cacheDir, "fora.jpg").apply { writeBytes(byteArrayOf(7)) }
        phone.insertBook(book("Um", file.absolutePath))
        phone.insertBook(book("Fora", outside.absolutePath))
        assertEquals(1, sync().photos!!.sent)
        file.delete()
        assertEquals(1, sync().photos!!.received)
        assertArrayEquals(byteArrayOf(1), File(data().books.first { it.title == "Um" }.photoPath!!).readBytes())
        assertTrue(outside.exists())
        outside.delete()
        Unit
    }

    @Test fun aBaseBiggerThanADatabaseRowIsSavedInParts() = runBlocking {
        val big = SyncBase((1..70_000).associate { SyncKey(SyncKind.LOAN, "%032x".format(it)) to Seen(1_766_000_000_000 + it) })
        assertTrue(big.encode().length > 2 * 1024 * 1024)
        phone.syncUpdate("aa11") { SyncWrite(it.data, big, Unit) }
        assertEquals(big.records, phone.syncView("aa11").base.records)
        // Uma base menor não deixa pedaços da anterior.
        val small = SyncBase(mapOf(SyncKey(SyncKind.BOOK, "x") to Seen(1)))
        phone.syncUpdate("aa11") { SyncWrite(it.data, small, Unit) }
        assertEquals(small.records, phone.syncView("aa11").base.records)
        phone.forgetSyncBase("aa11")
        assertTrue(phone.syncView("aa11").base.isEmpty)
    }
}
