package com.example.desktop

import com.example.data.BackupFormat
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.LocalCrypto
import com.example.sync.InventorySync
import com.example.sync.SyncNetwork
import com.example.sync.SyncPrompt
import com.example.sync.SyncResult
import com.example.sync.SyncServer
import com.example.sync.SyncSession
import com.example.tools.Inventory
import com.example.tools.InventoryState
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sincronização de dois computadores de teste, como se um deles fosse o celular. */
class SyncStoreTest {
    private val dirA: Path = Files.createTempDirectory("educlib-sync-a")
    private val dirB: Path = Files.createTempDirectory("educlib-sync-b")
    private val now = 1_000L * DAY_MS

    @AfterTest
    fun cleanUp() {
        dirA.toFile().deleteRecursively()
        dirB.toFile().deleteRecursively()
    }

    private fun book(title: String) = BookEntity(
        title = title, author = "Autor", genre = "Romance", year = 1899, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1
    )

    @Test
    fun pairedStoresEndWithTheSameBooksAndKeepThePairingCiphered() {
        val computer = LibraryStore(dirA.resolve("biblioteca.json")) { now }
        val phone = LibraryStore(dirB.resolve("biblioteca.json")) { now }
        computer.saveBook(book("Do computador"))
        phone.saveBook(book("Do celular"))
        val done = LinkedBlockingQueue<Any>()
        SyncServer(
            SyncSession(computer.syncState, "Computador", computer.syncLibrary), "Computador", allowPairing = { true }, prompt = { _, _ -> true },
            onResult = { done.add(it) }, onError = { done.add(it) }, preferredPort = 0, discoveryPort = 0
        ).use { server ->
            SyncNetwork.sync("127.0.0.1", server.port, SyncSession(phone.syncState, "Celular", phone.syncLibrary)) { _, _ -> true }
            assertTrue(done.poll(10, TimeUnit.SECONDS) is SyncResult)
        }
        val titles = setOf("Do computador", "Do celular")
        assertEquals(titles, computer.data.value.books.map { it.title }.toSet())
        assertEquals(titles, phone.data.value.books.map { it.title }.toSet())

        val file = dirA.resolve("sincronizacao.dat")
        assertTrue(LocalCrypto.isSealed(Files.readAllBytes(file)))
        assertFalse(Files.readAllBytes(file).toString(Charsets.ISO_8859_1).contains("educlib-sync"))
        // Abrir de novo lê o mesmo pareamento.
        val reopened = LibraryStore(dirA.resolve("biblioteca.json")) { now }
        assertEquals(listOf("Celular"), reopened.syncState.load().peers.map { it.name })
    }

    private fun open(dir: Path) = LibraryStore(dir.resolve("biblioteca.json")) { ++time }
    private var time = now

    private fun sync(phone: LibraryStore, computer: LibraryStore, allowRemoval: Boolean = false): SyncResult {
        val done = LinkedBlockingQueue<Any>()
        val prompt = object : SyncPrompt {
            override fun confirmPairing(peerName: String, code: String) = true
            override fun confirmRemoval(peerName: String, what: String) = allowRemoval
        }
        return SyncServer(
            SyncSession(computer.syncState, "Computador", computer.syncLibrary), "Computador", allowPairing = { true }, prompt = prompt,
            onResult = { done.add(it) }, onError = { done.add(it) }, preferredPort = 0, discoveryPort = 0
        ).use { server ->
            SyncNetwork.sync("127.0.0.1", server.port, SyncSession(phone.syncState, "Celular", phone.syncLibrary), prompt)
                .also { assertTrue(done.poll(10, TimeUnit.SECONDS) is SyncResult) }
        }
    }

    private fun LibraryStore.titles() = data.value.books.map { it.title }.toSet()
    private fun LibraryStore.idOf(title: String) = data.value.books.first { it.title == title }.id

    @Test
    fun deletionsTravelAndSurviveReopeningTheProgram() {
        val phone = open(dirB)
        listOf("Um", "Dois", "Três").forEach { phone.saveBook(book(it)) }
        val ana = phone.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", classRoom = "7A"))
        sync(phone, open(dirA))
        phone.deleteBook(phone.idOf("Dois"))
        phone.deleteBorrower(ana)
        // Fechou e abriu os dois programas: a base está no arquivo de dados.
        val computer = open(dirA)
        val result = sync(open(dirB), computer)
        assertEquals(2, result.thereRemoved)
        assertEquals(setOf("Um", "Três"), computer.titles())
        assertTrue(computer.data.value.borrowers.isEmpty())
        assertEquals(setOf("Um", "Três"), open(dirA).titles())
    }

