package com.example.sync

import com.example.data.BackupPayload
import com.example.data.BackupSnapshot
import com.example.data.Tracked
import com.example.data.bookDeletionRefusal
import com.example.data.borrowerDeletionRefusal
import com.example.data.isOf
import com.example.tools.InventoryMerge
import com.example.tools.InventoryState
import com.example.tools.KnownInventory
import com.example.tools.renamed

/** O tipo de um registro. A letra vai na rede e no que fica guardado: não mude as que já existem. */
enum class SyncKind(val code: Char) {
    BOOK('b'), READER('r'), LOAN('l'), RESERVATION('q'), SHELF('s'), POSITION('p'), SUGGESTION('i');

    companion object {
        fun of(code: Char?) = entries.firstOrNull { it.code == code }
    }
}

/** Um registro, reconhecido nos dois aparelhos pelo `uid`. */
data class SyncKey(val kind: SyncKind, val uid: String) {
    fun encode() = kind.code + uid

    companion object {
        private val safe = Regex("[A-Za-z0-9-]{1,64}")
        fun isSafe(uid: String) = safe.matches(uid)
        fun decode(text: String): SyncKey? {
            val kind = SyncKind.of(text.firstOrNull()) ?: return null
            return text.drop(1).takeIf(::isSafe)?.let { SyncKey(kind, it) }
        }
    }
}

/**
 * Como um registro estava no fim da última sincronização com um aparelho.
 * [names] são outros `uid` que ele ganhou aqui depois (a junção com um terceiro aparelho pode trocar o `uid`).
 * [photo] é a foto que havia aqui: null se as fotos ainda não foram sincronizadas, [NO_PHOTO] se não havia.
 */
data class Seen(val updatedAt: Long, val names: Set<String> = emptySet(), val photo: String? = null) {
    companion object { const val NO_PHOTO = "-" }
}

fun BackupSnapshot.records(kind: SyncKind): List<Tracked> = when (kind) {
    SyncKind.BOOK -> books
    SyncKind.READER -> borrowers
    SyncKind.LOAN -> loans
    SyncKind.RESERVATION -> reservations
    SyncKind.SHELF -> shelves
    SyncKind.POSITION -> shelfPositions
    SyncKind.SUGGESTION -> weeklySuggestions
}

/**
 * A base: o que este aparelho e um pareado tinham em comum no fim da última sincronização entre os dois.
 *
 * É ela que diferencia "foi apagado aqui" (está na base e não está mais nos dados) de "é novo lá" (não está na base).
 * Por isso ela é gravada junto com os dados, na mesma gravação, e some quando os dados são trocados por uma cópia:
 * um registro que falta porque uma cópia antiga voltou não foi apagado por ninguém.
 *
 * [inventory] é o inventário que os dois tinham; nulo enquanto não se sabe (o outro aparelho ainda não o manda, ou cada
 * um está com o seu).
 */
class SyncBase(val records: Map<SyncKey, Seen>, val inventory: KnownInventory? = null) {
    val isEmpty get() = records.isEmpty()

    /** O que estava na base e não está mais aqui. */
    fun missingIn(data: BackupSnapshot): Set<SyncKey> {
        if (isEmpty) return emptySet()
        val here = SyncKind.entries.associateWith { kind -> data.records(kind).mapTo(HashSet()) { it.uid } }
        return records.filter { (key, seen) -> here.getValue(key.kind).let { key.uid !in it && seen.names.none(it::contains) } }.keys
    }

    /** Acompanha os registros que trocaram de `uid` de [before] para [after] (o `id` neste aparelho não muda). */
    fun renamed(before: BackupSnapshot, after: BackupSnapshot): SyncBase {
        if (isEmpty) return this
        val now = HashMap<SyncKey, String>()
        for (kind in SyncKind.entries) {
            val uids = after.records(kind).associate { it.id to it.uid }
            before.records(kind).forEach { old -> uids[old.id]?.takeIf { it != old.uid }?.let { now[SyncKey(kind, old.uid)] = it } }
        }
        if (now.isEmpty()) return this
        val counted = now.filterKeys { it.kind == SyncKind.BOOK || it.kind == SyncKind.SHELF }.mapKeys { it.key.uid }
        return SyncBase(records.mapValues { (key, seen) ->
            val new = (seen.names + key.uid).mapNotNull { now[SyncKey(key.kind, it)] }.filter { it != key.uid && SyncKey.isSafe(it) }
            if (new.isEmpty()) seen else seen.copy(names = seen.names + new)
        }, inventory?.let { KnownInventory(it.state?.renamed(counted)) })
    }

    /** A base nova leva da antiga o que se sabe das fotos, até as fotos serem sincronizadas de novo. */
    fun keepingPhotos(old: SyncBase) = SyncBase(records.mapValues { (key, seen) -> old.records[key]?.photo?.let { seen.copy(photo = it) } ?: seen }, inventory)

    /** [shared]: o outro aparelho ficou com o mesmo inventário. Se não, o próximo encontro não pode partir dele. */
    fun withInventoryIf(shared: Boolean) = if (shared) this else SyncBase(records)

