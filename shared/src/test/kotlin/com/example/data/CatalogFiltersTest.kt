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

    private fun shelfBook(
        id: Int, title: String, author: String = "Autor", genre: String = "Aventura",
        audience: String = "Geral", type: String = "Literário", pages: Int? = null
    ) = BookEntity(
        id = id, title = title, author = author, genre = genre, year = 2024, location = "", photoPath = null,
        totalQuantity = 1, availableQuantity = 1, publicoAlvo = audience, tipoObra = type, pageCount = pages
    )

    private val shelf = listOf(
        shelfBook(1, "Cabra", audience = "Infantil", pages = 48),
        shelfBook(2, "Abismo", author = "Zélia", audience = "Adulto", pages = 300, genre = "Suspense"),
        shelfBook(3, "Barco", author = "Ana", pages = null, type = "Didático"),
        shelfBook(4, "Dente", audience = "Infanto-Juvenil", pages = 180)
    )

    @Test
    fun bookLengthUsesPageLimits() {
        assertEquals(null, BookLength.of(null))
        assertEquals(null, BookLength.of(0))
        assertEquals(BookLength.SHORT, BookLength.of(120))
        assertEquals(BookLength.MEDIUM, BookLength.of(121))
        assertEquals(BookLength.MEDIUM, BookLength.of(250))
        assertEquals(BookLength.LONG, BookLength.of(251))
    }

    @Test
    fun emptyFilterKeepsAllSortedByTitle() {
        assertEquals(listOf(2, 3, 1, 4), applyCatalogFilter(shelf, CatalogFilter()).map { it.id })
        assertEquals(0, CatalogFilter().activeCount)
    }

    @Test
    fun audienceFilterKeepsGeneralBooks() {
        val result = applyCatalogFilter(shelf, CatalogFilter(audiences = setOf("Infantil")))
        assertEquals(listOf(3, 1), result.map { it.id })
    }

    @Test
    fun lengthFilterKeepsBooksWithoutPages() {
        val result = applyCatalogFilter(shelf, CatalogFilter(lengths = setOf(BookLength.SHORT)))
        assertEquals(listOf(3, 1), result.map { it.id })
    }

    @Test
    fun criteriaCombineWithAnd() {
        val filter = CatalogFilter(genres = setOf("Aventura"), workTypes = setOf("Literário"))
        assertEquals(listOf(1, 4), applyCatalogFilter(shelf, filter).map { it.id })
        assertEquals(2, filter.activeCount)
    }

    @Test
    fun sortsByAuthorLoansAndNewest() {
        assertEquals(listOf(3, 1, 4, 2), applyCatalogFilter(shelf, CatalogFilter(sort = BookSort.AUTHOR)).map { it.id })
        val loans = mapOf(4 to 5, 2 to 1)
        assertEquals(listOf(4, 2, 3, 1), applyCatalogFilter(shelf, CatalogFilter(sort = BookSort.MOST_LOANED), loans).map { it.id })
        assertEquals(listOf(4, 3, 2, 1), applyCatalogFilter(shelf, CatalogFilter(sort = BookSort.NEWEST)).map { it.id })
    }
}
