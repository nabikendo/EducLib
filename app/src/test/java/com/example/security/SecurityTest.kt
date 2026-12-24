package com.example.security

import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.data.SafeImage
import com.example.data.SharedFiles
import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SecurityTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun lock_onlyAfterTheGracePeriod_andOnlyWhenEnabled() {
        assertFalse(AppLock.shouldLock(true, 1_000, 1_000 + AppLock.GRACE_MS - 1))
        assertTrue(AppLock.shouldLock(true, 1_000, 1_000 + AppLock.GRACE_MS))
        assertFalse(AppLock.shouldLock(false, 1_000, 9_999_999))
        assertFalse(AppLock.shouldLock(true, null, 9_999_999))
    }

    private fun share(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    @Test fun sharing_neverReachesPrivateData() {
        assertNotNull(share(SharedFiles.file(context, "a.csv").apply { writeText("x") }))
        assertNotNull(share(SharedFiles.update(context).apply { writeText("x") }))
        for (private in listOf(File(context.filesDir, "restored_media/reader_1.jpg"), context.getDatabasePath("school_library_db"), File(context.filesDir, "book_photos/a.jpg"), File(context.cacheDir, "restore_1.zip"))) {
            assertThrows(private.name, IllegalArgumentException::class.java) { share(private) }
        }
    }

    @Test fun cleanUp_removesOldCopiesAndKeepsRecentOnes() {
        val old = SharedFiles.file(context, "velho.pdf").apply { writeText("x"); setLastModified(1_000) }
        val fresh = SharedFiles.file(context, "novo.pdf").apply { writeText("x") }
        val legacy = File(context.cacheDir, "EducLib_backup_v2.json").apply { writeText("x") }
        val other = File(context.cacheDir, "outro.txt").apply { writeText("x") }
        val plain = listOf("library_backup_auto.json", "library_backup_auto.tmp").map { File(context.filesDir, it).apply { writeText("{}") } }
        val database = context.getDatabasePath("school_library_db").apply { parentFile?.mkdirs(); writeText("x") }
        SharedFiles.cleanUp(context)
        assertFalse(old.exists()); assertTrue(fresh.exists()); assertFalse(legacy.exists()); assertTrue(other.exists())
        // O antigo backup em texto sai; o banco cifrado fica.
        plain.forEach { assertFalse(it.name, it.exists()) }
        assertTrue(database.exists())
    }

    @Test fun photo_losesItsLocation_andIsLimitedInSize() {
        val file = File(context.cacheDir, "foto.jpg")
        file.outputStream().use { Bitmap.createBitmap(4000, 2000, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) }
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "10/1,11/1,12/1"); setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "S"); saveAttributes()
        }
        assertNotNull("a foto de teste precisa ter localização", ExifInterface(file.path).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        val clean = SafeImage.reencode(file.inputStream())!!
        assertNull(ExifInterface(ByteArrayInputStream(clean)).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertEquals(1600 to 800, SafeImage.size(clean))
    }

    @Test fun nonImage_isRefused_andPlaceholdersAreNotCovers() {
        assertNull(SafeImage.reencode("<html>".byteInputStream()))
        assertFalse(SafeImage.looksLikeCover(1, 1))
        assertFalse(SafeImage.looksLikeCover(480, 77))
        assertTrue(SafeImage.looksLikeCover(323, 500))
    }
}
