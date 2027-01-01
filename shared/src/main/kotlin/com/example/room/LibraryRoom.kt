package com.example.room

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.data.newUid
import com.example.map.OrbitCamera
import com.example.map.ShelfCell
import com.example.map.Vec3
import com.example.map.describeShelfCell
import com.example.map.layoutShelves
import com.example.map.shelfContents
import com.example.popup.ShelfSearchResults
import com.example.popup.findOnShelves
import com.example.tools.Furniture
import com.example.tools.FurnitureKind
import com.example.tools.SchoolRecords
import com.example.tools.ShelfColor
import com.example.ui.theme.EducColors
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryOutline
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.LibrarySurface
import com.example.ui.theme.LibrarySurfaceAlt
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** O que a sala pede para guardar. Quem chama grava e devolve os dados novos. */
class RoomActions(
    /** Estantes com o lugar ou o giro novo. Vêm juntas: arrumar a primeira fixa onde as outras já apareciam. */
    val onSaveShelves: (List<ShelfEntity>) -> Unit,
    val onRecords: ((SchoolRecords, Long) -> SchoolRecords) -> Unit,
    val onMoveBook: (BookEntity, ShelfEntity, ShelfCell) -> Unit,
    val onOpenBook: (BookEntity) -> Unit,
    val onOpenCell: (ShelfEntity, ShelfCell) -> Unit
)

/**
 * A sala virtual em tela cheia: a biblioteca inteira vista de cima e, ao tocar numa estante, ela de frente com as capas.
 * [loadCover] devolve a foto do livro com mais ou menos a altura pedida, em pixels, fora da thread da tela.
 */
@Composable
fun LibraryRoomDialog(
    shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>, records: SchoolRecords,
    loadCover: suspend (BookEntity, Int) -> ImageBitmap?, actions: RoomActions, onDismiss: () -> Unit, animate: Boolean = true,
    /** Ver [rememberCoverArt]. */
    coverChanged: (BookEntity) -> Any? = { null }
) {
    val state = remember { RoomState() }
    // Voltar anda um passo por vez: da estante para a sala, e só então fecha.
    Dialog(onDismissRequest = { if (!state.back()) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = LibraryPaper) {
            LibraryRoom(shelves, positions, books, records, loadCover, actions, onDismiss, Modifier.fillMaxSize().safeDrawingPadding(), animate, state, coverChanged)
        }
    }
}

@Stable
class RoomState {
    /** A estante na frente de quem olha; null vendo a sala inteira. */
    var frontId by mutableStateOf<Int?>(null)
    var arranging by mutableStateOf(false)
    internal var selected by mutableStateOf<String?>(null)
    internal var foundBook by mutableStateOf<Int?>(null)
    /** O livro virado para a frente na fileira de baixo; na estante, ele ganha um contorno. */
    internal var lookingAt by mutableStateOf<Int?>(null)
    internal var camera by mutableStateOf<OrbitCamera?>(null)
    internal var plates: Map<String, androidx.compose.ui.geometry.Rect> = emptyMap()

    internal fun open(shelfId: Int) { arranging = false; selected = null; lookingAt = null; frontId = shelfId }

    /** true se havia para onde voltar. */
    fun back(): Boolean = when {
        frontId != null -> { frontId = null; foundBook = null; lookingAt = null; true }
        arranging -> { arranging = false; selected = null; true }
        else -> false
    }
}

/** Um livro na mão: onde o dedo está e o vão que ele aponta. */
private data class Held(val book: BookEntity, val at: Offset, val over: ShelfCell?)

