package com.example.desktop

import com.example.data.BookEntity
import com.example.data.DAY_MS
import com.example.data.LocalCrypto
import com.example.sync.SyncNetwork
import com.example.sync.SyncResult
import com.example.sync.SyncServer
import com.example.sync.SyncSession
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
}
