package com.example.desktop

import com.example.desk.DeskItem
import com.example.tools.ClassMove
import com.example.tools.NewYear
import com.example.tools.UndoStep
import com.example.desk.deskRefusal
import com.example.data.borrowerDeletionRefusal
import com.example.data.borrowerIn
import com.example.data.isOf
import com.example.data.duplicateRefusal
import com.example.data.linkLoans
import com.example.data.linkReservations
import com.example.data.BackupFormat
import com.example.data.BackupMerge
import com.example.data.MergeReport
import com.example.sync.LocalPhoto
import com.example.sync.SyncBase
import com.example.sync.SyncKey
import com.example.sync.SyncKind
import com.example.sync.SyncLibrary
import com.example.sync.SyncState
import com.example.sync.SyncStateStore
import com.example.sync.SyncView
import com.example.sync.SyncWrite
import com.example.sync.photoHash
import com.example.data.stampedSince
import com.example.data.withIdentity
import com.example.data.BackupPayload
import com.example.data.BackupSnapshot
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.data.ReservationEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.data.WeeklySuggestionEntity
import com.example.data.afterLoan
import com.example.data.afterReturn
import com.example.data.applyReturn
import com.example.data.bookDeletionRefusal
import com.example.data.loanDueDate
import com.example.data.penaltyBlockedUntil
import com.example.data.DEFAULT_OVERDUE_BLOCK_DAYS
import com.example.data.MAX_OVERDUE_BLOCK_DAYS
import com.example.data.OVERDUE_BLOCK_OFF
import com.example.data.sanitizeOverdueBlockDays
import com.example.data.DEFAULT_STUDENT_LOAN_DAYS
import com.example.data.DEFAULT_TEACHER_LOAN_DAYS
import com.example.data.loansDueOnClosedDays
import com.example.data.renewedDueDate
import com.example.data.loanClassLabel
import com.example.data.canChangeStatus
import com.example.data.promotionRefusal
import com.example.data.renewalRefusal
import com.example.data.reservationRefusal
import com.example.notice.reachedReservations
import com.example.summary.SummaryFinder
import com.example.summary.withFoundSummary
import com.example.summary.withSummaryOf
import com.example.summary.withWrittenSummary
import com.example.tools.InventoryMerge
import com.example.tools.InventoryState
import com.example.tools.SchoolRecords
import com.example.tools.WriteOffReason
import com.example.tools.afterRecovery
import com.example.tools.afterWriteOff
import com.example.tools.newWriteOff
import com.example.tools.writeOffRefusal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Properties

/** Todo o acervo em memória. As coleções são as mesmas do backup v2 do app Android. */
data class LibraryData(
    val books: List<BookEntity> = emptyList(),
    val loans: List<LoanEntity> = emptyList(),
    val borrowers: List<BorrowerEntity> = emptyList(),
    val reservations: List<ReservationEntity> = emptyList(),
    val shelves: List<ShelfEntity> = emptyList(),
    val positions: List<ShelfPositionEntity> = emptyList(),
    val suggestions: List<WeeklySuggestionEntity> = emptyList(),
    /** O inventário em andamento ou o último concluído. Fica num arquivo só dele; veja [LibraryStore.setInventory]. */
    val inventory: InventoryState? = null,
    /** Dias sem aula, metas de leitura e baixas. Vão no arquivo dos dados: uma baixa e o livro dela são gravados juntos. */
    val records: SchoolRecords = SchoolRecords.NONE
) {
    fun toSnapshot() = BackupSnapshot(books, loans, borrowers, reservations, shelves, positions, suggestions, inventory, records)

    companion object {
        fun from(s: BackupSnapshot) = LibraryData(s.books, s.loans, s.borrowers, s.reservations, s.shelves, s.shelfPositions, s.weeklySuggestions, s.inventory, s.records)

        fun from(payload: BackupPayload) = LibraryData(
            books = payload.books.orEmpty(),
            loans = payload.loans.orEmpty(),
            borrowers = payload.borrowers.orEmpty(),
            reservations = payload.reservations.orEmpty(),
            shelves = payload.shelves.orEmpty(),
            positions = payload.shelfPositions.orEmpty(),
            suggestions = payload.weeklySuggestions.orEmpty(),
            inventory = payload.inventoryState(),
            records = payload.schoolRecords() ?: SchoolRecords.NONE
        )
    }
}

open class StoreException(message: String) : Exception(message)

/** O arquivo de dados existe, mas não abre. Veja [DataRecovery]. */
class DamagedDataException(message: String) : StoreException(message)

/**
 * Armazenamento do EducLib para desktop. O arquivo de dados é um backup EducLib v2 válido, gravado
 * de forma atômica a cada alteração (com uma cópia `.bak` da versão anterior), e cifrado com a chave
 * deste computador ([LocalKeyStore], [LocalCrypto]): são dados de alunos, muitos menores de idade.
 * Para levar os dados ao celular ou a outro computador, use a cópia protegida ou o .json exportado.
 *
 * A sincronização com o celular grava de outra thread. Por isso toda função que confere uma regra e depois
 * grava é [Synchronized] inteira, e não só na gravação: a regra tem de valer para os dados que serão gravados.
 */
