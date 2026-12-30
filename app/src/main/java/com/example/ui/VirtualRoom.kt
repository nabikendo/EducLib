package com.example.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.map.ShelfCell
import com.example.room.COVER_RATIO
import com.example.room.LibraryRoomDialog
import com.example.room.RoomActions
import java.io.File
import kotlin.math.roundToInt

/** A foto do livro para desenhar na estante, com mais ou menos [height] pixels de altura. null se não houver ou não abrir. */
internal suspend fun loadShelfCover(context: Context, book: BookEntity, height: Int): ImageBitmap? {
    val path = book.photoPath?.takeIf { it.isNotBlank() } ?: return null
    val request = ImageRequest.Builder(context).data(if (path.startsWith("http")) path else File(path))
        // A figura é redesenhada na capa da estante, o que um bitmap da placa de vídeo não permite. Quem guarda é a sala.
        .allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED).size((height * COVER_RATIO).roundToInt(), height).build()
    return context.imageLoader.execute(request).drawable?.toBitmap()?.asImageBitmap()
}

/** A sala virtual com os dados deste aparelho. A ficha do livro e a prateleira abrem por cima dela. */
@Composable
internal fun VirtualRoom(viewModel: LibraryViewModel, onEditBook: (BookEntity) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val positions by viewModel.positions.collectAsStateWithLifecycle()
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val records by viewModel.records.collectAsStateWithLifecycle()
    var openBookId by remember { mutableStateOf<Int?>(null) }
    var openCell by remember { mutableStateOf<Pair<Int, ShelfCell>?>(null) }
    var lending by remember { mutableStateOf<BookEntity?>(null) }

    LibraryRoomDialog(
        shelves = shelves, positions = positions, books = books, records = records,
        loadCover = { book, height -> loadShelfCover(context, book, height) },
        actions = RoomActions(
            onSaveShelves = viewModel::updateShelfLayouts,
            onRecords = { change -> viewModel.editRecords(context, change) },
            onMoveBook = { book, shelf, cell -> viewModel.placeBookOnCell(book, shelf, cell.level, cell.column) },
            onOpenBook = { openBookId = it.id },
            onOpenCell = { shelf: ShelfEntity, cell -> openCell = shelf.id to cell }
        ),
        onDismiss = onDismiss, animate = !AppPrefs.motionReduced(context)
    )
    openCell?.let { (id, cell) ->
        shelves.firstOrNull { it.id == id }?.let { CellBooksDialog(it, cell, positions, books, viewModel, onDismiss = { openCell = null }) }
    }
    books.firstOrNull { it.id == openBookId }?.let { book ->
        BookDetailsDialog(book, viewModel, onDismiss = { openBookId = null }, onEdit = { openBookId = null; onEditBook(book) }, onLoan = { lending = book })
    }
    lending?.let { book -> LendDialog(viewModel, book) { lending = null } }
}
