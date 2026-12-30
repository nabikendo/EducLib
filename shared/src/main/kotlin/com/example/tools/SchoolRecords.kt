package com.example.tools

import com.example.data.BookEntity
import com.example.data.ClosedPeriod
import com.example.data.MergeCount
import com.example.data.SchoolCalendar
import com.example.data.dayOf
import com.example.data.newUid
import com.squareup.moshi.Moshi

/*
 * O que a escola anota além dos cadastros: os dias sem aula, as metas de leitura, as baixas do acervo e a arrumação da
 * sala virtual (cor das estantes e móveis). Vai num campo só da cópia e da sincronização, que as versões até a 17.5 e a
 * 1.10 ignoram sem perder o resto.
 *
 * Cada anotação vale pela última edição, tenha sido feita onde for, e apagar também é uma edição ([gone]). Por isso
 * juntar dois aparelhos dá o mesmo resultado em qualquer ordem, sem precisar saber o que eles tinham antes.
 */
sealed interface SchoolRecord {
    val uid: String
    val updatedAt: Long
    val gone: Boolean
}

data class ClosedDays(
    override val uid: String, val period: ClosedPeriod, override val updatedAt: Long, override val gone: Boolean = false
) : SchoolRecord

/** Quantos livros a turma quer ler no ano. O `uid` é o ano e a turma: criada nos dois aparelhos, é a mesma meta. */
data class ReadingGoal(
    override val uid: String, val room: String, val year: Int, val books: Int, override val updatedAt: Long, override val gone: Boolean = false
) : SchoolRecord

enum class WriteOffReason(val code: String, val label: String) {
    LOST("perdido", "Perdido"), DAMAGED("danificado", "Danificado"), DONATED("doado", "Doado"), OTHER("outro", "Outro motivo");
    companion object { fun of(code: Any?) = entries.firstOrNull { it.code == code } }
}

/**
 * Exemplares que saíram do acervo. Título e autor ficam guardados: o livro pode ser excluído depois. Não leva o nome de
 * quem estava com ele; o histórico de empréstimos já diz isso a quem precisa saber.
 */
data class WriteOff(
    override val uid: String, val bookUid: String, val title: String, val author: String, val copies: Int, val reason: WriteOffReason,
    val date: Long, val note: String = "", override val updatedAt: Long, override val gone: Boolean = false
) : SchoolRecord

/** Cores de estante na sala virtual. A primeira é a de quem ainda não escolheu. */
enum class ShelfColor(val code: String, val label: String, val argb: Long) {
    WOOD("madeira", "Madeira", 0xFFC9A27E), BLUE("azul", "Azul", 0xFF2F6FB5), YELLOW("amarela", "Amarela", 0xFFF2B829), RED("vermelha", "Vermelha", 0xFFC94136),
    GREEN("verde", "Verde", 0xFF3F8F5B), WHITE("branca", "Branca", 0xFFECEAE4), GRAY("cinza", "Cinza", 0xFF8B9097);
    companion object { fun of(code: Any?) = entries.firstOrNull { it.code == code } }
}

/** A cor de uma estante. O `uid` é o da estante. */
data class ShelfPaint(
    override val uid: String, val color: ShelfColor, override val updatedAt: Long, override val gone: Boolean = false
) : SchoolRecord

/** Móveis que decoram a sala e não guardam livros. Medidas em metros. */
enum class FurnitureKind(val code: String, val label: String, val width: Double, val depth: Double, val height: Double) {
    TABLE("mesa", "Mesa", 1.4, 0.8, 0.74), ROUND_TABLE("mesa-redonda", "Mesa redonda", 1.1, 1.1, 0.74), CHAIR("cadeira", "Cadeira", 0.45, 0.45, 0.85);
    companion object { fun of(code: Any?) = entries.firstOrNull { it.code == code } }
}

