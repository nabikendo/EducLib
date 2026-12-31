package com.example.map

import com.example.data.BackupSnapshot
import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.network.genreFromSubjects
import com.example.tools.SchoolRecords
import com.example.tools.ShelfColor
import com.example.tools.UndoStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoShelvesTest {
    private var nextId = 0
    private fun book(genre: String, author: String = "Autor", title: String = "Livro ${nextId + 1}", place: Int? = null, copies: Int = 1, location: String = "") = BookEntity(
        id = ++nextId, title = title, author = author, genre = genre, year = 2000, location = location, photoPath = null, totalQuantity = copies, availableQuantity = copies, posicaoEstanteId = place, uid = "b$nextId"
    )
    private fun many(genre: String, n: Int) = List(n) { book(genre, author = "Nome %03d".format(it)) }
    private fun library(books: List<BookEntity>, shelves: List<ShelfEntity> = emptyList(), positions: List<ShelfPositionEntity> = emptyList(), records: SchoolRecords = SchoolRecords.NONE) =
        BackupSnapshot(books, emptyList(), emptyList(), emptyList(), shelves, positions, emptyList(), records = records)

    private fun BackupSnapshot.plan(options: PlanOptions = PlanOptions(), changes: Map<Int, String> = emptyMap(), edit: (List<ShelfGroup>) -> List<ShelfGroup> = { it }) =
        planShelves(books, changes, shelves, shelfPositions, records, edit(suggestGroups(books, changes, shelves, shelfPositions, options)), options)
    private fun BackupSnapshot.build(options: PlanOptions = PlanOptions(), changes: Map<Int, String> = emptyMap()) = plan(options, changes).applyTo(this, 5)
    private fun BackupSnapshot.placeOf(book: BookEntity) = shelfPlaceText(books.first { it.id == book.id }, shelves, shelfPositions)
    private fun BackupSnapshot.booksOn(name: String) = shelves.first { it.name == name }.let { s -> shelfContents(s, shelfPositions, books) }

    private fun placeHint(genre: String, author: String, title: String, pages: Int?, copies: Int, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>) = PlaceHints(shelves, positions, books).of(genre, author, title, pages, copies)

    @Test fun `gêneros iguais escritos de outro jeito ficam juntos`() {
        assertEquals("Didáticos", shelfGenre("didático")); assertEquals("Quadrinhos", shelfGenre("História em quadrinhos")); assertEquals("Infantil", shelfGenre("Infanto-juvenil"))
        assertEquals("Fantasia", shelfGenre(" Fantasia ")); assertEquals("", shelfGenre("  "))
        val l = library(listOf(book("Fantasia"), book("fantasias"), book("Fantasia")))
        assertEquals(listOf(listOf("Fantasia")), suggestGroups(l.books, emptyMap(), emptyList(), emptyList(), PlanOptions()).map { it.genres })
    }

    @Test fun `ordem é pelo sobrenome do primeiro autor`() {
        val books = listOf("Machado de Assis" to "Dom Casmurro", "Assis, Machado de" to "A Cartomante", "José de Alencar" to "Iracema", "" to "Bíblia", "Ana Lima, João Abreu" to "Dois", "Carlos Braga Neto" to "Um")
        assertEquals(listOf("Iracema", "A Cartomante", "Dom Casmurro", "Um", "Dois", "Bíblia"), books.sortedBy { shelfOrder(it.first, it.second) }.map { it.second })
    }

    @Test fun `gênero grande ganha estantes numeradas e os pequenos dividem uma`() {
        val l = library(many("Romance", 300) + many("Poesia", 12) + many("Mistério", 20) + many("Outros", 3)).build()
        assertEquals(listOf("Mistério, Poesia e Outros", "Romance 1", "Romance 2"), l.shelves.map { it.name }.sorted())
        assertTrue(l.books.all { it.posicaoEstanteId != null })
        // 45 livros de 2 cm enchem 90 cm: a prateleira de cima leva os primeiros autores.
        val cells = l.booksOn("Romance 1").byCell
        assertEquals(listOf(45, 45, 45, 45, 45), (5 downTo 1).map { cells.getValue(ShelfCell(it, 1)).size })
        assertEquals("Nome 000", cells.getValue(ShelfCell(5, 1)).first().author); assertEquals("Nome 044", cells.getValue(ShelfCell(5, 1)).last().author)
        // Cada gênero pequeno começa numa prateleira.
        assertEquals(listOf(setOf("Mistério"), setOf("Poesia"), setOf("Outros")), listOf(5, 4, 3).map { level -> l.booksOn("Mistério, Poesia e Outros").byCell.getValue(ShelfCell(level, 1)).map { it.genre }.toSet() })
        // Uma cor por grupo.
        assertEquals(1, l.shelves.filter { it.name.startsWith("Romance") }.map { l.records.colorOf(it.uid) }.distinct().size)
        assertEquals(2, l.shelves.map { l.records.colorOf(it.uid) }.distinct().size)
        assertEquals(l.shelves.size, l.shelves.map { it.uid }.toSet().size)
    }

    @Test fun `quem tem lugar não se mexe e quem chega vai para a estante do gênero`() {
        val built = library(many("Romance", 120) + many("Poesia", 130)).build()
        val more = List(4) { book("Romance", author = "Nome 005") } + book("Poesia", author = "Zulu")
        val before = built.copy(books = built.books + more)
        val plan = before.plan(); val after = plan.applyTo(before, 9)
        assertEquals(0, plan.newShelves); assertEquals(5, plan.bookCount)
        assertEquals(built.books, after.books.take(built.books.size)); assertEquals(built.shelves, after.shelves); assertEquals(built.records, after.records)
        // As prateleiras 5 e 4 de Romance estão cheias: ele entra na primeira com espaço adiante.
        assertTrue(more.take(4).all { after.placeOf(it) == "Romance · Prateleira 3" })
        assertEquals("Poesia · Prateleira 3", after.placeOf(more.last()))
        assertEquals(PlaceHint.At(BookPlace(after.shelves.first { it.name == "Poesia" }, ShelfCell(3, 1))), placeHint("poesias", "Zumbi", "X", null, 1, after.shelves, after.shelfPositions, after.books))
        assertNull(placeHint("Mistério", "A", "B", null, 1, after.shelves, after.shelfPositions, after.books)); assertNull(placeHint("", "A", "B", null, 1, after.shelves, after.shelfPositions, after.books))
    }

    @Test fun `estante cheia pede outra, que continua a numeração`() {
        val full = library(many("Romance", 45)).build(PlanOptions(levels = 1))
        assertEquals(PlaceHint.Full("Romance"), placeHint("Romance", "A", "B", null, 1, full.shelves, full.shelfPositions, full.books))
        val after = full.copy(books = full.books + book("Romance")).build(PlanOptions(levels = 1))
        assertEquals(listOf("Romance", "Romance 2"), after.shelves.map { it.name })
    }

    @Test fun `aproveita as estantes vazias, a do nome certo primeiro, e não pinta a que já tem cor`() {
        val shelves = listOf(ShelfEntity(1, "Estante A", uid = "a"), ShelfEntity(2, "Poesias", uid = "p"), ShelfEntity(3, "Estante B", uid = "u"))
        val records = SchoolRecords.NONE.withColor("a", ShelfColor.RED, 1)
        val before = library(many("Romance", 200) + many("Poesia", 100), shelves, records = records)
        val after = before.build()
        assertEquals(3, after.shelves.size)
        assertEquals(setOf("Romance"), after.booksOn("Estante A").byCell.values.flatten().map { it.genre }.toSet()); assertEquals(100, after.booksOn("Poesias").bookCount); assertEquals(0, after.booksOn("Estante B").bookCount)
        assertEquals(ShelfColor.RED, after.records.colorOf("a")); assertEquals(ShelfColor.BLUE, after.records.colorOf("p"))
        // Sem aproveitar as vazias, só a que tem o nome do gênero recebe livros.
        assertEquals(listOf("Romance"), before.build(PlanOptions(useEmpty = false)).shelves.drop(3).map { it.name })
    }

    @Test fun `quem tem o lugar só escrito espera a pessoa pedir`() {
        val a = book("Romance", location = "Corredor B"); val b = book("Romance"); val l = library(listOf(a, b))
        assertNull(l.build().placeOf(a))
        val all = l.build(PlanOptions(PlanScope.WRITTEN)); assertEquals("Romance · Prateleira 5", all.placeOf(a)); assertEquals("Corredor B", all.books.first().location)
        assertEquals("", l.build(PlanOptions(PlanScope.WRITTEN, clearWritten = true)).books.first().location)
    }

    @Test fun `refazer tudo tira de onde estava e conta o que ficou vazio`() {
        val shelves = listOf(ShelfEntity(1, "Velha", uid = "v"), ShelfEntity(2, "Baú", uid = "w"))
        val positions = listOf(ShelfPositionEntity(10, 1, 2, "Prateleira 1"), ShelfPositionEntity(20, 2, 2, "Canto da janela"))
        val before = library(listOf(book("Romance", place = 10), book("Poesia", place = 20)), shelves, positions)
        assertEquals(0, before.plan().bookCount)
        val plan = before.plan(PlanOptions(PlanScope.ALL)); val after = plan.applyTo(before, 5)
        assertEquals(2, plan.bookCount); assertEquals(listOf("Velha"), plan.emptied.map { it.name })
        assertEquals(setOf(2), after.books.map { b -> after.shelfPositions.first { it.id == b.posicaoEstanteId }.shelfId }.toSet())
        assertEquals(before, UndoStep("", before, after).undone(after, emptyList(), 9))
    }

    @Test fun `gênero trocado na conferência vale para o plano e fica gravado`() {
        val a = book("Literatura Clássica"); val b = book(""); val l = library(listOf(a, b))
        val after = l.build(changes = mapOf(a.id to "Infantil", b.id to "Infantil"))
        assertEquals(listOf("Infantil", "Infantil"), after.books.map { it.genre }); assertEquals(listOf("Infantil"), after.shelves.map { it.name })
        // Sem gênero, fica de fora até a pessoa incluir.
        assertEquals(1, l.plan().bookCount)
        val with = l.plan { groups -> groups.map { it.copy(included = true) } }.applyTo(l, 5)
        assertEquals(listOf("Literatura Clássica", NO_GENRE_LABEL), with.shelves.map { it.name })
    }

    @Test fun `título com exemplares demais toma as prateleiras seguintes`() {
        val big = book("Didáticos", author = "Aaa", copies = 100); val next = book("Didáticos", author = "Bbb")
        val l = library(listOf(big, next)); val plan = l.plan(); val after = plan.applyTo(l, 5)
        assertEquals(listOf(big), plan.wide); assertEquals("Didáticos · Prateleira 5", after.placeOf(big)); assertEquals("Didáticos · Prateleira 3", after.placeOf(next))
    }

    @Test fun `o que mudou com a proposta aberta fica como está`() {
        val a = book("Romance"); val b = book("Romance"); val gone = book("Romance"); val l = library(listOf(a, b, gone)); val plan = l.plan()
        val shelves = listOf(ShelfEntity(7, "Outra", uid = "o")); val positions = listOf(ShelfPositionEntity(70, 7, 2, "Prateleira 1"))
        val now = library(listOf(a.copy(posicaoEstanteId = 70), b), shelves, positions); val after = plan.applyTo(now, 5)
        assertEquals("Outra · Prateleira 1", after.placeOf(a)); assertEquals("Romance · Prateleira 5", after.placeOf(b)); assertEquals(listOf(7, 8), after.shelves.map { it.id })
    }

    @Test fun `biblioteca em outra ordem não vira estante de gênero`() {
        val shelf = ShelfEntity(1, "Estante", uid = "e"); val positions = (1..5).map { ShelfPositionEntity(it, 1, 2, "Prateleira $it") }
        val books = (1..5).flatMap { p -> listOf(book("Romance", place = p), book("Poesia", place = p), book("Poesia", place = p)) }
        assertNull(placeHint("Romance", "A", "B", null, 1, listOf(shelf), positions, books))
        assertTrue(placeHint("Poesia", "A", "B", null, 1, listOf(shelf), positions, books) is PlaceHint.At)
    }

    @Test fun `grupos que a pessoa montou ficam quando os livros mudam`() {
        val edited = listOf(ShelfGroup(listOf("Romance", "Poesia"), "Literatura"), ShelfGroup(listOf("Fantasia"), included = false))
        val suggested = listOf(ShelfGroup(listOf("Romance")), ShelfGroup(listOf("Infantil", "Fantasia")))
        assertEquals(listOf(ShelfGroup(listOf("Romance"), "Literatura"), ShelfGroup(listOf("Fantasia"), included = false), ShelfGroup(listOf("Infantil"))), keepEdits(edited, suggested))
        assertEquals(listOf("Sem", "Velho"), booksToCheck(listOf(book("Literatura clássica", title = "Velho"), book("Romance"), book(" ", title = "Sem"))).map { it.title })
    }

    @Test fun `todos os livros entram uma vez só, com acervo grande`() {
        val genres = listOf("Romance", "Poesia", "História", "Fantasia", "Outros", "Didáticos", "Mistério")
        val books = List(4000) { book(genres[it * it % 7], author = "Autor ${it * 37 % 911}", copies = 1 + it % 3) }
        val l = library(books); val plan = l.plan(PlanOptions(levels = 6, widthM = 0.8)); val after = plan.applyTo(l, 5)
        assertEquals(4000, plan.bookCount); assertEquals(books.map { it.id }.toSet(), plan.shelves.flatMap { it.cells.values.flatten() }.map { it.id }.toSet())
        plan.shelves.forEach { s -> s.cells.values.forEach { list -> assertTrue(list.sumOf { it.totalQuantity } * .02 <= .8 * .9 + 1e-6) } }
        assertTrue(String(shelfListPdf(after.shelves, after.shelfPositions, after.books, 0L).copyOf(5)) == "%PDF-")
    }

    @Test fun `assuntos das bases reconhecem os gêneros novos`() {
        assertEquals("Quadrinhos", genreFromSubjects("História em quadrinhos")); assertEquals("Biografia", genreFromSubjects("Biography & Autobiography, History"))
        assertEquals("Infantil", genreFromSubjects("Literatura infantojuvenil brasileira")); assertEquals("Ciências", genreFromSubjects("Science, Biology"))
        assertNull(genreFromSubjects("Social Science")); assertNull(genreFromSubjects("Educação física"))
    }
}
