package com.example.sync

import com.example.data.BackupFormat
import com.example.data.BackupMerge
import com.example.data.BackupPayload
import com.example.data.BackupSnapshot
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.ReservationEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.data.stampedSince
import com.example.map.PlanOptions
import com.example.map.PlanScope
import com.example.map.planShelves
import com.example.map.suggestGroups
import com.example.tools.BookCount
import com.example.tools.ClassMove
import com.example.tools.FORMER_READER
import com.example.tools.InventoryState
import com.example.tools.UndoStep
import com.example.tools.turnYear
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Exclusões e fotos na sincronização, com a conversa inteira entre os aparelhos. */
class FullSyncTest {
    private var time = 1_000_000L

    /** Um aparelho de teste, com as ações de uma pessoa nele. */
    private inner class Device(val name: String, data: BackupSnapshot = snap()) {
        val state = MemoryState()
        val library = MemoryLibrary(data) { time }
        var answers = mutableListOf<String>()
        var allowRemoval = false
        val prompt = object : SyncPrompt {
            override fun confirmPairing(peerName: String, code: String) = true
            override fun confirmRemoval(peerName: String, what: String): Boolean { answers += what; return allowRemoval }
        }
        val session = SyncSession(state, name, library, { time })
        val old = Session1730(state, name, object : Library1730 {
            override fun exportJson() = BackupFormat.toJson(library.data, time)
            override fun merge(payload: BackupPayload, preferIncoming: Boolean) =
                BackupMerge.merge(library.data, payload, preferIncoming, time).also { library.data = it.snapshot }.report
        }) { time }

        val session1740 = Session1740(state, name, library, { time })

        var data by library::data
        var inventory: InventoryState?
            get() = data.inventory
            set(value) { data = data.copy(inventory = value) }
        /** A pessoa conferiu [found] exemplares do livro. */
        fun count(title: String, found: Int) { inventory = inventory!!.let { it.copy(counts = it.counts + (book(title).uid to BookCount(found, 3))) } }
        fun uncount(title: String) { inventory = inventory!!.let { it.copy(counts = it.counts - book(title).uid) } }
        val counted get() = inventory?.counts.orEmpty().map { (uid, c) -> data.books.first { it.uid == uid }.title to c.found }.toMap()
        val titles get() = data.books.map { it.title }.sorted()
        val readers get() = data.borrowers.map { it.name }.sorted()
        fun book(title: String) = data.books.first { it.title == title }
        fun bookKey(title: String) = SyncKey(SyncKind.BOOK, book(title).uid)
        fun deleteBook(title: String) = book(title).let { b -> data = data.copy(books = data.books - b, reservations = data.reservations.filter { it.bookId != b.id }) }
        fun deleteReader(name: String) { data = data.copy(borrowers = data.borrowers.filter { it.name != name }) }
        fun editBook(title: String, change: (BookEntity) -> BookEntity) {
            data = data.copy(books = data.books.map { if (it.title == title) change(it).copy(updatedAt = ++time) else it })
        }
        fun editReader(name: String, change: (BorrowerEntity) -> BorrowerEntity) {
            data = data.copy(borrowers = data.borrowers.map { if (it.name == name) change(it).copy(updatedAt = ++time) else it })
        }
        fun lend(title: String, reader: String, returned: Boolean = false) {
            val b = book(title)
            val r = data.borrowers.first { it.name == reader }
            time++
            val loan = LoanEntity(
                id = (data.loans.maxOfOrNull { it.id } ?: 0) + 1, bookId = b.id, bookTitle = title, bookAuthor = b.author, borrowerName = reader, borrowerClass = "Aluno - 7A",
                loanDate = time, dueDate = time + 1000, returnDate = if (returned) time + 1 else null, borrowerId = r.id, uid = "l$name$time".filter(Char::isLetterOrDigit), updatedAt = time
            )
            data = data.copy(loans = data.loans + loan, books = data.books.map { if (it.id == b.id && !returned) it.copy(availableQuantity = it.availableQuantity - 1) else it })
        }
        fun reserve(title: String, reader: String) {
            time++
            data = data.copy(reservations = data.reservations + ReservationEntity(
                id = (data.reservations.maxOfOrNull { it.id } ?: 0) + 1, bookId = book(title).id, bookTitle = title, borrowerName = reader, borrowerClass = "Aluno - 7A",
                requestDate = time, borrowerId = data.borrowers.first { it.name == reader }.id, uid = "q$name$time".filter(Char::isLetterOrDigit), updatedAt = time
            ))
        }
        /** Trocar tudo por uma cópia, como em Ajustes > Importar > Substituir. */
        fun replaceWithCopy(copy: BackupSnapshot) { data = copy; library.bases.clear() }
    }

    private fun snap(
        books: List<BookEntity> = emptyList(), readers: List<BorrowerEntity> = emptyList(), shelves: List<ShelfEntity> = emptyList(), positions: List<ShelfPositionEntity> = emptyList()
    ) = BackupSnapshot(books, emptyList(), readers, emptyList(), shelves, positions, emptyList())
    private fun book(id: Int, title: String, at: Long = 10) = BookEntity(
        id = id, title = title, author = "Autor", genre = "Romance", year = 1900, location = "A", photoPath = null, totalQuantity = 3, availableQuantity = 3,
        uid = "b" + title.lowercase().filter { it in 'a'..'z' || it.isDigit() }, updatedAt = at
    )
    private fun reader(id: Int, name: String) = BorrowerEntity(id = id, name = name, type = "Aluno", identifier = "m$name", classRoom = "7A", uid = "r" + name.lowercase(), updatedAt = 10)

    private fun sync(phone: Device, computer: Device): Pair<SyncResult, SyncResult> {
        time += 1000
        val run = connect({ i, o -> phone.session.asClient(i, o, phone.prompt) }, { i, o -> computer.session.asServer(i, o, true, computer.prompt) })
        val result = run.phone.getOrThrow() to run.computer.getOrThrow()
        assertNull(result.first.photoProblem)
        assertSame(phone, computer)
        return result
    }

    /** No fim, os dois têm os mesmos registros, na mesma versão. */
    private fun assertSame(a: Device, b: Device) {
        for (kind in SyncKind.entries) assertEquals(kind.name, a.data.records(kind).associate { it.uid to it.updatedAt }, b.data.records(kind).associate { it.uid to it.updatedAt })
        assertEquals(a.data.books.associate { it.uid to it.availableQuantity }, b.data.books.associate { it.uid to it.availableQuantity })
        for (d in listOf(a, b)) {
            val copy = BackupFormat.fromJson(BackupFormat.toJson(d.data, 1))!!
            assertNull(BackupFormat.validate(copy))
        }
    }

