package com.example.map

import com.example.data.knownAuthor
import com.example.data.BackupSnapshot
import com.example.data.BookEntity
import com.example.data.BookGenres
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.data.newUid
import com.example.tools.SchoolRecords
import com.example.tools.ShelfColor
import com.example.ui.normalizeForSearch
import kotlin.math.abs
import kotlin.math.min

/*
 * Estantes por categoria: agrupa os livros pelo gênero, calcula quantas prateleiras cada grupo ocupa e diz onde vai cada
 * livro, em ordem de autor. Aqui só se calcula; [ShelfPlan.applyTo] grava tudo de uma vez, no celular e no computador.
 *
 * O app não guarda de que gênero é cada estante: descobre pelo que está nela ou pelo nome. Assim valem também as estantes
 * que a pessoa montou à mão.
 */

// ------------------------------------------------------------------ Gênero e ordem

const val NO_GENRE_LABEL = "Sem gênero"

private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")
private val COMICS = Regex("historias? em quadrinhos?|\\bhqs?\\b|\\bgibis?\\b")
private val GENRE_ALIASES = mapOf("infantojuvenil" to "infantil", "infanto juvenil" to "infantil", "literatura infantil" to "infantil")

/** O texto do gênero sem acento, plural nem pontuação: "Didático" e "didáticos" são o mesmo. */
private fun genreKey(genre: String): String {
    val plain = plainName(genre).let { if (it.length > 3) it.removeSuffix("s") else it }
    return GENRE_ALIASES[plain] ?: plain
}
private fun plainName(text: String) = text.normalizeForSearch().replace(SEPARATORS, " ").trim().replace(COMICS, "quadrinhos")

private val KNOWN_GENRES = BookGenres.all.associateBy(::genreKey)

/** O gênero com o nome da lista do cadastro, quando é um deles. Vazio se o livro não tem gênero. */
fun shelfGenre(genre: String): String = KNOWN_GENRES[genreKey(genre)] ?: genre.trim()

private val FAMILY_SUFFIXES = setOf("junior", "jr", "filho", "neto", "sobrinho")
private val ARTICLES = setOf("o", "a", "os", "as", "um", "uma", "the")

/** A ordem na prateleira: sobrenome do primeiro autor, nome e título sem o artigo. Sem autor, vai para o fim. */
fun shelfOrder(writtenAuthor: String, title: String): String {
    val author = knownAuthor(writtenAuthor)
    val comma = author.indexOf(',')
    // "Assis, Machado de" já vem pelo sobrenome; em "Ana Lima, João Reis" a vírgula separa duas pessoas.
    val surnameFirst = comma > 0 && ' ' !in author.substring(0, comma).trim()
    val first = if (surnameFirst) author else author.split(',', ';', '&').first()
    val words = first.normalizeForSearch().replace(SEPARATORS, " ").trim().split(" ").filter { it.isNotEmpty() }
    val surname = if (surnameFirst) words.firstOrNull() else words.dropLastWhile { it in FAMILY_SUFFIXES }.lastOrNull() ?: words.lastOrNull()
    val name = title.normalizeForSearch().replace(SEPARATORS, " ").trim().split(" ")
    return listOf(surname ?: "\uFFFF", words.joinToString(" "), (if (name.size > 1 && name[0] in ARTICLES) name.drop(1) else name).joinToString(" ")).joinToString("\u0001")
}
fun shelfOrder(book: BookEntity) = shelfOrder(book.author, book.title)

/** Se o nome da estante fala deste gênero: "Romance 2" ou "Romances estrangeiros" para Romance. */
private fun nameHas(plain: String, key: String) = key.isNotEmpty() && Regex("\\b${Regex.escape(key)}(s|es)?\\b").containsMatchIn(plain)

