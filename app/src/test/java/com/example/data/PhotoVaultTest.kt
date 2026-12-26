package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.drawable.toBitmap
import androidx.test.core.app.ApplicationProvider
import coil.ImageLoader
import coil.request.ErrorResult
import coil.request.SuccessResult
import com.example.ui.readerPhotoRequest
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** As fotos dos leitores cifradas na pasta do app. A chave do Android Keystore é testada no emulador (EncryptedPhotosTest). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoVaultTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val key = ByteArray(32) { it.toByte() }
    private lateinit var files: File

    @Before fun open() { files = File(context.filesDir, "cofre_${System.nanoTime()}").apply { mkdirs() } }
    @After fun close() { files.deleteRecursively(); PhotoVault.use(null) }

    private fun old(path: String, bytes: ByteArray) = File(files, path).apply { parentFile!!.mkdirs(); writeBytes(bytes) }
    private fun File.sealed() = LocalCrypto.isSealed(readBytes())

    @Test fun photosFromOlderVersionsAreSealedInPlaceAndCoversAreLeftAlone() {
        val face = old("reader_photos/reader_1.jpg", byteArrayOf(1, 2, 3))
        val restored = old("restored_media/reader_5_1.jpg", byteArrayOf(4, 5, 6))
        val cover = old("restored_media/book_5_1.jpg", byteArrayOf(7, 8, 9))
        val leftover = old("reader_photos/reader_1.jpg.cifrando", byteArrayOf(1, 2))
        val vault = PhotoVault { key }
        assertArrayEquals(byteArrayOf(1, 2, 3), vault.read(face))

        assertEquals(2, vault.sealOld(files))
        assertEquals(0, vault.sealOld(files))

        assertTrue(face.sealed() && restored.sealed())
        assertFalse(cover.sealed() || leftover.exists())
        // Outra abertura do app, com a mesma chave.
        val again = PhotoVault { key }
        assertArrayEquals(byteArrayOf(1, 2, 3), again.read(face))
        assertArrayEquals(byteArrayOf(4, 5, 6), again.read(restored))
        assertArrayEquals(byteArrayOf(7, 8, 9), cover.readBytes())
    }

    @Test fun withoutAKeyThePhotoIsKeptAndSealedNextTime() {
        val face = File(files, "reader_photos").apply { mkdirs() }.resolve("reader_1.jpg")
        val broken = PhotoVault { error("O Android não devolveu a chave.") }
        broken.save(face, byteArrayOf(1, 2, 3))
        assertEquals(0, broken.sealOld(files))
        assertArrayEquals(byteArrayOf(1, 2, 3), broken.read(face))
        assertEquals(1, PhotoVault { key }.sealOld(files))
        assertTrue(face.sealed())
        // Já cifrada e sem a chave: não aparece, e o arquivo continua lá para quando ela voltar.
        assertNull(broken.read(face))
        assertArrayEquals(byteArrayOf(1, 2, 3), PhotoVault { key }.read(face))
    }

    @Test fun theScreenShowsASealedPhotoAndFailsQuietlyOnADamagedOne() = runBlocking {
        val vault = PhotoVault { key }
        PhotoVault.use(vault)
        val jpeg = ByteArrayOutputStream().also { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
        val face = File(files, "reader_1.jpg").also { vault.save(it, jpeg) }
        assertTrue(face.sealed())
        val loader = ImageLoader(context)

        val shown = loader.execute(readerPhotoRequest(context, face))
        val pixel = (shown as SuccessResult).drawable.toBitmap().copy(Bitmap.Config.ARGB_8888, false).getPixel(4, 4)
        assertTrue("a cor lida foi ${Integer.toHexString(pixel)}", Color.red(pixel) > 200 && Color.blue(pixel) < 60)

        val damaged = File(files, "reader_2.jpg").apply { writeBytes(face.readBytes().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }) }
        assertTrue(loader.execute(readerPhotoRequest(context, damaged)) is ErrorResult)
        loader.shutdown()
    }
}
