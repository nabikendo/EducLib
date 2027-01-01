package com.example.ui

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.desk.ScanReply.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** O que a câmera do Acervo responde a cada código. */
class CatalogScanTest {
    private val dom = BookEntity(id = 1, title = "Dom Casmurro", author = "Machado de Assis", isbn = "978-85-359-1484-9", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 2)
    private val gone = dom.copy(id = 2, title = "Iracema", isbn = "9788535902778", availableQuantity = 0)
    private val twin = dom.copy(id = 3, title = "Dom Casmurro, edição escolar")
    private val ana = BorrowerEntity(1, "Ana Souza", "Aluno", "2024001", classRoom = "8º A")
    private val did = mutableListOf<String>()
    private fun read(code: String, books: List<BookEntity> = listOf(dom, gone)) =
        catalogReply(code, listOf(ana), books, { did += "emprestar ${it.title}" }, { did += "ficha ${it.title}" }, { did += "cadastrar $it" }, { did += "buscar $it" }).also { assertFalse("aqui a câmera não fecha sozinha", it.done) }
    private fun com.example.desk.ScanReply.press(): String { did.clear(); action!!.run(); return "${action!!.label}: ${did.single()}" }

    @Test fun aBookOfTheCatalog_offersLending_orItsPage() {
        read("9788535914849").let { assertEquals(listOf(Kind.OK, "Dom Casmurro", "2 de 3 disponíveis", dom), listOf(it.kind, it.title, it.detail, it.book)); assertEquals("Emprestar: emprestar Dom Casmurro", it.press()) }
        read("9788535902778").let { assertEquals(listOf(Kind.AGAIN, "Iracema", "Esgotado"), listOf(it.kind, it.title, it.detail)); assertEquals("Ver ficha: ficha Iracema", it.press()) }
        did.clear(); read("9788535914849").onOpen!!(); assertEquals(listOf("ficha Dom Casmurro"), did)
    }

    @Test fun aCodeTheCatalogDoesNotKnow_pointsTheWay() {
        read("9788525406958").let { assertEquals(listOf(Kind.PROBLEM, "Livro fora do acervo", "ISBN 9788525406958"), listOf(it.kind, it.title, it.detail)); assertEquals("Cadastrar: cadastrar 9788525406958", it.press()) }
        read("https://example.com").let { assertEquals(Kind.PROBLEM, it.kind); assertEquals("Código sem cadastro", it.title); assertNull(it.action) }
        read("2024001").let { assertEquals(listOf(Kind.AGAIN, "Ana Souza"), listOf(it.kind, it.title)); assertNull("carteirinha não abre nada aqui", it.action) }
        read("9788535914849", listOf(dom, twin)).let { assertEquals(Kind.AGAIN, it.kind); assertEquals("Ver a lista: buscar 9788535914849", it.press()) }
    }

    @Test fun availability_usesTheRightWords() {
        fun text(total: Int, free: Int) = availabilityText(dom.copy(totalQuantity = total, availableQuantity = free))
        assertEquals(listOf("Sem exemplares", "Esgotado", "1 disponível", "11 disponíveis", "1 de 3 disponíveis", "2 de 3 disponíveis"), listOf(text(0, 0), text(3, 0), text(1, 1), text(11, 11), text(3, 1), text(3, 2)))
    }
}