/** "Romance 2" vem antes de "Romance 10". */
private val NUMBERED = Regex("^(.*?)\\s*(\\d{1,4})$")
internal val BY_SHELF_NAME = compareBy<ShelfEntity>({ s -> plainName(NUMBERED.find(s.name.trim())?.groupValues?.get(1) ?: s.name) }, { s -> NUMBERED.find(s.name.trim())?.groupValues?.get(2)?.toInt() ?: 0 }, { it.id })

// ------------------------------------------------------------------ Espaço

/** Quanto da prateleira se enche: o resto é a folga para tirar um livro e para os que vão chegar. */
private const val FILL = 0.9
private const val USUAL_THICKNESS_M = 0.02

/** Largura que o título ocupa, com todos os exemplares. Sem número de páginas, vale a de um livro comum. */
fun shelfSpace(pages: Int?, copies: Int): Double =
    (pages?.takeIf { it > 0 }?.let { 0.004 + it * 0.00006 } ?: USUAL_THICKNESS_M).coerceAtMost(0.08) * copies.coerceAtLeast(1)
private fun BookEntity.space() = shelfSpace(pageCount, totalQuantity)

private fun ShelfEntity.usableWidth() = (if (widthM.isFinite() && widthM > 0) widthM else ShelfEntity.DEFAULT_WIDTH_M) / columnCount.coerceAtLeast(1) * FILL

/** Mais ou menos quantos livros comuns cabem numa estante assim. */
fun booksPerShelf(levels: Int, widthM: Double): Int = levels * (widthM * FILL / USUAL_THICKNESS_M + 1e-6).toInt()

private const val LAST = "\uFFFF\uFFFF"

/** Um vão de uma estante. */
private data class Spot(val shelf: Int, val cell: ShelfCell)

/** Uma estante sendo cheia. */
private class Filling(val shelf: ShelfEntity, val isNew: Boolean = false) {
    val plainName = plainName(shelf.name)
    /** Cada coluna de cima para baixo, da esquerda para a direita, como se lê. */
    val order = (1..shelf.columnCount.coerceIn(1, ShelfEntity.MAX_COLUMNS)).flatMap { c -> (shelf.levelCount.coerceIn(1, ShelfEntity.MAX_LEVELS) downTo 1).map { ShelfCell(it, c) } }
    val width = shelf.usableWidth()
    private val load = HashMap<ShelfCell, Double>()
    /** O que os exemplares de um título grande demais tomam das prateleiras seguintes. */
    private val spill = HashMap<ShelfCell, Double>()
    /** O primeiro livro de cada prateleira, na ordem de autor. */
    val first = HashMap<ShelfCell, String>()
    val placed = LinkedHashMap<ShelfCell, MutableList<BookEntity>>()
    /** Guarda livros que o plano não tira de lá. */
    var inUse = false

    /** Onde outro gênero começa: depois da última prateleira ocupada ou, sem mais nenhuma, na primeira vazia. */
    fun nextFree(): ShelfCell? = order.getOrNull(order.indexOfLast { !isEmpty(it) } + 1) ?: order.firstOrNull(::isEmpty)
    fun isEmpty(cell: ShelfCell) = cell !in load && cell !in spill
    fun fits(cell: ShelfCell, space: Double) = if (space > width) isEmpty(cell) else (load[cell] ?: 0.0) + (spill[cell] ?: 0.0) + space <= width + 1e-9

    /** Devolve as prateleiras que o livro toma: quase sempre uma só. */
    fun put(cell: ShelfCell, order: String, space: Double): List<ShelfCell> {
        load[cell] = (load[cell] ?: 0.0) + space
        val taken = mutableListOf(cell); var rest = space - width; var at = this.order.indexOf(cell) + 1
        while (rest > 1e-9 && at in this.order.indices) { val next = this.order[at++]; spill[next] = (spill[next] ?: 0.0) + min(rest, width); rest -= width; taken += next }
        taken.forEach { if (order < (first[it] ?: LAST)) first[it] = order }
        return taken
    }
}

