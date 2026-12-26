package com.example.data

import java.util.TimeZone

/*
 * Regras de circulação do EducLib, sem dependência de Android ou banco de dados.
 * Usadas pelo app Android (LibraryRepository) e pelo app de desktop, para que os dois
 * calculem prazos, devoluções e penalidades da mesma forma.
 */

const val DAY_MS: Long = 24L * 60 * 60 * 1000
const val DEFAULT_STUDENT_LOAN_DAYS = 7L
const val DEFAULT_TEACHER_LOAN_DAYS = 15L
const val RENEWAL_DAYS = 7L

/** Texto gravado em `LoanEntity.borrowerClass`, igual ao que o app Android grava. */
fun BorrowerEntity.loanClassLabel(): String =
    if (type == "Aluno") "Aluno - ${classRoom.ifBlank { identifier }}"
    else "Prof - ${classRoom.ifBlank { "Sem Turma" }}"

fun isTeacherLoanClass(borrowerClass: String) = borrowerClass.startsWith("Prof", ignoreCase = true)

/** Se o último dia cai num dia sem aula de [calendar], o prazo vai até o próximo dia de aula. */
fun loanDueDate(
    borrowerClass: String, loanDate: Long, studentDays: Long, teacherDays: Long, calendar: SchoolCalendar = SchoolCalendar.ALWAYS_OPEN
): Long = calendar.nextOpen(loanDate + (if (isTeacherLoanClass(borrowerClass)) teacherDays else studentDays) * DAY_MS)

/** O prazo depois de renovar: mais [RENEWAL_DAYS] dias, também sem cair em dia sem aula. */
fun renewedDueDate(dueDate: Long, calendar: SchoolCalendar = SchoolCalendar.ALWAYS_OPEN): Long = calendar.nextOpen(dueDate + RENEWAL_DAYS * DAY_MS)

/**
 * Quantas vezes o empréstimo foi renovado, pelo prazo que passou do inicial. O prazo de professor é maior
 * que o de aluno, e isso não é renovação. Se a conta não fecha (o prazo ou o calendário mudou em Ajustes), é 0.
 * Um empréstimo feito antes de o calendário ser ligado continua contado em semanas exatas.
 */
fun LoanEntity.renewals(studentDays: Long, teacherDays: Long, calendar: SchoolCalendar = SchoolCalendar.ALWAYS_OPEN): Int {
    fun count(with: SchoolCalendar): Int? {
        var due = loanDueDate(borrowerClass, loanDate, studentDays, teacherDays, with)
        var times = 0
        while (due < dueDate) { due = renewedDueDate(due, with); times++ }
        return times.takeIf { due == dueDate }
    }
    return (if (calendar.on) count(calendar) else null) ?: count(SchoolCalendar.ALWAYS_OPEN) ?: 0
}

/**
 * Empréstimos em aberto, ainda no prazo, que vencem num dia sem aula, com o prazo que passariam a ter. É o caso de quem
 * cadastra as férias depois de emprestar. Os atrasados ficam como estão: a escola estava aberta quando venceram.
 */
fun loansDueOnClosedDays(loans: List<LoanEntity>, calendar: SchoolCalendar, now: Long): List<Pair<LoanEntity, Long>> =
    if (!calendar.on) emptyList()
    else loans.filter { it.returnDate == null && it.daysLate(now) == 0L }.map { it to calendar.nextOpen(it.dueDate) }.filter { (loan, due) -> due != loan.dueDate }

fun BorrowerEntity.isBlocked(now: Long): Boolean = blockedUntil != null && blockedUntil > now

/*
 * Bloqueio por atraso em aberto: quem está com um livro atrasado há mais de N dias não pega outro até
 * devolver. N fica em Ajustes; [OVERDUE_BLOCK_OFF] desliga. O padrão, 0, bloqueia já no primeiro dia de
 * atraso, que era a regra fixa do balcão antes de virar ajuste.
 */
const val OVERDUE_BLOCK_OFF = -1
const val DEFAULT_OVERDUE_BLOCK_DAYS = 0
const val MAX_OVERDUE_BLOCK_DAYS = 60

/** Valor guardado em Ajustes já conferido: fora da faixa vale o padrão. */
fun sanitizeOverdueBlockDays(value: Int?): Int =
    value?.takeIf { it == OVERDUE_BLOCK_OFF || it in 0..MAX_OVERDUE_BLOCK_DAYS } ?: DEFAULT_OVERDUE_BLOCK_DAYS

