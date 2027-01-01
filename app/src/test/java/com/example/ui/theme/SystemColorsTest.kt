package com.example.ui.theme

import android.content.Context
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** As cores do papel de parede vêm prontas do Android. As telas usam a letra de destaque dentro e fora do destaque, e ela tem de se ler nos dois. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemColorsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** As cores de fábrica do Android trazem um destaque forte, com letra branca no claro e preta no escuro. */
    private val strong get() = listOf(false to dynamicLightColorScheme(context), true to dynamicDarkColorScheme(context))
    private val soft = listOf(false to lightColorScheme(), true to darkColorScheme())

    @Test fun highlightedTextIsReadableInsideAndOutsideTheHighlight() {
        for ((dark, scheme) in strong + soft) {
            val p = Appearance.fromScheme(EducColors.palette(EducAccent.VERDE, dark), scheme)
            for ((where, behind) in listOf("destaque" to p.accentSoft, "destaque forte" to p.accentSoftStrong, "cartão" to p.surface, "fundo" to p.paper)) {
                val ratio = contrastRatio(p.accentDeep, behind)
                assertTrue("letra de destaque no $where, escuro=$dark: %.2f".format(ratio), ratio >= 4.5)
            }
            assertEquals("o destaque continua sendo um fundo do tema", dark, contrastRatio(p.accentSoft, androidx.compose.ui.graphics.Color.Black) < 4.5)
        }
    }

    @Test fun softHighlightStaysAsTheSystemSentIt() {
        for ((dark, scheme) in soft) {
            val p = Appearance.fromScheme(EducColors.palette(EducAccent.VERDE, dark), scheme)
            assertEquals(listOf(scheme.secondaryContainer, scheme.primaryContainer, scheme.onSecondaryContainer), listOf(p.accentSoft, p.accentSoftStrong, p.accentDeep))
        }
    }
}