    @Test
    fun goingBackToTheBakFileOrLosingTheFileDeletesNothingOnThePhone() {
        val phone = open(dirB)
        phone.saveBook(book("Antigo"))
        var computer = open(dirA)
        sync(phone, computer)
        val old = Files.readAllBytes(dirA.resolve("biblioteca.json"))
        (1..5).forEach { phone.saveBook(book("Novo $it")) }
        sync(phone, computer)
        assertEquals(6, computer.titles().size)

        // O arquivo principal se perdeu e alguém voltou ao anterior, sem os cinco livros novos.
        Files.write(dirA.resolve("biblioteca.json"), old)
        computer = open(dirA)
        assertEquals(setOf("Antigo"), computer.titles())
        assertEquals(0, sync(phone, computer).removedHere)
        assertEquals(6, phone.titles().size)
        assertEquals(6, computer.titles().size)

        // Sem arquivo nenhum.
        Files.delete(dirA.resolve("biblioteca.json"))
        computer = open(dirA)
        assertEquals(0, sync(phone, computer, allowRemoval = true).removedHere)
        assertEquals(6, phone.titles().size)
        assertEquals(6, computer.titles().size)
    }

    @Test
    fun replacingTheDataWithACopyDeletesNothingOnThePhone() {
        val phone = open(dirB)
        val computer = open(dirA)
        phone.saveBook(book("Um"))
        val copy = BackupFormat.fromJson(phone.exportJson())!!
        phone.saveBook(book("Dois"))
        sync(phone, computer)
        computer.importBackup(copy)
        sync(phone, computer, allowRemoval = true)
        assertEquals(setOf("Um", "Dois"), phone.titles())
        assertEquals(setOf("Um", "Dois"), computer.titles())
    }

    @Test
    fun photosTravelAndFollowTheRecord() {
        val phone = open(dirB)
        val computer = open(dirA)
        phone.saveBook(book("Um"))
        val dois = phone.saveBook(book("Dois"))
        val ana = phone.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", classRoom = "7A"))
        phone.setCover(dois, byteArrayOf(1, 2, 3))
        phone.readerPhotos.save(ana, byteArrayOf(4, 5))
        computer.saveBook(book("Outro")) // para os números não coincidirem
        computer.saveBook(book("Mais um"))
        assertEquals(2, sync(phone, computer).photos!!.sent)
        assertContentEquals(byteArrayOf(1, 2, 3), Files.readAllBytes(computer.covers.file(computer.idOf("Dois"))))
        assertContentEquals(byteArrayOf(4, 5), computer.readerPhotos.read(computer.data.value.borrowers.single().id))

        // Capa trocada no computador, que não mexe na data do registro.
        computer.setCover(computer.idOf("Dois"), byteArrayOf(9))
        assertEquals(1, sync(phone, computer).photos!!.received)
        assertContentEquals(byteArrayOf(9), Files.readAllBytes(phone.covers.file(dois)))

        // Capa tirada no computador: sai do celular e não volta, mesmo reabrindo.
        computer.setCover(computer.idOf("Dois"), null)
        assertEquals(1, sync(phone, open(dirA)).photos!!.removedHere)
        assertNull(phone.covers.find(dois))

        // A pasta de fotos do computador se perdeu: a foto volta do celular em vez de sumir dos dois.
        val again = open(dirA)
        again.readerPhotos.ids().forEach(again.readerPhotos::remove)
        sync(phone, again)
        assertEquals(1, again.readerPhotos.ids().size)

        // Leitor apagado no celular: a foto dele sai do computador.
        phone.deleteBorrower(ana)
        sync(phone, again)
        assertTrue(again.readerPhotos.ids().isEmpty())
    }

