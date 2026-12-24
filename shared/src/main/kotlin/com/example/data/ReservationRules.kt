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

/**
 * Ordem de atendimento de um livro: primeiro as reservas aprovadas (já têm o exemplar guardado),
 * depois as que esperam, cada grupo na ordem de chegada. Reservas rejeitadas ficam fora.
 * Aprovar é como a bibliotecária escolhe quem leva o próximo exemplar.
 */
fun bookQueue(reservations: List<ReservationEntity>, bookId: Int): List<ReservationEntity> =
    reservations
        .filter { it.bookId == bookId && it.status != ReservationEntity.STATUS_REJECTED }
        .sortedWith(
            compareBy<ReservationEntity> { if (it.status == ReservationEntity.STATUS_APPROVED) 0 else 1 }
                .thenBy { it.requestDate }
                .thenBy { it.id }
        )

/** Posição da reserva na fila do livro, a partir de 1; null se ela não está na fila (rejeitada). */
fun queuePosition(reservation: ReservationEntity, reservations: List<ReservationEntity>): Int? =
    bookQueue(reservations, reservation.bookId).indexOfFirst { it.id == reservation.id }.takeIf { it >= 0 }?.plus(1)

/**
 * Motivo para não criar a reserva, ou nulo se pode. O mesmo leitor não entra duas vezes na fila do
 * mesmo livro, nem reserva o livro que já está com ele, nem reserva enquanto está bloqueado por atraso.
 */
fun reservationRefusal(
    book: BookEntity?,
    borrower: BorrowerEntity?,
    reservations: List<ReservationEntity>,
    loans: List<LoanEntity>,
    now: Long,
    overdueBlockDays: Int = DEFAULT_OVERDUE_BLOCK_DAYS
): String? = when {
    book == null -> "Livro não encontrado."
    borrower == null -> "Leitor não encontrado."
    borrower.isBlocked(now) -> "Este leitor está bloqueado por atraso."
    // Quem está bloqueado por um livro atrasado também não entra na fila: segurar um exemplar para
    // quem não pode levá-lo deixaria os outros leitores esperando.
    overdueBlockingLoan(borrower, loans, now, overdueBlockDays) != null -> overdueBlockReason(borrower, loans, now, overdueBlockDays)
    reservations.any { it.bookId == book.id && it.status != ReservationEntity.STATUS_REJECTED && it.isOf(borrower) } ->
        "${borrower.name} já está na fila de “${book.title}”."
    loans.any { it.bookId == book.id && it.returnDate == null && it.isOf(borrower) } ->
        "${borrower.name} já está com “${book.title}”."
    else -> null
}

/**
 * Motivo para o balcão não emprestar [quantity] exemplar(es) do livro a [borrower] por causa da fila,
 * ou null se pode. Exemplares disponíveis ficam guardados para quem está na fila: quem não reservou
 * só leva o que sobra depois de atender a fila inteira, e quem reservou, o que sobra depois de quem
 * está na frente dele.
 */
fun queueLendRefusal(book: BookEntity, quantity: Int, borrower: BorrowerEntity, reservations: List<ReservationEntity>): String? {
    val queue = bookQueue(reservations, book.id)
    if (queue.isEmpty()) return null
    val mine = queue.indexOfFirst { it.isOf(borrower) }
    val ahead = if (mine >= 0) mine else queue.size
    if (book.availableQuantity - ahead >= quantity) return null
    return if (mine >= 0) {
        (if (ahead == 1) "Há 1 reserva antes de ${borrower.name} na fila de “${book.title}”." else "Há $ahead reservas antes de ${borrower.name} na fila de “${book.title}”.") +
            " Empreste primeiro para quem está na frente, ou aprove a reserva de ${borrower.name} em Reservas."
    } else {
        val first = queue.first().borrowerName
        val others = queue.size - 1
        "“${book.title}” está reservado para $first" + (if (others == 0) "" else if (others == 1) " e mais 1 leitor" else " e mais $others leitores") +
            " na fila. Empreste pela reserva, em Reservas, ou ponha ${borrower.name} na fila."
    }
}

/** Transições permitidas: só uma reserva em espera pode ser aprovada ou rejeitada. */
fun canChangeStatus(from: String, to: String): Boolean =
    from == ReservationEntity.STATUS_WAITING &&
        (to == ReservationEntity.STATUS_APPROVED || to == ReservationEntity.STATUS_REJECTED)

/**
 * Motivo para recusar a promoção de uma reserva a empréstimo, ou nulo se pode promover.
 * Promover exige que a reserva esteja aprovada ou em espera, que o livro tenha exemplar
 * e que o leitor não esteja bloqueado (nem por devolução atrasada, nem por livro em atraso acima do
 * limite de Ajustes, conferido com [loans]). Com [reservations], respeita a fila: os exemplares
 * disponíveis vão primeiro para quem está na frente (veja [bookQueue]).
 */
fun promotionRefusal(
    reservation: ReservationEntity,
    book: BookEntity?,
    borrower: BorrowerEntity?,
    now: Long,
    reservations: List<ReservationEntity> = emptyList(),
    loans: List<LoanEntity> = emptyList(),
    overdueBlockDays: Int = DEFAULT_OVERDUE_BLOCK_DAYS
): String? {
    val ahead = (queuePosition(reservation, reservations) ?: 1) - 1
    return when {
        reservation.status == ReservationEntity.STATUS_REJECTED -> "A reserva foi rejeitada."
        book == null -> "Livro não encontrado."
        book.availableQuantity < 1 -> "Não há exemplar disponível de “${book.title}”."
        borrower != null && borrower.isBlocked(now) -> "Leitor bloqueado por atraso."
        // A reserva de quem está com livro atrasado acima do limite não vira empréstimo até a devolução.
        borrower != null && overdueBlockingLoan(borrower, loans, now, overdueBlockDays) != null ->
            overdueBlockReason(borrower, loans, now, overdueBlockDays)
        book.availableQuantity <= ahead -> buildString {
            append(if (ahead == 1) "Há 1 reserva antes desta na fila." else "Há $ahead reservas antes desta na fila.")
            append(" Empreste primeiro para quem está na frente")
            append(if (reservation.status == ReservationEntity.STATUS_WAITING) ", ou aprove esta reserva para passá-la à frente." else ".")
        }
        else -> null
    }
}