@Composable
fun LibraryRoom(
    shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>, books: List<BookEntity>, records: SchoolRecords,
    loadCover: suspend (BookEntity, Int) -> ImageBitmap?, actions: RoomActions, onClose: () -> Unit, modifier: Modifier = Modifier,
    animate: Boolean = true, state: RoomState = remember { RoomState() }, coverChanged: (BookEntity) -> Any? = { null }
) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val art = rememberCoverArt(coverChanged, load = loadCover)
    // O que a pessoa acabou de arrastar vale na hora, sem esperar a gravação voltar.
    val moved = remember { mutableStateMapOf<String, Footprint>() }
    LaunchedEffect(shelves, records) { moved.clear() }

    val placed = remember(shelves) { layoutShelves(shelves).associateBy { it.shelfId } }
    val filled = remember(shelves, positions, books, state.foundBook) {
        shelves.associate { shelf ->
            val foot = placed.getValue(shelf.id).footprint(); val contents = shelfContents(shelf, positions, books)
            val shape = CaseShape(foot, shelf.levelCount.coerceIn(1, ShelfEntity.MAX_LEVELS), shelf.columnCount.coerceIn(1, ShelfEntity.MAX_COLUMNS))
            shelf.id to (contents.bookCount to contents.byCell.mapValues { (cell, list) -> shape.space(cell).let { bookSlots(list, it.width, it.height, state.foundBook) } })
        }
    }
    val room = shelves.map { shelf ->
        val foot = placed.getValue(shelf.id).footprint(); val (count, slots) = filled.getValue(shelf.id)
        RoomShelf(shelf, moved[foot.key]?.let { foot.copy(x = it.x, z = it.z, rotationDeg = it.rotationDeg) } ?: foot, records.colorOf(shelf.uid), slots, count)
    }
    val furniture = records.activeFurniture.map { f -> moved[f.uid]?.let { f.copy(x = it.x, z = it.z, rotationDeg = it.rotationDeg.roundToInt().mod(360)) } ?: f }
    val feet = room.map { it.foot } + furniture.map { it.footprint() }
    val bounds = roomBounds(feet)
    val front = room.firstOrNull { it.shelf.id == state.frontId }
    val selected = feet.firstOrNull { it.key == state.selected }

    var canvas by remember { mutableStateOf(IntSize.Zero) }
    val aspect = if (canvas.height == 0) 1.0 else canvas.width.toDouble() / canvas.height
    var held by remember { mutableStateOf<Held?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }

    // A câmera vai até a estante e volta. Fora desses momentos, quem manda nela é o dedo.
    val wholeRoom = { roomCamera(bounds, feet, aspect) }
    val travel = remember { Animatable(1f) }
    suspend fun go(to: OrbitCamera) {
        val from = state.camera
        if (from == null || !animate) { state.camera = to; return }
        travel.snapTo(0f)
        travel.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) { state.camera = between(from, to, value.toDouble()) }
    }
    LaunchedEffect(state.frontId, canvas) {
        if (canvas == IntSize.Zero) return@LaunchedEffect
        go(front?.let { shelfCamera(it.foot, aspect) } ?: wholeRoom())
    }
    LaunchedEffect(message) { if (message != null) { delay(4_000); message = null } }

    /** Guarda o lugar novo de uma peça. Na primeira estante arrumada, as que ainda não tinham lugar ficam onde estavam. */
    fun save(foot: Footprint) {
        moved[foot.key] = foot
        val shelf = room.firstOrNull { it.foot.key == foot.key }?.shelf
        if (shelf != null) {
            fun ShelfEntity.at(f: Footprint) = copy(mapX = f.x.cm(), mapZ = f.z.cm(), rotationDeg = f.rotationDeg.mod(360.0), layoutSource = "manual")
            actions.onSaveShelves(listOf(shelf.at(foot)) + shelves.filter { it.id != shelf.id && (it.mapX == null || it.mapZ == null) }.map { it.at(placed.getValue(it.id).footprint()) })
        } else furniture.firstOrNull { it.uid == foot.key }?.let { item ->
            actions.onRecords { r, now -> r.with(item.copy(x = foot.x, z = foot.z, rotationDeg = foot.rotationDeg.roundToInt().mod(360)), now) }
        }
    }
    fun turn(degrees: Int) {
        val foot = selected ?: return
        val turned = foot.copy(rotationDeg = (foot.rotationDeg + degrees).mod(360.0))
        val others = feet.filter { it.key != foot.key }
        // Encostada em outra peça, ela dá um passinho para o lado e gira.
        nearestFit(turned, others)?.let(::save) ?: run { message = "Não cabe girada aqui. Afaste um pouco e tente de novo." }
    }
    fun add(kind: FurnitureKind) {
        if (furniture.size >= SchoolRecords.MAX_FURNITURE) { message = "A sala já tem ${SchoolRecords.MAX_FURNITURE} móveis."; return }
        val uid = newUid()
        val spot = freeSpot(Footprint(uid, 0.0, 0.0, 0.0, kind.width, kind.depth, kind.height), bounds, feet)
        actions.onRecords { r, now -> r.with(Furniture(uid, kind, spot.x, spot.z, 0, 0), now) }
        state.selected = uid
    }

    // Os gestos vivem mais que uma recomposição: leem sempre o estado mais novo.
    val density = LocalDensity.current
    val now = rememberUpdatedState(RoomTouch(room, feet, front, canvas, state))
    val saveNow by rememberUpdatedState(::save)
    val haptic = LocalHapticFeedback.current
    val step: (Int) -> Unit = { by -> front?.let { f -> room[(room.indexOf(f) + by).mod(room.size)].let { if (it !== f) state.open(it.shelf.id) } } }
    val stepNow by rememberUpdatedState(step)
    val edge = held?.let { h -> with(density) { 44.dp.toPx() }.let { if (h.at.x < it) -1 else if (h.at.x > canvas.width - it) 1 else 0 } } ?: 0
    // Segurar o livro na beirada passa para a estante vizinha.
    LaunchedEffect(edge) { while (edge != 0) { delay(700); stepNow(edge) } }

    val scene: @Composable (Modifier) -> Unit = { area ->
        Box(area.clip(RoundedCornerShape(20.dp)).background(LibrarySurfaceAlt)) {
            Canvas(
                Modifier.fillMaxSize().onSizeChanged { canvas = it }
                    .semantics { contentDescription = describeRoom(room, front, furniture.size) }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val start = now.value
                            val piece = if (state.arranging) start.pieceAt(down.position) else null
                            val book = if (state.frontId != null) start.bookAt(down.position) else null
                            if (piece != null) state.selected = piece.key
                            val grip = piece?.let { start.onFloor(down.position, it.height / 2) }
                            var walked = Offset.Zero; var moving = false; var fingers = 1; var dropped: Footprint? = null
                            val holdAt = down.uptimeMillis + viewConfiguration.longPressTimeoutMillis; var last = down.uptimeMillis
                            while (true) {
                                val event = if (book != null && !moving && held == null) withTimeoutOrNull((holdAt - last).coerceAtLeast(1)) { awaitPointerEvent() } else awaitPointerEvent()
                                if (event == null) {
                                    held = Held(book!!, down.position, now.value.cellAt(down.position))
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    continue
                                }
                                last = event.changes.maxOf { it.uptimeMillis }
                                val pressed = event.changes.filter { it.pressed }
                                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.first()
                                if (pressed.isEmpty()) {
                                    val h = held
                                    when {
                                        h != null -> now.value.let { t -> t.front?.let { f -> h.over?.let { cell -> if (f.slots[cell].orEmpty().none { it.book.id == h.book.id }) {
                                            actions.onMoveBook(h.book, f.shelf, cell); message = "“${h.book.title}” agora fica em ${f.shelf.name}, ${describeShelfCell(cell, f.shelf.columnCount).lowercase()}."
                                        } } } }
                                        dropped != null -> saveNow(dropped!!)
                                        !moving -> now.value.tap(change.position, actions)
                                    }
                                    change.consume(); break
                                }
                                fingers = maxOf(fingers, pressed.size)
                                walked += change.positionChange()
                                if (!moving && held == null && (walked.getDistance() > viewConfiguration.touchSlop || fingers > 1)) moving = true
                                when {
                                    held != null -> held = held!!.copy(at = change.position, over = now.value.cellAt(change.position))
                                    piece != null && grip != null && fingers == 1 -> if (moving) now.value.onFloor(change.position, piece.height / 2)?.let { at ->
                                        dropped = slide(dropped ?: piece, piece.x + at.x - grip.x, piece.z + at.z - grip.z, now.value.feet.filter { it.key != piece.key }).also { moved[it.key] = it }
                                    }
                                    moving && fingers > 1 -> now.value.pinch(event.calculateZoom(), event.calculatePan(), event.calculateCentroid(useCurrent = false))
                                    moving -> now.value.orbit(change.positionChange())
                                }
                                event.changes.forEach { it.consume() }
                            }
                            held = null
                        }
                    }
                    .pointerInput(Unit) {
                        // Roda do mouse ou dois dedos no touchpad: aproxima e afasta.
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type != PointerEventType.Scroll) continue
                                val turn = event.changes.sumOf { it.scrollDelta.y.toDouble() }
                                if (turn != 0.0) { now.value.zoom(1 + 0.10 * turn.coerceIn(-3.0, 3.0)); event.changes.forEach { it.consume() } }
                            }
                        }
                    }
            ) {
                art.version
                art.newFrame()
                val camera = state.camera ?: return@Canvas
                val h = held
                val marks = RoomMarks(
                    front, state.selected.takeIf { state.arranging }, state.foundBook, h?.book?.id, h?.over?.let { cell -> front?.let { it.shelf.id to cell } },
                    names = front == null && !travel.isRunning, dark = EducColors.current.isDark, lookingAt = state.lookingAt.takeIf { h == null }
                )
                RoomPainter(this, RoomView(camera, size.width.toDouble(), size.height.toDouble()), art, measurer, marks).let { it.paint(bounds, room, furniture); state.plates = it.plates }
                if (h != null) {
                    // O livro vai um pouco acima do dedo, para não ficar escondido embaixo dele.
                    val w = 74.dp.toPx(); val tall = w / COVER_RATIO.toFloat()
                    val corner = Offset(h.at.x - w / 2, h.at.y - tall - 18.dp.toPx())
                    drawRoundRect(Color.Black.copy(alpha = .25f), corner + Offset(0f, 5.dp.toPx()), Size(w, tall.toFloat()), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
                    val image = art.get(h.book, CoverArt.Kind.LARGE) ?: art.get(h.book, CoverArt.Kind.SMALL)
                    if (image != null) drawImage(image, dstOffset = IntOffset(corner.x.roundToInt(), corner.y.roundToInt()), dstSize = IntSize(w.roundToInt(), tall.roundToInt()))
                    else drawRect(art.tone(h.book), corner, Size(w, tall.toFloat()))
                }
            }
            if (front == null) Row(Modifier.align(Alignment.BottomEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton(onClick = { now.value.zoom(1.25) }, Modifier.size(48.dp)) { Icon(Icons.Outlined.Remove, "Afastar") }
                FilledTonalIconButton(onClick = { now.value.zoom(1 / 1.25) }, Modifier.size(48.dp)) { Icon(Icons.Outlined.Add, "Aproximar") }
            } else if (room.size > 1) {
                FilledTonalIconButton(onClick = { step(-1) }, Modifier.align(Alignment.BottomStart).padding(10.dp).size(48.dp)) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Estante anterior") }
                FilledTonalIconButton(onClick = { step(1) }, Modifier.align(Alignment.BottomEnd).padding(10.dp).size(48.dp)) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Próxima estante") }
            }
            message?.let { text ->
                Surface(Modifier.align(Alignment.TopCenter).padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite }, shape = RoundedCornerShape(16.dp), color = LibrarySurface, shadowElevation = 4.dp) {
                    Text(text, Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, color = LibraryInk)
                }
            }
        }
    }

    BoxWithConstraints(modifier) {
        // De frente para a estante, a fila de livros vai embaixo sempre que há altura para ela; deitado no celular, vira lista ao lado.
        val beside = maxWidth >= 720.dp && maxWidth > maxHeight && !(front != null && maxHeight >= 720.dp)
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (!state.back()) onClose() }, Modifier.size(48.dp)) {
                    if (front == null && !state.arranging) Icon(Icons.Outlined.Close, "Fechar a sala", tint = LibraryInk) else Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Ver a sala toda", tint = LibraryInk)
                }
                Column(Modifier.weight(1f)) {
                    Text(front?.shelf?.name ?: if (state.arranging) "Arrumar a sala" else "Sala virtual", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(front?.let { "${countBooks(it.bookCount)} · ${if (it.shape.levels == 1) "1 prateleira" else "${it.shape.levels} prateleiras"}" }
                        ?: "${if (room.size == 1) "1 estante" else "${room.size} estantes"} · ${countBooks(room.sumOf { it.bookCount })}", style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1)
                }
                IconButton(onClick = { state.camera = front?.let { shelfCamera(it.foot, aspect) } ?: wholeRoom() }, Modifier.size(48.dp)) { Icon(Icons.Outlined.CenterFocusStrong, "Centralizar", tint = LibraryMuted) }
                if (state.arranging) Button(onClick = { state.back() }) { Text("Pronto") }
                else if (front == null) FilledTonalButton(onClick = { state.arranging = true; state.foundBook = null }) { Text("Arrumar") }
            }
            if (!state.arranging) {
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
                    leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text("Onde está o livro?") },
                    trailingIcon = if (query.isEmpty()) null else ({ IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "Limpar a busca") } })
                )
                if (query.trim().length >= 2) {
                    val results = remember(query, shelves, positions, books) { findOnShelves(query, shelves, positions, books) }
                    if (results.isEmpty()) Text("Nenhum livro com esse título ou autor.", Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium, color = LibraryMuted)
                    else ShelfSearchResults(results, onPick = { place -> query = ""; state.foundBook = place.book.id; state.open(place.shelf.id) })
                }
                Spacer(Modifier.height(10.dp))
            }
            val panel: @Composable (Modifier) -> Unit = { area ->
                Panel(area, beside, animate, state, room, front, selected, furniture, art, actions, ::turn, ::add) { item -> actions.onRecords { r, at -> r.without(item, at) }; state.selected = null }
            }
            if (beside) Row(Modifier.weight(1f).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                scene(Modifier.weight(1f).fillMaxHeight()); panel(Modifier.width(300.dp).fillMaxHeight())
            } else { scene(Modifier.weight(1f).fillMaxWidth()); panel(Modifier.fillMaxWidth().padding(vertical = 10.dp)) }
        }
    }
}