/** As estantes de agora e que prateleiras são de cada gênero. */
private class Library(shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, staying: List<BookEntity>) {
    val fillings = shelves.sortedWith(BY_SHELF_NAME).map { Filling(it) }.toMutableList()
    private val home = HashMap<String, MutableList<Spot>>()

    init {
        val byShelf = fillings.associateBy { it.shelf.id }; val spots = positions.associateBy { it.id }
        val counts = HashMap<Spot, HashMap<String, Int>>(); val total = HashMap<String, Int>()
        staying.forEach { book ->
            val position = spots[book.posicaoEstanteId] ?: return@forEach; val filling = byShelf[position.shelfId] ?: return@forEach
            filling.inUse = true
            val cell = cellOf(position)?.takeIf { it in filling.order } ?: return@forEach
            val taken = filling.put(cell, shelfOrder(book), book.space())
            val key = genreKey(book.genre).ifEmpty { return@forEach }
            taken.forEach { counts.getOrPut(Spot(filling.shelf.id, it)) { HashMap() }.merge(key, 1, Int::plus); total.merge(key, 1, Int::plus) }
        }
        val leading = HashMap<String, MutableList<Pair<Spot, Int>>>()
        counts.forEach { (spot, genres) -> val most = genres.values.max(); genres.filterValues { it == most }.forEach { (g, n) -> leading.getOrPut(g) { mutableListOf() } += spot to n } }
        // Um gênero só tem prateleiras dele se a maior parte dos livros está nelas; espalhado, a biblioteca segue outra ordem.
        leading.forEach { (g, list) -> if (list.sumOf { it.second } * 5 >= total.getValue(g) * 3) home[g] = list.mapTo(mutableListOf()) { it.first } }
    }

    private fun named(key: String) = fillings.filter { !it.isNew && nameHas(it.plainName, key) }
    fun hasShelf(genre: String) = genreKey(genre).let { it in home || named(it).isNotEmpty() }

    /** Onde o livro entra nas prateleiras do gênero dele, sem abrir estante nova. null se não há ou se estão cheias. */
    fun find(genre: String, order: String, space: Double): Spot? {
        val key = genreKey(genre)
        val mine = home[key].orEmpty()
        val shelves = mine.mapTo(LinkedHashSet()) { it.shelf }.ifEmpty { named(key).mapTo(LinkedHashSet()) { it.shelf.id } }
        if (shelves.isEmpty()) return null
        val own = mine.toHashSet()
        val line = fillings.filter { it.shelf.id in shelves }.flatMap { f -> f.order.map { Spot(f.shelf.id, it) to f } }
        // A prateleira de quem vem logo antes dele. Se está cheia, a mais perto que tenha espaço, de preferência adiante.
        var target = line.indexOfFirst { it.first in own }.coerceAtLeast(0)
        var best = ""
        line.forEachIndexed { i, (spot, f) -> if (spot in own) f.first[spot.cell]?.let { if (it <= order && it >= best) { best = it; target = i } } }
        return line.indices.filter { i -> line[i].let { (spot, f) -> (spot in own || f.isEmpty(spot.cell)) && f.fits(spot.cell, space) } }
            .minWithOrNull(compareBy({ abs(it - target) }, { it < target }))?.let { line[it].first }
    }

    fun filling(id: Int) = fillings.first { it.shelf.id == id }

    fun put(book: BookEntity, genre: String, order: String, spot: Spot) {
        val filling = filling(spot.shelf)
        val own = home.getOrPut(genreKey(genre)) { mutableListOf() }
        filling.put(spot.cell, order, book.space()).map { Spot(spot.shelf, it) }.forEach { if (it !in own) own += it }
        filling.placed.getOrPut(spot.cell) { mutableListOf() } += book
    }
}

// ------------------------------------------------------------------ Sugestão para um livro

/** Para onde vai um livro novo, pelo gênero. */
sealed interface PlaceHint {
    data class At(val place: BookPlace) : PlaceHint
    /** O gênero tem estante, e ela está cheia. */
    data class Full(val genre: String) : PlaceHint
}

