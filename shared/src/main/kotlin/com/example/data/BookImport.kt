package com.example.data

import com.example.network.IsbnLookup
import com.example.ui.normalizeForSearch

/** O que entra no acervo a partir de uma planilha. */
class BookImportPlan(
    val added: List<BookEntity>,
    /** Já estavam no acervo, e a planilha tem o ISBN ou o autor que faltava. */
    val completed: List<BookEntity>,
    /** Quantas linhas já estavam no acervo, contando as de [completed]. */
    val known: Int,
    /** Linhas sem ISBN, título ou autor suficientes. */
    val skipped: Int,
    /** Linhas que têm o ISBN, mas não o título ou o autor. */
    val toFind: List<BookToFind> = emptyList(),
    /** As linhas da planilha em que o ISBN não fecha a conta do dígito final, e que não têm título e autor. */
    val wrongIsbn: List<Int> = emptyList(),
    /** O Excel trocou os ISBNs por algo como 9,78E+12, e os números se perderam. */
    val shortened: Boolean = false
) {
    val isEmpty get() = added.isEmpty() && known == 0 && toFind.isEmpty()

    fun summary(): String = buildList {
        if (added.isNotEmpty()) add(if (added.size == 1) "1 livro importado." else "${added.size} livros importados.")
        if (toFind.isNotEmpty()) add(if (toFind.size == 1) "1 livro veio só com o ISBN; o EducLib busca o resto na internet." else "${toFind.size} livros vieram só com o ISBN; o EducLib busca o resto na internet.")
        if (known > 0) add(if (known == 1) "1 já estava no acervo e não foi repetido." else "$known já estavam no acervo e não foram repetidos.")
        if (completed.isNotEmpty()) add(if (completed.size == 1) "1 deles foi completado pela planilha." else "${completed.size} deles foram completados pela planilha.")
        if (wrongIsbn.isNotEmpty()) add(wrongIsbnText())
        if (skipped > 0) add(if (skipped == 1) "1 linha ficou de fora por falta de título ou autor." else "$skipped linhas ficaram de fora por falta de título ou autor.")
        if (isEmpty && wrongIsbn.isEmpty()) add(0, "Nenhum livro foi importado. Confira se a planilha tem a coluna ISBN, ou as colunas Título e Autor.")
    }.joinToString(" ")

    private fun wrongIsbnText(): String {
        val lines = wrongIsbn.take(MOST_LINES).joinToString(", ") + if (wrongIsbn.size > MOST_LINES) " e outras ${wrongIsbn.size - MOST_LINES}" else ""
        val where = if (wrongIsbn.size == 1) "A linha $lines ficou de fora" else "As linhas $lines ficaram de fora"
        return if (shortened) "$where: o Excel encurtou o ISBN (algo como 9,78E+12). Na planilha, formate essa coluna como Número, sem casas decimais, salve e importe de novo."
        else "$where: o ISBN está com algum número errado."
    }

    private companion object { const val MOST_LINES = 10 }
}

/**
 * Importação do acervo. As colunas são reconhecidas pelo título; sem títulos, valem a ordem Título, Autor, Gênero, Ano,
 * Quantidade e Localização, e o ISBN onde quer que ele esteja. Uma lista só de ISBN também serve.
 */
object BookImport {
    private enum class Field { TITLE, AUTHOR, GENRE, YEAR, QUANTITY, LOCATION, ISBN }

    fun plan(rows: List<SheetRow>, existing: List<BookEntity>): BookImportPlan {
        val filled = rows.filterNot { it.isBlank }
        val header = headerOf(filled)
        val columns = if (header >= 0) columnsOf(filled[header]) else columnsWithoutHeader(filled)
        val byIsbn = existing.mapNotNull { b -> Isbn.toIsbn13(b.isbn)?.let { it to b } }.toMap()
        val byWork = existing.groupBy { work(it.title, it.author) }

        val added = mutableListOf<BookEntity>()
        val completed = linkedMapOf<Int, BookEntity>()
        val toFind = linkedMapOf<String, BookToFind>()
        val wrongIsbn = mutableListOf<Int>()
        var shortened = false
        var known = 0
        var skipped = 0
        filled.drop(header + 1).forEach { row ->
            fun text(field: Field) = row.cell(columns[field]).trim()
            val title = text(Field.TITLE)
            val author = text(Field.AUTHOR)
            val isbn = isbnOf(text(Field.ISBN))
            val cut = row.cells.any { SHORTENED.matches(it.trim()) }
            val complete = title.isNotEmpty() && author.isNotEmpty() && !(cut && title.none(Char::isLetter))
            if (!complete && isbn == null) {
                if (cut || text(Field.ISBN).count(Char::isDigit) >= 8) { wrongIsbn += row.number; shortened = shortened || cut } else skipped++
                return@forEach
            }
            // Com ISBN diferente são edições diferentes; sem ISBN de um dos lados, vale o título com o autor.
            // Dois cadastros iguais sem ISBN recebem um cada.
            fun isbnNow(book: BookEntity) = Isbn.toIsbn13((completed[book.id] ?: book).isbn)
            val sameWork = if (complete) byWork[work(title, author)].orEmpty() else emptyList()
            val same = isbn?.let(byIsbn::get)
                ?: if (isbn == null) sameWork.firstOrNull() else sameWork.firstOrNull { isbnNow(it) == null } ?: sameWork.firstOrNull { isbnNow(it) == isbn }
            if (same != null) {
                known++
                if (same.id !in completed) {
                    val fuller = same.copy(isbn = if (same.isbn.isBlank() && isbn != null) isbn else same.isbn, author = if (same.lacksAuthor && author.isNotEmpty()) author else same.author)
                    if (fuller != same) completed[same.id] = fuller
                }
                return@forEach
            }
            val copies = (number(text(Field.QUANTITY)) ?: 1).coerceIn(1, MOST_COPIES)
            val year = number(text(Field.YEAR))?.takeIf { it in 1..9999 }
            // Numa lista feita com o leitor de código de barras, cada exemplar é uma linha.
            if (!complete) toFind[isbn!!] = toFind[isbn]?.let { it.copy(copies = (it.copies + copies).coerceAtMost(MOST_COPIES)) }
                ?: BookToFind(isbn, title, author, text(Field.GENRE), year, text(Field.LOCATION), copies)
            else added += BookEntity(
                title = title, author = author, isbn = isbn ?: text(Field.ISBN).take(20).takeIf { t -> t.any(Char::isDigit) && '+' !in t }.orEmpty(),
                genre = text(Field.GENRE), year = year ?: 0, location = text(Field.LOCATION), photoPath = null, totalQuantity = copies, availableQuantity = copies
            )
        }
        // O mesmo livro com o título numa linha e só o ISBN em outra é um só.
        val whole = added.map { book ->
            toFind.remove(book.isbn)?.let { more -> (book.totalQuantity + more.copies).coerceAtMost(MOST_COPIES).let { book.copy(totalQuantity = it, availableQuantity = it) } } ?: book
        }
        return BookImportPlan(whole, completed.values.toList(), known, skipped, toFind.values.toList(), wrongIsbn, shortened)
    }

