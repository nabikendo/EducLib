package com.example.data

import androidx.room.withTransaction
import com.example.print.justLent
import com.example.summary.withFoundSummary
import com.example.summary.withSummaryOf
import com.example.summary.withWrittenSummary
import com.example.sync.SyncBase
import com.example.sync.SyncKey
import com.example.sync.SyncKind
import com.example.sync.SyncView
import com.example.sync.SyncWrite
import com.example.tools.InventoryMerge
import com.example.tools.InventoryState
import com.example.tools.SchoolRecords
import com.example.tools.WriteOffReason
import com.example.tools.afterRecovery
import com.example.tools.afterWriteOff
import com.example.tools.newWriteOff
import com.example.tools.writeOffRefusal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File

class LibraryRepository(
    private val database: AppDatabase,
    // Relógio injetável: permite testar datas de empréstimo, devolução e bloqueio de forma determinística.
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val bookDao = database.bookDao()
    private val loanDao = database.loanDao()
    private val configDao = database.configDao()
    private val borrowerDao = database.borrowerDao()
    private val reservationDao = database.reservationDao()
    private val shelfDao = database.shelfDao()
    private val weeklySuggestionDao = database.weeklySuggestionDao()

    // Toda gravação feita por uma pessoa passa por aqui: garante o identificador e marca a data da edição.
    // Os contadores de circulação do livro são gravados direto no DAO e não contam como edição.
    private fun BookEntity.touched() = copy(uid = uid.ifBlank { newUid() }, updatedAt = clock())
    private fun LoanEntity.touched() = copy(uid = uid.ifBlank { newUid() }, updatedAt = clock())
    private fun BorrowerEntity.touched() = copy(uid = uid.ifBlank { newUid() }, updatedAt = clock())
    private fun ReservationEntity.touched() = copy(uid = uid.ifBlank { newUid() }, updatedAt = clock())
    private fun ShelfEntity.touched() = copy(uid = uid.ifBlank { newUid() }, updatedAt = clock())
    private fun ShelfPositionEntity.touched() = copy(uid = uid.ifBlank { newUid() }, updatedAt = clock())
    private fun WeeklySuggestionEntity.touched() = copy(uid = uid.ifBlank { newUid() }, updatedAt = clock())

    // --- Borrower Operations ---
    val allBorrowers: Flow<List<BorrowerEntity>> = borrowerDao.getAllBorrowers()

    fun searchBorrowers(query: String): Flow<List<BorrowerEntity>> {
        return borrowerDao.searchBorrowers("%$query%")
    }

    suspend fun insertBorrower(borrower: BorrowerEntity): Long {
        return borrowerDao.insertBorrower(borrower.touched())
    }

    /**
     * Cadastra os alunos de uma planilha numa transação só, pelo mesmo banco cifrado do cadastro manual.
     * Quem já ficou igual a um cadastro (por exemplo, criado em outro aparelho durante a conferência) é pulado.
     * Devolve quantos entraram.
     */
    suspend fun insertBorrowers(borrowers: List<BorrowerEntity>): Int = database.withTransaction {
        val current = borrowerDao.getAllBorrowersSnapshot().toMutableList()
        var added = 0
        for (b in borrowers) {
            if (duplicateRefusal(b, current) != null) continue
            val id = borrowerDao.insertBorrower(b.touched())
            current.add(b.copy(id = id.toInt()))
            added++
        }
        added
    }

    /** Mudar o nome no cadastro muda também nos empréstimos e reservas dele. */
    suspend fun updateBorrower(borrower: BorrowerEntity) = database.withTransaction {
        borrowerDao.updateBorrower(borrower.touched())
        loanDao.renameBorrower(borrower.id, borrower.name)
        reservationDao.renameBorrower(borrower.id, borrower.name)
    }

    /** Devolve o motivo da recusa, ou null se excluiu. */
    suspend fun deleteBorrower(borrower: BorrowerEntity): String? = database.withTransaction {
        borrowerDeletionRefusal(borrower, loanDao.getActiveLoansSnapshot())?.let { return@withTransaction it }
        borrowerDao.deleteBorrower(borrower)
        null
    }

    // --- Book Operations ---
    val allBooks: Flow<List<BookEntity>> = bookDao.getAllBooks()

    fun searchBooks(query: String): Flow<List<BookEntity>> {
        return bookDao.searchBooks("%$query%")
    }

    suspend fun getBookById(id: Int): BookEntity? {
        return bookDao.getBookById(id)
    }

    suspend fun insertBook(book: BookEntity): Long {
        return bookDao.insertBook(book.touched())
    }

    /** Só [writeSummary] e [fillSummary] mudam o resumo: a cópia que chega aqui pode ser de antes de ele aparecer. */
    suspend fun updateBook(book: BookEntity) {
        database.withTransaction { bookDao.updateBook((bookDao.getBookById(book.id)?.let(book::withSummaryOf) ?: book).touched()) }
    }

    /** Guarda o resumo que alguém escreveu; em branco, tira o que havia. */
    suspend fun writeSummary(bookId: Int, text: String) {
        database.withTransaction { bookDao.getBookById(bookId)?.let { bookDao.updateBook(it.withWrittenSummary(text).touched()) } }
    }

    /** Guarda o resumo que a internet trouxe para [searched]. Não conta como edição: ninguém mexeu no cadastro. */
    suspend fun fillSummary(searched: BookEntity, text: String) {
        database.withTransaction { bookDao.getBookById(searched.id)?.withFoundSummary(searched, text)?.let { bookDao.updateBook(it) } }
    }

    /**
     * Exclui o livro se ninguém estiver com ele. Devolve o motivo da recusa, ou nulo se excluiu.
     * Empréstimos devolvidos ficam como histórico; reservas do livro são removidas junto, na mesma
     * transação, para que o próximo backup continue restaurável.
     */
    suspend fun deleteBook(book: BookEntity): String? = database.withTransaction {
        bookDeletionRefusal(book, loanDao.getAllLoansSnapshot())?.let { return@withTransaction it }
        reservationDao.deleteReservationsForBook(book.id)
        bookDao.deleteBook(book)
        null
    }

    // --- Loan Operations ---
    val allLoans: Flow<List<LoanEntity>> = loanDao.getAllLoans()
    val activeLoans: Flow<List<LoanEntity>> = loanDao.getActiveLoans()

    suspend fun getLoanById(id: Int): LoanEntity? {
        return loanDao.getLoanById(id)
    }

    /**
     * Attempts to create a new loan. Returns true if successful, false if the book is not available.
     */
    suspend fun createLoan(
        bookId: Int,
        borrowerName: String,
        borrowerClass: String,
        quantity: Int = 1,
        loanDate: Long = clock(),
        borrowerId: Int? = null
    ): Boolean = createLoanOutcome(bookId, borrowerName, borrowerClass, quantity, loanDate, borrowerId) is LoanOutcome.Created

    /**
     * Same as [createLoan], but tells the caller why a loan was refused so the UI can show a precise message.
     */
    suspend fun createLoanOutcome(
        bookId: Int,
        borrowerName: String,
        borrowerClass: String,
        quantity: Int = 1,
        loanDate: Long = clock(),
        borrowerId: Int? = null
    ): LoanOutcome = database.withTransaction {
        if (quantity <= 0) return@withTransaction LoanOutcome.Invalid
        val book = bookDao.getBookById(bookId) ?: return@withTransaction LoanOutcome.Invalid
        // Leitor com bloqueio ativo por atraso não pode pegar livro (mesma regra do desktop).
        val now = clock()
        val everyone = borrowerDao.getAllBorrowersSnapshot()
        val borrower = if (borrowerId != null) everyone.firstOrNull { it.id == borrowerId } else findBorrower(borrowerName, borrowerClass, everyone)
        if (borrower != null) {
            if (borrower.isBlocked(now)) {
                return@withTransaction LoanOutcome.BlockedByPenalty(borrower.blockedUntil ?: now)
            }
            // Livro atrasado acima do limite de Ajustes: não leva outro até devolver.
            overdueBlockReason(borrower, loanDao.getActiveLoansSnapshot(), now, getOverdueBlockDays())?.let {
                return@withTransaction LoanOutcome.BlockedByOverdue(it)
            }
        }
        if (book.availableQuantity < quantity) {
            return@withTransaction LoanOutcome.NoCopies // Not enough copies available to loan
        }

        val studentLoanDays = configDao.getConfig("student_loan_days")?.value?.toLongOrNull() ?: DEFAULT_STUDENT_LOAN_DAYS
        val teacherLoanDays = configDao.getConfig("teacher_loan_days")?.value?.toLongOrNull() ?: DEFAULT_TEACHER_LOAN_DAYS
        val dueDate = loanDueDate(borrowerClass, loanDate, studentLoanDays, teacherLoanDays)
        val loan = LoanEntity(
            bookId = bookId,
            bookTitle = book.title,
            bookAuthor = book.author,
            borrowerName = borrowerName,
            borrowerClass = borrowerClass,
            loanDate = loanDate,
            dueDate = dueDate,
            quantity = quantity,
            borrowerId = borrower?.id
        )

        loanDao.insertLoan(loan.touched())

        // Decrement available quantity by the requested amount and update usage statistics
        bookDao.updateBook(book.afterLoan(quantity, loanDate))

        return@withTransaction LoanOutcome.Created
    }

    /**
     * Empresta vários livros a um leitor numa transação só. Devolve o motivo da recusa, ou null se todos
     * foram registrados. As regras são as mesmas do desktop ([deskRefusal]).
     */
    /**
     * Empresta no balcão. Exemplares guardados para a fila de reservas não saem para quem não está na
     * frente dela; quem leva o livro sai da fila dele. [checkQueue] é falso só quando a própria reserva
     * vira empréstimo, que já conferiu a fila.
     */
    suspend fun lendAll(items: List<com.example.desk.DeskItem>, borrowerId: Int, checkQueue: Boolean = true): String? = database.withTransaction {
        val now = clock()
        val borrower = borrowerDao.getAllBorrowersSnapshot().firstOrNull { it.id == borrowerId }
        val books = items.mapNotNull { bookDao.getBookById(it.bookId) }
        val reservations = reservationDao.getAllReservationsSnapshot()
        com.example.desk.deskRefusal(items, borrower, books, loanDao.getActiveLoansSnapshot(), now, getStudentLimit(), if (checkQueue) reservations else emptyList(), getOverdueBlockDays())
            ?.let { return@withTransaction it }
        borrower!!
        val borrowerClass = borrower.loanClassLabel()
        val dueDate = loanDueDate(borrowerClass, now, getStudentLoanDays(), getTeacherLoanDays(), records().calendar)
        items.forEach { item ->
            val book = books.first { it.id == item.bookId }
            loanDao.insertLoan(
                LoanEntity(
                    bookId = book.id, bookTitle = book.title, bookAuthor = book.author, borrowerName = borrower.name,
                    borrowerClass = borrowerClass, loanDate = now, dueDate = dueDate, quantity = item.quantity, borrowerId = borrower.id
                ).touched()
            )
            bookDao.updateBook(book.afterLoan(item.quantity, now))
        }
        reservations
            .filter { r -> r.status != ReservationEntity.STATUS_REJECTED && items.any { it.bookId == r.bookId } && r.isOf(borrower) }
            .forEach { reservationDao.deleteReservationById(it.id) }
        null
    }

    /** Devolve vários empréstimos inteiros. Se um deles já tiver sido devolvido, nenhum é alterado. */
    suspend fun returnAll(loanIds: List<Int>): Boolean = database.withTransaction {
        val ids = loanIds.distinct()
        if (ids.isEmpty() || ids.any { id -> loanDao.getLoanById(id)?.takeIf { it.returnDate == null } == null }) return@withTransaction false
        ids.forEach { check(returnLoan(it)) }
        true
    }

    /**
     * Marks a borrowed book as returned (fully or partially).
     */
    suspend fun returnLoan(
        loanId: Int,
        returnedQuantity: Int = -1,
        returnDate: Long = clock()
    ): Boolean = database.withTransaction {
        val loan = loanDao.getLoanById(loanId) ?: return@withTransaction false
        val outcome = loan.applyReturn(returnedQuantity, returnDate) ?: return@withTransaction false // already returned

        loanDao.updateLoan(outcome.updatedLoan.touched())
        // Partial return: keep the returned copies in history as a separate record.
        outcome.returnedRecord?.let { loanDao.insertLoan(it.touched()) }

        bookDao.getBookById(loan.bookId)?.let { bookDao.updateBook(it.afterReturn(outcome.returnedQuantity)) }

        // Apply block logic if late
        val borrower = loan.borrowerIn(borrowerDao.getAllBorrowersSnapshot())
        if (borrower != null) {
            penaltyBlockedUntil(loan, returnDate, borrower.blockedUntil, clock())?.let {
                borrowerDao.updateBorrower(borrower.copy(blockedUntil = it).touched())
            }
        }

        return@withTransaction true
    }

    /**
     * Deletes a loan record. If it was active, returns the book copies.
     */
    suspend fun deleteLoan(loan: LoanEntity) = database.withTransaction {
        loanDao.deleteLoan(loan)
        if (loan.returnDate == null) {
            val book = bookDao.getBookById(loan.bookId)
            if (book != null) {
                val newAvailable = (book.availableQuantity + loan.quantity).coerceAtMost(book.totalQuantity)
                val updatedBook = book.copy(availableQuantity = newAvailable)
                bookDao.updateBook(updatedBook)
            }
        }
    }

    /**
     * Dá mais uma semana de prazo, se o livro está em dia e ninguém está esperando por ele (veja
     * [renewalRefusal]). Devolve o motivo da recusa, ou null se renovou.
     */
    suspend fun renewLoan(loanId: Int): String? = database.withTransaction {
        val loan = loanDao.getLoanById(loanId) ?: return@withTransaction "Empréstimo não encontrado."
        val borrower = loan.borrowerIn(borrowerDao.getAllBorrowersSnapshot())
        renewalRefusal(loan, bookDao.getBookById(loan.bookId), borrower, reservationDao.getAllReservationsSnapshot(), clock())
            ?.let { return@withTransaction it }
        loanDao.updateLoan(loan.copy(dueDate = renewedDueDate(loan.dueDate, records().calendar)).touched())
        null
    }

    suspend fun getStudentLoanDays(): Long {
        return configDao.getConfig("student_loan_days")?.value?.toLongOrNull() ?: 7L
    }

    suspend fun setStudentLoanDays(days: Long) {
        configDao.insertConfig(ConfigEntity("student_loan_days", days.toString()))
    }

    /** Quantos livros um aluno pode ter ao mesmo tempo. 0 é sem limite. */
    suspend fun getStudentLimit(): Int = configDao.getConfig("student_loan_limit")?.value?.toIntOrNull() ?: 0

    suspend fun setStudentLimit(limit: Int) = configDao.insertConfig(ConfigEntity("student_loan_limit", limit.toString()))

    /**
     * Quantos dias de atraso em aberto o leitor pode ter antes de ficar sem novos empréstimos.
     * [OVERDUE_BLOCK_OFF] desliga; sem ajuste gravado vale [DEFAULT_OVERDUE_BLOCK_DAYS].
     */
    suspend fun getOverdueBlockDays(): Int =
        sanitizeOverdueBlockDays(configDao.getConfig(OVERDUE_BLOCK_DAYS_KEY)?.value?.toIntOrNull())

    suspend fun setOverdueBlockDays(days: Int) =
        configDao.insertConfig(ConfigEntity(OVERDUE_BLOCK_DAYS_KEY, sanitizeOverdueBlockDays(days).toString()))

    /** Volta a biblioteca ao estado anterior à ação. false se algo mudou depois; nesse caso não mexe em nada. */
    suspend fun undo(step: com.example.tools.UndoStep): Boolean = database.withTransaction {
        val now = createBackupSnapshot()
        if (!step.stillApplies(now)) return@withTransaction false
        store(now, step.undone(now, syncPeers().map { syncBase(it) }, clock()))
        true
    }

    // --- Calendário, metas e baixas ---

    /** Dias sem aula, metas de leitura e baixas. Ficam na tabela `configs`, no banco cifrado, como o inventário. */
    val records: Flow<SchoolRecords> = configDao.watch(RECORDS_KEY).distinctUntilChanged().map { SchoolRecords.decode(it) ?: SchoolRecords.NONE }

    suspend fun records(): SchoolRecords = SchoolRecords.decode(configDao.getConfig(RECORDS_KEY)?.value) ?: SchoolRecords.NONE

    private suspend fun saveRecords(records: SchoolRecords) = configDao.insertConfig(ConfigEntity(RECORDS_KEY, records.encode()))

    /** [change] recebe as anotações de agora: a sincronização pode ter trazido outras desde que a tela abriu. */
    suspend fun editRecords(change: (SchoolRecords, Long) -> SchoolRecords) = database.withTransaction {
        val before = records()
        val after = change(before, clock())
        if (after != before) saveRecords(after)
    }

    /** Passa para o próximo dia de aula os prazos que caem em dia sem aula. Devolve quantos mudaram. */
    suspend fun moveDueDates(): Int = database.withTransaction {
        loansDueOnClosedDays(loanDao.getAllLoansSnapshot(), records().calendar, clock()).onEach { (loan, due) -> loanDao.updateLoan(loan.copy(dueDate = due).touched()) }.size
    }

    /** Tira do acervo exemplares que estão na biblioteca. Devolve o motivo da recusa, ou null se deu baixa. */
    suspend fun writeOff(bookId: Int, copies: Int, reason: WriteOffReason, note: String): String? = database.withTransaction {
        val book = bookDao.getBookById(bookId)
        writeOffRefusal(book, copies)?.let { return@withTransaction it }
        saveWriteOff(book!!, copies, reason, note)
        null
    }

    /**
     * O livro se perdeu ou estragou com o leitor: encerra o empréstimo desses exemplares, com as regras de uma devolução,
     * e tira do acervo, numa transação só. Devolve o motivo da recusa, ou null se deu baixa.
     */
    suspend fun writeOffLoan(loanId: Int, copies: Int, reason: WriteOffReason, note: String): String? = database.withTransaction {
        val loan = loanDao.getLoanById(loanId)?.takeIf { it.returnDate == null } ?: return@withTransaction "Este empréstimo já foi encerrado."
        if (copies !in 1..loan.quantity) return@withTransaction "Diga de 1 a ${loan.quantity}."
        if (bookDao.getBookById(loan.bookId) == null) return@withTransaction "O livro deste empréstimo não está mais no acervo."
        check(returnLoan(loanId, copies))
        saveWriteOff(bookDao.getBookById(loan.bookId)!!, copies, reason, note)
        null
    }

    private suspend fun saveWriteOff(book: BookEntity, copies: Int, reason: WriteOffReason, note: String) {
        // O livro ganha a identidade antes: é por ela que a baixa o encontra depois.
        val known = book.touched()
        bookDao.updateBook(known.afterWriteOff(copies))
        saveRecords(records().with(newWriteOff(known, copies, reason, note, clock())))
    }

    /** O exemplar apareceu ou foi consertado: volta a contar, e a baixa sai da lista. */
    suspend fun recoverWriteOff(uid: String): String? = database.withTransaction {
        val item = records().activeWriteOffs.firstOrNull { it.uid == uid } ?: return@withTransaction "Esta baixa já foi desfeita."
        val book = bookDao.getAllBooksSnapshot().firstOrNull { it.uid == item.bookUid }
            ?: return@withTransaction "“${item.title}” não está mais no acervo. Cadastre o livro de novo."
        bookDao.updateBook(book.afterRecovery(item.copies).touched())
        saveRecords(records().without(item, clock()))
        null
    }

    /** Passa as turmas de ano e apaga quem saiu. Devolve o resultado, para as fotos deles também serem apagadas. */
    suspend fun turnYear(moves: List<com.example.tools.ClassMove>): com.example.tools.NewYear = database.withTransaction {
        val borrowers = borrowerDao.getAllBorrowersSnapshot()
        val loans = loanDao.getAllLoansSnapshot()
        val reservations = reservationDao.getAllReservationsSnapshot()
        val year = com.example.tools.turnYear(moves, borrowers, loans, reservations)
        year.left.forEach { borrowerDao.deleteBorrower(it) }
        year.borrowers.filter { b -> borrowers.none { it == b } }.forEach { borrowerDao.updateBorrower(it.touched()) }
        year.loans.filter { l -> loans.none { it == l } }.forEach { loanDao.updateLoan(it.touched()) }
        reservations.filter { it !in year.reservations }.forEach { reservationDao.deleteReservation(it) }
        year
    }

    suspend fun getTeacherLoanDays(): Long {
        return configDao.getConfig("teacher_loan_days")?.value?.toLongOrNull() ?: 15L
    }

    suspend fun setTeacherLoanDays(days: Long) {
        configDao.insertConfig(ConfigEntity("teacher_loan_days", days.toString()))
    }

    // --- Reservation Operations ---
    val allReservations: Flow<List<ReservationEntity>> = reservationDao.getAllReservations()

    fun getReservationsForBook(bookId: Int): Flow<List<ReservationEntity>> {
        return reservationDao.getReservationsForBook(bookId)
    }

    suspend fun createReservation(bookId: Int, borrowerName: String, borrowerClass: String, borrowerId: Int? = null): Boolean {
        val book = bookDao.getBookById(bookId) ?: return false
        val reservation = ReservationEntity(
            bookId = bookId,
            bookTitle = book.title,
            borrowerName = borrowerName,
            borrowerClass = borrowerClass,
            borrowerId = borrowerId ?: findBorrower(borrowerName, borrowerClass, borrowerDao.getAllBorrowersSnapshot())?.id
        )
        reservationDao.insertReservation(reservation.touched())
        return true
    }

    /**
     * Põe o leitor cadastrado na fila do livro. Devolve o motivo da recusa, ou null se reservou.
     * O mesmo leitor não entra duas vezes na fila do mesmo livro (veja [reservationRefusal]).
     */
    suspend fun reserve(bookId: Int, borrowerId: Int): String? = database.withTransaction {
        val book = bookDao.getBookById(bookId)
        val borrower = borrowerDao.getAllBorrowersSnapshot().firstOrNull { it.id == borrowerId }
        reservationRefusal(book, borrower, reservationDao.getAllReservationsSnapshot(), loanDao.getActiveLoansSnapshot(), clock(), getOverdueBlockDays())
            ?.let { return@withTransaction it }
        reservationDao.insertReservation(
            ReservationEntity(
                bookId = book!!.id, bookTitle = book.title, borrowerName = borrower!!.name,
                borrowerClass = borrower.loanClassLabel(), requestDate = clock(), borrowerId = borrower.id
            ).touched()
        )
        null
    }

    /**
     * Transforma a reserva em empréstimo e tira a reserva da fila, numa transação só: ou as duas
     * coisas acontecem, ou nenhuma. Respeita a ordem da fila (veja [promotionRefusal]) e as regras do
     * balcão. Devolve o motivo da recusa, ou null se emprestou.
     */
    suspend fun promoteReservation(reservationId: Int): String? = database.withTransaction {
        val reservation = reservationDao.getReservationById(reservationId)
            ?: return@withTransaction "Esta reserva não existe mais."
        val reader = reservation.borrowerIn(borrowerDao.getAllBorrowersSnapshot())
            ?: return@withTransaction "Não foi possível saber de quem é esta reserva. Empreste pelo balcão, escolhendo o leitor."
        val book = bookDao.getBookById(reservation.bookId)
        promotionRefusal(reservation, book, reader, clock(), reservationDao.getAllReservationsSnapshot(), loanDao.getActiveLoansSnapshot(), getOverdueBlockDays())
            ?.let { return@withTransaction it }
        lendAll(listOf(com.example.desk.DeskItem(reservation.bookId)), reader.id, checkQueue = false)?.let { return@withTransaction it }
        reservationDao.deleteReservationById(reservation.id)
        null
    }

    suspend fun deleteReservationById(id: Int) {
        reservationDao.deleteReservationById(id)
    }

    /** Aprova ou rejeita uma reserva em espera. Retorna false se a transição não é permitida. */
    suspend fun setReservationStatus(id: Int, status: String): Boolean = database.withTransaction {
        val current = reservationDao.getReservationById(id) ?: return@withTransaction false
        if (!canChangeStatus(current.status, status)) return@withTransaction false
        reservationDao.updateReservationStatus(id, status, clock()) > 0
    }

    // --- Shelf & Position Operations ---
    val allShelves: Flow<List<ShelfEntity>> = shelfDao.getAllShelves()
    val allPositionsFlow: Flow<List<ShelfPositionEntity>> = shelfDao.getAllPositionsFlow()

    suspend fun getAllPositions(): List<ShelfPositionEntity> {
        return shelfDao.getAllPositions()
    }

    fun getPositionsForShelfFlow(shelfId: Int): Flow<List<ShelfPositionEntity>> {
        return shelfDao.getPositionsForShelfFlow(shelfId)
    }

    suspend fun getPositionsForShelf(shelfId: Int): List<ShelfPositionEntity> {
        return shelfDao.getPositionsForShelf(shelfId)
    }

    suspend fun getShelfById(id: Int): ShelfEntity? {
        return shelfDao.getShelfById(id)
    }

    suspend fun getPositionById(id: Int): ShelfPositionEntity? {
        return shelfDao.getPositionById(id)
    }

    suspend fun insertShelf(shelf: ShelfEntity): Long {
        return shelfDao.insertShelf(shelf.touched())
    }

    suspend fun updateShelf(shelf: ShelfEntity) {
        shelfDao.updateShelf(shelf.touched())
    }

    /** Várias estantes de uma vez: arrumar a sala não passa por um meio-termo. */
    suspend fun updateShelves(shelves: List<ShelfEntity>) = database.withTransaction { shelves.forEach { updateShelf(it) } }

    suspend fun deleteShelf(shelf: ShelfEntity) = database.withTransaction {
        shelfDao.detachBooksFromShelf(shelf.id, clock())
        shelfDao.deleteShelf(shelf)
    }

    /** Cria as estantes do plano e põe os livros nelas de uma vez só. Devolve quantos ganharam lugar. */
    suspend fun buildShelves(plan: com.example.map.ShelfPlan): Int = database.withTransaction {
        val before = createBackupSnapshot()
        val after = plan.applyTo(before, clock()).stampedSince(before, clock())
        store(before, after)
        val was = before.books.associate { it.id to it.posicaoEstanteId }
        after.books.count { it.posicaoEstanteId != was[it.id] }
    }

    suspend fun insertPosition(position: ShelfPositionEntity): Long {
        return shelfDao.insertPosition(position.touched())
    }

    suspend fun updatePosition(position: ShelfPositionEntity) {
        shelfDao.updatePosition(position.touched())
    }

    suspend fun deletePosition(position: ShelfPositionEntity) = database.withTransaction {
        shelfDao.detachBooksFromPosition(position.id, clock())
        shelfDao.deletePosition(position)
    }

    suspend fun createBackupSnapshot(): BackupSnapshot = database.withTransaction {
        BackupSnapshot(
            books = bookDao.getAllBooksSnapshot(),
            loans = loanDao.getAllLoansSnapshot(),
            borrowers = borrowerDao.getAllBorrowersSnapshot(),
            reservations = reservationDao.getAllReservationsSnapshot(),
            shelves = shelfDao.getAllShelvesSnapshot(),
            shelfPositions = shelfDao.getAllPositions(),
            weeklySuggestions = weeklySuggestionDao.getAllSuggestionsSnapshot(),
            inventory = inventory(),
            records = records()
        )
    }

    /** O inventário em andamento ou o último concluído. Fica na tabela `configs`, no banco cifrado. */
    suspend fun inventory(): InventoryState? = InventoryState.decode(configDao.getConfig(INVENTORY_KEY)?.value)

    private suspend fun saveInventory(state: InventoryState?) = configDao.insertConfig(ConfigEntity(INVENTORY_KEY, state?.encode().orEmpty()))

    /**
     * Guarda o que a pessoa fez no inventário que estava na tela ([shown]), sem perder o que uma sincronização trouxe no
     * meio. Devolve o que ficou guardado.
     */
    suspend fun setInventory(shown: InventoryState?, next: InventoryState?): InventoryState? = database.withTransaction {
        InventoryMerge.edit(shown, next, inventory()).also { saveInventory(it) }
    }

    /** Texto guardado no banco cifrado (identidade e aparelhos pareados da sincronização). */
    suspend fun privateSetting(key: String): String? = configDao.getConfig(key)?.value

    suspend fun setPrivateSetting(key: String, value: String) = configDao.insertConfig(ConfigEntity(key, value))

    /** O que aconteceria ao juntar a cópia, sem gravar nada. */
    suspend fun previewMerge(payload: BackupPayload): MergeReport =
        BackupMerge.merge(createBackupSnapshot(), payload, preferIncoming = false, now = clock()).report

    /**
     * Junta a cópia aos dados do aparelho, numa transação só. Nada é apagado; veja [BackupMerge].
     * As fotos da cópia só entram onde o registro da cópia venceu ou onde não havia foto.
     */
    suspend fun mergeBackup(
        payload: BackupPayload,
        preferIncoming: Boolean,
        bookPhotos: Map<Int, String> = emptyMap(),
        borrowerPhotos: Map<Int, String> = emptyMap()
    ): MergeReport = database.withTransaction {
        val before = createBackupSnapshot()
        val withPhotos = payload.copy(
            books = payload.books?.map { it.copy(photoPath = bookPhotos[it.id]) },
            borrowers = payload.borrowers?.map { it.copy(photoUri = borrowerPhotos[it.id] ?: it.photoUri?.takeIf { p -> p.startsWith("avatar:") }) }
        )
        val (after, report) = BackupMerge.merge(before, withPhotos, preferIncoming, clock())
        store(before, after)
        syncPeers().forEach { peer -> saveSyncBase(peer, syncBase(peer), before, after) }
        report
    }

    /** Grava a diferença entre [before] e [after]. O que não está em [after] é apagado: a junção de cópias nunca tira nada. */
    private suspend fun store(before: BackupSnapshot, after: BackupSnapshot) {
        // Atualiza em vez de substituir a linha: trocar uma estante apagaria as posições dela em cascata.
        suspend fun <T : Tracked> save(old: List<T>, new: List<T>, insert: suspend (T) -> Unit, update: suspend (T) -> Unit) {
            val byId = old.associateBy { it.id }
            new.forEach { item -> val was = byId[item.id]; if (was == null) insert(item) else if (was != item) update(item) }
        }
        save(before.shelves, after.shelves, { shelfDao.insertShelf(it) }, { shelfDao.updateShelf(it) })
        save(before.shelfPositions, after.shelfPositions, { shelfDao.insertPosition(it) }, { shelfDao.updatePosition(it) })
        save(before.borrowers, after.borrowers, { borrowerDao.insertBorrower(it) }, { borrowerDao.updateBorrower(it) })
        save(before.books, after.books, { bookDao.insertBook(it) }, { bookDao.updateBook(it) })
        save(before.loans, after.loans, { loanDao.insertLoan(it) }, { loanDao.updateLoan(it) })
        save(before.reservations, after.reservations, { reservationDao.insertReservation(it) }, { reservationDao.insertReservation(it) })
        save(before.weeklySuggestions, after.weeklySuggestions, { weeklySuggestionDao.insertSuggestion(it) }, { weeklySuggestionDao.insertSuggestion(it) })
        // Por último, para um livro ou empréstimo já não apontar para o que sai.
        suspend fun <T : Tracked> drop(old: List<T>, new: List<T>, delete: suspend (T) -> Unit) {
            val stay = new.mapTo(HashSet()) { it.id }
            old.filter { it.id !in stay }.forEach { delete(it) }
        }
        drop(before.reservations, after.reservations) { reservationDao.deleteReservation(it) }
        drop(before.loans, after.loans) { loanDao.deleteLoan(it) }
        drop(before.weeklySuggestions, after.weeklySuggestions) { weeklySuggestionDao.deleteSuggestion(it) }
        drop(before.books, after.books) { bookDao.deleteBook(it) }
        drop(before.borrowers, after.borrowers) { borrowerDao.deleteBorrower(it) }
        drop(before.shelfPositions, after.shelfPositions) { shelfDao.deletePosition(it) }
        drop(before.shelves, after.shelves) { shelfDao.deleteShelf(it) }
        if (before.inventory != after.inventory) saveInventory(after.inventory)
        if (before.records != after.records) saveRecords(after.records)
    }

    // --- Sincronização ---

    /*
     * A base com cada computador (veja [SyncBase]) fica na tabela `configs`, no mesmo banco dos dados e gravada na mesma
     * transação: se os dados voltarem no tempo ou sumirem, ela vai junto, e nada parece apagado sem ter sido. Vai em
     * pedaços porque o Android não lê linhas de mais de 2 MB.
     */
    private fun baseKey(peer: String) = "$SYNC_BASE$peer:"

    private suspend fun syncPeers(): List<String> =
        configDao.keysStartingWith(SYNC_BASE).map { it.removePrefix(SYNC_BASE).substringBefore(':') }.distinct()

    private suspend fun syncBase(peer: String): SyncBase {
        val keys = configDao.keysStartingWith(baseKey(peer))
        return SyncBase.decode(keys.map { configDao.getConfig(it)?.value.orEmpty() }.joinToString("").ifEmpty { null })
    }

    /** Grava [base] acompanhando as trocas de `uid`; não faz nada se ela continua a mesma. */
    private suspend fun saveSyncBase(peer: String, base: SyncBase, before: BackupSnapshot, after: BackupSnapshot, always: Boolean = false) {
        val next = base.renamed(before, after)
        if (next === base && !always) return
        configDao.deleteConfigsStartingWith(baseKey(peer))
        next.encode().chunked(SYNC_CHUNK).forEachIndexed { i, part -> configDao.insertConfig(ConfigEntity(baseKey(peer) + "%05d".format(java.util.Locale.ROOT, i), part)) }
    }

    /** Esquece o que se sabia de um computador que deixou de estar pareado. */
    suspend fun forgetSyncBase(peer: String) = configDao.deleteConfigsStartingWith(baseKey(peer))

    suspend fun syncView(peer: String): SyncView = database.withTransaction { SyncView(createBackupSnapshot(), syncBase(peer)) }

    /** Lê, muda e grava os dados e a base numa transação só; veja [com.example.sync.SyncLibrary.update]. */
    suspend fun <T> syncUpdate(peer: String, change: (SyncView) -> SyncWrite<T>): T = database.withTransaction {
        val before = createBackupSnapshot()
        val write = change(SyncView(before, syncBase(peer)))
        store(before, write.data)
        val replaced = write.base
        syncPeers().filter { replaced == null || it != peer }.forEach { saveSyncBase(it, syncBase(it), before, write.data) }
        if (replaced != null) saveSyncBase(peer, replaced, before, before, always = true)
        write.result
    }

    /** Troca o caminho da foto se ele ainda for [expected]. Não conta como edição: a foto veio do outro aparelho. */
    suspend fun replacePhotoPath(key: SyncKey, expected: String?, path: String?): Boolean = database.withTransaction {
        when (key.kind) {
            SyncKind.BOOK -> bookDao.getAllBooksSnapshot().firstOrNull { it.uid == key.uid }?.takeIf { it.photoPath == expected }
                ?.let { bookDao.updateBook(it.copy(photoPath = path)); true } ?: false
            SyncKind.READER -> borrowerDao.getAllBorrowersSnapshot().firstOrNull { it.uid == key.uid }?.takeIf { it.photoUri == expected }
                ?.let { borrowerDao.updateBorrower(it.copy(photoUri = path)); true } ?: false
            else -> false
        }
    }

    /** Dá a capa a um livro que ainda está sem. Não conta como edição: ninguém mexeu no cadastro. */
    suspend fun fillCover(bookId: Int, path: String): Boolean = database.withTransaction {
        val book = bookDao.getBookById(bookId)?.takeIf { it.photoPath.isNullOrBlank() } ?: return@withTransaction false
        bookDao.updateBook(book.copy(photoPath = path))
        true
    }

    /** Os livros da planilha à espera do título. Ficam guardados para a busca continuar depois de fechar o app. */
    val booksToFind: Flow<List<BookToFind>> = configDao.watch(TO_FIND_KEY).distinctUntilChanged().map(BookToFind::decode)

    /** Troca a lista de espera; os que já entraram no acervo saem dela. */
    private suspend fun changeBooksToFind(change: (List<BookToFind>) -> List<BookToFind>) = database.withTransaction {
        val before = BookToFind.decode(configDao.getConfig(TO_FIND_KEY)?.value)
        val here = bookDao.getAllBooksSnapshot().mapNotNullTo(HashSet()) { Isbn.toIsbn13(it.isbn) }
        val after = change(before).filter { it.isbn !in here }
        if (after.isEmpty()) configDao.deleteConfig(TO_FIND_KEY) else if (after != before) configDao.insertConfig(ConfigEntity(TO_FIND_KEY, BookToFind.encode(after)))
    }

    suspend fun forgetBookToFind(isbn: String) = changeBooksToFind { list -> list.filter { it.isbn != isbn } }
    suspend fun tidyBooksToFind() = changeBooksToFind { it }

    /** Põe no acervo um livro achado pelo ISBN, ou completa o que já estava lá. */
    suspend fun addFound(found: BookEntity): BookEntity = database.withTransaction {
        val books = bookDao.getAllBooksSnapshot()
        val book = BookImport.fit(found, books)
        if (book.id == 0) return@withTransaction book.copy(id = insertBook(book).toInt())
        if (books.none { it == book }) updateBook(book)
        book
    }

    /** Grava a planilha inteira ou nada. Devolve os livros novos, já com número. */
    suspend fun importBooks(plan: BookImportPlan): List<BookEntity> = database.withTransaction {
        plan.completed.forEach { updateBook(it) }
        if (plan.toFind.isNotEmpty()) changeBooksToFind { list -> (list + plan.toFind).associateBy { it.isbn }.values.toList() }
        plan.added.map { it.copy(id = insertBook(it).toInt()) }
    }

    /** Os empréstimos que [borrowerId] acabou de levar. */
    suspend fun justLent(borrowerId: Int, bookIds: Collection<Int>): List<LoanEntity> = loanDao.getActiveLoansSnapshot().justLent(borrowerId, bookIds)

    /** Caminhos de fotos em uso, para apagar as que vieram numa cópia e não foram aproveitadas. */
    suspend fun photoPathsInUse(): Set<String> =
        (bookDao.getAllBooksSnapshot().mapNotNull { it.photoPath } + borrowerDao.getAllBorrowersSnapshot().mapNotNull { it.photoUri }).toSet()

    /** Substitui os dados do aparelho pelos da cópia. Só é usado quando a pessoa escolhe isso. */
    suspend fun restoreBackup(original: BackupPayload, bookPhotos: Map<Int, String> = emptyMap(), borrowerPhotos: Map<Int, String> = emptyMap()) {
        val payload = original.withIdentity()
        require(BackupManager.validate(payload) == null) { BackupManager.validate(payload) ?: "Backup inválido." }
        val version = payload.formatVersion ?: 1
        val books = payload.books.orEmpty().map { it.copy(photoPath = bookPhotos[it.id]) }
        val loans = payload.loans.orEmpty()

        database.withTransaction {
            // O que não está na cópia não foi apagado por ninguém: sem as bases, a próxima sincronização só soma.
            configDao.deleteConfigsStartingWith(SYNC_BASE)
            // Uma cópia sem inventário não diz que ele acabou: o daqui continua. O mesmo para o calendário, as metas e as baixas.
            payload.inventoryState()?.let { saveInventory(it) }
            payload.schoolRecords()?.let { saveRecords(it) }
            if (version >= BackupManager.CURRENT_FORMAT_VERSION) {
                reservationDao.deleteAllReservations()
                loanDao.deleteAllLoans()
                weeklySuggestionDao.deleteAllSuggestions()
                shelfDao.deleteAllPositions()
                bookDao.deleteAllBooks()
                borrowerDao.deleteAllBorrowers()
                shelfDao.deleteAllShelves()

                payload.shelves.orEmpty().forEach { shelfDao.insertShelf(it) }
                payload.shelfPositions.orEmpty().forEach { shelfDao.insertPosition(it) }
                val positionIds = payload.shelfPositions.orEmpty().map { it.id }.toSet()
                payload.borrowers.orEmpty().forEach { borrower ->
                    borrowerDao.insertBorrower(
                        borrower.copy(
                            photoUri = borrowerPhotos[borrower.id]
                                ?: borrower.photoUri?.takeIf { it.startsWith("avatar:") }
                        )
                    )
                }
                books.forEach { bookDao.insertBook(it.withKnownPosition(positionIds)) }
                val readers = payload.borrowers.orEmpty()
                linkLoans(loans, readers).forEach { loanDao.insertLoan(it) }
                val bookIds = books.map { it.id }.toSet()
                linkReservations(payload.reservations.orEmpty(), readers).filter { it.bookId in bookIds }.forEach { reservationDao.insertReservation(it) }
                payload.weeklySuggestions.orEmpty().forEach { weeklySuggestionDao.insertSuggestion(it) }
            } else {
                // Backups v1 só continham livros/empréstimos: preserva leitores,
                // reservas, estantes, sugestões e configurações do aparelho atual.
                loanDao.deleteAllLoans()
                bookDao.deleteAllBooks()
                val positionIds = shelfDao.getAllPositions().map { it.id }.toSet()
                books.forEach { bookDao.insertBook(it.withKnownPosition(positionIds)) }
                linkLoans(loans, borrowerDao.getAllBorrowersSnapshot()).forEach { loanDao.insertLoan(it) }
            }
        }
    }

    /**
     * Versões anteriores apagavam estantes/posições sem desvincular os livros, gerando backups com
     * `posicaoEstanteId` órfão. O vínculo não é uma FK do Room; descartá-lo é seguro e evita
     * que esses backups fiquem impossíveis de restaurar.
     */
    private fun BookEntity.withKnownPosition(positionIds: Set<Int>): BookEntity =
        if (posicaoEstanteId != null && posicaoEstanteId !in positionIds) copy(posicaoEstanteId = null) else this

    // --- Weekly Suggestions Operations ---
    val allSuggestions: Flow<List<WeeklySuggestionEntity>> = weeklySuggestionDao.getAllSuggestions()

    suspend fun insertSuggestion(suggestion: WeeklySuggestionEntity): Long {
        return weeklySuggestionDao.insertSuggestion(suggestion.touched())
    }

    suspend fun deleteSuggestion(suggestion: WeeklySuggestionEntity) {
        weeklySuggestionDao.deleteSuggestion(suggestion)
    }
}

private const val SYNC_BASE = "sync_base:"
private const val INVENTORY_KEY = "inventario"
/** Só deste aparelho: não vai na cópia nem na sincronização. */
private const val TO_FIND_KEY = "livros_por_isbn"
private const val RECORDS_KEY = "calendario_metas_baixas"
private const val SYNC_CHUNK = 400_000

/** Result of a loan attempt. Only [Created] means a loan was stored. */
const val OVERDUE_BLOCK_DAYS_KEY = "overdue_block_days"

sealed interface LoanOutcome {
    data object Created : LoanOutcome
    /** Reader has an active penalty for overdue returns, valid until [blockedUntil] (epoch millis). */
    data class BlockedByPenalty(val blockedUntil: Long) : LoanOutcome
    /** Reader has an open loan overdue past the limit in Ajustes; [reason] is the text shown on screen. */
    data class BlockedByOverdue(val reason: String) : LoanOutcome
    data object NoCopies : LoanOutcome
    data object Invalid : LoanOutcome
}
