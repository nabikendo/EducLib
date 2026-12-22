package com.example.data

import java.util.UUID

/**
 * Registro que pode ser reconhecido em outro aparelho. O `id` só vale neste aparelho; o [uid] viaja
 * na cópia de segurança. [updatedAt] é a última edição feita por uma pessoa (epoch em milissegundos);
 * 0 significa "não alterado desde que o campo existe". Os dois faltam em cópias antigas.
 */
interface Tracked {
    val id: Int
    val uid: String
    val updatedAt: Long
}

fun newUid(): String = UUID.randomUUID().toString().replace("-", "")

/** Dá identificador a quem veio de uma cópia ou de um arquivo antigo; o resto não muda. */
fun BackupSnapshot.withIdentity(): BackupSnapshot = copy(
    books = books.map { if (it.uid.isBlank()) it.copy(uid = newUid()) else it },
    loans = loans.map { if (it.uid.isBlank()) it.copy(uid = newUid()) else it },
    borrowers = borrowers.map { if (it.uid.isBlank()) it.copy(uid = newUid()) else it },
    reservations = reservations.map { if (it.uid.isBlank()) it.copy(uid = newUid()) else it },
    shelves = shelves.map { if (it.uid.isBlank()) it.copy(uid = newUid()) else it },
    shelfPositions = shelfPositions.map { if (it.uid.isBlank()) it.copy(uid = newUid()) else it },
    weeklySuggestions = weeklySuggestions.map { if (it.uid.isBlank()) it.copy(uid = newUid()) else it }
)

/** O mesmo para uma cópia lida, sem criar coleções que ela não tem. */
fun BackupPayload.withIdentity(): BackupPayload {
    val full = BackupSnapshot(
        books.orEmpty(), loans.orEmpty(), borrowers.orEmpty(), reservations.orEmpty(), shelves.orEmpty(), shelfPositions.orEmpty(), weeklySuggestions.orEmpty()
    ).withIdentity()
    return copy(
        books = books?.let { full.books }, loans = loans?.let { full.loans }, borrowers = borrowers?.let { full.borrowers },
        reservations = reservations?.let { full.reservations }, shelves = shelves?.let { full.shelves },
        shelfPositions = shelfPositions?.let { full.shelfPositions }, weeklySuggestions = weeklySuggestions?.let { full.weeklySuggestions }
    )
}

/**
 * Marca com [now] o que mudou de [before] para este estado. Contadores de circulação do livro
 * (disponíveis, total de empréstimos) não contam como edição: a mesclagem os recalcula.
 */
fun BackupSnapshot.stampedSince(before: BackupSnapshot, now: Long): BackupSnapshot {
    fun <T : Tracked> stamp(old: List<T>, new: List<T>, same: (T, T) -> Boolean, mark: (T, String, Long) -> T): List<T> {
        val byId = old.associateBy { it.id }
        return new.map { item ->
            val previous = byId[item.id]
            when {
                previous === item -> item
                previous == null -> mark(item, item.uid.ifBlank { newUid() }, now)
                else -> mark(item, previous.uid.ifBlank { newUid() }, if (same(previous, item)) previous.updatedAt else now)
            }
        }
    }
    return copy(
        books = stamp(before.books, books, { a, b -> a.withoutCirculation() == b.withoutCirculation() }) { x, u, t -> x.copy(uid = u, updatedAt = t) },
        loans = stamp(before.loans, loans, { a, b -> a == b }) { x, u, t -> x.copy(uid = u, updatedAt = t) },
        borrowers = stamp(before.borrowers, borrowers, { a, b -> a == b }) { x, u, t -> x.copy(uid = u, updatedAt = t) },
        reservations = stamp(before.reservations, reservations, { a, b -> a == b }) { x, u, t -> x.copy(uid = u, updatedAt = t) },
        shelves = stamp(before.shelves, shelves, { a, b -> a == b }) { x, u, t -> x.copy(uid = u, updatedAt = t) },
        shelfPositions = stamp(before.shelfPositions, shelfPositions, { a, b -> a == b }) { x, u, t -> x.copy(uid = u, updatedAt = t) },
        weeklySuggestions = stamp(before.weeklySuggestions, weeklySuggestions, { a, b -> a == b }) { x, u, t -> x.copy(uid = u, updatedAt = t) }
    )
}

private fun BookEntity.withoutCirculation() =
    copy(uid = "", updatedAt = 0, availableQuantity = 0, totalLoans = 0, useFrequency = 0, lastLoanDate = null)