/** Olha as estantes uma vez e responde a cada letra digitada no cadastro. [exclude] é o próprio livro, ao editar. */
class PlaceHints(shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>, exclude: Int? = null) {
    private val library by lazy(LazyThreadSafetyMode.NONE) { if (shelves.isEmpty()) null else Library(shelves, positions, books.filter { it.id != exclude }) }

    /** null quando nenhuma estante é do gênero: a biblioteca não está arrumada assim, ou o livro não tem gênero. */
    fun of(genre: String, author: String, title: String, pages: Int?, copies: Int): PlaceHint? {
        if (genre.isBlank()) return null
        val library = library?.takeIf { it.hasShelf(genre) } ?: return null
        val spot = library.find(genre, shelfOrder(author, title), shelfSpace(pages, copies)) ?: return PlaceHint.Full(shelfGenre(genre))
        return PlaceHint.At(BookPlace(library.filling(spot.shelf).shelf, spot.cell))
    }
}

// ------------------------------------------------------------------ Plano

/** Que livros entram no plano. */
enum class PlanScope {
    /** Só os que não têm lugar nenhum. */
    WITHOUT_PLACE,
    /** Também os que têm o lugar só escrito, sem estante escolhida. */
    WRITTEN,
    /** Todos, tirando de onde estão. */
    ALL
}

/** [levels] e [widthM] são as medidas das estantes novas. */
data class PlanOptions(
    val scope: PlanScope = PlanScope.WITHOUT_PLACE, val levels: Int = ShelfEntity.DEFAULT_LEVEL_COUNT, val widthM: Double = ShelfEntity.DEFAULT_WIDTH_M,
    val useEmpty: Boolean = true, val clearWritten: Boolean = false
)

/** Gêneros que ficam juntos. Sem [name], o nome da estante sai dos gêneros. */
data class ShelfGroup(val genres: List<String>, val name: String? = null, val included: Boolean = true) {
    val title: String get() = name?.trim()?.ifEmpty { null } ?: genres.map { it.ifEmpty { NO_GENRE_LABEL } }.let { g ->
        when (g.size) { 1 -> g[0]; 2 -> "${g[0]} e ${g[1]}"; 3 -> "${g[0]}, ${g[1]} e ${g[2]}"; else -> "${g[0]}, ${g[1]} e mais ${g.size - 2}" }
    }
}

/** Uma estante do plano, com o que entra nela. As novas têm `id` negativo até serem gravadas. */
class PlannedShelf(val shelf: ShelfEntity, val isNew: Boolean, val color: ShelfColor?, val group: Int, val cells: Map<ShelfCell, List<BookEntity>>) {
    val bookCount = cells.values.sumOf { it.size }
}

