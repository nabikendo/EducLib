package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibrarySage

/** Cabeçalho do Acervo: o nome da aba, a contagem em uma linha e, no tablet, a ação principal. */
@Composable
fun LibraryWelcomeHeader(
    bookCount: Int,
    hasSearch: Boolean,
    onAddBook: (() -> Unit)? = null,
    onOpenShelves: (() -> Unit)? = null,
    onPrintLabels: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** Pouco espaço ao lado do título: o botão de adicionar vira só o ícone, como em Leitores. */
    compact: Boolean = false
) {
    val countLabel = when {
        hasSearch && bookCount == 1 -> "1 resultado"
        hasSearch -> "$bookCount resultados"
        bookCount == 1 -> "1 livro"
        else -> "$bookCount livros"
    }
    ScreenHeader(
        title = "Acervo",
        subtitle = if (isExpressive && !hasSearch) null else countLabel,
        modifier = modifier,
        trailing = {
                if (isExpressive && !hasSearch) CollectionBadge(bookCount)
                if (onOpenShelves != null) {
                    androidx.compose.material3.IconButton(
                        onClick = onOpenShelves,
                        modifier = Modifier.size(48.dp).testTag("open_shelves_button")
                    ) {
                        Icon(
                            androidx.compose.material.icons.Icons.Outlined.GridView,
                            contentDescription = "Estantes",
                            tint = com.example.ui.theme.LibraryMuted
                        )
                    }
                }
                if (onPrintLabels != null) {
                    androidx.compose.material3.IconButton(onClick = onPrintLabels, modifier = Modifier.size(48.dp).testTag("print_labels_button")) {
                        Icon(
                            androidx.compose.material.icons.Icons.Outlined.Print,
                            contentDescription = "Imprimir etiquetas",
                            tint = com.example.ui.theme.LibraryMuted
                        )
                    }
                }
                if (onAddBook != null && compact) androidx.compose.material3.FilledIconButton(
                    onClick = onAddBook,
                    colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = LibraryForest, contentColor = com.example.ui.theme.LibraryOnAccent),
                    shape = EducShapes.control,
                    modifier = Modifier.size(48.dp).testTag("add_book_button_header")
                ) { Icon(Icons.Outlined.Add, contentDescription = "Adicionar livro") }
                else if (onAddBook != null) {
                Button(
                    onClick = onAddBook,
                    shape = EducShapes.control,
                    colors = ButtonDefaults.buttonColors(containerColor = LibraryForest),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("add_book_button_header")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Adicionar livro")
                }
                }
        }
    )
}

@Composable
fun LibrarySearchToolbar(
    query: String,
    onQueryChange: (String) -> Unit,
    onScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // No celular o botão vira só o ícone, para a busca não ficar espremida.
        val compact = maxWidth < 520.dp
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EducSearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "Título ou autor",
                modifier = Modifier.weight(1f).testTag("search_books_input")
            )
            FilledTonalButton(
                onClick = onScan,
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .then(if (compact) Modifier.width(52.dp) else Modifier)
                    .testTag("scanner_station_button"),
                contentPadding = if (compact) androidx.compose.foundation.layout.PaddingValues(0.dp)
                    else ButtonDefaults.ContentPadding,
                shape = EducShapes.control,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = LibrarySage,
                    contentColor = LibraryForestDeep
                )
            ) {
                Icon(
                    Icons.Outlined.QrCodeScanner,
                    contentDescription = if (compact) "Escanear código do livro" else null,
                    modifier = Modifier.size(22.dp)
                )
                if (!compact) {
                    Spacer(Modifier.width(6.dp))
                    Text("Escanear")
                }
            }
        }
    }
}