/**
 * Dias de atraso de um prazo, contados no calendário. O prazo guarda a hora do empréstimo, mas quem lê
 * "Devolver até 08/10" tem o dia 08 inteiro: o atraso começa no dia 09, e aí já é 1 dia a qualquer hora.
 * É a única conta de atraso do EducLib: telas, bloqueio, avisos e relatórios usam esta.
 */
fun daysPastDue(dueDate: Long, at: Long, zone: TimeZone = TimeZone.getDefault()): Long =
    (dayAt(at, zone) - dayAt(dueDate, zone)).coerceAtLeast(0)

/** Dias de atraso de um empréstimo em aberto; 0 se está no prazo ou já voltou. */
fun LoanEntity.daysLate(now: Long, zone: TimeZone = TimeZone.getDefault()): Long =
    if (returnDate != null) 0 else daysPastDue(dueDate, now, zone)

/** Em aberto e com o dia do prazo já passado. */
fun LoanEntity.isOverdue(now: Long, zone: TimeZone = TimeZone.getDefault()): Boolean = daysLate(now, zone) > 0

/** Texto do ajuste, igual no celular e no computador. */
fun overdueBlockLabel(days: Int): String = when {
    days < 0 -> "Desligado"
    days == 0 -> "Já no primeiro dia de atraso"
    days == 1 -> "Depois de 1 dia de atraso"
    else -> "Depois de $days dias de atraso"
}

/**
 * O empréstimo em aberto que bloqueia o leitor (o mais atrasado), ou null se ele pode pegar livro.
 * Bloqueia quando o atraso passa de [limitDays] dias.
 */
fun overdueBlockingLoan(borrower: BorrowerEntity, loans: List<LoanEntity>, now: Long, limitDays: Int): LoanEntity? =
    overdueBlockingLoans(borrower, loans, now, limitDays).firstOrNull()

/** Empréstimos em aberto do leitor com atraso acima do limite, o mais atrasado primeiro. */
private fun overdueBlockingLoans(borrower: BorrowerEntity, loans: List<LoanEntity>, now: Long, limitDays: Int): List<LoanEntity> =
    if (limitDays < 0) emptyList()
    else loans.filter { it.isOf(borrower) && it.daysLate(now) > limitDays }.sortedBy { it.dueDate }

/** Motivo do bloqueio por atraso em aberto, para mostrar na tela, ou null se não há bloqueio. */
fun overdueBlockReason(borrower: BorrowerEntity, loans: List<LoanEntity>, now: Long, limitDays: Int): String? {
    val blocking = overdueBlockingLoans(borrower, loans, now, limitDays)
    val loan = blocking.firstOrNull() ?: return null
    val late = loan.daysLate(now)
    val others = blocking.size - 1
    return buildString {
        append("${borrower.name} está bloqueado(a) por atraso: “${loan.bookTitle}” está atrasado há ")
        append(if (late == 1L) "1 dia" else "$late dias")
        if (others == 1) append(", e mais 1 livro também") else if (others > 1) append(", e mais $others livros também")
        if (limitDays > 0) append(" (o limite em Ajustes é de ${if (limitDays == 1) "1 dia" else "$limitDays dias"})")
        append(". Registre a devolução antes de um novo empréstimo.")
    }
}

/**
 * Por que o leitor não pode pegar livro agora, ou null se pode: o bloqueio que vem depois de uma
 * devolução atrasada ([BorrowerEntity.blockedUntil]) ou um livro em atraso acima do limite de Ajustes.
 */
fun readerBlockReason(borrower: BorrowerEntity, loans: List<LoanEntity>, now: Long, limitDays: Int): String? = when {
    borrower.isBlocked(now) -> "${borrower.name} está bloqueado(a) por atraso até ${dayMonthYear(borrower.blockedUntil!!)}."
    else -> overdueBlockReason(borrower, loans, now, limitDays)
}

private fun dayMonthYear(millis: Long): String =
    java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.forLanguageTag("pt-BR")).format(java.util.Date(millis))

