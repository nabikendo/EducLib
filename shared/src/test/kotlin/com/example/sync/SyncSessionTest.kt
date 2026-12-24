package com.example.sync

import com.example.data.BackupFormat
import com.example.data.BackupMerge
import com.example.data.BackupPayload
import com.example.data.BackupSnapshot
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.MergeReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class SyncSessionTest {
    /** Biblioteca em memória que junta como o celular e o computador juntam. */
    private class Memory(var data: BackupSnapshot, private val now: Long = 9_000) : SyncLibrary {
        override fun exportJson() = BackupFormat.toJson(data, createdAt = now)
        override fun merge(payload: BackupPayload, preferIncoming: Boolean): MergeReport =
            BackupMerge.merge(data, payload, preferIncoming, now).also { data = it.snapshot }.report
    }

    private class Saved(var state: SyncState? = null) : SyncStateStore {
        var saves = 0
        override fun load() = state ?: SyncState.create().also { state = it }
        override fun save(state: SyncState) { this.state = state; saves++ }
    }

    private fun book(id: Int, title: String, uid: String, at: Long = 10) =
        BookEntity(id = id, title = title, author = "Autor", genre = "Romance", year = 1900, location = "A", photoPath = null,
            totalQuantity = 2, availableQuantity = 2, uid = uid, updatedAt = at)
    private fun reader(id: Int, name: String, uid: String) =
        BorrowerEntity(id = id, name = name, type = "Aluno", identifier = "", phone = "", classRoom = "7A", uid = uid, updatedAt = 10)
    private fun snap(books: List<BookEntity> = emptyList(), readers: List<BorrowerEntity> = emptyList(), loans: List<LoanEntity> = emptyList()) =
        BackupSnapshot(books, loans, readers, emptyList(), emptyList(), emptyList(), emptyList())

    private class Run(val phone: Result<SyncResult>, val computer: Result<SyncResult>)

    /** Liga um celular e um computador por canos em memória e roda os dois lados ao mesmo tempo. */
    private fun run(
        phone: SyncSession, computer: SyncSession, allowPairing: Boolean = true,
        phonePrompt: SyncPrompt = SyncPrompt { _, _ -> true }, computerPrompt: SyncPrompt = SyncPrompt { _, _ -> true },
        wire: (java.io.OutputStream) -> java.io.OutputStream = { it }
    ): Run {
        val toComputer = PipedInputStream(1 shl 20)
        val fromPhone = PipedOutputStream(toComputer)
        val toPhone = PipedInputStream(1 shl 20)
        val fromComputer = PipedOutputStream(toPhone)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val c = pool.submit(Callable { runCatching { computer.asServer(toComputer, fromComputer, allowPairing, computerPrompt) }.also { fromComputer.close() } })
            val p = pool.submit(Callable { runCatching { phone.asClient(toPhone, wire(fromPhone), phonePrompt) }.also { fromPhone.close() } })
            return Run(p.get(30, TimeUnit.SECONDS), c.get(30, TimeUnit.SECONDS))
        } finally {
            pool.shutdownNow()
        }
    }

    @Test fun pairsShowingTheSameCodeOnBothSidesAndThenBothHaveEverything() {
        val phoneData = Memory(snap(listOf(book(1, "Do celular", "a")), listOf(reader(1, "Ana", "ra"))))
        val pcData = Memory(snap(listOf(book(1, "Do computador", "b")), listOf(reader(1, "Bia", "rb"))))
        val phoneState = Saved()
        val pcState = Saved()
        var phoneCode = ""
        var pcCode = ""
        val r = run(
            SyncSession(phoneState, "Celular da biblioteca", phoneData), SyncSession(pcState, "Computador da sala", pcData),
            phonePrompt = { name, code -> assertEquals("Computador da sala", name); phoneCode = code; true },
            computerPrompt = { name, code -> assertEquals("Celular da biblioteca", name); pcCode = code; true }
        )
        assertTrue(r.phone.exceptionOrNull()?.toString(), r.phone.isSuccess)
        assertTrue(r.computer.isSuccess)
        assertTrue(Regex("\\d{3} \\d{3}").matches(phoneCode))
        assertEquals(phoneCode, pcCode)
        assertTrue(r.phone.getOrThrow().newlyPaired)
        assertEquals(1, r.computer.getOrThrow().here.counts.first { it.label == "Livros" }.added)

        assertEquals(setOf("Do celular", "Do computador"), phoneData.data.books.map { it.title }.toSet())
        assertEquals(phoneData.data.books.map { it.uid to it.title }.toSet(), pcData.data.books.map { it.uid to it.title }.toSet())
        assertEquals(phoneData.data.borrowers.map { it.uid }.toSet(), pcData.data.borrowers.map { it.uid }.toSet())

        // Cada lado guardou o outro, e a última sincronização ficou registrada.
        assertTrue(phoneState.state!!.trusts(pcState.state!!.identity.publicKey))
        assertTrue(pcState.state!!.trusts(phoneState.state!!.identity.publicKey))
        assertEquals("Celular da biblioteca", pcState.state!!.peers.single().name)
        assertTrue(pcState.state!!.peers.single().lastSyncAt != null)
    }

    @Test fun pairedDevicesSyncAgainWithoutAskingAndChangeNothingTheSecondTime() {
        val phoneData = Memory(snap(listOf(book(1, "Um", "a"))))
        val pcData = Memory(snap(listOf(book(1, "Dois", "b"))))
        val phone = SyncSession(Saved(), "Celular", phoneData)
        val pc = SyncSession(Saved(), "Computador", pcData)
        assertTrue(run(phone, pc).phone.isSuccess)

        // Edição nova no celular chega ao computador.
        phoneData.data = phoneData.data.copy(books = phoneData.data.books.map { if (it.uid == "a") it.copy(title = "Um, revisto", updatedAt = 50) else it })
        val asked = mutableListOf<String>()
        val again = run(phone, pc, allowPairing = false, phonePrompt = { _, c -> asked += c; true }, computerPrompt = { _, c -> asked += c; true })
        assertTrue(again.phone.exceptionOrNull()?.toString(), again.phone.isSuccess)
        assertTrue(asked.isEmpty())
        assertFalse(again.phone.getOrThrow().newlyPaired)
        assertTrue(pcData.data.books.any { it.title == "Um, revisto" })
        assertEquals(1, again.computer.getOrThrow().here.updated)

        val third = run(phone, pc, allowPairing = false)
        assertTrue(third.phone.getOrThrow().here.changesNothing)
        assertTrue(third.computer.getOrThrow().here.changesNothing)
    }

    @Test fun computerRefusesAnUnknownPhoneWhenPairingIsClosed() {
        val pcData = Memory(snap(listOf(book(1, "Segredo", "s"))))
        val phoneData = Memory(snap())
        val r = run(SyncSession(Saved(), "Celular", phoneData), SyncSession(Saved(), "Computador", pcData), allowPairing = false)
        assertTrue(r.phone.isFailure)
        assertTrue(r.phone.exceptionOrNull()!!.message!!.contains("ainda não foi pareado"))
        assertTrue(phoneData.data.books.isEmpty())
        assertEquals(listOf("Segredo"), pcData.data.books.map { it.title })
    }

    @Test fun nothingIsExchangedWhenSomeoneSaysTheCodesDiffer() {
        val pcData = Memory(snap(listOf(book(1, "Segredo", "s"))))
        val phoneData = Memory(snap(listOf(book(1, "Outro", "o"))))
        val pcState = Saved()
        val r = run(SyncSession(Saved(), "Celular", phoneData), SyncSession(pcState, "Computador", pcData), computerPrompt = { _, _ -> false })
        assertTrue(r.phone.isFailure)
        assertTrue(r.computer.isFailure)
        assertEquals(listOf("Outro"), phoneData.data.books.map { it.title })
        assertEquals(listOf("Segredo"), pcData.data.books.map { it.title })
        assertTrue(pcState.state!!.peers.isEmpty())
    }

    @Test fun aDeviceThatOnlyCopiedThePublicKeyCannotPassForThePairedPhone() {
        val phoneState = Saved()
        val pcState = Saved()
        val pcData = Memory(snap(listOf(book(1, "Segredo", "s"))))
        assertTrue(run(SyncSession(phoneState, "Celular", Memory(snap())), SyncSession(pcState, "Computador", pcData)).phone.isSuccess)
        // Um impostor conhece a chave pública do celular (ela passa pela rede), mas não a privada.
        val real = phoneState.state!!.identity
        val fake = SyncIdentity(java.security.KeyPair(real.keys.public, newKeyPair().private))
        val impostor = Saved(SyncState(fake, phoneState.state!!.peers))
        val stolen = Memory(snap())
        val r = run(SyncSession(impostor, "Celular", stolen), SyncSession(pcState, "Computador", pcData), allowPairing = false)
        assertTrue(r.phone.isFailure)
        assertTrue(r.computer.isFailure)
        assertTrue(stolen.data.books.isEmpty())
    }

    @Test fun studentDataNeverTravelsInPlainText() {
        val captured = java.io.ByteArrayOutputStream()
        val phoneData = Memory(snap(listOf(book(1, "Livro", "a")), listOf(reader(1, "Maria Eduarda Fictícia", "ra"))))
        val r = run(SyncSession(Saved(), "Celular", phoneData), SyncSession(Saved(), "Computador", Memory(snap())), wire = { out ->
            object : java.io.OutputStream() {
                override fun write(b: Int) { captured.write(b); out.write(b) }
                override fun write(b: ByteArray, off: Int, len: Int) { captured.write(b, off, len); out.write(b, off, len) }
                override fun flush() = out.flush()
                override fun close() = out.close()
            }
        })
        assertTrue(r.phone.isSuccess)
        val wire = captured.toByteArray().toString(Charsets.ISO_8859_1)
        assertFalse(wire.contains("Maria Eduarda"))
        assertFalse(wire.contains("borrowers"))
        assertTrue(captured.size() > 1000)
    }

    @Test fun stateSurvivesSavingAndLoading() {
        val state = SyncState.create().withPeer(SyncPeer("Celular da Ana | 2º", SyncState.create().identity.publicKey, 5, 7))
        val back = SyncState.decode(state.encode())
        assertEquals(state.peers, back.peers)
        assertEquals(state.identity.fingerprint, back.identity.fingerprint)
        assertTrue(back.identity.keys.private.encoded.contentEquals(state.identity.keys.private.encoded))
        assertEquals(emptyList<SyncPeer>(), back.withoutPeer(back.peers.single().fingerprint).peers)
        try {
            SyncState.decode("qualquer coisa")
            fail()
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test fun codeHasSixDigitsAndDependsOnEverythingExchanged() {
        val a = SyncHandshake.code(ByteArray(32))
        val b = SyncHandshake.code(ByteArray(32).also { it[31] = 1 })
        assertTrue(Regex("\\d{3} \\d{3}").matches(a))
        assertNotEquals(a, b)
    }

    @Test fun discoveryAnswerIsReadBackAndJunkIsIgnored() {
        val found = SyncNetwork.parseAnswer(SyncNetwork.answer("Computador da sala\n", 47320), "192.168.0.7")
        assertEquals(FoundComputer("Computador da sala", "192.168.0.7", 47320), found)
        assertEquals(null, SyncNetwork.parseAnswer("EDLS! 1 99999 00".toByteArray(), "x"))
        assertEquals(null, SyncNetwork.parseAnswer("oi".toByteArray(), "x"))
    }

    @Test fun phoneAndComputerTalkOverARealSocket() {
        val pcData = Memory(snap(listOf(book(1, "Pela rede", "n"))))
        val phoneData = Memory(snap())
        val done = java.util.concurrent.LinkedBlockingQueue<Any>()
        SyncServer(
            SyncSession(Saved(), "Computador", pcData), "Computador", allowPairing = { true }, prompt = { _, _ -> true },
            onResult = { done.add(it) }, onError = { done.add(it) }, preferredPort = 0, discoveryPort = 0
        ).use { server ->
            val result = SyncNetwork.sync("127.0.0.1", server.port, SyncSession(Saved(), "Celular", phoneData)) { _, _ -> true }
            assertEquals("Computador", result.peerName)
            assertTrue(done.poll(10, TimeUnit.SECONDS) is SyncResult)
        }
        assertEquals(listOf("Pela rede"), phoneData.data.books.map { it.title })
    }
}
