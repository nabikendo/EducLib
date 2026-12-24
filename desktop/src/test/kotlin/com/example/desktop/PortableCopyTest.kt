package com.example.desktop

import com.example.data.*
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipInputStream
import javax.imageio.ImageIO
import kotlin.test.*

class PortableCopyTest {
    private val dir = Files.createTempDirectory("copia")
    private fun image(w: Int, h: Int) = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
    private fun store(name: String) = LibraryStore(dir.resolve(name).resolve("biblioteca.json"))

    @Test fun protectedCopy_takesPhotos_opensOnlyWithThePassword_andReplacesEverything() {
        val s = store("a")
        val id = s.saveBook(BookEntity(title = "Areia", author = "Jorge", genre = "", year = 1937, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1))
        val ana = s.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1"))
        s.covers.save(id, assertNotNull(DesktopCovers.clean(image(400, 600)))); s.readerPhotos.save(ana, byteArrayOf(1, 2, 3))
        val file = dir.resolve("x.educlib")
        Files.newOutputStream(file).use { s.writeProtected("tres-palavras-1", it) }
        assertTrue(PortableCopy.needsPassword(file))
        assertFalse(String(Files.readAllBytes(file), Charsets.ISO_8859_1).contains("manifest"))
        assertFails { PortableCopy.open(file, "errada-errada") }
        assertFailsWith<StoreException> { PortableCopy.open(file) }

        val other = store("b")
        val stale = other.saveBook(BookEntity(title = "Velho", author = "X", genre = "", year = 1, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1))
        repeat(3) { other.covers.save(stale + 5 + it, byteArrayOf(9)) }
        other.restore(PortableCopy.open(file, "tres-palavras-1"))
        assertEquals(s.data.value, other.data.value)
        assertEquals(listOf(id), other.covers.ids())
        assertContentEquals(Files.readAllBytes(s.covers.file(id)), Files.readAllBytes(other.covers.file(id)))
        assertContentEquals(byteArrayOf(1, 2, 3), Files.readAllBytes(other.readerPhotos.file(ana)))
    }

    @Test fun mergingACopyBringsPhotosToTheRightRecords() {
        fun book(title: String) = BookEntity(title = title, author = "A", genre = "", year = 1, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1)
        val a = store("m1"); val b = store("m2")
        val areia = a.saveBook(book("Areia")); val comum = a.saveBook(book("Comum")); val ana = a.saveBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1"))
        a.covers.save(areia, byteArrayOf(1)); a.covers.save(comum, byteArrayOf(2)); a.readerPhotos.save(ana, byteArrayOf(3))
        val mine = b.saveBook(book("Comum")); b.covers.save(mine, byteArrayOf(9)); b.saveBorrower(BorrowerEntity(name = "Bia", type = "Aluno", identifier = "2"))
        b.covers.save(mine + 1, byteArrayOf(7)) // sobra de um livro apagado, no número que o Areia vai receber
        val file = dir.resolve("m.educlib"); Files.newOutputStream(file).use { a.writeProtected("tres-palavras-1", it) }

        b.mergeBackup(PortableCopy.open(file, "tres-palavras-1"), preferIncoming = false)

        val ids = b.data.value.books.associate { it.title to it.id }
        assertEquals(setOf("Comum", "Areia"), ids.keys)
        assertContentEquals(byteArrayOf(1), Files.readAllBytes(b.covers.file(ids.getValue("Areia"))))
        assertContentEquals(byteArrayOf(9), Files.readAllBytes(b.covers.file(mine)))
        val readers = b.data.value.borrowers.associate { it.name to it.id }
        assertContentEquals(byteArrayOf(3), Files.readAllBytes(b.readerPhotos.file(readers.getValue("Ana"))))
        assertNull(b.readerPhotos.find(readers.getValue("Bia")))
    }

    @Test fun thousandsOfPhotosFitInOneCopy() {
        val s = store("mil")
        val books = (1..1500).map { BookEntity(id = it, title = "L$it", author = "A", genre = "", year = 1, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1) }
        s.importBackup(BackupPayload(BackupFormat.CURRENT_FORMAT_VERSION, 1, books, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()))
        books.forEach { s.covers.save(it.id, "capa ${it.id}".toByteArray()) }
        val file = dir.resolve("mil.educlib"); s.saveProtected("tres-palavras-1", file)

        val copy = PortableCopy.open(file, "tres-palavras-1")
        assertEquals(1500, copy.coverIds.size)
        val other = store("mil-de-volta").also { it.restore(copy) }
        assertEquals((1..1500).toSet(), other.covers.ids().toSet())
        assertEquals("capa 1207", Files.readString(other.covers.file(1207)))
        assertFalse(Files.exists(dir.resolve("mil-de-volta/fotos-importando")))
    }