class ShelfPlan(
    val shelves: List<PlannedShelf>,
    /** Títulos com mais exemplares do que cabem numa prateleira: começam na indicada e seguem nas de baixo. */
    val wide: List<BookEntity>,
    /** Estantes que tinham livros e ficam sem nenhum. */
    val emptied: List<ShelfEntity>,
    private val genres: Map<Int, String>, private val clearWritten: Boolean
) {
    val bookCount = shelves.sumOf { it.bookCount }
    val newShelves = shelves.count { it.isNew }

    /**
     * A biblioteca depois do plano. [now] é a de agora: se um livro sumiu ou ganhou lugar enquanto a proposta estava na
     * tela, ele fica como está.
     */
    fun applyTo(now: BackupSnapshot, clock: Long): BackupSnapshot {
        val books = now.books.associateBy { it.id }.toMutableMap()
        genres.forEach { (id, genre) -> books[id]?.let { books[id] = it.copy(genre = genre) } }
        val shelves = now.shelves.toMutableList(); val positions = now.shelfPositions.toMutableList()
        var records = now.records
        var shelfId = shelves.maxOfOrNull { it.id } ?: 0; var positionId = positions.maxOfOrNull { it.id } ?: 0
        this.shelves.forEach { planned ->
            val moves = planned.cells.mapValues { (_, list) -> list.filter { b -> books[b.id].let { it != null && it.posicaoEstanteId == b.posicaoEstanteId } } }.filterValues { it.isNotEmpty() }
            if (moves.isEmpty()) return@forEach
            val shelf = if (planned.isNew) planned.shelf.copy(id = ++shelfId, uid = newUid()).also { shelves += it } else shelves.firstOrNull { it.id == planned.shelf.id } ?: return@forEach
            if (planned.color != null) records = records.withColor(shelf.uid, planned.color, clock)
            moves.forEach { (cell, list) ->
                val position = findPositionForCell(positions, shelf, cell) ?: ShelfPositionEntity(
                    id = ++positionId, shelfId = shelf.id, accessibilityLevel = accessibilityForLevel(shelf, cell.level), coordinate = formatCellCoordinate(cell.level, cell.column, shelf.columnCount), uid = newUid()
                ).also { positions += it }
                list.forEach { b -> books[b.id] = books.getValue(b.id).let { it.copy(posicaoEstanteId = position.id, location = if (clearWritten) "" else it.location) } }
            }
        }
        return now.copy(books = now.books.map { books.getValue(it.id) }, shelves = shelves, shelfPositions = positions, records = records)
    }
}

private fun placedIds(shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>): Set<Int> {
    val ids = shelves.mapTo(HashSet()) { it.id }
    return positions.filter { it.shelfId in ids }.mapTo(HashSet()) { it.id }
}

/** Os livros que o plano pode mexer. */
fun booksInScope(scope: PlanScope, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>): List<BookEntity> {
    if (scope == PlanScope.ALL) return books
    val placed = placedIds(shelves, positions)
    return books.filter { it.posicaoEstanteId !in placed && (scope == PlanScope.WRITTEN || it.location.isBlank()) }
}

/** O convite na tela Estantes: diz quantos livros esperam um lugar. */
fun autoShelvesInvite(shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>): String = when (val waiting = booksInScope(PlanScope.WRITTEN, shelves, positions, books).size) {
    0 -> "Todos os livros têm lugar. Dá para refazer ou imprimir a lista."
    1 -> "1 livro ainda está fora das estantes."
    else -> "$waiting livros ainda estão fora das estantes."
}

/** O gênero com que cada livro entra: o que a pessoa acabou de escolher na conferência ou o do cadastro. */
private fun BookEntity.genreIn(changes: Map<Int, String>) = shelfGenre(changes[id] ?: genre)

/**
 * Os grupos de partida. Um gênero que enche mais de meia estante, ou que já tem estante, fica sozinho; os pequenos dividem
 * uma, cada um começando numa prateleira. Quem não tem gênero fica de fora até a pessoa decidir.
 */
