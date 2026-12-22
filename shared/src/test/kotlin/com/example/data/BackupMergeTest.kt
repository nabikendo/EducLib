package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupMergeTest {
    private fun book(id: Int, title: String, uid: String = "", at: Long = 0, total: Int = 2, available: Int = total, isbn: String = "", location: String = "A") =
        BookEntity(id = id, title = title, author = "Autor", isbn = isbn, genre = "Romance", year = 1900, location = location, photoPath = null,
            totalQuantity = total, availableQuantity = available, uid = uid, updatedAt = at)
    private fun reader(id: Int, name: String, uid: String = "", at: Long = 0, phone: String = "", room: String = "7A") =
        BorrowerEntity(id = id, name = name, type = "Aluno", identifier = "", phone = phone, classRoom = room, uid = uid, updatedAt = at)
    private fun loan(id: Int, bookId: Int, name: String, uid: String = "", at: Long = 0, qty: Int = 1, returned: Long? = null, date: Long = 100, due: Long = 800) =
        LoanEntity(id = id, bookId = bookId, bookTitle = "T", bookAuthor = "Autor", borrowerName = name, borrowerClass = "Aluno - 7A", loanDate = date,
            dueDate = due, returnDate = returned, quantity = qty, uid = uid, updatedAt = at)
    private fun snap(
        books: List<BookEntity> = emptyList(), loans: List<LoanEntity> = emptyList(), readers: List<BorrowerEntity> = emptyList(),
        shelves: List<ShelfEntity> = emptyList(), positions: List<ShelfPositionEntity> = emptyList(), reservations: List<ReservationEntity> = emptyList()
    ) = BackupSnapshot(books, loans, readers, reservations, shelves, positions, emptyList())
    private fun copyOf(s: BackupSnapshot, createdAt: Long? = 1_000) =
        BackupPayload(2, createdAt, s.books, s.loans, s.borrowers, s.reservations, s.shelves, s.shelfPositions, s.weeklySuggestions)
    private fun merge(local: BackupSnapshot, payload: BackupPayload, prefer: Boolean = false) = BackupMerge.merge(local, payload, prefer, now = 9_000)
    private fun MergeReport.of(label: String) = counts.first { it.label == label }

    @Test fun keepsLocalRecordsAndTranslatesIdsThatCollide() {
        val local = snap(listOf(book(1, "Daqui", "a")), listOf(loan(1, 1, "Ana", "la")), listOf(reader(1, "Ana", "ra")))
        val other = snap(
            listOf(book(1, "De lá", "b", available = 1).copy(posicaoEstanteId = 1)), listOf(loan(1, 1, "Bia", "lb")), listOf(reader(1, "Bia", "rb")),
            listOf(ShelfEntity(1, "Infantil", uid = "s")), listOf(ShelfPositionEntity(1, 1, 2, "Prateleira 1", uid = "p")),
            listOf(ReservationEntity(1, 1, "De lá", "Bia", "7A", 5, uid = "v"))
        )
        val out = merge(local, copyOf(other)).snapshot
        assertEquals(listOf("Daqui", "De lá"), out.books.map { it.title })
        val new = out.books[1]
        assertEquals(2, new.id)
        assertEquals(1, new.availableQuantity)
        assertEquals(new.id, out.loans.first { it.borrowerName == "Bia" }.bookId)
        assertEquals(new.id, out.reservations.single().bookId)
        assertEquals(out.shelfPositions.single().id, new.posicaoEstanteId)
        assertEquals(1, out.loans.first { it.borrowerName == "Ana" }.bookId)
    }

    @Test fun newestEditWinsOnEitherSide() {
        val local = snap(listOf(book(1, "Velho", "a", 10), book(2, "Novo", "b", 30)))
        val r = merge(local, copyOf(snap(listOf(book(7, "Velho corrigido", "a", 20), book(8, "Novo antigo", "b", 20)))))
        assertEquals(listOf("Velho corrigido", "Novo"), r.snapshot.books.map { it.title })
        assertEquals(1, r.report.of("Livros").updated)
        assertEquals(1, r.report.of("Livros").keptLocal)
        assertTrue(r.report.conflicts.isEmpty())
    }

    @Test fun mergingTwiceChangesNothingTheSecondTime() {
        val copy = copyOf(snap(listOf(book(1, "Capitães", available = 1)), listOf(loan(1, 1, "Ana")), listOf(reader(1, "Ana"))))
        val first = merge(snap(), copy)
        val again = merge(first.snapshot, copy)
        assertTrue(again.report.changesNothing)
        assertEquals(first.snapshot, again.snapshot)
    }

    @Test fun oldCopyWithoutDatesAsksOnlyAboutRealDifferences() {
        val local = snap(listOf(book(1, "Iracema", "a", location = "A", isbn = "9788535914849"), book(2, "Igual", "b")), readers = listOf(reader(1, "José", "r")))
        val old = copyOf(snap(listOf(book(5, "Iracema", isbn = "978-85-359-1484-9", location = "B").copy(isbn = "9788535914849"), book(6, "igual").copy(title = "Igual")), readers = listOf(reader(3, "José"))))
        val keep = merge(local, old)
        assertEquals(listOf(MergeConflict("Livro", "Iracema", "local")), keep.report.conflicts)
        assertEquals("A", keep.snapshot.books[0].location)
        assertEquals("B", merge(local, old, prefer = true).snapshot.books[0].location)
        // Decidido uma vez, não pergunta de novo.
        assertTrue(merge(keep.snapshot, old).report.conflicts.isEmpty())
    }

    @Test fun localEditMadeAfterAnOldCopyIsKeptWithoutAsking() {
        val local = snap(readers = listOf(reader(1, "Ana", "r", at = 2_000, phone = "99")))
        val r = merge(local, copyOf(snap(readers = listOf(reader(1, "Ana", phone = "11"))), createdAt = 1_000), prefer = true)
        assertEquals("99", r.snapshot.borrowers.single().phone)
        assertTrue(r.report.conflicts.isEmpty())
    }

    @Test fun returnedLoanIsNeverReopened() {
        val mineReturned = snap(listOf(book(1, "L", "a", total = 1)), listOf(loan(1, 1, "Ana", "l", at = 10, returned = 500)))
        val theirsOpen = copyOf(snap(listOf(book(1, "L", "a", total = 1, available = 0)), listOf(loan(1, 1, "Ana", "l", at = 90, due = 999))))
        val a = merge(mineReturned, theirsOpen).snapshot
        assertEquals(500L, a.loans.single().returnDate)
        assertEquals(1, a.books.single().availableQuantity)

        val mineOpen = snap(listOf(book(1, "L", "a", total = 1, available = 0)), listOf(loan(1, 1, "Ana", "l", at = 10)))
        val b = merge(mineOpen, copyOf(mineReturned)).snapshot
        assertEquals(500L, b.loans.single().returnDate)
        assertEquals(1, b.books.single().availableQuantity)
    }

    @Test fun partialReturnFromAnotherDeviceKeepsTheTotalOfCopies() {
        val local = snap(listOf(book(1, "L", "a", total = 3, available = 1)), listOf(loan(1, 1, "Ana", "l", qty = 2)))
        val other = snap(listOf(book(4, "L", "a", total = 3, available = 2)), listOf(loan(1, 4, "Ana", "l", at = 50, qty = 1), loan(2, 4, "Ana", "m", at = 50, qty = 1, returned = 50)))
        val out = merge(local, copyOf(other)).snapshot
        assertEquals(2, out.loans.sumOf { it.quantity })
        assertEquals(2, out.books.single().availableQuantity)
    }

    @Test fun ambiguousPartialReturnKeepsLocalAndReports() {
        val local = snap(listOf(book(1, "L", "a", total = 3, available = 1)), listOf(loan(1, 1, "Ana", "l", qty = 2)))
        val old = copyOf(snap(listOf(book(1, "L", total = 3, available = 2)), listOf(loan(1, 1, "Ana", qty = 1), loan(2, 1, "Ana", qty = 1, returned = 50))))
        val r = merge(local, old, prefer = true)
        assertEquals(listOf(2), r.snapshot.loans.map { it.quantity })
        assertEquals("Empréstimo", r.report.conflicts.single().kind)
    }

    @Test fun sameLastCopyLentOnBothSidesIsReported() {
        val local = snap(listOf(book(1, "Único", "a", total = 1, available = 0)), listOf(loan(1, 1, "Ana", "x")))
        val r = merge(local, copyOf(snap(listOf(book(1, "Único", "a", total = 1, available = 0)), listOf(loan(1, 1, "Bia", "y", date = 200)))))
        assertEquals(listOf("Único"), r.report.overLent)
        assertEquals(0, r.snapshot.books.single().availableQuantity)
        assertEquals(2, r.snapshot.loans.size)
    }

    @Test fun lostCopiesStayOutOfCirculation() {
        val local = snap(listOf(book(1, "L", "a", total = 5, available = 4)))
        val r = merge(local, copyOf(snap(listOf(book(1, "L", "a", total = 5, available = 3)), listOf(loan(1, 1, "Ana", "x")))))
        assertEquals(3, r.snapshot.books.single().availableQuantity)
    }

    @Test fun renamedReaderKeepsOpenLoansLinked() {
        val local = snap(listOf(book(1, "L", "a", available = 1)), listOf(loan(1, 1, "Ana", "l")), listOf(reader(1, "Ana", "r")))
        val r = merge(local, copyOf(snap(readers = listOf(reader(9, "Ana Souza", "r", at = 5)))))
        assertEquals("Ana Souza", r.snapshot.borrowers.single().name)
        assertEquals("Ana Souza", r.snapshot.loans.single().borrowerName)
    }

    @Test fun version1AddsBooksAndLoansAndKeepsTheRest() {
        val local = snap(listOf(book(1, "Daqui", "a").copy(posicaoEstanteId = 3)), readers = listOf(reader(1, "Ana", "r")),
            shelves = listOf(ShelfEntity(2, "E", uid = "s")), positions = listOf(ShelfPositionEntity(3, 2, 1, "P1", uid = "p")))
        val v1 = BackupPayload(books = listOf(book(1, "Daqui").copy(posicaoEstanteId = 77), book(2, "Outro", available = 1)), loans = listOf(loan(1, 2, "Rui")))
        val r = merge(local, v1)
        assertTrue(r.report.conflicts.isEmpty())
        assertEquals(3, r.snapshot.books.first().posicaoEstanteId)
        assertEquals(listOf("Daqui", "Outro"), r.snapshot.books.map { it.title })
        assertEquals(1, r.snapshot.borrowers.size)
        assertEquals(1, r.snapshot.shelves.size)
    }

    @Test fun historyOfDeletedBookDoesNotAttachToAnotherBook() {
        val local = snap(listOf(book(1, "Daqui", "a")))
        val r = merge(local, copyOf(snap(loans = listOf(loan(1, 1, "Ana", "l", returned = 200)))))
        assertTrue(r.snapshot.loans.single().bookId != 1)
        // E o número de um livro excluído aqui não é reaproveitado por um livro novo.
        val ghost = snap(loans = listOf(loan(1, 5, "Ana", "l", returned = 200)))
        assertEquals(6, merge(ghost, copyOf(snap(listOf(book(1, "Novo", "n"))))).snapshot.books.single().id)
    }

    @Test fun differentEditionsStaySeparate() {
        val r = merge(snap(listOf(book(1, "Dom", "a", isbn = "9788535914849"))), copyOf(snap(listOf(book(1, "Dom", "b", isbn = "9788508040827")))))
        assertEquals(2, r.snapshot.books.size)
    }

    @Test fun decidedReservationDoesNotReturnToTheQueue() {
        fun res(status: String, at: Long) = snap(listOf(book(1, "L", "a")), reservations = listOf(ReservationEntity(1, 1, "L", "Ana", "7A", 5, status, uid = "v", updatedAt = at)))
        val r = merge(res("APPROVED", 1), copyOf(res("WAITING", 50)))
        assertEquals("APPROVED", r.snapshot.reservations.single().status)
    }

    @Test fun localPhotoSurvivesACopyWithoutPhotos() {
        val local = snap(listOf(book(1, "L", "a", 1).copy(photoPath = "/foto.jpg")))
        assertEquals("/foto.jpg", merge(local, copyOf(snap(listOf(book(1, "L2", "a", 5))))).snapshot.books.single().photoPath)
    }

    @Test fun oldJsonWithoutIdentityStillReads() {
        val json = BackupFormat.toJson(snap(listOf(book(1, "L", "abc", 7)))).replace(Regex(",\"uid\":\"[^\"]*\",\"updatedAt\":\\d+"), "")
        assertFalse(json.contains("uid"))
        val read = BackupFormat.fromJson(json)!!
        assertNull(BackupFormat.validate(read))
        assertEquals("", read.books!!.single().uid)
        assertEquals(0L, read.books!!.single().updatedAt)
    }

    @Test fun lendingIsNotAnEditOfTheBook() {
        val before = snap(listOf(book(1, "L", "a", 5)))
        val lent = before.copy(books = listOf(before.books[0].afterLoan(1, 50)))
        assertEquals(5L, lent.stampedSince(before, 99).books.single().updatedAt)
        val moved = before.copy(books = listOf(before.books[0].copy(location = "Z")))
        assertEquals(99L, moved.stampedSince(before, 99).books.single().updatedAt)
    }

    @Test fun loansFollowTheReaderEvenWhenNumbersCollide() {
        val local = snap(listOf(book(1, "L", "a")), readers = listOf(reader(1, "Bia", "rb"), reader(2, "Ana", "ra")))
        val copy = copyOf(snap(
            listOf(book(1, "L", "a", available = 1)), listOf(loan(1, 1, "Ana", "l").copy(borrowerId = 1), loan(2, 1, "Rui", "m", date = 300).copy(borrowerId = 2)),
            listOf(reader(1, "Ana", "ra"), reader(2, "Rui", "rr")), reservations = listOf(ReservationEntity(1, 1, "L", "Ana", "7A", 5, borrowerId = 1, uid = "v"))
        ))
        val r = merge(local, copy)
        val byName = r.snapshot.borrowers.associate { it.name to it.id }
        assertEquals(3, byName.size)
        r.snapshot.loans.forEach { assertEquals(byName.getValue(it.borrowerName), it.borrowerId) }
        assertEquals(2, r.snapshot.reservations.single().borrowerId)
        assertTrue(merge(r.snapshot, copy).report.changesNothing)
    }

    @Test fun sameNameInAnotherClassIsAnotherPerson() {
        val local = snap(
            listOf(book(1, "L", "a", total = 3, available = 2)), listOf(loan(1, 1, "Ana", "x").copy(borrowerId = 1)),
            listOf(reader(1, "Ana", "r1", room = "7A").copy(identifier = "101"))
        )
        val copy = copyOf(snap(
            listOf(book(1, "L", "a", total = 3, available = 2)), listOf(loan(1, 1, "Ana", "y").copy(borrowerId = 1)),
            listOf(reader(1, "Ana", "r2", room = "6B").copy(identifier = "202"))
        ))
        val out = merge(local, copy).snapshot
        assertEquals(listOf("7A", "6B"), out.borrowers.map { it.classRoom })
        // Mesmo livro, mesmo nome e mesma hora, mas são duas pessoas: dois empréstimos.
        assertEquals(setOf(1, 2), out.loans.map { it.borrowerId }.toSet())
        assertEquals(1, out.books.single().availableQuantity)
    }

    @Test fun readerWhoChangedClassIsRecognizedWhenThereIsOnlyOne() {
        val r = merge(snap(readers = listOf(reader(1, "Ana", "r1", room = "7A"))), copyOf(snap(readers = listOf(reader(5, "Ana", room = "8A")))))
        assertEquals(1, r.snapshot.borrowers.size)
        assertEquals(listOf(MergeConflict("Leitor", "Ana", "turma")), r.report.conflicts)
        // Com duas Anas na cópia não dá para saber qual é: entram separadas.
        val two = copyOf(snap(readers = listOf(reader(5, "Ana", room = "8A"), reader(6, "Ana", room = "9A"))))
        assertEquals(3, merge(snap(readers = listOf(reader(1, "Ana", "r1", room = "7A"))), two).snapshot.borrowers.size)
    }

    @Test fun sameNameWithoutNumberInAnotherClassStaysSeparateUnlessALoanProvesIt() {
        fun side(id: Int, uid: String, room: String, loanAt: Long) = snap(
            listOf(book(1, "L", "a", total = 3, available = 2)), listOf(loan(1, 1, "Ana", "l$uid", date = loanAt).copy(borrowerId = id)),
            listOf(reader(id, "Ana", uid, room = room))
        )
        val apart = merge(side(1, "r1", "7A", 100), copyOf(side(4, "r2", "6B", 200))).snapshot
        assertEquals(2, apart.borrowers.size)
        assertEquals(2, apart.loans.map { it.borrowerId }.toSet().size)
        // O mesmo empréstimo nos dois aparelhos: é a mesma aluna, que mudou de turma.
        val same = merge(side(1, "r1", "7A", 100), copyOf(side(4, "r2", "8A", 100))).snapshot
        assertEquals(1, same.borrowers.size)
        assertEquals(1, same.loans.size)
    }

    @Test fun copyWithoutReaderLinkIsLinkedByName() {
        val old = copyOf(snap(listOf(book(1, "L", available = 1)), listOf(loan(1, 1, "Ana")), listOf(reader(4, "Ana"))))
        val out = merge(snap(readers = listOf(reader(7, "Bia", "b"))), old).snapshot
        assertEquals(out.borrowers.first { it.name == "Ana" }.id, out.loans.single().borrowerId)
        // A versão 1 não traz leitores: liga aos daqui.
        val v1 = BackupPayload(books = listOf(book(1, "L", available = 1)), loans = listOf(loan(1, 1, "Bia")))
        assertEquals(7, merge(snap(readers = listOf(reader(7, "Bia", "b"))), v1).snapshot.loans.single().borrowerId)
    }

    @Test fun historyOfDeletedReaderDoesNotAttachToAnotherReader() {
        val local = snap(readers = listOf(reader(3, "Bia", "b")))
        val copy = copyOf(snap(loans = listOf(loan(1, 1, "Saiu", "l", returned = 200).copy(borrowerId = 3))))
        val first = merge(local, copy).snapshot
        assertTrue(first.loans.single().borrowerId != 3)
        assertEquals("Saiu", first.loans.single().borrowerName)
        assertTrue(merge(first, copy).report.changesNothing)
    }
}
