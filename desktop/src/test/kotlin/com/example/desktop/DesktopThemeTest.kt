package com.example.desktop

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AppMode
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.TextSize
import com.example.ui.theme.contrastRatio
import java.nio.file.Files
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Tema do computador: letra maior na janela e nos diálogos, e texto legível no modo escuro. */
class DesktopThemeTest {
    @get:Rule val rule = createComposeRule()

    @Test fun biggerTextReachesTheWindowAndItsDialogs() {
        val prefs = DesktopPreferences(Files.createTempDirectory("educlib-letra"))
        prefs.textSize = TextSize.MAIOR
        var system = 0f
        var window = 0f
        var dialog = 0f
        rule.setContent {
            system = LocalDensity.current.fontScale
            DesktopTheme(prefs) {
                window = LocalDensity.current.fontScale
                AlertDialog(
                    onDismissRequest = {},
                    confirmButton = { TextButton(onClick = {}) { Text("Ok") } },
                    text = {
                        dialog = LocalDensity.current.fontScale
                        Text("Livro atrasado")
                    }
                )
            }
        }
        rule.waitForIdle()
        assertEquals(system * 1.3f, window, 0.001f)
        assertEquals(window, dialog, 0.001f)
    }

    @Test fun normalSizeKeepsTheSystemScale() {
        val prefs = DesktopPreferences(Files.createTempDirectory("educlib-letra"))
        var system = 0f
        var window = 0f
        rule.setContent {
            system = LocalDensity.current.fontScale
            DesktopTheme(prefs) { window = LocalDensity.current.fontScale }
        }
        rule.waitForIdle()
        assertEquals(system, window, 0.001f)
    }

    @Test fun textWithoutItsOwnColorIsReadableInDarkMode() {
        val prefs = DesktopPreferences(Files.createTempDirectory("educlib-escuro"))
        prefs.mode = AppMode.ESCURO
        var color = Color.Unspecified
        var paper = Color.Unspecified
        rule.setContent {
            DesktopTheme(prefs) {
                color = LocalContentColor.current
                paper = LibraryPaper
            }
        }
        rule.waitForIdle()
        assertTrue(contrastRatio(color, paper) >= 7.0, "contraste ${contrastRatio(color, paper)}")
    }
}
