package com.example.data

/* Textos da prévia de importação, iguais no celular e no computador. */

fun MergeReport.summaryLines(): List<String> {
    if (changesNothing) return listOf("Tudo o que está na cópia já está aqui.")
    fun amount(n: Int, one: String, many: String) = if (n == 0) null else "$n ${if (n == 1) one else many}"
    val lines = counts.mapNotNull { c ->
        val parts = listOfNotNull(
            amount(c.added, "a incluir", "a incluir"),
            amount(c.updated, "a atualizar", "a atualizar"),
            amount(c.keptLocal, "mais recente aqui", "mais recentes aqui")
        )
        if (parts.isEmpty()) null else "${c.label}: ${parts.joinToString(", ")}"
    }
    return lines + overLent.map { "“$it” ficará com mais exemplares emprestados do que existem. Confira os empréstimos." }
}

fun MergeReport.conflictLines(limit: Int = 12): List<String> {
    val shown = conflicts.take(limit).map { "${it.kind} “${it.name}”: ${it.detail}" }
    return if (conflicts.size > limit) shown + "e mais ${conflicts.size - limit}" else shown
}
