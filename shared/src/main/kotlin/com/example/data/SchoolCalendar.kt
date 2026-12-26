package com.example.data

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/*
 * Os dias em que a escola não abre, para o prazo de devolução não cair neles. Um "dia" aqui é o número de dias desde
 * 01/01/1970 no calendário de quem usa: não tem hora nem fuso, e por isso é o mesmo em todos os aparelhos.
 */

private val UTC: TimeZone = TimeZone.getTimeZone("UTC")

fun dayOf(year: Int, month: Int, day: Int): Long = Math.floorDiv(GregorianCalendar(UTC).apply { clear(); set(year, month - 1, day) }.timeInMillis, DAY_MS)

/** O dia do calendário em que [millis] cai neste fuso. */
fun dayAt(millis: Long, zone: TimeZone = TimeZone.getDefault()): Long = Math.floorDiv(millis + zone.getOffset(millis), DAY_MS)

/** Ano, mês (1 a 12) e dia. */
fun partsOf(day: Long): Triple<Int, Int, Int> = GregorianCalendar(UTC).apply { timeInMillis = day * DAY_MS }
    .let { Triple(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }

/** "05/10/2026" */
fun dayLabel(day: Long): String = partsOf(day).let { (y, m, d) -> "%02d/%02d/%04d".format(java.util.Locale.ROOT, d, m, y) }

/** "05/10/2026" vira o dia; null se não for uma data que existe. */
fun parseDate(text: String): Long? {
    val m = Regex("""\s*(\d{1,2})\s*/\s*(\d{1,2})\s*/\s*(\d{4})\s*""").matchEntire(text) ?: return null
    val (d, month, y) = m.destructured.toList().map { it.toInt() }
    if (y !in 2000..2100 || month !in 1..12 || d !in 1..31) return null
    return dayOf(y, month, d).takeIf { partsOf(it) == Triple(y, month, d) }
}

private val FIXED_HOLIDAYS = mapOf(
    101 to "Confraternização Universal", 421 to "Tiradentes", 501 to "Dia do Trabalho", 907 to "Independência do Brasil",
    1012 to "Nossa Senhora Aparecida", 1102 to "Finados", 1115 to "Proclamação da República", 1120 to "Consciência Negra", 1225 to "Natal"
)

/** Contados a partir da Páscoa. Carnaval e Corpus Christi são ponto facultativo, mas as escolas não costumam abrir. */
private val EASTER_HOLIDAYS = mapOf(
    -48L to "Carnaval", -47L to "Carnaval", -46L to "Quarta-feira de Cinzas", -2L to "Sexta-feira Santa", 60L to "Corpus Christi"
)

/** O domingo de Páscoa (calendário gregoriano, algoritmo de Meeus). */
internal fun easter(year: Int): Long {
    val a = year % 19; val b = year / 100; val c = year % 100
    val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
    val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
    val n = h + l - 7 * ((a + 11 * h + 22 * l) / 451) + 114
    return dayOf(year, n / 31, n % 31 + 1)
}

fun nationalHoliday(day: Long): String? = partsOf(day).let { (y, m, d) -> FIXED_HOLIDAYS[m * 100 + d] ?: EASTER_HOLIDAYS[day - easter(y)] }

/** Um período sem aula, do dia [from] ao dia [to]. Com [yearly], só o dia e o mês valem, em qualquer ano. */
data class ClosedPeriod(val name: String, val from: Long, val to: Long, val yearly: Boolean = false) {
    private val start = key(from)
    private val end = key(to)

    operator fun contains(day: Long): Boolean = when {
        !yearly -> day in from..to
        start <= end -> key(day) in start..end
        // De 20/12 a 10/01: passa pela virada do ano.
        else -> key(day).let { it >= start || it <= end }
    }

    private fun key(day: Long) = partsOf(day).let { (_, m, d) -> m * 100 + d }
}

/** Quando [on], pula sábado, domingo, feriado nacional e [closed]. Desligado, todo dia serve, como era até a 17.5. */
class SchoolCalendar(val on: Boolean, val closed: List<ClosedPeriod>) {
    /** Por que a escola não abre em [day]; null se abre. */
    fun closedReason(day: Long): String? {
        if (!on) return null
        closed.firstOrNull { day in it }?.let { return it.name }
        nationalHoliday(day)?.let { return it }
        // 01/01/1970 foi quinta-feira.
        return when (Math.floorMod(day + 3, 7)) { 5 -> "sábado"; 6 -> "domingo"; else -> null }
    }

    /** [millis], ou o primeiro dia de aula depois dele na mesma hora. */
    fun nextOpen(millis: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val first = dayAt(millis, zone)
        val skip = (0L..MAX_SKIP).firstOrNull { closedReason(first + it) == null } ?: return millis
        if (skip == 0L) return millis
        val moved = millis + skip * DAY_MS
        return moved + zone.getOffset(millis) - zone.getOffset(moved)
    }

    companion object {
        val ALWAYS_OPEN = SchoolCalendar(false, emptyList())
        /** Períodos que cobrem mais de um ano são erro de digitação: aí o prazo fica onde estava. */
        private const val MAX_SKIP = 366L
    }
}
