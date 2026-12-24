package com.example.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BackupCrypto
import com.example.network.BookMatch
import com.example.network.BookSearch
import com.example.network.IsbnLookup
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.example.network.SearchOutcome
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal fun ByteArray.toBitmap(): ImageBitmap? = runCatching { org.jetbrains.skia.Image.makeFromEncoded(this).toComposeImageBitmap() }.getOrNull()

@Composable
internal fun Cover(image: ImageBitmap?, modifier: Modifier) = Box(modifier.clip(RoundedCornerShape(6.dp)).background(LibrarySurfaceAlt)) {
    if (image != null) Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
}

/** Procura por título, autor ou ISBN. Escolher devolve o livro e a capa já baixada, se houver. */
@Composable
internal fun FinderDialog(onPick: (BookMatch, ByteArray?) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var outcome by remember { mutableStateOf<SearchOutcome?>(null) }
    var searching by remember { mutableStateOf(false) }
    // Enter busca na hora. O leitor de código de barras USB digita o ISBN e tecla Enter sozinho:
    // aí, se o ISBN for achado, o livro é escolhido sem precisar clicar.
    var entered by remember { mutableStateOf(false) }
    val pick by rememberUpdatedState(onPick)
    val covers = remember { mutableStateMapOf<BookMatch, ByteArray>() }
    LaunchedEffect(query, entered) {
        outcome = null; searching = false
        if (query.trim().length < 3) return@LaunchedEffect
        val isbn = IsbnLookup.isbnFrom(query)
        if (!entered) delay(600)
        searching = true
        val found = BookSearch.search(isbn ?: query)
        outcome = found; searching = false
        val result = if (isbn != null && entered) IsbnLookup.decide(isbn, found) else null
        if (result is IsbnLookup.Result.Found) pick(result.match, downloadCover(result.match))
    }
    AlertDialog(
        onDismissRequest = onDismiss, modifier = Modifier.padding(bottom = LocalKeyboardSpace.current),
        title = { Text("Buscar livro") },
        text = {
            Column(Modifier.width(560.dp)) {
                OutlinedTextField(query, { query = it; entered = false }, singleLine = true, label = { Text("Título, autor ou ISBN") }, modifier = Modifier.fillMaxWidth().onEnter { entered = true })
                Column(Modifier.padding(top = 12.dp).heightIn(min = 160.dp, max = 420.dp).verticalScroll(rememberScrollState())) {
                    val found = outcome
                    when {
                        searching -> Text("Procurando nas bases de livros…", color = LibraryMuted)
                        found == null -> Text("O leitor de código de barras USB também funciona neste campo.", color = LibraryMuted)
                        found.reached == 0 -> Text("Nenhuma base respondeu. Confira a internet.", color = StatusOverdueRedText)
                        found.matches.isEmpty() -> Text("Nenhum livro encontrado. Você pode preencher o cadastro à mão.", color = LibraryMuted)
                        else -> found.matches.forEach { m ->
                            LaunchedEffect(m) { downloadCover(m)?.let { covers[m] = it } }
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(m, covers[m]) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                val bytes = covers[m]
                                Cover(remember(bytes) { bytes?.toBitmap() }, Modifier.size(46.dp, 68.dp))
                                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                    Text(m.title, color = LibraryInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(m.authors, style = MaterialTheme.typography.bodyMedium, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(listOfNotNull(m.publisher.ifBlank { null }, m.year?.toString(), m.pages?.let { "$it páginas" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/** Enter no campo. O leitor de código de barras USB funciona como teclado: digita o código e tecla Enter. */
internal fun Modifier.onEnter(action: () -> Unit): Modifier = onPreviewKeyEvent { e ->
    if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) { action(); true } else false
}

/** A primeira capa que baixar, ou null. */
internal suspend fun downloadCover(match: BookMatch): ByteArray? =
    withContext(Dispatchers.IO) { match.covers.firstNotNullOfOrNull { DesktopCovers.download(it.url) } }

/** Senha de uma cópia: ao criar, pede duas vezes; ao abrir, uma. */
@Composable
internal fun PasswordDialog(creating: Boolean, problem: String?, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val ok = if (creating) first.length >= BackupCrypto.MIN_PASSWORD && first == second else first.isNotEmpty()
    val hidden = if (visible) VisualTransformation.None else PasswordVisualTransformation()
    val keys = KeyboardOptions(keyboardType = KeyboardType.Password)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (creating) "Senha da cópia" else "Abrir cópia protegida") },
        text = {
            Column(Modifier.width(400.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (creating) "Anote em lugar seguro. Sem ela, ninguém abre este arquivo, nem você." else "Digite a senha criada quando a cópia foi salva.", color = LibraryMuted)
                OutlinedTextField(first, { first = it }, singleLine = true, label = { Text("Senha") }, visualTransformation = hidden, keyboardOptions = keys, modifier = Modifier.fillMaxWidth(),
                    supportingText = if (creating) ({ Text("Pelo menos ${BackupCrypto.MIN_PASSWORD} caracteres.") }) else null)
                if (creating) OutlinedTextField(second, { second = it }, singleLine = true, label = { Text("Repita a senha") }, visualTransformation = hidden, keyboardOptions = keys, isError = second.isNotEmpty() && second != first, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { visible = !visible }) { Text(if (visible) "Esconder senha" else "Mostrar senha") }
                if (problem != null) Text(problem, color = StatusOverdueRedText)
            }
        },
        confirmButton = { Button(onClick = { onConfirm(first) }, enabled = ok) { Text(if (creating) "Escolher onde salvar" else "Abrir") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
