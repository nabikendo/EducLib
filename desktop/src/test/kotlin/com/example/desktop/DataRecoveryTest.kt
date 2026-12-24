package com.example.desktop

import com.example.data.BookEntity
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `biblioteca.json` danificado: o app diz isso, acha a versão anterior que abre e volta a ela sem perder o danificado. */
class DataRecoveryTest {
    private val root: Path = Files.createTempDirectory("educlib-danificado")
    private val dir: Path = root.resolve("dados")
    private val file: Path = dir.resolve("biblioteca.json")
    private val bak: Path = dir.resolve("biblioteca.json.bak")
    private val keys = OwnerOnlyKeyFile(root.resolve("config/chave-local"))
    private val later = LocalDateTime.of(2026, 12, 24, 10, 15)

    @AfterTest
    fun cleanUp() = root.toFile().deleteRecursively().let { }

    private fun open() = LibraryStore(file, keys)
    private fun LibraryStore.add(title: String) = saveBook(BookEntity(title = title, author = "A", genre = "", year = 1, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1))
    private fun titles(s: LibraryStore) = s.data.value.books.map { it.title }

    @Test
    fun goesBackToTheVersionBeforeTheLastChange() {
        open().run { add("Areia"); add("Iracema") }
        val whole = Files.readAllBytes(file)
        // Cortado, com zeros no lugar (queda de energia) e vazio.
        for ((i, damaged) in listOf(whole.copyOf(whole.size / 2), ByteArray(whole.size), ByteArray(0)).withIndex()) {
            Files.write(file, damaged)
            val problem = assertFailsWith<DamagedDataException> { open() }
            assertTrue(problem.message!!.contains("danificado"), problem.message)

            val earlier = assertNotNull(DataRecovery.find(file, keys))
            assertEquals(bak, earlier.file)
            assertEquals(1, earlier.preview.bookCount)
            val kept = DataRecovery.restore(file, earlier, later.plusMinutes(i.toLong()))

            assertEquals(listOf("Areia"), titles(open()))
            assertTrue(kept.fileName.toString().startsWith("biblioteca.json.danificado-20261224-1015") || i > 0)
            if (i == 0) assertContentEquals(damaged, Files.readAllBytes(kept))
            Files.write(file, whole)
        }
    }

    @Test
    fun withoutAGoodBakUsesTheNewestDailyCopyThatOpens() {
        val s = open().apply { add("Areia") }
        DailyCopies.run(dir, s.sealedCopy(), LocalDate.of(2026, 12, 20))
        s.add("Iracema")
        DailyCopies.run(dir, s.sealedCopy(), LocalDate.of(2026, 12, 21))
        s.add("Vidas Secas")
        DailyCopies.run(dir, ByteArray(10), LocalDate.of(2026, 12, 22)) // também danificada
        Files.write(file, ByteArray(100)); Files.write(bak, ByteArray(100))

        val earlier = assertNotNull(DataRecovery.find(file, keys))
        assertEquals("biblioteca-2026-12-21.json", earlier.file.fileName.toString())
        DataRecovery.restore(file, earlier, later)
        assertEquals(listOf("Areia", "Iracema"), titles(open()))
    }

    @Test
    fun offersNothingWhenNothingOpens() {
        open().run { add("Areia"); add("Iracema") }
        val other = OwnerOnlyKeyFile(root.resolve("outra/chave-local")).also { it.create() }
        assertNull(DataRecovery.find(file, other), "com outra chave, nem o .bak abre")
        Files.delete(bak); Files.write(file, ByteArray(3))
        assertNull(DataRecovery.find(file, keys))
    }
}
