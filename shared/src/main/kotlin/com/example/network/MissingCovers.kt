package com.example.network

import com.example.data.BookEntity
import com.example.data.Isbn
import com.example.data.knownAuthor

/** [cover] é a capa, ou null. [bases] diz quantas bases responderam à última busca: sem capa e com zero, é falta de internet. */
class CoverAnswer<out T : Any>(val cover: T?, val bases: Int)

/**
 * Uma capa para [book], sem perguntar nada a ninguém: a primeira que [download] conseguir baixar. Os endereços montados pelo
 * ISBN vão antes por serem um pedido só; as bases de busca limitam quantos aceitam por minuto. Pelo título, só vale a mesma
 * obra do mesmo autor.
 */
suspend fun <T : Any> findCover(
    book: BookEntity, search: suspend (String) -> SearchOutcome = BookSearch::search, download: suspend (String) -> T?
): CoverAnswer<T> {
    val tried = mutableSetOf<String>()
    suspend fun first(options: List<CoverOption>): T? = options.filter { tried.add(it.url) }.firstNotNullOfOrNull { download(it.url) }
    val isbn = Isbn.toIsbn13(book.isbn)
    var bases = 0
    if (isbn != null) {
        first(BookSearch.directCovers(isbn).reversed())?.let { return CoverAnswer(it, 1) }
        val found = search(isbn)
        bases = found.reached
        first(found.matches.flatMap { it.covers })?.let { return CoverAnswer(it, bases) }
    }
    if (book.title.isNotBlank()) {
        val author = knownAuthor(book.author)
        val found = search("${book.title} $author".trim())
        bases = found.reached
        first(found.matches.filter { BookSearch.sameWork(it, book.title, author) }.flatMap { it.covers })?.let { return CoverAnswer(it, bases) }
    }
    return CoverAnswer(null, bases)
}
