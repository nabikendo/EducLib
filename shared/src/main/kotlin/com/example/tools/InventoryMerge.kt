package com.example.tools

/** Um inventário que se conhece com certeza. [state] nulo quer dizer que não havia nenhum, e não que faltou saber. */
data class KnownInventory(val state: InventoryState?)

/** O que aconteceu com o inventário deste aparelho ao juntar o de fora. */
enum class InventoryChange {
    /** Ficou como estava. */
    NONE,
    /** Recebeu a conferência de fora. */
    UPDATED,
    /** São dois inventários diferentes em andamento: cada aparelho fica com o seu. */
    DIFFERENT
}

data class JoinedInventory(val state: InventoryState?, val change: InventoryChange)

/**
 * Junta o inventário de dois aparelhos, para duas pessoas poderem conferir estantes diferentes ao mesmo tempo.
 *
 * O lugar onde a pessoa está ([InventoryState.here]) é de cada aparelho e nunca viaja.
 */
object InventoryMerge {
    /** O inventário sem o que só vale neste aparelho. */
    fun portable(state: InventoryState?): InventoryState? = state?.copy(here = null)

    /** É o mesmo inventário nos dois lados: começou na mesma hora e confere a mesma coisa. */
    fun sameInventory(a: InventoryState?, b: InventoryState?) = a != null && b != null && a.startedAt == b.startedAt && a.shelf == b.shelf

    /**
     * [agreed] é o que os dois tinham na última vez que se falaram; nulo se não se sabe (a primeira vez, ou uma cópia de
     * segurança). Com ele dá para respeitar o que foi descartado, corrigido para menos ou reaberto em um dos lados. Sem
     * ele, na dúvida nada do que foi conferido se perde.
     */
    fun join(mine: InventoryState?, theirs: InventoryState?, agreed: KnownInventory? = null): JoinedInventory {
        val a = portable(mine); val b = portable(theirs); val base = agreed?.let { KnownInventory(portable(it.state)) }
        val (state, different) = when {
            a == b || base?.state == b && base != null -> a to false
            base != null && base.state == a -> b to false
            a == null || b == null -> (a ?: b) to false
            sameInventory(a, b) -> combine(a, b, base?.state?.takeIf { sameInventory(it, a) }) to false
            // Um já concluído antes de o outro começar é o do ano passado: vale o novo, como quando se começa outro no mesmo aparelho.
            a.finishedAt != null && a.finishedAt <= b.startedAt -> b to false
            b.finishedAt != null && b.finishedAt <= a.startedAt -> a to false
            a.finishedAt != null && b.finishedAt != null -> (if (b.finishedAt > a.finishedAt) b else a) to false
            else -> a to true
        }
        if (different) return JoinedInventory(mine, InventoryChange.DIFFERENT)
        if (state == a) return JoinedInventory(mine, InventoryChange.NONE)
        return JoinedInventory(state?.copy(here = mine?.here?.takeIf { state.finishedAt == null && sameInventory(mine, state) }), InventoryChange.UPDATED)
    }

    /**
     * O que gravar quando a pessoa muda na tela de [shown] para [next] e o que está guardado já é [stored], porque uma
     * sincronização terminou no meio. Vale o que ela fez, sem perder o que chegou.
     */
    fun edit(shown: InventoryState?, next: InventoryState?, stored: InventoryState?): InventoryState? =
        if (next == null || stored == shown || !sameInventory(next, stored)) next
        else combine(portable(next)!!, portable(stored)!!, portable(shown)?.takeIf { sameInventory(it, next) }).let { it.copy(here = next.here.takeIf { _ -> it.finishedAt == null }) }

    private fun combine(a: InventoryState, b: InventoryState, base: InventoryState?): InventoryState {
        /** O lado que mudou desde [old]; se os dois mudaram, decide [both]. */
        fun <T> pick(x: T, y: T, old: T, both: (T, T) -> T): T = when {
            x == y -> x
            base != null && x == old -> y
            base != null && y == old -> x
            else -> both(x, y)
        }
        val finishedAt = pick(a.finishedAt, b.finishedAt, base?.finishedAt) { x, y -> listOfNotNull(x, y).maxOrNull() }
        val counts = LinkedHashMap<String, BookCount>()
        for (key in a.counts.keys + b.counts.keys) {
            pick(a.counts[key], b.counts[key], base?.counts?.get(key)) { x, y ->
                if (x == null || y == null) x ?: y else BookCount(maxOf(x.found, y.found), maxOf(x.expected, y.expected))
            }?.let { counts[key] = it }
        }
        val elsewhere = (a.elsewhere + b.elsewhere).filterTo(LinkedHashSet()) { key ->
            pick(key in a.elsewhere, key in b.elsewhere, base != null && key in base.elsewhere) { _, _ -> true }
        }
        // Zero só tem sentido no resultado: em andamento, quem não foi achado ainda está para conferir.
        return a.copy(finishedAt = finishedAt, here = null, counts = if (finishedAt == null) counts.filterValues { it.found > 0 } else counts, elsewhere = elsewhere)
    }
}

/** Troca as chaves de livros e estantes que mudaram de identificador; as que não estão em [names] ficam. */
fun InventoryState.renamed(names: Map<String, String>): InventoryState {
    if (names.isEmpty()) return this
    fun now(key: String) = names[key] ?: key
    return copy(shelf = shelf?.let(::now), here = here?.let(::now), counts = counts.mapKeys { now(it.key) }, elsewhere = elsewhere.mapTo(LinkedHashSet(), ::now))
}
