package com.example.tools

import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.data.Tracked
import com.example.data.csvCell
import com.example.desk.Scanned
import com.example.desk.readCode
import com.example.pdf.ReportDocument
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// ------------------------------------------------------------------ O que fica guardado

/**
 * Contagem de um título: [found] exemplares conferidos, de [expected] que deviam estar na estante quando ele
 * foi contado. O esperado fica guardado porque um inventário dura dias, e o balcão continua emprestando.
 */
data class BookCount(val found: Int, val expected: Int)

/**
 * O inventário como fica guardado no aparelho, para continuar outro dia. Livros e estantes aparecem pela
 * [inventoryKey], que é a mesma em todos os aparelhos: o inventário vai na cópia de segurança e na sincronização. [shelf] nulo confere o acervo
 * inteiro; nesse caso [here] é a estante onde a pessoa está agora, se ela disse.
 */
data class InventoryState(
    val shelf: String? = null, val startedAt: Long = 0, val finishedAt: Long? = null, val here: String? = null,
    val counts: Map<String, BookCount> = emptyMap(), val elsewhere: Set<String> = emptySet()
) {
    fun encode(): String = listOf(
        "1", shelf.orEmpty(), "$startedAt", finishedAt?.toString().orEmpty(), here.orEmpty(),
        counts.entries.joinToString(",") { (k, c) -> "$k:${c.found}:${c.expected}" }, elsewhere.joinToString(",")
    ).joinToString("|")

    companion object {
        /** Lê o que [encode] gravou; se estiver vazio ou estragado, devolve null e nenhum inventário aparece. */
        fun decode(text: String?): InventoryState? {
            val p = text?.split('|')?.takeIf { it.size == 7 && it[0] == "1" } ?: return null
            // O texto também chega de cópias e de outros aparelhos: só entram chaves que [inventoryKey] escreveria.
            if ((listOf(p[1], p[4]) + p[6].split(',')).any { it.isNotEmpty() && !STORED_KEY.matches(it) }) return null
            val counts = p[5].split(',').filter { it.isNotEmpty() }.associate { item ->
                val c = item.split(':').takeIf { it.size == 3 && STORED_KEY.matches(it[0]) } ?: return null
                c[0] to BookCount(c[1].toIntOrNull()?.takeIf { it >= 0 } ?: return null, c[2].toIntOrNull()?.takeIf { it >= 0 } ?: return null)
            }
            return InventoryState(
                p[1].ifEmpty { null }, p[2].toLongOrNull() ?: return null, if (p[3].isEmpty()) null else p[3].toLongOrNull() ?: return null,
                p[4].ifEmpty { null }, counts, p[6].split(',').filter { it.isNotEmpty() }.toSet()
            )
        }
    }
}

private val SAFE_KEY = Regex("[A-Za-z0-9_-]{1,64}")
private val STORED_KEY = Regex("[A-Za-z0-9_-]{1,64}|#-?[0-9]{1,10}")

/** O `uid` do registro; o número deste aparelho só quando o `uid` falta ou não cabe no formato guardado. */
val Tracked.inventoryKey: String get() = if (SAFE_KEY.matches(uid)) uid else "#$id"

// ------------------------------------------------------------------ A conferência

/** O que aconteceu com um código lido. */
sealed interface InventoryHit {
    data class Found(val book: BookEntity, val count: BookCount) : InventoryHit
    data class Again(val book: BookEntity) : InventoryHit
    /** Tem outro lugar marcado: [shelf] é o nome da estante dele, se houver. */
    data class WrongPlace(val book: BookEntity, val shelf: String?) : InventoryHit
    /** Pela câmera, um título com vários exemplares: falta a pessoa dizer quantos estão ali. */
    data class HowMany(val book: BookEntity, val expected: Int) : InventoryHit
    data class Unknown(val message: String) : InventoryHit
}

/** Um título com menos exemplares do que devia: faltam [lacking] de [expected]. */
data class MissingBook(val book: BookEntity, val lacking: Int, val expected: Int)

/**
 * Conferência de uma estante ou do acervo inteiro, com o acervo de agora. Exemplar emprestado não está
 * faltando: está com alguém. Depois de concluído, o resultado não muda mais com os empréstimos do dia a dia.
 */
class Inventory(val state: InventoryState, private val books: List<BookEntity>, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>) {
    private val shelfByPosition: Map<Int, ShelfEntity> = shelves.associateBy { it.id }.let { byId -> positions.mapNotNull { p -> byId[p.shelfId]?.let { p.id to it } }.toMap() }
    private val finished = state.finishedAt != null

    fun shelfOf(book: BookEntity): ShelfEntity? = book.posicaoEstanteId?.let(shelfByPosition::get)
    private fun shelfKey(book: BookEntity) = shelfOf(book)?.inventoryKey
    private fun count(book: BookEntity) = state.counts[book.inventoryKey]

    /** Tudo o que este inventário confere, sem olhar a estante de agora. */
    private val scope: List<BookEntity> = books.filter { b ->
        (state.shelf == null || shelfKey(b) == state.shelf) && (!finished || count(b) != null)
    }
    private val scopeKeys = scope.map { it.inventoryKey }.toSet()
    /** O que aparece na tela: com uma estante de agora escolhida, só os livros dela. */
    private val shown = if (state.here == null || finished) scope else scope.filter { shelfKey(it) == state.here }

