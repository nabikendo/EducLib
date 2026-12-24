package com.example.notice

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.ReservationEntity
import com.example.data.afterReturn
import com.example.data.bookQueue
import com.example.data.borrowerIn
import com.example.data.isTeacherLoanClass
import com.example.data.readerBlockReason

/*
 * Aviso de reserva: quando um livro volta, a mensagem para quem é o próximo da fila já sai escrita. Como no
 * aviso de atraso, o app só monta o texto e abre o WhatsApp; quem envia é a pessoa.
 * Usado pelo app Android e pelo app de computador, para os dois escreverem o mesmo aviso.
 */

/** Uma reserva que já tem exemplar guardado: falta avisar o leitor e entregar o livro. */
data class ReadyReservation(
    val reservation: ReservationEntity,
    override val borrower: BorrowerEntity?,
    /** Por que o leitor ainda não pode levar o livro (bloqueio por atraso), ou null. */
    val blockReason: String? = null,
    /** O livro no acervo: a reserva guarda o título do dia em que foi feita, e ele pode ter sido corrigido. */
    val book: BookEntity? = null
) : NoticeTarget {
    val id: Int get() = reservation.id
    val title: String get() = (book?.title ?: reservation.bookTitle).trim()
    val loanClass: String get() = reservation.borrowerClass
    override val name: String get() = (borrower?.name ?: reservation.borrowerName).trim()
    override val isStudent: Boolean get() = !isTeacherLoanClass(loanClass)
}

/** Reservas que têm exemplar agora: em cada livro, tantas quantos são os exemplares disponíveis, na ordem da fila. */
private fun served(books: List<BookEntity>, reservations: List<ReservationEntity>): List<ReservationEntity> {
    val byId = books.associateBy { it.id }
    return reservations.map { it.bookId }.distinct().flatMap { id ->
        bookQueue(reservations, id).take((byId[id]?.availableQuantity ?: 0).coerceAtLeast(0))
    }
}

/**
 * As reservas que já podem sair, por título e ordem da fila. O leitor bloqueado continua na lista, com o
 * motivo: o exemplar está guardado para ele, mas chamá-lo para buscar um livro que não pode levar seria engano.
 */
fun readyReservations(
    books: List<BookEntity>, reservations: List<ReservationEntity>, borrowers: List<BorrowerEntity>, loans: List<LoanEntity>,
    now: Long, overdueBlockDays: Int
): List<ReadyReservation> {
    val byId = books.associateBy { it.id }
    return served(books, reservations).map { r ->
        val reader = r.borrowerIn(borrowers)
        ReadyReservation(r, reader, reader?.let { readerBlockReason(it, loans, now, overdueBlockDays) }, byId[r.bookId])
    }.sortedBy { it.title.lowercase() }
}

/** As reservas que ganharam exemplar entre [before] e [after]. */
fun reachedReservations(before: List<BookEntity>, after: List<BookEntity>, reservations: List<ReservationEntity>): List<ReservationEntity> {
    val already = served(before, reservations).map { it.id }.toSet()
    return served(after, reservations).filter { it.id !in already }
}

/** Os livros que precisam ser separados para a fila quando estes empréstimos forem devolvidos inteiros. */
fun titlesToSetAside(loanIds: List<Int>, loans: List<LoanEntity>, books: List<BookEntity>, reservations: List<ReservationEntity>): List<String> {
    val back = loans.filter { it.id in loanIds && it.returnDate == null }.groupBy { it.bookId }.mapValues { (_, l) -> l.sumOf { it.quantity } }
    val after = books.map { b -> back[b.id]?.let { b.afterReturn(it) } ?: b }
    val byId = books.associateBy { it.id }
    return reachedReservations(books, after, reservations).map { (byId[it.bookId]?.title ?: it.bookTitle).trim() }.distinct()
}

/** Texto do aviso, sem emojis e sem prazo: o app não cancela a reserva de quem demora. */
fun reservationNoticeText(ready: ReadyReservation, recipient: NoticeRecipient): String {
    if (recipient == NoticeRecipient.GUARDIAN && ready.isStudent) {
        val turma = classOf(ready.loanClass).let { if (it.isBlank()) "" else " (turma $it)" }
        return "Olá! Aqui é da biblioteca da escola. O livro “${ready.title}”, reservado por ${ready.name}$turma, já está disponível e guardado na biblioteca." +
            "\n\nVocê pode ajudar a lembrar de retirar? Obrigado!"
    }
    val firstName = ready.name.substringBefore(' ')
    return (if (firstName.isBlank()) "Olá! " else "Olá, $firstName! ") +
        "Aqui é da biblioteca da escola. O livro “${ready.title}”, que você reservou, já está disponível e guardado para você." +
        "\n\nPasse na biblioteca para retirar assim que puder. Obrigado!"
}