private fun Double.cm() = Math.round(this * 100) / 100.0
private fun countBooks(n: Int) = if (n == 1) "1 livro" else "$n livros"

private fun describeRoom(room: List<RoomShelf>, front: RoomShelf?, furniture: Int) = if (front != null) "Estante ${front.shelf.name} de frente, com ${countBooks(front.bookCount)}. A lista dos livros vem a seguir."
    else "Sala virtual com ${room.size} ${if (room.size == 1) "estante" else "estantes"} e $furniture ${if (furniture == 1) "móvel" else "móveis"}. Os botões das estantes vêm a seguir."

/** A cena de um instante, do jeito que o dedo a encontra. */
private class RoomTouch(val room: List<RoomShelf>, val feet: List<Footprint>, val front: RoomShelf?, val size: IntSize, val state: RoomState) {
    private val view get() = state.camera?.let { RoomView(it, size.width.toDouble(), size.height.toDouble()) }

    fun onFloor(at: Offset, height: Double) = view?.hit(at.x.toDouble(), at.y.toDouble(), Vec3(0.0, height, 0.0), Vec3(0.0, 1.0, 0.0))

    /** A peça sob o toque: a primeira, de quem olha para o fundo, cuja caixa o raio atravessa. */
    fun pieceAt(at: Offset): Footprint? = view?.let { v ->
        // O nome que flutua sobre a estante também vale como a estante.
        if (front == null) state.plates.entries.firstOrNull { at in it.value }?.let { hit -> return feet.firstOrNull { it.key == hit.key } }
        paintOrder(feet, v.eye).asReversed().firstOrNull { f ->
            val w = f.width / 2 + .04; val d = f.depth / 2 + .04
            fun face(a: Vec3, b: Vec3, c: Vec3, e: Vec3) = v.polygon(listOf(a, b, c, e))?.let { p ->
                com.example.map.pointInConvexPolygon(at.x.toDouble(), at.y.toDouble(), List(p.size / 2) { p[it * 2].toDouble() to p[it * 2 + 1].toDouble() })
            } == true
            fun p(x: Double, y: Double, z: Double) = f.local(x, y, z)
            face(p(-w, f.height, d), p(w, f.height, d), p(w, f.height, -d), p(-w, f.height, -d)) || listOf(d, -d).any { face(p(-w, 0.0, it), p(w, 0.0, it), p(w, f.height, it), p(-w, f.height, it)) } ||
                listOf(w, -w).any { face(p(it, 0.0, -d), p(it, 0.0, d), p(it, f.height, d), p(it, f.height, -d)) }
        }
    }