    private fun pair(books: List<String> = listOf("Dom Casmurro", "Iracema", "Senhora"), readers: List<String> = listOf("Ana", "Bia", "Caio")): Pair<Device, Device> {
        val phone = Device("Celular", snap(books.mapIndexed { i, t -> book(i + 1, t) }, readers.mapIndexed { i, n -> reader(i + 1, n) }))
        // Os números do computador são outros: só o uid vale nos dois.
        val computer = Device("Computador", snap(listOf(book(1, "Só do computador"))))
        sync(phone, computer)
        return phone to computer
    }

    // ------------------------------------------------------------ Exclusões

    @Test fun whatWasDeletedOnOneSideIsDeletedOnTheOther() {
        val (phone, pc) = pair()
        phone.deleteBook("Iracema")
        phone.deleteReader("Bia")
        pc.deleteBook("Senhora")
        pc.deleteReader("Caio")
        val (atPhone, atPc) = sync(phone, pc)
        assertEquals(listOf("Dom Casmurro", "Só do computador"), phone.titles)
        assertEquals(listOf("Ana"), pc.readers)
        assertEquals(2 to 2, atPhone.removedHere to atPhone.thereRemoved)
        assertEquals(2 to 2, atPc.removedHere to atPc.thereRemoved)
        assertTrue(atPhone.summary("no computador").contains("aqui, 2 apagados; no computador, 2 apagados"))
        // E não volta mais, nem conta de novo.
        val (again, _) = sync(phone, pc)
        assertEquals(listOf("Dom Casmurro", "Só do computador"), pc.titles)
        assertEquals(0 to 0, again.removedHere to again.thereRemoved)
    }

    @Test fun deletedHereButEditedThereStaysOnBothSides() {
        val (phone, pc) = pair()
        phone.deleteBook("Iracema")
        pc.editBook("Iracema") { it.copy(location = "Sala 2") }
        pc.deleteReader("Ana")
        phone.editReader("Ana") { it.copy(phone = "63 0000") }
        val (atPhone, atPc) = sync(phone, pc)
        assertEquals("Sala 2", phone.book("Iracema").location)
        assertEquals("63 0000", pc.data.borrowers.first { it.name == "Ana" }.phone)
        assertTrue("Bia" in phone.readers)
        assertEquals(2 to 2, atPhone.kept to atPc.kept) // um apagado em cada aparelho
        assertEquals(0, atPhone.removedHere + atPc.removedHere)
        // Apagar de novo, agora sem mudança do outro lado, vale.
        phone.deleteBook("Iracema")
        sync(phone, pc)
        assertFalse("Iracema" in pc.titles)
    }

    @Test fun editedBeforeTheDeletionStillWinsWhenTheOtherSideNeverSawTheEdit() {
        val (phone, pc) = pair()
        pc.editReader("Bia") { it.copy(classRoom = "8A") }
        time += 5_000
        phone.deleteReader("Bia")
        sync(phone, pc)
        assertEquals("8A", phone.data.borrowers.first { it.name == "Bia" }.classRoom)
    }

    @Test fun openLoansAndNewReservationsHoldTheRecordsTheyNeed() {
        val (phone, pc) = pair()
        phone.deleteBook("Iracema")
        phone.deleteReader("Ana")
        phone.deleteBook("Senhora")
        phone.deleteReader("Bia")
        pc.lend("Iracema", "Ana")
        pc.reserve("Senhora", "Bia")
        sync(phone, pc)
        assertEquals(listOf("Ana", "Bia", "Caio"), phone.readers)
        assertEquals(listOf("Dom Casmurro", "Iracema", "Senhora", "Só do computador"), phone.titles)
        val loan = phone.data.loans.single()
        assertEquals(phone.book("Iracema").id, loan.bookId)
        assertEquals(phone.data.borrowers.first { it.name == "Ana" }.id, loan.borrowerId)
        assertEquals(2, phone.book("Iracema").availableQuantity)
        assertEquals(phone.book("Senhora").id, phone.data.reservations.single().bookId)
    }

    @Test fun returnedLoansStayAsHistoryWhenTheBookAndTheReaderGo() {
        val (phone, pc) = pair()
        pc.lend("Iracema", "Ana", returned = true)
        sync(phone, pc)
        phone.deleteBook("Iracema")
        phone.deleteReader("Ana")
        sync(phone, pc)
        assertFalse("Iracema" in pc.titles || "Ana" in pc.readers)
        assertEquals("Iracema" to "Ana", pc.data.loans.single().let { it.bookTitle to it.borrowerName })
    }

    @Test fun anUndoneLoanGivesTheCopyBackOnTheOtherSideToo() {
        val (phone, pc) = pair()
        phone.lend("Iracema", "Ana")
        sync(phone, pc)
        assertEquals(2, pc.book("Iracema").availableQuantity)
        phone.data = phone.data.copy(loans = emptyList(), books = phone.data.books.map { it.copy(availableQuantity = 3) })
        sync(phone, pc)
        assertTrue(pc.data.loans.isEmpty())
        assertEquals(3, pc.book("Iracema").availableQuantity)
    }

    @Test fun shelvesBuiltByGenreAndUndoneAfterASyncAreUndoneOnTheOtherSideToo() {
        for (synced in listOf(true, false)) {
            val (phone, pc) = pair()
            time++
            val before = phone.data
            val options = PlanOptions(PlanScope.WRITTEN, clearWritten = true)
            val changes = mapOf(before.books.first { it.title == "Iracema" }.id to "Poesia")
            val groups = suggestGroups(before.books, changes, before.shelves, before.shelfPositions, options)
            phone.data = planShelves(before.books, changes, before.shelves, before.shelfPositions, before.records, groups, options).applyTo(before, time).stampedSince(before, time)
            val step = UndoStep("Estantes montadas.", before, phone.data)
            assertTrue(phone.data.shelves.isNotEmpty() && phone.data.books.all { it.posicaoEstanteId != null })
            if (synced) { sync(phone, pc); assertTrue(pc.data.shelves.isNotEmpty() && pc.data.books.all { it.posicaoEstanteId != null }) }
            assertTrue(step.stillApplies(phone.data))
            phone.data = step.undone(phone.data, phone.library.bases.values, ++time)
            // Se ninguém mais viu a montagem, desfazer não deixa rastro.
            if (!synced) assertEquals(before, phone.data)
            repeat(2) { sync(phone, pc) }
            for (d in listOf(phone, pc)) {
                assertEquals(d.name, 0, d.data.shelves.size + d.data.shelfPositions.size)
                assertEquals(d.name, before.books.map { Triple(it.title, it.genre, it.location) }.toSet(), d.data.books.map { Triple(it.title, it.genre, it.location) }.toSet())
                assertTrue(d.name, d.data.books.all { it.posicaoEstanteId == null })
            }
        }
    }

