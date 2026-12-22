package com.example.ui

import android.content.Context
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.SoftwareKeyboardController
import com.example.keyboard.KeySink
import com.example.keyboard.KeyboardTheme
import com.example.keyboard.TypewriterKeyboard
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

/** Qual teclado usar dentro do EducLib. Começa no do aparelho. */
object KeyboardSettings {
    private const val PREFS = "educlib_teclado"
    var theme by mutableStateOf(KeyboardTheme.SISTEMA)
        private set

    fun load(context: Context) {
        theme = runCatching { KeyboardTheme.valueOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("tema", null)!!) }.getOrDefault(KeyboardTheme.SISTEMA)
    }

    fun set(context: Context, value: KeyboardTheme) {
        theme = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("tema", value.name).apply()
    }
}

/** Senha nunca passa pelo teclado do app: a do aparelho protege contra captura e conversa com o gerenciador de senhas. */
internal fun isPasswordInput(inputType: Int): Boolean {
    val variation = inputType and InputType.TYPE_MASK_VARIATION
    return when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        else -> false
    }
}

private fun isNumericInput(inputType: Int) = (inputType and InputType.TYPE_MASK_CLASS).let { it == InputType.TYPE_CLASS_NUMBER || it == InputType.TYPE_CLASS_PHONE }

private class Typing(val connection: InputConnection, val info: EditorInfo)

/**
 * Mostra o teclado do app no lugar do teclado do aparelho para os campos desta janela. Cada janela (a tela
 * e cada diálogo) tem o seu: um teclado desenhado na tela ficaria escondido atrás do diálogo.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun AppKeyboardHost(dialog: Boolean = false, content: @Composable () -> Unit) {
    val view = LocalView.current
    val system = LocalSoftwareKeyboardController.current
    var typing by remember { mutableStateOf<Typing?>(null) }
    var wanted by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }

    val interceptor = remember(view) {
        PlatformTextInputInterceptor { request, next ->
            // Campo de outra janela, ou teclado do aparelho escolhido: segue o caminho normal.
            if (KeyboardSettings.theme == KeyboardTheme.SISTEMA || next.view.rootView !== view.rootView) next.startInputMethod(request)
            val info = EditorInfo()
            val connection = request.createInputConnection(info)
            if (isPasswordInput(info.inputType)) next.startInputMethod(request)
            val mine = Typing(connection, info)
            view.context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0)
            typing = mine
            wanted = true
            try { awaitCancellation() } finally {
                if (typing === mine) { typing = null; wanted = false }
                connection.closeConnection()
            }
        }
    }
    // Ao pular de um campo para outro há um instante sem campo: esperar evita o teclado descer e subir.
    LaunchedEffect(wanted, typing) { if (wanted && typing != null) visible = true else { delay(90); visible = false } }

    val controller = remember(system) {
        object : SoftwareKeyboardController {
            override fun show() { if (typing != null) wanted = true else system?.show() }
            override fun hide() { wanted = false; system?.hide() }
        }
    }
    val sink = remember {
        object : KeySink {
            override fun text(value: String) { typing?.connection?.commitText(value, 1) }
            override fun backspace() {
                val c = typing?.connection ?: return
                if (!c.getSelectedText(0).isNullOrEmpty()) c.commitText("", 1) else c.deleteSurroundingTextInCodePoints(1, 0)
            }
            override fun enter() {
                val t = typing ?: return
                val action = t.info.imeOptions and EditorInfo.IME_MASK_ACTION
                when {
                    t.info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0 -> t.connection.commitText("\n", 1)
                    action == EditorInfo.IME_ACTION_UNSPECIFIED || action == EditorInfo.IME_ACTION_NONE -> wanted = false
                    else -> t.connection.performEditorAction(action)
                }
            }
            override fun hide() { wanted = false }
        }
    }

    // A árvore é sempre a mesma, com ou sem teclado: mudar de ramo apagaria o que a pessoa digitou.
    Column(if (visible || !dialog) Modifier.fillMaxSize() else Modifier) {
        Box(if (visible || !dialog) Modifier.weight(1f).fillMaxWidth() else Modifier, contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides controller) { InterceptPlatformTextInput(interceptor, content) }
        }
        AnimatedVisibility(visible, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            BackHandler { wanted = false }
            val info = typing?.info
            TypewriterKeyboard(
                KeyboardSettings.theme, sink,
                Modifier.background(com.example.keyboard.boardColor(KeyboardSettings.theme)).navigationBarsPadding(),
                startWithSymbols = info != null && isNumericInput(info.inputType),
                startUppercase = info != null && info.initialCapsMode != 0
            )
        }
    }
}
