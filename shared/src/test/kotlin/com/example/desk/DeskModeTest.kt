package com.example.desk

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeskModeTest {
    private val ana = BorrowerEntity(1, "Ana Souza", "Aluno", "2024001", classRoom = "8º A")
    private val rui = BorrowerEntity(2, "Rui Costa", "Professor", "Matemática")
    private val areia = BookEntity(id = 1, title = "Capitães da Areia", author = "Jorge Amado", genre = "", year = 1937, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1, isbn = "978-85-359-1406-1")

    @Test fun theDeskIsClearedForTheNextReader_andWhenTheModeChanges() {
        val s = DeskModeState()
        assertTrue(s.isEmpty)
        s.lend.scan("2024001", listOf(ana), listOf(areia), emptyList(), 0)
        assertFalse(s.isEmpty)
        val round = s.round
        s.show(returning = false)
        assertFalse("tocar no modo atual não apaga o que já foi lido", s.isEmpty)
        s.refocus()
        assertEquals("com algo na mesa, os campos não nascem de novo", round, s.round)
        s.show(returning = true)
        s.show(returning = false)
        assertTrue(s.isEmpty)
        s.next(DeskNotice("Livro devolvido."))
        assertEquals("Livro devolvido.", s.notice?.text)
        s.reset()
        assertNull(s.notice)
    }

    @Test fun nothingChangesWhileSaving() {
        val s = DeskModeState()
        s.saving = true
        s.show(returning = true)
        assertFalse(s.returning)
    }

    @Test fun theNoticeSaysWhoHowManyAndUntilWhen() {
        val now = 100 * DAY_MS + DAY_MS / 2
        assertEquals("Ana Souza levou 1 livro. Devolver até ${(now + 7 * DAY_MS).day()}.", lentNotice(ana, listOf(DeskItem(1)), now, 7, 15))
        assertEquals("Rui Costa levou 4 livros. Devolver até ${(now + 15 * DAY_MS).day()}.", lentNotice(rui, listOf(DeskItem(1, 3), DeskItem(2)), now, 7, 15))
    }

    @Test fun aReservedBookIsSetAside_withoutSayingWhoReservedIt() {
        assertEquals("Livro devolvido.", returnedNotice(1, emptyList()))
        assertEquals("3 livros devolvidos.", returnedNotice(3, emptyList()))
        assertEquals("Livro devolvido. Separe “Iracema”: está reservado.", returnedNotice(1, listOf("Iracema")))
        assertEquals("3 livros devolvidos. Separe “Iracema”, “Senhora” e “Til”: estão reservados.", returnedNotice(3, listOf("Iracema", "Senhora", "Til")))
    }

    @Test fun pin_isOnlyNumbers_andTypedTwice() {
        assertEquals("1234", DeskPin.clean(" 1a2-3٣4"))
        assertEquals(DeskPin.MAX, DeskPin.clean("9".repeat(40)).length)
        assertTrue(DeskPin.isValid("1234", "1234"))
        assertFalse(DeskPin.isValid("123", "123"))
        assertFalse(DeskPin.isValid("1234", "1235"))
    }

    @Test fun wrongPins_waitLongerEachTime_upToTheLimit() {
        var now = 0L
        val gate = PinGate { now }
        repeat(PinGate.FREE - 1) { gate.wrong(); assertEquals(0L, gate.waitMs()) }
        gate.wrong()
        assertEquals(PinGate.FIRST_WAIT_MS, gate.waitMs())
        now += PinGate.FIRST_WAIT_MS
        assertEquals(0L, gate.waitMs())
        gate.wrong()
        assertEquals(2 * PinGate.FIRST_WAIT_MS, gate.waitMs())
        repeat(100) { gate.wrong() }
        assertEquals(PinGate.MAX_WAIT_MS, gate.waitMs())
    }

    @Test fun reopeningTheApp_doesNotGiveFreshGuesses() {
        var now = 0L
        val first = PinGate { now }
        repeat(PinGate.FREE) { first.wrong() }
        val reopened = PinGate(first.mistakes) { now }
        assertEquals(PinGate.FIRST_WAIT_MS, reopened.waitMs())
        now += PinGate.FIRST_WAIT_MS
        assertEquals(0L, reopened.waitMs())
        reopened.wrong()
        assertEquals(2 * PinGate.FIRST_WAIT_MS, reopened.waitMs())
        assertEquals(0L, PinGate(PinGate.FREE - 1) { now }.waitMs())
    }
}
