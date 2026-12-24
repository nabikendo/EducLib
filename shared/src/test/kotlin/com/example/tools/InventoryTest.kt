package com.example.tools

import com.example.data.*
import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Test

class InventoryTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val now = 20_000 * DAY_MS
    private val north = ShelfEntity(id = 1, name = "Norte", uid = "n1")
    private val south = ShelfEntity(id = 2, name = "Sul", uid = "s1")
    private val places = listOf(ShelfPositionEntity(10, 1, 2, "A"), ShelfPositionEntity(20, 2, 2, "B"))
    private fun book(id: Int, title: String, at: Int? = 10, total: Int = 1, free: Int = total, isbn: String = "", uid: String = "u$id") =
        BookEntity(id = id, title = title, author = "Autor $id", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = total, availableQuantity = free, isbn = isbn, posicaoEstanteId = at, uid = uid)

    private val dom = book(1, "Dom", isbn = "9788535914061")
    private val areia = book(2, "Areia")
    private val lent = book(3, "Casmurro", free = 0)
    private val far = book(4, "Bruma", at = 20)
    private val many = book(5, "Química", total = 5, free = 4)
    private val all = listOf(dom, areia, lent, far, many)
    private fun inv(state: InventoryState, books: List<BookEntity> = all) = Inventory(state, books, listOf(north, south), places)
    private val whole = InventoryState(startedAt = now)

    @Test fun shelf_tellsMissingFromBorrowed_andWrongShelf() {
        val start = inv(InventoryState(shelf = "n1", startedAt = now))
        assertEquals(3, start.total)
        val (one, hit) = start.scan("9788535914061")
        assertTrue(hit is InventoryHit.Found)
        assertTrue(inv(one).scan("9788535914061").second is InventoryHit.Again)
        val (two, wrong) = inv(one).mark(far)
        assertEquals("Sul", (wrong as InventoryHit.WrongPlace).shelf)
        assertTrue(inv(two).scan("zzz").second is InventoryHit.Unknown)
        val end = inv(two)
        assertEquals(listOf("Areia" to 1, "Química" to 4), end.missing.map { it.book.title to it.lacking })
        assertEquals(listOf("Casmurro"), end.away.map { it.title })
        assertEquals(listOf("Bruma"), end.misplaced.map { it.title })
        assertEquals(emptyList<BookEntity>(), inv(end.unmark(far)).misplaced)
    }

    @Test fun usbReader_countsEachCopy_andStopsAtTheTotal() {
        var s = whole
        repeat(3) { s = inv(s).mark(many).first }
        assertEquals(1, inv(s).missing.single { it.book == many }.lacking)
        s = inv(s).mark(many).first
        assertTrue(inv(s).missing.none { it.book == many })
        // O quinto consta emprestado, mas está aqui.
        val (five, hit) = inv(s).mark(many)
        assertEquals(BookCount(5, 4), (hit as InventoryHit.Found).count)
        assertEquals(listOf(many), inv(five).stillLent)
        assertTrue(inv(five).mark(many).second is InventoryHit.Again)
    }

    @Test fun camera_neverCountsTheSameCopyTwice() {
        val byIsbn = many.copy(isbn = "9788535914061")
        val books = listOf(byIsbn, areia)
        val (asked, hit) = inv(whole, books).scanByCamera("9788535914061")
        assertEquals(4, (hit as InventoryHit.HowMany).expected)
        assertEquals("sem a resposta, nada é contado", whole, asked)
        val counted = inv(asked, books).setCount(byIsbn, 3)
        assertEquals(1, inv(counted, books).missing.single { it.book == byIsbn }.lacking)
        val (again, second) = inv(counted, books).scanByCamera("9788535914061")
        assertTrue(second is InventoryHit.Again)
        assertEquals(counted, again)
        assertEquals(whole, inv(counted, books).setCount(byIsbn, 0))
    }

    @Test fun chosenShelf_filtersTheList_andCatchesMisplaced_butTheBookIsNotMissing() {
        val here = whole.copy(here = "n1")
        assertEquals(3, inv(here).total)
        val (s, hit) = inv(here).mark(far)
        assertTrue(hit is InventoryHit.WrongPlace)
        val atSouth = inv(s.copy(here = "s1"))
        assertEquals(emptyList<MissingBook>(), atSouth.missing)
        assertEquals(listOf(far), atSouth.misplaced)
        // Lido de novo na estante certa, deixa de estar fora do lugar.
        assertEquals(emptyList<BookEntity>(), inv(atSouth.mark(far).first).misplaced)
        // Sem estante no cadastro não dá para dizer que está no lugar errado.
        val loose = book(9, "Solto", at = null)
        assertTrue(inv(here, all + loose).mark(loose).first.elsewhere.isEmpty())
    }

    @Test fun loansDuringTheInventory_doNotHideNorInventLosses() {
        val counted = inv(whole).setCount(many, 3) // falta 1 de 4
        val busy = all.map { if (it == many) it.copy(availableQuantity = 1) else it }
        assertEquals(1, inv(counted, busy).missing.single { it.book.id == 5 }.lacking)
        val calm = all.map { if (it == many) it.copy(availableQuantity = 5) else it }
        assertEquals(1, inv(counted, calm).missing.single { it.book.id == 5 }.lacking)
    }

    @Test fun finish_freezesTheResult_andResumeContinues() {
        val s = inv(inv(whole.copy(here = "n1")).mark(dom).first).finish(now + DAY_MS)
        assertNull(s.here)
        val later = all.map { if (it == areia) it.copy(availableQuantity = 0) else if (it == lent) it.copy(availableQuantity = 1) else it } + book(6, "Novo")
        val done = inv(s, later)
        assertEquals(listOf("Areia", "Química", "Bruma"), done.missing.map { it.book.title })
        assertEquals(listOf("Casmurro"), done.away.map { it.title })
        // Apareceu depois: sai da lista sem mudar o esperado.
        val found = done.setCount(later.first { it.id == 2 }, 1)
        assertEquals(listOf("Química", "Bruma"), inv(found, later).missing.map { it.book.title })
        val again = inv(done.resume(), all)
        assertEquals(1, again.checked)
        assertEquals(3, again.missing.size)
        assertEquals(s, inv(s).finish(now + 9 * DAY_MS))
    }

    @Test fun state_survivesSaving_andSurvivesNewIds() {
        val s = inv(inv(whole.copy(here = "n1")).mark(far).first).setCount(many, 2)
        assertEquals(s, InventoryState.decode(s.encode()))
        val done = inv(s).finish(now + 5)
        assertEquals(done, InventoryState.decode(done.encode()))
        assertEquals(InventoryState(), InventoryState.decode(InventoryState().encode()))
        listOf(null, "", "lixo", "2|||||", "1||x||||", "1||5|||u1:x:1|", "1||5|||u1:-1:1|").forEach { assertNull(it, InventoryState.decode(it)) }
        val restored = all.map { it.copy(id = it.id + 100) }
        assertEquals(2, inv(s.copy(here = null), restored).checked)
        // Um uid que quebraria o formato não é usado.
        assertEquals("#7", book(7, "X", uid = "a|b,c").inventoryKey)
        assertEquals("#7", book(7, "X", uid = "").inventoryKey)
    }

    @Test fun csv_andPdf_listWhatIsMissing() {
        val s = inv(inv(whole).setCount(many, 3)).mark(dom).first
        val csv = inv(s).csv()
        assertTrue(csv, csv.contains("\"Faltando\";\"Areia\";\"Autor 2\";\"\";\"Norte\";\"1\";\"0\";\"1\""))
        assertTrue(csv, csv.contains("\"Faltando\";\"Química\";\"Autor 5\";\"\";\"Norte\";\"4\";\"3\";\"1\""))
        assertTrue(csv, csv.contains("\"Encontrado\";\"Dom\""))
        assertEquals("cada título aparece uma vez", 1, csv.split("Química").size - 1)
        val lots = all + (100..400).map { book(it, "Livro de título comprido número $it", total = 2) }
        val pdf = String(inventoryPdf(inv(inv(s, lots).finish(now), lots), "Acervo inteiro", now, utc), Charsets.ISO_8859_1)
        assertTrue(pdf.startsWith("%PDF-"))
        assertEquals(2024, inventoryYear(whole, utc))
    }
}