    /** [found], que as bases acabaram de dizer, como fica no acervo: um livro novo (id 0) ou o que já estava lá, com o que faltava. */
    fun fit(found: BookEntity, books: List<BookEntity>): BookEntity {
        val same = books.firstOrNull { Isbn.toIsbn13(it.isbn) == found.isbn }
            ?: books.firstOrNull { it.isbn.isBlank() && !it.lacksAuthor && work(it.title, it.author) == work(found.title, found.author) } ?: return found
        return same.copy(
            isbn = same.isbn.ifBlank { found.isbn }, author = if (same.lacksAuthor) found.author else same.author, year = if (same.year > 0) same.year else found.year,
            genre = same.genre.ifBlank { found.genre }, pageCount = same.pageCount ?: found.pageCount
        )
    }

    /** A linha dos títulos das colunas, ou -1. Antes dela pode haver o nome da escola ou instruções. */
    private fun headerOf(rows: List<SheetRow>): Int {
        val first = rows.take(15).map(::columnsOf)
        first.indexOfFirst { Field.TITLE in it && Field.AUTHOR in it }.let { if (it >= 0) return it }
        // "Lista de ISBN da escola" também fala de ISBN: vale a última linha, que é a colada nos dados.
        val most = first.filter { Field.ISBN in it }.maxOfOrNull { it.size } ?: return -1
        return first.indexOfLast { Field.ISBN in it && it.size == most }
    }

    private fun columnsOf(row: SheetRow): Map<Field, Int> {
        val names = row.cells.map { it.normalizeForSearch() }
        val found = linkedMapOf<Field, Int>()
        fun find(field: Field, test: (String) -> Boolean) {
            names.indices.firstOrNull { it !in found.values && names[it].isNotEmpty() && test(names[it]) }?.let { found[field] = it }
        }
        find(Field.ISBN) { "isbn" in it && isbnOf(it) == null }
        if (Field.ISBN !in found) find(Field.ISBN) { it == "ean" || it == "barcode" || "codigo de barra" in it }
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
        if (isbn == null) return order.zip(others).toMap()
        // Ao lado do ISBN pode vir só a quantidade, ou o que o aplicativo de leitura anota ("EAN_13", data e hora) em toda linha.
        fun cells(c: Int) = rows.map { it.cell(c).trim() }.filter { it.isNotEmpty() }
        val titled = others.firstOrNull()?.let(::cells).orEmpty().let { t -> t.count { it.any(Char::isLetter) } * 2 > rows.size && t.distinct().size * 2 > t.size }
        if (titled) return order.zip(others).toMap() + (Field.ISBN to isbn)
        val copies = others.firstOrNull { c -> cells(c).let { v -> v.isNotEmpty() && v.all { (number(it) ?: 0) in 1..999 } } }
        return mapOf(Field.ISBN to isbn) + (copies?.let { mapOf(Field.QUANTITY to it) } ?: emptyMap())
    }

    private fun isbnOf(text: String): String? = IsbnLookup.isbnFrom(text)
    /** O Excel às vezes entrega um inteiro como "3.0". */
    private fun number(text: String): Int? = text.toIntOrNull() ?: text.replace(',', '.').toDoubleOrNull()?.takeIf { it % 1 == 0.0 && it in 0.0..1e6 }?.toInt()
    private fun work(title: String, author: String) = title.normalizeForSearch() to author.normalizeForSearch()

    private const val MOST_COPIES = 9999
    /** "9,78854E+12", ou só "78854E+12" quando a vírgula separou as colunas. */
    private val SHORTENED = Regex("(\\d[.,])?\\d+E\\+1[0-3]", RegexOption.IGNORE_CASE)
}
