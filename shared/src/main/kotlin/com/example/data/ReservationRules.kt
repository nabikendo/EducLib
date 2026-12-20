package com.example.data

/*
 * Regras da fila de reservas, sem dependência de Android ou banco de dados.
 * Android e desktop usam as mesmas regras de ordem, transição e promoção.
 */

/** Fila de espera de um livro: só reservas WAITING, na ordem de chegada (requestDate, depois id). */
fun waitingQueue(reservations: List<ReservationEntity>, bookId: Int): List<ReservationEntity> =
    reservations
        .filter { it.bookId == bookId && it.status == ReservationEntity.STATUS_WAITING }
        .sortedWith(compareBy<ReservationEntity> { it.requestDate }.thenBy { it.id })

/** Transições permitidas: só uma reserva em espera pode ser aprovada ou rejeitada. */
fun canChangeStatus(from: String, to: String): Boolean =
    from == ReservationEntity.STATUS_WAITING &&
        (to == ReservationEntity.STATUS_APPROVED || to == ReservationEntity.STATUS_REJECTED)

/**
 * Motivo para recusar a promoção de uma reserva a empréstimo, ou nulo se pode promover.
 * Promover exige que a reserva esteja aprovada ou em espera, que o livro tenha exemplar
 * e que o leitor não esteja bloqueado.
 */
fun promotionRefusal(
    reservation: ReservationEntity,
    book: BookEntity?,
    borrower: BorrowerEntity?,
    now: Long
): String? = when {
    reservation.status == ReservationEntity.STATUS_REJECTED -> "A reserva foi rejeitada."
    book == null -> "Livro não encontrado."
    book.availableQuantity < 1 -> "Não há exemplar disponível de “${book.title}”."
    borrower != null && borrower.isBlocked(now) -> "Leitor bloqueado por atraso."
    else -> null
}
