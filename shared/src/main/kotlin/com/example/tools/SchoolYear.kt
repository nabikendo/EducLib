package com.example.tools

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.ReservationEntity
import com.example.data.isOf
import java.util.Calendar
import java.util.TimeZone

/** Nome que fica no histórico no lugar do de quem saiu da escola. */
const val FORMER_READER = "Ex-aluno"

/** Código de turma do ensino médio no SGE: "13.02" é a turma 02 da 1ª série, "33.02" a da 3ª. */
private val HIGH_SCHOOL_CODE = Regex("(?<!\\d)([123])3(?=\\.\\d)")
private val LAST_GRADE = Regex("(?<!\\d)3\\s*ª\\s*s[ée]rie", RegexOption.IGNORE_CASE)

/**
 * "8º A" vira "9º A", e "13.02" vira "23.02". Nulo quer dizer que a turma se forma (3ª série do ensino médio). Sem
 * número, fica como está. É só uma proposta: cada linha pode ser mudada.
 */
fun nextClass(room: String): String? {
    HIGH_SCHOOL_CODE.find(room)?.let { m ->
        val grade = m.groupValues[1].toInt()
        return if (grade == 3) null else room.replaceRange(m.range, "${grade + 1}3")
    }
    if (LAST_GRADE.containsMatchIn(room)) return null
    return Regex("\\d+").find(room)?.let { m -> room.replaceRange(m.range, (m.value.toInt() + 1).toString()) } ?: room
}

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

/** Os alunos que saem com [moves] e têm o que guardar: o histórico deles perde o nome na virada. */
fun leaversHistories(
    moves: List<ClassMove>, borrowers: List<BorrowerEntity>, loans: List<LoanEntity>, books: List<BookEntity>, zone: TimeZone = TimeZone.getDefault()
): List<ReaderHistory> = buildReadingHistories(turnYear(moves.filter { it.to == null }, borrowers, loans, emptyList()).left, loans, borrowers, books, zone)

fun leaversPdfName(now: Long, zone: TimeZone = TimeZone.getDefault()): String =
    "educlib-historico-de-quem-sai-${Calendar.getInstance(zone).apply { timeInMillis = now }.get(Calendar.YEAR)}.pdf"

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
