package com.example.tools

import com.example.data.isAuthorName
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.borrowerIn
import com.example.pdf.ReportDocument
import java.text.Collator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Um livro que a pessoa pegou. [returned] é nulo enquanto ele está com ela. */
data class ReadingEntry(val bookId: Int, val title: String, val author: String, val pages: Int?, val taken: Long, val returned: Long?, val year: Int)

/** Tudo o que um leitor já pegou na biblioteca, do mais recente para o mais antigo. */
class ReadingHistory(val entries: List<ReadingEntry>) {
    private val read = entries.filter { it.returned != null }

    /** Livros diferentes já devolvidos: pegar o mesmo livro de novo não conta duas vezes. */
    val booksRead: Int = read.distinctBy { it.bookId }.size
    val authors: Int = read.map { it.author.trim().lowercase() }.filter(::isAuthorName).distinct().size
    /** Só dos livros com o número de páginas no acervo. */
    val pages: Int = read.distinctBy { it.bookId }.sumOf { it.pages ?: 0 }
    val reading: Int = entries.filter { it.returned == null }.distinctBy { it.bookId }.size
    val years: List<Int> = entries.map { it.year }.distinct().sortedDescending()

    /** O histórico só do ano [year]; nulo é tudo. */
    fun of(year: Int?): ReadingHistory = if (year == null) this else ReadingHistory(entries.filter { it.year == year })
}

/**
 * Histórico de [borrower], pelo cadastro e não só pelo nome: dois alunos com o mesmo nome não se misturam.
 * [borrowers] são todos os leitores. O ano é o do dia em que o livro foi pego, como nos relatórios.
 */
fun buildReadingHistory(
    borrower: BorrowerEntity, loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, books: List<BookEntity>, zone: TimeZone = TimeZone.getDefault()
): ReadingHistory = historyOf(loans.filter { it.borrowerIn(borrowers)?.id == borrower.id }, pageCounts(books), zone)

/** Histórico de cada um de [readers], com os empréstimos separados uma vez só. Quem nunca pegou livro fica de fora. */
fun buildReadingHistories(
    readers: List<BorrowerEntity>, loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, books: List<BookEntity>, zone: TimeZone = TimeZone.getDefault()
): List<ReaderHistory> {
    if (readers.isEmpty()) return emptyList()
    val pages = pageCounts(books)
    val byReader = loans.groupBy { it.borrowerId ?: it.borrowerIn(borrowers)?.id }
    return readers.mapNotNull { r -> byReader[r.id]?.let { ReaderHistory(r, historyOf(it, pages, zone)) } }
}

class ReaderHistory(val reader: BorrowerEntity, val history: ReadingHistory)

private fun pageCounts(books: List<BookEntity>): Map<Int, Int?> = books.associate { it.id to it.pageCount?.takeIf { n -> n > 0 } }

/** [loans] já são só de um leitor. */
private fun historyOf(loans: List<LoanEntity>, pages: Map<Int, Int?>, zone: TimeZone): ReadingHistory {
    val calendar = Calendar.getInstance(zone)
    return ReadingHistory(
        loans
            // Devolver parte dos exemplares divide o empréstimo em dois registros; aqui ele volta a ser um só.
            .groupBy { it.bookId to it.loanDate }.values.map { parts ->
                val l = parts[0]
                val returned = if (parts.any { it.returnDate == null }) null else parts.maxOf { it.returnDate!! }
                ReadingEntry(l.bookId, l.bookTitle, l.bookAuthor, pages[l.bookId], l.loanDate, returned, calendar.apply { timeInMillis = l.loanDate }.get(Calendar.YEAR))
            }.sortedWith(compareByDescending<ReadingEntry> { it.taken }.thenBy { it.title.lowercase() })
    )
}

/** "3 livros lidos · 2 autores · 540 páginas · 1 em leitura" */
fun ReadingHistory.summary(): String = listOfNotNull(
    if (booksRead == 1) "1 livro lido" else "$booksRead livros lidos",
    if (authors == 0) null else if (authors == 1) "1 autor" else "$authors autores",
    if (pages == 0) null else if (pages == 1) "1 página" else "${thousands(pages)} páginas",
    if (reading == 0) null else "$reading em leitura"
).joinToString(" · ")

private fun thousands(n: Int) = String.format(Locale.forLanguageTag("pt-BR"), "%,d", n)

