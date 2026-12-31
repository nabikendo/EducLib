package com.example.map

import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.pdf.ReportDocument
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val SHELF_LIST_FILE = "educlib-lista-das-estantes.pdf"

/**
 * O que vai em cada prateleira, para levar na mão e ir guardando: uma estante por folha, de cima para baixo, com um espaço
 * para marcar. [only] limita aos livros que acabaram de ganhar lugar.
 */
fun shelfListPdf(shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>, now: Long, only: Set<Int>? = null): ByteArray {
    val day = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")).format(Date(now))
    val parts = shelves.sortedWith(BY_SHELF_NAME).map { shelf -> shelf to shelfContents(shelf, positions, books.filter { only == null || it.id in only }).byCell }.filter { it.second.isNotEmpty() }
    fun subtitle(cells: Map<ShelfCell, List<BookEntity>>) = "${cells.values.sumOf { it.size }.let { if (it == 1) "1 livro" else "$it livros" }} · lista de $day. Prateleira 1 é a de baixo."
    val first = parts.firstOrNull() ?: return ReportDocument("Lista das estantes", "Nenhum livro com lugar nas estantes · $day", "EducLib").build()
    val document = ReportDocument(first.first.name, subtitle(first.second), "EducLib · Lista para guardar os livros")
    parts.forEachIndexed { i, (shelf, cells) ->
        if (i > 0) document.startPart(shelf.name, subtitle(cells))
        cells.entries.sortedWith(compareBy({ it.key.column }, { -it.key.level })).forEach { (cell, list) ->
            document.heading(describeShelfCell(cell, shelf.columnCount))
            document.table(
                listOf(ReportDocument.Column("Autor", 2.6f), ReportDocument.Column("Livro", 3.8f), ReportDocument.Column("Exemplares", 1.2f, true), ReportDocument.Column("Guardado", 1.1f, true)),
                list.map { listOf(it.author.ifBlank { "–" }, it.title, "${it.totalQuantity}", "[   ]") }
            )
        }
    }
    return document.build()
}
