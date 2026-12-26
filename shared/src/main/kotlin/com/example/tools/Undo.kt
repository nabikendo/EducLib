package com.example.tools

import com.example.data.BackupSnapshot

/** O que gravar de volta e o que apagar numa tabela para ela voltar a ser como era. */
class TableUndo<T>(val put: List<T>, val remove: List<T>)

/** Uma ação que pode ser desfeita: a biblioteca antes e depois dela. */
class UndoStep(val message: String, val before: BackupSnapshot, val after: BackupSnapshot) {
    val books get() = diff(before.books, after.books) { it.id }
    val loans get() = diff(before.loans, after.loans) { it.id }
    val borrowers get() = diff(before.borrowers, after.borrowers) { it.id }
    val reservations get() = diff(before.reservations, after.reservations) { it.id }
    /** As anotações a gravar de volta; null se a ação não mexeu nelas. */
    val records get() = before.records.takeIf { it != after.records }

    /** Só se nada mudou depois: desfazer por cima de outra mudança poderia apagá-la. */
    fun stillApplies(current: BackupSnapshot) = current.sorted() == after.sorted()

    private fun BackupSnapshot.sorted() = copy(
        books = books.sortedBy { it.id }, loans = loans.sortedBy { it.id }, borrowers = borrowers.sortedBy { it.id },
        reservations = reservations.sortedBy { it.id }, shelves = shelves.sortedBy { it.id }, shelfPositions = shelfPositions.sortedBy { it.id },
        weeklySuggestions = weeklySuggestions.sortedBy { it.id },
        // A ação não mexe no inventário, e conferir um livro logo depois não pode impedir de desfazê-la.
        inventory = null,
        // Nem uma meta ou um feriado anotado depois; já uma baixa só é desfeita se as anotações ainda forem as dela.
        records = if (this@UndoStep.records == null) SchoolRecords.NONE else records
    )
}

private fun <T> diff(before: List<T>, after: List<T>, id: (T) -> Int): TableUndo<T> {
    val old = before.associateBy(id)
    val new = after.associateBy(id)
    return TableUndo(put = before.filter { new[id(it)] != it }, remove = after.filter { id(it) !in old })
}
