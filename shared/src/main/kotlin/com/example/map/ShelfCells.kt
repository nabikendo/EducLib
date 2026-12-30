package com.example.map

import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity

/**
 * Lógica da aba Estantes: cada estante é uma grade de prateleiras (de baixo para cima) por colunas
 * (da esquerda para a direita, olhando de frente). Um livro fica numa célula por meio de uma
 * [ShelfPositionEntity] cujo texto segue [formatCellCoordinate], o mesmo que o mapa 3D lê.
 */

/** Célula de uma estante. Prateleira 1 é a de baixo; coluna 1 é a da esquerda. */
data class ShelfCell(val level: Int, val column: Int)

/**
 * Em que célula da grade uma posição cai. Posições antigas sem coluna ficam na coluna 1.
 * Devolve null para posições de texto livre sem prateleira ("Canto da janela").
 */
fun cellOf(position: ShelfPositionEntity): ShelfCell? {
    val parsed = parseCellCoordinate(position.coordinate)
    val level = parsed.level ?: return null
    return ShelfCell(level, parsed.column ?: 1)
}

/** Texto curto da célula para a tela: "Prateleira 3" ou "Prateleira 3 · Coluna 2". */
fun describeShelfCell(cell: ShelfCell, columnCount: Int): String =
    if (columnCount > 1) "Prateleira ${cell.level} · Coluna ${cell.column}" else "Prateleira ${cell.level}"

/**
 * Quão fácil é alcançar a prateleira, pela altura do meio dela: 3 = altura dos olhos
 * (de 1,0 m a 1,6 m), 2 = cintura ou um pouco acima, 1 = perto do chão ou do alto.
 */
fun accessibilityForLevel(shelf: ShelfEntity, level: Int): Int {
    val levels = shelf.levelCount.coerceAtLeast(1)
    val height = if (shelf.heightM.isFinite() && shelf.heightM > 0) shelf.heightM else ShelfEntity.DEFAULT_HEIGHT_M
    val middle = (level.coerceIn(1, levels) - 0.5) * height / levels
    return when {
        middle in 1.0..1.6 -> 3
        middle in 0.6..1.9 -> 2
        else -> 1
    }
}

/** Nome da faixa de altura para a tela. */
fun accessibilityLabel(level: Int): String = when (level) {
    3 -> "altura dos olhos"
    2 -> "fácil de alcançar"
    else -> "difícil de alcançar"
}

/** Posição já cadastrada que corresponde à célula, se houver. */
fun findPositionForCell(
    positions: List<ShelfPositionEntity>,
    shelf: ShelfEntity,
    cell: ShelfCell
): ShelfPositionEntity? = positions
    .filter { it.shelfId == shelf.id }
    .firstOrNull { cellOf(it) == cell }

/** Onde o livro foi colocado nas estantes cadastradas: "Literatura · Prateleira 3". null se ele não tem lugar marcado. */
fun shelfPlaceText(book: BookEntity, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>): String? {
    val position = book.posicaoEstanteId?.let { id -> positions.firstOrNull { it.id == id } } ?: return null
    val shelf = shelves.firstOrNull { it.id == position.shelfId } ?: return null
    return "${shelf.name} · ${cellOf(position)?.let { describeShelfCell(it, shelf.columnCount) } ?: position.coordinate}"
}

/** O lugar na estante e o texto livre, o que houver. "Sem lugar marcado" quando não há nenhum dos dois. */
fun bookPlaceText(book: BookEntity, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>): String =
    listOfNotNull(shelfPlaceText(book, shelves, positions), book.location.trim().ifEmpty { null }).distinct().joinToString(" · ").ifEmpty { "Sem lugar marcado" }

/** Livros de cada célula de uma estante, e os de posições que não viram célula. */
data class ShelfContents(
    val byCell: Map<ShelfCell, List<BookEntity>>,
    val elsewhere: List<Pair<ShelfPositionEntity, List<BookEntity>>>
) {
    val bookCount: Int get() = byCell.values.sumOf { it.size } + elsewhere.sumOf { it.second.size }
}

fun shelfContents(
    shelf: ShelfEntity,
    positions: List<ShelfPositionEntity>,
    books: List<BookEntity>
): ShelfContents {
    val shelfPositions = positions.filter { it.shelfId == shelf.id }
    val booksByPosition = books.filter { it.posicaoEstanteId != null }.groupBy { it.posicaoEstanteId }
    val byCell = mutableMapOf<ShelfCell, MutableList<BookEntity>>()
    val elsewhere = mutableListOf<Pair<ShelfPositionEntity, List<BookEntity>>>()
    shelfPositions.forEach { position ->
        val here = booksByPosition[position.id].orEmpty()
        val cell = cellOf(position)
        if (cell != null) {
            if (here.isNotEmpty()) byCell.getOrPut(cell) { mutableListOf() }.addAll(here)
        } else if (here.isNotEmpty()) {
            elsewhere += position to here
        }
    }
    return ShelfContents(
        byCell = byCell.mapValues { (_, list) -> list.sortedBy { it.title.lowercase() } },
        elsewhere = elsewhere
    )
}

/** Sugestão de arrumação: um livro muito emprestado que está longe da altura dos olhos. */
data class ShelfMoveSuggestion(
    val book: BookEntity,
    val from: ShelfCell,
    val to: ShelfCell
)

/**
 * Sugere levar para a altura dos olhos os livros que mais saem e hoje estão em prateleiras difíceis
 * de alcançar. Só considera livros com pelo menos [minLoans] empréstimos, para não sugerir mudanças
 * sem base. O destino é a célula na altura dos olhos com menos livros, na mesma coluna se der.
 */
fun eyeLevelSuggestions(
    shelf: ShelfEntity,
    contents: ShelfContents,
    minLoans: Int = 3,
    max: Int = 3
): List<ShelfMoveSuggestion> {
    val eyeLevels = (1..shelf.levelCount).filter { accessibilityForLevel(shelf, it) == 3 }
    if (eyeLevels.isEmpty()) return emptyList()
    val load = contents.byCell.mapValues { it.value.size }.toMutableMap()
    val candidates = contents.byCell
        .flatMap { (cell, books) -> books.map { cell to it } }
        .filter { (cell, book) -> book.useFrequency >= minLoans && accessibilityForLevel(shelf, cell.level) == 1 }
        .sortedByDescending { it.second.useFrequency }
        .take(max)
    return candidates.map { (from, book) ->
        val columns = (1..shelf.columnCount.coerceAtLeast(1))
        val target = eyeLevels.flatMap { level -> columns.map { ShelfCell(level, it) } }
            .minWith(compareBy<ShelfCell>({ load[it] ?: 0 }, { if (it.column == from.column) 0 else 1 }, { it.level }, { it.column }))
        load[target] = (load[target] ?: 0) + 1
        ShelfMoveSuggestion(book, from, target)
    }
}
