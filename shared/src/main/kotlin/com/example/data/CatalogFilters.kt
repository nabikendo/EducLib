package com.example.data

/*
 * Filtro por situação e paginação do acervo, sem Android nem banco.
 * Regras puras: a tela decide o que mostrar com estas funções.
 */

enum class BookStatusFilter { ALL, AVAILABLE, BORROWED, RESERVED }

/**
 * Situação de um livro para o filtro:
 * - DISPONÍVEL: há exemplar livre.
 * - EMPRESTADO: há exemplar fora (disponíveis menores que o total).
 * - RESERVADO: há reservas em espera para o livro.
 * Um livro pode aparecer em mais de uma situação ao mesmo tempo.
 */
fun BookEntity.matches(filter: BookStatusFilter, waitingReservations: Int): Boolean = when (filter) {
    BookStatusFilter.ALL -> true
    BookStatusFilter.AVAILABLE -> availableQuantity > 0
    BookStatusFilter.BORROWED -> availableQuantity < totalQuantity
    BookStatusFilter.RESERVED -> waitingReservations > 0
}

/** Filtra os livros por situação. As reservas em espera são contadas por bookId. */
fun filterBooks(
    books: List<BookEntity>,
    filter: BookStatusFilter,
    reservations: List<ReservationEntity>
): List<BookEntity> {
    if (filter == BookStatusFilter.ALL) return books
    val waitingByBook = reservations
        .filter { it.status == ReservationEntity.STATUS_WAITING }
        .groupingBy { it.bookId }
        .eachCount()
    return books.filter { it.matches(filter, waitingByBook[it.id] ?: 0) }
}

/** Uma página de itens. [page] começa em 0. */
data class Page<T>(val items: List<T>, val page: Int, val totalPages: Int)

/** Divide a lista em páginas. Página fora do intervalo cai na última página disponível. */
fun <T> paginate(items: List<T>, page: Int, pageSize: Int): Page<T> {
    require(pageSize > 0) { "pageSize deve ser maior que zero" }
    val totalPages = maxOf(1, (items.size + pageSize - 1) / pageSize)
    val safePage = page.coerceIn(0, totalPages - 1)
    val from = safePage * pageSize
    val to = minOf(items.size, from + pageSize)
    return Page(if (from < to) items.subList(from, to) else emptyList(), safePage, totalPages)
}
