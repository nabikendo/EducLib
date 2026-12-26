package com.example.desktop

import com.example.data.BackupFormat
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LocalCrypto
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

/** Os dados no disco do computador: cifrados, e os arquivos em texto das versões antigas migrados sem perda. */
class LocalDataEncryptionTest {
    private val root: Path = Files.createTempDirectory("educlib-cifra")
    private val dir: Path = root.resolve("dados")
    private val data: Path = dir.resolve("biblioteca.json")
    private val keys = OwnerOnlyKeyFile(root.resolve("config/educlib/chave-local"))

    @AfterTest
    fun cleanUp() = root.toFile().deleteRecursively().let { }

    private fun bytes(p: Path) = Files.readAllBytes(p)
    private fun readable(p: Path, text: String) = String(bytes(p), Charsets.ISO_8859_1).contains(String(text.toByteArray(), Charsets.ISO_8859_1))

    /** Um biblioteca.json em texto, como as versões até a 1.6 gravavam. */
    private fun legacyJson(): String {
        val other = LibraryStore(root.resolve("outra/biblioteca.json"), OwnerOnlyKeyFile(root.resolve("chave-da-outra")))
        val book = other.saveBook(BookEntity(title = "Dom Casmurro", author = "Machado de Assis", genre = "Romance", year = 1899, location = "", photoPath = null, totalQuantity = 2, availableQuantity = 2))
        val ana = other.saveBorrower(BorrowerEntity(name = "Ana Sigilosa", type = "Aluno", identifier = "7º A", phone = "63999990000", classRoom = "7º A"))
        other.lend(book, ana)
        return other.exportJson()
    }

