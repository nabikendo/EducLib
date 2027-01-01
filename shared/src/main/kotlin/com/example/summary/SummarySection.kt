package com.example.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryOnAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Quase todo resumo cabe nisto; o resto aparece em "Ler mais". */
private const val SHORT_LINES = 6

private fun SummaryAnswer?.note() = when (this) {
    null, is SummaryAnswer.Found -> "Procurando um resumo…"
    SummaryAnswer.Nothing -> "Nenhum resumo encontrado."
    SummaryAnswer.Offline -> "Não deu para procurar o resumo agora."
}

/**
 * O resumo na ficha do livro: o texto, de onde ele veio e o lápis para trocar. Se o livro não tem um e [searches] está ligado, procura na
 * internet assim que a ficha abre. [find] também grava o que achar; [onSave] recebe o que a pessoa escreveu.
 */
@Composable
fun SummarySection(
    book: BookEntity, searches: Boolean, find: suspend (BookEntity) -> SummaryAnswer, onSave: (String) -> Unit, modifier: Modifier = Modifier, dialogModifier: Modifier = Modifier
) {
    val loaded by produceState(SummaryList.readyNow) { value = withContext(Dispatchers.Default) { SummaryList.ready } }
    val list = loaded ?: return
    val stored = remember(list, book.title, book.author, book.summary, book.summarySource) { book.shownSummary(list) }
    var answer by remember(book.id, book.title, book.author) { mutableStateOf<SummaryAnswer?>(null) }
    var writing by rememberSaveable(book.id) { mutableStateOf(false) }
    val missing = stored == null && !book.ownSummary
    LaunchedEffect(book.id, book.title, book.author, missing, searches) { if (missing && searches) answer = find(book) }
    // Entre a resposta e a gravação o texto já aparece.
    val shown = stored ?: (answer as? SummaryAnswer.Found)?.takeIf { missing }?.let { ShownSummary(it.text, SummarySearch.SOURCE) }

    Column(modifier.fillMaxWidth().testTag("book_summary")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Resumo", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = LibraryMuted)
            if (shown != null) IconButton(onClick = { writing = true }, Modifier.size(44.dp).testTag("summary_edit")) {
                Icon(Icons.Outlined.Edit, contentDescription = "Editar o resumo", tint = LibraryMuted, modifier = Modifier.size(20.dp))
            } else TextButton(onClick = { writing = true }, Modifier.heightIn(min = 44.dp).testTag("summary_write")) { Text("Escrever", color = LibraryForest) }
        }
        if (shown != null) SummaryText(shown)
        else Text(
            if (missing && searches) answer.note() else "Este livro ainda não tem resumo.",
            Modifier.testTag("summary_note").semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = LibraryMuted
        )
    }
    if (writing) SummaryDialog(
        shown?.text.orEmpty(), look = { list.find(book.title, book.author)?.let { SummaryAnswer.Found(it) } ?: find(book) },
        onSave = { text -> writing = false; if (text != shown?.text.orEmpty()) onSave(text) }, onDismiss = { writing = false }, modifier = dialogModifier
    )
}

@Composable
private fun SummaryText(shown: ShownSummary) {
    var open by rememberSaveable(shown.text) { mutableStateOf(false) }
    var cut by remember(shown.text) { mutableStateOf(false) }
    Text(
        shown.text, Modifier.testTag("summary_text"), style = MaterialTheme.typography.bodyLarge, color = LibraryInk,
        maxLines = if (open) Int.MAX_VALUE else SHORT_LINES, overflow = TextOverflow.Ellipsis, onTextLayout = { if (!open) cut = it.hasVisualOverflow }
    )
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        if (shown.source != null) Text(shown.source, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
        if (cut) TextButton(onClick = { open = !open }, Modifier.heightIn(min = 44.dp).testTag("summary_more")) { Text(if (open) "Ler menos" else "Ler mais", color = LibraryForest) }
    }
}

/** Escrever, corrigir ou tirar o resumo. Com o campo vazio, [look] traz um pronto para a pessoa conferir antes de salvar. */
@Composable
internal fun SummaryDialog(current: String, look: suspend () -> SummaryAnswer, onSave: (String) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf(current) }
    var looking by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss, modifier = modifier,
        title = { Text("Resumo do livro") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    text, { text = it.take(MAX_SUMMARY); note = null }, label = { Text("Do que o livro trata") }, minLines = 4, maxLines = 12,
                    supportingText = { Text("Duas ou três frases bastam. Deixe em branco para ficar sem resumo.") }, modifier = Modifier.fillMaxWidth().testTag("summary_field")
                )
                if (text.isBlank()) TextButton(
                    enabled = !looking, modifier = Modifier.heightIn(min = 44.dp).testTag("summary_look"),
                    onClick = {
                        looking = true; note = null
                        scope.launch {
                            val answer = look()
                            if (answer !is SummaryAnswer.Found) note = answer.note() else if (text.isBlank()) text = answer.text
                            looking = false
                        }
                    }
                ) { Text(if (looking) "Procurando…" else "Trazer um resumo pronto", color = LibraryForest) }
                note?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = LibraryMuted) }
            }
        },
        confirmButton = { Button({ onSave(text.trim()) }, Modifier.heightIn(min = 48.dp).testTag("summary_save"), colors = ButtonDefaults.buttonColors(LibraryForest, LibraryOnAccent)) { Text("Salvar") } },
        dismissButton = { TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text("Cancelar", color = LibraryForest) } }
    )
}
