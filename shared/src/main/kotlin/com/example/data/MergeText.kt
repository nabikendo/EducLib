package com.example.data

import com.example.tools.InventoryChange

/* Textos da prévia de importação, iguais no celular e no computador. */

fun MergeReport.summaryLines(): List<String> {
    val apart = "Inventário: aqui há outro em andamento, então o da cópia não entra.".takeIf { inventory == InventoryChange.DIFFERENT }
    if (changesNothing) return listOfNotNull("Tudo o que está na cópia já está aqui.".takeIf { apart == null } ?: "Fora o inventário, tudo o que está na cópia já está aqui.", apart)
    fun amount(n: Int, one: String, many: String) = if (n == 0) null else "$n ${if (n == 1) one else many}"
    val lines = counts.mapNotNull { c ->
        val parts = listOfNotNull(
            amount(c.added, "a incluir", "a incluir"),
            amount(c.updated, "a atualizar", "a atualizar"),
            amount(c.keptLocal, "mais recente aqui", "mais recentes aqui")
        )
        if (parts.isEmpty()) null else "${c.label}: ${parts.joinToString(", ")}"
    }
    val inventoryLine = apart ?: "Inventário: a conferência da cópia entra aqui.".takeIf { inventory == InventoryChange.UPDATED }
    return lines + listOfNotNull(inventoryLine) + overLent.map { "“$it” ficará com mais exemplares emprestados do que existem. Confira os empréstimos." }
}

fun MergeReport.conflictLines(limit: Int = 12): List<String> {
    val shown = conflicts.take(limit).map { "${it.kind} “${it.name}”: ${it.detail}" }
    return if (conflicts.size > limit) shown + "e mais ${conflicts.size - limit}" else shown
}
