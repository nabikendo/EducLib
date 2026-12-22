package com.example.data

/*
 * A quem pertence um empréstimo. O nome sozinho não serve: duas alunas chamadas "Ana Souza" teriam os
 * atrasos e os bloqueios misturados.
 */

private fun sameName(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true)

/** Registro antigo sem cadastro só conta para alguém se o nome e a turma baterem. */
private fun matches(b: BorrowerEntity, id: Int?, name: String, classLabel: String): Boolean =
    if (id != null) id == b.id else sameName(name, b.name) && classLabel == b.loanClassLabel()

fun LoanEntity.isOf(b: BorrowerEntity): Boolean = matches(b, borrowerId, borrowerName, borrowerClass)
fun ReservationEntity.isOf(b: BorrowerEntity): Boolean = matches(b, borrowerId, borrowerName, borrowerClass)

/** O único leitor que pode ser este: pelo nome, ou pelo nome e turma quando há repetidos. null se houver dúvida. */
fun findBorrower(name: String, classLabel: String, borrowers: List<BorrowerEntity>): BorrowerEntity? {
    val named = borrowers.filter { sameName(it.name, name) }
    return named.singleOrNull() ?: named.filter { it.loanClassLabel() == classLabel }.singleOrNull()
}

fun LoanEntity.borrowerIn(borrowers: List<BorrowerEntity>): BorrowerEntity? =
    if (borrowerId != null) borrowers.firstOrNull { it.id == borrowerId } else findBorrower(borrowerName, borrowerClass, borrowers)

fun ReservationEntity.borrowerIn(borrowers: List<BorrowerEntity>): BorrowerEntity? =
    if (borrowerId != null) borrowers.firstOrNull { it.id == borrowerId } else findBorrower(borrowerName, borrowerClass, borrowers)

/** Liga ao cadastro os registros de versões antigas. O que já tem cadastro não muda. */
fun linkLoans(loans: List<LoanEntity>, borrowers: List<BorrowerEntity>): List<LoanEntity> =
    loans.map { l -> if (l.borrowerId != null) l else l.copy(borrowerId = findBorrower(l.borrowerName, l.borrowerClass, borrowers)?.id) }

fun linkReservations(items: List<ReservationEntity>, borrowers: List<BorrowerEntity>): List<ReservationEntity> =
    items.map { r -> if (r.borrowerId != null) r else r.copy(borrowerId = findBorrower(r.borrowerName, r.borrowerClass, borrowers)?.id) }

/** Dois cadastros que ninguém conseguiria distinguir na lista. Nomes iguais em turmas diferentes são permitidos. */
fun duplicateRefusal(b: BorrowerEntity, others: List<BorrowerEntity>): String? {
    val twin = others.firstOrNull { it.id != b.id && sameName(it.name, b.name) && it.type == b.type && it.classRoom.trim().equals(b.classRoom.trim(), true) && it.identifier.trim().equals(b.identifier.trim(), true) }
    return if (twin == null) null else "Já existe “${twin.name}” com a mesma turma e a mesma matrícula. Mude a matrícula ou complete o nome para não confundir os dois."
}

fun borrowerDeletionRefusal(b: BorrowerEntity, loans: List<LoanEntity>): String? =
    if (loans.any { it.returnDate == null && it.isOf(b) }) "${b.name} tem empréstimos em aberto. Registre as devoluções antes de excluir." else null
