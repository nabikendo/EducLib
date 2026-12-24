package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** O que o EducLib exporta ele tem de conseguir abrir: o limite é conferido na saída, e não só na entrada. */
class BackupLimitsTest {
    private fun library(title: String) = BackupSnapshot(
        listOf(BookEntity(id = 1, title = title, author = "A", genre = "", year = 1, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1)),
        emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()
    )

    @Test
    fun exportWarnsInsteadOfWritingAFileThatWouldNotOpen() {
        val problem = assertThrows(BackupTooBigException::class.java) { BackupFormat.toFile(library("x".repeat(BackupFormat.MAX_BACKUP_BYTES))) }
        assertTrue(problem.message!!, problem.message!!.contains("30 MB"))
        // Contado em bytes: com acentos, o arquivo é maior que o número de letras.
        assertThrows(BackupTooBigException::class.java) { BackupFormat.toFile(library("ç".repeat(BackupFormat.MAX_BACKUP_BYTES / 2))) }
    }

    @Test
    fun aLibraryThatFitsIsExportedWhole() {
        val snapshot = library("Memórias Póstumas de Brás Cubas")
        val bytes = BackupFormat.toFile(snapshot, createdAt = 5)
        assertEquals(BackupFormat.toJson(snapshot, createdAt = 5), bytes.toString(Charsets.UTF_8))
        assertNotNull(BackupFormat.fromJson(bytes.toString(Charsets.UTF_8)))
    }
}
