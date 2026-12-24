package com.example.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.example.keyboard.KeyboardTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** Toca nas teclas desenhadas e confere o que chega ao campo. */
class DesktopKeyboardTest {
    private var text by mutableStateOf("")

    @Test fun typingOnTheScreen_reachesTheField() {
        var t = 0L
        ImageComposeScene(800, 520, Density(1f)) {
            MaterialTheme { DesktopKeyboardHost(KeyboardTheme.MARFIM, androidx.compose.runtime.remember { PhysicalKeys() }) { Column { OutlinedTextField(text, { text = it }, singleLine = true) } } }
        }.let { s ->
            // As animações seguem o tempo dos quadros, mas segurar a tecla conta o tempo do relógio. Espera os dois: numa
            // máquina rápida, 700 ms de quadros passavam em menos de 330 ms e as opções da tecla não abriam.
            fun run(ms: Long) {
                val end = t + ms; val start = System.nanoTime()
                while (t < end || System.nanoTime() - start < ms * 1_000_000) { s.render(t * 1_000_000); t += 16; Thread.sleep(2) }
            }
            fun click(x: Float, y: Float, hold: Long = 40) {
                s.sendPointerEvent(PointerEventType.Move, Offset(x, y)); s.sendPointerEvent(PointerEventType.Press, Offset(x, y)); run(hold)
                s.sendPointerEvent(PointerEventType.Release, Offset(x, y)); run(60)
            }
            fun shot(n: String) = File("build/telas").apply { mkdirs() }.let { File(it, "$n.png").writeBytes(s.render(t * 1_000_000).encodeToData()!!.bytes) }
            run(200); click(100f, 30f); run(400); shot("k1")
            // Largura 720, começo em 40; unidade 720/10,35; fileiras de 62 a partir do topo do teclado.
            val unit = 720f / 10.35f; val top = 520f - 12f - (62f * 4 + 44f) + 26f
            fun letter(row: Int, col: Int) = Offset(40f + (720f - 10 * unit) / 2 + (if (row == 0) -0.13f else 0.13f) * unit + (col + 0.5f) * unit, top + 62f * (row + 0.5f))
            fun tap(o: Offset, hold: Long = 40) = click(o.x, o.y, hold)
            tap(letter(1, 0)); tap(letter(1, 1)); tap(letter(0, 0))
            assertEquals("asq", text)
            tap(letter(1, 0), hold = 700)
            assertEquals("asqá", text)
            tap(letter(1, 9))
            assertEquals("asqáç", text)
            shot("k2")
        }
    }
}