    val found: List<BookEntity> = shown.filter { (count(it)?.found ?: 0) > 0 }
    /** Todos os exemplares estão emprestados: não há o que conferir. */
    val away: List<BookEntity> = shown.filter { b -> count(b).let { c -> if (c == null) b.availableQuantity <= 0 else c.found == 0 && c.expected == 0 } }
    val missing: List<MissingBook> = shown.mapNotNull { b ->
        val c = count(b) ?: BookCount(0, b.availableQuantity.coerceAtLeast(0))
        if (c.found < c.expected) MissingBook(b, c.expected - c.found, c.expected) else null
    }.sortedWith(compareBy({ place(it.book).lowercase() }, { it.book.title.lowercase() }))
    /** Estavam na estante, mas o app diz que estão emprestados: a devolução não foi registrada. */
    val stillLent: List<BookEntity> = shown.filter { b -> count(b)?.let { it.found > it.expected } == true }
    val misplaced: List<BookEntity> = books.filter { it.inventoryKey in state.elsewhere }

    val total: Int = shown.size - away.size
    val checked: Int = found.size
    val copiesFound: Int = found.sumOf { count(it)?.found ?: 0 }
    val copiesMissing: Int = missing.sumOf { it.lacking }

    /** Onde o livro fica: o que está escrito no cadastro ou, sem isso, a estante do mapa. */
    fun place(book: BookEntity): String = book.location.trim().ifEmpty { shelfOf(book)?.name.orEmpty() }

    /** Conta mais um exemplar. É o que o leitor USB faz a cada aperto do gatilho. */
    fun mark(book: BookEntity): Pair<InventoryState, InventoryHit> {
        val key = book.inventoryKey
        if (key !in scopeKeys) return strange(book)
        val before = state.counts[key]
        val expected = maxOf(before?.expected ?: 0, if (finished) 0 else book.availableQuantity)
        val next = onShelf(book, state)
        if ((before?.found ?: 0) >= maxOf(book.totalQuantity, expected, 1)) return next to (wrongPlace(book, next) ?: InventoryHit.Again(book))
        val count = BookCount((before?.found ?: 0) + 1, expected)
        return next.copy(counts = next.counts + (key to count)) to (wrongPlace(book, next) ?: InventoryHit.Found(book, count))
    }

    /** A pessoa contou: há [found] exemplares na estante. Zero volta o título para a lista do que falta. */
    fun setCount(book: BookEntity, found: Int): InventoryState {
        val key = book.inventoryKey
        val expected = if (finished) state.counts[key]?.expected ?: 0 else book.availableQuantity.coerceAtLeast(0)
        return state.copy(counts = if (found <= 0 && !finished) state.counts - key else state.counts + (key to BookCount(found.coerceAtLeast(0), expected)))
    }

    /** Desfaz a leitura de um livro fora do lugar. */
    fun unmark(book: BookEntity): InventoryState = state.copy(counts = state.counts - book.inventoryKey, elsewhere = state.elsewhere - book.inventoryKey)

    /** Leitor USB ou código digitado: cada leitura é um exemplar. */
    fun scan(code: String): Pair<InventoryState, InventoryHit> = resolve(code, ::mark)

    /**
     * Câmera: ela pode ler o mesmo livro duas vezes sem querer, então nunca soma sozinha. Título com um
     * exemplar é conferido na hora; com mais, a tela pergunta quantos estão ali.
     */
    fun scanByCamera(code: String): Pair<InventoryState, InventoryHit> = resolve(code) { book ->
        val key = book.inventoryKey
        val next = onShelf(book, state)
        when {
            key !in scopeKeys -> strange(book)
            (state.counts[key]?.found ?: 0) > 0 -> next to (wrongPlace(book, next) ?: InventoryHit.Again(book))
            !finished && book.availableQuantity > 1 -> next to InventoryHit.HowMany(book, book.availableQuantity)
            else -> mark(book)
        }
    }

    private fun resolve(code: String, onBook: (BookEntity) -> Pair<InventoryState, InventoryHit>) = when (val hit = readCode(code, emptyList(), books)) {
        is Scanned.Title -> onBook(hit.book)
        is Scanned.Ambiguous -> state to InventoryHit.Unknown(hit.what)
        else -> state to InventoryHit.Unknown("O código $code não é de nenhum livro cadastrado.")
    }

    /** Livro que não é desta estante: só anota onde apareceu. */
    private fun strange(book: BookEntity): Pair<InventoryState, InventoryHit> =
        if (book.inventoryKey in state.elsewhere) state to InventoryHit.Again(book)
        else state.copy(elsewhere = state.elsewhere + book.inventoryKey) to InventoryHit.WrongPlace(book, shelfOf(book)?.name)

