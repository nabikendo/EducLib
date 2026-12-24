package com.example.tools

import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.borrowerIn
import com.example.data.daysLate
import com.example.data.isTeacherLoanClass
import com.example.pdf.ReportDocument
import com.example.ui.normalizeForSearch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/*
 * Painel do professor: o que os alunos das turmas dele estão lendo agora e quem está com atraso. Só isso.
 * Matrícula, telefone, bloqueio e livros já devolvidos não entram, nem na tela nem no PDF.
 */

/** Um livro que está com um aluno. [daysLate] é 0 dentro do prazo. */
data class PanelLoan(val loanId: Int, val student: String, val title: String, val copies: Int, val due: Long, val daysLate: Long)

/** [readers] são os alunos com livro agora, contados pelo cadastro: dois com o mesmo nome são dois. */
class PanelClass(val name: String, val students: Int, val readers: Int, val loans: List<PanelLoan>) {
    /** O maior atraso primeiro. */
    val late: List<PanelLoan> = loans.filter { it.daysLate > 0 }.sortedWith(compareByDescending<PanelLoan> { it.daysLate }.thenBy { it.student.normalizeForSearch() })
    val onTime: List<PanelLoan> = loans.filter { it.daysLate == 0L }.sortedWith(compareBy({ it.student.normalizeForSearch() }, { it.due }))
}

/** [unknown] são os pedaços do campo Turmas que não batem com a turma de nenhum aluno. */
class TeacherPanel(val classes: List<PanelClass>, val unknown: List<String>)

// ------------------------------------------------------------------ Turmas do professor

private val ORDINAL = Regex("[ºª°]")
private val ROOM_WORDS = Regex("\\b(turmas?|anos?|series?)\\b")
private val SEPARATORS = Regex("[,;|\\n]|\\s+e\\s+")
private val GRADE = Regex("\\d{1,2}")
private val GRADE_RANGE = Regex("(\\d{1,2})(?:ao|a|ate|-|–)(\\d{1,2})")

/** "8º A", "8ºa" e "8º ano A" são a mesma turma. */
internal fun roomKey(room: String): String =
    room.normalizeForSearch().replace(ORDINAL, " ").replace(ROOM_WORDS, " ").replace(Regex("\\s+"), "")

private fun gradeOf(key: String): Int? = Regex("^\\d+").find(key)?.value?.toIntOrNull()

/**
 * As turmas de [text], o campo Turmas do cadastro do professor, que é livre: "8º A, 8º B", "8º A, B e C",
 * "13.01/13.02", "6º ao 9º ano" ou "Todas". Só devolve turmas de [keys], as que têm aluno; o que não bate
 * com nenhuma volta em separado, para a tela dizer, em vez de mostrar uma turma parecida.
 */
internal fun matchRooms(text: String, keys: Set<String>): Pair<Set<String>, List<String>> {
    val found = linkedSetOf<String>()
    val unknown = mutableListOf<String>()
    var previous = ""
    fun match(part: String): Set<String> {
        val key = roomKey(part)
        if (key in keys) return setOf(key)
        if (key == "todas" || key == "todasas") return keys
        GRADE_RANGE.matchEntire(key)?.let { m ->
            val grades = m.groupValues[1].toInt()..m.groupValues[2].toInt()
            return keys.filterTo(linkedSetOf()) { gradeOf(it) in grades }
        }
        // "8º ano" sozinho são todas as do 8º. Um número depois de outra turma ("13.01, 02") é o fim dela.
        val tail = if (previous.length > key.length && (key.length >= 2 || key.none { it.isDigit() })) previous.dropLast(key.length) + key else ""
        if (key.isNotEmpty() && tail in keys) return setOf(tail)
        if (GRADE.matches(key)) return keys.filterTo(linkedSetOf()) { gradeOf(it) == key.toInt() }
        return emptySet()
    }
    fun take(part: String): Boolean {
        val rooms = match(part)
        rooms.singleOrNull()?.let { previous = it }
        return found.addAll(rooms) || rooms.isNotEmpty()
    }
    if (roomKey(text) in keys) return setOf(roomKey(text)) to emptyList()
    text.split(SEPARATORS).map { it.trim() }.filter { roomKey(it).isNotEmpty() }.forEach { part ->
        // A barra pode fazer parte do nome da turma ("8/A"), então só separa quando o nome inteiro não existe.
        if (!take(part)) {
            val pieces = part.split('/').map { it.trim() }.filter { it.isNotEmpty() }
            if (pieces.size > 1) pieces.forEach { if (!take(it)) unknown += it } else unknown += part
        }
    }
    return found to unknown.distinct()
}

// ------------------------------------------------------------------ Painel

