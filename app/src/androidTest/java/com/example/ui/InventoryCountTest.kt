package com.example.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.BookEntity
import com.example.tools.BookCount
import com.example.tools.InventoryState
import com.example.tools.InventoryView
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A pergunta "Quantos estão na estante?" do inventário, num Android de verdade (job "device-tests" do CI).
 * No Robolectric, um campo de texto dentro de um diálogo pede medida sem parar e o teste nunca termina.
 */
@RunWith(AndroidJUnit4::class)
class InventoryCountTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val quimica = BookEntity(id = 2, title = "Química", author = "Brown", isbn = "9788535902778", genre = "", year = 2005, location = "", photoPath = null, totalQuantity = 5, availableQuantity = 4, uid = "u2")
    private var state by mutableStateOf<InventoryState?>(InventoryState(startedAt = 1_796_000_000_000))
    private val replies = mutableListOf<List<String?>>()
    private var waiting = false

    @Test fun camera_waitsForTheAnswer_andOnlyThenCounts() {
        rule.setContent {
            MyApplicationTheme {
                InventoryView(
                    listOf(quimica), emptyList(), emptyList(), state, { state = it }, onExport = { _, _ -> }, onExportPdf = { _, _ -> },
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    scanButton = { reply, asking, onCode ->
                        waiting = asking
                        LaunchedEffect(reply) { reply?.let { replies += listOf("${it.kind}", it.title, it.detail, it.tally) } }
                        Button(onClick = { onCode("9788535902778") }) { Text("CAM") }
                    }
                )
            }
        }
        rule.onNodeWithText("CAM").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue("com a pergunta aberta, a câmera espera e nada é contado", waiting && replies.isEmpty() && state!!.counts.isEmpty())
        rule.onNodeWithTag("contagem").performTextReplacement("9")
        rule.onNodeWithText("O cadastro tem só 5.").assertExists()
        rule.onNodeWithTag("contagem").performTextReplacement("3")
        rule.onNodeWithTag("confirmar_contagem").performClick()
        rule.waitForIdle()
        assertTrue("respondida a pergunta, a câmera volta a ler", !waiting)
        assertEquals(listOf(listOf<String?>("PROBLEM", "Química", "3 de 4 exemplares", "1 de 1")), replies)
        assertEquals(BookCount(3, 4), state!!.counts["u2"])
        rule.onNodeWithText("Falta 1 de 4 · Brown").assertExists()
    }
}