    @Test fun aLoanDeletedOnOneSideAndReturnedOnTheOtherIsKept() {
        val (phone, pc) = pair()
        phone.lend("Iracema", "Ana")
        sync(phone, pc)
        phone.data = phone.data.copy(loans = emptyList(), books = phone.data.books.map { it.copy(availableQuantity = 3) })
        time++
        pc.data = pc.data.copy(loans = pc.data.loans.map { it.copy(returnDate = time, updatedAt = time) }, books = pc.data.books.map { it.copy(availableQuantity = 3) })
        sync(phone, pc)
        assertTrue(phone.data.loans.single().returnDate != null)
        assertEquals(3, phone.book("Iracema").availableQuantity)
    }

    @Test fun aDeletedShelfTakesItsPositionsUnlessABookWasJustPutThere() {
        fun library() = snap(
            listOf(book(1, "Iracema").copy(posicaoEstanteId = 1), book(2, "Senhora")), emptyList(),
            listOf(ShelfEntity(id = 1, name = "Infantil", uid = "s1", updatedAt = 10), ShelfEntity(id = 2, name = "Geral", uid = "s2", updatedAt = 10)),
            listOf(
                ShelfPositionEntity(id = 1, shelfId = 1, accessibilityLevel = 1, coordinate = "P1", uid = "p1", updatedAt = 10),
                ShelfPositionEntity(id = 2, shelfId = 2, accessibilityLevel = 1, coordinate = "P2", uid = "p2", updatedAt = 10)
            )
        )
        val phone = Device("Celular", library())
        val pc = Device("Computador")
        sync(phone, pc)
        time++
        phone.data = phone.data.copy(shelves = emptyList(), shelfPositions = emptyList(), books = phone.data.books.map { it.copy(posicaoEstanteId = null, updatedAt = if (it.id == 1) time else it.updatedAt) })
        pc.editBook("Senhora") { b -> b.copy(posicaoEstanteId = pc.data.shelfPositions.first { it.coordinate == "P2" }.id) }
        sync(phone, pc)
        for (d in listOf(phone, pc)) {
            assertEquals(listOf("Geral"), d.data.shelves.map { it.name })
            assertEquals(listOf("P2"), d.data.shelfPositions.map { it.coordinate })
            assertEquals(d.data.shelfPositions.single().id, d.book("Senhora").posicaoEstanteId)
            assertNull(d.book("Iracema").posicaoEstanteId)
        }
    }

    @Test fun aDeviceThatWasAwayForAYearNeitherBringsBackNorLosesAnything() {
        val phoneA = Device("Celular A", snap(listOf(book(1, "Iracema"), book(2, "Senhora")), listOf(reader(1, "Ana"), reader(2, "Bia"))))
        val pc = Device("Computador")
        val phoneB = Device("Celular B")
        sync(phoneA, pc)
        sync(phoneB, pc)
        // B fica na gaveta. A e o computador seguem trabalhando e apagando.
        repeat(30) { i ->
            time += 12L * 24 * 3600 * 1000
            phoneA.data = phoneA.data.copy(books = phoneA.data.books + book(100 + i, "Novo $i", time))
            if (i == 3) phoneA.deleteBook("Iracema")
            if (i == 5) pc.deleteReader("Bia")
            sync(phoneA, pc)
        }
        // B, sem sincronizar, tinha um cadastro só dele e uma edição.
        phoneB.data = phoneB.data.copy(books = phoneB.data.books + book(50, "Só no B", 2_000_000))
        phoneB.editReader("Ana") { it.copy(phone = "99") }
        sync(phoneB, pc)
        sync(phoneA, pc)
        for (d in listOf(phoneA, pc)) {
            assertFalse("Iracema" in d.titles)
            assertEquals(listOf("Ana"), d.readers)
            assertTrue("Só no B" in d.titles)
            assertEquals("99", d.data.borrowers.single().phone)
            assertEquals(32, d.titles.size)
        }
        assertFalse("Iracema" in phoneB.titles)
        assertEquals(32, phoneB.titles.size)
    }

    @Test fun theFirstFullSyncOnlyAdds() {
        val phone = Device("Celular", snap(listOf(book(1, "Iracema"), book(2, "Senhora"))))
        val pc = Device("Computador", snap(listOf(book(1, "Iracema"))))
        val (r, _) = sync(phone, pc)
        assertEquals(0, r.removedHere + r.thereRemoved)
        assertEquals(listOf("Iracema", "Senhora"), pc.titles)
    }

    @Test fun replacingEverythingWithAnOldCopyDeletesNothingOnTheOtherSide() {
        val (phone, pc) = pair()
        val oldCopy = snap(listOf(book(1, "Dom Casmurro")))
        pc.replaceWithCopy(oldCopy)
        val (r, _) = sync(phone, pc)
        assertEquals(0, r.removedHere)
        assertEquals(listOf("Dom Casmurro", "Iracema", "Senhora", "Só do computador"), phone.titles)
        assertEquals(phone.titles, pc.titles)
        // O mesmo com o celular.
        phone.replaceWithCopy(oldCopy)
        sync(phone, pc)
        assertEquals(4, phone.titles.size)
        assertEquals(listOf("Ana", "Bia", "Caio"), phone.readers)
        // Com a cópia no celular, ele não sabe mais o que os dois tinham: o que o computador apagou volta já nesta vez.
        phone.replaceWithCopy(phone.data)
        pc.deleteBook("Senhora")
        sync(phone, pc)
        assertTrue("Senhora" in pc.titles)
    }

    @Test fun aCopyThatBringsBackADeletedRecordIsRespected() {
        val (phone, pc) = pair()
        val copy = phone.data
        phone.deleteBook("Iracema")
        sync(phone, pc)
        // Alguém importa de propósito uma cópia que tinha o livro.
        phone.data = BackupMerge.merge(phone.data, BackupFormat.fromJson(BackupFormat.toJson(copy, time))!!, false, time).snapshot
        sync(phone, pc)
        assertTrue("Iracema" in pc.titles)
    }

