package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Alunos de uma planilha entram no banco de verdade numa vez só, sem duplicar quem já está lá. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImportStudentsTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: LibraryRepository

    @Before fun setUp() = runBlocking {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        repository = LibraryRepository(database, clock = { 5_000L })
        repository.insertBorrower(BorrowerEntity(name = "Ana Souza", type = "Aluno", identifier = "777", classRoom = "13.02"))
        Unit
    }
    @After fun tearDown() = database.close()

    @Test fun plannedStudentsAreSavedWithIdentityAndTwinsAreSkipped() = runBlocking {
        val sheet = SpreadsheetReader.read("turma.csv", "Nome;Turma;Matrícula;Celular\nAna Souza;13.02;777;\nBia Lima;13.01;50;63 98888-1111\nCaio Reis;13.01;;\n".toByteArray())
            .single()
        val plan = StudentImport.plan(sheet, StudentImport.guessMapping(sheet), database.borrowerDao().getAllBorrowersSnapshot())
        assertEquals(2, plan.newOnes.size)

        // Um segundo aparelho pode ter cadastrado a Bia enquanto a prévia estava aberta: ela não entra duas vezes.
        repository.insertBorrower(BorrowerEntity(name = "Bia Lima", type = "Aluno", identifier = "50", classRoom = "13.01"))
        assertEquals(1, repository.insertBorrowers(plan.toBorrowers()))

        val all = database.borrowerDao().getAllBorrowersSnapshot()
        assertEquals(listOf("Ana Souza", "Bia Lima", "Caio Reis"), all.map { it.name })
        val caio = all.single { it.name == "Caio Reis" }
        assertEquals("13.01", caio.classRoom)
        assertEquals("Aluno", caio.type)
        assertTrue("recebe identificador para cópia e sincronização", caio.uid.isNotBlank())
        assertEquals(5_000L, caio.updatedAt)
    }
}