    private fun onShelf(at: Offset): Vec3? = front?.let { f -> view?.hit(at.x.toDouble(), at.y.toDouble(), f.foot.local(0.0, 0.0, f.shape.bookFront), f.foot.axisZ)?.let(f.foot::inside) }
    fun cellAt(at: Offset): ShelfCell? = onShelf(at)?.let { front?.shape?.cellAt(it.x, it.y) }
    fun bookAt(at: Offset): BookEntity? {
        val f = front ?: return null; val p = onShelf(at) ?: return null
        val cell = f.shape.cellAt(p.x, p.y) ?: return null; val space = f.shape.space(cell)
        return f.slots[cell].orEmpty().firstOrNull { p.x - space.left in it.from..it.to && p.y - space.bottom in -.02..it.height + .02 }?.book
    }

    fun tap(at: Offset, actions: RoomActions) {
        val f = front
        when {
            f != null -> bookAt(at)?.let(actions.onOpenBook) ?: cellAt(at)?.let { actions.onOpenCell(f.shelf, it) }
            state.arranging -> if (pieceAt(at) == null) state.selected = null
            else -> pieceAt(at)?.let { hit -> room.firstOrNull { it.foot.key == hit.key }?.let { state.open(it.shelf.id) } }
        }
    }

    fun zoom(factor: Double) { state.camera = state.camera?.let { it.copy(distance = (it.distance * factor).coerceIn(if (front != null) .7 else 1.5, 80.0)) } }