fun suggestGroups(books: List<BookEntity>, changes: Map<Int, String>, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, options: PlanOptions): List<ShelfGroup> {
    val inScope = booksInScope(options.scope, shelves, positions, books); if (inScope.isEmpty()) return emptyList()
    val ids = inScope.mapTo(HashSet()) { it.id }
    val library = Library(shelves, positions, books.filter { it.id !in ids })
    val width = options.widthM * FILL
    class Genre(val name: String, val books: Int, val cells: Int)
    /** Prateleiras cheias uma depois da outra, como o plano faz. */
    fun cells(list: List<BookEntity>): Int {
        var count = 1; var used = 0.0
        list.sortedBy(::shelfOrder).map { it.space() }.forEach { space ->
            if (used > 0 && used + space > width + 1e-9) { count++; used = 0.0 }
            used += space
            while (used > width + 1e-9) { count++; used -= width }
        }
        return count
    }
    val genres = inScope.groupBy { genreKey(it.genreIn(changes)) }.map { (_, list) ->
        val name = list.groupingBy { it.genreIn(changes) }.eachCount().entries.sortedWith(compareBy({ -it.value }, { it.key })).first().key
        Genre(name, list.size, cells(list))
    }.sortedWith(compareBy({ -it.books }, { it.name }))
    val (unnamed, known) = genres.partition { it.name.isEmpty() }
    val (alone, small) = known.partition { it.cells * 2 > options.levels || library.hasShelf(it.name) }
    val shared = mutableListOf<MutableList<Genre>>()
    small.sortedWith(compareBy({ it.name == "Outros" }, { -it.cells }, { -it.books })).forEach { g -> (shared.firstOrNull { b -> b.sumOf { it.cells } + g.cells <= options.levels } ?: mutableListOf<Genre>().also { shared += it }) += g }
    return (alone.map { listOf(it) } + shared).sortedByDescending { g -> g.sumOf { it.books } }.map { g -> ShelfGroup(g.map { it.name }) } + unnamed.map { ShelfGroup(listOf(""), included = false) }
}

/** Os grupos que a pessoa montou, sem os gêneros que saíram do plano e com os que entraram depois. */
fun keepEdits(edited: List<ShelfGroup>, suggested: List<ShelfGroup>): List<ShelfGroup> {
    val present = suggested.flatMapTo(HashSet()) { it.genres }; val known = edited.flatMapTo(HashSet()) { it.genres }
    fun ShelfGroup.only(keep: (String) -> Boolean) = copy(genres = genres.filter(keep)).takeIf { it.genres.isNotEmpty() }
    return edited.mapNotNull { g -> g.only { it in present } } + suggested.mapNotNull { g -> g.only { it !in known } }
}

/** Livros sem gênero ou com o que o celular punha sozinho: a pessoa confere antes de montar. */
fun booksToCheck(books: List<BookEntity>): List<BookEntity> =
    books.filter { shelfGenre(it.genre).let { g -> g.isEmpty() || g == BookGenres.OLD_DEFAULT } }.sortedWith(compareBy({ it.genre.isNotBlank() }, { it.title.normalizeForSearch() }))

/** Distribui os livros dos [groups]. [changes] são os gêneros trocados na conferência, por livro. */
fun planShelves(
    books: List<BookEntity>, changes: Map<Int, String>, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, records: SchoolRecords, groups: List<ShelfGroup>, options: PlanOptions
): ShelfPlan {
    val inScope = booksInScope(options.scope, shelves, positions, books)
    val groupOf = HashMap<String, Int>(); groups.forEachIndexed { i, g -> if (g.included) g.genres.forEach { groupOf[genreKey(it)] = i } }
    val moving = inScope.filter { genreKey(it.genreIn(changes)) in groupOf }
    val ids = moving.mapTo(HashSet()) { it.id }
    val library = Library(shelves, positions, books.filter { it.id !in ids })
    val byGenre = moving.groupBy { genreKey(it.genreIn(changes)) }
    val owner = HashMap<Int, Int>(); val wide = mutableListOf<BookEntity>()
    var newId = 0

    groups.forEachIndexed { index, group ->
        if (!group.included) return@forEachIndexed
        var open: Filling? = null
        /** A próxima estante do grupo: uma vazia que já existe, a não ser que o nome a reserve para outro gênero, ou uma nova. */
        fun another(genre: String): Filling {
            val others = byGenre.keys - genreKey(genre)
            return library.fillings.firstOrNull { f -> options.useEmpty && !f.isNew && !f.inUse && f.shelf.id !in owner && others.none { nameHas(f.plainName, it) } }
                ?: Filling(ShelfEntity(id = --newId, name = group.title, levelCount = options.levels.coerceIn(1, ShelfEntity.MAX_LEVELS), widthM = options.widthM), isNew = true).also { library.fillings += it }
        }
        group.genres.forEach { genre ->
            byGenre[genreKey(genre)].orEmpty().map { it to shelfOrder(it) }.sortedWith(compareBy({ it.second }, { it.first.id })).forEach { (book, order) ->
                val spot = library.find(genre, order, book.space())
                    ?: (open?.takeIf { it.nextFree() != null } ?: another(genre).also { open = it }).let { Spot(it.shelf.id, it.nextFree()!!) }
                library.put(book, genre, order, spot)
                owner.getOrPut(spot.shelf) { index }
                if (book.space() > library.filling(spot.shelf).width) wide += book
            }
        }
    }

    val used = library.fillings.filter { it.placed.isNotEmpty() }
    val colors = groupColors(used, owner, records)
    val names = shelfNames(groups, used.filter { it.isNew }, owner, shelves)
    val filled = library.fillings.filter { it.inUse || it.placed.isNotEmpty() }.mapTo(HashSet()) { it.shelf.id }
    val left = moving.mapNotNullTo(HashSet()) { it.posicaoEstanteId }.let { from -> positions.filter { it.id in from }.mapTo(HashSet()) { it.shelfId } }
    val genreNow = books.associate { it.id to it.genre }
    return ShelfPlan(
        used.map { f -> PlannedShelf(names[f.shelf.id]?.let { f.shelf.copy(name = it) } ?: f.shelf, f.isNew, colors[f.shelf.id], owner.getValue(f.shelf.id), f.placed) }.sortedWith(compareBy({ it.group }, { it.isNew }, { -it.shelf.id })),
        wide, shelves.filter { it.id in left && it.id !in filled }, changes.filter { (id, genre) -> genreNow[id].let { it != null && it != genre } }, options.clearWritten
    )
}