    /** [photos]: a foto de cada registro aqui no fim da sincronização; null se não há. */
    fun withPhotos(photos: Map<SyncKey, String?>) =
        SyncBase(records.mapValues { (key, seen) -> if (key in photos) seen.copy(photo = photos[key] ?: Seen.NO_PHOTO) else seen }, inventory)

    /** Uma parte por registro, separadas por ponto e vírgula: tipo e uid, data em base 36, foto e outros uids. O inventário começa com `=`. */
    fun encode(): String = buildString(records.size * 48 + 2) {
        append(VERSION)
        inventory?.let { append(';').append(INVENTORY).append(it.state?.encode().orEmpty()) }
        records.forEach { (key, seen) ->
            append(';').append(key.kind.code).append(key.uid).append(',').append(seen.updatedAt.toString(36))
            if (seen.photo != null || seen.names.isNotEmpty()) append(',').append(seen.photo.orEmpty())
            if (seen.names.isNotEmpty()) append(',').append(seen.names.joinToString("+"))
        }
    }

    companion object {
        private const val VERSION = "1"
        private const val INVENTORY = '='
        val EMPTY = SyncBase(emptyMap())

        /** Uma base que não dá para ler vale como nenhuma: a próxima sincronização só soma, sem apagar nada. */
        fun decode(text: String?): SyncBase = runCatching {
            val parts = text.orEmpty().split(';')
            if (parts.first() != VERSION) return EMPTY
            val (inventory, records) = parts.drop(1).partition { it.startsWith(INVENTORY) }
            // Um inventário que não dá para ler vale como não saber, e não como nenhum.
            val known = inventory.singleOrNull()?.drop(1)?.let { text -> if (text.isEmpty()) KnownInventory(null) else InventoryState.decode(text)?.let(::KnownInventory) }
            SyncBase(records.associate { part ->
                val f = part.split(',')
                require(f.size in 2..4)
                requireNotNull(SyncKey.decode(f[0])) to
                    Seen(f[1].toLong(36), f.getOrNull(3)?.split('+')?.toSet().orEmpty(), f.getOrNull(2)?.ifEmpty { null })
            }, known)
        }.getOrDefault(EMPTY)

        /** Todos os registros de [data], como estão agora. Um `uid` estranho ou repetido fica de fora: nunca será apagado. */
        fun of(data: BackupSnapshot): SyncBase = SyncBase(buildMap {
            for (kind in SyncKind.entries) data.records(kind).groupBy { it.uid }.forEach { (uid, same) ->
                if (same.size == 1 && SyncKey.isSafe(uid)) put(SyncKey(kind, uid), Seen(same.single().updatedAt))
            }
        }, KnownInventory(InventoryMerge.portable(data.inventory)))

        /**
         * A base do lado que recebeu [theirs]: o que veio e está aqui, na versão que os dois têm. Entra também o que foi
         * apagado aqui durante a sincronização ([sent] é o que este lado tinha mandado), para ser avisado na próxima.
         */
        fun agreed(theirs: BackupSnapshot, here: BackupSnapshot, sent: SyncBase): SyncBase {
            val mine = of(here).records
            val there = of(theirs)
            return SyncBase(there.records.filterKeys { it in mine || it in sent.records }, there.inventory)
        }
    }
}

/** O que sai ao aplicar as exclusões do outro aparelho. */
class SyncRemoval(
    /** Os dados sem o que foi apagado. */
    val data: BackupSnapshot,
    val removed: Set<SyncKey>,
    /** Apagado no outro aparelho, mas mudado ou em uso neste: fica, e volta para lá. */
    val kept: Set<SyncKey>
) {
    /** Muita coisa de uma vez pede a confirmação de uma pessoa. As posições não contam: vão junto com a estante. */
    val isLarge get() = removed.count { it.kind != SyncKind.POSITION } > ASK_ABOVE

    companion object { const val ASK_ABOVE = 20 }
}

/** "120 leitores, 3 livros e 40 reservas". */
fun Set<SyncKey>.describe(): String {
    val parts = listOf(
        SyncKind.READER to ("leitor" to "leitores"), SyncKind.BOOK to ("livro" to "livros"), SyncKind.LOAN to ("empréstimo" to "empréstimos"),
        SyncKind.RESERVATION to ("reserva" to "reservas"), SyncKind.SHELF to ("estante" to "estantes"), SyncKind.SUGGESTION to ("indicação" to "indicações")
    ).mapNotNull { (kind, words) -> count { it.kind == kind }.takeIf { it > 0 }?.let { "$it ${if (it == 1) words.first else words.second}" } }
    return if (parts.size < 2) parts.joinToString() else parts.dropLast(1).joinToString() + " e " + parts.last()
}

/**
 * Aplica exclusões sem perder trabalho de ninguém. Um registro apagado no outro aparelho só sai se, desde a última
 * sincronização, ninguém mexeu nele aqui. Além disso:
 *
 * - leitor com empréstimo aberto ou com reserva nova fica;
 * - livro emprestado ou reservado fica;
 * - estante com posição nova, e posição que recebeu livro aqui, ficam.
 *
 * Na dúvida o registro fica e volta para o outro aparelho: um cadastro que reaparece se apaga de novo; um que sumiu, não volta.
 */
