package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CatalogFiltersTest {
    private fun book(id: Int, total: Int, available: Int) = BookEntity(
        id = id, title = "Livro $id", author = "Autor", genre = "Ficção", year = 2024,
        location = "", photoPath = null, totalQuantity = total, availableQuantity = available, posicaoEstanteId = null
    )

    private fun waiting(bookId: Int) = ReservationEntity(
        bookId = bookId, bookTitle = "Livro $bookId", borrowerName = "Leitor", borrowerClass = "Aluno - 5º A"
    )

    private val books = listOf(
        book(1, total = 2, available = 2), // disponível
        book(2, total = 2, available = 1), // emprestado e disponível
        book(3, total = 1, available = 0), // emprestado sem exemplar livre
        book(4, total = 1, available = 1)  // disponível com reserva
    )
    private val reservations = listOf(waiting(bookId = 4), waiting(bookId = 3))

    @Test
    fun allKeepsEveryBook() {
        assertEquals(listOf(1, 2, 3, 4), filterBooks(books, BookStatusFilter.ALL, reservations).map { it.id })
    }

    @Test
    fun availableMeansAtLeastOneFreeCopy() {
        assertEquals(listOf(1, 2, 4), filterBooks(books, BookStatusFilter.AVAILABLE, reservations).map { it.id })
    }

    @Test
    fun borrowedMeansSomeCopyIsOut() {
        assertEquals(listOf(2, 3), filterBooks(books, BookStatusFilter.BORROWED, reservations).map { it.id })
    }

    @Test
    fun reservedMeansWaitingReservationsExist() {
        assertEquals(listOf(3, 4), filterBooks(books, BookStatusFilter.RESERVED, reservations).map { it.id })
    }

    @Test
    fun approvedOrRejectedReservationsDoNotCountAsWaiting() {
        val notWaiting = listOf(waiting(bookId = 1).copy(status = ReservationEntity.STATUS_APPROVED))
        assertEquals(emptyList<Int>(), filterBooks(books, BookStatusFilter.RESERVED, notWaiting).map { it.id })
    }

    @Test
    fun paginateSplitsAndKeepsOrder() {
        val items = (1..7).toList()
        val first = paginate(items, page = 0, pageSize = 3)
        assertEquals(listOf(1, 2, 3), first.items)
        assertEquals(3, first.totalPages)
        assertEquals(listOf(7), paginate(items, page = 2, pageSize = 3).items)
    }

    @Test
    fun pageOutOfRangeFallsBackToLastPage() {
        val page = paginate((1..7).toList(), page = 99, pageSize = 3)
        assertEquals(2, page.page)
        assertEquals(listOf(7), page.items)
    }

    @Test
    fun emptyListHasOneEmptyPage() {
        val page = paginate(emptyList<Int>(), page = 5, pageSize = 10)
        assertEquals(0, page.page)
        assertEquals(1, page.totalPages)
        assertEquals(emptyList<Int>(), page.items)
    }

    @Test
    fun pageSizeMustBePositive() {
        assertThrows(IllegalArgumentException::class.java) { paginate(listOf(1), page = 0, pageSize = 0) }
    }
}