    @Test fun manyDeletionsAtOnceNeedAPersonsYes() {
        val names = (1..40).map { "Aluno$it" }
        val (phone, pc) = pair(readers = names)
        fun leave(d: Device) { d.data = d.data.copy(borrowers = d.data.borrowers.take(5)) }
        // Computador apagou; o celular diz não: fica no celular e, na próxima, volta para o computador.
        leave(pc)
        val (no, _) = syncWithoutChecking(phone, pc)
        assertEquals(listOf("35 leitores"), phone.answers)
        assertTrue(no.refusedRemoval)
        assertEquals(40, phone.data.borrowers.size)
        sync(phone, pc)
        assertEquals(40, pc.data.borrowers.size)
        // Agora o celular apaga e o computador diz sim.
        leave(phone)
        pc.allowRemoval = true
        sync(phone, pc)
        assertEquals(listOf("35 leitores"), pc.answers)
        assertEquals(5, pc.data.borrowers.size)
    }

    private fun syncWithoutChecking(phone: Device, computer: Device): Pair<SyncResult, SyncResult> {
        time += 1000
        return connect({ i, o -> phone.session.asClient(i, o, phone.prompt) }, { i, o -> computer.session.asServer(i, o, true, computer.prompt) })
            .let { it.phone.getOrThrow() to it.computer.getOrThrow() }
    }

    @Test fun theComputerSayingNoGivesTheRecordsBackAtOnce() {
        val (phone, pc) = pair(readers = (1..40).map { "Aluno$it" })
        phone.data = phone.data.copy(borrowers = emptyList())
        val (_, atPc) = sync(phone, pc)
        assertTrue(atPc.refusedRemoval)
        assertEquals(40, phone.data.borrowers.size)
        assertEquals(40, pc.data.borrowers.size)
    }

    @Test fun workDoneOnThePhoneDuringTheSyncIsNotLost() {
        val (phone, pc) = pair()
        pc.deleteBook("Iracema")
        pc.deleteReader("Caio")
        // Entre mandar os dados e gravar a resposta, alguém edita um livro apagado lá, apaga outro e cadastra um terceiro.
        phone.library.beforeUpdate = {
            phone.editBook("Iracema") { it.copy(location = "Sala 9") }
            phone.deleteBook("Senhora")
            phone.data = phone.data.copy(books = phone.data.books + book(77, "Durante", ++time))
        }
        syncWithoutChecking(phone, pc)
        assertTrue("Iracema" in phone.titles)
        assertFalse("Senhora" in phone.titles)
        assertTrue("Durante" in phone.titles)
        assertFalse("Caio" in phone.readers)
        sync(phone, pc)
        assertEquals(listOf("Dom Casmurro", "Durante", "Iracema", "Só do computador"), pc.titles)
        assertEquals("Sala 9", pc.book("Iracema").location)
    }

    @Test fun aDroppedConnectionNeverTurnsIntoDeletions() {
        // Corta a conversa depois de cada quantidade de bytes mandados pelo celular e confere que nada some.
        for (limit in 200..5_600 step 90) for (cutPhone in listOf(true, false)) {
            val (phone, pc) = pair()
            phone.deleteBook("Iracema")
            pc.deleteReader("Bia")
            pc.data = pc.data.copy(books = pc.data.books + book(60, "Novo no computador", ++time))
            phone.data = phone.data.copy(books = phone.data.books + book(61, "Novo no celular", ++time))
            time += 1000
            connect(
                { i, o -> phone.session.asClient(i, if (cutPhone) Cut(o, limit) else o, phone.prompt) },
                { i, o -> pc.session.asServer(i, if (cutPhone) o else Cut(o, limit), true, pc.prompt) }
            )
            sync(phone, pc)
            assertEquals("corte em $limit, celular $cutPhone", listOf("Dom Casmurro", "Novo no celular", "Novo no computador", "Senhora", "Só do computador"), phone.titles)
            assertEquals(listOf("Ana", "Caio"), phone.readers)
        }
    }

    private class Cut(private val out: java.io.OutputStream, private var left: Int) : java.io.OutputStream() {
        override fun write(b: Int) { if (left-- <= 0) throw java.io.IOException("cortado"); out.write(b) }
        override fun flush() = out.flush()
        override fun close() = out.close()
    }

    @Test fun theNewSchoolYearReachesTheOtherDevice() {
        val (phone, pc) = pair()
        phone.lend("Iracema", "Ana", returned = true)
        phone.lend("Senhora", "Bia")
        sync(phone, pc)
        phone.editReader("Caio") { it.copy(classRoom = "6A") }
        // A 7A sai da escola. A Bia ainda está com um livro e fica; o computador, sem saber, muda o telefone dela.
        val year = turnYear(listOf(ClassMove("7A", 2, null), ClassMove("6A", 1, "7A")), phone.data.borrowers, phone.data.loans, phone.data.reservations)
        val before = phone.data
        phone.data = phone.data.copy(borrowers = year.borrowers, loans = year.loans, reservations = year.reservations).stampedSince(before, ++time)
        pc.editReader("Bia") { it.copy(phone = "11") }
        sync(phone, pc)
        for (d in listOf(phone, pc)) {
            assertEquals(listOf("Bia", "Caio"), d.readers)
            assertEquals("7A", d.data.borrowers.first { it.name == "Caio" }.classRoom)
            assertEquals("11", d.data.borrowers.first { it.name == "Bia" }.phone)
            // O nome de quem saiu também some do histórico do outro aparelho.
            assertEquals(FORMER_READER to null, d.data.loans.first { it.bookTitle == "Iracema" }.let { it.borrowerName to it.borrowerId })
            assertEquals(d.data.borrowers.first { it.name == "Bia" }.id, d.data.loans.first { it.returnDate == null }.borrowerId)
        }
    }

    /** Vira o ano como o app: apaga quem sai e tira o nome do histórico. */
    private fun Device.leaveSchool(vararg rooms: String) {
        val year = turnYear(rooms.map { ClassMove(it, 1, null) }, data.borrowers, data.loans, data.reservations)
        val before = data
        data = data.copy(borrowers = year.borrowers, loans = year.loans, reservations = year.reservations).stampedSince(before, ++time)
    }

    private fun Device.historyOf(name: String) = data.borrowers.firstOrNull { it.name == name }?.let { b -> data.loans.filter { it.borrowerId == b.id && it.borrowerName == name }.map { it.bookTitle }.sorted() }