object SyncDeletions {
    fun apply(data: BackupSnapshot, base: SyncBase, deleted: Set<SyncKey>): SyncRemoval {
        if (deleted.isEmpty() || base.isEmpty) return SyncRemoval(data, emptySet(), emptySet())
        val seenBy = HashMap<SyncKey, Pair<SyncKey, Seen>>()
        base.records.forEach { (key, seen) ->
            seenBy[key] = key to seen
            seen.names.forEach { seenBy.putIfAbsent(SyncKey(key.kind, it), key to seen) }
        }
        fun entry(kind: SyncKind, item: Tracked) = seenBy[SyncKey(kind, item.uid)]
        fun changed(kind: SyncKind, item: Tracked) = entry(kind, item)?.second?.updatedAt != item.updatedAt

        val removed = mutableSetOf<SyncKey>()
        val kept = mutableSetOf<SyncKey>()
        /** `id` dos registros que saem. [inUse] diz se algo daqui ainda precisa dele. */
        fun <T : Tracked> leaving(kind: SyncKind, items: List<T>, inUse: (T) -> Boolean = { false }): Set<Int> {
            val out = mutableSetOf<Int>()
            for (item in items) {
                val key = entry(kind, item)?.first?.takeIf { it in deleted } ?: continue
                if (key in removed || changed(kind, item) || inUse(item)) kept += key else { removed += key; out += item.id }
            }
            return out
        }

        val goneLoans = leaving(SyncKind.LOAN, data.loans)
        val loans = data.loans.filter { it.id !in goneLoans }
        val goneReservations = leaving(SyncKind.RESERVATION, data.reservations)
        val reservations = data.reservations.filter { it.id !in goneReservations }
        val goneSuggestions = leaving(SyncKind.SUGGESTION, data.weeklySuggestions)

        val newReservations = reservations.filter { changed(SyncKind.RESERVATION, it) }
        val goneReaders = leaving(SyncKind.READER, data.borrowers) { b -> borrowerDeletionRefusal(b, loans) != null || newReservations.any { it.isOf(b) } }
        val goneBooks = leaving(SyncKind.BOOK, data.books) { b -> bookDeletionRefusal(b, loans) != null || reservations.any { it.bookId == b.id } }

        // Um livro posto na posição depois da última sincronização segura a posição e a estante dela.
        val placedHere = data.books.filter { it.id !in goneBooks && changed(SyncKind.BOOK, it) }.mapNotNullTo(HashSet()) { it.posicaoEstanteId }
        fun canLeave(p: Tracked) = entry(SyncKind.POSITION, p)?.first in deleted && !changed(SyncKind.POSITION, p) && p.id !in placedHere
        val goneShelves = leaving(SyncKind.SHELF, data.shelves) { s -> data.shelfPositions.any { it.shelfId == s.id && !canLeave(it) } }
        val keptShelves = data.shelves.filter { s -> s.id !in goneShelves && entry(SyncKind.SHELF, s)?.first in deleted }.mapTo(HashSet()) { it.id }
        val gonePositions = leaving(SyncKind.POSITION, data.shelfPositions) { it.id in placedHere || it.shelfId in keptShelves }

        // Apagar um empréstimo aberto devolve os exemplares, como no app.
        val back = data.loans.filter { it.id in goneLoans && it.returnDate == null }.groupBy { it.bookId }.mapValues { (_, l) -> l.sumOf { it.quantity } }
        val books = data.books.filter { it.id !in goneBooks }.map { b ->
            val copies = back[b.id] ?: 0
            if (copies == 0 && b.posicaoEstanteId !in gonePositions) b else b.copy(
                availableQuantity = (b.availableQuantity + copies).coerceAtMost(b.totalQuantity),
                posicaoEstanteId = b.posicaoEstanteId?.takeIf { it !in gonePositions }
            )
        }
        return SyncRemoval(
            BackupSnapshot(
                books, loans, data.borrowers.filter { it.id !in goneReaders }, reservations, data.shelves.filter { it.id !in goneShelves },
                data.shelfPositions.filter { it.id !in gonePositions }, data.weeklySuggestions.filter { it.id !in goneSuggestions },
                data.inventory, data.records
            ),
            removed, kept
        )
    }
}

internal fun BackupPayload.toSnapshot() = BackupSnapshot(
    books.orEmpty(), loans.orEmpty(), borrowers.orEmpty(), reservations.orEmpty(), shelves.orEmpty(), shelfPositions.orEmpty(), weeklySuggestions.orEmpty(),
    inventoryState(), schoolRecords() ?: com.example.tools.SchoolRecords.NONE
)

internal fun BackupPayload.with(data: BackupSnapshot) = copy(
    books = data.books, loans = data.loans, borrowers = data.borrowers, reservations = data.reservations,
    shelves = data.shelves, shelfPositions = data.shelfPositions, weeklySuggestions = data.weeklySuggestions, inventory = data.inventory?.encode(),
    records = data.records.takeIf { !it.isEmpty }?.encode()
)
