package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.network.BookMatch
import com.example.network.BookSearch
import com.example.network.CoverOption
import com.example.network.CoverStore
import com.example.network.SearchOutcome
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.LibrarySurfaceAlt
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Procura por título, autor ou ISBN. Tocar num resultado preenche o cadastro. */
@Composable
fun BookFinderDialog(onPick: (BookMatch) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<SearchOutcome?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result -> result.contents?.let { query = it } }

    // Espera a pessoa parar de digitar. Mudar o texto cancela a busca anterior.
    LaunchedEffect(query, attempt) {
        outcome = null
        searching = false
        if (query.trim().length < 3) return@LaunchedEffect
        delay(600)
        searching = true
        outcome = BookSearch.search(query)
        searching = false
    }

    EducDialog(
        onDismiss = onDismiss,
        title = "Buscar livro",
        maxWidth = 620.dp,
        actions = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EducSearchField(
                value = query, onValueChange = { query = it }, placeholder = "Título, autor ou ISBN",
                modifier = Modifier.weight(1f).testTag("book_finder_query")
            )
            IconButton(
                onClick = {
                    scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.EAN_13).setPrompt("Aponte para o código de barras do livro").setBeepEnabled(false).setOrientationLocked(false))
                },
                modifier = Modifier.size(52.dp)
            ) { Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Ler o código de barras", tint = LibraryForest) }
        }
        val found = outcome
        Column(Modifier.heightIn(min = 220.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            when {
                searching -> Row(Modifier.padding(vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    EducLoading()
                    Text("Procurando nas bases de livros…", style = MaterialTheme.typography.bodyMedium, color = LibraryMuted, modifier = Modifier.padding(start = 12.dp))
                }
                found == null -> Text(
                    "Exemplo: “capitães da areia” ou “9788535914849”.",
                    style = MaterialTheme.typography.bodyMedium, color = LibraryMuted, modifier = Modifier.padding(vertical = 12.dp)
                )
                found.reached == 0 -> {
                    EducNotice("Nenhuma base respondeu. Confira a internet e tente de novo.", danger = true)
                    TextButton(onClick = { attempt++ }) { Text("Tentar de novo") }
                }
                found.matches.isEmpty() -> Text(
                    "Nenhum livro encontrado. Confira o que foi digitado, ou cancele e preencha o cadastro à mão.",
                    style = MaterialTheme.typography.bodyMedium, color = LibraryMuted, modifier = Modifier.padding(vertical = 12.dp)
                )
                else -> found.matches.forEachIndexed { index, match ->
                    if (index > 0) GroupDivider(inset = 68.dp)
                    MatchRow(match) { onPick(match) }
                }
            }
        }
    }
}

@Composable
private fun MatchRow(match: BookMatch, onClick: () -> Unit) {
    val context = LocalContext.current
    val cover by produceState<File?>(null, match) {
        for (option in match.covers) { value = CoverStore.fetch(context, option.url); if (value != null) break }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Usar este livro", onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(52.dp, 76.dp).clip(RoundedCornerShape(6.dp)).background(LibrarySurfaceAlt)) {
            AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(match.title, style = MaterialTheme.typography.titleMedium, color = LibraryInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (match.authors.isNotBlank()) Text(match.authors, style = MaterialTheme.typography.bodyMedium, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val edition = listOfNotNull(match.publisher.ifBlank { null }, match.year?.toString(), match.pages?.let { "$it páginas" }).joinToString(" · ")
            if (edition.isNotEmpty()) Text(edition, style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Capas candidatas. Só aparece a que foi baixada e conferida; a faixa vai enchendo conforme chegam. */
@Composable
fun CoverStrip(options: List<CoverOption>, selectedPath: String?, onSelect: (String) -> Unit) {
    val context = LocalContext.current
    val ready = remember(options) { mutableStateListOf<Pair<String, File>>() }
    var pending by remember(options) { mutableIntStateOf(options.size) }
    LaunchedEffect(options) {
        options.forEach { option ->
            launch {
                val file = CoverStore.fetch(context, option.url)
                // Duas bases às vezes servem o mesmo arquivo: o tamanho igual em bytes denuncia.
                if (file != null && ready.none { it.second.length() == file.length() }) ready += option.source to file
                pending--
            }
        }
    }
    if (ready.isEmpty() && pending <= 0) {
        Text("Nenhuma capa encontrada. Toque na capa para usar uma foto.", style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
        return
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        items(ready, key = { it.second.name }) { (source, file) ->
            val active = selectedPath == file.absolutePath
            Column(
                Modifier.width(84.dp).selectable(selected = active) { onSelect(file.absolutePath) }.semantics { contentDescription = "Capa de $source" }
            ) {
                AsyncImage(
                    model = file, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(84.dp, 122.dp)
                        .border(3.dp, if (active) LibraryForest else Color.Transparent, RoundedCornerShape(12.dp))
                        .padding(if (active) 5.dp else 0.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(LibraryPaper)
                )
                Text(
                    source, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) LibraryForest else LibraryMuted, modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        if (pending > 0) item { EducLoading(Modifier.padding(12.dp)) }
    }
}