    @Test fun aLeaverKeptByTheOtherDeviceKeepsTheReadingHistory() {
        for (turnOnPhone in listOf(true, false)) {
            val (phone, pc) = pair()
            phone.lend("Iracema", "Ana", returned = true)
            phone.lend("Senhora", "Bia", returned = true)
            sync(phone, pc)
            val (turned, other) = if (turnOnPhone) phone to pc else pc to phone
            turned.leaveSchool("7A")
            // A Ana não saiu de verdade: no outro aparelho, alguém acabou de mudar o telefone dela.
            other.editReader("Ana") { it.copy(phone = "1") }
            sync(phone, pc)
            for (d in listOf(phone, pc)) {
                assertEquals(listOf("Ana"), d.readers)
                assertEquals(listOf("Iracema"), d.historyOf("Ana"))
                assertEquals(FORMER_READER, d.data.loans.first { it.bookTitle == "Senhora" }.borrowerName)
            }
        }
    }

    @Test fun refusingAWholeSchoolYearLosesNoHistoryOnEitherSide() {
        for (turnOnPhone in listOf(true, false)) {
            val names = (1..30).map { "Aluno$it" }
            val (phone, pc) = pair(readers = names)
            names.forEach { phone.lend("Iracema", it, returned = true) }
            sync(phone, pc)
            (if (turnOnPhone) phone else pc).leaveSchool("7A")
            syncWithoutChecking(phone, pc) // o outro aparelho responde "Manter tudo"
            sync(phone, pc)
            for (d in listOf(phone, pc)) for (n in names) assertEquals("$n, virada no celular $turnOnPhone", listOf("Iracema"), d.historyOf(n))
        }
    }

    @Test fun aWholeSchoolYearAcceptedIsTheSameOnBothSides() {
        val names = (1..30).map { "Aluno$it" }
        val (phone, pc) = pair(readers = names)
        val away = Device("Outro celular")
        sync(away, pc)
        names.forEach { phone.lend("Iracema", it, returned = true) }
        sync(phone, pc)
        phone.leaveSchool("7A")
        pc.allowRemoval = true
        away.allowRemoval = true
        sync(phone, pc)
        time += 200L * 24 * 3600 * 1000
        sync(away, pc)
        sync(phone, pc)
        for (d in listOf(phone, pc, away)) {
            assertTrue(d.readers.isEmpty())
            assertEquals(30, d.data.loans.count { it.borrowerName == FORMER_READER && it.borrowerId == null })
        }
    }

    @Test fun aLeaverBroughtBackBy1730ComesWithTheHistory() {
        val (phone, pc) = pair()
        phone.lend("Iracema", "Ana", returned = true)
        sync(phone, pc)
        pc.leaveSchool("7A")
        connect({ i, o -> phone.old.asClient(i, o, phone.prompt) }, { i, o -> pc.session.asServer(i, o, true, pc.prompt) }).phone.getOrThrow()
        for (d in listOf(phone, pc)) assertEquals(listOf("Iracema"), d.historyOf("Ana"))
    }

    @Test fun recordsJoinedByAThirdDeviceAreNotMistakenForDeletions() {
        // A mesma aluna foi cadastrada nos dois celulares, com uids diferentes: a junção escolhe um deles.
        val a = Device("Celular A", snap(listOf(book(1, "Iracema")), listOf(reader(1, "Ana").copy(uid = "zz"))))
        val b = Device("Celular B", snap(emptyList(), listOf(reader(9, "Ana").copy(uid = "aa"))))
        val pc = Device("Computador")
        sync(a, pc)
        a.lend("Iracema", "Ana", returned = true)
        sync(a, pc)
        sync(b, pc)
        assertEquals("aa", pc.data.borrowers.single().uid)
        val (r, _) = sync(a, pc)
        assertEquals(0, r.removedHere + r.thereRemoved)
        assertEquals(listOf("Ana"), a.readers)
        assertEquals(a.data.borrowers.single().id, a.data.loans.single().borrowerId)
        a.deleteReader("Ana")
        sync(a, pc)
        assertTrue(pc.readers.isEmpty())
    }

    // ------------------------------------------------------------ Versão 17.3.0

    @Test fun aPhoneStillOn1730WorksAsBefore() {
        val phone = Device("Celular", snap(listOf(book(1, "Iracema"), book(2, "Senhora")), listOf(reader(1, "Ana"))))
        val pc = Device("Computador", snap(listOf(book(1, "Só do computador"))))
        fun sync() = connect({ i, o -> phone.old.asClient(i, o, phone.prompt) }, { i, o -> pc.session.asServer(i, o, true, pc.prompt) })
            .let { it.phone.getOrThrow() to it.computer.getOrThrow() }
        pc.library.photos[pc.bookKey("Só do computador")] = byteArrayOf(1)
        val (_, atPc) = sync()
        assertFalse(atPc.complete)
        assertNull(atPc.photos)
        assertTrue(atPc.summary("no celular").contains("Atualize o outro"))
        assertSame(phone, pc)
        // Como na 17.3.0: o que foi apagado em um lado volta, e nada some no outro.
        pc.deleteBook("Iracema")
        phone.deleteReader("Ana")
        sync()
        assertSame(phone, pc)
        assertTrue("Iracema" in pc.titles && "Ana" in phone.readers)

        // O celular atualiza: a primeira vez só soma, e daí em diante as exclusões e as fotos passam.
        pc.deleteBook("Senhora")
        sync(phone, pc)
        assertTrue("Senhora" in pc.titles)
        assertArrayEquals(byteArrayOf(1), phone.library.photos[phone.bookKey("Só do computador")])
        pc.deleteBook("Senhora")
        sync(phone, pc)
        assertFalse("Senhora" in phone.titles)
    }

    @Test fun aNewPhoneWithA1730ComputerWorksAsBefore() {
        val phone = Device("Celular", snap(listOf(book(1, "Iracema"), book(2, "Senhora"))))
        val pc = Device("Computador", snap(listOf(book(1, "Só do computador"))))
        val run = connect({ i, o -> phone.session.asClient(i, o, phone.prompt) }, { i, o -> pc.old.asServer(i, o, true, pc.prompt) })
        assertFalse(run.phone.getOrThrow().complete)
        assertTrue(run.computer.isSuccess)
        assertSame(phone, pc)
        assertEquals(3, pc.titles.size)
    }

    @Test fun goingBackTo1730ForAWhileLosesNothing() {
        val (phone, pc) = pair()
        phone.deleteBook("Iracema")
        // O celular voltou para a 17.3.0 (a base continua guardada): o livro volta para ele.
        connect({ i, o -> phone.old.asClient(i, o, phone.prompt) }, { i, o -> pc.session.asServer(i, o, true, pc.prompt) }).phone.getOrThrow()
        assertTrue("Iracema" in phone.titles)
        val (r, _) = sync(phone, pc)
        assertEquals(0, r.removedHere + r.thereRemoved)
        assertEquals(4, pc.titles.size)
    }

    // ------------------------------------------------------------ Fotos

