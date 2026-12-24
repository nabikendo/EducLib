package com.example.notice

import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.LoanEntity
import com.example.data.borrowerIn
import com.example.data.isTeacherLoanClass
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Aviso de atraso pronto para enviar. O app só monta o texto e abre o WhatsApp (ou outro app) com ele;
 * quem envia é a pessoa, com um toque. Nada sai do aparelho sozinho.
 * Usado pelo app Android e pelo app de computador, para os dois escreverem o mesmo aviso.
 */

/** Para quem vai o aviso. Professores recebem sempre como leitores. */
enum class NoticeRecipient(val label: String) { READER("Leitor"), GUARDIAN("Responsável") }

/** Quem recebe um aviso, de atraso ou de reserva. Sem cadastro ([borrower] nulo) não há telefone guardado. */
interface NoticeTarget {
    val borrower: BorrowerEntity?
    val name: String
    val isStudent: Boolean
    val phone: String get() = borrower?.phone.orEmpty()
}

/** Os empréstimos atrasados de um leitor, juntos num só aviso. */
data class OverdueGroup(
    override val borrower: BorrowerEntity?,
    override val name: String,
    val loanClass: String,
    val loans: List<LoanEntity>
) : NoticeTarget {
    override val isStudent: Boolean get() = !isTeacherLoanClass(loanClass)
    val books: Int get() = loans.sumOf { it.quantity }
    fun daysLate(now: Long): Int = loans.maxOfOrNull { daysLate(it, now) } ?: 0
}

/** Dias inteiros de atraso, no mínimo 1 quando o prazo já passou. */
fun daysLate(loan: LoanEntity, now: Long): Int =
    if (loan.returnDate != null || now <= loan.dueDate) 0
    else ((now - loan.dueDate) / DAY_MS).toInt().coerceAtLeast(1)

fun LoanEntity.isOverdueAt(now: Long): Boolean = returnDate == null && now > dueDate

private fun groupKey(loan: LoanEntity, borrowers: List<BorrowerEntity>): String =
    loan.borrowerIn(borrowers)?.let { "id:${it.id}" }
        ?: "nome:${loan.borrowerName.trim().lowercase()}|${loan.borrowerClass}"

private fun toGroup(loans: List<LoanEntity>, borrowers: List<BorrowerEntity>): OverdueGroup {
    val first = loans.first()
    val owner = first.borrowerIn(borrowers)
    return OverdueGroup(owner, owner?.name ?: first.borrowerName.trim(), first.borrowerClass, loans.sortedBy { it.dueDate })
}

/**
 * Um grupo por leitor com empréstimo atrasado, do maior atraso para o menor. Registros antigos sem
 * cadastro ficam juntos só quando o nome e a turma batem, como no resto do app.
 */
fun overdueGroups(loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, now: Long): List<OverdueGroup> =
    loans.filter { it.isOverdueAt(now) }
        .groupBy { groupKey(it, borrowers) }
        .values.map { toGroup(it, borrowers) }
        .sortedWith(compareByDescending<OverdueGroup> { it.daysLate(now) }.thenBy { it.name.lowercase() })

/** O aviso do leitor deste empréstimo, com todos os livros atrasados dele, não só este. */
fun overdueGroupFor(loan: LoanEntity, loans: List<LoanEntity>, borrowers: List<BorrowerEntity>, now: Long): OverdueGroup {
    val key = groupKey(loan, borrowers)
    val late = loans.filter { it.isOverdueAt(now) && groupKey(it, borrowers) == key }
    return toGroup(late.ifEmpty { listOf(loan) }, borrowers)
}

private val brDate = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))

fun noticeDate(millis: Long): String = synchronized(brDate) { brDate.format(Date(millis)) }

private fun daysText(days: Int) = if (days == 1) "1 dia" else "$days dias"

private fun bookLine(loan: LoanEntity, now: Long, date: (Long) -> String): String {
    val copies = if (loan.quantity > 1) " (${loan.quantity} exemplares)" else ""
    return "• “${loan.bookTitle.trim()}”$copies: venceu em ${date(loan.dueDate)}, ${daysText(daysLate(loan, now))} de atraso"
}

/** Turma como a pessoa fala: "7º A", sem o "Aluno - " que fica gravado no empréstimo. */
fun classOf(loanClass: String): String = loanClass.substringAfter(" - ", loanClass).trim()

