package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookImportTest {
    private fun rows(text: String, name: String = "livros.csv") = SpreadsheetReader.read(name, text.trimIndent().toByteArray()).single().rows
    private fun plan(text: String, vararg existing: BookEntity) = BookImport.plan(rows(text), existing.toList())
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
        // O que a planilha não diz fica sem dizer: nada de gênero, ano ou lugar inventado.
        assertEquals(listOf("9788535914849", "", 0, 1, ""), p.added[1].let { listOf(it.isbn, it.genre, it.year, it.totalQuantity, it.location) })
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
        assertEquals("2 já estavam no acervo e não foram repetidos. 1 deles foi completado pela planilha.", p.summary())
    }

    @Test fun anotherEditionIsAnotherBook_andTwinsGetOneIsbnEach() {
        val sheet = "Titulo,Autor,ISBN\nDom Casmurro,Machado de Assis,9788535914849\nDom Casmurro,Machado de Assis,9780306406157"
        assertEquals(listOf("9780306406157"), plan(sheet, book(1, "Dom Casmurro", "Machado de Assis", "9788535914849")).added.map { it.isbn })
        val twins = plan(sheet, book(1, "Dom Casmurro", "Machado de Assis"), book(2, "Dom Casmurro", "Machado de Assis"))
        assertTrue(twins.added.isEmpty()); assertEquals(listOf("9788535914849", "9780306406157"), twins.completed.map { it.isbn })
    }

    @Test fun aSheetThatIsNotAboutBooksBringsNothing() {
        val p = plan("Nome\nAna\nBia")
        assertTrue(p.isEmpty); assertTrue(p.summary(), p.summary().startsWith("Nenhum livro foi importado."))
    }

    private val a = "9788535914849"
    private val b = "9780306406157"

    @Test fun aListOfNothingButIsbns_goesToTheSearch() {
        listOf("$a\n$b", "ISBN\n$a\n$b", "Lista de ISBN da escola\nISBN\n$a\n$b", "Código de barras\n$a\n$b", "Escola X\n\nISBN-13;Observação\n$a;\n$b;novo").forEach { sheet ->
            val p = plan(sheet)
            assertEquals(sheet, listOf(a, b), p.toFind.map { it.isbn }); assertTrue(sheet, p.added.isEmpty()); assertEquals(sheet, 0, p.skipped)
        }
        assertEquals("2 livros vieram só com o ISBN; o EducLib busca o resto na internet.", plan("$a\n$b").summary())
    }

    @Test fun theScannerListCountsCopies_andKeepsWhatElseItSays() {
        // Um exemplar por linha, como o leitor de código anota.
        assertEquals(listOf(a to 3, b to 1), plan("$a\n$b\n$a\n$a").toFind.map { it.isbn to it.copies })
        assertEquals(listOf(a to 5, b to 2), plan("$a,5\n$b,2").toFind.map { it.isbn to it.copies })
        // O tipo do código e a hora da leitura não são título nem autor.
        val app = plan("$a,EAN_13,2026-03-02 10:11\n$b,EAN_13,2026-03-02 10:12\n$a,EAN_13,2026-03-02 10:13")
        assertEquals(listOf(a to 2, b to 1), app.toFind.map { it.isbn to it.copies }); assertTrue(app.added.isEmpty())
        val rich = plan("ISBN;Título;Autor;Gênero;Localização;Quantidade\n$a;Dom Casmurro;;Romance;B1;4").toFind.single()
        assertEquals(BookToFind(a, "Dom Casmurro", "", "Romance", null, "B1", 4), rich)
    }

    @Test fun theSameBookWithAndWithoutItsTitle_isOne() {
        val p = plan("ISBN;Título;Autor;Quantidade\n$a;Dom Casmurro;Machado de Assis;2\n$a;;;1\n$b;;;1")
        assertEquals(listOf(3), p.added.map { it.totalQuantity }); assertEquals(3, p.added.single().availableQuantity); assertEquals(listOf(b), p.toFind.map { it.isbn })
    }

    @Test fun whatIsAlreadyHereIsNotSearched() {
        val p = plan("$a\n$b", book(1, "Dom Casmurro", "Machado de Assis", "978-85-359-1484-9"))
        assertEquals(1, p.known); assertEquals(listOf(b), p.toFind.map { it.isbn })
        // A planilha com o autor completa quem entrou sem ele.
        val filled = plan("ISBN;Título;Autor\n$a;Dom Casmurro;Machado de Assis", book(1, "Dom Casmurro", UNKNOWN_AUTHOR, a)).completed.single()
        assertEquals("Machado de Assis", filled.author)
    }

    @Test fun wrongNumbersAreToldByTheirLine_andTheExcelOnesExplained() {
        val wrong = plan("ISBN\n$a\n9788535914848\n$b")
        assertEquals(listOf(3), wrong.wrongIsbn); assertTrue(wrong.summary(), wrong.summary().contains("A linha 3 ficou de fora: o ISBN está com algum número errado."))
        listOf("ISBN;Título\n9,78854E+12;\n9,78031E+12;", "ISBN\n9,78854E+12\n9,78031E+12", "9.78854E+12\n9.78031E+12").forEach { sheet ->
            val cut = plan(sheet)
            assertTrue(sheet, cut.added.isEmpty() && cut.toFind.isEmpty()); assertEquals(sheet, 2, cut.wrongIsbn.size)
            assertTrue(cut.summary(), cut.shortened && cut.summary().contains("formate essa coluna como Número"))
        }
    }

    @Test fun aFoundBookFillsOnlyTheGaps() {
        val found = book(0, "Dom Casmurro", "Machado de Assis", a).copy(year = 2008, pageCount = 256)
        assertEquals(found, BookImport.fit(found, listOf(book(3, "Outro", "Alguém", b))))
        val here = book(3, "Meu título", UNKNOWN_AUTHOR, a).copy(genre = "", year = 0, location = "B1")
        assertEquals(here.copy(author = "Machado de Assis", genre = "Romance", year = 2008, pageCount = 256), BookImport.fit(found, listOf(here)))
        // Cadastrado antes sem o ISBN: é o mesmo livro. Com outro ISBN, é outra edição.
        assertEquals(4 to a, BookImport.fit(found, listOf(book(4, "dom casmurro", "machado de assis"))).let { it.id to it.isbn })
        assertEquals(0, BookImport.fit(found, listOf(book(4, "Dom Casmurro", "Machado de Assis", b))).id)
    }
}
