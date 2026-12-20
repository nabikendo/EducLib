package com.example.desktop

import com.example.data.BackupFormat
import com.example.data.BackupSnapshot
import com.example.data.BookEntity
import com.example.data.DAY_MS
import com.example.data.ReservationEntity
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Desktop não tem tela de reservas; garante que o status vai e volta pelo backup v2 sem perda. */
class ReservationStatusBackupTest {
    private val dir: Path = Files.createTempDirectory("educlib-reservas")
    private val now = 1_000L * DAY_MS
    private fun store() = LibraryStore(dir.resolve("biblioteca.json")) { now }

    @AfterTest
    fun cleanUp() = dir.toFile().deleteRecursively().let { }

    private fun reservation(id: Int, name: String, status: String) = ReservationEntity(
        id = id, bookId = 1, bookTitle = "Dom Casmurro", borrowerName = name,
        borrowerClass = "Aluno - 5º A", requestDate = 100L * id, status = status
    )

    @Test
    fun approvedAndRejectedStatusSurviveExportAndImport() {
        val snapshot = BackupSnapshot(
            books = listOf(BookEntity(id = 1, title = "Dom Casmurro", author = "Machado", genre = "Romance", year = 1899,
                location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1)),
            loans = emptyList(),
            borrowers = emptyList(),
            reservations = listOf(reservation(1, "Ana", ReservationEntity.STATUS_APPROVED), reservation(2, "Bruno", ReservationEntity.STATUS_REJECTED)),
            shelves = emptyList(),
            shelfPositions = emptyList(),
            weeklySuggestions = emptyList()
        )

        val target = store()
        target.importBackup(BackupFormat.fromJson(BackupFormat.toJson(snapshot))!!)
        val restored = BackupFormat.fromJson(target.exportJson())!!.reservations.orEmpty()

        assertEquals(
            listOf(ReservationEntity.STATUS_APPROVED, ReservationEntity.STATUS_REJECTED),
            restored.sortedBy { it.id }.map { it.status }
        )
    }

    @Test
    fun backupWithoutStatusFieldLoadsAsWaiting() {
        val snapshot = BackupSnapshot(
            books = emptyList(), loans = emptyList(), borrowers = emptyList(),
            reservations = listOf(reservation(1, "Ana", ReservationEntity.STATUS_WAITING)),
            shelves = emptyList(), shelfPositions = emptyList(), weeklySuggestions = emptyList()
        )
        // Backup anterior à versão 12 não tem a chave status.
        val legacyJson = BackupFormat.toJson(snapshot).replace(",\"status\":\"WAITING\"", "")
        assertTrue(!legacyJson.contains("\"status\""))

        val target = store()
        target.importBackup(BackupFormat.fromJson(legacyJson)!!)

        assertEquals(ReservationEntity.STATUS_WAITING, BackupFormat.fromJson(target.exportJson())!!.reservations.orEmpty().single().status)
    }
}
