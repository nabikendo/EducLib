package com.example.tools

import com.example.data.BookEntity
import com.example.data.csvCell
import com.example.desk.Scanned
import com.example.desk.readCode

/** O que aconteceu com um código lido. */
sealed interface InventoryHit {
    data class Found(val book: BookEntity) : InventoryHit
    data class Again(val book: BookEntity) : InventoryHit
    data class WrongPlace(val book: BookEntity) : InventoryHit
    data class Unknown(val message: String) : InventoryHit
}

/**
 * Conferência de uma estante (ou do acervo inteiro, com [expected] sendo todos os livros). Um livro com
 * todos os exemplares emprestados não está faltando: está com alguém.
 */
data class Inventory(val expected: List<BookEntity>, val all: List<BookEntity>, val seen: List<Int> = emptyList(), val elsewhere: List<Int> = emptyList()) {
    private val expectedIds = expected.map { it.id }.toSet()
    val found get() = expected.filter { it.id in seen }
    val away get() = expected.filter { it.id !in seen && it.availableQuantity <= 0 }
    val missing get() = expected.filter { it.id !in seen && it.availableQuantity > 0 }
    val misplaced get() = all.filter { it.id in elsewhere }

    fun mark(book: BookEntity): Pair<Inventory, InventoryHit> = when {
        book.id in seen || book.id in elsewhere -> this to InventoryHit.Again(book)
        book.id in expectedIds -> copy(seen = seen + book.id) to InventoryHit.Found(book)
        else -> copy(elsewhere = elsewhere + book.id) to InventoryHit.WrongPlace(book)
    }

    fun unmark(id: Int) = copy(seen = seen - id, elsewhere = elsewhere - id)

    fun scan(code: String): Pair<Inventory, InventoryHit> = when (val hit = readCode(code, emptyList(), all)) {
        is Scanned.Title -> mark(hit.book)
        is Scanned.Ambiguous -> this to InventoryHit.Unknown(hit.what)
        else -> this to InventoryHit.Unknown("O código $code não é de nenhum livro cadastrado.")
    }

    fun csv(): String {
        fun rows(status: String, books: List<BookEntity>) = books.sortedBy { it.title.lowercase() }.map { b -> listOf(status, b.title, b.author, b.isbn, b.location).joinToString(";") { csvCell(it) } }
        return "\uFEFF" + (listOf("Situação;Livro;Autor;ISBN;Onde fica") + rows("Faltando", missing) + rows("Fora do lugar", misplaced) + rows("Emprestado", away) + rows("Encontrado", found)).joinToString("\r\n") + "\r\n"
    }
}
