package com.example.data

import android.database.MatrixCursor
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A troca de arquivos da migração para o banco cifrado, com um SQLCipher de mentira (a biblioteca nativa não
 * roda na JVM). O teste com o SQLCipher de verdade fica em androidTest e roda num emulador no CI.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaintextMigrationTest {
    private val dir: File = Files.createTempDirectory("migracao").toFile()
    private val db = File(dir, "school_library_db")
    private val key = "x'chave'".toByteArray()

    /** "Banco em texto": cabeçalho do SQLite + conteúdo. "Cifrado": 16 bytes de outra coisa + o mesmo conteúdo. */
    private class FakeEngine(var exportChanges: Boolean = false, var failExport: Boolean = false) : CipherEngine {
        override fun summary(file: File, passphrase: ByteArray?): DatabaseSummary {
            val bytes = file.readBytes()
            assertEquals("abriu com a chave errada", passphrase == null, DatabaseHeader.isPlaintext(file))
            val body = bytes.copyOfRange(16, bytes.size).toString(Charsets.UTF_8)
            return DatabaseSummary(15, listOf("table|borrowers"), mapOf("borrowers" to body))
        }

        override fun export(plain: File, target: File, passphrase: ByteArray, version: Int) {
            if (failExport) error("falhou no meio")
            val body = plain.readBytes().copyOfRange(16, plain.length().toInt())
            target.writeBytes("CIFRADO-CIFRADO!".toByteArray() + body + (if (exportChanges) "x".toByteArray() else ByteArray(0)))
        }
    }

    private val original = "SQLite format 3\u0000".toByteArray() + "Ana, 7º A; Bruno, 8º B".toByteArray()

    private fun files() = dir.list()!!.sorted()

    @Test
    fun encryptsAndKeepsTheOriginalUntilCleanUp() {
        db.writeBytes(original)
        File(dir, "school_library_db-wal").writeText("páginas ainda não gravadas")
        val migration = PlaintextMigration(FakeEngine())

        migration.migrate(db, key)

        assertFalse(DatabaseHeader.isPlaintext(db))
        assertArrayEquals(original, PlaintextMigration.old(db).readBytes())
        assertEquals("o -wal vai junto com o original", listOf("school_library_db", "school_library_db.texto-antigo", "school_library_db.texto-antigo-wal"), files())
        assertTrue(migration.canUndo(db))

        migration.cleanUp(db)
        assertEquals(listOf("school_library_db"), files())
    }

    @Test
    fun copyThatDoesNotMatchLeavesTheOriginalUntouched() {
        db.writeBytes(original)
        val error = assertThrows(EncryptionMismatchException::class.java) { PlaintextMigration(FakeEngine(exportChanges = true)).migrate(db, key) }
        assertTrue(error.message!!.contains("borrowers"))
        assertArrayEquals(original, db.readBytes())
        assertEquals(listOf("school_library_db"), files())
    }

    @Test
    fun failureWhileCopyingLeavesTheOriginalUntouched() {
        db.writeBytes(original)
        assertThrows(IllegalStateException::class.java) { PlaintextMigration(FakeEngine(failExport = true)).migrate(db, key) }
        assertArrayEquals(original, db.readBytes())
        assertEquals(listOf("school_library_db"), files())
    }

    @Test
    fun recoverFinishesASwapThatStoppedHalfway() {
        // O app fechou depois de guardar o original e antes de pôr a cópia conferida no lugar.
        PlaintextMigration.old(db).writeBytes(original)
        PlaintextMigration.ready(db).writeBytes("CIFRADO-CIFRADO!conteúdo".toByteArray())

        PlaintextMigration(FakeEngine()).recover(db)

        assertFalse(DatabaseHeader.isPlaintext(db))
        assertArrayEquals(original, PlaintextMigration.old(db).readBytes())
        assertFalse(PlaintextMigration.ready(db).exists())
    }

    @Test
    fun recoverDropsUnfinishedCopiesWhileTheOriginalIsInPlace() {
        db.writeBytes(original)
        PlaintextMigration.tmp(db).writeText("cópia pela metade")
        File(dir, "school_library_db.cifrando-journal").writeText("x")
        PlaintextMigration.ready(db).writeText("cópia conferida, mas o original não saiu do lugar")

        PlaintextMigration(FakeEngine()).recover(db)

        assertArrayEquals(original, db.readBytes())
        assertEquals(listOf("school_library_db"), files())
    }

    @Test
    fun recoverPutsTheOriginalBackIfTheCopyIsMissing() {
        PlaintextMigration.old(db).writeBytes(original)
        PlaintextMigration(FakeEngine()).recover(db)
        assertArrayEquals(original, db.readBytes())
    }

    @Test
    fun undoRestoresTheOriginalAndItsWal() {
        db.writeBytes(original)
        File(dir, "school_library_db-wal").writeText("wal")
        val migration = PlaintextMigration(FakeEngine())
        migration.migrate(db, key)

        migration.undo(db)

        assertArrayEquals(original, db.readBytes())
        assertEquals("wal", File(dir, "school_library_db-wal").readText())
        assertTrue(File(dir, "school_library_db.cifrado-falhou").exists())
        assertFalse(migration.canUndo(db))
        // Na próxima abertura, depois de cifrar de novo e abrir, a cópia que falhou também vai embora.
        migration.migrate(db, key)
        migration.cleanUp(db)
        assertEquals(listOf("school_library_db"), files())
    }

    @Test
    fun headerTellsPlaintextFromEncrypted() {
        db.writeBytes(original)
        assertTrue(DatabaseHeader.isPlaintext(db))
        db.writeBytes(ByteArray(64) { 7 })
        assertFalse(DatabaseHeader.isPlaintext(db))
        assertFalse(DatabaseHeader.isPlaintext(File(dir, "nao-existe")))
    }

    @Test
    fun rowDigestIgnoresOrderButNotValuesOrTypes() {
        fun digest(vararg rows: Array<Any?>) = PlaintextMigration.digestRows(MatrixCursor(arrayOf("id", "nome", "foto")).apply { rows.forEach(::addRow) })
        val a = arrayOf<Any?>(1L, "Ana", null)
        val b = arrayOf<Any?>(2L, "Bruno", byteArrayOf(1, 2))
        assertEquals(digest(a, b), digest(b, a))
        assertTrue(digest(a, b).startsWith("2:"))
        assertNotEquals(digest(a, b), digest(a))
        assertNotEquals(digest(a), digest(arrayOf(1L, "Anna", null)))
        assertNotEquals(digest(a), digest(arrayOf("1", "Ana", null)))
    }
}