/** Motivo para recusar um empréstimo, ou nulo se pode emprestar. */
fun loanRefusal(
    book: BookEntity?,
    quantity: Int,
    borrower: BorrowerEntity?,
    activeLoans: List<LoanEntity>,
    now: Long,
    overdueBlockDays: Int = DEFAULT_OVERDUE_BLOCK_DAYS
): String? = when {
    book == null -> "Livro não encontrado."
    quantity <= 0 -> "A quantidade deve ser maior que zero."
    book.availableQuantity < quantity -> "Só há ${book.availableQuantity} exemplar(es) disponível(is) de “${book.title}”."
    borrower != null && borrower.isBlocked(now) -> "${borrower.name} está bloqueado(a) por atraso."
    borrower != null -> overdueBlockReason(borrower, activeLoans, now, overdueBlockDays)
    else -> null
}

/**
 * Motivo para não dar mais uma semana a este empréstimo, ou null se pode renovar.
 *
 * Livro atrasado não renova: a data nova apagaria o atraso e, com ele, o bloqueio que vem na devolução
 * ([penaltyBlockedUntil]). Livro que alguém está esperando também não: cada exemplar livre atende um
 * leitor da fila ([bookQueue]), e quem fica sem nenhum precisa deste. A reserva do próprio leitor não
 * conta. Sem [book] (a tela ainda não o carregou), a fila não é conferida.
 */
fun renewalRefusal(
    loan: LoanEntity,
    book: BookEntity?,
    borrower: BorrowerEntity?,
    reservations: List<ReservationEntity>,
    now: Long
): String? {
    if (loan.returnDate != null) return "Empréstimos devolvidos não podem ser renovados."
    if (loan.isOverdue(now)) return "Não dá para renovar um livro atrasado. Registre a devolução."
    if (book == null) return null
    val waiting = bookQueue(reservations, loan.bookId)
        .filterNot { borrower != null && it.isOf(borrower) }
        .drop(book.availableQuantity.coerceAtLeast(0))
    val next = waiting.firstOrNull()?.borrowerName ?: return null
    val who = when (val others = waiting.size - 1) {
        0 -> "$next está"
        1 -> "$next e mais 1 leitor estão"
        else -> "$next e mais $others leitores estão"
    }
    return "Não dá para renovar: $who na fila deste livro. Veja em Reservas."
}

/** Livro depois de emprestar [quantity] exemplares. */
fun BookEntity.afterLoan(quantity: Int, loanDate: Long): BookEntity = copy(
    availableQuantity = availableQuantity - quantity,
    totalLoans = totalLoans + quantity,
    useFrequency = useFrequency + quantity,
    lastLoanDate = loanDate
)

/**
 * Resultado de uma devolução total ou parcial. Na parcial, o empréstimo original fica ativo com o
 * restante e [returnedRecord] guarda no histórico a parte devolvida (com id 0, a ser atribuído).
 */
data class ReturnOutcome(val updatedLoan: LoanEntity, val returnedRecord: LoanEntity?, val returnedQuantity: Int)

fun LoanEntity.applyReturn(requestedQuantity: Int, returnDate: Long): ReturnOutcome? {
    if (this.returnDate != null) return null
    val returned = if (requestedQuantity <= 0 || requestedQuantity >= quantity) quantity else requestedQuantity
    return if (returned == quantity) {
        ReturnOutcome(copy(returnDate = returnDate), null, returned)
    } else {
        ReturnOutcome(copy(quantity = quantity - returned), copy(id = 0, uid = "", quantity = returned, returnDate = returnDate), returned)
    }
}

fun BookEntity.afterReturn(returnedQuantity: Int): BookEntity =
    copy(availableQuantity = (availableQuantity + returnedQuantity).coerceAtMost(totalQuantity))

/** Novo bloqueio após devolução atrasada (um dia de bloqueio por dia de atraso), ou nulo se não houve atraso. */
fun penaltyBlockedUntil(loan: LoanEntity, returnDate: Long, currentBlockedUntil: Long?, now: Long): Long? {
    val overdueDays = daysPastDue(loan.dueDate, returnDate)
    if (overdueDays == 0L) return null
    return maxOf(currentBlockedUntil ?: now, now) + overdueDays * DAY_MS
}

/**
 * Um livro só pode ser excluído quando ninguém está com ele. Empréstimos devolvidos ficam como
 * histórico (guardam título e autor) e reservas do livro são removidas junto com ele.
 */
fun bookDeletionRefusal(book: BookEntity, loans: List<LoanEntity>): String? {
    val active = loans.filter { it.bookId == book.id && it.returnDate == null }.sumOf { it.quantity }
    return if (active > 0) "“${book.title}” tem $active exemplar(es) emprestado(s). Registre a devolução antes de excluir." else null
}
