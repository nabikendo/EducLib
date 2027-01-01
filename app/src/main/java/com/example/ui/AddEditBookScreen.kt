package com.example.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.BookEntity
import com.example.data.lacksAuthor
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.*

// --- SCREEN: ADD & EDIT BOOK ---
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditBookScreen(
    bookToEdit: BookEntity?,
    viewModel: LibraryViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Um livro da planilha que as bases não conhecem abre a ficha com o que ela trazia.
    val draft = remember { if (bookToEdit == null) viewModel.bookForm?.draft else null }

    var title by rememberSaveable(bookToEdit?.id) { mutableStateOf(bookToEdit?.title ?: draft?.title ?: "") }
    var author by rememberSaveable(bookToEdit?.id) { mutableStateOf(com.example.data.knownAuthor(bookToEdit?.author ?: draft?.author ?: "")) }
    var year by rememberSaveable(bookToEdit?.id) { mutableStateOf((bookToEdit?.year ?: draft?.year)?.takeIf { it > 0 }?.toString() ?: "") }
    var location by rememberSaveable(bookToEdit?.id) { mutableStateOf(bookToEdit?.location ?: draft?.location ?: "") }
    var totalQuantity by rememberSaveable(bookToEdit?.id) { mutableStateOf((bookToEdit?.totalQuantity ?: draft?.copies)?.toString() ?: "1") }
    var selectedGenre by rememberSaveable(bookToEdit?.id) { mutableStateOf(bookToEdit?.genre ?: draft?.genre ?: "") }
    var pages by rememberSaveable(bookToEdit?.id) { mutableStateOf(bookToEdit?.pageCount?.toString() ?: "") }
    var audience by rememberSaveable(bookToEdit?.id) { mutableStateOf(bookToEdit?.publicoAlvo ?: "Geral") }
    var workType by rememberSaveable(bookToEdit?.id) { mutableStateOf(bookToEdit?.tipoObra ?: "Literário") }
    var photoPathByUri by rememberSaveable(bookToEdit?.id) { mutableStateOf<String?>(bookToEdit?.photoPath) }
    // A busca de capas pode achar a deste livro com a ficha aberta.
    LaunchedEffect(bookToEdit?.photoPath) { if (photoPathByUri.isNullOrBlank()) photoPathByUri = bookToEdit?.photoPath }
    
    var isbnToSearch by rememberSaveable(bookToEdit?.id) { mutableStateOf(bookToEdit?.isbn ?: draft?.isbn ?: "") }
    var showFinder by rememberSaveable { mutableStateOf(false) }
    var isSearchingCovers by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var coverOptions by remember { mutableStateOf<List<com.example.network.CoverOption>>(emptyList()) }
    var searchNote by remember { mutableStateOf<String?>(null) }
    var readingIsbn by remember { mutableStateOf(false) }
    var scanNote by remember { mutableStateOf<String?>(null) }
    val books by viewModel.allBooks.collectAsStateWithLifecycle()

    // O lugar nas estantes cadastradas. Enquanto ninguém mexe, vale o que o livro já tinha.
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val positions by viewModel.positions.collectAsStateWithLifecycle()
    val currentPosition = positions.firstOrNull { it.id == bookToEdit?.posicaoEstanteId }
    var placeTouched by rememberSaveable(bookToEdit?.id) { mutableStateOf(false) }
    var placeShelfId by rememberSaveable(bookToEdit?.id) { mutableStateOf<Int?>(null) }
    var placeLevel by rememberSaveable(bookToEdit?.id) { mutableStateOf<Int?>(null) }
    var placeColumn by rememberSaveable(bookToEdit?.id) { mutableStateOf<Int?>(null) }
    // Pela categoria. Num livro novo já vem escolhido; num que já existe, só se oferece quando ele está sem lugar.
    val placeHints = remember(shelves, positions, books) { com.example.map.PlaceHints(shelves, positions, books, exclude = bookToEdit?.id) }
    val placeHint = remember(placeHints, selectedGenre, author, title, pages, totalQuantity) {
        if (currentPosition != null) null else placeHints.of(selectedGenre, author, title, pages.toIntOrNull(), totalQuantity.toIntOrNull() ?: 1)
    }
    val pickedPlace = if (!placeTouched) (placeHint as? com.example.map.PlaceHint.At)?.place?.takeIf { bookToEdit == null } else com.example.map.BookPlace(
        shelves.firstOrNull { it.id == placeShelfId }, placeLevel?.let { level -> com.example.map.ShelfCell(level, placeColumn ?: 1) }
    )

    var dropdownExpanded by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf("") }

    // Um gênero escrito no computador também aparece, para não sumir da ficha.
    val genres = com.example.data.BookGenres.all.let { all -> bookToEdit?.genre?.trim()?.takeIf { it.isNotEmpty() && it !in all }?.let { all + it } ?: all }

    // Photo picker launcher
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val localPath = ImageStorageHelper.saveImageToInternalStorage(context, uri)
            if (localPath != null) {
                photoPathByUri = localPath
                Toast.makeText(context, "Foto adicionada localmente!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Ao editar, a busca só completa o que está vazio: o que a pessoa escreveu vale mais.
    val fillFrom: (com.example.network.BookMatch) -> Unit = { match ->
        val editing = bookToEdit != null
        if (!editing || title.isBlank()) title = match.title
        if (match.authors.isNotBlank() && (!editing || author.isBlank())) author = match.authors
        if (match.year != null && (!editing || year.isBlank())) year = match.year.toString()
        if (match.pages != null && (!editing || pages.isBlank())) pages = match.pages.toString()
        if (match.isbn13 != null && (!editing || isbnToSearch.isBlank())) isbnToSearch = match.isbn13
        if (!editing) com.example.network.genreFromSubjects(match.subjects)?.let { selectedGenre = it }
        coverOptions = match.covers
        errorText = ""
        showFinder = false
        scope.launch {
            if (!editing || photoPathByUri.isNullOrBlank()) {
                for (option in match.covers) {
                    val file = com.example.network.CoverStore.fetch(context, option.url) ?: continue
                    photoPathByUri = file.absolutePath
                    break
                }
            }
        }
    }
    val searchCovers: () -> Unit = {
        isSearchingCovers = true
        searchNote = null
        scope.launch {
            coverOptions = com.example.network.BookSearch.covers(isbnToSearch, title, author)
            if (coverOptions.isEmpty()) searchNote = "Nenhuma capa encontrada. Confira a internet, o título e o ISBN."
            isSearchingCovers = false
        }
    }
    if (showFinder) BookFinderDialog(onPick = fillFrom, onDismiss = { showFinder = false })

    // Cadastro pelo código de barras: a câmera lê o ISBN e as bases abertas preenchem o resto.
    // Sem internet ou sem resultado, o ISBN fica no campo e o resto é preenchido à mão.
    val fillFromCode: (String) -> Unit = { code ->
        val isbn = com.example.network.IsbnLookup.isbnFrom(code)
        if (isbn == null) {
            scanNote = com.example.network.IsbnLookup.message(com.example.network.IsbnLookup.Result.NotIsbn(code))
        } else {
            isbnToSearch = isbn
            scanNote = null
            readingIsbn = true
            scope.launch {
                val result = com.example.network.IsbnLookup.lookup(isbn)
                if (result is com.example.network.IsbnLookup.Result.Found) fillFrom(result.match)
                val existing = com.example.network.IsbnLookup.inCollection(isbn, books, editingId = bookToEdit?.id)
                scanNote = com.example.network.IsbnLookup.message(result, existing)
                readingIsbn = false
            }
        }
    }
    val scanIsbn = rememberCodeScanner(fillFromCode)
    // O livro lido pela câmera do Acervo e que falta cadastrar: o ISBN já veio, então a busca começa sozinha.
    var searched by rememberSaveable { mutableStateOf(viewModel.bookForm?.search != true) }
    LaunchedEffect(Unit) { if (!searched) { searched = true; draft?.isbn?.let(fillFromCode) } }

    val saveBook: () -> Unit = {
                    val parsedYear = year.toIntOrNull() ?: 0 // 0 é "não informado"
                    // O livro que entrou sem autor pode ser corrigido no resto sem que alguém tenha de inventar um.
                    val savedAuthor = author.trim().ifEmpty { if (bookToEdit?.lacksAuthor == true) com.example.data.UNKNOWN_AUTHOR else "" }
                    val parsedTotal = totalQuantity.toIntOrNull()

                    if (title.isBlank() || savedAuthor.isEmpty() || parsedTotal == null) {
                        errorText = "Falta preencher: " + listOfNotNull(
                            "título".takeIf { title.isBlank() }, "autor".takeIf { savedAuthor.isEmpty() }, "exemplares".takeIf { parsedTotal == null }
                        ).joinToString(", ") + "."
                    } else if (parsedTotal <= 0 && bookToEdit?.totalQuantity != 0) { // um livro que ficou sem exemplares por baixa ainda pode ser corrigido
                        errorText = "A quantidade total deve ser maior que zero."
                    } else if (pickedPlace?.unfinished == true) {
                        errorText = "Falta tocar na prateleira. Se preferir, escolha “Sem lugar”."
                    } else if (!saving) {
                        saving = true
                        scope.launch {
                        val storedCover = com.example.network.CoverStore.keep(context, photoPathByUri)
                        if (bookToEdit == null) {
                            draft?.let { viewModel.forgetBookToFind(it.isbn) } // também quando o ISBN da planilha estava errado e foi corrigido aqui
                            viewModel.addBook(
                                context = context,
                                title = title,
                                author = savedAuthor,
                                isbn = isbnToSearch,
                                genre = selectedGenre,
                                year = parsedYear,
                                location = location.trim(),
                                photoPath = storedCover,
                                totalQuantity = parsedTotal,
                                pageCount = pages.toIntOrNull()?.takeIf { it > 0 },
                                audience = audience,
                                workType = workType,
                                place = pickedPlace
                            )
                            Toast.makeText(context, pickedPlace?.let { com.example.map.describePlace(it) }?.let { "Livro cadastrado. Guarde em $it." } ?: "Livro cadastrado.", Toast.LENGTH_LONG).show()
                        } else {
                            viewModel.updateBook(
                                context = context,
                                book = bookToEdit,
                                title = title,
                                author = savedAuthor,
                                isbn = isbnToSearch,
                                genre = selectedGenre,
                                year = parsedYear,
                                location = location.trim(),
                                photoPath = storedCover,
                                totalQuantity = parsedTotal,
                                pageCount = pages.toIntOrNull()?.takeIf { it > 0 },
                                audience = audience,
                                workType = workType,
                                place = pickedPlace
                            )
                            Toast.makeText(context, "Livro atualizado.", Toast.LENGTH_SHORT).show()
                        }
                        onBack()
                        }
                    }
                }

    val pickCover = {
        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    // Capa: a foto escolhida ou, sem foto, a lombada colorida que o Acervo usa para este livro.
    val coverPicker: @Composable (Modifier) -> Unit = { modifier ->
        val path = photoPathByUri
        val tone = if (title.isBlank()) LibrarySurfaceAlt else bookSpineTone(title, author)
        Box(
            modifier = modifier
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(16.dp))
                .background(tone)
                .clickable(onClickLabel = "Escolher capa", onClick = pickCover)
        ) {
            if (!path.isNullOrEmpty()) {
                AsyncImage(
                    model = if (path.startsWith("http")) path else File(path),
                    contentDescription = "Capa selecionada",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Text(
                    text = "Alterar",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            } else {
                val ink = if (title.isBlank()) ThemeSecondaryText else Color.White
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.AddAPhoto, contentDescription = null, tint = ink, modifier = Modifier.size(28.dp))
                    Text("Adicionar capa", style = MaterialTheme.typography.labelLarge, color = ink, textAlign = TextAlign.Center)
                }
            }
        }
    }

    val finderButton: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(
                onClick = { scanIsbn(ScanTarget.BOOK_ISBN) },
                enabled = !readingIsbn,
                shape = EducShapes.control,
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = LibrarySage, contentColor = LibraryForestDeep),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("scan_isbn_button")
            ) {
                if (readingIsbn) {
                    EducLoading(size = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Buscando o livro…")
                } else {
                    Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Ler código de barras")
                }
            }
            OutlinedButton(
                onClick = { showFinder = true },
                shape = EducShapes.control,
                border = BorderStroke(1.dp, ThemeBorder),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_book_finder")
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (bookToEdit == null) "Buscar e preencher" else "Buscar dados")
            }
            scanNote?.let {
                Text(
                    it, style = MaterialTheme.typography.bodySmall, color = ThemeSecondaryText,
                    modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }.testTag("scan_isbn_note")
                )
            }
        }
    }
    val isbnSection: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val wrongIsbn = isbnToSearch.isNotBlank() && !com.example.data.Isbn.isValid(isbnToSearch)
            EducField(
                label = "ISBN",
                value = isbnToSearch,
                onValueChange = { isbnToSearch = it.uppercase().filter { ch -> ch.isDigit() || ch == '-' || ch == 'X' }.take(17) },
                placeholder = "Opcional",
                supportingText = if (wrongIsbn) "Este número não confere com um ISBN." else null
            )
            OutlinedButton(
                onClick = searchCovers,
                enabled = !isSearchingCovers && (title.isNotBlank() || com.example.data.Isbn.isValid(isbnToSearch)),
                shape = EducShapes.control,
                border = BorderStroke(1.dp, ThemeBorder),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                if (isSearchingCovers) EducLoading(size = 18.dp) else Text("Ver outras capas", maxLines = 1)
            }
            searchNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ThemeSecondaryText) }
            if (coverOptions.isNotEmpty()) CoverStrip(coverOptions, photoPathByUri) { photoPathByUri = it }
        }
    }

    val identityFields: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            EducField(
                label = "Título",
                value = title,
                onValueChange = { title = it },
                placeholder = "Ex.: Dom Casmurro",
                modifier = Modifier.testTag("book_title_input")
            )
            EducField(
                label = "Autor",
                value = author,
                onValueChange = { author = it },
                placeholder = "Ex.: Machado de Assis",
                modifier = Modifier.testTag("book_author_input")
            )
        }
    }

    val detailFields: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Gênero", style = MaterialTheme.typography.labelLarge, color = ThemeSecondaryText, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("book_genre_selector")
                ) {
                    genres.forEach { g ->
                        EducFilterPill(label = g, selected = selectedGenre == g, onClick = { selectedGenre = if (selectedGenre == g) "" else g })
                    }
                }
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Público", style = MaterialTheme.typography.labelLarge, color = ThemeSecondaryText, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    com.example.data.BookAudiences.all.forEach { a ->
                        EducFilterPill(label = com.example.data.BookAudiences.label(a), selected = audience == a, onClick = { audience = a })
                    }
                }
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Tipo", style = MaterialTheme.typography.labelLarge, color = ThemeSecondaryText, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    com.example.data.BookWorkTypes.all.forEach { t ->
                        EducFilterPill(label = t, selected = workType == t, onClick = { workType = t })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                    EducField(
                        label = "Ano",
                        value = year,
                        onValueChange = { year = it.filter { ch -> ch.isDigit() }.take(4) },
                        placeholder = "Opcional",
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                        modifier = Modifier.testTag("book_year_input")
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    EducField(
                        label = "Páginas",
                        value = pages,
                        onValueChange = { pages = it.filter { ch -> ch.isDigit() }.take(5) },
                        placeholder = "Opcional",
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                        modifier = Modifier.testTag("book_pages_input")
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    EducField(
                        label = "Exemplares",
                        value = totalQuantity,
                        onValueChange = { totalQuantity = it.filter { ch -> ch.isDigit() }.take(4) },
                        placeholder = "1",
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                        modifier = Modifier.testTag("book_qty_input")
                    )
                }
            }
            EducField(
                label = "Onde fica (opcional)",
                value = location,
                onValueChange = { location = it },
                placeholder = "Ex.: Corredor B, estante 4",
                modifier = Modifier.testTag("book_location_input")
            )
            com.example.map.ShelfPlacePicker(
                shelves, positions, books,
                place = pickedPlace ?: com.example.map.BookPlace(currentPosition?.let { p -> shelves.firstOrNull { it.id == p.shelfId } }, currentPosition?.let { com.example.map.cellOf(it) }),
                onPick = { place -> placeTouched = true; placeShelfId = place.shelf?.id; placeLevel = place.cell?.level; placeColumn = place.cell?.column; errorText = "" },
                hint = placeHint
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth >= 760.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .verticalScrollWithKeyboard(rememberScrollState())
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = ThemePurplePrimary)
                }
                Text(
                    text = if (bookToEdit == null) "Novo livro" else "Editar livro",
                    style = MaterialTheme.typography.headlineMedium,
                    color = ThemeOnBackground,
                    modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }
                )
                Button(
                    onClick = saveBook,
                    enabled = !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = ThemePurplePrimary),
                    shape = EducShapes.control,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("submit_book_form_button")
                ) {
                    Text("Salvar")
                }
            }

            Spacer(Modifier.height(16.dp))

            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.width(250.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        coverPicker(Modifier.fillMaxWidth())
                        finderButton()
                        isbnSection()
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        identityFields()
                        detailFields()
                    }
                }
            } else {
                finderButton()
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
                    coverPicker(Modifier.width(112.dp))
                    Box(modifier = Modifier.weight(1f)) { identityFields() }
                }
                Spacer(Modifier.height(20.dp))
                detailFields()
                Spacer(Modifier.height(20.dp))
                isbnSection()
            }

            if (errorText.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = 20.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(StatusOverdueRedBg)
                        .padding(12.dp)
                ) {
                    Icon(Icons.Outlined.Warning, contentDescription = null, tint = StatusOverdueRedText, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(errorText, style = MaterialTheme.typography.bodyMedium, color = StatusOverdueRedText)
                }
            }

            Spacer(modifier = Modifier.height(112.dp))
        }
    }
}
