package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A migração para o banco cifrado com o SQLCipher de verdade. Roda num emulador no CI (job "device-tests").
 * Cria um banco em texto como o das versões até a 17.1, com leitores, livros e empréstimos, e confere que,
 * depois de cifrado, tudo continua igual e o arquivo não tem mais nada legível.
 */
@RunWith(AndroidJUnit4::class)
class EncryptedDatabaseTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "teste_cifra"
    private val file: File get() = context.getDatabasePath(name)

    @Before fun clean() = deleteAll()
    @After fun cleanAfter() = deleteAll()

    private fun deleteAll() {
        file.parentFile?.listFiles()?.filter { it.name.startsWith(name) }?.forEach { it.delete() }
    }

    private fun sample(db: AppDatabase) = runBlocking {
        val ana = db.borrowerDao().insertBorrower(BorrowerEntity(name = "Ana Sigilosa", type = "Aluno", identifier = "7º A", phone = "63999990000", classRoom = "7º A", uid = "a1")).toInt()
        db.borrowerDao().insertBorrower(BorrowerEntity(name = "Bruno Reservado", type = "Professor", identifier = "Química", uid = "b2"))
        val book = db.bookDao().insertBook(BookEntity(title = "Dom Casmurro", author = "Machado de Assis", genre = "Romance", year = 1899, location = "A1", photoPath = null, totalQuantity = 2, availableQuantity = 1, uid = "l1")).toInt()
        db.loanDao().insertLoan(LoanEntity(bookId = book, bookTitle = "Dom Casmurro", bookAuthor = "Machado de Assis", borrowerName = "Ana Sigilosa", borrowerClass = "Aluno - 7º A", loanDate = 1_000L, dueDate = 2_000L, borrowerId = ana, uid = "e1"))
        db.configDao().insertConfig(ConfigEntity("student_loan_days", "7"))
    }

    @Test
    fun plaintextDatabaseIsEncryptedWithoutLosingAnything() = runBlocking {
        val plain = Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(*AppDatabase.MIGRATIONS).build()
        sample(plain)
        val before = LibraryRepository(plain).createBackupSnapshot()
        val configsBefore = plain.configDao().let { dao -> listOf("student_loan_days").map { dao.getConfig(it)?.value } }
        plain.close()
        assertTrue(DatabaseHeader.isPlaintext(file))
        assertTrue("o banco em texto deixa os nomes legíveis", allBytes().containsText("Ana Sigilosa"))

        val encrypted = AppDatabase.openEncrypted(context, name)
        assertEquals(before, LibraryRepository(encrypted).createBackupSnapshot())
        assertEquals(configsBefore, encrypted.configDao().let { dao -> listOf("student_loan_days").map { dao.getConfig(it)?.value } })
        // A numeração continua de onde parou (sqlite_sequence foi junto).
        val next = encrypted.borrowerDao().insertBorrower(BorrowerEntity(name = "Carla", type = "Aluno", identifier = "8º B"))
        assertEquals(3L, next)
        encrypted.close()

        assertFalse(DatabaseHeader.isPlaintext(file))
        assertFalse("nenhum nome fica legível no arquivo", allBytes().containsText("Ana Sigilosa"))
        assertEquals("o original em texto foi apagado depois de abrir", listOf(name), file.parentFile!!.list()!!.filter { it.startsWith(name) && !it.endsWith("-wal") && !it.endsWith("-shm") && !it.endsWith("-journal") })
        assertNotReadableWithoutKey()

        // Abre de novo, como na próxima vez que o app for aberto.
        val again = AppDatabase.openEncrypted(context, name)
        assertEquals(3, again.borrowerDao().getAllBorrowersSnapshot().size)
        again.close()
    }

    /** A migração chamada direto: se falhar, o erro aparece aqui (no app, ela só deixa o banco em texto). */
    @Test
    fun migrationStepsSucceedWithTheRealSqlCipher() = runBlocking {
        val plain = Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(*AppDatabase.MIGRATIONS).build()
        sample(plain)
        plain.close()
        val passphrase = com.example.security.DatabaseKey.passphrase(ByteArray(32) { it.toByte() })
        val before = SqlCipherEngine.summary(file, null)
        val copy = PlaintextMigration.tmp(file)
        SqlCipherEngine.export(file, copy, passphrase, before.version)
        val after = SqlCipherEngine.summary(copy, passphrase)
        assertEquals(before.version, after.version)
        assertEquals(before.schema.joinToString("\n"), after.schema.joinToString("\n"))
        assertEquals(before.tables.toSortedMap().toString(), after.tables.toSortedMap().toString())
        copy.delete()
        PlaintextMigration(SqlCipherEngine).migrate(file, passphrase)
        assertFalse(DatabaseHeader.isPlaintext(file))
    }

    @Test
    fun newDatabaseIsEncryptedFromTheStart() = runBlocking {
        val db = AppDatabase.openEncrypted(context, name)
        sample(db)
        db.close()
        assertFalse(DatabaseHeader.isPlaintext(file))
        assertFalse(allBytes().containsText("Ana Sigilosa"))
        assertNotReadableWithoutKey()
    }

    @Test
    fun copyThatDoesNotMatchKeepsThePlaintextDatabaseWorking() = runBlocking {
        val plain = Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(*AppDatabase.MIGRATIONS).build()
        sample(plain)
        val before = LibraryRepository(plain).createBackupSnapshot()
        plain.close()

        // Um SQLCipher que "perde" um empréstimo na cópia: a conferência tem de recusar a troca.
        val lossy = object : CipherEngine by SqlCipherEngine {
            override fun export(plain: File, target: File, passphrase: ByteArray, version: Int) {
                SqlCipherEngine.export(plain, target, passphrase, version)
                net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(target.path, passphrase, null, net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READWRITE, null, null)
                    .let { copy -> try { copy.execSQL("DELETE FROM loans") } finally { copy.close() } }
            }
        }
        val db = AppDatabase.openEncrypted(context, name, lossy)
        assertEquals(before, LibraryRepository(db).createBackupSnapshot())
        db.close()
        assertTrue("sem cópia conferida, o banco continua em texto, intacto", DatabaseHeader.isPlaintext(file))
    }

    private fun assertNotReadableWithoutKey() {
        try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT count(*) FROM sqlite_master", null).use { it.moveToFirst() }
            }
            fail("o banco cifrado abriu sem a chave")
        } catch (_: android.database.sqlite.SQLiteException) {
        }
    }

    /** O banco e o -wal, onde o SQLite pode ter deixado páginas ainda não passadas para o arquivo principal. */
    private fun allBytes(): ByteArray = file.readBytes() + File(file.path + "-wal").let { if (it.exists()) it.readBytes() else ByteArray(0) }

    private fun ByteArray.containsText(text: String): Boolean = String(this, Charsets.ISO_8859_1).contains(String(text.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1))
}
