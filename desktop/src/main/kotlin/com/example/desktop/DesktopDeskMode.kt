package com.example.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.PasswordHasher
import com.example.desk.DeskModeScreen
import com.example.desk.DeskModeState
import com.example.desk.DeskPin
import com.example.desk.PinGate
import com.example.tools.UndoStep
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.StatusOverdueRedText
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** O modo balcão no computador. A janela em tela cheia fica com quem a criou; a saída pede a senha. */
@Composable
internal fun DesktopDeskMode(store: LibraryStore, dataDir: Path, prefs: DesktopPreferences) {
    val data by store.data.collectAsState()
    val state = remember { DeskModeState() }
    val gate = remember { PinGate(prefs.deskPinMistakes) }
    var undo by remember { mutableStateOf<UndoStep?>(null) }
    var leaving by remember { mutableStateOf(false) }

    // Quem liga o computador direto no balcão, por dias, continua com a cópia diária.
    LaunchedEffect(Unit) { if (prefs.dailyCopy) withContext(Dispatchers.IO) { runCatching { DailyCopies.run(dataDir, store.sealedCopy()) } } }

    DeskModeScreen(
        state, data.borrowers, data.books, data.loans, data.reservations, store.studentLoanDays, store.teacherLoanDays, store.studentLimit, store.overdueBlockDays,
        onLend = { items, reader, done -> done(problemOf("Não foi possível registrar o empréstimo. Nada foi alterado.") { store.lendAll(items, reader) }) },
        onReturn = { ids, done -> done(problemOf("Não foi possível registrar. Nada foi alterado; confira a lista.") { undo = store.undoable("Devolução") { store.returnAll(ids) } }) },
        onUndo = { done ->
            val step = undo
            undo = null
            done(problemOf("Não foi possível desfazer.") { if (step == null || !store.undo(step)) throw StoreException("Não deu para desfazer: a biblioteca mudou depois disso.") })
        },
        // Sem senha guardada (arquivo de preferências mexido) não há o que conferir, e ninguém pode ficar preso.
        onExit = { if (PasswordHasher.isHashed(prefs.deskPin)) leaving = true else prefs.deskMode = false },
        startFocused = true, calendar = data.records.calendar
    )
    if (leaving) DeskExitDialog(
        prefs.deskPin, gate, onDismiss = { leaving = false; state.refocus() }, onMistake = { gate.wrong(); prefs.deskPinMistakes = gate.mistakes }
    ) { leaving = false; prefs.deskPinMistakes = 0; prefs.deskMode = false }
}

/** Executa e devolve o motivo se não deu certo: o da regra, quando há um, ou [fallback]. */
private fun problemOf(fallback: String, action: () -> Unit): String? = try {
    action(); null
} catch (e: StoreException) {
    e.message ?: fallback
} catch (_: Exception) {
    fallback
}

@Composable
private fun DeskExitDialog(stored: String?, gate: PinGate, onDismiss: () -> Unit, onMistake: () -> Unit, onUnlocked: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    fun check() {
        if (checking || pin.isEmpty()) return
        val wait = gate.waitMs()
        if (wait > 0) { problem = "Muitas tentativas. Espere ${(wait + 999) / 1000} segundos."; return }
        checking = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { PasswordHasher.verify(pin, stored) }
            checking = false
            if (ok) onUnlocked() else { onMistake(); pin = ""; problem = "Senha incorreta." }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.padding(bottom = LocalKeyboardSpace.current),
        title = { Text("Sair do modo balcão") },
        text = {
            Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LaunchedEffect(Unit) { focus.requestFocus() }
                PinField("Senha do balcão", pin, { pin = it; problem = null }, Modifier.focusRequester(focus).onEnter(::check).testTag("senha_sair"))
                problem?.let { Text(it, color = StatusOverdueRedText) }
            }
        },
        confirmButton = { Button(onClick = ::check, enabled = !checking && pin.isNotEmpty(), modifier = Modifier.testTag("confirmar_saida")) { Text("Sair") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Voltar ao balcão") } }
    )
}

/** Explica o modo balcão e abre. Na primeira vez, ou em "Trocar a senha", pede a senha duas vezes. */
@Composable
internal fun DeskStartDialog(prefs: DesktopPreferences, onDismiss: () -> Unit) {
    var creating by remember { mutableStateOf(!PasswordHasher.isHashed(prefs.deskPin)) }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ready = !working && (!creating || DeskPin.isValid(first, second))
    fun open() {
        if (!ready) return
        working = true
        scope.launch {
            // A senha é gravada antes: o balcão nunca abre com uma senha que não ficou guardada.
            val saved = runCatching {
                if (creating) { val hash = withContext(Dispatchers.Default) { PasswordHasher.hash(first) }; prefs.deskPin = hash; prefs.deskPinMistakes = 0 }
                prefs.deskMode = true
            }
            working = false
            if (saved.isSuccess) onDismiss() else problem = "Não foi possível salvar. Confira o espaço e a permissão da pasta de dados."
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.padding(bottom = LocalKeyboardSpace.current),
        title = { Text("Modo balcão") },
        text = {
            Column(Modifier.width(420.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("A tela mostra só empréstimo e devolução, para um monitor usar. Para sair, o EducLib pede a senha do balcão. Fechar o programa não sai dele.")
                if (creating) {
                    PinField("Senha do balcão", first, { first = it }, Modifier.testTag("senha_nova"), note = "De ${DeskPin.MIN} a ${DeskPin.MAX} números. Anote: o monitor não deve saber.")
                    PinField("Repita a senha", second, { second = it }, Modifier.onEnter(::open).testTag("senha_repetida"), error = second.isNotEmpty() && !first.startsWith(second))
                } else TextButton(onClick = { creating = true }) { Text("Trocar a senha") }
                problem?.let { Text(it, color = StatusOverdueRedText) }
            }
        },
        confirmButton = { Button(onClick = ::open, enabled = ready, modifier = Modifier.testTag("abrir_balcao")) { Text("Abrir balcão") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = LibraryMuted) } }
    )
}

@Composable
private fun PinField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier, note: String? = null, error: Boolean = false) =
    OutlinedTextField(
        value, { onChange(DeskPin.clean(it)) }, singleLine = true, label = { Text(label) }, isError = error,
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        supportingText = if (note != null) ({ Text(note) }) else null, modifier = modifier.fillMaxWidth()
    )
