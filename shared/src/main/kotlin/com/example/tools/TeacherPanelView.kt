package com.example.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * O que as turmas de [teacher] estão lendo agora e quem está com atraso, com o PDF para entregar a ele.
 * [loans] e [borrowers] são a lista inteira, sem o filtro da busca. O PDF só é criado quando a pessoa pede;
 * [onExportPdf] recebe o nome e os bytes, e quem chama deixa ela escolher onde salvar ou com quem compartilhar.
 */
@Composable
fun TeacherPanelView(
    teacher: BorrowerEntity, loans: List<LoanEntity>, borrowers: List<BorrowerEntity>,
    onExportPdf: (String, ByteArray) -> Unit, modifier: Modifier = Modifier, records: SchoolRecords = SchoolRecords.NONE
) {
    val panel = remember(teacher, loans, borrowers) { buildTeacherPanel(teacher, loans, borrowers, System.currentTimeMillis()) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    // Devolver o último livro ou editar a turma pode tirar a escolhida da lista.
    val room = chosen?.takeIf { c -> panel.classes.any { it.name == c } }
    val shown = if (room == null) panel.classes else panel.classes.filter { it.name == room }
    val date = remember { SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (teacher.classRoom.isBlank()) {
            Text("Este professor não tem turmas no cadastro. Edite o cadastro e escreva as turmas separadas por vírgula, como “8º A, 8º B”.", style = MaterialTheme.typography.bodyLarge, color = LibraryMuted)
            return@Column
        }
        if (panel.unknown.isNotEmpty()) Text(
            "Nenhum aluno cadastrado em: ${panel.unknown.joinToString(", ")}. Confira se a turma está escrita igual no cadastro do professor e no dos alunos.",
            style = MaterialTheme.typography.bodyMedium, color = StatusOverdueRedText, modifier = Modifier.testTag("painel_turma_sem_aluno")
        )
        if (panel.classes.isEmpty()) return@Column
        if (panel.classes.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(room == null, { chosen = null }, label = { Text("Todas") })
            panel.classes.forEach { c -> FilterChip(room == c.name, { chosen = c.name }, label = { Text(c.name) }, modifier = Modifier.testTag("painel_${c.name}")) }
        }
        shown.forEach { c ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.padding(start = 4.dp)) {
                    Text("Turma ${c.name}", style = MaterialTheme.typography.titleMedium, color = LibraryInk, modifier = Modifier.semantics { heading() })
                    Text(c.summary(), style = MaterialTheme.typography.bodyMedium, color = LibraryMuted)
                }
                val goal = remember(c.name, loans, borrowers, records) { yearOf(System.currentTimeMillis()).let { it to goalProgress(c.name, it, loans, borrowers, records) } }
                if (goal.second.goal != null) Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp).semantics(mergeDescendants = true) {}.testTag("meta_painel_${c.name}")) {
                    Text("Meta de leitura de ${goal.first}", style = MaterialTheme.typography.titleSmall, color = LibraryInk)
                    GoalBar(goal.second)
                }
                if (c.late.isNotEmpty()) PanelList("Com atraso", c.late, late = true) { lateLabel(it.daysLate) }
                if (c.onTime.isNotEmpty()) PanelList("Lendo agora", c.onTime, late = false) { "até ${date.format(Date(it.due))}" }
            }
        }
        Button(
            enabled = !busy,
            onClick = {
                busy = true; failed = false
                scope.launch {
                    // Refaz a conta: a janela pode ter ficado aberta de um dia para o outro.
                    val result = runCatching {
                        withContext(Dispatchers.Default) {
                            val now = System.currentTimeMillis()
                            teacherPanelPdf(teacher, buildTeacherPanel(teacher, loans, borrowers, now).classes.filter { room == null || it.name == room }, now)
                        }
                    }
                    busy = false
                    result.onSuccess { onExportPdf(teacherPanelFileName(teacher, room), it) }.onFailure { if (it is CancellationException) throw it; failed = true }
                }
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("painel_pdf")
        ) { Text(if (busy) "Gerando…" else if (room == null) "Gerar PDF" else "Gerar PDF da turma $room") }
        if (failed) Text("Não foi possível gerar o PDF.", style = MaterialTheme.typography.bodyMedium, color = StatusOverdueRedText, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Text(
            "O PDF leva o nome dos alunos, os livros e os prazos, sem matrícula nem telefone. Ele só é criado agora, e você escolhe onde salvar ou com quem compartilhar.",
            style = MaterialTheme.typography.bodySmall, color = LibraryMuted
        )
    }
}

@Composable
private fun PanelList(title: String, loans: List<PanelLoan>, late: Boolean, status: (PanelLoan) -> String) = Column(Modifier.fillMaxWidth()) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = if (late) StatusOverdueRedText else LibraryMuted, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp).semantics { heading() })
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(LibraryPaper).padding(vertical = 4.dp)) {
        loans.forEach { l ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(l.student, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(l.titleLabel(), style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(status(l), style = MaterialTheme.typography.bodySmall, fontWeight = if (late) FontWeight.SemiBold else FontWeight.Normal, color = if (late) StatusOverdueRedText else LibraryMuted)
            }
        }
    }
}
