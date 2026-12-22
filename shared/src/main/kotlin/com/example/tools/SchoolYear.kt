package com.example.tools

import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.ReservationEntity
import com.example.data.isOf

/** Nome que fica no histórico no lugar do de quem saiu da escola. */
const val FORMER_READER = "Ex-aluno"

/** "8º A" vira "9º A". Sem número, a turma fica como está. É só uma proposta: cada linha pode ser mudada. */
fun nextClass(room: String): String = Regex("\\d+").find(room)?.let { m -> room.replaceRange(m.range, (m.value.toInt() + 1).toString()) } ?: room

/** Destino de uma turma. [to] nulo quer dizer que os alunos saem da escola. */
data class ClassMove(val from: String, val students: Int, val to: String?)

fun proposeMoves(borrowers: List<BorrowerEntity>): List<ClassMove> =
    borrowers.filter { it.type == "Aluno" && it.classRoom.isNotBlank() }.groupBy { it.classRoom.trim() }
        .map { (room, all) -> ClassMove(room, all.size, nextClass(room)) }
        .sortedWith(compareBy({ Regex("\\d+").find(it.from)?.value?.toIntOrNull() ?: Int.MAX_VALUE }, { it.from.lowercase() }))

class NewYear(
    val borrowers: List<BorrowerEntity>, val loans: List<LoanEntity>, val reservations: List<ReservationEntity>,
    val moved: Int, val left: List<BorrowerEntity>, val kept: List<BorrowerEntity>
)

/**
 * Passa todas as turmas de uma vez, a partir da turma antiga de cada aluno. Quem sai tem o cadastro
 * apagado e o nome tirado do histórico; quem ainda está com livro fica, para não se perder a cobrança.
 */
fun turnYear(moves: List<ClassMove>, borrowers: List<BorrowerEntity>, loans: List<LoanEntity>, reservations: List<ReservationEntity>): NewYear {
    val plan = moves.associateBy { it.from }
    val students = borrowers.filter { it.type == "Aluno" }
    val leaving = students.filter { b -> plan[b.classRoom.trim()]?.let { it.to == null } == true }
    val (kept, left) = leaving.partition { b -> loans.any { it.returnDate == null && it.isOf(b) } }
    val gone = left.map { it.id }.toSet()
    var moved = 0
    val next = borrowers.filter { it.id !in gone }.map { b ->
        val to = if (b.type == "Aluno") plan[b.classRoom.trim()]?.to?.trim() else null
        if (to.isNullOrEmpty() || to == b.classRoom) b else { moved++; b.copy(classRoom = to) }
    }
    return NewYear(
        next,
        loans.map { l -> if (left.any { l.isOf(it) }) l.copy(borrowerName = FORMER_READER, borrowerId = null) else l },
        reservations.filter { r -> left.none { r.isOf(it) } },
        moved, left, kept
    )
}