    @Test
    fun theInventoryTravels_isEncrypted_andSurvivesReopening() {
        val phone = open(dirB)
        val computer = open(dirA)
        phone.saveBook(book("Um"))
        phone.saveBook(book("Dois"))
        fun LibraryStore.count(title: String, found: Int) = data.value.let { d ->
            val book = d.books.first { it.title == title }
            setInventory(d.inventory, Inventory(d.inventory!!, d.books, d.shelves, d.positions).setCount(book, found))
        }
        fun LibraryStore.counted() = data.value.let { d -> d.books.associate { it.title to d.inventory!!.counts[it.uid]?.found } }
        phone.setInventory(null, InventoryState(startedAt = 5))
        phone.count("Um", 1)
        assertEquals(InventorySync.SHARED, sync(phone, computer).inventory)
        computer.count("Dois", 1)
        sync(phone, open(dirA))
        assertEquals(mapOf("Um" to 1, "Dois" to 1), phone.counted())
        assertEquals(phone.counted(), open(dirA).counted())
        assertTrue(LocalCrypto.isSealed(Files.readAllBytes(dirA.resolve("inventario.dat"))))
        // Vai na cópia, e o arquivo de dados, regravado a cada empréstimo, não o repete.
        assertEquals(2, BackupFormat.fromJson(phone.exportJson())!!.inventoryState()!!.counts.size)
        assertNull(BackupFormat.fromJson(phone.openLocalCopy(Files.readAllBytes(dirB.resolve("biblioteca.json"))))!!.inventory)
        // Trocar tudo por uma cópia sem inventário não descarta o daqui; por uma com inventário, vale o dela.
        val copy = BackupFormat.fromJson(phone.exportJson())!!
        phone.count("Um", 2)
        phone.importBackup(copy.copy(inventory = null))
        assertEquals(2, phone.counted()["Um"])
        phone.importBackup(copy)
        assertEquals(1, open(dirB).counted()["Um"])
        // Descartado aqui, sai do outro lado também e não volta ao abrir de novo.
        sync(phone, open(dirA))
        phone.setInventory(phone.data.value.inventory, null)
        sync(phone, open(dirA))
        assertNull(open(dirA).data.value.inventory)
        assertNull(open(dirB).data.value.inventory)
        // Um arquivo estragado não impede de abrir a biblioteca.
        Files.write(dirB.resolve("inventario.dat"), byteArrayOf(1, 2, 3))
        assertEquals(setOf("Um", "Dois"), open(dirB).titles())
    }

    @Test
    fun aBookWhoseCoverWasJustChangedHereIsNotDeletedByThePhone() {
        val phone = open(dirB)
        val computer = open(dirA)
        phone.saveBook(book("Um"))
        phone.saveBook(book("Dois"))
        sync(phone, computer)
        computer.setCover(computer.idOf("Um"), byteArrayOf(9))
        computer.setCover(computer.idOf("Dois"), null) // nada mudou: salvar sem capa não conta como edição
        phone.deleteBook(phone.idOf("Um"))
        phone.deleteBook(phone.idOf("Dois"))
        assertEquals(1, sync(phone, computer).kept)
        assertEquals(setOf("Um"), phone.titles())
        assertEquals(setOf("Um"), computer.titles())
        assertContentEquals(byteArrayOf(9), Files.readAllBytes(phone.covers.file(phone.idOf("Um"))))
    }

    @Test
    fun whatIsRememberedStaysOutOfExportedCopiesAndIsForgottenWithThePhone() {
        val phone = open(dirB)
        val computer = open(dirA)
        phone.saveBook(book("Um"))
        val plain = open(dirA).exportJson().length
        sync(phone, computer)
        assertFalse(computer.exportJson().contains("sincronizacao"))
        assertTrue(plain < computer.exportJson().length)
        // O arquivo de dados continua sendo uma cópia que as versões anteriores abrem.
        val file = computer.openLocalCopy(Files.readAllBytes(dirA.resolve("biblioteca.json")))
        assertTrue(file.contains("\"sincronizacao\""))
        assertEquals(listOf("Um"), BackupFormat.fromJson(file)!!.books!!.map { it.title })
        assertFalse(Files.readAllBytes(dirA.resolve("biblioteca.json")).toString(Charsets.ISO_8859_1).contains("sincronizacao"))

        val peer = computer.syncState.load().peers.single()
        assertFalse(computer.syncLibrary.read(peer.fingerprint).base.isEmpty)
        computer.syncState.save(computer.syncState.load().withoutPeer(peer.fingerprint))
        assertTrue(open(dirA).syncLibrary.read(peer.fingerprint).base.isEmpty)
    }

    @Test
    fun undoingADeletionAfterTheSyncBringsTheBookBackOnBothSides() {
        val phone = open(dirB)
        val computer = open(dirA)
        phone.saveBook(book("Um"))
        sync(phone, computer)
        val step = phone.undoable("Excluído") { phone.deleteBook(phone.idOf("Um")) }!!
        sync(phone, computer)
        assertTrue(computer.titles().isEmpty())
        assertTrue(phone.undo(step))
        sync(phone, computer)
        assertEquals(setOf("Um"), computer.titles())
        assertEquals(setOf("Um"), phone.titles())
    }
}
