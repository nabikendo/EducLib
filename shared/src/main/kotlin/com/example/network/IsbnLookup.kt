package com.example.network

import com.example.data.BookEntity
import com.example.data.Isbn

/**
 * Cadastro pelo código de barras: o que a câmera (ou o leitor USB) leu vira um ISBN, e o ISBN vira
 * título, autor, ano, páginas e capa pelas bases abertas do [BookSearch]. Sem internet ou sem
 * resultado, o ISBN fica no cadastro e o resto é preenchido à mão.
 *
 * Fica fora das telas para o Android e o computador darem as mesmas respostas.
 */
object IsbnLookup {

    /**
     * O ISBN de 13 dígitos dentro do texto lido, ou null se não houver um.
     *
     * Aceita o que os leitores costumam entregar: só os 13 dígitos do EAN, o ISBN-10 com hífens,
     * o prefixo "ISBN", e o EAN com o código extra de 2 ou 5 dígitos (preço) colado ao fim, que
     * alguns leitores USB digitam junto ("978853591484951990").
     */
    fun isbnFrom(code: String): String? {
        val text = code.trim().removePrefix("ISBN").removePrefix("isbn").trim().removePrefix(":").trim()
        Isbn.toIsbn13(text)?.let { return it.takeIf(::isBookland) }
        val digits = text.filter { it.isDigit() }
        if (text.all { it.isDigit() || it == '-' || it == ' ' } && digits.length in setOf(15, 18)) {
            return Isbn.toIsbn13(digits.take(13))?.takeIf(::isBookland)
        }
        return null
    }

    /** Todo ISBN de 13 dígitos começa com 978 ou 979; os outros EAN válidos são códigos de produto. */
    private fun isBookland(isbn13: String) = isbn13.startsWith("978") || isbn13.startsWith("979")

    /** O que fazer com o código lido, depois da busca. */
    sealed interface Result {
        /** Achou o livro: preencher o cadastro. */
        data class Found(val isbn: String, val match: BookMatch) : Result
        /** Nenhuma base conhece este ISBN: fica o ISBN, o resto é à mão. */
        data class NotFound(val isbn: String) : Result
        /** Nenhuma base respondeu: fica o ISBN, o resto é à mão. */
        data class Offline(val isbn: String) : Result
        /** O código lido não é um ISBN (código de produto, etiqueta, QR). */
        data class NotIsbn(val code: String) : Result
    }

    /** Decide a partir do código e do resultado da busca. Separado da rede para ser testado. */
    fun decide(code: String, outcome: SearchOutcome?): Result {
        val isbn = isbnFrom(code) ?: return Result.NotIsbn(code.trim())
        if (outcome == null || (outcome.reached == 0 && outcome.matches.isEmpty())) return Result.Offline(isbn)
        val match = outcome.matches.firstOrNull { it.isbn13 == null || it.isbn13 == isbn } ?: return Result.NotFound(isbn)
        return Result.Found(isbn, match.copy(isbn13 = isbn))
    }

    /** Lê o código e busca o livro. [search] só é trocado nos testes. */
    suspend fun lookup(code: String, search: suspend (String) -> SearchOutcome = BookSearch::search): Result {
        val isbn = isbnFrom(code) ?: return Result.NotIsbn(code.trim())
        return decide(isbn, search(isbn))
    }

    /** Livro do acervo com o mesmo ISBN, fora o que está sendo editado. */
    fun inCollection(isbn: String, books: List<BookEntity>, editingId: Int? = null): BookEntity? =
        books.firstOrNull { it.id != editingId && Isbn.toIsbn13(it.isbn) == isbn }

    /** Frase para a pessoa. Igual no celular e no computador. */
    fun message(result: Result, existing: BookEntity? = null): String {
        val base = when (result) {
            is Result.Found -> "Dados preenchidos pelo ISBN ${result.isbn}. Confira antes de salvar."
            is Result.NotFound -> "Nenhuma base conhece o ISBN ${result.isbn}. Ele ficou no cadastro; preencha o resto à mão."
            is Result.Offline -> "Sem resposta das bases de livros (confira a internet). O ISBN ${result.isbn} ficou no cadastro; preencha o resto à mão."
            is Result.NotIsbn -> "Este código não é um ISBN. Leia o código de barras de trás do livro, o que começa com 978 ou 979."
        }
        val repeated = existing?.let {
            " Este ISBN já está no acervo: “${it.title}”, com ${it.totalQuantity} " +
                (if (it.totalQuantity == 1) "exemplar" else "exemplares") + ". Para somar exemplares, edite esse cadastro."
        }.orEmpty()
        return base + repeated
    }
}
