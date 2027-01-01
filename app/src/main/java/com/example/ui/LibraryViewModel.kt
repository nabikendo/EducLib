package com.example.ui

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.example.widget.LoansWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** A ficha para abrir. [search]: a busca pelo ISBN do rascunho já começa sozinha. */
class BookForm(val draft: BookToFind? = null, val bookId: Int? = null, val search: Boolean = false)

class LibraryViewModel(private val repository: LibraryRepository) : ViewModel() {
    /** Filtros do Acervo. Ficam aqui para não se perderem ao editar um livro ou trocar de aba. */
    var catalogFilter by androidx.compose.runtime.mutableStateOf(com.example.data.CatalogFilter())
    /** A fila de livros do tablet entra deslizando uma vez por abertura do app, e não a cada troca de aba. */
    var spinesArrived = false

    private val _studentLoanDays = MutableStateFlow(7L)
    val studentLoanDays: StateFlow<Long> = _studentLoanDays.asStateFlow()
    private val _studentLimit = MutableStateFlow(0)
    val studentLimit: StateFlow<Int> = _studentLimit.asStateFlow()
    private val _overdueBlockDays = MutableStateFlow(com.example.data.DEFAULT_OVERDUE_BLOCK_DAYS)
    /** Dias de atraso em aberto antes de bloquear novos empréstimos; -1 é desligado. */
    val overdueBlockDays: StateFlow<Int> = _overdueBlockDays.asStateFlow()

    /** A última ação que ainda pode ser desfeita, enquanto o aviso está na tela. */
    private val _undo = MutableStateFlow<com.example.tools.UndoStep?>(null)
    val undo: StateFlow<com.example.tools.UndoStep?> = _undo.asStateFlow()

    fun dismissUndo(step: com.example.tools.UndoStep) { _undo.compareAndSet(step, null) }

    fun undoLast(context: Context, onResult: (Boolean) -> Unit) {
        val step = _undo.value ?: return
        _undo.value = null
        viewModelScope.launch {
            val done = runCatching { repository.undo(step) }.getOrDefault(false)
            if (done) _reached.update { it - reachedBy(step) }
            onResult(done)
            if (done) LoansWidgetProvider.requestUpdate(context)
        }
    }

    /** Executa [action] e, se ela deu certo, oferece desfazer. Numa devolução, separa também quem da fila avisar. */
    private suspend fun <T> undoable(message: String, worked: (T) -> Boolean, returning: Boolean = false, big: Boolean = false, action: suspend () -> T): T {
        val before = repository.createBackupSnapshot()
        val result = action()
        if (worked(result)) {
            val step = com.example.tools.UndoStep(message, before, repository.createBackupSnapshot(), big)
            _undo.value = step
            if (returning) _reached.update { it + reachedBy(step) }
        }
        return result
    }

    /**
     * Reservas que ganharam exemplar numa devolução e cujo leitor ainda não foi avisado. As devoluções do
     * modo balcão esperam aqui até alguém sair dele: o monitor não vê telefones nem abre o WhatsApp.
     */
    private val _reached = MutableStateFlow<Set<Int>>(emptySet())
    val reached: StateFlow<Set<Int>> = _reached.asStateFlow()

    fun dismissReached(ids: Set<Int>) = _reached.update { it - ids }

    private fun reachedBy(step: com.example.tools.UndoStep): Set<Int> =
        com.example.notice.reachedReservations(step.before.books, step.after.books, step.after.reservations).map { it.id }.toSet()

    /** Datas dos bimestres para o relatório em PDF. Ficam só neste aparelho, no banco cifrado. */
    private val _terms = MutableStateFlow(com.example.tools.Terms.DEFAULT)
    val terms: StateFlow<List<com.example.tools.Term>> = _terms.asStateFlow()
    private var termsLoaded = false

    fun loadTerms() {
        if (termsLoaded) return
        termsLoaded = true
        viewModelScope.launch { _terms.value = com.example.tools.Terms.decode(runCatching { repository.privateSetting(TERMS_KEY) }.getOrNull()) }
    }

    fun setTerms(terms: List<com.example.tools.Term>) {
        _terms.value = terms
        viewModelScope.launch { runCatching { repository.setPrivateSetting(TERMS_KEY, com.example.tools.Terms.encode(terms)) } }
    }

    /** O inventário guardado neste aparelho, no banco cifrado; nulo enquanto não foi lido. */
    data class SavedInventory(val state: com.example.tools.InventoryState?)
    private val _inventory = MutableStateFlow<SavedInventory?>(null)
    val inventory: StateFlow<SavedInventory?> = _inventory.asStateFlow()
    private val inventoryWrites = Mutex()
    /** Mudanças da tela que ainda não chegaram ao banco. Só na thread principal. */
    private var inventoryPending = 0
    /** O que a tela mostrava antes da primeira mudança que não deu para gravar: a próxima gravação leva todas. */
    private var inventoryUnsaved: SavedInventory? = null

    fun loadInventory() {
        if (_inventory.value == null) readInventory()
    }

    /** Lê o que está guardado: na primeira vez e depois que uma cópia ou a sincronização mexeu nele. */
    private fun readInventory() {
        viewModelScope.launch {
            inventoryWrites.withLock {
                val saved = runCatching { repository.inventory() }
                // Com mudanças a caminho ou por gravar, quem mostra o resultado é a última gravação.
                if (inventoryPending == 0 && inventoryUnsaved == null && (saved.isSuccess || _inventory.value == null)) _inventory.value = SavedInventory(saved.getOrNull())
            }
        }
    }

    /** Uma gravação por vez, na ordem em que a pessoa fez: leituras rápidas não se atropelam. */
    fun setInventory(state: com.example.tools.InventoryState?) {
        val shown = _inventory.value ?: SavedInventory(null)
        _inventory.value = SavedInventory(state)
        inventoryPending++
        viewModelScope.launch {
            inventoryWrites.withLock {
                val from = inventoryUnsaved ?: shown
                val saved = runCatching { repository.setInventory(from.state, state) }
                inventoryUnsaved = if (saved.isSuccess) null else from
                inventoryPending--
                if (inventoryPending == 0) saved.onSuccess { _inventory.value = SavedInventory(it) }
            }
        }
    }