class LibraryStore(
    private val dataFile: Path,
    keys: LocalKeyStore = LocalKeyStore.forThisComputer(dataFile.toAbsolutePath().parent),
    private val clock: () -> Long = System::currentTimeMillis
) {
    val covers = PhotoFolder(dataFile.resolveSibling("capas"))
    /** Fotos de uma cópia sendo importada; some no fim, e o que sobrar de uma importação interrompida sai na abertura. */
    private val incoming: Path = dataFile.resolveSibling("fotos-importando")
    private val settingsFile: Path = dataFile.resolveSibling("configuracoes.properties")
    /** O inventário muda a cada livro conferido: num arquivo à parte, o leitor de código não espera o acervo inteiro ser regravado. */
    private val inventoryFile: Path = dataFile.resolveSibling("inventario.dat")
    private val sealed = SealedFiles.unlock(dataFile, keys)
    /** São fotos de alunos: cifradas, como os dados deles. */
    val readerPhotos = PhotoFolder(dataFile.resolveSibling("leitores"), sealed)
    /** Lida e gravada junto com os dados, no mesmo arquivo: veja [SyncMemory]. */
    private var syncMemory = SyncMemory()
    private val _data = MutableStateFlow(load())
    val data: StateFlow<LibraryData> = _data.asStateFlow()

    /**
     * Reservas que ganharam exemplar numa devolução e cujo leitor ainda não foi avisado. As devoluções do
     * modo balcão esperam aqui até alguém sair dele: o monitor não vê telefones nem abre o WhatsApp.
     */
    private val _reached = MutableStateFlow<Set<Int>>(emptySet())
    val reached: StateFlow<Set<Int>> = _reached.asStateFlow()

    fun dismissReached(ids: Set<Int>) = _reached.update { it - ids }

    var studentLoanDays: Long = DEFAULT_STUDENT_LOAN_DAYS
        private set
    var teacherLoanDays: Long = DEFAULT_TEACHER_LOAN_DAYS
        private set

    /** Dias de atraso em aberto antes de bloquear novos empréstimos e reservas; -1 desliga.
     * Declarado antes do init que lê os ajustes, para o valor lido não ser sobrescrito. */
    var overdueBlockDays: Int = DEFAULT_OVERDUE_BLOCK_DAYS
        private set

    init {
        loadSettings()
        incoming.toFile().deleteRecursively()
        // Arquivos de versões anteriores não têm identificadores: grava já, para que não mudem a cada abertura.
        val loaded = _data.value
        val identified = LibraryData.from(loaded.toSnapshot().withIdentity())
        if (identified != loaded) {
            save(identified)
            _data.value = identified
        }
    }

    private fun load(): LibraryData {
        // Um inventário que não abre não impede de usar a biblioteca.
        val inventory = runCatching { if (Files.exists(inventoryFile)) InventoryState.decode(sealed.read(inventoryFile)) else null }.getOrNull()
        if (!Files.exists(dataFile)) return LibraryData(inventory = inventory)
        val json = try {
            sealed.read(dataFile)
        } catch (e: StoreException) {
            throw DamagedDataException("${dataFile.fileName}: ${e.message}")
        }
        val payload = BackupFormat.fromJson(json) ?: throw DamagedDataException("O arquivo de dados ${dataFile.fileName} está danificado.")
        BackupFormat.validate(payload)?.let { throw DamagedDataException("Dados inválidos em ${dataFile.fileName}: $it") }
        syncMemory = SyncMemory.readFrom(json)
        return LibraryData.from(payload).sanitized().copy(inventory = inventory)
    }

    private fun loadSettings() {
        if (!Files.exists(settingsFile)) return
        val props = Properties().apply { Files.newInputStream(settingsFile).use { load(it) } }
        props.getProperty("student_loan_days")?.toLongOrNull()?.takeIf { it in 1..365 }?.let { studentLoanDays = it }
        props.getProperty("teacher_loan_days")?.toLongOrNull()?.takeIf { it in 1..365 }?.let { teacherLoanDays = it }
        props.getProperty("student_loan_limit")?.toIntOrNull()?.takeIf { it in 0..100 }?.let { studentLimit = it }
        overdueBlockDays = sanitizeOverdueBlockDays(props.getProperty("overdue_block_days")?.toIntOrNull())
    }

    @Synchronized
    fun setOverdueBlockDays(days: Int) {
        require(days == OVERDUE_BLOCK_OFF || days in 0..MAX_OVERDUE_BLOCK_DAYS) { "O bloqueio deve ficar entre 0 e $MAX_OVERDUE_BLOCK_DAYS dias, ou desligado." }
        overdueBlockDays = days
        saveSettings()
    }

    /** Livros que um aluno pode ter ao mesmo tempo; 0 é sem limite. */
    var studentLimit: Int = 0
        private set

    @Synchronized
    fun setLoanDays(student: Long, teacher: Long, limit: Int = studentLimit) {
        require(student in 1..365 && teacher in 1..365) { "Prazos devem ficar entre 1 e 365 dias." }
        require(limit in 0..100) { "O limite deve ficar entre 0 e 100." }
        studentLimit = limit
        studentLoanDays = student
        teacherLoanDays = teacher
        saveSettings()
    }

    private fun saveSettings() {
        val props = Properties().apply {
            setProperty("student_loan_days", studentLoanDays.toString())
            setProperty("teacher_loan_days", teacherLoanDays.toString())
            setProperty("student_loan_limit", studentLimit.toString())
            setProperty("overdue_block_days", overdueBlockDays.toString())
        }
        Files.createDirectories(settingsFile.parent)
        Files.newOutputStream(settingsFile).use { props.store(it, "EducLib desktop") }
    }

    /** Executa a ação e devolve como desfazê-la; null se ela não mudou nada. */
    @Synchronized
    fun undoable(message: String, big: Boolean = false, action: () -> Unit): UndoStep? {
        val before = _data.value
        action()
        val after = _data.value
        return if (after == before) null else UndoStep(message, before.toSnapshot(), after.toSnapshot(), big)
    }

    /** Volta ao estado anterior; false se algo mudou depois. */
    @Synchronized
    fun undo(step: UndoStep): Boolean {
        if (!step.stillApplies(_data.value.toSnapshot())) return false
        replaceWith { LibraryData.from(step.undone(it.toSnapshot(), syncMemory.bases.values, clock())) }
        return true
    }

    @Synchronized
    fun turnYear(moves: List<ClassMove>): NewYear {
        val d = _data.value
        val year = com.example.tools.turnYear(moves, d.borrowers, d.loans, d.reservations)
        commit { it.copy(borrowers = year.borrowers, loans = year.loans, reservations = year.reservations) }
        year.left.forEach { readerPhotos.remove(it.id) }
        return year
    }

    /** Aplica a mudança e grava; se a gravação falhar, nada muda em memória. */
    @Synchronized
    private fun commit(change: (LibraryData) -> LibraryData) = replaceWith { current ->
        LibraryData.from(change(current).toSnapshot().stampedSince(current.toSnapshot(), clock()))
    }

    @Synchronized
    private fun replaceWith(memory: (LibraryData, LibraryData) -> SyncMemory = { _, _ -> syncMemory }, change: (LibraryData) -> LibraryData) {
        val next = change(_data.value)
        val nextMemory = memory(_data.value, next)
        // Antes dos dados e da base da sincronização, que vão juntas: se faltar luz no meio, a base nunca fala de uma conferência que não está aqui.
        if (next.inventory != _data.value.inventory) saveInventory(next.inventory)
        save(next, nextMemory)
        _data.value = next
        syncMemory = nextMemory
        // Desfazer a devolução, emprestar ou cancelar a reserva tira o aviso que esperava.
        if (_reached.value.isNotEmpty()) {
            val ready = reachedReservations(emptyList(), next.books, next.reservations).map { it.id }.toSet()
            _reached.update { it intersect ready }
        }
    }

    private fun save(data: LibraryData, memory: SyncMemory = syncMemory) {
        Files.createDirectories(dataFile.toAbsolutePath().parent)
        val json = memory.attachTo(BackupFormat.toJson(data.copy(inventory = null).toSnapshot(), createdAt = clock()))
        val tmp = dataFile.resolveSibling(dataFile.fileName.toString() + ".tmp")
        writeThrough(tmp, sealed.seal(json))
        if (Files.exists(dataFile)) Files.copy(dataFile, dataFile.resolveSibling(dataFile.fileName.toString() + ".bak"), StandardCopyOption.REPLACE_EXISTING)
        try {
            Files.move(tmp, dataFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(tmp, dataFile, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun saveInventory(state: InventoryState?) {
        Files.createDirectories(inventoryFile.toAbsolutePath().parent)
        val tmp = inventoryFile.resolveSibling("inventario.tmp")
        writeThrough(tmp, sealed.seal(state?.encode().orEmpty()))
        try {
            Files.move(tmp, inventoryFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(tmp, inventoryFile, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /** Guarda o que a pessoa fez no inventário que estava na tela ([shown]), sem perder o que uma sincronização trouxe no meio. */
    @Synchronized
    fun setInventory(shown: InventoryState?, next: InventoryState?) {
        val state = InventoryMerge.edit(shown, next, _data.value.inventory)
        if (state == _data.value.inventory) return
        saveInventory(state)
        _data.value = _data.value.copy(inventory = state)
    }

    private fun <T : Any> nextId(items: List<T>, id: (T) -> Int) = (items.maxOfOrNull(id) ?: 0) + 1

    /** O livro excluído continua no histórico: reaproveitar o número daria esse histórico ao livro novo. */
    private fun nextBookId(d: LibraryData) = maxOf(
        nextId(d.books) { it.id }, nextId(d.loans) { it.bookId }, nextId(d.reservations) { it.bookId }, nextId(d.suggestions) { it.bookId }
    )

    // ---------------------------------------------------------------- Livros

    @Synchronized
    fun saveBook(book: BookEntity): Int {
        val title = book.title.trim()
        val author = book.author.trim()
        if (title.isEmpty() || author.isEmpty()) throw StoreException("Informe título e autoria.")
        if (book.totalQuantity < 0 || book.availableQuantity !in 0..book.totalQuantity) {
            throw StoreException("A quantidade disponível deve ficar entre 0 e o total de exemplares.")
        }
        var savedId = book.id
        commit { d ->
            if (book.id == 0) {
                savedId = nextBookId(d)
                d.copy(books = d.books + book.copy(id = savedId, title = title, author = author))
            } else {
                // A ficha aberta guarda o livro de antes: o resumo que chegou no meio fica.
                d.copy(books = d.books.map { if (it.id == book.id) book.copy(title = title, author = author).withSummaryOf(it) else it })
            }
        }
        if (book.id == 0) covers.remove(savedId)
        return savedId
    }

    /** As buscas de resumo pedidas pela ficha do livro. Trocado nos testes, para não ir à internet. */
    internal var summaries = SummaryFinder { book, text -> withContext(Dispatchers.IO) { fillSummary(book, text) } }

    /** Guarda o resumo que alguém escreveu; em branco, tira o que havia. */
    fun writeSummary(bookId: Int, text: String) = commit { d -> d.copy(books = d.books.map { if (it.id == bookId) it.withWrittenSummary(text) else it }) }

    /** Guarda o resumo que a internet trouxe para [searched]. Não conta como edição: ninguém mexeu no cadastro. */
    @Synchronized
    fun fillSummary(searched: BookEntity, text: String) {
        val found = _data.value.books.firstOrNull { it.id == searched.id }?.withFoundSummary(searched, text) ?: return
        replaceWith { d -> d.copy(books = d.books.map { if (it.id == found.id) found else it }) }
    }

    /** Ajusta o total de exemplares mantendo os emprestados (disponível = total − emprestados). */
    fun availableFor(bookId: Int, newTotal: Int): Int {
        val lent = _data.value.loans.filter { it.bookId == bookId && it.returnDate == null }.sumOf { it.quantity }
        if (newTotal < lent) throw StoreException("Há $lent exemplar(es) emprestado(s); o total não pode ser menor que isso.")
        return newTotal - lent
    }

    @Synchronized
    fun deleteBook(bookId: Int) {
        val d = _data.value
        val book = d.books.firstOrNull { it.id == bookId } ?: return
        bookDeletionRefusal(book, d.loans)?.let { throw StoreException(it) }
        commit { it.copy(books = it.books.filterNot { b -> b.id == bookId }, reservations = it.reservations.filterNot { r -> r.bookId == bookId }) }
    }

    // ---------------------------------------------------------------- Leitores

    @Synchronized
    fun saveBorrower(borrower: BorrowerEntity): Int {
        val name = borrower.name.trim()
        if (name.isEmpty()) throw StoreException("Informe o nome do leitor.")
        val d = _data.value
        duplicateRefusal(borrower.copy(name = name), d.borrowers)?.let { throw StoreException(it) }
        var savedId = borrower.id
        commit { cur ->
            if (borrower.id == 0) {
                // Quem foi excluído continua no histórico: reaproveitar o número daria esse histórico ao novo leitor.
                savedId = maxOf(nextId(cur.borrowers) { it.id }, (cur.loans.maxOfOrNull { it.borrowerId ?: 0 } ?: 0) + 1, (cur.reservations.maxOfOrNull { it.borrowerId ?: 0 } ?: 0) + 1)
                cur.copy(borrowers = cur.borrowers + borrower.copy(id = savedId, name = name))
            } else {
                cur.copy(
                    borrowers = cur.borrowers.map { if (it.id == borrower.id) borrower.copy(name = name) else it },
                    loans = cur.loans.map { if (it.borrowerId == borrower.id) it.copy(borrowerName = name) else it },
                    reservations = cur.reservations.map { if (it.borrowerId == borrower.id) it.copy(borrowerName = name) else it }
                )
            }
        }
        if (borrower.id == 0) readerPhotos.remove(savedId)
        return savedId
    }

    /**
     * Cadastra de uma vez os alunos de uma planilha, numa gravação só (o arquivo de dados continua cifrado).
     * Quem ficaria igual a um cadastro existente é pulado. Devolve quantos entraram.
     */
    @Synchronized
    fun importBorrowers(borrowers: List<BorrowerEntity>): Int {
        val addedIds = ArrayList<Int>()
        commit { cur ->
            addedIds.clear()
            var nextId = maxOf(nextId(cur.borrowers) { it.id }, (cur.loans.maxOfOrNull { it.borrowerId ?: 0 } ?: 0) + 1, (cur.reservations.maxOfOrNull { it.borrowerId ?: 0 } ?: 0) + 1)
            val all = cur.borrowers.toMutableList()
            for (b in borrowers) {
                val name = b.name.trim()
                if (name.isEmpty()) continue
                val candidate = b.copy(id = nextId, name = name)
                if (duplicateRefusal(candidate, all) != null) continue
                all.add(candidate); addedIds.add(nextId); nextId++
            }
            cur.copy(borrowers = all)
        }
        // Como no cadastro manual: uma foto de quem já usou este número não passa para o aluno novo.
        addedIds.forEach { readerPhotos.remove(it) }
        return addedIds.size
    }

    @Synchronized
    fun deleteBorrower(borrowerId: Int) {
        val d = _data.value
        val borrower = d.borrowers.firstOrNull { it.id == borrowerId } ?: return
        borrowerDeletionRefusal(borrower, d.loans)?.let { throw StoreException(it) }
        commit { it.copy(borrowers = it.borrowers.filterNot { b -> b.id == borrowerId }) }
    }

    fun clearBlock(borrowerId: Int) = commit { d ->
        d.copy(borrowers = d.borrowers.map { if (it.id == borrowerId) it.copy(blockedUntil = null) else it })
    }

    // ---------------------------------------------------------------- Empréstimos

    fun lend(bookId: Int, borrowerId: Int, quantity: Int = 1) = lendAll(listOf(DeskItem(bookId, quantity)), borrowerId)

    /** Empresta vários livros numa gravação só: se um for recusado, nenhum sai. */
    @Synchronized
    fun lendAll(items: List<DeskItem>, borrowerId: Int) {
        val now = clock()
        val d = _data.value
        val borrower = d.borrowers.firstOrNull { it.id == borrowerId } ?: throw StoreException("Leitor não encontrado.")
        deskRefusal(items, borrower, d.books, d.loans, now, studentLimit, d.reservations, overdueBlockDays)?.let { throw StoreException(it) }
        commit { it.withLoans(items, borrower, now) }
    }

    /** Grava os empréstimos; quem leva o livro sai da fila dele. */
    private fun LibraryData.withLoans(items: List<DeskItem>, borrower: BorrowerEntity, now: Long): LibraryData {
        val borrowerClass = borrower.loanClassLabel()
        val leftQueue = copy(reservations = reservations.filterNot { r ->
            r.status != ReservationEntity.STATUS_REJECTED && items.any { it.bookId == r.bookId } && r.isOf(borrower)
        })
        return items.fold(leftQueue) { cur, item ->
            val book = cur.books.first { it.id == item.bookId }
            val loan = LoanEntity(
                id = nextId(cur.loans) { it.id },
                bookId = book.id,
                bookTitle = book.title,
                bookAuthor = book.author,
                borrowerName = borrower.name,
                borrowerClass = borrowerClass,
                loanDate = now,
                dueDate = loanDueDate(borrowerClass, now, studentLoanDays, teacherLoanDays, records.calendar),
                quantity = item.quantity,
                borrowerId = borrower.id
            )
            cur.copy(loans = cur.loans + loan, books = cur.books.map { if (it.id == book.id) it.afterLoan(item.quantity, now) else it })
        }
    }

    // ---------------------------------------------------------------- Reservas

    /** Põe o leitor na fila do livro, com as mesmas regras do app Android. Devolve o número da reserva. */
    @Synchronized
    fun reserve(bookId: Int, borrowerId: Int): Int {
        val now = clock()
        val d = _data.value
        val book = d.books.firstOrNull { it.id == bookId }
        val borrower = d.borrowers.firstOrNull { it.id == borrowerId }
        reservationRefusal(book, borrower, d.reservations, d.loans, now, overdueBlockDays)?.let { throw StoreException(it) }
        var id = 0
        commit { cur ->
            id = nextId(cur.reservations) { it.id }
            cur.copy(
                reservations = cur.reservations + ReservationEntity(
                    id = id, bookId = book!!.id, bookTitle = book.title, borrowerName = borrower!!.name,
                    borrowerClass = borrower.loanClassLabel(), requestDate = now, borrowerId = borrower.id
                )
            )
        }
        return id
    }

    /** Aprova ou rejeita uma reserva que está esperando. */
    @Synchronized
    fun setReservationStatus(reservationId: Int, status: String) {
        val current = _data.value.reservations.firstOrNull { it.id == reservationId } ?: throw StoreException("Esta reserva não existe mais.")
        if (!canChangeStatus(current.status, status)) throw StoreException("Só uma reserva que está esperando pode ser aprovada ou rejeitada.")
        commit { d -> d.copy(reservations = d.reservations.map { if (it.id == reservationId) it.copy(status = status) else it }) }
    }

    /**
     * Transforma a reserva em empréstimo e tira a reserva da fila numa gravação só. Respeita a ordem
     * da fila e as regras do balcão.
     */
    @Synchronized
    fun promoteReservation(reservationId: Int) {
        val now = clock()
        val d = _data.value
        val reservation = d.reservations.firstOrNull { it.id == reservationId } ?: throw StoreException("Esta reserva não existe mais.")
        val reader = reservation.borrowerIn(d.borrowers)
            ?: throw StoreException("Não foi possível saber de quem é esta reserva. Empreste pelo balcão, escolhendo o leitor.")
        val book = d.books.firstOrNull { it.id == reservation.bookId }
        promotionRefusal(reservation, book, reader, now, d.reservations, d.loans, overdueBlockDays)?.let { throw StoreException(it) }
        val items = listOf(DeskItem(reservation.bookId))
        deskRefusal(items, reader, d.books, d.loans, now, studentLimit, overdueBlockDays = overdueBlockDays)?.let { throw StoreException(it) }
        commit { cur ->
            cur.withLoans(items, reader, now).let { it.copy(reservations = it.reservations.filterNot { r -> r.id == reservationId }) }
        }
    }

    fun cancelReservation(reservationId: Int) = commit { d -> d.copy(reservations = d.reservations.filterNot { it.id == reservationId }) }

    fun returnLoan(loanId: Int, quantity: Int = -1) = commitReturns(listOf(loanId to quantity))

    /** Devolve vários empréstimos inteiros numa gravação só. */
    fun returnAll(loanIds: List<Int>) = commitReturns(loanIds.distinct().map { it to -1 })

    @Synchronized
    private fun commitReturns(returns: List<Pair<Int, Int>>) {
        val now = clock()
        if (returns.isEmpty()) throw StoreException("Escolha pelo menos um livro.")
        val before = _data.value.books
        commit { start -> returns.fold(start) { cur, (id, quantity) -> cur.afterReturn(id, quantity, now) } }
        val after = _data.value
        _reached.update { it + reachedReservations(before, after.books, after.reservations).map { r -> r.id } }
    }

    private fun LibraryData.afterReturn(loanId: Int, quantity: Int, now: Long): LibraryData {
        val loan = loans.firstOrNull { it.id == loanId } ?: throw StoreException("Empréstimo não encontrado.")
        val outcome = loan.applyReturn(quantity, now) ?: throw StoreException("“${loan.bookTitle}” já foi devolvido.")
        var updated = loans.map { if (it.id == loanId) outcome.updatedLoan else it }
        outcome.returnedRecord?.let { updated = updated + it.copy(id = nextId(updated) { l -> l.id }) }
        return copy(
            loans = updated,
            books = books.map { if (it.id == loan.bookId) it.afterReturn(outcome.returnedQuantity) else it },
            borrowers = loan.borrowerIn(borrowers).let { owner -> borrowers.map { b ->
                if (b.id != owner?.id) b
                else penaltyBlockedUntil(loan, now, b.blockedUntil, now)?.let { b.copy(blockedUntil = it) } ?: b
            } }
        )
    }

    // ---------------------------------------------------------------- Calendário, metas e baixas

    /** [change] recebe as anotações de agora: a sincronização pode ter trazido outras desde que a tela abriu. */
    fun editRecords(change: (SchoolRecords, Long) -> SchoolRecords) = commit { it.copy(records = change(it.records, clock())) }

    /** Passa para o próximo dia de aula os prazos que caem em dia sem aula. Devolve quantos mudaram. */
    @Synchronized
    fun moveDueDates(): Int {
        val moved = loansDueOnClosedDays(_data.value.loans, _data.value.records.calendar, clock()).associate { (loan, due) -> loan.id to due }
        if (moved.isNotEmpty()) commit { d -> d.copy(loans = d.loans.map { l -> moved[l.id]?.let { l.copy(dueDate = it) } ?: l }) }
        return moved.size
    }

    /** Tira do acervo exemplares que estão na biblioteca. */
    @Synchronized
    fun writeOff(bookId: Int, copies: Int, reason: WriteOffReason, note: String) {
        val book = _data.value.books.firstOrNull { it.id == bookId }
        writeOffRefusal(book, copies)?.let { throw StoreException(it) }
        commit { it.withWriteOff(book!!, copies, reason, note) }
    }

    /** O livro se perdeu ou estragou com o leitor: encerra o empréstimo desses exemplares e tira do acervo, numa gravação só. */
    @Synchronized
    fun writeOffLoan(loanId: Int, copies: Int, reason: WriteOffReason, note: String) {
        val loan = _data.value.loans.firstOrNull { it.id == loanId && it.returnDate == null } ?: throw StoreException("Este empréstimo já foi encerrado.")
        if (copies !in 1..loan.quantity) throw StoreException("Diga de 1 a ${loan.quantity}.")
        val now = clock()
        commit { d ->
            val returned = d.afterReturn(loanId, copies, now)
            returned.withWriteOff(returned.books.first { it.id == loan.bookId }, copies, reason, note)
        }
    }

    private fun LibraryData.withWriteOff(book: BookEntity, copies: Int, reason: WriteOffReason, note: String) = copy(
        books = books.map { if (it.id == book.id) it.afterWriteOff(copies) else it }, records = records.with(newWriteOff(book, copies, reason, note, clock()))
    )

    /** O exemplar apareceu ou foi consertado: volta a contar, e a baixa sai da lista. */
    @Synchronized
    fun recoverWriteOff(uid: String) {
        val d = _data.value
        val item = d.records.activeWriteOffs.firstOrNull { it.uid == uid } ?: throw StoreException("Esta baixa já foi desfeita.")
        val book = d.books.firstOrNull { it.uid == item.bookUid } ?: throw StoreException("“${item.title}” não está mais no acervo. Cadastre o livro de novo.")
        commit { it.copy(books = it.books.map { b -> if (b.id == book.id) b.afterRecovery(item.copies) else b }, records = it.records.without(item, clock())) }
    }

    /** Dá mais uma semana de prazo, com a mesma regra do app Android (veja [renewalRefusal]). */
    @Synchronized
    fun renewLoan(loanId: Int) {
        val d = _data.value
        val loan = d.loans.firstOrNull { it.id == loanId } ?: throw StoreException("Empréstimo não encontrado.")
        renewalRefusal(loan, d.books.firstOrNull { it.id == loan.bookId }, loan.borrowerIn(d.borrowers), d.reservations, clock())
            ?.let { throw StoreException(it) }
        commit { cur -> cur.copy(loans = cur.loans.map { if (it.id == loanId) it.copy(dueDate = renewedDueDate(it.dueDate, cur.records.calendar)) else it }) }
    }

    // ---------------------------------------------------------------- Estantes

    @Synchronized
    fun saveShelf(shelf: ShelfEntity): Int {
        if (shelf.name.isBlank()) throw StoreException("Informe o nome da estante.")
        if (!shelf.hasValidLayout()) throw StoreException("Medidas inválidas: use números finitos, medidas até ${ShelfEntity.MAX_DIMENSION_M.toInt()} m, 1 a ${ShelfEntity.MAX_LEVELS} prateleiras e 1 a ${ShelfEntity.MAX_COLUMNS} colunas.")
        var savedId = shelf.id
        commit { d ->
            if (shelf.id == 0) {
                savedId = nextId(d.shelves) { it.id }
                d.copy(shelves = d.shelves + shelf.copy(id = savedId, name = shelf.name.trim()))
            } else {
                d.copy(shelves = d.shelves.map { if (it.id == shelf.id) shelf else it })
            }
        }
        return savedId
    }

    /** Guarda o lugar novo de várias estantes de uma vez, para a sala não passar por um meio-termo. */
    fun saveShelves(shelves: List<ShelfEntity>) {
        shelves.firstOrNull { !it.hasValidLayout() }?.let { throw StoreException("Medidas inválidas em “${it.name}”.") }
        val byId = shelves.associateBy { it.id }
        commit { d -> d.copy(shelves = d.shelves.map { byId[it.id] ?: it }) }
    }

    /** Cria as estantes do plano e põe os livros nelas de uma vez só. Devolve quantos ganharam lugar. */
    @Synchronized
    fun buildShelves(plan: com.example.map.ShelfPlan): Int {
        val was = _data.value.books.associate { it.id to it.posicaoEstanteId }
        commit { LibraryData.from(plan.applyTo(it.toSnapshot(), clock())) }
        return _data.value.books.count { it.posicaoEstanteId != was[it.id] }
    }

    /** O número da posição desta prateleira, criada agora se ainda não existir. */
    @Synchronized
    fun positionFor(shelfId: Int, cell: com.example.map.ShelfCell): Int {
        val shelf = _data.value.shelves.firstOrNull { it.id == shelfId } ?: throw StoreException("Estante não encontrada.")
        return com.example.map.findPositionForCell(_data.value.positions, shelf, cell)?.id
            ?: addPosition(shelfId, com.example.map.formatCellCoordinate(cell.level, cell.column, shelf.columnCount), com.example.map.accessibilityForLevel(shelf, cell.level))
    }

    fun deleteShelf(shelfId: Int) = commit { d ->
        val removed = d.positions.filter { it.shelfId == shelfId }.map { it.id }.toSet()
        d.copy(
            shelves = d.shelves.filterNot { it.id == shelfId },
            positions = d.positions.filterNot { it.shelfId == shelfId },
            books = d.books.map { if (it.posicaoEstanteId in removed) it.copy(posicaoEstanteId = null) else it }
        )
    }

    @Synchronized
    fun addPosition(shelfId: Int, coordinate: String, accessibilityLevel: Int): Int {
        if (coordinate.isBlank()) throw StoreException("Informe a posição.")
        if (_data.value.shelves.none { it.id == shelfId }) throw StoreException("Estante não encontrada.")
        var id = 0
        commit { d ->
            id = nextId(d.positions) { it.id }
            d.copy(positions = d.positions + ShelfPositionEntity(id = id, shelfId = shelfId, accessibilityLevel = accessibilityLevel.coerceIn(1, 3), coordinate = coordinate.trim()))
        }
        return id
    }

    fun deletePosition(positionId: Int) = commit { d ->
        d.copy(
            positions = d.positions.filterNot { it.id == positionId },
            books = d.books.map { if (it.posicaoEstanteId == positionId) it.copy(posicaoEstanteId = null) else it }
        )
    }

    @Synchronized
    fun placeBook(bookId: Int, positionId: Int?) {
        if (positionId != null && _data.value.positions.none { it.id == positionId }) throw StoreException("Posição não encontrada.")
        commit { d -> d.copy(books = d.books.map { if (it.id == bookId) it.copy(posicaoEstanteId = positionId) else it }) }
    }

    // ---------------------------------------------------------------- Backup

    fun writeProtected(password: String, output: java.io.OutputStream) = PortableCopy.writeProtected(password, _data.value.toSnapshot(), covers, readerPhotos, output)

    /** Grava ao lado e só troca [file] no fim: se faltar espaço no meio, a cópia que já estava lá continua boa. */
    fun saveProtected(password: String, file: Path) = replaceFile(file) { writeProtected(password, it) }

    /** Troca tudo pela cópia, fotos inclusive. Se as fotos não puderem ser lidas, nada muda. */
    fun restore(copy: OpenedCopy) = withPhotosOf(copy) { newCovers, newReaders ->
        importBackup(copy.payload)
        covers.replaceAll(newCovers)
        if ((copy.payload.formatVersion ?: 1) >= BackupFormat.CURRENT_FORMAT_VERSION) readerPhotos.replaceAll(newReaders)
    }

    /**
     * Traz as fotos da cópia para uma pasta ao lado, fora da trava porque pode demorar, e só então chama [use]
     * para gravar tudo de uma vez.
     */
    private fun <T> withPhotosOf(copy: OpenedCopy, use: (PhotoFolder, PhotoFolder) -> T): T {
        incoming.toFile().deleteRecursively()
        try {
            val newCovers = PhotoFolder(incoming.resolve("capas")); val newReaders = PhotoFolder(incoming.resolve("leitores"), sealed)
            copy.extract(newCovers, newReaders)
            return synchronized(this) { use(newCovers, newReaders) }
        } finally {
            incoming.toFile().deleteRecursively()
        }
    }

    /** O .json para levar a outro lugar. Lança [com.example.data.BackupTooBigException] acima do que o EducLib abre. */
    fun exportJson(): String = BackupFormat.toFile(_data.value.toSnapshot(), createdAt = clock()).toString(Charsets.UTF_8)

    fun saveJson(file: Path) = replaceFile(file) { it.write(exportJson().toByteArray()) }

    /** A cópia diária: o mesmo conteúdo do .json, cifrado com a chave deste computador. */
    fun sealedCopy(): ByteArray = sealed.seal(BackupFormat.toJson(_data.value.toSnapshot(), createdAt = clock()))

    /** Abre uma cópia diária deste computador (para [PortableCopy.open]). */
    fun openLocalCopy(bytes: ByteArray): String = sealed.open(bytes)

    /** Relatório CSV dos empréstimos em atraso na data atual do relógio do store. */
    fun overdueLoansCsv(): String = com.example.data.LoanReport.overdueLoansCsv(_data.value.loans, clock())

    /** Substitui todos os dados pelos do backup (mesma regra da restauração v2 do Android). */
    @Synchronized
    fun importBackup(payload: BackupPayload) {
        BackupFormat.validate(payload)?.let { throw StoreException(it) }
        val version = payload.formatVersion ?: 1
        // O que não está na cópia não foi apagado por ninguém: sem as bases, a próxima sincronização só soma.
        replaceWith(memory = { _, _ -> SyncMemory() }) { cur ->
            val next = if (version >= BackupFormat.CURRENT_FORMAT_VERSION) LibraryData.from(payload)
            else cur.copy(books = payload.books.orEmpty(), loans = payload.loans.orEmpty())
            // Uma cópia sem inventário não diz que ele acabou: o daqui continua. O mesmo para o calendário, as metas e as baixas.
            LibraryData.from(next.sanitized().toSnapshot().withIdentity()).let { if (it.inventory == null) it.copy(inventory = cur.inventory) else it }
                .let { if (payload.schoolRecords() == null) it.copy(records = cur.records) else it }
        }
    }

    /** O que aconteceria ao juntar a cópia, sem gravar nada. */
    fun previewMerge(payload: BackupPayload): MergeReport =
        BackupMerge.merge(_data.value.toSnapshot(), payload.withoutPhotos(), preferIncoming = false, now = clock()).report

    /** Junta a cópia aos dados deste computador sem apagar nada; veja [BackupMerge]. */
    fun mergeBackup(payload: BackupPayload, preferIncoming: Boolean): MergeReport = mergeBackup(OpenedCopy(payload), preferIncoming)

    /**
     * As fotos da cópia só entram onde o registro dela venceu ou onde não havia foto.
     */
    fun mergeBackup(copy: OpenedCopy, preferIncoming: Boolean): MergeReport = withPhotosOf(copy) { newCovers, newReaders ->
        val before = _data.value
        val merged = BackupMerge.merge(before.toSnapshot(), copy.payload.withoutPhotos(), preferIncoming, clock())
        replaceWith(memory = { old, new -> syncMemory.renamed(old.toSnapshot(), new.toSnapshot()) }) { LibraryData.from(merged.snapshot).sanitized() }
        fun PhotoFolder.take(photos: PhotoFolder, ids: Map<Int, Int>, won: Set<Int>, known: Set<Int>) {
            // Um número novo pode ter ficado com a foto de um cadastro excluído.
            ids.values.filter { it !in known }.forEach(::remove)
            photos.ids().forEach { id -> ids[id]?.let { if (it in won || find(it) == null) take(it, photos.file(id)) } }
        }
        covers.take(newCovers, merged.bookIds, merged.booksFromCopy, before.books.map { it.id }.toSet())
        readerPhotos.take(newReaders, merged.readerIds, merged.readersFromCopy, before.borrowers.map { it.id }.toSet())
        merged.report
    }

    // ---------------------------------------------------------------- Sincronização com o celular

    private val syncFile: Path = dataFile.resolveSibling("sincronizacao.dat")

    /** Identidade deste computador e celulares pareados, cifrados com a mesma chave dos dados. */
    val syncState: SyncStateStore = object : SyncStateStore {
        override fun load(): SyncState = synchronized(this) {
            if (Files.exists(syncFile)) SyncState.decode(sealed.read(syncFile)) else SyncState.create().also(::save)
        }

        override fun save(state: SyncState): Unit = synchronized(this) {
            Files.createDirectories(syncFile.toAbsolutePath().parent)
            val tmp = syncFile.resolveSibling("sincronizacao.tmp")
            Files.write(tmp, sealed.seal(state.encode()))
            try {
                Files.move(tmp, syncFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(tmp, syncFile, StandardCopyOption.REPLACE_EXISTING)
            }
            forgetBasesExcept(state.peers.map { it.fingerprint }.toSet())
        }
    }

    /** Esquece o que se sabia de aparelhos que não estão mais pareados. */
    @Synchronized
    private fun forgetBasesExcept(peers: Set<String>) {
        if (syncMemory.bases.keys.any { it !in peers }) replaceWith(memory = { _, _ -> syncMemory.onlyFor(peers) }) { it }
    }

    /** Guarda ou tira (null) a capa. Tirar fica registrado, para a sincronização não trazer a capa de volta. */
    @Synchronized
    fun setCover(bookId: Int, bytes: ByteArray?) {
        val key = _data.value.books.firstOrNull { it.id == bookId }?.let { SyncKey(SyncKind.BOOK, it.uid) } ?: return
        if (covers.read(bookId).contentEquals(bytes)) return
        setPhoto(key, bookId, bytes)
        // Trocar a capa é editar o livro, como no celular: uma exclusão feita lá sem ver a capa nova não o apaga.
        replaceWith { d -> d.copy(books = d.books.map { if (it.id == bookId) it.copy(updatedAt = clock()) else it }) }
    }

    /** Muda, por livro, quando a capa troca: o cadastro pode continuar o mesmo. */
    private val _coverChanges = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val coverChanges: StateFlow<Map<Int, Int>> = _coverChanges.asStateFlow()

    /** Dá a capa a um livro que ainda está sem; false se ele já tem ou saiu. Não conta como edição: ninguém mexeu no cadastro. */
    @Synchronized
    fun fillCover(bookId: Int, bytes: ByteArray): Boolean {
        val key = _data.value.books.firstOrNull { it.id == bookId }?.let { SyncKey(SyncKind.BOOK, it.uid) } ?: return false
        if (covers.find(bookId) != null) return false
        setPhoto(key, bookId, bytes)
        return true
    }

    @Synchronized
    private fun setPhoto(key: SyncKey, id: Int, bytes: ByteArray?) {
        val folder = folderOf(key)
        val had = folder.find(id) != null
        // O registro de que a foto foi tirada vem antes de apagar o arquivo: se algo falhar no meio, a foto continua aqui.
        if (bytes == null && had) replaceWith(memory = { _, _ -> syncMemory.photoRemoved(key, true) }) { it }
        if (bytes != null) folder.save(id, bytes) else folder.remove(id)
        if (key.kind == SyncKind.BOOK) _coverChanges.value = _coverChanges.value + (id to (_coverChanges.value[id] ?: 0) + 1)
        if (bytes != null && key in syncMemory.removedPhotos) replaceWith(memory = { _, _ -> syncMemory.photoRemoved(key, false) }) { it }
    }

    /**
     * Cifra as fotos de leitores que as versões até a 1.9 deixaram abertas. Pode demorar na primeira vez: é chamado fora
     * da thread da tela, e a trava é de uma foto por vez para o programa continuar respondendo. Uma que falhar fica como
     * está e é tentada na próxima abertura. Devolve quantas cifrou.
     */
    fun sealOldPhotos(): Int {
        synchronized(this) { runCatching { readerPhotos.removeLeftovers() } }
        return readerPhotos.ids().count { id -> synchronized(this) { runCatching { readerPhotos.sealOld(id) }.getOrDefault(false) } }
    }

    private fun folderOf(key: SyncKey) = if (key.kind == SyncKind.BOOK) covers else readerPhotos

    private fun photoOwners(data: LibraryData): Map<SyncKey, Int> =
        data.books.associate { SyncKey(SyncKind.BOOK, it.uid) to it.id } + data.borrowers.associate { SyncKey(SyncKind.READER, it.uid) to it.id }

    /** Os dados vistos pela sincronização. Tudo sincronizado com o resto do store: a tela pode editar ao mesmo tempo. */
    val syncLibrary: SyncLibrary = object : SyncLibrary {
        override fun read(peer: String): SyncView = synchronized(this@LibraryStore) { SyncView(_data.value.toSnapshot(), syncMemory.base(peer)) }

        override fun <T> update(peer: String, change: (SyncView) -> SyncWrite<T>): T = synchronized(this@LibraryStore) {
            val before = _data.value
            val write = change(read(peer))
            val after = if (write.data == before.toSnapshot()) before else LibraryData.from(write.data).sanitized()
            val memory = syncMemory.renamed(before.toSnapshot(), after.toSnapshot()).let { m -> write.base?.let { m.with(peer, it) } ?: m }
            replaceWith(memory = { _, _ -> memory }) { after }
            // A foto de quem saiu sai junto; e um número novo pode ter ficado com a foto de um cadastro excluído.
            fun PhotoFolder.clean(old: List<Int>, new: List<Int>) = ((old - new.toSet()) + (new - old.toSet())).forEach(::remove)
            covers.clean(before.books.map { it.id }, after.books.map { it.id })
            readerPhotos.clean(before.borrowers.map { it.id }, after.borrowers.map { it.id })
            write.result
        }

        override fun photos(): Map<SyncKey, LocalPhoto> {
            val (owners, removed) = synchronized(this@LibraryStore) { photoOwners(_data.value) to syncMemory.removedPhotos }
            return owners.mapNotNull { (key, id) ->
                val bytes = folderOf(key).read(id)
                when {
                    bytes != null -> key to LocalPhoto(photoHash(bytes))
                    key in removed -> key to LocalPhoto(null, removed = true)
                    else -> null
                }
            }.toMap()
        }

        override fun readPhoto(key: SyncKey): ByteArray? = photoOwners(_data.value)[key]?.let { folderOf(key).read(it) }

        override fun replacePhoto(key: SyncKey, expected: String?, bytes: ByteArray?): Boolean = synchronized(this@LibraryStore) {
            val id = photoOwners(_data.value)[key] ?: return false
            if (folderOf(key).read(id)?.let(::photoHash) != expected) return false
            setPhoto(key, id, bytes)
            true
        }
    }

    private fun BackupPayload.withoutPhotos() = copy(books = books?.map { it.copy(photoPath = null) })

    /** Fotos de outro aparelho não existem aqui; vínculos de posição órfãos são descartados. */
    private fun LibraryData.sanitized(): LibraryData {
        val positionIds = positions.map { it.id }.toSet()
        return copy(
            loans = linkLoans(loans, borrowers),
            reservations = linkReservations(reservations, borrowers),
            books = books.map { b ->
                val photo = b.photoPath?.takeIf { runCatching { Files.exists(Path.of(it)) }.getOrDefault(false) }
                val pos = b.posicaoEstanteId?.takeIf { it in positionIds }
                if (photo != b.photoPath || pos != b.posicaoEstanteId) b.copy(photoPath = photo, posicaoEstanteId = pos) else b
            }
        )
    }
}

/** Só volta depois que o conteúdo está no disco: numa queda de energia, trocar por um arquivo ainda na memória deixaria zeros. */
internal fun writeThrough(file: Path, bytes: ByteArray) {
    java.nio.channels.FileChannel.open(file, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING, java.nio.file.StandardOpenOption.WRITE).use {
        val buffer = java.nio.ByteBuffer.wrap(bytes)
        while (buffer.hasRemaining()) it.write(buffer)
        it.force(true)
    }
}

/** Escreve um arquivo escolhido pela pessoa sem estragar o que já tinha esse nome se algo falhar no meio. */
internal fun replaceFile(file: Path, write: (java.io.OutputStream) -> Unit) {
    val staging = Files.createTempFile(file.toAbsolutePath().parent, "educlib-", ".parcial")
    try {
        Files.newOutputStream(staging).buffered().use(write)
        Files.move(staging, file, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        Files.deleteIfExists(staging)
    }
}
