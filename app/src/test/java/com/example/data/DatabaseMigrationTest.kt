package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Um banco de cada versão antiga, com duas linhas em cada tabela, aberto pelo app atual com as migrações dele.
 *
 * Confere que o Room aceita o esquema no fim (ele recusa se faltar tabela ou coluna), que nenhuma linha e
 * nenhum valor antigo se perdem, e que cada coluna nova recebe o valor esperado nos registros que já existiam.
 * Quando o banco ganhar uma versão nova, o esquema exportado da versão anterior passa a ser testado sozinho;
 * cada coluna nova precisa entrar em [newColumnValues].
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35])
class DatabaseMigrationTest(private val startVersion: Int) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "da versão {0} até a atual")
        fun versions(): List<Array<Any>> =
            (RoomSchemas.OLDEST until RoomSchemas.latestExported()).map { arrayOf<Any>(it) }

        /** Senha guardada em texto puro antes da versão 11. */
        private const val OLD_PASSWORD = "senha antiga"

        /** Colunas com o id de outro registro; as duas linhas de cada tabela apontam para registros que existem. */
        private val links = setOf("bookId", "shelfId", "posicaoEstanteId", "borrowerId")

        private object SameAsRowId
        private object NewUid

        /** Valor que cada coluna criada por migração deve ter nos registros que já existiam. */
        private val newColumnValues: Map<String, Any?> = mapOf(
            "borrowers.blockedUntil" to null,
            "books.lastLoanDate" to null,
            "books.totalLoans" to 0L,
            "books.useFrequency" to 0L,
            "books.category" to "",
            "books.tipoObra" to "Literário",
            "books.publicoAlvo" to "Geral",
            "books.classificacaoJTA" to null,
            "books.textoJustificativa" to null,
            "books.posicaoEstanteId" to null,
            "borrowers.photoUri" to null,
            "books.isbn" to "",
            "shelves.mapX" to null,
            "shelves.mapZ" to null,
            "shelves.rotationDeg" to 0.0,
            "shelves.widthM" to ShelfEntity.DEFAULT_WIDTH_M,
            "shelves.depthM" to ShelfEntity.DEFAULT_DEPTH_M,
            "shelves.heightM" to ShelfEntity.DEFAULT_HEIGHT_M,
            "shelves.levelCount" to ShelfEntity.DEFAULT_LEVEL_COUNT.toLong(),
            "shelves.columnCount" to 1L,
            "shelves.layoutSource" to "",
            "reservations.status" to ReservationEntity.STATUS_WAITING,
            "books.pageCount" to null,
            "books.summary" to null,
            "books.summarySource" to null,
            // O leitor "Leitor N" é único, então a migração 13 -> 14 liga o registro N ao leitor N.
            "loans.borrowerId" to SameAsRowId,
            "reservations.borrowerId" to SameAsRowId,
            "*.uid" to NewUid,
            "*.updatedAt" to 0L
        )
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migracao-$startVersion.db"

    @After
    fun tearDown() {
        context.deleteDatabase(name)
    }

    @Test
    fun keepsEveryRow_andRoomAcceptsTheMigratedSchema() = runBlocking {
        val old = RoomSchemas.create(context, name, RoomSchemas.schema(startVersion))
        val oldDb = old.writableDatabase
        val tables = RoomSchemas.userTables(oldDb)
        // Estantes antes das posições, que apontam para elas.
        for (table in tables.sortedBy { if (it == "shelves") 0 else 1 }) fill(oldDb, table)
        val hashesPasswords = startVersion < 11
        if (hashesPasswords) oldDb.execSQL("INSERT INTO `configs` (`key`, `value`) VALUES ('master_password', ?)", arrayOf<Any?>(OLD_PASSWORD))
        val before = tables.associateWith { RoomSchemas.rows(oldDb, it) }
        old.close()

        // Abrir o banco roda as migrações; o Room confere o esquema no fim e recusa o que não bate com as entidades.
        val room = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*AppDatabase.MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        val db = room.openHelper.writableDatabase
        assertEquals(RoomSchemas.latestExported(), db.version)
        db.query("PRAGMA foreign_key_check").use { assertEquals("vínculos quebrados depois da migração", 0, it.count) }

        val tablesAfter = RoomSchemas.userTables(db)
        assertTrue("tabelas sumiram: ${tables - tablesAfter.toSet()}", tablesAfter.containsAll(tables))
        for (table in tablesAfter - tables.toSet()) assertEquals("tabela nova $table", 0, RoomSchemas.rows(db, table).size)

        for (table in tables) {
            val oldRows = before.getValue(table)
            val newRows = RoomSchemas.rows(db, table)
            assertEquals("linhas de $table", oldRows.size, newRows.size)
            for ((oldRow, newRow) in oldRows.zip(newRows)) {
                for ((column, value) in oldRow) {
                    if (table == "configs" && oldRow["key"] == "master_password") continue
                    assertEquals("$table.$column, linha ${oldRow.values.first()}", value, newRow[column])
                }
                for (column in newRow.keys - oldRow.keys) checkNewColumn(table, column, newRow)
            }
            if (newRows.firstOrNull()?.containsKey("uid") == true) {
                assertEquals("uid repetido em $table", newRows.size, newRows.map { it["uid"] }.toSet().size)
            }
        }

        if (hashesPasswords) {
            val stored = RoomSchemas.rows(db, "configs").single { it["key"] == "master_password" }["value"] as String
            assertTrue("a senha antiga virou hash", PasswordHasher.isHashed(stored))
            assertTrue("a senha antiga continua valendo", PasswordHasher.verify(OLD_PASSWORD, stored))
        }

        // As entidades leem o que a migração deixou.
        fun count(table: String) = before[table]?.size ?: 0
        assertEquals(count("books"), room.bookDao().getAllBooksSnapshot().size)
        assertEquals(count("borrowers"), room.borrowerDao().getAllBorrowersSnapshot().size)
        assertEquals(count("loans"), room.loanDao().getAllLoansSnapshot().size)
        assertEquals(count("reservations"), room.reservationDao().getAllReservationsSnapshot().size)
        assertEquals(count("shelves"), room.shelfDao().getAllShelvesSnapshot().size)
        assertEquals(count("shelf_positions"), room.shelfDao().getAllPositions().size)
        assertEquals(count("weekly_suggestions"), room.weeklySuggestionDao().getAllSuggestionsSnapshot().size)
        room.close()
    }

    private fun checkNewColumn(table: String, column: String, row: Map<String, Any?>) {
        val key = listOf("$table.$column", "*.$column").firstOrNull { it in newColumnValues }
            ?: throw AssertionError(
                "A coluna $table.$column foi criada por migração e o teste não sabe que valor ela deve ter nos " +
                    "registros antigos. Acrescente em DatabaseMigrationTest.newColumnValues."
            )
        val value = row[column]
        when (val expected = newColumnValues[key]) {
            SameAsRowId -> assertEquals("$table.$column", row["id"], value)
            NewUid -> assertTrue("$table.$column = $value", value is String && Regex("[0-9a-f]{32}").matches(value))
            else -> assertEquals("$table.$column", expected, value)
        }
    }

    /** Duas linhas com um valor diferente em cada coluna, para notar coluna trocada ou valor perdido. */
    private fun fill(db: SupportSQLiteDatabase, table: String) {
        val columns = RoomSchemas.columns(db, table)
        for (row in 1..2) {
            val values = columns.mapIndexed { index, (column, type) -> sample(table, column, type, row, index) }
            db.execSQL(
                "INSERT INTO `$table` (${columns.joinToString { "`${it.first}`" }}) VALUES (${columns.joinToString { "?" }})",
                values.toTypedArray()
            )
        }
    }

    private fun sample(table: String, column: String, type: String, row: Int, index: Int): Any = when {
        column == "id" -> row
        table == "configs" -> "$column-$row"
        column in links -> row
        column == "borrowerName" || (table == "borrowers" && column == "name") -> "Leitor $row"
        column == "status" -> ReservationEntity.STATUS_APPROVED
        type.startsWith("INTEGER") -> 1_000L * row + index
        type.startsWith("REAL") -> row + index / 10.0
        else -> "$table.$column.$row"
    }
}
