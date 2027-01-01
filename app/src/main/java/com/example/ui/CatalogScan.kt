package com.example.ui

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.desk.ScanReply
import com.example.desk.Scanned
import com.example.desk.readCode
import com.example.network.IsbnLookup

/** Quantos exemplares há para emprestar. */
internal fun availabilityText(book: BookEntity): String = when {
    book.totalQuantity == 0 -> "Sem exemplares"
    book.availableQuantity <= 0 -> "Esgotado"
    book.availableQuantity != book.totalQuantity -> "${book.availableQuantity} de ${book.totalQuantity} disponíveis"
    book.availableQuantity == 1 -> "1 disponível"
    else -> "${book.availableQuantity} disponíveis"
}

/**
 * O que a câmera do Acervo mostra depois de um código: o livro, com o botão de emprestar, ou o caminho para quem leu um
 * código que o acervo não conhece. [onSearch] leva o código para o campo de busca.
 */
internal fun catalogReply(
    code: String, borrowers: List<BorrowerEntity>, books: List<BookEntity>,
    onLend: (BookEntity) -> Unit, onOpen: (BookEntity) -> Unit, onRegister: (String) -> Unit, onSearch: (String) -> Unit
): ScanReply = when (val read = readCode(code, borrowers, books)) {
    is Scanned.Title -> read.book.let { book ->
        if (book.availableQuantity > 0) ScanReply(book.title, availabilityText(book), book = book, next = NEXT, action = ScanReply.Action("Emprestar") { onLend(book) }, onOpen = { onOpen(book) })
        else ScanReply(book.title, availabilityText(book), ScanReply.Kind.AGAIN, book, NEXT, action = ScanReply.Action("Ver ficha") { onOpen(book) }, onOpen = { onOpen(book) })
    }
    is Scanned.Reader -> ScanReply(read.borrower.name, "Esta é uma carteirinha. Aqui a câmera procura livros.", ScanReply.Kind.AGAIN)
    is Scanned.Ambiguous -> ScanReply("Mais de um livro com este código", "Escolha na lista qual é o certo.", ScanReply.Kind.AGAIN, next = NEXT, action = ScanReply.Action("Ver a lista") { onSearch(code) })
    Scanned.Unknown -> IsbnLookup.isbnFrom(code).let { isbn ->
        if (isbn != null) ScanReply("Livro fora do acervo", "ISBN $isbn", ScanReply.Kind.PROBLEM, next = NEXT, action = ScanReply.Action("Cadastrar") { onRegister(isbn) })
        else ScanReply("Código sem cadastro", "“${code.take(40)}” não é de nenhum livro do acervo.", ScanReply.Kind.PROBLEM, next = NEXT)
    }
}

private const val NEXT = "Para ver outro livro, aponte para o código dele"
