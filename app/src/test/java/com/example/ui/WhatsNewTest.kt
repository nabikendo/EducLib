package com.example.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WhatsNewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** O arquivo de novidades entra no APK e tem o texto da versão que está sendo compilada. */
    @Test
    fun apkCarriesTheNotesOfThisVersion() {
        val notes = WhatsNew.installed(context)
        assertNotNull(
            "Escreva as novidades da versão ${BuildConfig.VERSION_NAME} em novidades/NOVIDADES.md (\"## ${BuildConfig.VERSION_NAME}\").",
            notes
        )
        assertTrue(notes!!.blocks.isNotEmpty())
    }

    /** O APK leva o mesmo arquivo que o workflow publica como texto da release. */
    @Test
    fun assetIsTheRepositoryFile() {
        val bundled = context.assets.open(NEWS_ASSET).bufferedReader().use { it.readText() }
        val repository = java.io.File("../novidades/NOVIDADES.md").readText()
        assertEquals(repository, bundled)
    }

    @Test
    fun showsOnceAfterAnUpdate() {
        val prefs = context.getSharedPreferences("whats_new_preferences", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        WhatsNew.markSeen(context, "0.0.1")
        val pending = WhatsNew.pending(context)
        assertEquals(BuildConfig.VERSION_NAME, pending.first().version)
        WhatsNew.markSeen(context, BuildConfig.VERSION_NAME)
        assertTrue(WhatsNew.pending(context).isEmpty())
    }

    @Test
    fun noNewsIsRecordedAsSeen() {
        val prefs = context.getSharedPreferences("whats_new_preferences", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        WhatsNew.markSeen(context, BuildConfig.VERSION_NAME)
        assertTrue(WhatsNew.pending(context).isEmpty())
        assertEquals(BuildConfig.VERSION_NAME, WhatsNew.lastSeen(context))
    }

    @Test
    fun listsVersionsInPortuguese() {
        assertEquals("17.2.0", versionList(listOf("17.2.0")))
        assertEquals("17.2.0 e 17.1.1", versionList(listOf("17.2.0", "17.1.1")))
        assertEquals("17.2.0, 17.1.1 e 17.1.0", versionList(listOf("17.2.0", "17.1.1", "17.1.0")))
    }
}