/** Um móvel no lugar dele. [x] e [z] são o centro, em metros, na mesma planta das estantes. */
data class Furniture(
    override val uid: String, val kind: FurnitureKind, val x: Double, val z: Double, val rotationDeg: Int,
    override val updatedAt: Long, override val gone: Boolean = false
) : SchoolRecord

/** Se o prazo pula os dias sem aula. */
data class CalendarRule(val on: Boolean = false, val updatedAt: Long = 0)

data class SchoolRecords(
    val rule: CalendarRule = CalendarRule(), val closed: List<ClosedDays> = emptyList(),
    val goals: List<ReadingGoal> = emptyList(), val writeOffs: List<WriteOff> = emptyList(),
    val paints: List<ShelfPaint> = emptyList(), val furniture: List<Furniture> = emptyList()
) {
    val isEmpty get() = this == NONE

    val closedDays: List<ClosedDays> get() = closed.filter { !it.gone }.sortedWith(compareBy({ it.period.yearly }, { it.period.from }, { it.period.name }))
    /** Da mais nova para a mais antiga. */
    val activeWriteOffs: List<WriteOff> get() = writeOffs.filter { !it.gone }.sortedWith(compareByDescending<WriteOff> { it.date }.thenBy { it.title.lowercase() })
    val calendar: SchoolCalendar by lazy { SchoolCalendar(rule.on, closedDays.map { it.period }) }

    val activeFurniture: List<Furniture> get() = furniture.filter { !it.gone }

    fun colorOf(shelfUid: String): ShelfColor = paints.firstOrNull { it.uid == shelfUid && !it.gone }?.color ?: ShelfColor.WOOD

    /** Estante ainda sem `uid` não tem como guardar a cor. */
    fun withColor(shelfUid: String, color: ShelfColor, now: Long): SchoolRecords {
        if (shelfUid.isBlank() || color == colorOf(shelfUid)) return this
        return copy(paints = paints.put(ShelfPaint(shelfUid, color, after(paints.firstOrNull { it.uid == shelfUid }?.updatedAt ?: 0, now))))
    }

    /** Põe ou move um móvel. Acima de [MAX_FURNITURE], um móvel novo não entra. */
    fun with(item: Furniture, now: Long): SchoolRecords {
        val old = furniture.firstOrNull { it.uid == item.uid }
        if (old == null && activeFurniture.size >= MAX_FURNITURE) return this
        return copy(furniture = furniture.put(item.copy(x = item.x.onMap(), z = item.z.onMap(), rotationDeg = item.rotationDeg.mod(360), updatedAt = after(old?.updatedAt ?: 0, now))))
    }
    fun without(item: Furniture, now: Long) = copy(furniture = furniture.put(item.copy(gone = true, updatedAt = after(item.updatedAt, now))))

    fun goal(room: String, year: Int): ReadingGoal? = goalUid(room, year).let { uid -> goals.firstOrNull { it.uid == uid && !it.gone } }

    fun withRule(on: Boolean, now: Long) = copy(rule = CalendarRule(on, after(rule.updatedAt, now)))
    fun with(item: ClosedDays) = copy(closed = closed.put(item))
    fun with(item: WriteOff) = copy(writeOffs = writeOffs.put(item))
    fun without(item: ClosedDays, now: Long) = with(item.copy(gone = true, updatedAt = after(item.updatedAt, now)))
    fun without(item: WriteOff, now: Long) = with(item.copy(gone = true, updatedAt = after(item.updatedAt, now)))

    /** [books] zero tira a meta. */
    fun withGoal(room: String, year: Int, books: Int, now: Long): SchoolRecords {
        val uid = goalUid(room, year)
        val old = goals.firstOrNull { it.uid == uid }
        if (old == null && books <= 0) return this
        return copy(goals = goals.put(ReadingGoal(uid, room.trim(), year, books.coerceIn(0, MAX_GOAL), after(old?.updatedAt ?: 0, now), gone = books <= 0)))
    }

    /** A junção de cópias pode trocar o `uid` de um livro ou de uma estante, e é por ele que a baixa e a cor os conhecem. */
    fun renamed(books: Map<String, String>, shelves: Map<String, String> = emptyMap()): SchoolRecords {
        val off = if (books.isEmpty() || writeOffs.none { it.bookUid in books }) writeOffs else writeOffs.map { w -> books[w.bookUid]?.let { w.copy(bookUid = it) } ?: w }
        val painted = if (shelves.isEmpty() || paints.none { it.uid in shelves }) paints
            else paints.map { p -> shelves[p.uid]?.let { p.copy(uid = it) } ?: p }.sortedByDescending { it.updatedAt }.distinctBy { it.uid }.sortedBy { it.uid }
        return if (off === writeOffs && painted === paints) this else copy(writeOffs = off, paints = painted)
    }

    fun encode(): String {
        fun SchoolRecord.base(vararg more: Pair<String, Any?>) = linkedMapOf("uid" to uid, *more, "at" to updatedAt, "gone" to gone)
        // A sala só entra no texto quando existe, para o de quem não a usa continuar igual ao de antes.
        val room = linkedMapOf<String, Any?>()
        if (paints.isNotEmpty()) room["paint"] = paints.map { p -> p.base("color" to p.color.code) }
        if (furniture.isNotEmpty()) room["room"] = furniture.map { f -> f.base("kind" to f.kind.code, "x" to f.x, "z" to f.z, "turn" to f.rotationDeg) }
        return JSON.toJson(
            linkedMapOf(
                "v" to 1, "skip" to rule.on, "skipAt" to rule.updatedAt,
                "closed" to closed.map { c -> c.base("name" to c.period.name, "from" to c.period.from, "to" to c.period.to, "yearly" to c.period.yearly) },
                "goals" to goals.map { g -> g.base("room" to g.room, "year" to g.year, "books" to g.books) },
                "off" to writeOffs.map { w ->
                    w.base("book" to w.bookUid, "title" to w.title, "author" to w.author, "copies" to w.copies, "why" to w.reason.code, "date" to w.date, "note" to w.note)
                }
            ) + room
        )
    }

    companion object {
        val NONE = SchoolRecords()
        const val MAX_GOAL = 100_000
        const val MAX_NAME = 80
        const val MAX_NOTE = 300
        const val MAX_FURNITURE = 200
        private const val MAP_LIMIT = 1_000.0
        private val JSON = Moshi.Builder().build().adapter(Any::class.java)

        /** Centímetro é precisão de sobra, e o texto gravado fica curto. */
        private fun Double.onMap() = if (isFinite()) Math.round(coerceIn(-MAP_LIMIT, MAP_LIMIT) * 100) / 100.0 else 0.0

        fun goalUid(room: String, year: Int) = "$year-${roomKey(room)}"

        /** Um relógio atrasado não pode fazer a edição de agora perder para a que ela substitui. */
        private fun after(previous: Long, now: Long) = maxOf(now, previous + 1)

        private fun <T : SchoolRecord> List<T>.put(item: T) = (filter { it.uid != item.uid } + item).sortedBy { it.uid }

        /** Lê o que [encode] gravou. O texto também chega de cópias e de outros aparelhos: o que não faz sentido fica de fora. Null se não der para ler. */
        fun decode(text: String?): SchoolRecords? {
            if (text.isNullOrEmpty()) return null
            val root = runCatching { JSON.fromJson(text) as? Map<*, *> }.getOrNull() ?: return null
            if (root["v"] != 1.0) return null
            fun items(key: String) = (root[key] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
            fun <T : SchoolRecord> read(key: String, one: (Map<*, *>, String, Long, Boolean) -> T?) = items(key).mapNotNull { m ->
                val uid = m.text("uid", 120)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                one(m, uid, m.number("at") ?: return@mapNotNull null, m["gone"] == true)
            }.distinctBy { it.uid }.sortedBy { it.uid }
            return SchoolRecords(
                CalendarRule(root["skip"] == true, root.number("skipAt") ?: 0),
                read("closed") { m, uid, at, gone ->
                    val from = m.number("from"); val to = m.number("to")
                    if (from == null || to == null || from !in VALID_DAYS || to !in VALID_DAYS || from > to) null
                    else ClosedDays(uid, ClosedPeriod(m.text("name", MAX_NAME).orEmpty(), from, to, m["yearly"] == true), at, gone)
                },
                read("goals") { m, uid, at, gone ->
                    val year = m.number("year")?.takeIf { it in 2000..2200 }?.toInt(); val books = m.number("books")?.takeIf { it in 0..MAX_GOAL }?.toInt()
                    if (year == null || books == null) null else ReadingGoal(uid, m.text("room", MAX_NAME).orEmpty(), year, books, at, gone)
                },
                read("off") { m, uid, at, gone ->
                    val copies = m.number("copies")?.takeIf { it in 1..100_000 }?.toInt(); val reason = WriteOffReason.of(m["why"]); val date = m.number("date")
                    if (copies == null || reason == null || date == null) null
                    else WriteOff(uid, m.text("book", 120).orEmpty(), m.text("title", 500).orEmpty(), m.text("author", 500).orEmpty(), copies, reason, date, m.text("note", MAX_NOTE).orEmpty(), at, gone)
                },
                read("paint") { m, uid, at, gone -> ShelfColor.of(m["color"])?.let { ShelfPaint(uid, it, at, gone) } },
                read("room") { m, uid, at, gone ->
                    val kind = FurnitureKind.of(m["kind"]); val x = m.meters("x"); val z = m.meters("z"); val turn = m.number("turn")?.takeIf { it in 0..359 }?.toInt()
                    if (kind == null || x == null || z == null || turn == null) null else Furniture(uid, kind, x, z, turn, at, gone)
                }
            )
        }

        private val VALID_DAYS = dayOf(2000, 1, 1)..dayOf(2200, 12, 31)
        private fun Map<*, *>.text(key: String, max: Int) = (get(key) as? String)?.take(max)
        private fun Map<*, *>.number(key: String): Long? = (get(key) as? Double)?.takeIf { it % 1.0 == 0.0 && it in 0.0..9.0e15 }?.toLong()

        private fun Map<*, *>.meters(key: String): Double? = (get(key) as? Double)?.takeIf { it.isFinite() && it in -MAP_LIMIT..MAP_LIMIT }

        /** Junta dois aparelhos. A ordem não importa: em caso de empate, os dois escolhem o mesmo lado. */
        fun join(ours: SchoolRecords, theirs: SchoolRecords?): SchoolRecords {
            if (theirs == null || theirs == ours) return ours
            fun <T : SchoolRecord> newest(a: List<T>, b: List<T>): List<T> {
                val other = b.associateBy { it.uid }
                return (a.map { mine -> other[mine.uid]?.takeIf { it.beats(mine) } ?: mine } + a.mapTo(HashSet()) { it.uid }.let { known -> b.filter { it.uid !in known } }).sortedBy { it.uid }
            }
            val rule = if (theirs.rule.updatedAt > ours.rule.updatedAt || (theirs.rule.updatedAt == ours.rule.updatedAt && theirs.rule.on)) theirs.rule else ours.rule
            return SchoolRecords(rule, newest(ours.closed, theirs.closed), newest(ours.goals, theirs.goals), newest(ours.writeOffs, theirs.writeOffs),
                newest(ours.paints, theirs.paints), newest(ours.furniture, theirs.furniture))
        }

        /** O que a junção com [theirs] muda aqui, para a prévia da importação. */
        fun compare(ours: SchoolRecords, theirs: SchoolRecords?, joined: SchoolRecords): MergeCount {
            var added = 0; var updated = 0; var kept = 0; var same = 0
            fun <T : SchoolRecord> count(ours: List<T>, theirs: List<T>, joined: List<T>) {
                val here = ours.associateBy { it.uid }; val after = joined.associateBy { it.uid }
                theirs.forEach { t ->
                    val mine = here[t.uid]
                    when {
                        mine == t || (mine == null && t.gone) -> same++
                        mine == null -> added++
                        after[t.uid] == t -> updated++
                        else -> kept++
                    }
                }
            }
            if (theirs != null) {
                count(ours.closed, theirs.closed, joined.closed); count(ours.goals, theirs.goals, joined.goals); count(ours.writeOffs, theirs.writeOffs, joined.writeOffs)
                count(ours.paints, theirs.paints, joined.paints); count(ours.furniture, theirs.furniture, joined.furniture)
                if (joined.rule.on != ours.rule.on) updated++
            }
            return MergeCount("Calendário, metas, baixas e sala", added, updated, kept, same)
        }

        private fun SchoolRecord.beats(other: SchoolRecord) =
            if (updatedAt != other.updatedAt) updatedAt > other.updatedAt else toString() > other.toString()
    }
}

// ------------------------------------------------------------------ Dias sem aula

/** Os feriados estaduais do Tocantins, para não digitar um por um. O `uid` fixo evita repetir quando os dois aparelhos incluem. */
fun tocantinsHolidays(now: Long): List<ClosedDays> = listOf(
    Triple("to-autonomia", "Autonomia do Tocantins", 3 to 18), Triple("to-natividade", "Nossa Senhora da Natividade", 9 to 8), Triple("to-criacao", "Criação do Tocantins", 10 to 5)
).map { (uid, name, date) -> dayOf(2000, date.first, date.second).let { ClosedDays(uid, ClosedPeriod(name, it, it, yearly = true), now) } }

/** Por que não dá para guardar o período; null se dá. */
fun closedPeriodProblem(name: String, from: Long?, to: Long?, yearly: Boolean = false): String? = when {
    name.isBlank() -> "Dê um nome, como “Férias de julho”."
    from == null -> "Escreva o primeiro dia assim: 01/07/2027."
    to == null -> "Escreva o último dia assim: 31/07/2027."
    to < from -> "O último dia vem antes do primeiro."
    to - from > MAX_PERIOD || (yearly && to - from > 300) -> "O período passa de ${if (yearly) 300 else MAX_PERIOD} dias. Confira o ano."
    else -> null
}

private const val MAX_PERIOD = 200L

// ------------------------------------------------------------------ Baixas

/** Por que não dá para dar baixa em [copies] exemplares; null se dá. Os que estão emprestados saem pelo empréstimo. */
fun writeOffRefusal(book: BookEntity?, copies: Int): String? = when {
    book == null -> "Escolha o livro."
    copies < 1 -> "Diga quantos exemplares saíram."
    book.availableQuantity == 0 -> "Não há exemplar de “${book.title}” na biblioteca. Se ele se perdeu com o leitor, dê baixa pelo empréstimo."
    copies > book.availableQuantity -> "Só há ${book.availableQuantity} de “${book.title}” na biblioteca. Os emprestados saem pelo empréstimo."
    else -> null
}

/** O livro sem os exemplares que saíram. */
fun BookEntity.afterWriteOff(copies: Int) = copy(totalQuantity = (totalQuantity - copies).coerceAtLeast(0), availableQuantity = (availableQuantity - copies).coerceAtLeast(0))

/** O livro com os exemplares que voltaram ao acervo. */
fun BookEntity.afterRecovery(copies: Int) = copy(totalQuantity = totalQuantity + copies, availableQuantity = availableQuantity + copies)

fun newWriteOff(book: BookEntity, copies: Int, reason: WriteOffReason, note: String, now: Long) =
    WriteOff(newUid(), book.uid, book.title, book.author, copies, reason, now, note.trim().take(SchoolRecords.MAX_NOTE), now)