/** PDF para o boletim ou o portfólio: só o que foi lido. Atrasos e bloqueios ficam de fora. */
fun readingHistoryPdf(borrower: BorrowerEntity, history: ReadingHistory, year: Int?, now: Long, zone: TimeZone = TimeZone.getDefault()): ByteArray {
    val date = historyDate(zone)
    val shown = history.of(year)
    val doc = ReportDocument(HISTORY_TITLE, historySubtitle(borrower, shown, year), historyFooter(date, now), historyRunning(borrower))
    doc.readingHistory(shown, date)
    return doc.build()
}

/**
 * Um PDF só com o histórico de todos em [readers], por turma e nome. Cada aluno começa numa folha nova, com a
 * numeração própria, para imprimir tudo de uma vez e entregar separado.
 */
fun readingHistoriesPdf(readers: List<ReaderHistory>, now: Long, zone: TimeZone = TimeZone.getDefault()): ByteArray {
    require(readers.isNotEmpty())
    val date = historyDate(zone)
    val collator = Collator.getInstance(Locale.forLanguageTag("pt-BR"))
    val sorted = readers.sortedWith(compareBy<ReaderHistory> { it.reader.classRoom.trim() }.thenBy(collator) { it.reader.name.trim() })
    var doc: ReportDocument? = null
    sorted.forEach { r ->
        val subtitle = historySubtitle(r.reader, r.history, null)
        val part = doc?.apply { startPart(HISTORY_TITLE, subtitle, historyRunning(r.reader)) }
            ?: ReportDocument(HISTORY_TITLE, subtitle, historyFooter(date, now), historyRunning(r.reader)).also { doc = it }
        part.readingHistory(r.history, date)
    }
    return doc!!.build()
}

private const val HISTORY_TITLE = "Histórico de leitura"
private fun historyDate(zone: TimeZone) = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")).apply { timeZone = zone }
private fun historyFooter(date: SimpleDateFormat, now: Long) = "EducLib · gerado em ${date.format(Date(now))}"
/** Uma folha solta do portfólio ainda diz de quem é. */
private fun historyRunning(borrower: BorrowerEntity) = "$HISTORY_TITLE · ${borrower.name.trim()}"

private fun historySubtitle(borrower: BorrowerEntity, shown: ReadingHistory, year: Int?): String {
    val room = borrower.classRoom.trim()
    val years = shown.years
    val period = when {
        year != null -> "ano de $year"
        years.size > 1 -> "de ${years.last()} a ${years.first()}"
        else -> years.firstOrNull()?.let { "ano de $it" }
    }
    return listOfNotNull(
        borrower.name.trim(), room.ifEmpty { null }?.let { if (borrower.type == "Aluno") "Turma $it" else "Turmas $it" }, period
    ).joinToString(" · ")
}

private fun ReportDocument.readingHistory(shown: ReadingHistory, date: SimpleDateFormat) {
    figures(listOfNotNull(
        "${shown.booksRead}" to if (shown.booksRead == 1) "livro lido" else "livros lidos",
        "${shown.authors}" to if (shown.authors == 1) "autor diferente" else "autores diferentes",
        (thousands(shown.pages) to if (shown.pages == 1) "página lida" else "páginas lidas").takeIf { shown.pages > 0 },
        ("${shown.reading}" to "em leitura agora").takeIf { shown.reading > 0 }
    ))
    if (shown.entries.isEmpty()) paragraph("Nenhum livro emprestado neste período.")
    shown.entries.groupBy { it.year }.forEach { (y, list) ->
        heading("$y")
        table(
            listOf(
                ReportDocument.Column("Livro", 3.8f), ReportDocument.Column("Autor", 2.6f), ReportDocument.Column("Páginas", 0.9f, true),
                ReportDocument.Column("Pegou em", 1.2f, true), ReportDocument.Column("Devolveu em", 1.3f, true)
            ),
            list.map { e -> listOf(e.title, e.author.ifBlank { "–" }, e.pages?.toString() ?: "–", date.format(Date(e.taken)), e.returned?.let { date.format(Date(it)) } ?: "em leitura") }
        )
    }
    paragraph(
        "Feito com os empréstimos registrados na biblioteca da escola. Cada livro devolvido conta como lido." +
            if (shown.pages > 0 && shown.entries.any { it.returned != null && it.pages == null }) " O total de páginas soma só os livros que têm esse número no acervo." else ""
    )
}

fun readingHistoryFileName(borrower: BorrowerEntity, year: Int?): String =
    "educlib-historico-${fileSlug(borrower.name, "leitor")}${year?.let { "-$it" }.orEmpty()}.pdf"
