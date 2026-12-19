package com.example.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone

/**
 * Relatório CSV de empréstimos em atraso (item "Relatórios de atraso" do plano).
 *
 * Regras iguais às de [LoanEntity.calculatedIsOverdue]: empréstimo sem devolução cujo vencimento
 * já passou. Usa ";" como separador, porque é o padrão do Excel em português, e BOM UTF-8 para
 * que acentos apareçam certos ao abrir o arquivo.
 */
object LoanReport {
    const val HEADER = "Livro;Autor;Leitor;Turma;Quantidade;Data do empréstimo;Vencimento;Dias de atraso"

    fun overdueLoansCsv(
        loans: List<LoanEntity>,
        now: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val dateFormat = SimpleDateFormat("dd/MM/yyyy", java.util.Locale("pt", "BR")).apply { this.timeZone = timeZone }
        val rows = loans
            .filter { it.returnDate == null && now > it.dueDate }
            .sortedBy { it.dueDate }
            .map { loan ->
                val overdueDays = (now - loan.dueDate) / DAY_MS
                listOf(
                    loan.bookTitle,
                    loan.bookAuthor,
                    loan.borrowerName,
                    loan.borrowerClass,
                    loan.quantity.toString(),
                    dateFormat.format(Date(loan.loanDate)),
                    dateFormat.format(Date(loan.dueDate)),
                    overdueDays.toString(),
                ).joinToString(";") { csvCell(it) }
            }
        return "\uFEFF" + (listOf(HEADER) + rows).joinToString("\r\n") + "\r\n"
    }

    /**
     * Escapa um campo para CSV. Campos com ";", aspas ou quebra de linha vão entre aspas.
     * Campos que começam com =, +, - ou @ ganham um apóstrofo, para o Excel não executá-los como fórmula.
     */
    internal fun csvCell(value: String): String {
        val safe = if (value.firstOrNull() in FORMULA_PREFIXES) "'$value" else value
        val needsQuotes = safe.any { it == ';' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    private val FORMULA_PREFIXES = setOf('=', '+', '-', '@')
}
