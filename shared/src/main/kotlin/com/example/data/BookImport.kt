package com.example.data

import com.example.network.IsbnLookup
import com.example.ui.normalizeForSearch

/** O que entra no acervo a partir de uma planilha. */
class BookImportPlan(
    val added: List<BookEntity>,
    /** Já estavam no acervo sem ISBN, e a planilha tem. */
    val completed: List<BookEntity>,
    /** Quantas linhas já estavam no acervo, contando as de [completed]. */
    val known: Int,
    /** Linhas sem título ou sem autor. */
    val skipped: Int
) {
    val isEmpty get() = added.isEmpty() && known == 0

    fun summary(): String = buildList {
        if (added.isNotEmpty()) add(if (added.size == 1) "1 livro importado." else "${added.size} livros importados.")
        if (known > 0) add(if (known == 1) "1 já estava no acervo e não foi repetido." else "$known já estavam no acervo e não foram repetidos.")
        if (completed.isNotEmpty()) add(if (completed.size == 1) "1 deles ganhou o ISBN da planilha." else "${completed.size} deles ganharam o ISBN da planilha.")
        if (skipped > 0) add(if (skipped == 1) "1 linha ficou de fora por falta de título ou autor." else "$skipped linhas ficaram de fora por falta de título ou autor.")
    }.joinToString(" ")
}

/**
 * Importação do acervo. As colunas são reconhecidas pelo título; sem títulos, valem a ordem Título, Autor, Gênero, Ano,
 * Quantidade e Localização, e o ISBN onde quer que ele esteja.
 */
object BookImport {
    private enum class Field { TITLE, AUTHOR, GENRE, YEAR, QUANTITY, LOCATION, ISBN }

    fun plan(rows: List<SheetRow>, existing: List<BookEntity>, currentYear: Int): BookImportPlan {
        val filled = rows.filterNot { it.isBlank }
        val header = filled.take(15).indexOfFirst { row -> columnsOf(row).let { Field.TITLE in it && Field.AUTHOR in it } }
        val columns = if (header >= 0) columnsOf(filled[header]) else columnsWithoutHeader(filled)
        val byIsbn = existing.mapNotNull { b -> Isbn.toIsbn13(b.isbn)?.let { it to b } }.toMap()
        val byWork = existing.groupBy { work(it.title, it.author) }

        val added = mutableListOf<BookEntity>()
        val completed = linkedMapOf<Int, BookEntity>()
        var known = 0
        var skipped = 0
        filled.drop(header + 1).forEach { row ->
            fun text(field: Field) = row.cell(columns[field]).trim()
            val title = text(Field.TITLE)
            val author = text(Field.AUTHOR)
            if (title.isEmpty() || author.isEmpty()) { skipped++; return@forEach }
            val isbn = isbnOf(text(Field.ISBN))
            // Com ISBN diferente são edições diferentes; sem ISBN de um dos lados, vale o título com o autor.
            // Dois cadastros iguais sem ISBN recebem um cada.
            fun isbnNow(book: BookEntity) = Isbn.toIsbn13((completed[book.id] ?: book).isbn)
            val sameWork = byWork[work(title, author)].orEmpty()
            val same = isbn?.let(byIsbn::get)
                ?: if (isbn == null) sameWork.firstOrNull() else sameWork.firstOrNull { isbnNow(it) == null } ?: sameWork.firstOrNull { isbnNow(it) == isbn }
            if (same != null) {
                known++
                if (isbn != null && same.isbn.isBlank() && same.id !in completed) completed[same.id] = same.copy(isbn = isbn)
                return@forEach
            }
            val copies = (number(text(Field.QUANTITY)) ?: 1).coerceIn(1, 9999)
            added += BookEntity(
                title = title, author = author, isbn = isbn ?: text(Field.ISBN).take(20).takeIf { t -> t.any(Char::isDigit) && '+' !in t }.orEmpty(),
                genre = text(Field.GENRE).ifEmpty { "Outros" }, year = number(text(Field.YEAR)) ?: currentYear,
                location = text(Field.LOCATION).ifEmpty { "Geral" }, photoPath = null, totalQuantity = copies, availableQuantity = copies
            )
        }
        return BookImportPlan(added, completed.values.toList(), known, skipped)
    }

    private fun columnsOf(row: SheetRow): Map<Field, Int> {
        val names = row.cells.map { it.normalizeForSearch() }
        val found = linkedMapOf<Field, Int>()
        fun find(field: Field, test: (String) -> Boolean) {
            names.indices.firstOrNull { it !in found.values && names[it].isNotEmpty() && test(names[it]) }?.let { found[field] = it }
        }
        find(Field.ISBN) { "isbn" in it }
        find(Field.TITLE) { "titulo" in it || it == "title" || it == "livro" || it == "nome do livro" }
        find(Field.AUTHOR) { "autor" in it || it == "author" }
        find(Field.GENRE) { "genero" in it || "categoria" in it || it == "genre" }
        find(Field.YEAR) { "ano" in it.split(' ') || it == "year" }
        find(Field.QUANTITY) { "quantidade" in it || "qtd" in it || "quantity" in it || "exemplares" in it || "total" in it }
        find(Field.LOCATION) { "localizacao" in it || it == "location" }
        return found
    }

    private fun columnsWithoutHeader(rows: List<SheetRow>): Map<Field, Int> {
        val width = rows.maxOfOrNull { it.cells.size } ?: 0
        val isbn = (0 until width).firstOrNull { c -> rows.count { isbnOf(it.cell(c)) != null } * 2 > rows.size }
        val others = (0 until width).filter { it != isbn }
        val order = listOf(Field.TITLE, Field.AUTHOR, Field.GENRE, Field.YEAR, Field.QUANTITY, Field.LOCATION)
        return order.zip(others).toMap() + (isbn?.let { mapOf(Field.ISBN to it) } ?: emptyMap())
    }

    private fun isbnOf(text: String): String? = IsbnLookup.isbnFrom(text)
    /** O Excel às vezes entrega um inteiro como "3.0". */
    private fun number(text: String): Int? = text.toIntOrNull() ?: text.replace(',', '.').toDoubleOrNull()?.takeIf { it % 1 == 0.0 && it in 0.0..1e6 }?.toInt()
    private fun work(title: String, author: String) = title.normalizeForSearch() to author.normalizeForSearch()
}