    /** Dias sem aula, metas de leitura e baixas. */
    val records: StateFlow<com.example.tools.SchoolRecords> = repository.records
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.example.tools.SchoolRecords.NONE)

    fun editRecords(context: Context, change: (com.example.tools.SchoolRecords, Long) -> com.example.tools.SchoolRecords) {
        viewModelScope.launch {
            if (runCatching { repository.editRecords(change) }.isFailure) android.widget.Toast.makeText(context, "Não foi possível guardar. Nada foi alterado.", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun moveDueDates(context: Context, onResult: (Int?) -> Unit) {
        viewModelScope.launch {
            val moved = runCatching { undoable("Prazos passados para o próximo dia de aula.", { n: Int -> n > 0 }) { repository.moveDueDates() } }.getOrNull()
            onResult(moved)
            if (moved != null) LoansWidgetProvider.requestUpdate(context)
        }
    }

    /** Dá baixa em exemplares da estante ou, com [loanId], nos que estavam com o leitor. [onResult] recebe a recusa, ou null. */
    fun writeOff(context: Context, request: com.example.tools.WriteOffRequest, loanId: Int? = null, onResult: (String?) -> Unit) = recordAction(context, "Baixa registrada.", onResult) {
        if (loanId == null) repository.writeOff(request.bookId, request.copies, request.reason, request.note)
        else repository.writeOffLoan(loanId, request.copies, request.reason, request.note)
    }

    fun recoverWriteOff(context: Context, item: com.example.tools.WriteOff, onResult: (String?) -> Unit) =
        recordAction(context, "“${item.title}” voltou ao acervo.", onResult) { repository.recoverWriteOff(item.uid) }

    private fun recordAction(context: Context, message: String, onResult: (String?) -> Unit, action: suspend () -> String?) {
        viewModelScope.launch {
            val refusal = runCatching { undoable(message, { r: String? -> r == null }) { action() } }.getOrElse { "Não foi possível gravar. Nada foi alterado." }
            onResult(refusal)
            if (refusal == null) LoansWidgetProvider.requestUpdate(context)
        }
    }

    // --- Consulta do acervo pelo celular do aluno ---
    @Volatile private var catalogData = com.example.catalog.CatalogData(emptyList(), emptyList(), emptyList(), emptyList())
    private val catalogHost = com.example.catalog.CatalogHost({ catalogData })
    private var catalogFeed: kotlinx.coroutines.Job? = null
    /** Mora aqui, e não na tela: a pessoa pode voltar ao balcão com a consulta no ar. */
    val openCatalog: StateFlow<com.example.catalog.OpenCatalog?> = catalogHost.open

    /** Liga a consulta, ou procura o endereço de novo se ela já está ligada. [onResult] recebe o problema, ou null. */
    fun startCatalog(onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                val all = combine(repository.allBooks, repository.allLoans, repository.allShelves, repository.allPositionsFlow) { b, l, s, p -> com.example.catalog.CatalogData(b, l, s, p) }
                if (catalogFeed == null) {
                    catalogData = all.first()
                    catalogFeed = viewModelScope.launch { all.collect { catalogData = it } }
                }
                kotlinx.coroutines.withContext(Dispatchers.IO) { catalogHost.start() }
            }
            if (result.isFailure && openCatalog.value == null) endCatalogFeed()
            onResult(result.exceptionOrNull()?.let { "Não foi possível ligar a consulta: ${it.localizedMessage ?: "tente de novo"}" })
        }
    }

    fun stopCatalog(onDone: () -> Unit) {
        viewModelScope.launch {
            kotlinx.coroutines.withContext(Dispatchers.IO) { catalogHost.close() }
            endCatalogFeed()
            onDone()
        }
    }

    private fun endCatalogFeed() { catalogFeed?.cancel(); catalogFeed = null }

    override fun onCleared() {
        // Fechar a porta espera a rede, e aqui é a thread da tela.
        if (openCatalog.value != null) kotlin.concurrent.thread { catalogHost.close() }
    }

    fun setStudentLimit(limit: Int) {
        viewModelScope.launch { repository.setStudentLimit(limit); _studentLimit.value = limit }
    }

    fun setOverdueBlockDays(days: Int) {
        val value = com.example.data.sanitizeOverdueBlockDays(days)
        viewModelScope.launch { repository.setOverdueBlockDays(value); _overdueBlockDays.value = value }
    }

    fun turnYear(context: Context, moves: List<com.example.tools.ClassMove>, onResult: (com.example.tools.NewYear?) -> Unit) {
        viewModelScope.launch {
            val year = runCatching { repository.turnYear(moves) }.getOrNull()
            _undo.value = null
            // A foto de quem saiu só existe na pasta do app; nada fora dela é apagado.
            year?.left?.mapNotNull { it.photoUri }?.map { java.io.File(it) }?.filter { it.absolutePath.startsWith(context.filesDir.absolutePath) }?.forEach { it.delete() }
            onResult(year)
            if (year != null) LoansWidgetProvider.requestUpdate(context)
        }
    }

    private val _teacherLoanDays = MutableStateFlow(15L)
    val teacherLoanDays: StateFlow<Long> = _teacherLoanDays.asStateFlow()

    // Search query
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _borrowerSearchQuery = MutableStateFlow("")
    val borrowerSearchQuery: StateFlow<String> = _borrowerSearchQuery.asStateFlow()

    // Reactive lists from Database
    /** O acervo inteiro, sem a busca da tela Acervo. Balcão e Estantes não podem depender do que foi digitado lá. */
    val allBooks: StateFlow<List<BookEntity>> = repository.allBooks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val books: StateFlow<List<BookEntity>> = combine(
        repository.allBooks,
        repository.allShelves,
        repository.allPositionsFlow,
        _searchQuery
    ) { allBooks, allShelves, allPositions, query ->
        if (query.isBlank()) {
            allBooks
        } else {
            allBooks.filter { book ->
                val titleMatch = isFuzzyMatch(query, book.title)
                val authorMatch = isFuzzyMatch(query, book.author)
                val genreMatch = isFuzzyMatch(query, book.genre)
                val locationMatch = isFuzzyMatch(query, book.location)
                
                val cleanQuery = query.replace("-", "").trim()
                val cleanIsbn = book.isbn.replace("-", "").trim()
                val isbnMatch = cleanIsbn.isNotBlank() && cleanQuery.isNotBlank() && (cleanIsbn.contains(cleanQuery) || cleanQuery.contains(cleanIsbn))
                
                var shelfMatch = false
                var coordMatch = false
                if (book.posicaoEstanteId != null) {
                    val position = allPositions.find { it.id == book.posicaoEstanteId }
                    if (position != null) {
                        coordMatch = isFuzzyMatch(query, position.coordinate)
                        val shelf = allShelves.find { it.id == position.shelfId }
                        if (shelf != null) {
                            shelfMatch = isFuzzyMatch(query, shelf.name)
                        }
                    }
                }
                
                titleMatch || authorMatch || genreMatch || locationMatch || shelfMatch || coordMatch || isbnMatch
            }
        }
    }
    .flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val borrowers: StateFlow<List<BorrowerEntity>> = combine(
        repository.allBorrowers,
        _borrowerSearchQuery
    ) { all, query ->
        if (query.isBlank()) {
            all
        } else {
            all.filter { borrower ->
                isFuzzyMatch(query, borrower.name) ||
                isFuzzyMatch(query, borrower.identifier) ||
                isFuzzyMatch(query, borrower.classRoom) ||
                isFuzzyMatch(query, borrower.type)
            }
        }
    }
    .flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBorrowers: StateFlow<List<BorrowerEntity>> = repository.allBorrowers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val loans: StateFlow<List<LoanEntity>> = repository.allLoans
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeLoans: StateFlow<List<LoanEntity>> = repository.activeLoans
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reservations: StateFlow<List<ReservationEntity>> = repository.allReservations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * As reservas que têm exemplar guardado agora, inclusive as de leitores bloqueados, com o motivo. Sai só
     * depois de ler tudo do banco: com os leitores ainda por carregar, o aviso abriria sem o telefone.
     */
    val readyReservations: StateFlow<List<com.example.notice.ReadyReservation>> =
        combine(repository.allBooks, repository.allReservations, repository.allBorrowers, repository.allLoans, _overdueBlockDays) { books, reservations, borrowers, loans, blockDays ->
            com.example.notice.readyReservations(books, reservations, borrowers, loans, System.currentTimeMillis(), blockDays)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000, replayExpirationMillis = 0), emptyList())

    val shelves: StateFlow<List<ShelfEntity>> = repository.allShelves
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val positions: StateFlow<List<ShelfPositionEntity>> = repository.allPositionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val suggestions: StateFlow<List<WeeklySuggestionEntity>> = repository.allSuggestions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            _studentLoanDays.value = repository.getStudentLoanDays()
            _studentLimit.value = repository.getStudentLimit()
            _overdueBlockDays.value = repository.getOverdueBlockDays()
            _teacherLoanDays.value = repository.getTeacherLoanDays()
        }
        // Save automatic backup whenever books or loans change
        viewModelScope.launch {
            combine(books, loans) { b, l -> Pair(b, l) }
                .collectLatest { (b, l) ->
                    // Auto backup on separate threads to avoid locking layout
                    // We need a Context, will trigger backup when lists are modified in methods
                }
        }
    }

    fun searchBooks(query: String) {
        _searchQuery.value = query
    }

    fun searchBorrowers(query: String) {
        _borrowerSearchQuery.value = query
    }

    fun addBorrower(
        context: Context,
        name: String,
        type: String, // "Aluno" or "Professor"
        identifier: String,
        phone: String,
        classRoom: String = "",
        photoUri: String? = null
    ) {
        viewModelScope.launch {
            val borrower = BorrowerEntity(
                name = name,
                type = type,
                identifier = identifier,
                phone = phone,
                classRoom = classRoom,
                photoUri = photoUri
            )
            repository.insertBorrower(borrower)
            LoansWidgetProvider.requestUpdate(context)
        }
    }

    /** Grava os alunos conferidos na importação por planilha. [onResult] recebe quantos entraram. */
    fun importStudents(context: Context, borrowers: List<BorrowerEntity>, onResult: (Int?) -> Unit) {
        viewModelScope.launch {
            val added = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { repository.insertBorrowers(borrowers) }.getOrNull() }
            if (added != null && added > 0) LoansWidgetProvider.requestUpdate(context)
            onResult(added)
        }
    }

    fun updateBorrower(
        context: Context,
        borrower: BorrowerEntity,
        name: String,
        type: String,
        identifier: String,
        phone: String,
        classRoom: String = "",
        photoUri: String? = null
    ) {
        viewModelScope.launch {
            val updated = borrower.copy(
                name = name,
                type = type,
                identifier = identifier,
                phone = phone,
                classRoom = classRoom,
                photoUri = photoUri
            )
            repository.updateBorrower(updated)
            LoansWidgetProvider.requestUpdate(context)
        }
    }

    fun unblockBorrower(context: Context, borrower: BorrowerEntity) {
        viewModelScope.launch {
            val updated = borrower.copy(blockedUntil = null)
            repository.updateBorrower(updated)
            LoansWidgetProvider.requestUpdate(context)
        }
    }

    fun deleteBorrower(context: Context, borrower: BorrowerEntity, onResult: (String?) -> Unit = {}) {
        viewModelScope.launch {
            val refusal = undoable("Cadastro de ${borrower.name} excluído.", { r: String? -> r == null }) { repository.deleteBorrower(borrower) }
            onResult(refusal)
            if (refusal == null) LoansWidgetProvider.requestUpdate(context)
        }
    }

    fun updateBorrowerPhone(context: Context, borrower: BorrowerEntity?, phoneStr: String) {
        viewModelScope.launch {
            if (borrower != null) {
                val updated = borrower.copy(phone = phoneStr)
                repository.updateBorrower(updated)
                LoansWidgetProvider.requestUpdate(context)
            }
        }
    }

    fun setStudentLoanDays(days: Long) {
        viewModelScope.launch {
            repository.setStudentLoanDays(days)
            _studentLoanDays.value = days
        }
    }

    fun setTeacherLoanDays(days: Long) {
        viewModelScope.launch {
            repository.setTeacherLoanDays(days)
            _teacherLoanDays.value = days
        }
    }

    // --- Book Operations ---
    fun addBook(
        context: Context,
        title: String,
        author: String,
        isbn: String,
        genre: String,
        year: Int,
        location: String,
        photoPath: String?,
        totalQuantity: Int,
        pageCount: Int? = null,
        audience: String = "Geral",
        workType: String = "Literário",
        place: com.example.map.BookPlace? = null
    ) {
        viewModelScope.launch {
            val book = BookEntity(
                pageCount = pageCount,
                publicoAlvo = audience,
                tipoObra = workType,
                title = title,
                author = author,
                isbn = isbn,
                genre = genre,
                year = year,
                location = location,
                photoPath = photoPath,
                totalQuantity = totalQuantity,
                availableQuantity = totalQuantity,
                posicaoEstanteId = place?.let { positionOf(it) }
            )
            repository.insertBook(book)
            LoansWidgetProvider.requestUpdate(context)
        }
    }

    fun updateBook(
        context: Context,
        book: BookEntity,
        title: String,
        author: String,
        isbn: String,
        genre: String,
        year: Int,
        location: String,
        photoPath: String?,
        totalQuantity: Int,
        pageCount: Int? = null,
        audience: String = book.publicoAlvo,
        workType: String = book.tipoObra,
        /** O lugar escolhido nas estantes. null deixa o que o livro já tinha. */
        place: com.example.map.BookPlace? = null
    ) {
        viewModelScope.launch {
            // Adjust available quantity: we add/sub the difference in total counts
            val difference = totalQuantity - book.totalQuantity
            val newAvailable = (book.availableQuantity + difference).coerceAtLeast(0)

            val updated = book.copy(
                title = title,
                author = author,
                isbn = isbn,
                genre = genre,
                year = year,
                location = location,
                // Com a ficha aberta, a busca das capas que faltam pode ter dado uma a este livro.
                photoPath = photoPath ?: repository.getBookById(book.id)?.photoPath ?: book.photoPath,
                totalQuantity = totalQuantity,
                availableQuantity = newAvailable,
                pageCount = pageCount,
                publicoAlvo = audience,
                tipoObra = workType,
                posicaoEstanteId = if (place == null) book.posicaoEstanteId else positionOf(place)
            )
            repository.updateBook(updated)
            LoansWidgetProvider.requestUpdate(context)
        }
    }

    private suspend fun positionOf(place: com.example.map.BookPlace): Int? {
        val cell = place.cell ?: return null
        return place.shelf?.let { positionOn(it, cell.level, cell.column) }
    }

    fun deleteBook(context: Context, book: BookEntity, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val refusal = undoable("“${book.title}” excluído.", { r: String? -> r == null }) { repository.deleteBook(book) }
            if (refusal != null) {
                android.widget.Toast.makeText(context, refusal, android.widget.Toast.LENGTH_LONG).show()
            } else {
                onDeleted()
                LoansWidgetProvider.requestUpdate(context)
            }
        }
    }

    /** O que está sobre a mesa no modo balcão. Mora aqui para virar a tela ou abrir a câmera não apagar. */
    val desk = com.example.desk.DeskModeState()

    fun openDesk(context: Context) {
        // Um "Desfazer" de antes não pode ficar na mão do monitor.
        _undo.value = null
        desk.reset()
        com.example.security.DeskMode.start(context)
    }

    fun closeDesk(context: Context) {
        _undo.value = null
        com.example.security.DeskMode.stop(context)
        desk.reset()
    }

    // --- Loan Operations ---
    /** Empresta tudo ou nada. [onResult] recebe o motivo da recusa, ou null se deu certo. */
    fun lendAll(context: Context, items: List<com.example.desk.DeskItem>, borrowerId: Int, onLent: (List<LoanEntity>) -> Unit = {}, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val refusal = runCatching { repository.lendAll(items, borrowerId) }.getOrElse { "Não foi possível registrar o empréstimo. Nada foi alterado." }
            if (refusal == null) onLent(repository.justLent(borrowerId, items.map { it.bookId }))
            onResult(refusal)
            if (refusal == null) LoansWidgetProvider.requestUpdate(context)
        }
    }

    fun returnAll(context: Context, loanIds: List<Int>, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val done = runCatching { undoable(if (loanIds.size == 1) "Livro devolvido." else "${loanIds.size} livros devolvidos.", { r: Boolean -> r }, returning = true) { repository.returnAll(loanIds) } }.getOrDefault(false)
            onResult(done)
            if (done) LoansWidgetProvider.requestUpdate(context)
        }
    }

    /** Mais uma semana de prazo. [onResult] recebe o motivo da recusa, ou null se renovou. */
    fun renewLoan(context: Context, loanId: Int, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val refusal = runCatching { repository.renewLoan(loanId) }.getOrElse { "Não foi possível renovar o empréstimo." }
            onResult(refusal)
            if (refusal == null) LoansWidgetProvider.requestUpdate(context)
        }
    }

    fun returnBook(context: Context, loanId: Int, returnedQuantity: Int = -1, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = undoable("Devolução registrada.", { r: Boolean -> r }, returning = true) { repository.returnLoan(loanId, returnedQuantity) }
            onResult(success)
            if (success) {
                LoansWidgetProvider.requestUpdate(context)
            }
        }
    }

    // --- Reservation Methods ---
    /** Põe o leitor na fila do livro. [onResult] recebe o motivo da recusa, ou null se reservou. */
    fun createReservation(
        context: Context,
        bookId: Int,
        borrower: BorrowerEntity,
        onResult: (String?) -> Unit
    ) {
        viewModelScope.launch {
            val refusal = runCatching { repository.reserve(bookId, borrower.id) }.getOrElse { "Não foi possível registrar a reserva." }
            onResult(refusal)
            if (refusal == null) LoansWidgetProvider.requestUpdate(context)
        }
    }

    fun deleteReservation(context: Context, reservationId: Int) {
        viewModelScope.launch {
            undoable("Reserva cancelada.", { _: Unit -> true }) { repository.deleteReservationById(reservationId) }
            LoansWidgetProvider.requestUpdate(context)
        }
    }

    fun setReservationStatus(context: Context, reservation: ReservationEntity, status: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = repository.setReservationStatus(reservation.id, status)
            onResult(success)
            if (success) LoansWidgetProvider.requestUpdate(context)
        }
    }

    /**
     * Transforma a reserva em empréstimo, com as mesmas regras do balcão e respeitando a fila.
     * [onResult] recebe o motivo da recusa, ou null.
     */
    fun promoteReservationToLoan(context: Context, reservation: ReservationEntity, onLent: (List<LoanEntity>) -> Unit = {}, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val reader = reservation.borrowerIn(repository.allBorrowers.first())
            val refusal = runCatching { repository.promoteReservation(reservation.id) }.getOrElse { "Não foi possível registrar o empréstimo." }
            if (refusal == null) LoansWidgetProvider.requestUpdate(context)
            if (refusal == null && reader != null) onLent(repository.justLent(reader.id, listOf(reservation.bookId)))
            onResult(refusal)
        }
    }

    fun deleteLoan(context: Context, loan: LoanEntity) {
        viewModelScope.launch {
            undoable("Registro apagado.", { _: Unit -> true }) { repository.deleteLoan(loan) }
            LoansWidgetProvider.requestUpdate(context)
        }
    }

    // --- Backup & Restore ---
    // --- Sincronização com o computador pelo Wi-Fi ---

    private val phoneSync = com.example.sync.PhoneSync(repository)

    /** Computadores com a sincronização aberta nesta rede. */
    fun searchComputers(onResult: (List<com.example.sync.FoundComputer>, String?) -> Unit) {
        viewModelScope.launch {
            val found = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { phoneSync.search() } }
            onResult(found.getOrDefault(emptyList()), found.exceptionOrNull()?.let { "Não deu para procurar na rede: ${it.localizedMessage}" })
        }
    }

    /**
     * Sincroniza com o computador. [prompt] é chamado fora da thread principal e espera a pessoa conferir o código.
     * [onPhoto] recebe quantas fotos já passaram e quantas são, também fora da thread principal.
     * Depois de juntar, atualiza o widget, como numa importação.
     */
    fun syncWithComputer(context: Context, host: String, port: Int, prompt: com.example.sync.SyncPrompt, onPhoto: (Int, Int) -> Unit, onResult: (com.example.sync.SyncResult?, String?) -> Unit) {
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { phoneSync.sync(context.filesDir, com.example.data.PhotoVault.of(context), host, port, prompt, onPhoto) } }
            if (result.isSuccess) LoansWidgetProvider.requestUpdate(context)
            // Mesmo quando a conversa falha no fim, os dados podem já ter sido gravados.
            readInventory()
            onResult(result.getOrNull(), result.exceptionOrNull()?.let { it.localizedMessage ?: "A sincronização falhou." })
        }
    }

    fun pairedComputers(onResult: (List<com.example.sync.SyncPeer>) -> Unit) {
        viewModelScope.launch {
            onResult(kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { phoneSync.computers() }.getOrDefault(emptyList()) })
        }
    }

    fun forgetComputer(fingerprint: String, onDone: () -> Unit) {
        viewModelScope.launch {
            kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { phoneSync.forget(fingerprint) } }
            onDone()
        }
    }

    /** Fotos cadastradas que não podem mais ser lidas; a tela pergunta antes de gravar uma cópia parcial. */
    fun findMissingPhotos(context: Context, onResult: (List<com.example.data.PortableMediaBackup.MissingPhoto>) -> Unit) {
        viewModelScope.launch {
            onResult(kotlinx.coroutines.withContext(Dispatchers.IO) {
                com.example.data.PortableMediaBackup.missingPhotos(context, repository.createBackupSnapshot())
            })
        }
    }

    /**
     * Monta o zip no cache antes de tocar no destino: se algo falhar, não sobra um arquivo pela metade
     * com cara de cópia boa.
     */
    private suspend fun writeMediaBackup(
        context: Context, uri: android.net.Uri, allowMissing: Boolean, send: (java.io.InputStream, java.io.OutputStream) -> Unit
    ): Result<Int> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val open = java.io.File.createTempFile("restore_", ".zip", context.cacheDir)
        try {
            runCatching {
                val missing = open.outputStream().use {
                    com.example.data.PortableMediaBackup.write(context, repository.createBackupSnapshot(), it, allowMissing)
                }
                val output = context.contentResolver.openOutputStream(uri) ?: error("Não foi possível abrir o arquivo de destino.")
                output.buffered().use { out -> open.inputStream().use { send(it, out) } }
                missing.size
            }
        } finally {
            open.delete()
        }
    }

    /** Em caso de sucesso, [onResult] recebe quantas fotos ficaram de fora. */
    fun exportPortableBackup(context: Context, uri: android.net.Uri, allowMissing: Boolean, onResult: (Int?, String?) -> Unit) {
        viewModelScope.launch {
            val result = writeMediaBackup(context, uri, allowMissing) { zip, out -> zip.copyTo(out) }
            onResult(result.getOrNull(), result.exceptionOrNull()?.localizedMessage)
        }
    }

    /** Cópia com fotos, trancada com senha. O zip aberto só existe no cache do app, e só durante a gravação. */
    fun exportProtectedBackup(context: Context, uri: android.net.Uri, password: String, allowMissing: Boolean, onResult: (Int?, String?) -> Unit) {
        viewModelScope.launch {
            val result = writeMediaBackup(context, uri, allowMissing) { zip, out -> com.example.data.BackupCrypto.encrypt(password, zip, out) }
            onResult(result.getOrNull(), result.exceptionOrNull()?.localizedMessage)
        }
    }

    /** Abre uma cópia protegida para um arquivo temporário privado. Quem recebe o arquivo deve apagá-lo. */
    fun openProtectedBackup(context: Context, uri: android.net.Uri, password: String, onResult: (java.io.File?, String?) -> Unit) {
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(Dispatchers.IO) {
                val open = java.io.File.createTempFile("restore_", ".zip", context.cacheDir)
                runCatching {
                    val input = context.contentResolver.openInputStream(uri) ?: error("Não foi possível abrir o arquivo.")
                    input.buffered().use { sealed -> open.outputStream().buffered().use { com.example.data.BackupCrypto.decrypt(password, sealed, it) } }
                    open
                }.onFailure { open.delete() }
            }
            onResult(result.getOrNull(), result.exceptionOrNull()?.localizedMessage)
        }
    }

    /** Diz o que a cópia tem e o que mudaria ao juntá-la, sem gravar nada. */
    fun previewImport(context: Context, source: ImportSource, onResult: (ImportPreview?, String?) -> Unit) {
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching {
                    when (source) {
                        is ImportSource.Json -> {
                            val payload = BackupManager.fromJson(source.text) ?: error("O arquivo não é uma cópia do EducLib.")
                            BackupManager.validate(payload)?.let { error(it) }
                            ImportPreview(com.example.data.BackupFormat.preview(payload), repository.previewMerge(payload), null, 0)
                        }
                        is ImportSource.Zip -> {
                            val imported = com.example.data.PortableMediaBackup.read(context, source.uri)
                            try {
                                ImportPreview(
                                    com.example.data.BackupFormat.preview(imported.payload), repository.previewMerge(imported.payload),
                                    imported.bookPhotos.size + imported.borrowerPhotos.size, imported.missingPhotos
                                )
                            } finally {
                                imported.stagingDir.deleteRecursively()
                            }
                        }
                    }
                }
            }
            onResult(result.getOrNull(), result.exceptionOrNull()?.localizedMessage)
        }
    }

    /** Junta a cópia aos dados do aparelho ou, com [replace], troca os dados do aparelho pelos dela. */
    fun importBackup(context: Context, source: ImportSource, replace: Boolean, preferIncoming: Boolean, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching {
                    when (source) {
                        is ImportSource.Json -> {
                            val payload = BackupManager.fromJson(source.text) ?: error("O arquivo não é uma cópia do EducLib.")
                            if (replace) repository.restoreBackup(payload) else repository.mergeBackup(payload, preferIncoming)
                        }
                        is ImportSource.Zip -> importMedia(context, source.uri, replace, preferIncoming)
                    }
                }
            }
            if (result.isSuccess) { LoansWidgetProvider.requestUpdate(context); readInventory() }
            onResult(result.isSuccess, result.exceptionOrNull()?.localizedMessage)
        }
    }

    private suspend fun importMedia(context: Context, uri: android.net.Uri, replace: Boolean, preferIncoming: Boolean) {
        val imported = com.example.data.PortableMediaBackup.read(context, uri)
        try {
            val (bookPaths, borrowerPaths) = com.example.data.PortableMediaBackup.copyToPermanent(context, imported)
            val copied = bookPaths.values + borrowerPaths.values
            try {
                if (replace) repository.restoreBackup(imported.payload, bookPaths, borrowerPaths)
                else repository.mergeBackup(imported.payload, preferIncoming, bookPaths, borrowerPaths)
            } catch (e: Exception) {
                copied.forEach { java.io.File(it).delete() }
                throw e
            }
            val used = repository.photoPathsInUse()
            copied.filter { it !in used }.forEach { java.io.File(it).delete() }
        } finally {
            imported.stagingDir.deleteRecursively()
        }
    }

    fun getShareBackupIntent(context: Context, onResult: (Intent?, String?) -> Unit) {
        viewModelScope.launch {
            val intent = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching { BackupManager.getShareIntent(context, repository.createBackupSnapshot()) }
            }
            onResult(intent.getOrNull(), intent.exceptionOrNull()?.localizedMessage)
        }
    }

    fun getShareBooksCsvIntent(context: Context): Intent? {
        return BackupManager.getShareBooksCsvIntent(context, books.value)
    }

    /** O .json pronto para gravar ou, no lugar dele, o motivo de não poder ser feito. */
    fun exportBackupToJson(onResult: (ByteArray?, String?) -> Unit) {
        viewModelScope.launch {
            val json = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching { com.example.data.BackupFormat.toFile(repository.createBackupSnapshot()) }
            }
            onResult(json.getOrNull(), json.exceptionOrNull()?.localizedMessage)
        }
    }

    /** Põe no acervo os livros da planilha. [onResult] recebe o que entrou, ou null se não deu para gravar. */
    fun importBooks(context: Context, sheets: List<SheetData>, onResult: (BookImportPlan?) -> Unit) {
        viewModelScope.launch {
            val done = runCatching {
                val existing = repository.createBackupSnapshot().books
                // A primeira aba que tiver livros: planilhas costumam trazer capa ou instruções antes.
                val plan = kotlinx.coroutines.withContext(Dispatchers.Default) {
                    sheets.map { BookImport.plan(it.rows, existing) }.let { plans -> plans.firstOrNull { !it.isEmpty } ?: plans.maxBy { it.wrongIsbn.size } }
                }
                plan to repository.importBooks(plan)
            }.getOrNull()
            onResult(done?.first)
            if (done == null) return@launch
            LoansWidgetProvider.requestUpdate(context)
            // As capas vêm depois dos títulos, para as duas buscas não disputarem as mesmas bases.
            if (done.first.toFind.isNotEmpty()) findBooks(context, done.first.toFind, done.second)
            else if (done.second.isNotEmpty() && com.example.network.CoverStore.freeOfCharge(context)) fillCovers(context, done.second)
        }
    }

    // --- Livros que vieram só com o ISBN ---

    val booksToFind: StateFlow<List<BookToFind>> = combine(repository.booksToFind, repository.allBooks) { waiting, books ->
        if (waiting.isEmpty()) waiting else books.mapNotNullTo(HashSet()) { Isbn.toIsbn13(it.isbn) }.let { here -> waiting.filter { it.isbn !in here } }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Direto do banco: as listas da tela chegam vazias por um instante ao abrir, e isso não quer dizer que acabou. */
    val nothingToCheck: Flow<Boolean> = combine(repository.booksToFind, repository.allBooks) { waiting, books ->
        val here = books.mapNotNullTo(HashSet()) { Isbn.toIsbn13(it.isbn) }
        books.none { it.lacksAuthor } && waiting.all { it.isbn in here }
    }

    private var bookFinder: com.example.network.BulkSearch<BookToFind>? = null
    private val _finding = MutableStateFlow<com.example.network.BulkRun?>(null)
    val finding: StateFlow<com.example.network.BulkRun?> = _finding.asStateFlow()
    /** Os que ganham capa quando a busca dos títulos acabar. */
    private val waitingCover = mutableListOf<BookEntity>()

    /** Busca título e autor de [items]. [imported] são os da mesma planilha que já vieram completos. */
    private fun findBooks(context: Context, items: List<BookToFind>, imported: List<BookEntity> = emptyList()) {
        val app = context.applicationContext
        if (_finding.value.let { it == null || it.end != null }) waitingCover.clear()
        waitingCover += imported
        val finder = bookFinder ?: com.example.network.BulkSearch<BookToFind>(viewModelScope, { it.isbn }) { item -> find(item) }.also { made ->
            bookFinder = made
            viewModelScope.launch { made.run.collect { run -> _finding.value = run; if (run?.end != null) afterFinding(app, run.end) } }
        }
        finder.start(items)
    }

    /** Trocada nos testes, para não ir à internet. */
    internal var lookUp: suspend (String) -> com.example.network.SearchOutcome = { com.example.network.BookSearch.byIsbn(it) }

    private suspend fun find(item: BookToFind): com.example.network.BulkResult {
        val answer = lookUp(item.isbn)
        val found = item.toBook(answer.matches.firstOrNull())
        // Sem resposta de ninguém, o livro continua na lista de espera, mesmo que a planilha traga o título.
        if (found == null || answer.reached == 0) return com.example.network.BulkResult.NotFound(answer.reached)
        val before = repository.allBooks.first().firstOrNull { Isbn.toIsbn13(it.isbn) == item.isbn }
        val book = repository.addFound(found)
        if (book.photoPath.isNullOrBlank()) waitingCover += book
        return if (before != null && book.lacksAuthor) com.example.network.BulkResult.NotFound(answer.reached) else com.example.network.BulkResult.Saved
    }

    private suspend fun afterFinding(app: Context, end: com.example.network.BulkEnd?) {
        repository.tidyBooksToFind()
        LoansWidgetProvider.requestUpdate(app)
        val books = waitingCover.toList()
        waitingCover.clear()
        if (end != com.example.network.BulkEnd.STOPPED && books.isNotEmpty() && com.example.network.CoverStore.freeOfCharge(app)) fillCovers(app, books)
    }

    /** Procura de novo os que faltam: os sem título e, com [authorsToo], também os que entraram sem o autor. */
    fun findMissingBooks(context: Context, authorsToo: Boolean = false) {
        viewModelScope.launch {
            val books = repository.allBooks.first()
            val here = books.mapNotNullTo(HashSet()) { Isbn.toIsbn13(it.isbn) }
            val authorless = if (!authorsToo) emptyList() else books.filter { it.lacksAuthor }.mapNotNull { b -> Isbn.toIsbn13(b.isbn)?.let { BookToFind(it, title = b.title) } }
            findBooks(context, repository.booksToFind.first().filter { it.isbn !in here } + authorless)
        }
    }

    fun stopFinding() { bookFinder?.stop() }
    fun forgetBookToFind(isbn: String) { viewModelScope.launch { repository.forgetBookToFind(isbn) } }

    /** Fecha o aviso dos livros para conferir; ele só volta se aparecerem outros. */
    fun dismissFinding(context: Context) {
        bookFinder?.dismiss()
        viewModelScope.launch { AppPrefs.setChecksDismissed(context, booksToFind.first().size + repository.allBooks.first().count { it.lacksAuthor }) }
    }

    /** A lista dos livros para conferir está aberta. Mora aqui para ela voltar depois de cada ficha preenchida. */
    var checkingBooks by androidx.compose.runtime.mutableStateOf(false)
    /** Uma ficha pedida por essa lista: um livro novo já com o que se sabe dele, ou um do acervo. */
    var bookForm by androidx.compose.runtime.mutableStateOf<BookForm?>(null)

    // --- Resumos ---

    /** Trocado nos testes, para não ir à internet. */
    internal var summaries = com.example.summary.SummaryFinder { book, text -> repository.fillSummary(book, text) }
    suspend fun findSummary(book: BookEntity): com.example.summary.SummaryAnswer = summaries.find(book)
    fun writeSummary(bookId: Int, text: String) { viewModelScope.launch { repository.writeSummary(bookId, text) } }

    // --- Capas que faltam ---

    private var coverFiller: com.example.network.BulkSearch<BookEntity>? = null
    private val _covers = MutableStateFlow<com.example.network.BulkRun?>(null)
    val covers: StateFlow<com.example.network.BulkRun?> = _covers.asStateFlow()

    /** Procura na internet a capa de [only], ou de todos os livros que estão sem. */
    fun fillCovers(context: Context, only: List<BookEntity>? = null) {
        val app = context.applicationContext
        val filler = coverFiller ?: com.example.network.BulkSearch<BookEntity>(viewModelScope, { it.id }) { book ->
            com.example.network.CoverStore.fill(app, book) { path -> repository.fillCover(book.id, path) }
        }.also { made -> coverFiller = made; viewModelScope.launch { made.run.collect { _covers.value = it } } }
        viewModelScope.launch { filler.start((only ?: repository.allBooks.first()).filter { it.photoPath.isNullOrBlank() }) }
    }

    fun stopCovers() { coverFiller?.stop() }

    /** Fecha o aviso das capas; ele só volta se faltarem bem mais do que agora. */
    fun dismissCovers(context: Context) {
        coverFiller?.dismiss()
        viewModelScope.launch { AppPrefs.setCoversDismissed(context, repository.allBooks.first().count { it.photoPath.isNullOrBlank() }) }
    }

    // --- JTA & ROOF Custom Integrations & Algorithms ---

    fun associateBookToPosition(book: BookEntity, positionId: Int?) {
        viewModelScope.launch {
            val updated = book.copy(posicaoEstanteId = positionId)
            repository.updateBook(updated)
        }
    }

    // Shelf CRUD functions
    fun addShelf(name: String, levelCount: Int = ShelfEntity.DEFAULT_LEVEL_COUNT, columnCount: Int = 1) {
        viewModelScope.launch {
            if (name.isNotBlank()) {
                repository.insertShelf(
                    ShelfEntity(
                        name = name,
                        levelCount = levelCount.coerceIn(1, ShelfEntity.MAX_LEVELS),
                        columnCount = columnCount.coerceIn(1, ShelfEntity.MAX_COLUMNS)
                    )
                )
            }
        }
    }

    /** Grava as estantes montadas por categoria, com "Desfazer". [onDone] recebe quantos livros ganharam lugar, ou null se nada foi gravado. */
    fun buildShelves(context: Context, plan: com.example.map.ShelfPlan, onDone: (Int?) -> Unit) {
        viewModelScope.launch {
            val placed = runCatching { undoable(if (plan.newShelves > 0) "Estantes montadas." else "Livros colocados nas estantes.", { n: Int -> n > 0 }, big = true) { repository.buildShelves(plan) } }.getOrNull()
            onDone(placed)
            if (placed != null) LoansWidgetProvider.requestUpdate(context)
        }
    }

    /**
     * Marca que o livro fica nesta célula da estante, criando a posição se ela ainda não existir e
     * ampliando a grade quando a célula está fora dela. O texto gravado é o mesmo que o mapa 3D lê.
     */
    fun placeBookOnCell(book: BookEntity, shelf: ShelfEntity, level: Int, column: Int) {
        viewModelScope.launch { repository.updateBook(book.copy(posicaoEstanteId = positionOn(shelf, level, column))) }
    }

    private suspend fun positionOn(shelf: ShelfEntity, level: Int, column: Int): Int {
        val grown = shelf.expandedToFit(level, column)
        if (grown != shelf && grown.hasValidLayout()) repository.updateShelf(grown)
        val coordinate = com.example.map.formatCellCoordinate(level, column, grown.columnCount)
        val existing = repository.getAllPositions().firstOrNull { position ->
            position.shelfId == shelf.id && com.example.map.cellOf(position) == com.example.map.ShelfCell(level, column)
        }
        return existing?.id ?: repository.insertPosition(
            ShelfPositionEntity(
                shelfId = shelf.id,
                coordinate = coordinate,
                accessibilityLevel = com.example.map.accessibilityForLevel(grown, level)
            )
        ).toInt()
    }

    /** Salva posição/medidas da estante na planta (mapa 3D). */
    fun updateShelfLayout(shelf: ShelfEntity) {
        if (!shelf.hasValidLayout()) return // o editor já recusa; nunca gravar algo que quebraria o backup
        viewModelScope.launch {
            repository.updateShelf(shelf)
        }
    }

    /** Salva o lugar de várias estantes na sala virtual. */
    fun updateShelfLayouts(shelves: List<ShelfEntity>) {
        if (shelves.any { !it.hasValidLayout() }) return
        viewModelScope.launch { repository.updateShelves(shelves) }
    }

    fun deleteShelf(shelf: ShelfEntity) {
        viewModelScope.launch {
            repository.deleteShelf(shelf)
        }
    }

    fun deletePosition(position: ShelfPositionEntity) {
        viewModelScope.launch {
            repository.deletePosition(position)
        }
    }

    // JTA Calculation Results Structure & Logic
    data class JtaAnalysis(
        val book: BookEntity,
        val classification: String,
        val justification: String,
        val recommendation: String,
        val level: String // "Crítica", "Média", "Baixa" or "Normal"
    )

    // ROOF Optimization Suggestions Engine
    data class RoofSuggestion(
        val book: BookEntity,
        val currentPosition: ShelfPositionEntity?,
        val recommendedPosition: ShelfPositionEntity,
        val reason: String
    )

    // Provider Factory for ViewModel
    class Factory(private val repository: LibraryRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(LibraryViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return LibraryViewModel(repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}

private const val TERMS_KEY = "bimestres"
