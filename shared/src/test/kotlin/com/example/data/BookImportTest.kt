package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookImportTest {
    private fun rows(text: String, name: String = "livros.csv") = SpreadsheetReader.read(name, text.trimIndent().toByteArray()).single().rows
    private fun plan(text: String, vararg existing: BookEntity) = BookImport.plan(rows(text), existing.toList(), 2026)
    private fun book(id: Int, title: String, author: String, isbn: String = "") =
        BookEntity(id = id, title = title, author = author, isbn = isbn, genre = "Romance", year = 1937, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1)

    @Test fun keepsTheIsbn_whereverTheColumnIs() {
        val p = plan("""
            ISBN;Título;Autor;Gênero;Ano;Quantidade;Localização
            978-85-359-1484-9;Dom Casmurro;Machado de Assis;Romance;1899;3;Corredor B
            8535914846;Outro;Alguém;;;;
            9,78854E+12;Estragado no Excel;Alguém;;;;
        """)
        val dom = p.added.first()
        assertEquals(listOf("9788535914849", "Romance", 1899, 3, 3, "Corredor B"), listOf(dom.isbn, dom.genre, dom.year, dom.totalQuantity, dom.availableQuantity, dom.location))
        assertEquals(listOf("9788535914849", "Outros", 2026, 1, "Geral"), p.added[1].let { listOf(it.isbn, it.genre, it.year, it.totalQuantity, it.location) })
        assertEquals("", p.added[2].isbn)
    }

    @Test fun theOldLayoutAndTheAppsOwnExportStillWork() {
        val old = plan("Titulo,Autor,Genero,Ano,Quantidade,Localizacao\n\"Capitães, da Areia\",Jorge Amado,Romance,1937,2,B1\n,Sem Título,,,,\nSem Autor,,,,,")
        assertEquals("Capitães, da Areia", old.added.single().title); assertEquals(2, old.skipped)
        val own = plan("ID,Titulo,Autor,Genero,Ano,Quantidade Total,Quantidade Disponivel,Localizacao,ISBN\n7,Iracema,José de Alencar,Romance,1865,4,1,C2,9788535914849").added.single()
        assertEquals(listOf("Iracema", 4, "C2", "9788535914849"), listOf(own.title, own.totalQuantity, own.location, own.isbn))
    }

    @Test fun withoutTitles_theOrderCounts_andTheIsbnIsRecognised() {
        val p = plan("9788535914849,Dom Casmurro,Machado de Assis,Romance,1899,2\n9780306406157,Outro Livro,Fulana,Poesia,2001,1")
        assertEquals(listOf("Dom Casmurro", "Outro Livro"), p.added.map { it.title })
        assertEquals(listOf("9788535914849", "9780306406157"), p.added.map { it.isbn }); assertEquals(listOf(1899, 2001), p.added.map { it.year })
    }

    @Test fun importingAgain_completesTheIsbn_insteadOfRepeating() {
        val sheet = "Titulo,Autor,ISBN\nDom Casmurro,Machado de Assis,9788535914849\nIracema,José de Alencar,9780306406157"
        val p = plan(sheet, book(1, "dom casmurro", "MACHADO DE ASSIS"), book(2, "Iracema", "Jose de Alencar", "978-0-306-40615-7"))
        assertTrue(p.added.isEmpty()); assertEquals(2, p.known); assertEquals(listOf(1 to "9788535914849"), p.completed.map { it.id to it.isbn })
        assertEquals("2 já estavam no acervo e não foram repetidos. 1 deles ganhou o ISBN da planilha.", p.summary())
    }

    @Test fun anotherEditionIsAnotherBook_andTwinsGetOneIsbnEach() {
        val sheet = "Titulo,Autor,ISBN\nDom Casmurro,Machado de Assis,9788535914849\nDom Casmurro,Machado de Assis,9780306406157"
        assertEquals(listOf("9780306406157"), plan(sheet, book(1, "Dom Casmurro", "Machado de Assis", "9788535914849")).added.map { it.isbn })
        val twins = plan(sheet, book(1, "Dom Casmurro", "Machado de Assis"), book(2, "Dom Casmurro", "Machado de Assis"))
        assertTrue(twins.added.isEmpty()); assertEquals(listOf("9788535914849", "9780306406157"), twins.completed.map { it.isbn })
    }

    @Test fun aSheetThatIsNotAboutBooksBringsNothing() {
        assertTrue(plan("Nome\nAna\nBia").isEmpty)
    }
}
