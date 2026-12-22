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
