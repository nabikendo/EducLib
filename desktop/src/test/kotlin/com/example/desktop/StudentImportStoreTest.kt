package com.example.desktop

import com.example.data.BorrowerEntity
import com.example.data.SpreadsheetReader
import com.example.data.StudentImport
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A importação de alunos grava no mesmo arquivo cifrado, de uma vez, e pode ser desfeita. */
class StudentImportStoreTest {
    private val root: Path = Files.createTempDirectory("educlib-importacao")
    private val file: Path = root.resolve("dados/biblioteca.json")
    private val keys = OwnerOnlyKeyFile(root.resolve("chave"))

    @AfterTest
    fun cleanUp() = root.toFile().deleteRecursively().let { }

    @Test
    fun importsOnceEncryptedAndUndoable() {
        val store = LibraryStore(file, keys)
        store.saveBorrower(BorrowerEntity(name = "Ana Souza", type = "Aluno", identifier = "777", classRoom = "13.02"))
        val sheet = SpreadsheetReader.read("t.csv", "Nome;Turma;Matrícula\nAna Souza;13.02;777\nNome Bem Sigiloso;13.01;50\n".toByteArray()).single()
        val plan = StudentImport.plan(sheet, StudentImport.guessMapping(sheet), store.data.value.borrowers)
        assertEquals(1, plan.newOnes.size)

        val step = store.undoable("1 aluno cadastrado.") { assertEquals(1, store.importBorrowers(plan.toBorrowers())) }
        val saved = store.data.value.borrowers.single { it.name == "Nome Bem Sigiloso" }
        assertTrue(saved.id > 0 && saved.uid.isNotBlank())
        val onDisk = String(Files.readAllBytes(file), Charsets.ISO_8859_1)
        assertFalse(onDisk.contains("Sigiloso"), "o nome do aluno não aparece em texto no disco")
        assertEquals(2, LibraryStore(file, keys).data.value.borrowers.size)

        assertTrue(store.undo(step!!))
        assertEquals(listOf("Ana Souza"), store.data.value.borrowers.map { it.name })
    }

    @Test
    fun importingTheSameListTwiceAddsNobodyTheSecondTime() {
        val store = LibraryStore(file, keys)
        val list = listOf(BorrowerEntity(name = "Caio Reis", type = "Aluno", identifier = "", classRoom = "13.01"))
        assertEquals(1, store.importBorrowers(list))
        assertEquals(0, store.importBorrowers(list))
        assertEquals(1, store.data.value.borrowers.size)
    }
}