    fun orbit(by: Offset) {
        val c = state.camera ?: return; val f = front
        state.camera = if (f == null) c.copy(yawDeg = c.yawDeg - by.x * 180.0 / size.width.coerceAtLeast(1), pitchDeg = (c.pitchDeg + by.y * 110.0 / size.height.coerceAtLeast(1)).coerceIn(14.0, 88.0))
        else {
            // De frente, só dá para espiar um pouco para os lados: a pessoa não perde a estante de vista.
            val off = ((c.yawDeg - f.foot.rotationDeg + 180).mod(360.0) - 180 - by.x * 80.0 / size.width.coerceAtLeast(1)).coerceIn(-50.0, 50.0)
            c.copy(yawDeg = f.foot.rotationDeg + off, pitchDeg = (c.pitchDeg + by.y * 60.0 / size.height.coerceAtLeast(1)).coerceIn(-8.0, 45.0))
        }
    }

    /** Dois dedos: aproxima para onde eles estão e empurra a cena. */
    fun pinch(zoom: Float, pan: Offset, center: Offset) {
        val v = view ?: return; val f = front
        fun ground(at: Offset) = if (f != null) v.hit(at.x.toDouble(), at.y.toDouble(), f.foot.local(0.0, 0.0, f.shape.front), f.foot.axisZ) else v.hit(at.x.toDouble(), at.y.toDouble(), Vec3.ZERO, Vec3(0.0, 1.0, 0.0))
        val from = ground(center); val to = ground(center + pan)
        if (from != null && to != null) {
            val shift = (from - to).let { if (it.length() > 3) it * (3 / it.length()) else it }
            val focus = if (zoom > 0f) (from - v.camera.target) * (1 - 1.0 / zoom) else Vec3.ZERO
            val target = v.camera.target + shift + focus
            state.camera = v.camera.copy(target = if (f == null) target.keep(feet) else f.foot.inside(target).let { p -> f.foot.local(p.x.coerceIn(-f.foot.width / 2, f.foot.width / 2), p.y.coerceIn(0.0, f.foot.height), f.foot.depth / 2) })
        }
        if (zoom > 0f && zoom.isFinite()) zoom(1.0 / zoom)
    }

