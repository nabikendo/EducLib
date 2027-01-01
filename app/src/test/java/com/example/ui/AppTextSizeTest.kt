package com.example.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.Appearance
import com.example.ui.theme.TextSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.example.ui.theme.AppMode
import com.example.ui.theme.EducColors
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.contrastRatio
import org.junit.After
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tamanho da letra em Ajustes > Tema: muda a escala de fonte da tela inteira, somada à do Android.
 * E o modo escuro: texto sem cor própria não pode sair preto sobre o fundo escuro.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppTextSizeTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After fun reset() {
        Appearance.setTextSize(context, TextSize.NORMAL)
        Appearance.setMode(context, AppMode.SISTEMA)
    }

    @Test fun normalLeavesTheScreenAsItIs() {
        Appearance.setTextSize(context, TextSize.NORMAL)
        assertSame(context, Appearance.withTextSize(context))
    }

    @Test fun biggerTextReachesComposeThroughTheContext() {
        val system = context.resources.configuration.fontScale
        Appearance.setTextSize(context, TextSize.MAIOR)
        val wrapped = Appearance.withTextSize(context)
        assertEquals(system * 1.3f, wrapped.resources.configuration.fontScale, 0.001f)
        // Diálogos e menus montam a densidade a partir do contexto, então leem esta mesma escala.
        assertEquals(system * 1.3f, Density(wrapped).fontScale, 0.001f)
    }

    @Test fun addsToTheAndroidSetting() {
        val bigSystem = context.createConfigurationContext(Configuration(context.resources.configuration).apply { fontScale = 1.2f })
        Appearance.setTextSize(context, TextSize.GRANDE)
        assertEquals(1.2f * 1.15f, Appearance.withTextSize(bigSystem).resources.configuration.fontScale, 0.001f)
    }

    @Test fun choiceIsKept() {
        Appearance.setTextSize(context, TextSize.ENORME)
        Appearance.load(context)
        assertEquals(TextSize.ENORME, Appearance.textSize)
    }

    @Test fun textWithoutItsOwnColorIsReadableInDarkMode() {
        Appearance.setMode(context, AppMode.ESCURO)
        assertTrue(EducColors.current.isDark)
        var color = Color.Unspecified
        rule.setContent { MyApplicationTheme { color = LocalContentColor.current } }
        rule.waitForIdle()
        assertTrue("contraste ${contrastRatio(color, EducColors.current.paper)}", contrastRatio(color, EducColors.current.paper) >= 7.0)
    }
}
