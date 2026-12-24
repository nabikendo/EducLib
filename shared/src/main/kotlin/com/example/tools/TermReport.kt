package com.example.tools

import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.borrowerIn
import com.example.data.daysPastDue
import com.example.pdf.ReportDocument
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// ------------------------------------------------------------------ Bimestres

/** Dia e mês, sem ano: o calendário dos bimestres vale para todo ano até a escola mudar. */
data class MonthDay(val month: Int, val day: Int) {
    val label: String get() = String.format(Locale.ROOT, "%02d/%02d", day, month)
    internal fun key() = month * 100 + day
}

/** Bimestre [number], de [start] até [end], os dois dias inclusive. */
data class Term(val number: Int, val start: MonthDay, val end: MonthDay) {
    val name: String get() = "${number}º bimestre"

    /**
     * Início e fim (exclusivo) em milissegundos, no ano [year]. Em ano que não é bissexto, um bimestre que termina
     * em 29/02 termina em 28/02, e um que começa em 29/02 começa em 01/03: nenhum dia fica em dois bimestres.
     */
    fun range(year: Int, zone: TimeZone = TimeZone.getDefault()): Pair<Long, Long> {
        // Sem o dia 29, o Calendar passa para 01/03: já é o certo para o início e, para o fim, já é o dia seguinte.
        fun at(d: MonthDay, plusDays: Int) = Calendar.getInstance(zone).apply {
            clear(); set(year, d.month - 1, d.day)
            if (get(Calendar.DAY_OF_MONTH) == d.day) add(Calendar.DAY_OF_MONTH, plusDays)
        }.timeInMillis
        return at(start, 0) to at(end, 1)
    }
}

object Terms {
    /** Sugestão inicial; cada escola acerta as datas pelo seu calendário. */
    val DEFAULT = listOf(
        Term(1, MonthDay(2, 1), MonthDay(4, 30)), Term(2, MonthDay(5, 1), MonthDay(7, 31)),
        Term(3, MonthDay(8, 1), MonthDay(9, 30)), Term(4, MonthDay(10, 1), MonthDay(12, 20))
    )