/** [loans] e [borrowers] são as listas inteiras, sem o filtro da busca. */
fun buildTeacherPanel(teacher: BorrowerEntity, loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, now: Long): TeacherPanel {
    class Open(val loan: LoanEntity, val owner: BorrowerEntity?, val room: String)
    // Um empréstimo antigo, sem cadastro certo, ainda diz a turma de quando foi feito.
    val open = loans.filter { it.returnDate == null }.mapNotNull { l ->
        val owner = l.borrowerIn(borrowers)
        when {
            owner != null -> if (owner.type == "Aluno") Open(l, owner, owner.classRoom.trim()) else null
            isTeacherLoanClass(l.borrowerClass) -> null
            else -> Open(l, null, l.borrowerClass.roomOfLabel())
        }
    }
    val students = borrowers.filter { it.type == "Aluno" && it.classRoom.isNotBlank() }.groupBy { roomKey(it.classRoom) }
    val byRoom = open.filter { it.room.isNotBlank() && it.room != NO_CLASS }.groupBy { roomKey(it.room) }
    val keys = (students.keys + byRoom.keys).filterTo(linkedSetOf()) { it.isNotEmpty() }
    val (mine, unknown) = matchRooms(teacher.classRoom, keys)
    val classes = mine.map { key ->
        val items = byRoom[key].orEmpty()
        PanelClass(
            students[key]?.let(::usualSpelling) ?: items.first().room, students[key]?.size ?: 0,
            items.distinctBy { it.owner?.id?.toString() ?: (it.loan.borrowerName + "|" + it.loan.borrowerClass) }.size,
            items.map { o -> PanelLoan(o.loan.id, o.owner?.name ?: o.loan.borrowerName, o.loan.bookTitle, o.loan.quantity, o.loan.dueDate, o.loan.daysLate(now)) }
        )
    }.sortedWith(compareBy({ gradeOf(roomKey(it.name)) ?: Int.MAX_VALUE }, { roomKey(it.name) }))
    return TeacherPanel(classes, unknown)
}

/** O jeito mais comum de escrever a turma nos cadastros dela. */
private fun usualSpelling(students: List<BorrowerEntity>): String =
    students.groupingBy { it.classRoom.trim() }.eachCount().maxBy { it.value }.key

fun lateLabel(days: Long): String = if (days == 1L) "1 dia de atraso" else "$days dias de atraso"

/** "5 de 32 alunos com livro · 2 livros com atraso" */
fun PanelClass.summary(): String = listOfNotNull(
    when {
        readers == 0 -> "Ninguém está com livro agora"
        students == 0 -> if (readers == 1) "1 aluno com livro" else "$readers alunos com livro"
        else -> "$readers de $students ${if (students == 1) "aluno" else "alunos"} com livro"
    },
    late.size.takeIf { it > 0 }?.let { if (it == 1) "1 livro com atraso" else "$it livros com atraso" }
).joinToString(" · ")

internal fun PanelLoan.titleLabel() = if (copies > 1) "$title ($copies exemplares)" else title

/** PDF com as turmas de [classes], para entregar ao professor. Leva só o que a tela mostra. */
fun teacherPanelPdf(teacher: BorrowerEntity, classes: List<PanelClass>, now: Long, zone: TimeZone = TimeZone.getDefault()): ByteArray {
    val ptBr = Locale.forLanguageTag("pt-BR")
    val date = SimpleDateFormat("dd/MM/yyyy", ptBr).apply { timeZone = zone }
    val stamp = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", ptBr).apply { timeZone = zone }
    val doc = ReportDocument(
        "Painel do professor",
        listOf(teacher.name.trim(), classes.joinToString(", ") { it.name }).filter { it.isNotEmpty() }.joinToString(" · "),
        "EducLib · situação em ${stamp.format(Date(now))}",
        running = "Painel do professor · ${teacher.name.trim()}"
    )
    classes.forEach { c ->
        doc.heading("Turma ${c.name}")
        doc.paragraph(c.summary() + ".")
        if (c.loans.isNotEmpty()) doc.table(
            listOf(
                ReportDocument.Column("Aluno", 2.8f), ReportDocument.Column("Livro", 3.6f),
                ReportDocument.Column("Devolver até", 1.3f, true), ReportDocument.Column("Atraso", 1f, true)
            ),
            (c.late + c.onTime).map { l -> listOf(l.student, l.titleLabel(), date.format(Date(l.due)), if (l.daysLate == 0L) "–" else if (l.daysLate == 1L) "1 dia" else "${l.daysLate} dias") }
        )
    }
    doc.paragraph("Mostra os livros que estavam com os alunos na data do rodapé. Dados de alunos: guarde e envie este arquivo só para quem precisa dele.")
    return doc.build()
}

fun teacherPanelFileName(teacher: BorrowerEntity, room: String?): String =
    "educlib-painel-${fileSlug(teacher.name, "professor")}${room?.let { "-" + fileSlug(it, "turma") }.orEmpty()}.pdf"
