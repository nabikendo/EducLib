package com.example.data

import com.example.tools.InventoryChange
import com.example.tools.InventoryMerge
import com.example.tools.JoinedInventory
import com.example.tools.KnownInventory
import com.example.tools.SchoolRecords
import com.example.tools.inventoryKey
import com.example.tools.renamed
import java.text.Normalizer

/** Quantos registros de um tipo a mesclagem acrescenta, atualiza ou deixa como estão. */
data class MergeCount(val label: String, val added: Int, val updated: Int, val keptLocal: Int, val unchanged: Int)

/** Registro diferente nos dois lados, sem como saber qual é o mais recente. */
data class MergeConflict(val kind: String, val name: String, val detail: String)

data class MergeReport(
    val counts: List<MergeCount>,
    val conflicts: List<MergeConflict>,
    /** Livros com mais exemplares emprestados do que existem, depois de juntar os dois lados. */
    val overLent: List<String>,
    /** O que acontece com o inventário deste aparelho. */
    val inventory: InventoryChange = InventoryChange.NONE
) {
    val added get() = counts.sumOf { it.added }
    val updated get() = counts.sumOf { it.updated }
    val changesNothing get() = added == 0 && updated == 0 && conflicts.isEmpty() && inventory != InventoryChange.UPDATED
}

data class MergeResult(
    val snapshot: BackupSnapshot,
    val report: MergeReport,
    /** Número na cópia -> número aqui, para levar junto as fotos guardadas pelo número. */
    val bookIds: Map<Int, Int> = emptyMap(),
    val readerIds: Map<Int, Int> = emptyMap(),
    /** Registros daqui (já com o número daqui) que passaram a valer como estão na cópia. */
    val booksFromCopy: Set<Int> = emptySet(),
    val readersFromCopy: Set<Int> = emptySet()
)

/**
 * Junta uma cópia aos dados do aparelho sem apagar nada.
 *
 * - O mesmo registro é reconhecido pelo `uid`; em cópias antigas, por ISBN ou título e autor (livros),
 *   nome, tipo, matrícula e turma (leitores), nome (estantes) e livro, leitor e data (empréstimos).
 * - Leitores de mesmo nome podem ser pessoas diferentes: na dúvida entram como dois cadastros, porque
 *   um cadastro repetido se vê e se corrige, e empréstimos misturados não.
 * - Vale a edição mais recente. Sem datas que permitam decidir, vira conflito, resolvido por
 *   `preferIncoming`.
 * - Devolução registrada em um dos lados nunca é desfeita.
 * - Os `id` da cópia são traduzidos para os do aparelho, e os exemplares disponíveis, recalculados.
 * - Um registro excluído só em um dos lados volta: a cópia não guarda exclusões.
 * - O inventário é juntado pelas regras de [InventoryMerge]. A sincronização passa o que os dois aparelhos tinham da
 *   última vez (`agreedInventory`); numa cópia isso não existe.
 */
object BackupMerge {
    fun merge(local: BackupSnapshot, payload: BackupPayload, preferIncoming: Boolean, now: Long, agreedInventory: KnownInventory? = null): MergeResult {
        BackupFormat.validate(payload)?.let { throw IllegalArgumentException(it) }
        val result = Merger(local.linked().withIdentity(), payload, preferIncoming, now, agreedInventory).run()
        val written = BackupFormat.fromJson(BackupFormat.toJson(result.snapshot))
        check(written != null && BackupFormat.validate(written) == null) { "A junção dos dados não passou na conferência. Nada foi alterado." }
        return result
    }
}

/** Registros antigos daqui também são ligados ao cadastro, quando dá para ter certeza. */
private fun BackupSnapshot.linked() = copy(loans = linkLoans(loans, borrowers), reservations = linkReservations(reservations, borrowers))

private class Tally(val label: String) {
    var added = 0
    var updated = 0
    var kept = 0
    var same = 0
    fun count() = MergeCount(label, added, updated, kept, same)
}

private enum class Winner { LOCAL, INCOMING, UNKNOWN }