    @Test
    fun readerPhotosAreEncrypted_oldOnesTooAndADamagedOneDoesNotStopTheCopy() {
        val store = LibraryStore(data, keys)
        val (ana, bia, caio) = listOf("Ana", "Bia", "Caio").map { store.saveBorrower(BorrowerEntity(name = it, type = "Aluno", identifier = it, classRoom = "7º A")) }
        val photo = "foto da Ana".toByteArray()
        store.readerPhotos.save(ana, photo)
        // Como a 1.9 gravava, com o resto de uma gravação que não terminou.
        Files.write(store.readerPhotos.file(bia), "foto da Bia".toByteArray())
        Files.write(dir.resolve("leitores/foto123.tmp"), "foto da Bia".toByteArray())
        assertContentEquals("foto da Bia".toByteArray(), store.readerPhotos.read(bia))
        assertEquals(1, store.sealOldPhotos())
        assertEquals(0, store.sealOldPhotos())
        Files.list(dir.resolve("leitores")).use { files -> files.forEach { assertTrue(LocalCrypto.isSealed(bytes(it)), "$it ficou aberta") } }

        // Depois de fechar e abrir, e com uma foto danificada, a cópia leva as outras.
        val again = LibraryStore(data, keys)
        assertContentEquals(photo, again.readerPhotos.read(ana))
        assertContentEquals("foto da Bia".toByteArray(), again.readerPhotos.read(bia))
        Files.write(again.readerPhotos.file(caio), bytes(again.readerPhotos.file(ana)).also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() })
        assertNull(again.readerPhotos.read(caio))
        val copy = root.resolve("copia.educlib")
        again.saveProtected("senha-boa", copy)
        val opened = PortableCopy.open(copy, "senha-boa")
        assertEquals(setOf(ana, bia), opened.readerIds)
        // Em outro computador, com outra chave, as fotos da cópia abrem e também ficam cifradas.
        val other = LibraryStore(root.resolve("outra/biblioteca.json"), OwnerOnlyKeyFile(root.resolve("chave-da-outra")))
        other.restore(opened)
        assertContentEquals(photo, other.readerPhotos.read(ana))
        assertTrue(LocalCrypto.isSealed(bytes(other.readerPhotos.file(bia))))
    }

    @Test
    fun plaintextFilesFromOlderVersionsAreSealedWithoutLosingAnything() {
        val json = legacyJson()
        Files.createDirectories(DailyCopies.folder(dir))
        Files.writeString(data, json)
        Files.writeString(dir.resolve("biblioteca.json.bak"), json.replace("Dom Casmurro", "Dom Casmurro (antes)"))
        val daily = DailyCopies.folder(dir).resolve("biblioteca-2026-12-20.json")
        Files.writeString(daily, json)
        Files.writeString(dir.resolve("biblioteca.json.tmp"), json) // resto de uma gravação interrompida
        val expected = LibraryData.from(BackupFormat.fromJson(json)!!)

        val store = LibraryStore(data, keys)

        assertEquals(expected.borrowers, store.data.value.borrowers)
        assertEquals(expected.books, store.data.value.books)
        assertEquals(expected.loans, store.data.value.loans)
        for (file in listOf(data, dir.resolve("biblioteca.json.bak"), daily)) {
            assertTrue(LocalCrypto.isSealed(bytes(file)), "$file ficou em texto")
            assertFalse(readable(file, "Ana Sigilosa"), "$file ainda mostra o nome")
        }
        assertFalse(Files.exists(dir.resolve("biblioteca.json.tmp")))
        // Byte a byte: a cópia anterior e a diária são as mesmas de antes, só que cifradas.
        val key = keys.read()!!
        assertEquals(json.replace("Dom Casmurro", "Dom Casmurro (antes)"), LocalCrypto.open(key, bytes(dir.resolve("biblioteca.json.bak"))).toString(Charsets.UTF_8))
        assertEquals(json, LocalCrypto.open(key, bytes(daily)).toString(Charsets.UTF_8))
        // A cópia diária continua abrindo em "Importar cópia" neste computador.
        assertEquals(expected.borrowers, PortableCopy.open(daily, local = store::openLocalCopy).payload.borrowers)
        // E abre de novo depois de fechar o app.
        assertEquals(store.data.value, LibraryStore(data, keys).data.value)
    }

    @Test
    fun newDataIsSealedFromTheStart() {
        val store = LibraryStore(data, keys)
        store.saveBorrower(BorrowerEntity(name = "Bruno Reservado", type = "Aluno", identifier = "8º B", classRoom = "8º B"))
        store.saveBorrower(BorrowerEntity(name = "Carla", type = "Aluno", identifier = "8º B", classRoom = "8º B"))
        DailyCopies.run(dir, store.sealedCopy())
        for (file in listOf(data, dir.resolve("biblioteca.json.bak")) + DailyCopies.existing(DailyCopies.folder(dir))) {
            assertTrue(LocalCrypto.isSealed(bytes(file)), "$file ficou em texto")
            assertFalse(readable(file, "Bruno Reservado"))
        }
        assertEquals(2, LibraryStore(data, keys).data.value.borrowers.size)
    }

    @Test
    fun missingKeyDoesNotTouchSealedDataNorCreateANewKey() {
        LibraryStore(data, keys).saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "7º A", classRoom = "7º A"))
        val before = bytes(data)
        val elsewhere = OwnerOnlyKeyFile(root.resolve("outro-usuario/chave-local"))

        val error = assertFailsWith<StoreException> { LibraryStore(data, elsewhere) }

        assertTrue(error.message!!.contains("Nada foi apagado"))
        assertContentEquals(before, bytes(data))
        assertNull(elsewhere.read(), "não pode criar uma chave nova por cima de dados cifrados")
    }

    @Test
    fun wrongKeyIsReportedAndLeavesTheFileAlone() {
        LibraryStore(data, keys).saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "7º A", classRoom = "7º A"))
        val before = bytes(data)
        val other = OwnerOnlyKeyFile(root.resolve("outra-chave/chave-local")).also { it.create() }

        assertFailsWith<StoreException> { LibraryStore(data, other) }
        assertContentEquals(before, bytes(data))
        // Uma cópia diária de outro computador também não abre aqui.
        val foreign = LocalCrypto.seal(other.read()!!, legacyJson().toByteArray())
        val file = root.resolve("copia-de-outro.json").also { Files.write(it, foreign) }
        assertFailsWith<StoreException> { PortableCopy.open(file, local = LibraryStore(data, keys)::openLocalCopy) }
        assertFailsWith<StoreException> { PortableCopy.open(file) }
    }

    @Test
    fun keyFileIsOnlyReadableByTheOwner() {
        val key = keys.create()
        assertContentEquals(key, keys.read())
        assumeTrue(Files.getFileStore(root).supportsFileAttributeView("posix"))
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(keys.location)))
        assertEquals("rwx------", PosixFilePermissions.toString(Files.getPosixFilePermissions(keys.location.parent)))
    }

    @Test
    fun damagedKeyIsReported() {
        Files.createDirectories(keys.location.parent)
        Files.write(keys.location, ByteArray(5))
        assertFailsWith<StoreException> { keys.read() }
    }

    @Test
    fun dpapiProtectsTheKeyOnWindows() {
        assumeTrue(System.getProperty("os.name").lowercase().contains("win"))
        val dpapi = DpapiKeyFile(root.resolve("chave-local.dpapi"))
        val key = dpapi.create()
        assertNotNull(dpapi.read())
        assertContentEquals(key, dpapi.read())
        assertFalse(bytes(dpapi.location).contentEquals(key), "a chave não pode ficar gravada como está")
        // O app inteiro com a chave do Windows.
        val store = LibraryStore(data, dpapi)
        store.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "7º A", classRoom = "7º A"))
        assertEquals(1, LibraryStore(data, dpapi).data.value.borrowers.size)
    }
}
