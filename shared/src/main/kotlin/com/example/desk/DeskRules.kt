package com.example.desk

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.Isbn
import com.example.data.LoanEntity
import com.example.data.ReservationEntity
import com.example.data.isOverdue
import com.example.data.queueLendRefusal
import com.example.network.IsbnLookup
import com.example.data.isOf
import com.example.data.loanRefusal
import com.example.data.DEFAULT_OVERDUE_BLOCK_DAYS
import com.example.data.isBlocked
import com.example.data.overdueBlockingLoan
import com.example.print.bookCode
import com.example.print.borrowerCode
import com.example.ui.isFuzzyMatch
import com.example.ui.normalizeForSearch

/** Um livro do balcão e quantos exemplares dele. */
data class DeskItem(val bookId: Int, val quantity: Int = 1)

/**
 * Por que este empréstimo não pode ser feito, ou null se pode. Confere todos os livros antes de gravar
 * qualquer um: ou saem todos, ou não sai nenhum. Com [reservations], os exemplares guardados para a
 * fila de reservas não saem pelo balcão (veja [queueLendRefusal]).
 */
fun deskRefusal(
    items: List<DeskItem>,
    borrower: BorrowerEntity?,
    books: List<BookEntity>,
    loans: List<LoanEntity>,
    now: Long,
    studentLimit: Int = 0,
    reservations: List<ReservationEntity> = emptyList(),
    overdueBlockDays: Int = DEFAULT_OVERDUE_BLOCK_DAYS
): String? {
    if (borrower == null) return "Leitor não encontrado."
    if (items.isEmpty()) return "Escolha pelo menos um livro."
    if (items.distinctBy { it.bookId }.size != items.size) return "O mesmo livro aparece duas vezes."
    if (studentLimit > 0 && borrower.type == "Aluno") {
        val has = loans.filter { it.returnDate == null && it.isOf(borrower) }.sumOf { it.quantity }
        if (has + items.sumOf { it.quantity } > studentLimit)
            return "O limite é de $studentLimit ${if (studentLimit == 1) "livro" else "livros"} por aluno, e ${borrower.name} " + (if (has == 0) "ainda não tem nenhum." else "já está com $has.")
    }
    return items.firstNotNullOfOrNull { item -> loanRefusal(books.firstOrNull { it.id == item.bookId }, item.quantity, borrower, loans, now, overdueBlockDays) }
        ?: items.firstNotNullOfOrNull { item -> books.firstOrNull { it.id == item.bookId }?.let { queueLendRefusal(it, item.quantity, borrower, reservations) } }
}

/** O que um código lido no balcão representa. */
sealed interface Scanned {
    data class Reader(val borrower: BorrowerEntity) : Scanned
    data class Title(val book: BookEntity) : Scanned
    /** Mais de um cadastro tem este código: escolher por conta própria emprestaria no nome errado. */
    data class Ambiguous(val what: String) : Scanned
    data object Unknown : Scanned
}

/** Carteirinha ou livro? O ISBN decide primeiro; depois a matrícula ou o nome; por fim, a etiqueta sem ISBN. */
fun readCode(code: String, borrowers: List<BorrowerEntity>, books: List<BookEntity>): Scanned {
    val text = code.trim()
    if (text.isEmpty()) return Scanned.Unknown
    // O add-on de preço que alguns leitores USB digitam junto ("…484951990") não atrapalha.
    (Isbn.toIsbn13(text) ?: IsbnLookup.isbnFrom(text))?.let { isbn ->
        val found = books.filter { Isbn.toIsbn13(it.isbn) == isbn }
        if (found.size == 1) return Scanned.Title(found.single())
        if (found.size > 1) return Scanned.Ambiguous("Mais de um livro tem este ISBN. Escolha pelo título.")
    }
    // Sem os acentos só quando não há igual: muitos leitores USB não sabem digitar "João".
    val readers = borrowers.filter { borrowerCode(it).equals(text, ignoreCase = true) }
        .ifEmpty { text.normalizeForSearch().let { plain -> borrowers.filter { borrowerCode(it).normalizeForSearch() == plain } } }
    if (readers.size == 1) return Scanned.Reader(readers.single())
    if (readers.size > 1) return Scanned.Ambiguous("Mais de um leitor tem este código. Escolha pelo nome.")
    val titles = books.filter { bookCode(it).let { c -> !c.isIsbn && c.text.equals(text, ignoreCase = true) } }
    return when (titles.size) {
        0 -> Scanned.Unknown
        1 -> Scanned.Title(titles.single())
        else -> Scanned.Ambiguous("Mais de um livro tem esta etiqueta. Escolha pelo título.")
    }
}