    @Test fun ifTheCopyDisappearsBeforeImporting_nothingChanges() {
        val s = store("d1"); val other = store("d2")
        fun LibraryStore.add(title: String, cover: Byte) = saveBook(BookEntity(title = title, author = "A", genre = "", year = 1, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1)).also { covers.save(it, byteArrayOf(cover)) }
        s.add("Da cópia", 1); val mine = other.add("Daqui", 2)
        val file = dir.resolve("d.educlib"); s.saveProtected("tres-palavras-1", file)
        val whole = Files.readAllBytes(file)
        val copy = PortableCopy.open(file, "tres-palavras-1")
        val before = other.data.value
        for (damage in listOf<() -> Unit>({ Files.write(file, whole.copyOf(whole.size - 1)) }, { Files.delete(file) })) {
            damage()
            assertFails { other.restore(copy) }
            assertFails { other.mergeBackup(copy, preferIncoming = true) }
            assertEquals(before, other.data.value)
            assertContentEquals(byteArrayOf(2), Files.readAllBytes(other.covers.file(mine)))
            assertFalse(Files.exists(dir.resolve("d2/fotos-importando")))
        }
    }

    @Test fun aCutCopyIsRefusedWhenOpening() {
        val s = store("corte")
        val id = s.saveBook(BookEntity(title = "Areia", author = "A", genre = "", year = 1, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1))
        s.covers.save(id, java.util.Random(7).let { r -> ByteArray(3 * 1024 * 1024).also(r::nextBytes) })
        val file = dir.resolve("corte.educlib"); s.saveProtected("tres-palavras-1", file)
        assertEquals(setOf(id), PortableCopy.open(file, "tres-palavras-1").coverIds)
        val bytes = Files.readAllBytes(file)
        for (size in listOf(bytes.size - 1, bytes.size / 2, 32 + 1024 * 1024 + 16)) {
            Files.write(file, bytes.copyOf(size))
            assertFailsWith<BackupPasswordException>("com $size bytes") { PortableCopy.open(file, "tres-palavras-1") }
        }
    }

    @Test fun aFailedSaveKeepsTheCopyThatWasThere() {
        val s = store("falha")
        val id = s.saveBook(BookEntity(title = "Areia", author = "A", genre = "", year = 1, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1))
        val folder = Files.createDirectories(dir.resolve("pendrive")); val file = folder.resolve("x.educlib")
        s.saveProtected("tres-palavras-1", file)
        val good = Files.readAllBytes(file)
        s.covers.save(id, ByteArray(BackupFormat.MAX_PHOTO_BYTES + 1))
        assertFailsWith<StoreException> { s.saveProtected("tres-palavras-1", file) }
        assertContentEquals(good, Files.readAllBytes(file))
        assertEquals(listOf(file), Files.list(folder).use { it.toList() })
    }

    @Test fun zipHasTheIndexTheAndroidAppChecks() {
        val s = store("c")
        val out = ByteArrayOutputStream(); PortableCopy.writeZip(s.data.value.toSnapshot(), s.covers, s.readerPhotos, out)
        val names = mutableMapOf<String, String>()
        ZipInputStream(out.toByteArray().inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break; names[e.name] = String(z.readAllBytes()) } }
        assertEquals(setOf("manifest.json", "media-index.json"), names.keys)
        val index = org.json.JSONObject(names["media-index.json"]!!)
        assertEquals(0, index.getJSONArray("bookPhotoIds").length() + index.getJSONArray("borrowerPhotoIds").length())
    }

    @Test fun coversAreCleanedAndPlaceholdersRefused() {
        assertNull(DesktopCovers.clean(image(1, 1))); assertNull(DesktopCovers.clean("<html>".toByteArray()))
        val big = ImageIO.read(DesktopCovers.clean(image(2000, 3000))!!.inputStream())
        assertEquals(800 to 1200, big.width to big.height)
        assertNull(DesktopCovers.download("http://example.com/a.jpg"))
    }

    @Test fun lensShaderCompilesHere() {
        assertNotNull(DesktopGlassEffects.create(com.example.glass.LensSpec(androidx.compose.ui.geometry.Size(200f, 60f), 28f, 30f, 22f, 26f, 9f)))
    }
}
