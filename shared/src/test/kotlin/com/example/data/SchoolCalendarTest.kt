package com.example.data

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SchoolCalendarTest {
    private val zone = TimeZone.getTimeZone("America/Araguaina")
    /** Dez da noite: no horário de Londres já é o dia seguinte. */
    private fun at(date: String) = parseDate(date)!! * DAY_MS + 22 * 60 * 60 * 1000 - zone.rawOffset
    private fun period(from: String, to: String = from, yearly: Boolean = false) = ClosedPeriod("Férias", parseDate(from)!!, parseDate(to)!!, yearly)
    private fun calendar(vararg closed: ClosedPeriod) = SchoolCalendar(true, closed.toList())
    private fun SchoolCalendar.next(date: String) = dayLabel(dayAt(nextOpen(at(date), zone), zone))

    @Test fun datesAreReadAndWrittenTheSameWay() {
        listOf("01/01/1970", "29/02/2028", "31/12/2026").drop(1).forEach { assertEquals(it, dayLabel(parseDate(it)!!)) }
        assertEquals(0L, dayOf(1970, 1, 1))
        assertEquals("05/07/2027", dayLabel(parseDate(" 5/7/2027 ")!!))
        listOf("29/02/2027", "31/04/2027", "00/01/2027", "01/13/2027", "01/01/27", "amanhã", "").forEach { assertNull(it, parseDate(it)) }
    }

    @Test fun easterFallsOnTheKnownSundays() {
        mapOf(2024 to "31/03/2024", 2025 to "20/04/2025", 2026 to "05/04/2026", 2027 to "28/03/2027", 2038 to "25/04/2038").forEach { (year, day) -> assertEquals(day, dayLabel(easter(year))) }
        assertEquals("Carnaval", nationalHoliday(parseDate("09/02/2027")!!))
        assertEquals("Sexta-feira Santa", nationalHoliday(parseDate("26/03/2027")!!))
        assertEquals("Corpus Christi", nationalHoliday(parseDate("27/05/2027")!!))
        assertEquals("Consciência Negra", nationalHoliday(parseDate("20/11/2027")!!))
        assertNull(nationalHoliday(parseDate("24/12/2027")!!))
    }

    @Test fun dueDateSkipsWeekendHolidayAndBreaks() {
        assertEquals("07/12/2026", calendar().next("07/12/2026")) // segunda
        assertEquals("07/12/2026", calendar().next("05/12/2026")) // sábado
        // Sexta, 25/12, é Natal; depois vem o fim de semana.
        assertEquals("28/12/2026", calendar().next("25/12/2026"))
        // Carnaval de 2027: de sábado, 06/02, à Quarta de Cinzas.
        assertEquals("11/02/2027", calendar().next("06/02/2027"))
        // As férias acabam numa sexta: volta na segunda.
        assertEquals("02/08/2027", calendar(period("01/07/2027", "30/07/2027")).next("05/07/2027"))
    }

    @Test fun yearlyPeriodCrossesTheNewYear() {
        val summer = calendar(period("20/12/2020", "31/01/2021", yearly = true))
        assertEquals("01/02/2027", summer.next("22/12/2026"))
        assertEquals("01/02/2027", summer.next("15/01/2027"))
        assertEquals("18/12/2026", summer.next("18/12/2026"))
        val local = calendar(period("18/03/2000", yearly = true))
        assertEquals("19/03/2027", local.next("18/03/2027"))
    }

    @Test fun offMeansEveryDayIsGood_andAWrongPeriodDoesNotSendTheDateAway() {
        assertEquals("25/12/2026", SchoolCalendar.ALWAYS_OPEN.next("25/12/2026"))
        assertEquals("05/01/2027", calendar(period("01/01/2027", "31/12/2030")).next("05/01/2027"))
    }

    @Test fun loanRulesUseTheCalendar_andRenewalsAreStillCounted() {
        val calendar = calendar(period("01/07/2027", "30/07/2027"))
        val start = parseDate("25/06/2027")!! * DAY_MS + 15 * 60 * 60 * 1000
        assertEquals(start + 7 * DAY_MS, loanDueDate("Aluno - 8º A", start, 7, 15))
        val due = loanDueDate("Aluno - 8º A", start, 7, 15, calendar)
        assertEquals("02/08/2027", dayLabel(due / DAY_MS))
        fun loan(due: Long) = LoanEntity(1, 1, "Livro", "Autor", "Ana", "Aluno - 8º A", start, due)
        assertEquals(0, loan(due).renewals(7, 15, calendar))
        val twice = renewedDueDate(renewedDueDate(due, calendar), calendar)
        assertEquals(2, loan(twice).renewals(7, 15, calendar))
        // Feito e renovado antes de o calendário ser ligado.
        assertEquals(1, loan(start + 14 * DAY_MS).renewals(7, 15, calendar))
        assertEquals(0, loan(start + 9 * DAY_MS).renewals(7, 15, calendar))
    }

    @Test fun onlyOpenLoansStillInTimeCanMove() {
        val calendar = calendar(period("01/07/2027", "30/07/2027"))
        val now = parseDate("10/06/2027")!! * DAY_MS + 15 * 60 * 60 * 1000
        fun loan(id: Int, due: String, back: Long? = null) = LoanEntity(id, 1, "Livro", "Autor", "Ana", "Aluno - 8º A", 0, parseDate(due)!! * DAY_MS + 15 * 60 * 60 * 1000, back)
        val loans = listOf(loan(1, "05/07/2027"), loan(2, "15/06/2027"), loan(3, "06/06/2027"), loan(4, "05/07/2027", back = now))
        assertEquals(listOf(1 to "02/08/2027"), loansDueOnClosedDays(loans, calendar, now).map { (l, due) -> l.id to dayLabel(due / DAY_MS) })
        assertEquals(emptyList<Any>(), loansDueOnClosedDays(loans, SchoolCalendar(false, calendar.closed), now))
    }
}
