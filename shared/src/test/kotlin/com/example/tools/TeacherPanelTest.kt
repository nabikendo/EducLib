package com.example.tools

import com.example.data.*
import java.io.ByteArrayInputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.InflaterInputStream
import org.junit.Assert.*
import org.junit.Test

class TeacherPanelTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val now = Calendar.getInstance(utc).apply { clear(); set(2026, 9, 20, 10, 0) }.timeInMillis
    private fun student(id: Int, name: String, room: String) = BorrowerEntity(id, name, "Aluno", "MAT$id", phone = "63 9999-000$id", classRoom = room)
    private fun teacher(rooms: String) = BorrowerEntity(90, "Rui Costa", "Professor", "História", classRoom = rooms)
    private fun loan(id: Int, title: String, who: BorrowerEntity, dueInDays: Int, back: Long? = null) =
        LoanEntity(id, id, title, "Autor", who.name, who.loanClassLabel(), now - 7 * DAY_MS, now + dueInDays * DAY_MS, back, 1, who.id)

    private val ana = student(1, "Ana Souza", "8º A")
    private val bia = student(2, "Bia Lima", "8ºa") // a mesma turma, escrita de outro jeito
    private val otherAna = student(3, "Ana Souza", "8º B")
    private val caio = student(4, "Caio Reis", "9º A")
    private val rui = teacher("8º A, 8º B")
    private val all = listOf(ana, bia, otherAna, caio, rui)
    private val loans = listOf(
        loan(1, "Dom Casmurro", ana, -3), loan(2, "Iracema", bia, 4), loan(3, "O Cortiço", otherAna, -1),
        loan(4, "Senhora", caio, -9), loan(5, "Quincas Borba", ana, -2, back = now - DAY_MS), loan(6, "Livro do Rui", rui, -5)
    )

    private fun rooms(text: String, vararg known: String) = matchRooms(text, known.map(::roomKey).toSet()).let { (a, b) -> a.toList() to b }

    @Test fun showsOnlyTheTeachersClasses_openLoans_andWhoIsLate() {
        val panel = buildTeacherPanel(rui, loans, all, now)
        assertEquals(listOf("8º A", "8º B"), panel.classes.map { it.name })
        assertTrue(panel.unknown.isEmpty())
        val a = panel.classes[0]
        assertEquals(listOf("Ana Souza" to 3L), a.late.map { it.student to it.daysLate })
        assertEquals(listOf("Iracema"), a.onTime.map { it.title })
        assertEquals("2 de 2 alunos com livro · 1 livro com atraso", a.summary())
        // A outra Ana é da outra turma, e o livro do próprio professor não é da turma.
        assertEquals(listOf("O Cortiço"), panel.classes[1].loans.map { it.title })
        assertEquals("1 dia de atraso", lateLabel(panel.classes[1].late.single().daysLate))
    }

    @Test fun movingClass_followsTheReader_andOldLoansFollowTheirLabel() {
        val moved = ana.copy(classRoom = "9º A")
        val panel = buildTeacherPanel(rui, loans, all.map { if (it.id == 1) moved else it }, now)
        assertEquals(listOf("Iracema"), panel.classes[0].loans.map { it.title })
        // Sem cadastro certo (duas Anas), vale a turma gravada no empréstimo.
        val old = loans[0].copy(borrowerId = null, borrowerClass = "Aluno - 8º C")
        assertEquals(listOf("Dom Casmurro"), buildTeacherPanel(teacher("8º C"), listOf(old), all, now).classes.single().loans.map { it.title })
    }

    @Test fun classField_isFreeText() {
        val known = arrayOf("8º A", "8º B", "8º C", "9º A", "18º A")
        assertEquals(listOf("8a", "8b") to emptyList<String>(), rooms("8º A, 8º B", *known))
        assertEquals(listOf("8a", "8b", "8c") to emptyList<String>(), rooms("8º A, B e C", *known))
        assertEquals(listOf("8a", "9a") to emptyList<String>(), rooms("Turmas 8º ano A / 9ºa", *known))
        assertEquals(listOf("8a", "8b", "8c") to emptyList<String>(), rooms("8º ano", *known))
        assertEquals(listOf("8a", "8b", "8c", "9a") to emptyList<String>(), rooms("6º ao 9º ano", *known))
        assertEquals(5, rooms("Todas as turmas", *known).first.size)
        assertEquals(listOf("13.01", "13.02", "33.03") to emptyList<String>(), rooms("13.01, 02; 33.03", "13.01", "13.02", "13.03", "33.03"))
        assertEquals(listOf("8/a") to emptyList<String>(), rooms("8/A", "8/A", "8/B"))
    }

    @Test fun unknownClass_isSaid_neverGuessed() {
        assertEquals(listOf("8a") to listOf("7º D"), rooms("8º A, 7º D", "8º A", "8º D"))
        assertEquals(emptyList<String>() to listOf("3.01"), rooms("3.01", "13.01", "33.01"))
        assertTrue(buildTeacherPanel(teacher(""), loans, all, now).run { classes.isEmpty() && unknown.isEmpty() })
    }

    @Test fun classWithoutLoans_saysSo() {
        val panel = buildTeacherPanel(rui, emptyList(), all, now)
        assertEquals("Ninguém está com livro agora", panel.classes[0].summary())
    }

    @Test fun accentsDoNotSendANameToTheEnd() {
        val erica = student(5, "Érica Nunes", "8º A"); val hugo = student(6, "Hugo Reis", "8º A")
        val panel = buildTeacherPanel(teacher("8º A"), listOf(loan(1, "A", hugo, 2), loan(2, "B", erica, 2)), listOf(erica, hugo), now)
        assertEquals(listOf("Érica Nunes", "Hugo Reis"), panel.classes.single().onTime.map { it.student })
    }

    @Test fun pdf_hasTheClasses_withoutPhoneOrRegistration() {
        val bytes = teacherPanelPdf(rui, buildTeacherPanel(rui, loans, all, now).classes, now, utc)
        val text = Regex("/FlateDecode >>\nstream\n").findAll(String(bytes, Charsets.ISO_8859_1)).joinToString("") { m ->
            val from = m.range.last + 1
            String(InflaterInputStream(ByteArrayInputStream(bytes, from, bytes.size - from)).readBytes(), Charsets.ISO_8859_1)
        }
        listOf("Rui Costa", "Ana Souza", "Dom Casmurro", "3 dias", "20/10/2026").forEach { assertTrue(it, text.contains(it)) }
        listOf("9999", "MAT1", "Caio", "Quincas").forEach { assertFalse(it, text.contains(it)) }
        assertEquals("educlib-painel-rui-costa.pdf", teacherPanelFileName(rui, null))
        assertEquals("educlib-painel-rui-costa-8-a.pdf", teacherPanelFileName(rui, "8º A"))
    }
}