    /** "01/02" vira 1º de fevereiro. Aceita 29/02. Devolve null se não for uma data. */
    fun parseDay(text: String): MonthDay? {
        val m = Regex("""\s*(\d{1,2})\s*/\s*(\d{1,2})\s*""").matchEntire(text) ?: return null
        val day = m.groupValues[1].toInt()
        val month = m.groupValues[2].toInt()
        if (month !in 1..12) return null
        // 2024 é bissexto: 29/02 vale.
        val max = Calendar.getInstance().apply { clear(); set(2024, month - 1, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)
        return if (day in 1..max) MonthDay(month, day) else null
    }

    /** O que há de errado nas datas, ou null se estão boas. Os bimestres vão em ordem, sem sobrepor. */
    fun problem(terms: List<Term>): String? {
        terms.forEach { if (it.start.key() > it.end.key()) return "O ${it.name} termina antes de começar." }
        terms.zipWithNext().forEach { (a, b) -> if (b.start.key() <= a.end.key()) return "O ${b.name} começa antes do fim do ${a.name}." }
        return null
    }

    fun encode(terms: List<Term>): String = terms.joinToString(";") { "${it.start.label}-${it.end.label}" }

    /** Lê o que [encode] gravou; se estiver faltando ou estragado, volta ao [DEFAULT]. */
    fun decode(text: String?): List<Term> {
        val parts = text?.split(';').orEmpty()
        if (parts.size != 4) return DEFAULT
        val terms = parts.mapIndexed { i, p ->
            val (a, b) = p.split('-').takeIf { it.size == 2 } ?: return DEFAULT
            Term(i + 1, parseDay(a) ?: return DEFAULT, parseDay(b) ?: return DEFAULT)
        }
        return if (problem(terms) == null) terms else DEFAULT
    }

    /** O bimestre de hoje; nas férias, o último que já começou (ou o 4º do ano anterior, em janeiro). */
    fun current(terms: List<Term>, now: Long, zone: TimeZone = TimeZone.getDefault()): Pair<Int, Term> {
        val year = Calendar.getInstance(zone).apply { timeInMillis = now }.get(Calendar.YEAR)
        val started = terms.lastOrNull { it.range(year, zone).first <= now }
        return if (started != null) year to started else (year - 1) to terms.last()
    }
}

// ------------------------------------------------------------------ Relatório do bimestre

data class ClassTermRow(val name: String, val registered: Int, val activeReaders: Int, val borrowed: Int, val returned: Int, val late: Int)

/** Uma linha por leitor da turma, mesmo quem não leu nada no bimestre. */
data class ReaderTermRow(val name: String, val borrowed: Int, val late: Int, val titles: List<String>)

class TermReport(val classes: List<ClassTermRow>, val books: List<Ranked>, val readers: List<ReaderTermRow>) {
    val borrowed get() = classes.sumOf { it.borrowed }
    val activeReaders get() = classes.sumOf { it.activeReaders }
}

/** Nomes das turmas que aparecem nos cadastros e nos empréstimos, em ordem. */
fun reportRooms(loans: List<LoanEntity>, borrowers: List<BorrowerEntity>): List<String> {
    val owners = loans.associate { it.id to it.borrowerIn(borrowers) }
    return (borrowers.map { it.classRoom.trim().ifEmpty { NO_CLASS } } +
        loans.map { l -> owners[l.id]?.let { it.classRoom.trim().ifEmpty { NO_CLASS } } ?: l.borrowerClass.roomOfLabel() })
        .distinct().sortedWith(compareBy({ Regex("\\d+").find(it)?.value?.toIntOrNull() ?: Int.MAX_VALUE }, { it.lowercase() }))
}

/**
 * Empréstimos feitos de [start] até [end] (exclusivo). A turma de cada empréstimo é a do cadastro de agora,
 * como no relatório da tela. "Com atraso" conta o que voltou depois do prazo e o que ainda está fora vencido.
 * Com [room], a lista de leitores é só dessa turma.
 */
fun buildTermReport(loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, start: Long, end: Long, now: Long, room: String? = null, top: Int = 10): TermReport {
    val owners = loans.associate { it.id to it.borrowerIn(borrowers) }
    fun roomOf(b: BorrowerEntity) = b.classRoom.trim().ifEmpty { NO_CLASS }
    fun room(l: LoanEntity) = owners[l.id]?.let(::roomOf) ?: l.borrowerClass.roomOfLabel()
    fun late(l: LoanEntity) = daysPastDue(l.dueDate, l.returnDate ?: now) > 0
    fun key(l: LoanEntity) = owners[l.id]?.id?.toString() ?: (l.borrowerName + "|" + l.borrowerClass)
    val inTerm = loans.filter { it.loanDate in start until end }
    val rooms = if (room != null) listOf(room) else reportRooms(inTerm, borrowers)
    val classes = rooms.map { r ->
        val mine = inTerm.filter { room(it) == r }
        ClassTermRow(
            r, borrowers.count { roomOf(it) == r }, mine.filter { it.borrowerName != FORMER_READER || owners[it.id] != null }.map(::key).distinct().size,
            mine.sumOf { it.quantity }, mine.filter { it.returnDate != null }.sumOf { it.quantity }, mine.filter(::late).sumOf { it.quantity }
        )
    }
    val scope = if (room == null) inTerm else inTerm.filter { room(it) == room }
    val order = compareByDescending<Ranked> { it.count }.thenBy { it.name.lowercase() }
    val books = scope.groupBy { it.bookId }.values.map { l -> Ranked(l[0].bookTitle, l[0].bookAuthor, l.sumOf { it.quantity }) }.sortedWith(order).take(top)
    val readers = if (room == null) emptyList() else {
        val byKey = scope.filter { it.borrowerName != FORMER_READER || owners[it.id] != null }.groupBy(::key)
        val registered = borrowers.filter { roomOf(it) == room }.map { it.id.toString() to it.name }
        val others = byKey.keys.filter { k -> registered.none { it.first == k } }.map { k -> k to byKey.getValue(k)[0].borrowerName }
        (registered + others).map { (k, name) ->
            val l = byKey[k].orEmpty()
            ReaderTermRow(name, l.sumOf { it.quantity }, l.filter(::late).sumOf { it.quantity }, l.sortedBy { it.loanDate }.map { it.bookTitle }.distinct())
        }.sortedWith(compareBy({ it.name.lowercase() }, { it.name }))
    }
    return TermReport(classes, books, readers)
}

/** PDF do bimestre, com as turmas lado a lado ou, com [room], os leitores de uma turma. */
fun termReportPdf(
    loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, term: Term, year: Int, room: String?, now: Long,
    zone: TimeZone = TimeZone.getDefault()
): ByteArray {
    val (start, end) = term.range(year, zone)
    val report = buildTermReport(loans, borrowers, start, end, now, room)
    val date = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")).apply { timeZone = zone }
    val stamp = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale.forLanguageTag("pt-BR")).apply { timeZone = zone }
    val period = "${date.format(Date(start))} a ${date.format(Date(end - 1))}"
    val doc = ReportDocument(
        "Relatório de leitura · ${term.name} de $year",
        (if (room == null) "Todas as turmas" else "Turma $room") + " · empréstimos de $period",
        "EducLib · gerado em ${stamp.format(Date(now))}"
    )
    fun plural(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"
    if (room == null) {
        val registered = report.classes.sumOf { it.registered }
        doc.figures(listOf(
            "${report.borrowed}" to "livros emprestados no bimestre",
            "${report.activeReaders}" to "leitores que pegaram livro",
            (if (registered == 0) "–" else "${Math.round(100.0 * report.activeReaders / registered)}%") to "dos $registered cadastrados",
            "${report.classes.sumOf { it.late }}" to "devolvidos ou ainda fora com atraso"
        ))
        doc.heading("Por turma")
        if (report.classes.isEmpty()) doc.paragraph("Nenhum empréstimo nem leitor cadastrado para mostrar.")
        else {
            val total = ClassTermRow("Total", registered, report.activeReaders, report.borrowed, report.classes.sumOf { it.returned }, report.classes.sumOf { it.late })
            doc.table(
                listOf(
                    ReportDocument.Column("Turma", 2.2f), ReportDocument.Column("Cadastrados", 1.2f, true), ReportDocument.Column("Leram", 1f, true),
                    ReportDocument.Column("Participação", 1.3f, true), ReportDocument.Column("Livros", 1f, true),
                    ReportDocument.Column("Devolvidos", 1.2f, true), ReportDocument.Column("Com atraso", 1.2f, true)
                ),
                (report.classes + total).map { c ->
                    listOf(c.name, "${c.registered}", "${c.activeReaders}", if (c.registered == 0) "–" else "${Math.round(100.0 * c.activeReaders / c.registered)}%", "${c.borrowed}", "${c.returned}", "${c.late}")
                },
                boldLast = true
            )
            doc.paragraph("Participação é a parte dos leitores cadastrados na turma que pegou ao menos um livro no bimestre. Com atraso conta os livros devolvidos depois do prazo e os que ainda estão fora com o prazo vencido.")
        }
    } else {
        val c = report.classes.first()
        doc.figures(listOf(
            "${c.borrowed}" to "livros emprestados no bimestre",
            "${c.activeReaders}" to (if (c.registered == 0) "leitores que pegaram livro" else "de ${plural(c.registered, "leitor cadastrado", "leitores cadastrados")} leram"),
            "${c.returned}" to "já devolvidos",
            "${c.late}" to "com atraso"
        ))
        doc.heading("Leitores da turma")
        if (report.readers.isEmpty()) doc.paragraph("Esta turma não tem leitores cadastrados nem empréstimos no bimestre.")
        else doc.table(
            listOf(ReportDocument.Column("Leitor", 2.8f), ReportDocument.Column("Livros", 0.9f, true), ReportDocument.Column("Com atraso", 1.1f, true), ReportDocument.Column("Títulos", 3.6f)),
            report.readers.map { r -> listOf(r.name, "${r.borrowed}", "${r.late}", r.titles.joinToString("; ").ifEmpty { "–" }) }
        )
    }
    if (report.books.isNotEmpty()) {
        doc.heading(if (room == null) "Livros mais lidos" else "Livros mais lidos pela turma")
        doc.table(
            listOf(ReportDocument.Column("#", 0.5f), ReportDocument.Column("Título", 4f), ReportDocument.Column("Autor", 2.6f), ReportDocument.Column("Vezes", 0.9f, true)),
            report.books.mapIndexed { i, b -> listOf("${i + 1}", b.name, b.detail.ifBlank { "–" }, "${b.count}") }
        )
    }
    doc.paragraph("A turma de cada empréstimo é a que está no cadastro do leitor hoje. Dados de alunos: guarde e envie este arquivo só para quem precisa dele.")
    return doc.build()
}

/** Pedaço de nome de arquivo sem acento nem espaço, aceito em qualquer sistema. */
internal fun fileSlug(text: String, fallback: String): String =
    java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        .replace("º", "").replace("ª", "").lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { fallback }

fun termReportFileName(term: Term, year: Int, room: String?): String {
    val slug = room?.let { fileSlug(it, "turma") } ?: "todas-as-turmas"
    return "educlib-relatorio-${year}-${term.number}bim-$slug.pdf"
}