    @Test fun photosGoBothWaysAndOnlyWhenNeeded() {
        val phone = Device("Celular", snap(listOf(book(1, "Iracema"), book(2, "Senhora")), listOf(reader(1, "Ana"))))
        val pc = Device("Computador", snap(listOf(book(5, "Senhora"))))
        val face = ByteArray(300_000) { (it * 7).toByte() }
        phone.library.photos[SyncKey(SyncKind.READER, "rana")] = face
        phone.library.photos[phone.bookKey("Iracema")] = byteArrayOf(1, 2)
        pc.library.photos[pc.bookKey("Senhora")] = byteArrayOf(3)
        val (atPhone, atPc) = sync(phone, pc)
        assertEquals(PhotoReport(1, 2, 0, 0, 0, 0), atPhone.photos)
        assertEquals(PhotoReport(2, 1, 0, 0, 0, 0), atPc.photos)
        assertArrayEquals(face, pc.library.photos[SyncKey(SyncKind.READER, "rana")])
        assertArrayEquals(byteArrayOf(3), phone.library.photos[phone.bookKey("Senhora")])
        assertEquals(PhotoReport(0, 0, 0, 0, 0, 0), sync(phone, pc).first.photos)
    }

    @Test fun aChangedOrRemovedPhotoIsFollowedByTheOtherSide() {
        val (phone, pc) = pair()
        val iracema = phone.bookKey("Iracema")
        val senhora = phone.bookKey("Senhora")
        phone.library.photos[iracema] = byteArrayOf(1)
        phone.library.photos[senhora] = byteArrayOf(2)
        sync(phone, pc)
        pc.library.photos[iracema] = byteArrayOf(9)
        phone.library.replacePhoto(senhora, photoHash(byteArrayOf(2)), null)
        val (r, _) = sync(phone, pc)
        assertArrayEquals(byteArrayOf(9), phone.library.photos[iracema])
        assertFalse(senhora in pc.library.photos)
        assertEquals(1 to 1, r.photos!!.received to r.photos!!.removedThere)
        sync(phone, pc)
        assertFalse(senhora in phone.library.photos)
        // E o contrário: tirada no computador.
        pc.library.replacePhoto(iracema, photoHash(byteArrayOf(9)), null)
        sync(phone, pc)
        assertFalse(iracema in phone.library.photos)
    }

    @Test fun aLostPhotoFileIsRestoredInsteadOfDeletedOnTheOtherSide() {
        val (phone, pc) = pair()
        val key = phone.bookKey("Iracema")
        phone.library.photos[key] = byteArrayOf(1)
        sync(phone, pc)
        pc.library.photos.clear() // a pasta de capas sumiu, sem ninguém ter tirado a foto
        sync(phone, pc)
        assertArrayEquals(byteArrayOf(1), pc.library.photos[key])
    }

    @Test fun differentPhotosWithNoWayToTellStayAsTheyAre() {
        val (phone, pc) = pair()
        val key = phone.bookKey("Iracema")
        phone.library.photos[key] = byteArrayOf(1)
        pc.library.photos[key] = byteArrayOf(2)
        assertEquals(1, sync(phone, pc).first.photos!!.different)
        assertArrayEquals(byteArrayOf(1), phone.library.photos[key])
        assertArrayEquals(byteArrayOf(2), pc.library.photos[key])
        assertEquals(0, sync(phone, pc).first.photos!!.different)
        // Trocar de um lado resolve.
        phone.library.photos[key] = byteArrayOf(5)
        sync(phone, pc)
        assertArrayEquals(byteArrayOf(5), pc.library.photos[key])
    }

    @Test fun removedOnOneSideAndChangedOnTheOtherKeepsTheNewPhoto() {
        val (phone, pc) = pair()
        val key = phone.bookKey("Iracema")
        phone.library.photos[key] = byteArrayOf(1)
        sync(phone, pc)
        phone.library.replacePhoto(key, photoHash(byteArrayOf(1)), null)
        pc.library.photos[key] = byteArrayOf(2)
        sync(phone, pc)
        assertArrayEquals(byteArrayOf(2), phone.library.photos[key])
    }

    @Test fun thePhotoOfADeletedReaderGoesAway() {
        val (phone, pc) = pair()
        val key = SyncKey(SyncKind.READER, "rana")
        phone.library.photos[key] = byteArrayOf(1)
        sync(phone, pc)
        assertTrue(key in pc.library.photos)
        phone.deleteReader("Ana")
        phone.library.photos -= key
        sync(phone, pc)
        assertFalse(key in pc.library.photos)
        assertFalse(key in phone.library.photos)
    }

    @Test fun photosThatFailAreTriedAgainAndTheDataIsKept() {
        val (phone, pc) = pair()
        val key = phone.bookKey("Iracema")
        phone.library.photos[key] = byteArrayOf(1)
        sync(phone, pc)
        phone.editBook("Senhora") { it.copy(location = "Z") }
        phone.library.photos[key] = ByteArray(200_000) { 4 }
        time += 1000
        val run = connect({ i, o -> phone.session.asClient(i, Cut(o, 100_000), phone.prompt) }, { i, o -> pc.session.asServer(i, o, true, pc.prompt) })
        assertTrue(run.computer.getOrThrow().photoProblem != null)
        assertTrue(run.computer.getOrThrow().summary("no celular").contains("fotos não terminaram"))
        assertEquals("Z", pc.book("Senhora").location)
        assertArrayEquals(byteArrayOf(1), pc.library.photos[key])
        sync(phone, pc)
        assertEquals(200_000, pc.library.photos[key]!!.size)
    }

    @Test fun aPhotoReplacedDuringTheSyncIsNotOverwritten() {
        val (phone, pc) = pair()
        val key = phone.bookKey("Iracema")
        phone.library.photos[key] = byteArrayOf(1)
        sync(phone, pc)
        pc.library.photos[key] = byteArrayOf(2)
        val session = SyncSession(pc.state, "Computador", object : SyncLibrary by pc.library {
            // Quando o computador for mandar a dele, a pessoa troca a do celular.
            override fun readPhoto(key: SyncKey) = pc.library.readPhoto(key).also { phone.library.photos[key] = byteArrayOf(7) }
        }, { time })
        val run = connect({ i, o -> phone.session.asClient(i, o, phone.prompt) }, { i, o -> session.asServer(i, o, true, pc.prompt) })
        assertEquals(1, run.phone.getOrThrow().photos!!.failed)
        assertArrayEquals(byteArrayOf(7), phone.library.photos[key])
        // As duas mudaram desde a última vez: cada aparelho fica com a sua.
        assertEquals(1, sync(phone, pc).first.photos!!.different)
        assertArrayEquals(byteArrayOf(7), phone.library.photos[key])
    }

