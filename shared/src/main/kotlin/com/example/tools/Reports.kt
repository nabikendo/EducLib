package com.example.tools

import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.LoanEntity
import com.example.data.borrowerIn
import com.example.data.csvCell
import com.example.data.isOverdue
import java.util.Calendar
import java.util.TimeZone

enum class ReportPeriod(val label: String) { MES("30 dias"), ANO("Este ano"), TUDO("Tudo") }

fun ReportPeriod.start(now: Long, zone: TimeZone = TimeZone.getDefault()): Long = when (this) {
    ReportPeriod.MES -> now - 30 * DAY_MS
    ReportPeriod.ANO -> Calendar.getInstance(zone).apply { timeInMillis = now; set(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    ReportPeriod.TUDO -> Long.MIN_VALUE
}

data class ClassRow(val name: String, val readers: Int, val borrowed: Int, val open: Int, val late: Int)
data class Ranked(val name: String, val detail: String, val count: Int)

class LibraryReport(val classes: List<ClassRow>, val books: List<Ranked>, val readers: List<Ranked>) {
    val borrowed = classes.sumOf { it.borrowed }
    fun classesCsv(): String = "\uFEFF" + (listOf("Turma;Leitores;Livros emprestados;Em aberto;Atrasados") +
        classes.map { listOf(it.name, "${it.readers}", "${it.borrowed}", "${it.open}", "${it.late}").joinToString(";") { c -> csvCell(c) } }).joinToString("\r\n") + "\r\n"
}

internal const val NO_CLASS = "Sem turma"
internal fun String.roomOfLabel() = substringAfter(" - ", this).trim().let { if (it.isEmpty() || it == "Sem Turma") NO_CLASS else it }

/** Emprestados contam no período; em aberto e atrasados são a situação de agora. */
fun buildReport(loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, period: ReportPeriod, now: Long, top: Int = 10): LibraryReport {
    val start = period.start(now)
    val owners = loans.associate { it.id to it.borrowerIn(borrowers) }
    fun room(l: LoanEntity) = owners[l.id]?.let { it.classRoom.trim().ifEmpty { NO_CLASS } } ?: l.borrowerClass.roomOfLabel()
    val recent = loans.filter { it.loanDate >= start }
    val open = loans.filter { it.returnDate == null }
    val rooms = (borrowers.map { it.classRoom.trim().ifEmpty { NO_CLASS } } + recent.map(::room) + open.map(::room)).distinct()
    val classes = rooms.map { r ->
        ClassRow(
            r, borrowers.count { it.classRoom.trim().ifEmpty { NO_CLASS } == r }, recent.filter { room(it) == r }.sumOf { it.quantity },
            open.filter { room(it) == r }.sumOf { it.quantity }, open.filter { room(it) == r && it.isOverdue(now) }.sumOf { it.quantity }
        )
    }.sortedWith(compareByDescending<ClassRow> { it.borrowed }.thenBy { it.name })
    val books = recent.groupBy { it.bookId }.values.map { l -> Ranked(l[0].bookTitle, l[0].bookAuthor, l.sumOf { it.quantity }) }
    // Agrupa pelo cadastro: dois leitores com o mesmo nome aparecem separados.
    val readers = recent.filter { it.borrowerName != FORMER_READER }.groupBy { owners[it.id]?.id?.toString() ?: (it.borrowerName + it.borrowerClass) }.values
        .map { l -> Ranked(owners[l[0].id]?.name ?: l[0].borrowerName, room(l[0]), l.sumOf { it.quantity }) }
    val order = compareByDescending<Ranked> { it.count }.thenBy { it.name.lowercase() }
    return LibraryReport(classes, books.sortedWith(order).take(top), readers.sortedWith(order).take(top))
}
