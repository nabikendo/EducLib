package com.example.tools

import com.example.data.BackupSnapshot
import com.example.data.BookEntity
import com.example.data.Tracked
import com.example.sync.SyncBase
import com.example.sync.SyncKey
import com.example.sync.SyncKind
import com.example.sync.records

/** Uma ação que pode ser desfeita: a biblioteca antes e depois dela. Uma ação [big] mexe em muitos livros, e o aviso dela fica mais tempo. */
class UndoStep(val message: String, val before: BackupSnapshot, val after: BackupSnapshot, val big: Boolean = false) {
    /** As anotações a gravar de volta; null se a ação não mexeu nelas. */
    val records get() = before.records.takeIf { it != after.records }

    /**
     * [current] com o que a ação mudou de volta ao que era. O inventário e as anotações feitas depois ficam.
     * Os registros voltam exatamente iguais, sem contar como edição. Mas se outro aparelho já recebeu a mudança ([seen] são
     * as bases com cada um), voltam como edição de agora: com a data antiga, a versão desfeita venceria na próxima vez.
     */
    fun undone(current: BackupSnapshot, seen: Collection<SyncBase>, now: Long): BackupSnapshot {
        fun <T : Tracked> back(kind: SyncKind, old: List<T>, mark: (T) -> T): List<T> {
            val here = current.records(kind).associateBy { it.id }
            return old.map { item ->
                val undoing = here[item.id]?.takeIf { it != item } ?: return@map item
                if (seen.any { it.records[SyncKey(kind, undoing.uid)]?.updatedAt == undoing.updatedAt }) mark(item) else item
            }
        }
        return current.copy(
            books = back(SyncKind.BOOK, before.books.withCoversOf(current.books)) { it.copy(updatedAt = now) }, loans = back(SyncKind.LOAN, before.loans) { it.copy(updatedAt = now) },
            borrowers = back(SyncKind.READER, before.borrowers) { it.copy(updatedAt = now) }, reservations = back(SyncKind.RESERVATION, before.reservations) { it.copy(updatedAt = now) },
            shelves = back(SyncKind.SHELF, before.shelves) { it.copy(updatedAt = now) }, shelfPositions = back(SyncKind.POSITION, before.shelfPositions) { it.copy(updatedAt = now) },
            records = records ?: current.records
        )
    }

    /** Só se nada mudou depois: desfazer por cima de outra mudança poderia apagá-la. */
    fun stillApplies(current: BackupSnapshot) = current.sorted() == after.sorted()

    /** A capa e o resumo que chegaram depois da ação ficam: nenhuma ação que se desfaz troca os de um livro. */
    private fun List<BookEntity>.withCoversOf(current: List<BookEntity>): List<BookEntity> {
        val here = current.associateBy { it.id }
        return map { old -> here[old.id]?.let { old.copy(photoPath = it.photoPath, summary = it.summary, summarySource = it.summarySource) } ?: old }
    }

    private fun BackupSnapshot.sorted() = copy(
        // As capas e os resumos podem estar chegando da internet enquanto o "Desfazer" está na tela.
        books = books.map { it.copy(photoPath = null, summary = null, summarySource = null) }.sortedBy { it.id }, loans = loans.sortedBy { it.id }, borrowers = borrowers.sortedBy { it.id },
        reservations = reservations.sortedBy { it.id }, shelves = shelves.sortedBy { it.id }, shelfPositions = shelfPositions.sortedBy { it.id },
        weeklySuggestions = weeklySuggestions.sortedBy { it.id },
        // A ação não mexe no inventário, e conferir um livro logo depois não pode impedir de desfazê-la.
        inventory = null,
        // Nem uma meta ou um feriado anotado depois; já uma baixa só é desfeita se as anotações ainda forem as dela.
        records = if (this@UndoStep.records == null) SchoolRecords.NONE else records
    )
}
