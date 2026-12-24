package com.example.print

import com.example.data.BorrowerEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TicketGroupsTest {
    private fun student(id: Int, name: String, enrolment: String, room: String) = BorrowerEntity(id, name, "Aluno", enrolment, classRoom = room)
    private val ana = student(1, "Ana", "2024001", "8º B")
    private val bia = student(2, "Bia", "2024002", "8º a")
    private val caio = student(3, "Caio", "2024003", "8º A ")
    private val davi = student(4, "Davi", "2024004", "")
    private val rui = BorrowerEntity(5, "Rui", "Professor", "História", classRoom = "8º A, 8º B")
    private val all = listOf(ana, bia, rui, caio, davi)

    @Test fun groups_areTheClasses_withTeachersLast() {
        assertEquals(listOf("8º a", "8º B", "Sem turma", "Professores"), ticketGroups(all))
        assertEquals(listOf(bia, caio), ticketsOf(all, "8º a"))
        assertEquals(listOf(rui), ticketsOf(all, "Professores"))
        assertEquals(all, ticketsOf(all, null))
    }

    @Test fun repeatedCodes_areFoundInTheWholeRegister() {
        assertNull(repeatedCodeWarning(all, all))
        val twin = student(9, "Outra Ana", " 2024001", "9º C")
        val warning = repeatedCodeWarning(listOf(ana, bia), all + twin)!!
        assertTrue(warning.contains("Ana") && !warning.contains("Bia"))
        assertNull("quem não vai ser impresso não gera aviso", repeatedCodeWarning(listOf(bia), all + twin))
    }
}
