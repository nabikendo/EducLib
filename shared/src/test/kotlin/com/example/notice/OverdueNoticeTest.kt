package com.example.notice

import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.LoanEntity
import com.example.data.daysLate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverdueNoticeTest {
    private val ana = BorrowerEntity(id = 1, name = "Ana Souza", type = "Aluno", identifier = "123", classRoom = "7º A", phone = "(63) 98888-7777")
    private val outraAna = BorrowerEntity(id = 2, name = "Ana Souza", type = "Aluno", identifier = "456", classRoom = "8º B")
    private val bia = BorrowerEntity(id = 3, name = "Bia Lima", type = "Professor", identifier = "História")
    private val now = 100 * DAY_MS
    private val date: (Long) -> String = { "dia ${it / DAY_MS}" }

    private fun loan(id: Int, title: String, due: Long, borrowerId: Int? = 1, name: String = "Ana Souza", cls: String = "Aluno - 7º A", qty: Int = 1, returned: Long? = null) =
        LoanEntity(id = id, bookId = id, bookTitle = title, bookAuthor = "Autoria", borrowerName = name, borrowerClass = cls, loanDate = 0, dueDate = due, returnDate = returned, quantity = qty, borrowerId = borrowerId)

    @Test
    fun countsCalendarDaysLate() {
        assertEquals(0L, loan(1, "A", due = now).daysLate(now))
        assertEquals(1L, loan(1, "A", due = now - DAY_MS).daysLate(now))
        assertEquals(5L, loan(1, "A", due = now - 5 * DAY_MS).daysLate(now))
        assertEquals(0L, loan(1, "A", due = now - 5 * DAY_MS, returned = now).daysLate(now))
    }

    @Test
    fun groupsOneNoticePerReaderMostLateFirst() {
        val loans = listOf(
            loan(1, "Dom Casmurro", due = now - 2 * DAY_MS),
            loan(2, "O Cortiço", due = now - 6 * DAY_MS),
            loan(3, "Iracema", due = now - 9 * DAY_MS, borrowerId = 2, cls = "Aluno - 8º B"),
            loan(4, "Em dia", due = now + DAY_MS),
            loan(5, "Devolvido", due = now - 9 * DAY_MS, returned = now - DAY_MS),
            loan(6, "Senhora", due = now - 3 * DAY_MS, borrowerId = 3, name = "Bia Lima", cls = "Prof - Sem Turma")
        )
        val groups = overdueGroups(loans, listOf(ana, outraAna, bia), now)
        assertEquals(listOf(2, 1, 3), groups.map { it.borrower?.id })
        assertEquals(listOf("O Cortiço", "Dom Casmurro"), groups[1].loans.map { it.bookTitle })
        assertEquals(ana.phone, groups[1].phone)
        assertFalse(groups[2].isStudent)
    }

    @Test
    fun noticeForOneLoanBringsTheReadersOtherLateBooks() {
        val loans = listOf(loan(1, "Dom Casmurro", due = now - 2 * DAY_MS), loan(2, "O Cortiço", due = now - 6 * DAY_MS))
        val group = overdueGroupFor(loans[0], loans, listOf(ana, outraAna), now)
        assertEquals(2, group.loans.size)
        // Leitor sem nenhum atraso: o aviso fica só com o empréstimo pedido.
        val alone = overdueGroupFor(loan(9, "Em dia", due = now + DAY_MS, borrowerId = 2, cls = "Aluno - 8º B"), loans, listOf(ana, outraAna), now)
        assertEquals(listOf("Em dia"), alone.loans.map { it.bookTitle })
    }

    @Test
    fun oldRecordsWithoutCadastroGroupByNameAndClass() {
        val loans = listOf(
            loan(1, "A", due = now - DAY_MS, borrowerId = null, name = "Caio", cls = "Aluno - 6º A"),
            loan(2, "B", due = now - DAY_MS, borrowerId = null, name = " caio ", cls = "Aluno - 6º A"),
            loan(3, "C", due = now - DAY_MS, borrowerId = null, name = "Caio", cls = "Aluno - 9º A")
        )
        val groups = overdueGroups(loans, emptyList(), now)
        assertEquals(2, groups.size)
        assertEquals(setOf(2, 1), groups.map { it.loans.size }.toSet())
        assertEquals("", groups.first().phone)
    }

    @Test
    fun readerMessageForOneBook() {
        val group = overdueGroupFor(loan(1, "Dom Casmurro", due = now - 5 * DAY_MS), emptyList(), listOf(ana), now)
        val text = overdueNoticeText(group, NoticeRecipient.READER, now, date)
        assertEquals(
            "Olá, Ana! Aqui é da biblioteca da escola. O livro “Dom Casmurro” deveria ter sido devolvido em dia 95. " +
                "Já são 5 dias de atraso.\n\nPor favor, devolva o livro na biblioteca assim que puder. " +
                "Cada dia de atraso vira um dia sem novos empréstimos. Obrigado!",
            text
        )
    }

    @Test
    fun guardianMessageListsEveryBookAndTheClass() {
        val loans = listOf(loan(1, "Dom Casmurro", due = now - DAY_MS), loan(2, "O Cortiço", due = now - 3 * DAY_MS, qty = 2))
        val group = overdueGroups(loans, listOf(ana), now).single()
        val text = overdueNoticeText(group, NoticeRecipient.GUARDIAN, now, date)
        assertTrue(text.startsWith("Olá! Aqui é da biblioteca da escola. Ana Souza (turma 7º A) está com estes livros atrasados:\n"))
        assertTrue(text.contains("• “O Cortiço” (2 exemplares): venceu em dia 97, 3 dias de atraso\n• “Dom Casmurro”: venceu em dia 99, 1 dia de atraso"))
        assertTrue(text.contains("Você pode ajudar a lembrar de devolver os livros na biblioteca?"))
    }

    @Test
    fun teachersAlwaysGetTheReaderMessage() {
        val group = overdueGroupFor(loan(6, "Senhora", due = now - DAY_MS, borrowerId = 3, name = "Bia Lima", cls = "Prof - Sem Turma"), emptyList(), listOf(bia), now)
        val text = overdueNoticeText(group, NoticeRecipient.GUARDIAN, now, date)
        assertTrue(text.startsWith("Olá, Bia! "))
        assertFalse(text.contains("responsável", ignoreCase = true))
    }

    @Test
    fun guardianNumberNeverReplacesTheStudentsPhone() {
        val student = overdueGroupFor(loan(1, "A", due = now - DAY_MS), emptyList(), listOf(ana), now)
        val teacher = overdueGroupFor(loan(6, "B", due = now - DAY_MS, borrowerId = 3, name = "Bia Lima", cls = "Prof - Sem Turma"), emptyList(), listOf(bia), now)
        val noCadastro = overdueGroupFor(loan(7, "C", due = now - DAY_MS, borrowerId = null, name = "Caio", cls = "Aluno - 6º A"), emptyList(), emptyList(), now)
        assertTrue(savesPhoneToCadastro(student, NoticeRecipient.READER))
        assertFalse(savesPhoneToCadastro(student, NoticeRecipient.GUARDIAN))
        assertTrue(savesPhoneToCadastro(teacher, NoticeRecipient.GUARDIAN))
        assertFalse(savesPhoneToCadastro(noCadastro, NoticeRecipient.READER))
    }

    @Test
    fun normalizesBrazilianPhones() {
        assertEquals("5563988887777", whatsAppNumber("(63) 98888-7777"))
        assertEquals("5563988887777", whatsAppNumber("+55 63 98888-7777"))
        assertEquals("5563988887777", whatsAppNumber("063 98888-7777"))
        assertEquals("5563988887777", whatsAppNumber("0 41 63 98888-7777"))
        assertEquals("556332221111", whatsAppNumber("63 3222-1111"))
        assertEquals("351912345678", whatsAppNumber("+351 912 345 678"))
        assertNull(whatsAppNumber("98888-7777"))
        assertNull(whatsAppNumber("abc"))
        assertNull(phoneProblem(""))
        assertNull(phoneProblem("(63) 98888-7777"))
        assertNotNull(phoneProblem("98888-7777"))
    }

    @Test
    fun linkCarriesNumberAndEncodedText() {
        assertEquals(
            "https://api.whatsapp.com/send?phone=5563988887777&text=Ol%C3%A1%2C%20Ana%21%0A%E2%80%9CA%20%26%20B%E2%80%9D",
            whatsAppLink("5563988887777", "Olá, Ana!\n“A & B”")
        )
        assertEquals("https://api.whatsapp.com/send?text=Oi", whatsAppLink(null, "Oi"))
    }
}
