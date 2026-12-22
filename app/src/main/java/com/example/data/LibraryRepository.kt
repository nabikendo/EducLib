package com.example.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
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

    // --- Borrower Operations ---
    val allBorrowers: Flow<List<BorrowerEntity>> = borrowerDao.getAllBorrowers()

    fun searchBorrowers(query: String): Flow<List<BorrowerEntity>> {
        return borrowerDao.searchBorrowers("%$query%")
    }

    suspend fun insertBorrower(borrower: BorrowerEntity): Long {
        return borrowerDao.insertBorrower(borrower)
    }

    suspend fun updateBorrower(borrower: BorrowerEntity) {
        borrowerDao.updateBorrower(borrower)
    }

    suspend fun deleteBorrower(borrower: BorrowerEntity) {
        borrowerDao.deleteBorrower(borrower)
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
        return bookDao.insertBook(book)
    }

    suspend fun updateBook(book: BookEntity) {
        bookDao.updateBook(book)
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
        loanDate: Long = clock()
    ): Boolean = createLoanOutcome(bookId, borrowerName, borrowerClass, quantity, loanDate) is LoanOutcome.Created

    /**
     * Same as [createLoan], but tells the caller why a loan was refused so the UI can show a precise message.
     */
    suspend fun createLoanOutcome(
        bookId: Int,
        borrowerName: String,
        borrowerClass: String,
        quantity: Int = 1,
        loanDate: Long = clock()
    ): LoanOutcome = database.withTransaction {
        if (quantity <= 0) return@withTransaction LoanOutcome.Invalid
        val book = bookDao.getBookById(bookId) ?: return@withTransaction LoanOutcome.Invalid
        // Leitor com bloqueio ativo por atraso não pode pegar livro (mesma regra do desktop).
        val now = clock()
        borrowerDao.getBorrowerByName(borrowerName)?.let { borrower ->
            if (borrower.isBlocked(now)) {
                return@withTransaction LoanOutcome.BlockedByPenalty(borrower.blockedUntil ?: now)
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
            quantity = quantity
        )

        loanDao.insertLoan(loan)

        // Decrement available quantity by the requested amount and update usage statistics
        bookDao.updateBook(book.afterLoan(quantity, loanDate))

        return@withTransaction LoanOutcome.Created
    }

    /**
     * Empresta vários livros a um leitor numa transação só. Devolve o motivo da recusa, ou null se todos
     * foram registrados. As regras são as mesmas do desktop ([deskRefusal]).
     */
    suspend fun lendAll(items: List<com.example.desk.DeskItem>, borrowerId: Int): String? = database.withTransaction {
        val now = clock()
        val borrower = borrowerDao.getAllBorrowersSnapshot().firstOrNull { it.id == borrowerId }
        val books = items.mapNotNull { bookDao.getBookById(it.bookId) }
        com.example.desk.deskRefusal(items, borrower, books, loanDao.getActiveLoansSnapshot(), now)?.let { return@withTransaction it }
        borrower!!
        val borrowerClass = borrower.loanClassLabel()
        val dueDate = loanDueDate(borrowerClass, now, getStudentLoanDays(), getTeacherLoanDays())
        items.forEach { item ->
            val book = books.first { it.id == item.bookId }
            loanDao.insertLoan(
                LoanEntity(
                    bookId = book.id, bookTitle = book.title, bookAuthor = book.author, borrowerName = borrower.name,
                    borrowerClass = borrowerClass, loanDate = now, dueDate = dueDate, quantity = item.quantity
                )
            )
            bookDao.updateBook(book.afterLoan(item.quantity, now))
        }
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

        loanDao.updateLoan(outcome.updatedLoan)
        // Partial return: keep the returned copies in history as a separate record.
        outcome.returnedRecord?.let { loanDao.insertLoan(it) }

        bookDao.getBookById(loan.bookId)?.let { bookDao.updateBook(it.afterReturn(outcome.returnedQuantity)) }

        // Apply block logic if late
        val borrower = borrowerDao.getBorrowerByName(loan.borrowerName)
        if (borrower != null) {
            penaltyBlockedUntil(loan, returnDate, borrower.blockedUntil, clock())?.let {
                borrowerDao.updateBorrower(borrower.copy(blockedUntil = it))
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
     * Renews a loan, adding 1 additional week (7 days) to its due date.
     */
    suspend fun renewLoan(loanId: Int): Boolean {
        val loan = loanDao.getLoanById(loanId) ?: return false
        if (loan.returnDate != null) {
            return false // Cannot renew returned student/teacher books
        }
        val updated = loan.copy(dueDate = loan.dueDate + RENEWAL_DAYS * DAY_MS)
        loanDao.updateLoan(updated)
        return true
    }

    // --- Master Password / Login Operations ---
    suspend fun getMasterPassword(): String? {
        return configDao.getConfig("master_password")?.value
    }

    suspend fun setMasterPassword(password: String) {
        configDao.insertConfig(ConfigEntity("master_password", PasswordHasher.hash(password)))
    }

    suspend fun hasMasterPassword(): Boolean = !getMasterPassword().isNullOrBlank()

    suspend fun verifyMasterPassword(password: String): Boolean =
        PasswordHasher.verify(password, getMasterPassword())

    suspend fun getUserEmail(): String? {
        return configDao.getConfig("user_email")?.value
    }

    suspend fun setUserEmail(email: String) {
        configDao.insertConfig(ConfigEntity("user_email", email))
    }

    suspend fun getUserPassword(): String? {
        return configDao.getConfig("user_password")?.value
    }

    suspend fun setUserPassword(password: String) {
        configDao.insertConfig(ConfigEntity("user_password", PasswordHasher.hash(password)))
    }

    suspend fun hasUserPassword(): Boolean = !getUserPassword().isNullOrBlank()

    suspend fun verifyUserPassword(password: String): Boolean =
        PasswordHasher.verify(password, getUserPassword())

    suspend fun getUserName(): String? {
        return configDao.getConfig("user_name")?.value
    }

    suspend fun setUserName(name: String) {
        configDao.insertConfig(ConfigEntity("user_name", name))
    }

    suspend fun getUserPhotoUrl(): String? {
        return configDao.getConfig("user_photo_url")?.value
    }

    suspend fun setUserPhotoUrl(url: String) {
        configDao.insertConfig(ConfigEntity("user_photo_url", url))
    }

    suspend fun getLoginMethod(): String? {
        return configDao.getConfig("login_method")?.value
    }

    suspend fun setLoginMethod(method: String) {
        configDao.insertConfig(ConfigEntity("login_method", method))
    }

    suspend fun getGoogleEmail(): String? {
        return configDao.getConfig("google_email")?.value
    }

    suspend fun setGoogleEmail(email: String) {
        configDao.insertConfig(ConfigEntity("google_email", email))
    }

    suspend fun getStudentLoanDays(): Long {
        return configDao.getConfig("student_loan_days")?.value?.toLongOrNull() ?: 7L
    }

    suspend fun setStudentLoanDays(days: Long) {
        configDao.insertConfig(ConfigEntity("student_loan_days", days.toString()))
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

    suspend fun createReservation(bookId: Int, borrowerName: String, borrowerClass: String): Boolean {
        val book = bookDao.getBookById(bookId) ?: return false
        val reservation = ReservationEntity(
            bookId = bookId,
            bookTitle = book.title,
            borrowerName = borrowerName,
            borrowerClass = borrowerClass
        )
        reservationDao.insertReservation(reservation)
        return true
    }

    suspend fun deleteReservationById(id: Int) {
        reservationDao.deleteReservationById(id)
    }

    /** Aprova ou rejeita uma reserva em espera. Retorna false se a transição não é permitida. */
    suspend fun setReservationStatus(id: Int, status: String): Boolean = database.withTransaction {
        val current = reservationDao.getReservationById(id) ?: return@withTransaction false
        if (!canChangeStatus(current.status, status)) return@withTransaction false
        reservationDao.updateReservationStatus(id, status) > 0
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
        return shelfDao.insertShelf(shelf)
    }

    suspend fun updateShelf(shelf: ShelfEntity) {
        shelfDao.updateShelf(shelf)
    }

    suspend fun deleteShelf(shelf: ShelfEntity) = database.withTransaction {
        shelfDao.detachBooksFromShelf(shelf.id)
        shelfDao.deleteShelf(shelf)
    }

    suspend fun insertPosition(position: ShelfPositionEntity): Long {
        return shelfDao.insertPosition(position)
    }

    suspend fun updatePosition(position: ShelfPositionEntity) {
        shelfDao.updatePosition(position)
    }

    suspend fun deletePosition(position: ShelfPositionEntity) = database.withTransaction {
        shelfDao.detachBooksFromPosition(position.id)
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
            weeklySuggestions = weeklySuggestionDao.getAllSuggestionsSnapshot()
        )
    }

    suspend fun restoreBackup(payload: BackupPayload, bookPhotos: Map<Int, String> = emptyMap(), borrowerPhotos: Map<Int, String> = emptyMap()) {
        require(BackupManager.validate(payload) == null) { BackupManager.validate(payload) ?: "Backup inválido." }
        val version = payload.formatVersion ?: 1
        val books = payload.books.orEmpty().map { it.copy(photoPath = bookPhotos[it.id]) }
        val loans = payload.loans.orEmpty()

        database.withTransaction {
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
                loans.forEach { loanDao.insertLoan(it) }
                val bookIds = books.map { it.id }.toSet()
                payload.reservations.orEmpty().filter { it.bookId in bookIds }.forEach { reservationDao.insertReservation(it) }
                payload.weeklySuggestions.orEmpty().forEach { weeklySuggestionDao.insertSuggestion(it) }
            } else {
                // Backups v1 só continham livros/empréstimos: preserva leitores,
                // reservas, estantes, sugestões e configurações do aparelho atual.
                loanDao.deleteAllLoans()
                bookDao.deleteAllBooks()
                val positionIds = shelfDao.getAllPositions().map { it.id }.toSet()
                books.forEach { bookDao.insertBook(it.withKnownPosition(positionIds)) }
                loans.forEach { loanDao.insertLoan(it) }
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
        return weeklySuggestionDao.insertSuggestion(suggestion)
    }

    suspend fun deleteSuggestion(suggestion: WeeklySuggestionEntity) {
        weeklySuggestionDao.deleteSuggestion(suggestion)
    }
}

/** Result of a loan attempt. Only [Created] means a loan was stored. */
sealed interface LoanOutcome {
    data object Created : LoanOutcome
    /** Reader has an active penalty for overdue returns, valid until [blockedUntil] (epoch millis). */
    data class BlockedByPenalty(val blockedUntil: Long) : LoanOutcome
    data object NoCopies : LoanOutcome
    data object Invalid : LoanOutcome
}