    /** O centro da vista não foge da sala. */
    private fun Vec3.keep(feet: List<Footprint>) = roomBounds(feet).let { b -> Vec3(x.coerceIn(b.minX, b.maxX), y.coerceIn(0.0, 1.0), z.coerceIn(b.minZ, b.maxZ)) }
}

// ------------------------------------------------------------------ Painel

@Composable
private fun Panel(
    modifier: Modifier, tall: Boolean, animate: Boolean, state: RoomState, room: List<RoomShelf>, front: RoomShelf?, selected: Footprint?, furniture: List<Furniture>, art: CoverArt,
    actions: RoomActions, onTurn: (Int) -> Unit, onAdd: (FurnitureKind) -> Unit, onRemove: (Furniture) -> Unit
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    when {
        state.arranging -> {
            val shelf = room.firstOrNull { it.foot.key == selected?.key }; val item = furniture.firstOrNull { it.uid == selected?.key }
            if (shelf == null && item == null) Hint("Toque numa estante ou num móvel e arraste para mudar de lugar.")
            else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(shelf?.shelf?.name ?: item!!.kind.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    listOf(-15 to "Girar 15 graus para a esquerda", 15 to "Girar 15 graus para a direita", 90 to "Girar 90 graus").forEach { (by, words) ->
                        OutlinedButton(onClick = { onTurn(by) }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = words }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                            Text(if (by < 0) "↺ 15°" else if (by == 15) "↻ 15°" else "↻ 90°", color = LibraryForestDeep, maxLines = 1)
                        }
                    }
                    if (item != null) IconButton(onClick = { onRemove(item) }, Modifier.size(48.dp)) { Icon(Icons.Outlined.Delete, "Tirar ${item.kind.label.lowercase()} da sala", tint = MaterialTheme.colorScheme.error) }
                }
                if (shelf != null) Row(Modifier.horizontalScroll(rememberScrollState())) {
                    ShelfColor.entries.forEach { color ->
                        val on = shelf.color == color; val paint = Color(color.argb)
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).selectable(on, role = Role.RadioButton) { actions.onRecords { r, at -> r.withColor(shelf.shelf.uid, color, at) } }
                                .semantics { contentDescription = "Cor ${color.label.lowercase()}" }.padding(6.dp).border(if (on) 3.dp else 1.dp, if (on) LibraryForest else LibraryOutline, CircleShape).padding(if (on) 5.dp else 1.dp).background(paint, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { if (on) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = if (paint.luminance() > .45f) Color(0xFF1E1B16) else Color.White) }
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FurnitureKind.entries.forEach { kind ->
                    FilledTonalButton(onClick = { onAdd(kind) }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(start = 12.dp, end = 16.dp)) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(kind.label, maxLines = 1)
                    }
                }
            }
        }
        front != null -> {
            val inside = remember(front.slots) { front.slots.entries.sortedWith(compareBy({ -it.key.level }, { it.key.column })).flatMap { (cell, list) -> list.map { cell to it.book } } }
            if (inside.isEmpty()) Hint("Estante vazia. Toque numa prateleira para colocar um livro.")
            else {
                Hint("Toque num livro para abrir a ficha. Na estante, segure e arraste para mudar de prateleira.")
                if (tall) LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(inside, key = { it.second.id }) { (cell, book) ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { actions.onOpenBook(book) }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            CoverThumb(art, book, Modifier.width(44.dp)); Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(book.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = LibraryInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(describeShelfCell(cell, front.shelf.columnCount), style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1)
                            }
                        }
                    }
                } else SpineRow(
                    inside.map { (cell, book) -> SpineItem(book) { describeShelfCell(cell, front.shelf.columnCount) } }, art, startAt = state.foundBook, animate = animate,
                    onLook = { state.lookingAt = it.id }, onOpen = actions.onOpenBook
                )
            }
        }
        room.isEmpty() -> Hint("Cadastre uma estante para montar a sala.")
        else -> {
            Hint("Toque numa estante para chegar perto. Arraste para girar e use dois dedos para aproximar.")
            val open: @Composable (RoomShelf, Modifier) -> Unit = { s, area ->
                Surface(onClick = { state.open(s.shelf.id) }, area.heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp), color = LibrarySurface) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(14.dp).background(Color(s.color.argb), CircleShape).border(1.dp, LibraryOutline, CircleShape)); Spacer(Modifier.width(10.dp))
                        Column {
                            Text(s.shelf.name, style = MaterialTheme.typography.labelLarge, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(countBooks(s.bookCount), style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1)
                        }
                    }
                }
            }
            if (tall) LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { items(room, key = { it.shelf.id }) { open(it, Modifier.fillMaxWidth()) } }
            else LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(room, key = { it.shelf.id }) { open(it, Modifier) } }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = LibraryMuted)

/** A capa pequena do livro, com a foto quando houver. */
@Composable
fun CoverThumb(art: CoverArt, book: BookEntity, modifier: Modifier = Modifier) = Box(modifier.aspectRatio(COVER_RATIO.toFloat()).clip(RoundedCornerShape(5.dp)).drawBehind {
    art.version
    val image = art.get(book, CoverArt.Kind.SMALL)
    if (image == null) drawRect(art.tone(book)) else drawImage(image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
})