private class Merger(
    private val local: BackupSnapshot, private val payload: BackupPayload, private val preferIncoming: Boolean, private val now: Long,
    private val agreedInventory: KnownInventory?
) {
    private val conflicts = mutableListOf<MergeConflict>()

    private fun winner(mine: Tracked, theirs: Tracked): Winner {
        if (theirs.uid.isBlank()) {
            // Cópia de versão antiga: só dá para decidir se o daqui foi editado depois que ela foi feita.
            val made = payload.createdAt
            return if (made != null && mine.updatedAt > made) Winner.LOCAL else Winner.UNKNOWN
        }
        if (theirs.uid != mine.uid && mine.updatedAt > 0 && theirs.updatedAt > 0) return Winner.UNKNOWN
        return when {
            theirs.updatedAt > mine.updatedAt -> Winner.INCOMING
            theirs.updatedAt < mine.updatedAt -> Winner.LOCAL
            else -> Winner.UNKNOWN
        }
    }

    /** Escolha determinística: os dois aparelhos chegam ao mesmo identificador. */
    private fun sharedUid(mine: Tracked, theirs: Tracked) =
        if (theirs.uid.isBlank()) mine.uid else minOf(mine.uid, theirs.uid)

    /** Casa registros por uid e, depois, por cada chave em ordem. Devolve id da cópia -> registro daqui. */
    private fun <T : Tracked> match(
        mine: List<T>, theirs: List<T>, vararg keys: (T) -> Any?, compatible: (T, T) -> Boolean = { _, _ -> true }
    ): MutableMap<Int, T> {
        val found = mutableMapOf<Int, T>()
        val taken = mutableSetOf<Int>()
        val passes = listOf<(T) -> Any?>({ it.uid.ifBlank { null } }) + keys
        for (key in passes) {
            val free = mine.filter { it.id !in taken }.groupBy(key).mapValues { it.value.toMutableList() }
            for (item in theirs) {
                if (item.id in found) continue
                val group = key(item)?.let { free[it] } ?: continue
                val hit = group.firstOrNull { it.uid == item.uid || compatible(it, item) } ?: continue
                group.remove(hit)
                found[item.id] = hit
                taken += hit.id
            }
        }
        return found
    }

    /** Devolve o registro que fica e se ele veio da cópia. */
    private fun <T : Tracked> settle(
        mine: T, theirs: T, tally: Tally, kind: String, name: String,
        fields: List<Pair<String, (T) -> Any?>>,
        mark: (T, String, Long) -> T
    ): Pair<T, Boolean> {
        val uid = sharedUid(mine, theirs)
        val different = fields.filter { (_, read) -> read(mine) != read(theirs) }.map { it.first }
        if (different.isEmpty()) {
            tally.same++
            return mark(mine, uid, maxOf(mine.updatedAt, theirs.updatedAt)) to false
        }
        return when (winner(mine, theirs)) {
            Winner.LOCAL -> { tally.kept++; mark(mine, uid, mine.updatedAt) to false }
            Winner.INCOMING -> { tally.updated++; mark(theirs, uid, theirs.updatedAt) to true }
            Winner.UNKNOWN -> {
                conflicts += MergeConflict(kind, name, different.joinToString())
                // A decisão tomada agora passa a ser a edição mais recente e não é perguntada de novo.
                mark(if (preferIncoming) theirs else mine, uid, now) to preferIncoming
            }
        }
    }

    private fun <T : Tracked> List<T>.replacing(changed: Map<Int, T>) = map { changed[it.id] ?: it }

    fun run(): MergeResult {
        val shelfTally = Tally("Estantes")
        val shelfIds = mutableMapOf<Int, Int>()
        val shelves = mergeShelves(shelfTally, shelfIds)

        val positionTally = Tally("Posições nas estantes")
        val positionIds = mutableMapOf<Int, Int>()
        val positions = mergePositions(positionTally, shelfIds, positionIds)

        val borrowerTally = Tally("Leitores")
        val readerIds = mutableMapOf<Int, Int>()
        val readersFromCopy = mutableSetOf<Int>()
        val borrowers = mergeBorrowers(borrowerTally, readerIds, readersFromCopy)
        val readers = Readers(borrowers, readerIds)

        val bookTally = Tally("Livros")
        val bookIds = mutableMapOf<Int, Int>()
        val fromCopy = mutableSetOf<Int>()
        val books = mergeBooks(bookTally, bookIds, positionIds, fromCopy)

        val loanTally = Tally("Empréstimos")
        val addedLoans = mutableListOf<LoanEntity>()
        val loans = mergeLoans(loanTally, bookIds, readers, addedLoans)

        val reservationTally = Tally("Reservas")
        val reservations = mergeReservations(reservationTally, bookIds, readers)

        val suggestionTally = Tally("Indicações de leitura")
        val suggestions = mergeSuggestions(suggestionTally, bookIds)

        val overLent = mutableListOf<String>()
        val counted = recount(books, loans, addedLoans, bookIds, fromCopy, overLent)
        val inventory = joinInventory(counted, shelves, bookIds, shelfIds)
        val theirRecords = payload.schoolRecords()?.renamed(newUids(payload.books.orEmpty(), counted) { bookIds[it] }, newUids(payload.shelves.orEmpty(), shelves) { shelfIds[it] })
        val ourRecords = local.records.renamed(newUids(local.books, counted) { it }, newUids(local.shelves, shelves) { it })
        val records = SchoolRecords.join(ourRecords, theirRecords)
        return MergeResult(
            BackupSnapshot(counted, loans, borrowers, reservations, shelves, positions, suggestions, inventory.state, records),
            MergeReport(
                listOf(bookTally, borrowerTally, loanTally, reservationTally, shelfTally, positionTally, suggestionTally).map { it.count() } +
                    SchoolRecords.compare(ourRecords, theirRecords, records),
                conflicts, overLent, inventory.change
            ),
            bookIds, readerIds, fromCopy, readersFromCopy
        )
    }

    /** Livros ou estantes que mudaram de `uid` na junção. */
    private fun <T : Tracked> newUids(old: List<T>, new: List<T>, id: (Int) -> Int?): Map<String, String> {
        val byId = new.associateBy { it.id }
        return old.mapNotNull { b -> id(b.id)?.let(byId::get)?.let { b.uid to it.uid } }.filter { (was, now) -> was.isNotEmpty() && was != now }.toMap()
    }

    /** A junção pode ter trocado o `uid` de livros e estantes, e é por ele que o inventário os conhece. */
    private fun joinInventory(books: List<BookEntity>, shelves: List<ShelfEntity>, bookIds: Map<Int, Int>, shelfIds: Map<Int, Int>): JoinedInventory {
        val newBooks = books.associateBy { it.id }; val newShelves = shelves.associateBy { it.id }
        fun <T : Tracked> names(old: List<T>, new: Map<Int, T>, id: (Int) -> Int?) =
            old.mapNotNull { item -> id(item.id)?.let(new::get)?.let { item.inventoryKey to it.inventoryKey } }.filter { it.first != it.second }
        val here = (names(local.books, newBooks) { it } + names(local.shelves, newShelves) { it }).toMap()
        val there = (names(payload.books.orEmpty(), newBooks) { bookIds[it] } + names(payload.shelves.orEmpty(), newShelves) { shelfIds[it] }).toMap()
        return InventoryMerge.join(
            local.inventory?.renamed(here), payload.inventoryState()?.renamed(there), agreedInventory?.let { KnownInventory(it.state?.renamed(here)) }
        )
    }

    /** Leitores depois da junção, para traduzir de quem é cada empréstimo e reserva. */
    private inner class Readers(all: List<BorrowerEntity>, private val ids: Map<Int, Int>) {
        private val byId = all.associateBy { it.id }
        private val gone = mutableMapOf<Int, Int>()
        private var next = nextId(all.map { it.id } + local.loans.mapNotNull { it.borrowerId } + local.reservations.mapNotNull { it.borrowerId })

        fun exists(id: Int?) = id != null && id in byId
        fun name(id: Int?, old: String) = byId[id]?.name ?: old

        /** Quem já foi excluído na cópia ganha um número sem dono, para o histórico não cair em outra pessoa. */
        fun translate(id: Int?): Int? = id?.let { ids[it] ?: gone.getOrPut(it) { next++ } }

        /** Só são de pessoas diferentes quando os dois lados apontam para cadastros que existem. */
        fun mayBeSame(a: Int?, b: Int?) = a == b || !exists(a) || !exists(b)

        /** De quem é o registro que está nos dois lados. */
        fun owner(mine: Int?, myName: String, theirs: Int?, theirName: String): Int? =
            if (!exists(mine) && exists(theirs) && key(myName) == key(theirName)) theirs else mine
    }

    private fun mergeShelves(tally: Tally, ids: MutableMap<Int, Int>): List<ShelfEntity> {
        val theirs = payload.shelves.orEmpty()
        val pairs = match(local.shelves, theirs, { key(it.name) })
        var next = nextId(local.shelves.map { it.id })
        val changed = mutableMapOf<Int, ShelfEntity>()
        val added = mutableListOf<ShelfEntity>()
        for (item in theirs) {
            val mine = pairs[item.id]
            if (mine == null) {
                ids[item.id] = next
                added += item.copy(id = next++, uid = item.uid.ifBlank { newUid() })
                tally.added++
                continue
            }
            ids[item.id] = mine.id
            // Cópias anteriores ao mapa 3D não trazem medidas: valem as daqui.
            val noLayout = item.uid.isBlank() && item.mapX == null && item.layoutSource.isBlank()
            val candidate = if (noLayout) mine.copy(name = item.name, uid = item.uid, updatedAt = item.updatedAt) else item.copy(id = mine.id)
            changed[mine.id] = settle(
                mine, candidate, tally, "Estante", mine.name,
                listOf(
                    "nome" to { it.name },
                    "medidas" to { listOf(it.widthM, it.depthM, it.heightM, it.levelCount, it.columnCount) },
                    "lugar no mapa" to { listOf(it.mapX, it.mapZ, it.rotationDeg) }
                )
            ) { x, u, t -> x.copy(uid = u, updatedAt = t) }.first
        }
        return local.shelves.replacing(changed) + added
    }

    private fun mergePositions(tally: Tally, shelfIds: Map<Int, Int>, ids: MutableMap<Int, Int>): List<ShelfPositionEntity> {
        val theirs = payload.shelfPositions.orEmpty().map { it.copy(shelfId = shelfIds.getValue(it.shelfId)) }
        val pairs = match(local.shelfPositions, theirs, { it.shelfId to key(it.coordinate) })
        var next = nextId(local.shelfPositions.map { it.id } + local.books.mapNotNull { it.posicaoEstanteId })
        val changed = mutableMapOf<Int, ShelfPositionEntity>()
        val added = mutableListOf<ShelfPositionEntity>()
        for (item in theirs) {
            val mine = pairs[item.id]
            if (mine == null) {
                ids[item.id] = next
                added += item.copy(id = next++, uid = item.uid.ifBlank { newUid() })
                tally.added++
                continue
            }
            ids[item.id] = mine.id
            changed[mine.id] = settle(
                mine, item.copy(id = mine.id), tally, "Posição", mine.coordinate,
                listOf("estante" to { it.shelfId }, "texto" to { it.coordinate }, "acesso" to { it.accessibilityLevel })
            ) { x, u, t -> x.copy(uid = u, updatedAt = t) }.first
        }
        return local.shelfPositions.replacing(changed) + added
    }

    private fun matchReaders(theirs: List<BorrowerEntity>): Map<Int, BorrowerEntity> {
        fun who(b: BorrowerEntity) = key(b.name) to key(b.type)
        // "Sem Matrícula" é o que o app grava quando o campo fica vazio.
        fun number(b: BorrowerEntity) = key(b.identifier).takeIf { it.isNotEmpty() && it != "sem matricula" }
        fun room(b: BorrowerEntity) = key(b.classRoom)
        val pairs = match(
            local.borrowers, theirs,
            { listOf(who(it), number(it), room(it)) },
            { b -> number(b)?.let { who(b) to it } }
        )
        // Outra matrícula é outra pessoa. Cópias antigas não aceitavam nomes repetidos: ali, na mesma
        // turma, é a matrícula que foi corrigida.
        fun mayBeSame(mine: BorrowerEntity, item: BorrowerEntity) = mine.type != "Aluno" ||
            number(mine) == null || number(item) == null || number(mine) == number(item) || (item.uid.isBlank() && room(mine) == room(item))
        // Turma diferente e sem matrícula que confirme: pode ter mudado de turma ou ser outra pessoa. Só vale
        // como a mesma se os dois lados têm um empréstimo em comum, ou se a cópia é de versão antiga
        // (sem identificadores), que costuma ser desta mesma biblioteca.
        fun lent(id: Int, loans: List<LoanEntity>) = loans.filter { it.borrowerId == id }.map { key(it.bookTitle) to it.loanDate }.toSet()
        val theirLoans by lazy { linkLoans(payload.loans.orEmpty(), theirs) }
        fun changedRoom(mine: BorrowerEntity, item: BorrowerEntity) =
            item.uid.isBlank() || lent(mine.id, local.loans).any { it in lent(item.id, theirLoans) }
        val taken = pairs.values.map { it.id }.toMutableSet()
        for (sameRoom in listOf(true, false)) {
            fun group(b: BorrowerEntity) = who(b) to if (sameRoom) room(b) else null
            val myGroups = local.borrowers.groupBy(::group)
            for ((group, items) in theirs.groupBy(::group)) {
                // Só quando não há outro candidato de nenhum dos lados.
                val item = items.singleOrNull() ?: continue
                val mine = myGroups[group]?.singleOrNull() ?: continue
                if (item.id in pairs || mine.id in taken || !mayBeSame(mine, item) || (!sameRoom && !changedRoom(mine, item))) continue
                pairs[item.id] = mine
                taken += mine.id
            }
        }
        return pairs
    }

    private fun mergeBorrowers(tally: Tally, ids: MutableMap<Int, Int>, fromCopy: MutableSet<Int>): List<BorrowerEntity> {
        val theirs = payload.borrowers.orEmpty()
        val pairs = matchReaders(theirs)
        // Quem foi excluído continua citado no histórico: o número dele não pode ser reaproveitado.
        var next = nextId(local.borrowers.map { it.id } + local.loans.mapNotNull { it.borrowerId } + local.reservations.mapNotNull { it.borrowerId })
        val changed = mutableMapOf<Int, BorrowerEntity>()
        val added = mutableListOf<BorrowerEntity>()
        for (item in theirs) {
            val mine = pairs[item.id]
            if (mine == null) {
                ids[item.id] = next
                fromCopy += next
                added += item.copy(id = next++, uid = item.uid.ifBlank { newUid() })
                tally.added++
                continue
            }
            ids[item.id] = mine.id
            val (kept, incoming) = settle(
                mine, item.copy(id = mine.id), tally, "Leitor", mine.name,
                listOf(
                    "nome" to { it.name }, "tipo" to { it.type }, "matrícula" to { it.identifier }, "telefone" to { it.phone },
                    "turma" to { it.classRoom }, "bloqueio" to { it.blockedUntil }
                )
            ) { x, u, t -> x.copy(uid = u, updatedAt = t) }
            if (incoming) fromCopy += mine.id
            changed[mine.id] = kept.copy(photoUri = if (incoming) item.photoUri ?: mine.photoUri else mine.photoUri ?: item.photoUri)
        }
        return local.borrowers.replacing(changed) + added
    }

    private fun mergeBooks(tally: Tally, ids: MutableMap<Int, Int>, positionIds: Map<Int, Int>, fromCopy: MutableSet<Int>): List<BookEntity> {
        val theirs = payload.books.orEmpty()
        fun isbn(b: BookEntity) = Isbn.normalize(b.isbn).let { Isbn.toIsbn13(it) ?: it }.ifBlank { null }
        fun work(b: BookEntity) = key(b.title) to key(b.author)
        val pairs = match(
            local.books, theirs,
            { listOf(isbn(it), work(it), key(it.location), it.year) },
            { b -> isbn(b)?.let { it to work(b) } },
            { isbn(it) }
        )
        // Mesmo título e autor sem ISBN de um dos lados; com ISBN diferente são edições diferentes.
        val taken = pairs.values.map { it.id }.toMutableSet()
        for (item in theirs.filter { it.id !in pairs }) {
            val hit = local.books.firstOrNull { it.id !in taken && work(it) == work(item) && (isbn(it) == null || isbn(item) == null) } ?: continue
            pairs[item.id] = hit
            taken += hit.id
        }
        // Livros excluídos continuam citados no histórico: o número deles não pode ser reaproveitado.
        var next = nextId(
            local.books.map { it.id } + local.loans.map { it.bookId } + local.reservations.map { it.bookId } + local.weeklySuggestions.map { it.bookId }
        )
        val changed = mutableMapOf<Int, BookEntity>()
        val added = mutableListOf<BookEntity>()
        for (item in theirs) {
            val mine = pairs[item.id]
            val place = item.posicaoEstanteId?.let { positionIds[it] }
            if (mine == null) {
                ids[item.id] = next
                fromCopy += next
                added += item.copy(id = next++, uid = item.uid.ifBlank { newUid() }, posicaoEstanteId = place)
                tally.added++
                continue
            }
            ids[item.id] = mine.id
            val old = item.uid.isBlank()
            val candidate = item.copy(
                id = mine.id,
                // Campos que cópias antigas não tinham não contam como diferença.
                posicaoEstanteId = if (payload.shelfPositions == null) mine.posicaoEstanteId else place,
                pageCount = item.pageCount ?: if (old) mine.pageCount else null,
                isbn = if (old) item.isbn.ifBlank { mine.isbn } else item.isbn
            )
            val (kept, incoming) = settle(
                mine, candidate, tally, "Livro", mine.title,
                listOf(
                    "título" to { it.title }, "autor" to { it.author }, "ISBN" to { it.isbn }, "gênero" to { it.genre }, "ano" to { it.year },
                    "local" to { it.location }, "quantidade" to { it.totalQuantity }, "categoria" to { it.category }, "tipo" to { it.tipoObra },
                    "público" to { it.publicoAlvo }, "páginas" to { it.pageCount }, "posição na estante" to { it.posicaoEstanteId },
                    "observação" to { it.textoJustificativa }
                )
            ) { x, u, t -> x.copy(uid = u, updatedAt = t) }
            if (incoming) fromCopy += mine.id
            // O resumo tem regra própria: as versões de antes dele não o mandam, e isso não é uma diferença.
            val summary = com.example.summary.mergedSummary(mine, item)
            changed[mine.id] = kept.copy(
                photoPath = if (incoming) item.photoPath ?: mine.photoPath else mine.photoPath ?: item.photoPath,
                summary = summary.summary, summarySource = summary.summarySource
            )
        }
        return local.books.replacing(changed) + added
    }

    private fun mergeLoans(tally: Tally, bookIds: Map<Int, Int>, readers: Readers, addedLoans: MutableList<LoanEntity>): List<LoanEntity> {
        fun LoanEntity.named() = copy(borrowerName = readers.name(borrowerId, borrowerName))
        val mineAll = local.loans.map { it.named() }
        val theirs = linkLoans(payload.loans.orEmpty(), payload.borrowers ?: emptyList()).map { it.copy(borrowerId = readers.translate(it.borrowerId)) }
            .let { l -> if (payload.borrowers == null) linkLoans(l, local.borrowers) else l }.map { it.copy(bookId = bookIds[it.bookId] ?: NO_BOOK).named() }
        fun sameReader(a: LoanEntity, b: LoanEntity) = readers.mayBeSame(a.borrowerId, b.borrowerId)
        fun event(l: LoanEntity) = listOf(l.bookId.takeIf { it != NO_BOOK } ?: key(l.bookTitle), key(l.borrowerName), l.loanDate)
        val pairs = match(mineAll, theirs, { event(it) + listOf(it.dueDate, it.returnDate, it.quantity) }, compatible = ::sameReader)

        // O que sobrou do mesmo empréstimo só casa quando é um para um. Devoluções parciais registradas
        // separadamente nos dois lados não têm como ser somadas com segurança.
        val taken = pairs.values.map { it.id }.toSet()
        val myRest = mineAll.filter { it.id !in taken }.groupBy(::event)
        val skipped = mutableSetOf<Int>()
        for ((event, group) in theirs.filter { it.id !in pairs }.groupBy(::event)) {
            val mine = myRest[event].orEmpty().filter { m -> group.any { sameReader(m, it) } }.ifEmpty { continue }
            if (mine.size == 1 && group.size == 1) {
                pairs[group.single().id] = mine.single()
            } else {
                skipped += group.map { it.id }
                conflicts += MergeConflict("Empréstimo", "${mine.first().bookTitle}, ${mine.first().borrowerName}", "devolução parcial diferente; fica o registro daqui")
            }
        }

        var next = nextId(local.loans.map { it.id })
        val changed = mutableMapOf<Int, LoanEntity>()
        for (item in theirs) {
            if (item.id in skipped) continue
            val mine = pairs[item.id]
            if (mine == null) {
                addedLoans += item.copy(id = next++, uid = item.uid.ifBlank { newUid() })
                tally.added++
                continue
            }
            val owner = readers.owner(mine.borrowerId, mine.borrowerName, item.borrowerId, item.borrowerName)
            val same = !readers.exists(item.borrowerId) && key(mine.borrowerName) == key(item.borrowerName)
            changed[mine.id] = settleLoan(
                mine.copy(borrowerId = owner), item.copy(id = mine.id, bookId = mine.bookId, borrowerId = if (same) owner else item.borrowerId), tally
            ).named()
        }
        return mineAll.replacing(changed) + addedLoans
    }

    private fun settleLoan(mine: LoanEntity, theirs: LoanEntity, tally: Tally): LoanEntity {
        val uid = sharedUid(mine, theirs)
        val latest = maxOf(mine.updatedAt, theirs.updatedAt)
        if ((mine.returnDate == null) != (theirs.returnDate == null)) {
            val returned = if (mine.returnDate != null) mine else theirs
            if (returned === mine) tally.kept++ else tally.updated++
            return returned.copy(uid = uid, updatedAt = latest, quantity = minOf(mine.quantity, theirs.quantity))
        }
        val undecided = winner(mine, theirs) == Winner.UNKNOWN
        if (undecided && mine.quantity == theirs.quantity) {
            // Mesmo empréstimo, só com prazo ou data de devolução diferente: vale o prazo renovado.
            val due = maxOf(mine.dueDate, theirs.dueDate)
            if (mine.returnDate == null && due != mine.dueDate) tally.updated++ else tally.same++
            return mine.copy(uid = uid, updatedAt = latest, dueDate = if (mine.returnDate == null) due else mine.dueDate)
        }
        return settle(
            mine, theirs, tally, "Empréstimo", "${mine.bookTitle}, ${mine.borrowerName}",
            listOf("quantidade" to { it.quantity }, "prazo" to { it.dueDate }, "devolução" to { it.returnDate }, "leitor" to { it.borrowerId to key(it.borrowerName) })
        ) { x, u, t -> x.copy(uid = u, updatedAt = t) }.first
    }

    private fun mergeReservations(tally: Tally, bookIds: Map<Int, Int>, readers: Readers): List<ReservationEntity> {
        fun ReservationEntity.named() = copy(borrowerName = readers.name(borrowerId, borrowerName))
        val mineAll = local.reservations.map { it.named() }
        // Reservas de livros que não vieram na cópia são descartadas, como na restauração completa.
        val theirs = linkReservations(payload.reservations.orEmpty(), payload.borrowers.orEmpty()).filter { it.bookId in bookIds }
            .map { it.copy(bookId = bookIds.getValue(it.bookId), borrowerId = readers.translate(it.borrowerId)).named() }
        val pairs = match(mineAll, theirs, { listOf(it.bookId, key(it.borrowerName), it.requestDate) }) { a, b -> readers.mayBeSame(a.borrowerId, b.borrowerId) }
        var next = nextId(local.reservations.map { it.id })
        val changed = mutableMapOf<Int, ReservationEntity>()
        val added = mutableListOf<ReservationEntity>()
        for (item in theirs) {
            val mine = pairs[item.id]
            if (mine == null) {
                added += item.copy(id = next++, uid = item.uid.ifBlank { newUid() })
                tally.added++
                continue
            }
            val waiting = ReservationEntity.STATUS_WAITING
            val owner = readers.owner(mine.borrowerId, mine.borrowerName, item.borrowerId, item.borrowerName)
            val settled = if (mine.status != item.status && (mine.status == waiting || item.status == waiting)) {
                // Quem já foi aprovado ou recusado não volta para a fila.
                val decided = if (mine.status != waiting) mine else item
                if (decided === mine) tally.kept++ else tally.updated++
                mine.copy(status = decided.status, uid = sharedUid(mine, item), updatedAt = maxOf(mine.updatedAt, item.updatedAt))
            } else {
                settle(mine, item.copy(id = mine.id), tally, "Reserva", "${mine.bookTitle}, ${mine.borrowerName}", listOf("situação" to { it.status })) { x, u, t ->
                    x.copy(uid = u, updatedAt = t)
                }.first
            }
            changed[mine.id] = settled.copy(borrowerId = owner).named()
        }
        return mineAll.replacing(changed) + added
    }

    private fun mergeSuggestions(tally: Tally, bookIds: Map<Int, Int>): List<WeeklySuggestionEntity> {
        val theirs = payload.weeklySuggestions.orEmpty().map { it.copy(bookId = bookIds[it.bookId] ?: NO_BOOK) }
        val pairs = match(local.weeklySuggestions, theirs, { listOf(key(it.bookTitle), key(it.professorName), it.createdAt) })
        var next = nextId(local.weeklySuggestions.map { it.id })
        val changed = mutableMapOf<Int, WeeklySuggestionEntity>()
        val added = mutableListOf<WeeklySuggestionEntity>()
        for (item in theirs) {
            val mine = pairs[item.id]
            if (mine == null) {
                added += item.copy(id = next++, uid = item.uid.ifBlank { newUid() })
                tally.added++
                continue
            }
            changed[mine.id] = settle(
                mine, item.copy(id = mine.id, bookId = mine.bookId), tally, "Indicação", mine.bookTitle,
                listOf("texto" to { it.recommendation }, "turma" to { it.classRoom })
            ) { x, u, t -> x.copy(uid = u, updatedAt = t) }.first
        }
        return local.weeklySuggestions.replacing(changed) + added
    }

    /** Recalcula os disponíveis dos livros cujos empréstimos ou quantidade mudaram. */
    private fun recount(
        books: List<BookEntity>, loans: List<LoanEntity>, addedLoans: List<LoanEntity>, bookIds: Map<Int, Int>,
        fromCopy: Set<Int>, overLent: MutableList<String>
    ): List<BookEntity> {
        fun open(list: List<LoanEntity>) = list.filter { it.returnDate == null }.groupBy { it.bookId }.mapValues { (_, l) -> l.sumOf { it.quantity } }
        val before = open(local.loans)
        val after = open(loans)
        val inCopy = open(payload.loans.orEmpty())
        val mineById = local.books.associateBy { it.id }
        val theirsByLocalId = payload.books.orEmpty().associateBy { bookIds.getValue(it.id) }
        val newLoans = addedLoans.groupBy { it.bookId }.mapValues { (_, l) -> l.sumOf { it.quantity } }
        return books.map { book ->
            val theirs = theirsByLocalId[book.id] ?: return@map book
            val mine = mineById[book.id]
            val lent = after[book.id] ?: 0
            val counted = if (mine != null && book.id !in fromCopy && lent == (before[book.id] ?: 0)) book else {
                // Exemplares fora de circulação sem empréstimo (perda, conserto) continuam fora.
                val source = if (book.id in fromCopy) theirs else mine!!
                val sourceLent = if (book.id in fromCopy) inCopy[theirs.id] ?: 0 else before[book.id] ?: 0
                val missing = (source.totalQuantity - source.availableQuantity - sourceLent).coerceAtLeast(0)
                if (lent > book.totalQuantity) overLent += book.title
                book.copy(availableQuantity = (book.totalQuantity - lent - missing).coerceIn(0, book.totalQuantity))
            }
            if (mine == null) counted else counted.copy(
                totalLoans = maxOf(mine.totalLoans + (newLoans[book.id] ?: 0), theirs.totalLoans),
                useFrequency = maxOf(mine.useFrequency + (newLoans[book.id] ?: 0), theirs.useFrequency),
                lastLoanDate = listOfNotNull(mine.lastLoanDate, theirs.lastLoanDate).maxOrNull()
            )
        }
    }

    private fun nextId(used: List<Int>) = maxOf(used.maxOrNull() ?: 0, 0) + 1

    companion object {
        /** Livro que não existe mais: o histórico mantém título e autor. */
        private const val NO_BOOK = 0
        private val marks = Regex("\\p{Mn}+")
        private val spaces = Regex("\\s+")
        fun key(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase().trim().replace(spaces, " ")
    }
}