/** Uma cor por grupo para as estantes novas e as vazias que ele adota. As que já estavam em uso, ou que alguém pintou, ficam como estão. */
private fun groupColors(used: List<Filling>, owner: Map<Int, Int>, records: SchoolRecords): Map<Int, ShelfColor> {
    val painted = records.paints.filter { !it.gone }.associate { it.uid to it.color }
    val palette = listOf(ShelfColor.BLUE, ShelfColor.YELLOW, ShelfColor.GREEN, ShelfColor.RED, ShelfColor.WHITE, ShelfColor.GRAY, ShelfColor.WOOD).sortedBy { it in painted.values }
    var next = 0
    return used.groupBy { owner.getValue(it.shelf.id) }.toSortedMap().flatMap { (_, mine) ->
        val bare = mine.filter { it.isNew || !it.inUse && it.shelf.uid.isNotBlank() && it.shelf.uid !in painted }
        if (bare.isEmpty()) return@flatMap emptyList()
        val color = mine.firstNotNullOfOrNull { painted[it.shelf.uid] } ?: palette[next++ % palette.size]
        bare.map { it.shelf.id to color }
    }.toMap()
}

/** "Romance", ou "Romance 1", "Romance 2"… quando são várias ou quando já existe uma. */
private fun shelfNames(groups: List<ShelfGroup>, fresh: List<Filling>, owner: Map<Int, Int>, shelves: List<ShelfEntity>): Map<Int, String> {
    val taken = shelves.map { it.name.trim() }.toMutableList(); val names = HashMap<Int, String>()
    fresh.sortedByDescending { it.shelf.id }.groupBy { owner.getValue(it.shelf.id) }.forEach { (g, list) ->
        val title = groups[g].title
        val last = taken.maxOfOrNull { name ->
            if (name.equals(title, ignoreCase = true)) 1 else NUMBERED.find(name)?.takeIf { it.groupValues[1].equals(title, ignoreCase = true) }?.groupValues?.get(2)?.toInt() ?: 0
        } ?: 0
        list.forEachIndexed { i, f -> names[f.shelf.id] = (if (last == 0 && list.size == 1) title else "$title ${last + i + 1}").also { taken += it } }
    }
    return names
}