    @Test fun photosNeverChangeWhereTheyCannotBeRead() {
        val (phone, pc) = pair()
        val key = phone.bookKey("Iracema")
        pc.library.photos[key] = byteArrayOf(1)
        phone.library.untouchable += key
        assertEquals(PhotoReport(0, 0, 0, 0, 0, 0), sync(phone, pc).first.photos)
        assertArrayEquals(byteArrayOf(1), pc.library.photos[key])
    }

    // ------------------------------------------------------------ Inventário

    private fun counting(vararg titles: String, at: Long = 500): Pair<Device, Device> {
        val (phone, pc) = pair()
        phone.inventory = InventoryState(startedAt = at)
        titles.forEach { phone.count(it, 1) }
        return phone to pc
    }

    @Test fun twoPeopleCountDifferentShelvesAtTheSameTime() {
        val (phone, pc) = counting("Dom Casmurro")
        val (atPhone, atPc) = sync(phone, pc)
        assertEquals(InventorySync.SHARED to InventorySync.SHARED, atPhone.inventory to atPc.inventory)
        assertEquals(mapOf("Dom Casmurro" to 1), pc.counted)
        // Cada um segue numa estante; onde a pessoa está é de cada aparelho.
        phone.inventory = phone.inventory!!.copy(here = "norte", elsewhere = setOf(phone.book("Iracema").uid))
        pc.inventory = pc.inventory!!.copy(here = "sul")
        phone.count("Iracema", 2)
        pc.count("Senhora", 3)
        pc.count("Só do computador", 1)
        sync(phone, pc)
        assertEquals(mapOf("Dom Casmurro" to 1, "Iracema" to 2, "Senhora" to 3, "Só do computador" to 1), phone.counted)
        assertEquals(phone.counted, pc.counted)
        assertEquals("norte" to "sul", phone.inventory!!.here to pc.inventory!!.here)
        assertEquals(phone.inventory!!.elsewhere, pc.inventory!!.elsewhere)
        assertTrue(sync(phone, pc).second.summary("no celular").contains("O inventário está igual nos dois."))
    }

    @Test fun correctionsAndUndoneReadingsAreFollowedInsteadOfComingBack() {
        val (phone, pc) = counting("Dom Casmurro", "Iracema", "Senhora")
        sync(phone, pc)
        pc.count("Iracema", 3)
        sync(phone, pc)
        phone.count("Iracema", 2) // contou errado: eram dois
        phone.uncount("Senhora")
        pc.count("Dom Casmurro", 3)
        sync(phone, pc)
        for (d in listOf(phone, pc)) assertEquals(mapOf("Dom Casmurro" to 3, "Iracema" to 2), d.counted)
        // Os dois contaram o mesmo título desde a última vez: fica a maior contagem.
        phone.count("Senhora", 1)
        pc.count("Senhora", 2)
        sync(phone, pc)
        for (d in listOf(phone, pc)) assertEquals(2, d.counted["Senhora"])
    }

    @Test fun finishingReopeningAndDiscardingReachTheOtherSide() {
        val (phone, pc) = counting("Dom Casmurro")
        sync(phone, pc)
        pc.inventory = pc.inventory!!.copy(finishedAt = 900, counts = pc.inventory!!.counts + (pc.book("Iracema").uid to BookCount(0, 3)))
        phone.count("Senhora", 1)
        sync(phone, pc)
        assertEquals(900L, phone.inventory!!.finishedAt)
        assertEquals(mapOf("Dom Casmurro" to 1, "Iracema" to 0, "Senhora" to 1), phone.counted)
        phone.inventory = phone.inventory!!.copy(finishedAt = null, counts = phone.inventory!!.counts.filterValues { it.found > 0 })
        sync(phone, pc)
        assertNull(pc.inventory!!.finishedAt)
        assertEquals(mapOf("Dom Casmurro" to 1, "Senhora" to 1), pc.counted)
        phone.inventory = null
        assertEquals(InventorySync.NONE, sync(phone, pc).first.inventory)
        assertNull(pc.inventory)
        // Começou outro depois de descartar: vai para o outro lado como novo.
        pc.inventory = InventoryState(startedAt = 5_000)
        sync(phone, pc)
        assertEquals(5_000L, phone.inventory!!.startedAt)
    }

    @Test fun discardedOnOneSideButStillCountedOnTheOtherIsKept() {
        val (phone, pc) = counting("Dom Casmurro")
        sync(phone, pc)
        phone.inventory = null
        pc.count("Senhora", 1)
        sync(phone, pc)
        for (d in listOf(phone, pc)) assertEquals(mapOf("Dom Casmurro" to 1, "Senhora" to 1), d.counted)
    }

    @Test fun twoDifferentInventoriesInProgressStayWhereTheyAre() {
        val (phone, pc) = counting("Dom Casmurro")
        pc.inventory = InventoryState(shelf = "norte", startedAt = 700, counts = mapOf(pc.book("Só do computador").uid to BookCount(1, 1)))
        repeat(2) {
            val (atPhone, atPc) = sync(phone, pc)
            assertEquals(InventorySync.DIFFERENT to InventorySync.DIFFERENT, atPhone.inventory to atPc.inventory)
            assertEquals(500L to 700L, phone.inventory!!.startedAt to pc.inventory!!.startedAt)
            assertEquals(mapOf("Dom Casmurro" to 1), phone.counted)
            assertEquals(mapOf("Só do computador" to 1), pc.counted)
            assertTrue(atPhone.summary("no computador").contains("cada um continua com o seu"))
        }
        // Um deles é descartado: o outro passa a valer nos dois.
        phone.inventory = null
        sync(phone, pc)
        assertEquals(pc.inventory, phone.inventory)
        assertEquals(700L, phone.inventory!!.startedAt)
    }

    @Test fun aNewInventoryReplacesTheOneFinishedBeforeIt() {
        val (phone, pc) = counting("Dom Casmurro")
        phone.inventory = phone.inventory!!.copy(finishedAt = 600)
        pc.inventory = InventoryState(startedAt = 700)
        sync(phone, pc)
        for (d in listOf(phone, pc)) assertEquals(700L, d.inventory!!.startedAt)
    }

    @Test fun countingDuringTheSyncIsNotLost() {
        val (phone, pc) = counting("Dom Casmurro")
        sync(phone, pc)
        pc.count("Senhora", 2)
        phone.library.beforeUpdate = { phone.count("Iracema", 1); phone.uncount("Dom Casmurro") }
        syncWithoutChecking(phone, pc)
        assertEquals(mapOf("Iracema" to 1, "Senhora" to 2), phone.counted)
        sync(phone, pc)
        assertEquals(mapOf("Iracema" to 1, "Senhora" to 2), pc.counted)
    }

