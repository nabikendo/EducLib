package com.example.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.text.input.BackspaceCommand
import androidx.compose.ui.text.input.CommitTextCommand
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.example.keyboard.KeySink
import com.example.keyboard.KeyboardTheme
import com.example.keyboard.TypewriterKeyboard
import com.example.keyboard.keyboardHeight
import com.example.ui.theme.LibraryPaper
import kotlinx.coroutines.delay

/** Teclas do teclado físico que estão apertadas agora: a máquina na tela acompanha quem digita. */
internal class PhysicalKeys {
    private val down = mutableStateMapOf<Long, String>()
    val labels: Set<String> get() = down.values.toSet()

    fun handle(event: KeyEvent) {
        if (event.type == KeyEventType.KeyUp) { down.remove(event.key.keyCode); return }
        if (event.type != KeyEventType.KeyDown) return
        val label = when (event.key) {
            Key.Backspace -> "⌫"
            Key.Enter, Key.NumPadEnter -> "↵"
            Key.Spacebar -> " "
            else -> event.utf16CodePoint.takeIf { it in 33..0xFFFE }?.toChar()?.lowercase()
        }
        if (label != null) down[event.key.keyCode] = label
    }
}

private val KeyboardWidth = 720.dp

/** Quanto o teclado ocupa embaixo. Os diálogos ficam noutra camada e usam isto para subir e encolher. */
internal val LocalKeyboardSpace = compositionLocalOf { 0.dp }

/**
 * Teclado de máquina na tela, para computadores com toque. O teclado físico continua valendo o tempo todo.
 * Fica numa camada própria, criada quando o campo é tocado, para aparecer também sobre os diálogos.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun DesktopKeyboardHost(theme: KeyboardTheme, physical: PhysicalKeys, content: @Composable () -> Unit) {
    var typing by remember { mutableStateOf<PlatformTextInputMethodRequest?>(null) }
    var wanted by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    val chosen by rememberUpdatedState(theme)
    val interceptor = remember {
        PlatformTextInputInterceptor { request, next ->
            typing = request
            wanted = true
            try { next.startInputMethod(request) } finally { if (typing === request) { typing = null; wanted = false } }
        }
    }
    LaunchedEffect(wanted, typing, theme) { if (wanted && typing != null && chosen != KeyboardTheme.SISTEMA) visible = true else { delay(90); visible = false } }
    val sink = remember {
        object : KeySink {
            override fun text(value: String) { typing?.onEditCommand?.invoke(listOf(CommitTextCommand(value, 1))) }
            override fun backspace() { typing?.onEditCommand?.invoke(listOf(BackspaceCommand())) }
            override fun enter() {
                val t = typing ?: return
                if (!t.imeOptions.singleLine) text("\n")
                else if (t.imeOptions.imeAction == ImeAction.Default || t.imeOptions.imeAction == ImeAction.Unspecified) wanted = false
                else t.onImeAction?.invoke(t.imeOptions.imeAction)
            }
            override fun hide() { wanted = false }
        }
    }
    val space = if (visible) keyboardHeight(KeyboardWidth) + 12.dp else 0.dp
    Box(Modifier.fillMaxSize().background(LibraryPaper)) {
        Box(Modifier.fillMaxSize().padding(bottom = space)) {
            CompositionLocalProvider(LocalKeyboardSpace provides space) { InterceptPlatformTextInput(interceptor, content) }
        }
        if (visible) Popup(alignment = Alignment.BottomCenter) {
            Box(Modifier.padding(bottom = 12.dp).widthIn(max = KeyboardWidth).width(KeyboardWidth).shadow(16.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp))) {
                TypewriterKeyboard(chosen, sink, pressed = physical.labels)
            }
        }
    }
}
