package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.lacksAuthor
import com.example.network.BulkEnd
import com.example.network.BulkRun
import com.example.tools.BulkCard
import com.example.tools.BulkMainButton
import com.example.tools.BulkTextButton
import com.example.tools.CoversColors
import com.example.tools.bulkProgress
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted

private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

internal fun checksTitle(waiting: Int, authorless: Int, run: BulkRun?): String = when {
    run == null -> count(waiting + authorless, "livro para conferir", "livros para conferir")
    run.end == null -> "Buscando título e autor"
    run.saved == 0 -> "Nenhum livro encontrado"
    else -> count(run.saved, "livro encontrado", "livros encontrados")
}

/** [waiting] são os da planilha ainda sem título; [authorless], os do acervo sem o autor. */
internal fun checksDetail(waiting: Int, authorless: Int, run: BulkRun?): String {
    val left = listOfNotNull(
        if (waiting > 0) count(waiting, "da planilha ainda está sem título.", "da planilha ainda estão sem título.") else null,
        if (authorless > 0) count(authorless, "livro do acervo está sem o autor.", "livros do acervo estão sem o autor.") else null
    ).joinToString(" ")
    return when (run?.end) {
        null -> if (run == null) left else bulkProgress(run)
        BulkEnd.DONE -> left.ifEmpty { "Todos têm título e autor." }
        BulkEnd.STOPPED -> left
        BulkEnd.NO_ANSWER -> "As bases de livros não responderam. Confira a internet e continue. $left"
        BulkEnd.NOT_SAVED -> "Não deu para gravar os livros. Confira o espaço livre. $left"
    }.trim()
}

/** Os livros que vieram só com o ISBN: o andamento da busca e o que ainda falta. Em Ajustes ([always]) aparece mesmo depois de fechado. */
@Composable
internal fun PhoneBooksCard(viewModel: LibraryViewModel, modifier: Modifier = Modifier, always: Boolean = false, colors: CoversColors = CoversColors()) {
    val context = LocalContext.current
    val waiting by viewModel.booksToFind.collectAsStateWithLifecycle()
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val run by viewModel.finding.collectAsStateWithLifecycle()
    val authorless = remember(books) { books.count { it.lacksAuthor } }
    val left = waiting.size + authorless
    if (run == null && (left == 0 || !always && left <= AppPrefs.checksDismissed)) return
    BulkCard(checksTitle(waiting.size, authorless, run), checksDetail(waiting.size, authorless, run), run, "checks", { viewModel.stopFinding() }, modifier, colors = colors) {
        if (!always || run != null) BulkTextButton(if (run == null) "Agora não" else "Fechar", "checks_close", colors) { viewModel.dismissFinding(context) }
        val goOn = waiting.isNotEmpty() && run?.end != BulkEnd.DONE
        if (goOn) {
            BulkTextButton("Ver lista", "checks_list", colors) { viewModel.checkingBooks = true }
            BulkMainButton(if (run == null) "Buscar" else "Continuar", "checks_start", colors) { viewModel.findMissingBooks(context) }
        } else if (left > 0) BulkMainButton("Ver lista", "checks_list", colors) { viewModel.checkingBooks = true }
    }
}

/** O que falta completar à mão. Cada linha abre a ficha do livro, e a lista volta quando ela fecha. */
@Composable
internal fun BooksToCheckDialog(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    val waiting by viewModel.booksToFind.collectAsStateWithLifecycle()
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val authorless = remember(books) { books.filter { it.lacksAuthor }.sortedBy { it.title.lowercase() } }
    // Preenchido o último, não há mais o que mostrar. As duas listas chegam vazias por um instante ao abrir.
    var had by remember { mutableStateOf(false) }
    LaunchedEffect(waiting, authorless) { if (waiting.isNotEmpty() || authorless.isNotEmpty()) had = true else if (had) viewModel.checkingBooks = false }
    EducDialog(
        onDismiss = { viewModel.checkingBooks = false }, title = "Livros para conferir", subtitle = "Toque num livro para completar a ficha.",
        actions = {
            TextButton({ viewModel.checkingBooks = false; viewModel.findMissingBooks(context, authorsToo = true) }, Modifier.testTag("checks_again")) { Text("Procurar de novo") }
            TextButton({ viewModel.checkingBooks = false }) { Text("Fechar") }
        }
    ) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
            if (waiting.isNotEmpty()) item(key = "waiting") { Header("Sem título (${waiting.size})", "O título ainda não foi encontrado. Confira o número no livro ou procure de novo.") }
            items(waiting, key = { it.isbn }) { b ->
                val name = b.title.ifBlank { "ISBN ${b.isbn}" }
                Row(Modifier.fillMaxWidth().clickable { viewModel.bookForm = BookForm(draft = b) }.heightIn(min = 56.dp).testTag("check_${b.isbn}"), verticalAlignment = Alignment.CenterVertically) {
                    Names(name, listOfNotNull(b.author.ifBlank { null }, if (b.title.isBlank()) null else "ISBN ${b.isbn}", if (b.copies > 1) "${b.copies} exemplares" else null).joinToString(" · "), Modifier.weight(1f))
                    IconButton({ viewModel.forgetBookToFind(b.isbn) }) { Icon(Icons.Outlined.Close, contentDescription = "Tirar $name da lista", tint = LibraryMuted) }
                }
            }
            if (authorless.isNotEmpty()) item(key = "authorless") { Header("Sem o autor (${authorless.size})", "Já estão no acervo e podem ser emprestados.") }
            items(authorless, key = { it.id }) { b ->
                Row(Modifier.fillMaxWidth().clickable { viewModel.bookForm = BookForm(bookId = b.id) }.heightIn(min = 56.dp).testTag("check_author_${b.id}"), verticalAlignment = Alignment.CenterVertically) {
                    Names(b.title, if (b.isbn.isBlank()) "" else "ISBN ${b.isbn}", Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Header(title: String, detail: String) = Column(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = LibraryInk, modifier = Modifier.semantics { heading() })
    Text(detail, style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
}

@Composable
private fun Names(title: String, detail: String, modifier: Modifier) = Column(modifier.padding(vertical = 6.dp)) {
    Text(title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