    @Test fun anInventoryBroughtBackByAnOldCopyLosesNoCountOnTheOtherSide() {
        val (phone, pc) = counting("Dom Casmurro")
        val old = phone.data
        sync(phone, pc)
        phone.count("Iracema", 1)
        pc.count("Senhora", 1)
        sync(phone, pc)
        phone.replaceWithCopy(old)
        sync(phone, pc)
        for (d in listOf(phone, pc)) assertEquals(mapOf("Dom Casmurro" to 1, "Iracema" to 1, "Senhora" to 1), d.counted)
        // E uma cópia sem inventário nenhum não descarta o do outro.
        phone.replaceWithCopy(old.copy(inventory = null))
        sync(phone, pc)
        assertEquals(3, pc.counted.size)
        assertEquals(3, phone.counted.size)
    }

    @Test fun countsFollowABookWhoseIdentifierChangesWhenJoined() {
        // O mesmo livro e a mesma estante foram cadastrados nos dois aparelhos, com uids diferentes.
        fun shelf(uid: String) = ShelfEntity(id = 1, name = "Norte", uid = uid, updatedAt = 10)
        val phone = Device("Celular", snap(listOf(book(1, "Iracema").copy(uid = "zz")), shelves = listOf(shelf("s9"))))
        val pc = Device("Computador", snap(listOf(book(5, "Iracema").copy(uid = "aa")), shelves = listOf(shelf("s1"))))
        phone.inventory = InventoryState(shelf = "s9", startedAt = 500)
        phone.count("Iracema", 2)
        sync(phone, pc)
        for (d in listOf(phone, pc)) {
            assertEquals("s1", d.inventory!!.shelf)
            assertEquals(mapOf("aa" to BookCount(2, 3)), d.inventory!!.counts)
        }
        phone.count("Iracema", 1)
        sync(phone, pc)
        assertEquals(mapOf("aa" to BookCount(1, 3)), pc.inventory!!.counts)
    }

    @Test fun aDroppedConnectionLosesNoCount() {
        for (limit in 200..6_200 step 120) for (cutPhone in listOf(true, false)) {
            val (phone, pc) = counting("Dom Casmurro", "Iracema")
            sync(phone, pc)
            phone.uncount("Iracema")
            phone.count("Dom Casmurro", 2)
            pc.count("Senhora", 1)
            time += 1000
            connect(
                { i, o -> phone.session.asClient(i, if (cutPhone) Cut(o, limit) else o, phone.prompt) },
                { i, o -> pc.session.asServer(i, if (cutPhone) o else Cut(o, limit), true, pc.prompt) }
            )
            sync(phone, pc)
            for (d in listOf(phone, pc)) assertEquals("corte em $limit, celular $cutPhone", mapOf("Dom Casmurro" to 2, "Senhora" to 1), d.counted)
        }
    }

    @Test fun devicesStillOn1740KeepTheirInventoryApart() {
        fun run(phone: Device, pc: Device, oldPhone: Boolean) = connect(
            { i, o -> if (oldPhone) phone.session1740.asClient(i, o, phone.prompt) else phone.session.asClient(i, o, phone.prompt) },
            { i, o -> if (oldPhone) pc.session.asServer(i, o, true, pc.prompt) else pc.session1740.asServer(i, o, true, pc.prompt) }
        ).let { it.phone.getOrThrow() to it.computer.getOrThrow() }
        for (oldPhone in listOf(true, false)) {
            val (phone, pc) = pair()
            val (new, old) = if (oldPhone) pc to phone else phone to pc
            new.inventory = InventoryState(startedAt = 500)
            new.count("Iracema", 1)
            repeat(2) {
                val result = run(phone, pc, oldPhone).let { if (oldPhone) it.second else it.first }
                assertTrue(result.complete)
                assertEquals(InventorySync.OLD_PEER, result.inventory)
                assertEquals(mapOf("Iracema" to 1), new.counted)
                assertNull(old.inventory)
            }
            old.deleteBook("Senhora")
            run(phone, pc, oldPhone)
            assertFalse("Senhora" in new.titles)
            // O outro atualiza: o inventário passa, e o que ele tinha de seu não apaga o daqui.
            sync(phone, pc)
            for (d in listOf(phone, pc)) assertEquals(mapOf("Iracema" to 1), d.counted)
        }
    }

    // ------------------------------------------------------------ Texto guardado

    @Test fun theBaseSurvivesBeingSavedAndRefusesDamagedText() {
        val base = SyncBase(mapOf(
            SyncKey(SyncKind.BOOK, "a1") to Seen(1_766_000_000_000, setOf("c3", "d4"), "ff00"),
            SyncKey(SyncKind.LOAN, "b2") to Seen(0),
            SyncKey(SyncKind.READER, "e5") to Seen(7, photo = Seen.NO_PHOTO),
            SyncKey(SyncKind.SHELF, "f6") to Seen(8, setOf("g7"))
        ))
        assertEquals(base.records, SyncBase.decode(base.encode()).records)
        assertNull(SyncBase.decode(base.encode()).inventory)
        for (state in listOf(null, InventoryState("n1", 5, 9, null, mapOf("u1" to BookCount(2, 3), "#7" to BookCount(1, 1)), setOf("u9")))) {
            val known = SyncBase(base.records, com.example.tools.KnownInventory(state))
            val back = SyncBase.decode(known.encode())
            assertEquals(known.records to known.inventory, back.records to back.inventory)
        }
        // Um inventário estragado vale como não saber, e o resto da base continua.
        val odd = SyncBase.decode(base.encode() + ";=lixo")
        assertEquals(base.records to null, odd.records to odd.inventory)
        assertTrue(SyncBase.decode(null).isEmpty)
        assertTrue(SyncBase.decode("").isEmpty)
        assertTrue(SyncBase.decode(base.encode().dropLast(3) + ";lixo").isEmpty)
        assertTrue(SyncBase.decode("2;ba1,1").isEmpty)
    }

    @Test fun strangeOrRepeatedIdentifiersAreNeverDeleted() {
        val odd = snap(listOf(book(1, "A").copy(uid = "x\"},{"), book(2, "B").copy(uid = "igual"), book(3, "C").copy(uid = "igual"), book(4, "D")))
        assertEquals(setOf(SyncKey(SyncKind.BOOK, "bd")), SyncBase.of(odd).records.keys)
    }
}
