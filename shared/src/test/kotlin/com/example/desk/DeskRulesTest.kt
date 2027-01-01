package com.example.desk

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeskRulesTest {
    private val day = 86_400_000L
    private val now = 100 * day
    private fun book(id: Int, title: String, copies: Int = 1, isbn: String = "") = BookEntity(id = id, title = title, author = "Autor", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = copies, availableQuantity = copies, isbn = isbn)
    private val ana = BorrowerEntity(1, "Ana Conceição", "Aluno", "2024001", classRoom = "8º A")
    private val rui = BorrowerEntity(2, "Rui Costa", "Professor", "Matemática")
    private val areia = book(1, "Capitães da Areia", isbn = "978-85-359-1406-1")
    private val memorias = book(2, "Memórias Póstumas de Brás Cubas")
    private val esgotado = book(3, "Iracema", copies = 0)
    private val books = listOf(areia, memorias, esgotado)
    private fun loan(id: Int, book: BookEntity, who: BorrowerEntity, due: Long) = LoanEntity(id = id, bookId = book.id, bookTitle = book.title, bookAuthor = "", borrowerName = who.name, borrowerClass = "", loanDate = 0, dueDate = due, borrowerId = who.id)

    @Test fun oneBadBookRefusesTheWholeDesk() {
        assertNull(deskRefusal(listOf(DeskItem(1), DeskItem(2)), ana, books, emptyList(), now))
        assertTrue(deskRefusal(listOf(DeskItem(1), DeskItem(3)), ana, books, emptyList(), now)!!.contains("Iracema"))
        assertNotNull(deskRefusal(listOf(DeskItem(1), DeskItem(1)), ana, books, emptyList(), now))
        assertNotNull(deskRefusal(emptyList(), ana, books, emptyList(), now))
        assertNotNull(deskRefusal(listOf(DeskItem(1)), null, books, emptyList(), now))
        assertNotNull(deskRefusal(listOf(DeskItem(2)), ana, books, listOf(loan(9, areia, ana, now - day)), now))
        assertNotNull(deskRefusal(listOf(DeskItem(1)), ana.copy(blockedUntil = now + day), books, emptyList(), now))
    }

    @Test fun scannerTellsCardsFromBooks() {
        val people = listOf(ana, rui)
        assertEquals(Scanned.Reader(ana), readCode("2024001", people, books))
        assertEquals(Scanned.Reader(rui), readCode("Rui Costa", people, books))
        assertEquals(Scanned.Title(areia), readCode("9788535914061", people, books))
        assertEquals(Scanned.Title(areia), readCode("978853591406151990", people, books)) // leitor USB com o add-on de preço
        assertEquals(Scanned.Title(memorias), readCode("Memorias Postumas de", people, books))
        assertEquals(Scanned.Unknown, readCode("nada", people, books))
        assertTrue(readCode("2024001", listOf(ana, ana.copy(id = 5, name = "Outra")), books) is Scanned.Ambiguous)
    }

    @Test fun lendState_collectsScans_andRefusesRepeatsAndMissingCopies() {
        val s = LendState()
        assertTrue(s.scan("2024001", listOf(ana), books, emptyList(), now))
        assertTrue(s.scan("9788535914061", listOf(ana), books, emptyList(), now))
        s.scan("9788535914061", listOf(ana), books, emptyList(), now)
        assertEquals(listOf(DeskItem(1)), s.items)
        assertTrue(s.note!!.contains("já está"))
        assertTrue(s.canLend(listOf(ana), books, emptyList()))
        s.scan("Iracema", listOf(ana), books, emptyList(), now)
        assertEquals(1, s.items.size)
        assertFalse(s.scan("xyz", listOf(ana), books, emptyList(), now))
    }

    @Test fun returnState_neverGuessesWhoseCopyItIs() {
        val loans = listOf(loan(1, areia, ana, now + day), loan(2, areia, rui, now + day), loan(3, memorias, rui, now - day))
        val s = ReturnState()
        s.scan("9788535914061", listOf(ana, rui), books, loans, now)
        assertTrue(s.chosen.isEmpty() && s.note!!.contains("Escolha o leitor"))
        s.scan("Rui Costa", listOf(ana, rui), books, loans, now)
        s.scan("9788535914061", listOf(ana, rui), books, loans, now)
        assertEquals(listOf(2), s.chosen.map { it.id })
        s.scan("2024001", listOf(ana, rui), books, loans, now)
        assertTrue("trocar de leitor tira os livros do outro", s.chosen.isEmpty())
        assertEquals("Atrasado", loanOptions(loans, now).first().alert)
    }

    @Test fun usbReaderWithoutAccents_stillFindsTheCard_butAnExactNameWins() {
        val joao = BorrowerEntity(7, "João Conceição", "Professor", "História")
        assertEquals(Scanned.Reader(joao), readCode("Joao Conceicao", listOf(ana, joao), books))
        val plain = joao.copy(id = 8, name = "Joao Conceicao")
        assertEquals(Scanned.Reader(plain), readCode("Joao Conceicao", listOf(joao, plain), books))
    }

    @Test fun enterIsACode_onlyWhenItIsNotTheStartOfASearch() {
        val people = listOf(ana, rui)
        val withYear = books + book(4, "1984")
        assertTrue(isDeskCode("2024001", people, books))
        assertTrue("matrícula que ninguém tem não vira o nome mais parecido", isDeskCode("202400", people, books))
        assertTrue(isDeskCode("9788575594919", people, books))
        assertFalse(isDeskCode("ana", people, books))
        assertFalse(isDeskCode("capit", people, books))
        assertFalse("título que começa com número é busca", isDeskCode("198", people, withYear))
        assertTrue("matrícula com letra ou hífen", isDeskCode("AB-123", people + ana.copy(id = 9, identifier = "AB-1234"), books))
        assertFalse("turma é busca", isDeskCode("33.0", people + ana.copy(id = 9, identifier = "77", classRoom = "33.02"), books))
        assertFalse(isDeskCode("8º A", people, books))
        assertFalse(isDeskCode("  ", people, books))
        val s = LendState()
        s.scan("202400", people, books, emptyList(), now)
        assertTrue(s.reader.isEmpty() && s.note!!.contains("202400"))
    }

    private fun ScanReply.says() = listOf(title, detail, next, tally)

    @Test fun lendCamera_staysOpen_andSaysWhatHappenedAndWhatIsNext() {
        val people = listOf(ana, rui)
        val s = LendState()
        fun read(code: String) = s.scanNext(code, people, books, emptyList(), now).also { assertFalse("quem empresta é que diz quando acabou", it.done) }
        read("2024001").let { assertEquals(ScanReply.Kind.OK, it.kind); assertEquals(listOf("Ana Conceição", "Agora leia os livros", null), listOf(it.title, it.next, it.tally)); assertNull(it.book) }
        read("9788535914061").let { assertEquals(listOf("Capitães da Areia", "Para Ana Conceição", "Leia outro livro ou toque em Concluir", "1 livro"), it.says()); assertEquals(areia, it.book) }
        read("9788535914061").let { assertEquals("a câmera ainda apontada para o mesmo livro", ScanReply.Kind.AGAIN, it.kind); assertEquals("Já está na lista", it.detail) }
        assertNull(s.note)
        assertEquals("2 livros", read("Memorias Postumas de").tally)
        read("Iracema").let { assertEquals(ScanReply.Kind.PROBLEM, it.kind); assertEquals(listOf("Iracema", "Não tem exemplar disponível", "Leia outro livro ou toque em Concluir", "2 livros"), it.says()) }
        assertNotNull("quem fecha a câmera ainda vê o motivo", s.note)
        read("xyz").let { assertEquals(ScanReply.Kind.PROBLEM, it.kind); assertEquals("Código sem cadastro", it.title); assertTrue(it.detail.contains("xyz")) }
        read("9788535902778").let { assertEquals("ISBN de um livro que falta cadastrar", "Livro fora do acervo", it.title); assertEquals("ISBN 9788535902778", it.detail) }
        assertEquals("nenhum problema tira o que já estava na lista", listOf(DeskItem(1), DeskItem(2)), s.items)

        val first = LendState().scanNext("9788535914061", people, books, emptyList(), now)
        assertEquals("livro antes da carteirinha", listOf("Capitães da Areia", "Na lista", "Leia a carteirinha ou outro livro", "1 livro"), first.says())
        val twins = LendState().scanNext("2024001", listOf(ana, ana.copy(id = 5, name = "Outra")), books, emptyList(), now)
        assertEquals(ScanReply.Kind.PROBLEM, twins.kind); assertTrue(twins.title.isNotBlank() && twins.detail.isNotBlank())
    }

    @Test fun lendCamera_tellsWhenTheReaderCannotBorrow() {
        val blocked = LendState().scanNext("2024001", listOf(ana.copy(blockedUntil = now + day)), books, emptyList(), now)
        assertEquals(ScanReply.Kind.PROBLEM, blocked.kind)
        assertEquals(listOf("Não dá para emprestar", "Ana Conceição está bloqueado(a) por atraso.", "Leia outra carteirinha ou feche a câmera", null), blocked.says())
        val full = LendState(areia).scanNext("2024001", listOf(ana, rui), books, listOf(loan(1, memorias, ana, now + day)), now, studentLimit = 1)
        assertEquals("acima do limite", ScanReply.Kind.PROBLEM, full.kind)
        assertEquals("Toque em Concluir para resolver na lista", full.next)
    }

    @Test fun returnCard_marksTheOnlyBook_andSettlesWhoseCopyItIs() {
        val people = listOf(ana, rui)
        val loans = listOf(loan(1, areia, ana, now + day), loan(2, areia, rui, now + day), loan(3, memorias, rui, now - day))
        val one = ReturnState()
        one.scanNext("2024001", people, books, loans, now).let { assertTrue("tudo marcado: falta só confirmar", it.done); assertEquals(listOf("Ana Conceição", "1 livro marcado"), listOf(it.title, it.detail)) }
        assertEquals(listOf(1), one.chosen.map { it.id })

        val two = ReturnState()
        two.scanNext("Rui Costa", people, books, loans, now).let { assertFalse(it.done); assertEquals(listOf("Rui Costa", "Está com 2 livros", "Leia os livros devolvidos", null), it.says()) }
        assertTrue("com dois livros, só o que voltou é marcado", two.chosen.isEmpty())
        two.scanNext("Memorias Postumas de", people, books, loans, now).let { assertFalse(it.done); assertEquals(listOf("Falta 1 livro de Rui Costa", "1 livro"), listOf(it.detail, it.tally)) }
        assertEquals(ScanReply.Kind.AGAIN, two.scanNext("Memorias Postumas de", people, books, loans, now).kind)
        two.scanNext("9788535914061", people, books, loans, now).let { assertTrue("era o último", it.done); assertEquals("2 livros", it.tally) }
        assertEquals(listOf(3, 2), two.chosen.map { it.id })

        val bookFirst = ReturnState()
        bookFirst.scanNext("9788535914061", people, books, loans, now).let { assertEquals(ScanReply.Kind.AGAIN, it.kind); assertEquals("Leia a carteirinha de quem devolve", it.next); assertNull(it.tally) }
        assertNull(bookFirst.note)
        bookFirst.scanNext("Rui Costa", people, books, loans, now).let { assertFalse(it.done); assertEquals("1 livro marcado, falta 1", it.detail) }
        assertEquals("o livro lido antes entra com a carteirinha", listOf(2), bookFirst.chosen.map { it.id })

        val nobody = ReturnState()
        nobody.scanNext("2024001", people, books, emptyList(), now).let { assertEquals(ScanReply.Kind.PROBLEM, it.kind); assertEquals(listOf("Ana Conceição", "Não está com nenhum livro"), listOf(it.title, it.detail)) }
        assertTrue(nobody.note!!.contains("não está com nenhum livro"))
    }

    @Test fun returnCamera_withoutCards_readsAPileFromSeveralPeople() {
        val people = listOf(ana, rui)
        val loans = listOf(loan(1, areia, ana, now + day), loan(3, memorias, rui, now - day))
        val s = ReturnState()
        fun read(code: String) = s.scanNext(code, people, books, loans, now).also { assertFalse(it.done) }
        assertEquals(listOf("Capitães da Areia", "De Ana Conceição", "Leia o próximo ou toque em Concluir", "1 livro"), read("9788535914061").says())
        assertEquals(listOf("Memórias Póstumas de Brás Cubas", "De Rui Costa", "Leia o próximo ou toque em Concluir", "2 livros"), read("Memorias Postumas de").says())
        read("Iracema").let { assertEquals(ScanReply.Kind.PROBLEM, it.kind); assertEquals("Não está emprestado", it.detail); assertEquals("2 livros", it.tally) }
        assertEquals(listOf(1, 3), s.chosen.map { it.id })
        // Com o exemplar de um aluno já escolhido na lista, ler outro igual marca o do segundo: não é repetição.
        val same = listOf(loan(1, areia, ana, now + day), loan(2, areia, rui, now + day))
        val t = ReturnState().apply { chosen = loanOptions(same.take(1), now) }
        t.scanNext("9788535914061", people, books, same, now).let { assertEquals(ScanReply.Kind.OK, it.kind); assertEquals("De Rui Costa", it.detail) }
    }

    @Test fun search_ignoresAccents_ranksStarts_andMarksTheMatch() {
        val options = listOf(TokenOption(1, "Mariana Conceição"), TokenOption(2, "Conceição Lima"), TokenOption(3, "Ana", keywords = "2024001"))
        assertEquals(listOf(2, 1), filterOptions("concei", options).map { it.id })
        assertEquals(listOf(3), filterOptions("2024", options).map { it.id })
        assertEquals("Conceição", "Mariana Conceição".substring(matchRange("conceicao", "Mariana Conceição")!!))
        assertNull(matchRange("zzz", "Ana"))
    }
}