/**
 * O texto digitado seguido de Enter é um código, e não o começo de uma busca? É o que o leitor USB faz.
 * Uma palavra só, com número, que não é de ninguém ("2024001", "AB-123") também conta como código: escolher
 * o primeiro parecido da lista emprestaria para a pessoa errada. Começo de turma ("33.02") ou de título
 * ("1984") continua sendo busca.
 */
fun isDeskCode(text: String, borrowers: List<BorrowerEntity>, books: List<BookEntity>): Boolean {
    val code = text.trim()
    if (code.isEmpty()) return false
    if (readCode(code, borrowers, books) != Scanned.Unknown) return true
    if (IsbnLookup.isbnFrom(code) != null) return true
    val plain = code.normalizeForSearch()
    return code.any { it.isDigit() } && code.none { it.isWhitespace() } &&
        borrowers.none { it.classRoom.normalizeForSearch().startsWith(plain) } && books.none { it.title.normalizeForSearch().startsWith(plain) }
}

internal fun unknownCode(code: String): String =
    "O código “${code.trim().take(40)}” não é de nenhum leitor nem livro cadastrado. Se for uma carteirinha, a matrícula pode ter mudado: escolha pelo nome."

/** Uma opção do campo de etiquetas: um leitor, um livro ou um empréstimo. */
data class TokenOption(
    val id: Int,
    val title: String,
    val detail: String = "",
    /** Aviso curto, como "Bloqueado" ou "Atrasado". */
    val alert: String? = null,
    val enabled: Boolean = true,
    val keywords: String = ""
)

/** Combina com a busca: começo de palavra primeiro, depois o resto, na ordem original. */
internal fun filterOptions(query: String, options: List<TokenOption>, max: Int = 60): List<TokenOption> {
    val q = query.trim()
    if (q.isEmpty()) return options.take(max)
    val plain = q.normalizeForSearch()
    fun rank(o: TokenOption): Int {
        val title = o.title.normalizeForSearch()
        return when {
            title.startsWith(plain) -> 0
            title.split(' ').any { it.startsWith(plain) } -> 1
            title.contains(plain) -> 2
            (o.detail + " " + o.keywords).normalizeForSearch().contains(plain) -> 3
            q.length >= 4 && isFuzzyMatch(q, o.title) -> 4
            else -> 9
        }
    }
    return options.map { it to rank(it) }.filter { it.second < 9 }.sortedBy { it.second }.map { it.first }.take(max)
}

/** Trecho do título que casou com a busca, para realçar. Vale também sem os acentos. */
internal fun matchRange(query: String, title: String): IntRange? {
    val q = query.trim().normalizeForSearch()
    if (q.isEmpty()) return null
    val plain = title.map { c -> c.toString().normalizeForSearch().firstOrNull() ?: c }.joinToString("")
    val at = plain.indexOf(q)
    return if (at < 0) null else at until (at + q.length)
}

fun readerOptions(borrowers: List<BorrowerEntity>, loans: List<LoanEntity>, now: Long, overdueBlockDays: Int = DEFAULT_OVERDUE_BLOCK_DAYS): List<TokenOption> {
    val late = loans.filter { it.isOverdue(now) }
    return borrowers.sortedBy { it.name.normalizeForSearch() }.map { b ->
        TokenOption(
            b.id, b.name, "${b.type} · ${b.classRoom.ifBlank { b.identifier }.ifBlank { "sem turma" }}",
            alert = when {
                b.isBlocked(now) || overdueBlockingLoan(b, late, now, overdueBlockDays) != null -> "Bloqueado"
                late.any { it.isOf(b) } -> "Com atraso"
                else -> null
            },
            keywords = b.identifier
        )
    }
}

fun bookOptions(books: List<BookEntity>): List<TokenOption> = books.sortedWith(compareBy({ it.availableQuantity <= 0 }, { it.title.normalizeForSearch() })).map { b ->
    TokenOption(b.id, b.title, b.author, alert = if (b.availableQuantity <= 0) "Emprestado" else null, enabled = b.availableQuantity > 0, keywords = b.isbn)
}
