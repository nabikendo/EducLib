package com.example.tools

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.borrowerIn
import com.example.data.isTeacherLoanClass
import com.example.ui.normalizeForSearch
import java.util.Calendar
import java.util.TimeZone

// ------------------------------------------------------------------ Sugestões de leitura

/** Um livro para oferecer a um leitor e o porquê. [why] nunca diz o nome de outra pessoa. */
data class ReadingTip(val book: BookEntity, val why: String)

/**
 * Livros que estão na biblioteca agora e que [reader] ainda não pegou, pelo que ele já leu: primeiro os do mesmo autor,
 * depois os que os colegas de turma leram e os do gênero que ele mais lê. Quem ainda não leu nada recebe os mais
 * procurados. A conta é feita aqui no aparelho, com o histórico que a biblioteca já tem.
 */
fun readingTips(reader: BorrowerEntity, loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, books: List<BookEntity>, limit: Int = 5): List<ReadingTip> {
    val byReader = loans.groupBy { it.borrowerIn(borrowers)?.id }
    val mine = byReader[reader.id].orEmpty()
    val byId = books.associateBy { it.id }
    fun key(text: String) = text.normalizeForSearch().trim()
    // Pelo título também: outra edição do mesmo livro não é novidade para quem já leu.
    val knownIds = mine.mapTo(HashSet()) { it.bookId }
    val knownTitles = mine.mapTo(HashSet()) { key(it.bookTitle) }
    val authors = mine.mapNotNull { key(it.bookAuthor).takeIf { a -> a.isNotEmpty() && a !in NO_AUTHOR } }.groupingBy { it }.eachCount()
    val genres = mine.mapNotNull { l -> byId[l.bookId]?.genre?.let(::key)?.takeIf { it.isNotEmpty() } }.groupingBy { it }.eachCount()
    val favorite = genres.values.maxOrNull() ?: 0

    val room = roomKey(reader.classRoom).takeIf { reader.type == "Aluno" && it.isNotEmpty() }
    val classmates = borrowers.filter { it.id != reader.id && it.type == "Aluno" && room != null && roomKey(it.classRoom) == room }
    val readByClass = HashMap<Int, Int>()
    classmates.forEach { mate -> byReader[mate.id].orEmpty().map { it.bookId }.distinct().forEach { readByClass[it] = (readByClass[it] ?: 0) + 1 } }

    class Scored(val tip: ReadingTip, val score: Double)
    return books.asSequence().filter { it.availableQuantity > 0 && it.id !in knownIds && key(it.title) !in knownTitles }.mapNotNull { b ->
        val sameAuthor = authors[key(b.author)] ?: 0
        val sameGenre = genres[key(b.genre)] ?: 0
        val mates = readByClass[b.id] ?: 0
        val why = when {
            sameAuthor > 0 -> "Do mesmo autor que já leu: ${b.author.trim()}"
            mates == 1 -> "1 colega da turma já leu"
            mates > 1 -> "$mates colegas da turma já leram"
            sameGenre > 0 -> "Do gênero que costuma ler: ${b.genre.trim()}"
            mine.isEmpty() && b.totalLoans > 0 -> "Um dos mais procurados da biblioteca"
            else -> return@mapNotNull null
        }
        val genreShare = if (favorite == 0) 0.0 else sameGenre.toDouble() / favorite
        Scored(ReadingTip(b, why), sameAuthor.coerceAtMost(3) * 3.0 + mates.coerceAtMost(5) * 1.5 + genreShare * 2 + b.totalLoans.coerceAtMost(50) / 100.0)
    }.sortedWith(compareByDescending<Scored> { it.score }.thenBy { key(it.tip.book.title) })
        // Um autor só não enche a lista.
        .groupBy { key(it.tip.book.author) }.values.flatMap { it.take(2) }.sortedByDescending { it.score }.take(limit).map { it.tip }
}

private val NO_AUTHOR = setOf("autor desconhecido", "desconhecido", "sem autor", "varios", "varios autores", "vários autores", "diversos")

// ------------------------------------------------------------------ Metas de leitura

/** Quanto a turma já leu no ano. [readers] são os alunos que devolveram pelo menos um livro. */
data class GoalProgress(val read: Int, val readers: Int, val students: Int, val goal: Int?) {
    /** De 0 a 1; null sem meta. */
    val share: Float? get() = goal?.takeIf { it > 0 }?.let { (read.toFloat() / it).coerceIn(0f, 1f) }
}

/** Livros que os alunos de [room] devolveram em [year]. Como no histórico, cada livro devolvido conta como lido. */
fun goalProgress(room: String, year: Int, loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, records: SchoolRecords, zone: TimeZone = TimeZone.getDefault()): GoalProgress {
    val key = roomKey(room)
    val students = borrowers.filter { it.type == "Aluno" && roomKey(it.classRoom) == key }.mapTo(HashSet()) { it.id }
    val calendar = Calendar.getInstance(zone)
    val read = loans.filter { l -> l.returnDate != null && calendar.apply { timeInMillis = l.returnDate }.get(Calendar.YEAR) == year }
        .mapNotNull { l -> l.borrowerIn(borrowers)?.takeIf { it.id in students && !isTeacherLoanClass(l.borrowerClass) }?.let { it.id to l } }
        // Devolver em partes divide o empréstimo em dois registros, mas é uma leitura só.
        .distinctBy { (id, l) -> Triple(id, l.bookId, l.loanDate) }
    return GoalProgress(read.size, read.map { it.first }.distinct().size, students.size, records.goal(room, year)?.books)
}

fun yearOf(time: Long, zone: TimeZone = TimeZone.getDefault()): Int = Calendar.getInstance(zone).apply { timeInMillis = time }.get(Calendar.YEAR)

/** "32 de 100 livros · 18 de 30 alunos já leram" */
fun GoalProgress.summary(): String = listOfNotNull(
    if (goal != null) "$read de $goal livros" else if (read == 1) "1 livro lido" else "$read livros lidos",
    if (students == 0) null else "$readers de $students ${if (students == 1) "aluno leu" else "alunos leram"}",
    "Meta alcançada!".takeIf { goal != null && read >= goal }
).joinToString(" · ")
