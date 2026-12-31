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

/** Valores de público gravados no livro. "Geral" quer dizer todas as idades. */
object BookAudiences {
    const val GENERAL = "Geral"
    val all = listOf(GENERAL, "Infantil", "Infanto-Juvenil", "Jovem Adulto", "Adulto")
    fun label(value: String): String = when (value) {
        GENERAL -> "Todas as idades"
        "Infanto-Juvenil" -> "Infantojuvenil"
        "Jovem Adulto" -> "Jovem"
        else -> value
    }
}

/** Gêneros oferecidos no cadastro. O computador aceita outros, e eles valem do mesmo jeito. */
object BookGenres {
    val all = listOf(
        "Ficção Científica", "Literatura Clássica", "História", "Poesia", "Didáticos", "Romance", "Mistério",
        "Infantil", "Quadrinhos", "Biografia", "Ciências", "Outros"
    )
    /** Até a 17.10, todo livro novo do celular nascia com este gênero: pode não ter sido escolha de ninguém. */
    const val OLD_DEFAULT = "Literatura Clássica"
}

/** Valores de tipo de obra gravados no livro. */
object BookWorkTypes {
    val all = listOf("Literário", "Didático", "Referência", "Técnico")
}

/** Tamanho do livro pelo número de páginas. */
enum class BookLength(val label: String) {
    SHORT("Curto"), MEDIUM("Médio"), LONG("Longo");

    companion object {
        const val SHORT_MAX = 120
        const val MEDIUM_MAX = 250

        /** Nulo quando o número de páginas não foi informado. */
        fun of(pages: Int?): BookLength? = when {
            pages == null || pages <= 0 -> null
            pages <= SHORT_MAX -> SHORT
            pages <= MEDIUM_MAX -> MEDIUM
            else -> LONG
        }
    }
}

enum class BookSort(val label: String) {
    TITLE("Título"), AUTHOR("Autor"), MOST_LOANED("Mais emprestados"), NEWEST("Adicionados por último")
}

/**
 * Filtros do Acervo. Cada conjunto vazio quer dizer "sem filtro" naquele critério.
 * Livros "Geral" entram em qualquer filtro de público, e livros sem páginas entram em qualquer tamanho.
 */
data class CatalogFilter(
    val audiences: Set<String> = emptySet(),
    val genres: Set<String> = emptySet(),
    val workTypes: Set<String> = emptySet(),
    val lengths: Set<BookLength> = emptySet(),
    val sort: BookSort = BookSort.TITLE
) {
    /** Quantos critérios estão ligados, sem contar a ordenação. */
    val activeCount: Int get() = listOf(audiences, genres, workTypes, lengths).count { it.isNotEmpty() }
}

fun BookEntity.matches(filter: CatalogFilter): Boolean {
    if (filter.audiences.isNotEmpty() && publicoAlvo != BookAudiences.GENERAL && publicoAlvo !in filter.audiences) return false
    if (filter.genres.isNotEmpty() && genre !in filter.genres) return false
    if (filter.workTypes.isNotEmpty() && tipoObra !in filter.workTypes) return false
    if (filter.lengths.isNotEmpty()) {
        val length = BookLength.of(pageCount)
        if (length != null && length !in filter.lengths) return false
    }
    return true
}

/** Aplica os filtros e a ordenação. [loanCounts] é o número de empréstimos por id de livro. */
fun applyCatalogFilter(
    books: List<BookEntity>,
    filter: CatalogFilter,
    loanCounts: Map<Int, Int> = emptyMap()
): List<BookEntity> {
    val byTitle = compareBy<BookEntity> { it.title.lowercase() }
    val comparator = when (filter.sort) {
        BookSort.TITLE -> byTitle
        BookSort.AUTHOR -> compareBy<BookEntity>({ it.lacksAuthor }, { it.author.lowercase() }).then(byTitle)
        BookSort.MOST_LOANED -> compareByDescending<BookEntity> { loanCounts[it.id] ?: 0 }.then(byTitle)
        BookSort.NEWEST -> compareByDescending<BookEntity> { it.id }
    }
    return books.filter { it.matches(filter) }.sortedWith(comparator)
}