/**
 * Texto do aviso, em português do Brasil e sem emojis, para chegar igual em qualquer aparelho.
 * O responsável só existe para alunos; para professores a mensagem vai sempre ao leitor.
 */
fun overdueNoticeText(
    group: OverdueGroup,
    recipient: NoticeRecipient,
    now: Long,
    date: (Long) -> String = ::noticeDate
): String {
    val toGuardian = recipient == NoticeRecipient.GUARDIAN && group.isStudent
    val single = group.loans.size == 1
    val first = group.loans.first()
    val firstName = group.name.trim().substringBefore(' ')
    val plural = group.books > 1
    val livro = if (plural) "os livros" else "o livro"
    val sb = StringBuilder()
    if (toGuardian) {
        val turma = classOf(group.loanClass).let { if (it.isBlank()) "" else " (turma $it)" }
        sb.append("Olá! Aqui é da biblioteca da escola. ")
        if (single) {
            val copies = if (first.quantity > 1) " (${first.quantity} exemplares)" else ""
            sb.append("${group.name.trim()}$turma está com o livro “${first.bookTitle.trim()}”$copies, ")
            sb.append("que deveria ter sido devolvido em ${date(first.dueDate)}. Já são ${daysText(daysLate(first, now))} de atraso.")
        } else {
            sb.append("${group.name.trim()}$turma está com estes livros atrasados:\n")
            sb.append(group.loans.joinToString("\n") { bookLine(it, now, date) })
        }
        sb.append("\n\nVocê pode ajudar a lembrar de devolver $livro na biblioteca? ")
    } else {
        sb.append(if (firstName.isBlank()) "Olá! " else "Olá, $firstName! ").append("Aqui é da biblioteca da escola. ")
        if (single) {
            val copies = if (first.quantity > 1) " (${first.quantity} exemplares)" else ""
            sb.append("O livro “${first.bookTitle.trim()}”$copies deveria ter sido devolvido em ${date(first.dueDate)}. ")
            sb.append("Já são ${daysText(daysLate(first, now))} de atraso.")
        } else {
            sb.append("Estes livros estão com a devolução atrasada:\n")
            sb.append(group.loans.joinToString("\n") { bookLine(it, now, date) })
        }
        sb.append("\n\nPor favor, devolva $livro na biblioteca assim que puder. ")
    }
    sb.append("Cada dia de atraso vira um dia sem novos empréstimos. Obrigado!")
    return sb.toString()
}

/**
 * O número digitado vai para o cadastro só quando a mensagem é para o próprio leitor. O número do
 * responsável não substitui o do aluno.
 */
fun savesPhoneToCadastro(target: NoticeTarget, recipient: NoticeRecipient): Boolean =
    target.borrower != null && (recipient == NoticeRecipient.READER || !target.isStudent)

/** Por que o número não serve, ou nulo se serve (ou se está vazio, e aí a pessoa escolhe o contato). */
fun phoneProblem(raw: String): String? =
    if (raw.isBlank() || whatsAppNumber(raw) != null) null
    else "Confira o número com o DDD, por exemplo (63) 98888-7777."

/**
 * Número no formato do WhatsApp: 55 + DDD + número. Aceita máscara, +55, 0 + DDD e o código de
 * operadora (0 + 2 dígitos). Com "+" na frente vale qualquer país. Nulo quando falta o DDD.
 */
fun whatsAppNumber(raw: String): String? {
    val trimmed = raw.trim()
    val digits = trimmed.filter { it.isDigit() }
    if (trimmed.startsWith("+")) return digits.takeIf { it.length in 8..15 }
    var d = digits.trimStart('0')
    if (digits.startsWith("0") && (d.length == 12 || d.length == 13) && !d.startsWith("55")) d = d.drop(2)
    return when {
        d.length == 10 || d.length == 11 -> "55$d"
        (d.length == 12 || d.length == 13) && d.startsWith("55") -> d
        else -> null
    }
}

/**
 * Link que abre a conversa no WhatsApp com o texto já escrito. Sem número, o WhatsApp pede para
 * escolher o contato. O link só é aberto quando a pessoa toca no botão.
 */
fun whatsAppLink(number: String?, text: String): String {
    val encoded = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
    return if (number == null) "https://api.whatsapp.com/send?text=$encoded"
    else "https://api.whatsapp.com/send?phone=$number&text=$encoded"
}
