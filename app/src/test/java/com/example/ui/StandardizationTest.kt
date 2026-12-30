package com.example.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Padronização: taxa de tela, canal Play/GitHub, cópia de configurações, busca e diagnóstico. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StandardizationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun mode(id: Int, rate: Float, w: Int = 1080, h: Int = 2400) =
        AppPrefs.DisplayModeInfo(id, w, h, rate)

    @Test fun refreshRateUsesTheFastestTheScreenOffers() {
        val modes = listOf(mode(1, 60f), mode(2, 90f), mode(3, 120f))
        assertEquals(3, AppPrefs.chooseDisplayMode(modes, 1080, 2400, limit60 = false)?.id)
        assertEquals(1, AppPrefs.chooseDisplayMode(modes, 1080, 2400, limit60 = true)?.id)
    }

    @Test fun refreshRateNeverForcesBeyondA60HzScreen() {
        val modes = listOf(mode(1, 60f))
        assertEquals(60f, AppPrefs.chooseDisplayMode(modes, 1080, 2400, limit60 = false)?.refreshRate)
    }

    @Test fun refreshRateKeepsTheCurrentResolution() {
        // Um modo rápido em resolução menor não pode trocar a resolução da tela.
        val modes = listOf(mode(1, 60f), mode(2, 120f, w = 720, h = 1600))
        assertEquals(1, AppPrefs.chooseDisplayMode(modes, 1080, 2400, limit60 = false)?.id)
    }

    @Test fun playChannelHidesTheGithubUpdater() {
        assertTrue(AppPrefs.isPlayChannel("play", null))
        assertTrue(AppPrefs.isPlayChannel("github", "com.android.vending"))
        assertFalse(AppPrefs.isPlayChannel("github", null))
        assertFalse(AppPrefs.isPlayChannel("github", "com.android.packageinstaller"))
    }

    @Test fun settingsBackupRoundTripsAndRejectsForeignFiles() {
        val values = mapOf("modo" to "AMOLED", "economia" to "true", "idioma" to "ENGLISH")
        assertEquals(values, SettingsBackup.decode(SettingsBackup.encode(values)))
        assertNull(SettingsBackup.decode("titulo,autor\nDom Casmurro,Machado"))
        assertNull(SettingsBackup.decode(""))
    }

    @Test fun settingsBackupCarriesNoLibraryData() {
        AppPrefs.load(context)
        val encoded = SettingsBackup.encode(SettingsBackup.currentValues(context))
        assertTrue(encoded.startsWith("educlib-configuracoes="))
        // Só chaves de preferência: nada de livro, leitor ou empréstimo.
        assertFalse(encoded.contains("livro", ignoreCase = true))
        assertFalse(encoded.contains("leitor", ignoreCase = true))
        assertFalse(encoded.contains("aluno", ignoreCase = true))
    }

    @Test fun globalSearchIgnoresAccentsAndCase() {
        assertTrue(globalSearchMatches("dom casmurro", "Dom Casmurro"))
        assertTrue(globalSearchMatches("JOAO", "João Silva", "7º A"))
        assertTrue(globalSearchMatches("7º a", "João Silva", "7º A"))
        assertFalse(globalSearchMatches("maria", "João Silva"))
        assertFalse(globalSearchMatches("j", "João Silva"))
    }

    @Test fun diagnosticHasCountsAndNoReaderData() {
        AppPrefs.load(context)
        val text = Diagnostics.text(context, bookCount = 120, borrowerCount = 45, openLoanCount = 9, overdueCount = 2)
        assertTrue(text.contains("120 livros"))
        assertTrue(text.contains("sem dados de leitores"))
        assertTrue(text.contains(com.example.BuildConfig.VERSION_NAME))
    }

    @Test fun privacyScreenStartsOffAndPersists() {
        AppPrefs.load(context)
        assertFalse(AppPrefs.privacyScreen)
        AppPrefs.setPrivacyScreen(context, true)
        AppPrefs.load(context)
        assertTrue(AppPrefs.privacyScreen)
        AppPrefs.setPrivacyScreen(context, false)
    }
}
