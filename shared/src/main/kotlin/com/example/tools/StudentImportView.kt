package com.example.tools

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BorrowerEntity
import com.example.data.ColumnMapping
import com.example.data.ImportStatus
import com.example.data.PlannedStudent
import com.example.data.STUDENT_IMPORT_RULE
import com.example.data.SheetData
import com.example.data.StudentField
import com.example.data.StudentImport
import com.example.data.StudentImportPlan
import com.example.ui.theme.*

/** O que a pessoa escolheu na conferência. A prévia é refeita a cada escolha. */
@Stable
class StudentImportState(val sheets: List<SheetData>, existing: List<BorrowerEntity>) {
    var sheetIndex by mutableStateOf(0)
        private set
    var mapping by mutableStateOf(StudentImport.guessMapping(sheets.first()))
    var defaultClass by mutableStateOf("")
    internal var existing by mutableStateOf(existing)

    val sheet: SheetData get() = sheets[sheetIndex]
    val plan: StudentImportPlan by derivedStateOf { StudentImport.plan(sheet, mapping, this.existing, defaultClass) }

    fun chooseSheet(index: Int) {
        sheetIndex = index
        mapping = StudentImport.guessMapping(sheets[index])
    }
}

@Composable
fun rememberStudentImportState(sheets: List<SheetData>, existing: List<BorrowerEntity>): StudentImportState {
    val state = remember(sheets) { StudentImportState(sheets, existing) }
    SideEffect { state.existing = existing }
    return state
}

/** Texto do botão que grava; null quando não há ninguém para cadastrar. */
fun StudentImportPlan.confirmLabel(): String? = when (val n = newOnes.size) {
    0 -> null
    1 -> "Cadastrar 1 aluno"
    else -> "Cadastrar $n alunos"
}

/**
 * Conferência da importação: aba, linha de títulos, coluna de cada campo e a prévia do que entra.
 * Vai dentro do diálogo de cada plataforma, que põe os botões de cancelar e cadastrar.
 */
@Composable
fun StudentImportForm(state: StudentImportState, modifier: Modifier = Modifier) {
    val sheet = state.sheet
    val mapping = state.mapping
    val plan = state.plan
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (state.sheets.size > 1) {
            Picker("Aba", state.sheets.map { it.name }, state.sheetIndex, tag = "import_sheet") { state.chooseSheet(it!!) }
        }
        val headerOptions = sheet.rows.take(15).mapIndexed { i, row -> "Linha ${row.number}: " + row.cells.filter { it.isNotBlank() }.take(3).joinToString(" · ").ifBlank { "(vazia)" } }
        Picker("Títulos das colunas", headerOptions, mapping.headerRow, noneLabel = "Sem títulos (dados desde a 1ª linha)", tag = "import_header") {
            state.mapping = ColumnMapping(it, if (it == null) mapping.columns else StudentImport.mapHeaders(sheet.rows[it].cells))
        }

        Text("Colunas", style = MaterialTheme.typography.titleMedium, color = LibraryInk, modifier = Modifier.semantics { heading() })
        val columnOptions = (0 until sheet.columnCount).map { columnLabel(sheet, mapping, it) }
        StudentField.entries.forEach { field ->
            Picker(
                field.label + if (field == StudentField.NAME) "" else " (opcional)",
                columnOptions, mapping.column(field), noneLabel = "Não usar", tag = "import_column_${field.name.lowercase()}"
            ) { state.mapping = mapping.with(field, it) }
        }
        OutlinedTextField(
            state.defaultClass, { state.defaultClass = it }, singleLine = true,
            label = { Text(if (mapping.column(StudentField.CLASS) == null) "Turma de todos" else "Turma para quem estiver sem") },
            supportingText = { Text("Útil quando a planilha é de uma turma só e não tem a coluna Turma.") },
            modifier = Modifier.fillMaxWidth().testTag("import_default_class")
        )

        Text("Prévia", style = MaterialTheme.typography.titleMedium, color = LibraryInk, modifier = Modifier.semantics { heading() })
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.testTag("import_summary")) {
            plan.summaryLines().forEach { Text(it, color = LibraryInk) }
        }
        Text(STUDENT_IMPORT_RULE, style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
        val shown = plan.rows.take(PREVIEW_ROWS)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.forEach { PreviewRow(it) }
            if (plan.rows.size > shown.size) Text("e mais ${plan.rows.size - shown.size} linhas", color = LibraryMuted)
        }
    }
}

private const val PREVIEW_ROWS = 40

@Composable
private fun PreviewRow(p: PlannedStudent) {
    val (label, color) = when (p.status) {
        ImportStatus.NEW -> "Novo" to StatusAvailableGreenText
        ImportStatus.ALREADY_REGISTERED -> "Já cadastrado: ${p.matchedWith}" to LibraryMuted
        ImportStatus.REPEATED_IN_FILE -> "Repetido da ${p.matchedWith}" to LibraryMuted
        ImportStatus.MISSING_NAME -> "Sem nome: fica de fora" to StatusOverdueRedText
        ImportStatus.MISSING_CLASS -> "Sem turma: fica de fora" to StatusOverdueRedText
    }
    Column(Modifier.fillMaxWidth()) {
        Text(
            "${p.line}. " + p.name.ifBlank { "(sem nome)" },
            fontWeight = if (p.status == ImportStatus.NEW) FontWeight.SemiBold else FontWeight.Normal, color = LibraryInk,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        val details = listOf(p.classRoom, p.enrollment.takeIf { it.isNotBlank() }?.let { "matrícula $it" }.orEmpty(), p.phone).filter { it.isNotBlank() }.joinToString(" · ")
        if (details.isNotBlank()) Text(details, style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** "Coluna B: Nome do Aluno", ou com um exemplo quando não há títulos. */
private fun columnLabel(sheet: SheetData, mapping: ColumnMapping, index: Int): String {
    val letter = columnLetter(index)
    val title = mapping.headerRow?.let { sheet.rows[it].cell(index) }.orEmpty()
    if (title.isNotBlank()) return "Coluna $letter: $title"
    val sample = sheet.rows.drop((mapping.headerRow ?: -1) + 1).firstOrNull { it.cell(index).isNotBlank() }?.cell(index)
    return if (sample != null) "Coluna $letter (ex.: ${sample.take(24)})" else "Coluna $letter"
}

private fun columnLetter(index: Int): String {
    var n = index + 1
    val sb = StringBuilder()
    while (n > 0) { val r = (n - 1) % 26; sb.insert(0, 'A' + r); n = (n - 1) / 26 }
    return sb.toString()
}

/** Lista de escolha que funciona igual no celular e no computador. [onSelect] recebe null em [noneLabel]. */
@Composable
private fun Picker(label: String, options: List<String>, selected: Int?, noneLabel: String? = null, tag: String, onSelect: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = LibraryMuted)
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)) {
                Text(
                    selected?.let { options.getOrNull(it) } ?: noneLabel.orEmpty(),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Text("▾", modifier = Modifier.padding(start = 8.dp).align(Alignment.CenterVertically))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                if (noneLabel != null) DropdownMenuItem(text = { Text(noneLabel) }, onClick = { open = false; onSelect(null) })
                options.forEachIndexed { i, option ->
                    DropdownMenuItem(text = { Text(option, maxLines = 2, overflow = TextOverflow.Ellipsis) }, onClick = { open = false; onSelect(i) })
                }
            }
        }
    }
}
