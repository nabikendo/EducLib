package com.example.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.security.PhotoKey
import java.io.File
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** As fotos dos leitores cifradas com uma chave do Android Keystore de verdade. Roda num emulador no CI (job "device-tests"). */
@RunWith(AndroidJUnit4::class)
class EncryptedPhotosTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val files = File(context.cacheDir, "teste_fotos")

    @Before fun clean() { files.deleteRecursively() }
    @After fun cleanAfter() { files.deleteRecursively() }

    @Test
    fun anOldPhotoIsSealedAndOpensAgainWithTheKeyKeptByAndroid() {
        val photo = File(files, "reader_photos/reader_1.jpg").apply { parentFile!!.mkdirs(); writeBytes("foto da Ana".toByteArray()) }
        fun vault() = PhotoVault { PhotoKey.existing(context) ?: PhotoKey.create(context) }

        assertEquals(1, vault().sealOld(files))
        assertTrue(LocalCrypto.isSealed(photo.readBytes()))
        // Cada um lê a chave do disco de novo, como depois de fechar e abrir o app.
        assertArrayEquals("foto da Ana".toByteArray(), vault().read(photo))
        assertEquals(0, vault().sealOld(files))
        assertArrayEquals(PhotoKey.existing(context), PhotoKey.existing(context))
    }
}
