package com.example.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.catalog.CatalogView
import com.example.catalog.OpenCatalog
import com.example.ui.theme.MyApplicationTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A tela da consulta do acervo. As janelas com campo de texto são testadas no emulador (SchoolRecordsDialogTest). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class CatalogViewTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun catalogShowsTheAddressOrSaysThereIsNoNetwork() {
        var open by mutableStateOf<OpenCatalog?>(OpenCatalog(47322, listOf("192.168.0.7")))
        rule.setContent { MyApplicationTheme { Column(Modifier.verticalScroll(rememberScrollState())) { CatalogView(open, false, null, "", {}, {}, {}) } } }
        rule.onNodeWithTag("endereco_consulta").assertExists()
        rule.onNodeWithTag("qr_consulta").assertExists()
        open = OpenCatalog(47322, emptyList())
        rule.waitForIdle()
        rule.onNodeWithTag("qr_consulta").assertDoesNotExist()
        rule.onNodeWithText("não está em nenhuma rede", substring = true).assertExists()
    }
}