    /** Lido na estante certa, o livro sai da lista dos fora do lugar. Sem estante no cadastro, não dá para saber. */
    private fun onShelf(book: BookEntity, from: InventoryState): InventoryState {
        val here = from.here ?: return from
        val own = shelfKey(book)
        return from.copy(elsewhere = if (own != null && own != here) from.elsewhere + book.inventoryKey else from.elsewhere - book.inventoryKey)
    }

    private fun wrongPlace(book: BookEntity, next: InventoryState) =
        if (book.inventoryKey in next.elsewhere && next.here != null) InventoryHit.WrongPlace(book, shelfOf(book)?.name) else null

    /** Fecha o inventário e congela o que faltou, para o resultado não mudar com os próximos empréstimos. */
    fun finish(now: Long): InventoryState = if (finished) state else state.copy(
        finishedAt = now, here = null,
        counts = state.counts + scope.filter { count(it) == null }.map { it.inventoryKey to BookCount(0, it.availableQuantity.coerceAtLeast(0)) }
    )

    /** Volta a conferir de onde parou. */
    fun resume(): InventoryState = state.copy(finishedAt = null, counts = state.counts.filterValues { it.found > 0 })

    /** Quem está fora do lugar também aparece em outra situação; por isso a linha dele vai sem os números. */
    fun csv(): String {
        fun row(status: String, b: BookEntity, expected: Int?, found: Int?, lacking: Int?) =
            listOf(status, b.title, b.author, b.isbn, place(b), expected?.toString().orEmpty(), found?.toString().orEmpty(), lacking?.toString().orEmpty()).joinToString(";") { csvCell(it) }
        fun rows(status: String, books: List<BookEntity>) = books.sortedBy { it.title.lowercase() }.map { b -> count(b).let { c -> row(status, b, c?.expected, c?.found, null) } }
        val short = missing.map { it.book.inventoryKey }.toSet() + stillLent.map { it.inventoryKey }
        return "\uFEFF" + (listOf("Situação;Livro;Autor;ISBN;Onde fica;Esperados;Encontrados;Faltam") +
            missing.map { row("Faltando", it.book, it.expected, it.expected - it.lacking, it.lacking) } +
            rows("Consta emprestado", stillLent) + misplaced.map { row("Fora do lugar", it, null, null, null) } + rows("Emprestado", away) +
            rows("Encontrado", found.filter { it.inventoryKey !in short })).joinToString("\r\n") + "\r\n"
    }
}

// ------------------------------------------------------------------ PDF

/** O resultado em A4, para guardar com os papéis da escola. Não leva nome de aluno. */
fun inventoryPdf(inventory: Inventory, scopeName: String, now: Long, zone: TimeZone = TimeZone.getDefault()): ByteArray {
    val state = inventory.state
    val date = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")).apply { timeZone = zone }
    val stamp = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale.forLanguageTag("pt-BR")).apply { timeZone = zone }
    val whenDone = state.finishedAt?.let { "concluído em ${date.format(Date(it))}" } ?: "ainda em andamento"
    val doc = ReportDocument(
        "Inventário do acervo · ${inventoryYear(state, zone)}",
        "$scopeName · começou em ${date.format(Date(state.startedAt))} · $whenDone",
        "EducLib · gerado em ${stamp.format(Date(now))}"
    )
    doc.figures(listOf(
        "${inventory.checked} de ${inventory.total}" to "títulos conferidos",
        "${inventory.copiesFound}" to "exemplares encontrados",
        "${inventory.copiesMissing}" to "exemplares faltando",
        "${inventory.away.size}" to "títulos com todos os exemplares emprestados"
    ))
    fun columns(last: ReportDocument.Column) = listOf(ReportDocument.Column("Título", 3.4f), ReportDocument.Column("Autor", 2.3f), last)
    fun text(value: String) = value.ifBlank { "–" }
    doc.heading("Não encontrados")
    if (inventory.missing.isEmpty()) doc.paragraph("Nenhum livro faltou.", muted = false)
    else {
        doc.table(
            columns(ReportDocument.Column("Onde devia estar", 2.3f)) + ReportDocument.Column("Faltam", 1f, true),
            inventory.missing.map { m -> listOf(m.book.title, text(m.book.author), text(inventory.place(m.book)), "${m.lacking} de ${m.expected}") }
        )
        doc.paragraph("Exemplares emprestados não entram nesta lista.")
    }
    if (inventory.stillLent.isNotEmpty()) {
        doc.heading("Na estante, mas emprestados no app")
        doc.paragraph("A devolução destes livros não foi registrada no balcão.")
        doc.table(columns(ReportDocument.Column("Onde fica", 2.3f)), inventory.stillLent.map { listOf(it.title, text(it.author), text(inventory.place(it))) })
    }
    if (inventory.misplaced.isNotEmpty()) {
        doc.heading("Fora do lugar")
        doc.table(columns(ReportDocument.Column("Lugar certo", 2.3f)), inventory.misplaced.map { listOf(it.title, text(it.author), text(inventory.place(it))) })
    }
    return doc.build()
}

fun inventoryYear(state: InventoryState, zone: TimeZone = TimeZone.getDefault()): Int =
    Calendar.getInstance(zone).apply { timeInMillis = state.finishedAt ?: state.startedAt }.get(Calendar.YEAR)
