package com.example.ui

import android.content.Intent
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.desk.DeskModeScreen
import com.example.desk.DeskNotice
import com.example.security.AppLock
import com.example.security.DeskMode
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.LibrarySurface

/** Explica o modo balcão e abre. Sem PIN no aparelho não há como proteger a saída, e a janela diz isso. */
@Composable
internal fun DeskModeStartDialog(viewModel: LibraryViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val secure = AppLock.isAvailable(context)
    EducDialog(
        onDismiss = onDismiss, title = "Modo balcão", maxWidth = 460.dp,
        subtitle = "A tela mostra só empréstimo e devolução, para um monitor usar.",
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = LibraryMuted) }
            Button(
                onClick = {
                    // Fecha a janela antes: senão ela estaria aberta na volta ao app.
                    onDismiss()
                    viewModel.openDesk(context)
                },
                shape = EducShapes.control, modifier = Modifier.heightIn(min = 48.dp).testTag("abrir_balcao")
            ) { Text(if (secure) "Abrir balcão" else "Abrir sem proteção") }
        }
    ) {
        if (secure) Text(
            "Para sair, o EducLib pede a digital, o rosto ou o PIN deste aparelho. Fechar o app não sai do balcão.",
            style = MaterialTheme.typography.bodyLarge, color = LibraryInk
        ) else {
            EducNotice("Este aparelho não tem PIN, padrão nem senha. Assim, qualquer pessoa consegue sair do balcão.", danger = true, icon = Icons.Outlined.Lock)
            TextButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } }) { Text("Criar um PIN nos ajustes do Android") }
        }
        if (AppLock.enabled) Text(
            "Enquanto o balcão está aberto, voltar ao EducLib não pede o desbloqueio do app.",
            style = MaterialTheme.typography.bodyMedium, color = LibraryMuted
        )
    }
}

/** O modo balcão no Android: tela cheia, sem apagar, com a câmera e a saída protegida. */
@Composable
internal fun DeskModePage(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val state = viewModel.desk
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val records by viewModel.records.collectAsStateWithLifecycle()
    val borrowers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val reservations by viewModel.reservations.collectAsStateWithLifecycle()
    val studentDays by viewModel.studentLoanDays.collectAsStateWithLifecycle()
    val teacherDays by viewModel.teacherLoanDays.collectAsStateWithLifecycle()
    val limit by viewModel.studentLimit.collectAsStateWithLifecycle()
    val overdueBlockDays by viewModel.overdueBlockDays.collectAsStateWithLifecycle()

    val view = LocalView.current
    DisposableEffect(activity, view) {
        val window = activity?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        // Se a tela apagasse, o monitor precisaria do PIN do aparelho, que é o mesmo que tira do balcão.
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            bars?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    BackHandler { state.notice = DeskNotice("Para voltar ao resto do EducLib, toque em Sair.") }

    DeskModeScreen(
        state, borrowers, books, loans, reservations, studentDays, teacherDays, limit, overdueBlockDays,
        onLend = { items, reader, done -> viewModel.lendAll(context, items, reader, onResult = done) },
        onReturn = { ids, done -> viewModel.returnAll(context, ids) { ok -> done(if (ok) null else "Não foi possível registrar. Nada foi alterado; confira a lista.") } },
        onUndo = { done -> viewModel.undoLast(context) { ok -> done(if (ok) null else "Não deu para desfazer: a biblioteca mudou depois disso.") } },
        onExit = {
            (activity as? FragmentActivity)?.let { a ->
                AppLock.confirm(a, "Sair do modo balcão", onProblem = { state.notice = DeskNotice(it, problem = true) }) { viewModel.closeDesk(context) }
            }
        },
        modifier = Modifier.background(LibraryPaper).safeDrawingPadding(), calendar = records.calendar,
        camera = { onCode ->
            // As fotos do aparelho são de quem cuida dele, e não do monitor que está no balcão.
            val scan = rememberLiveScanner(ScanTarget.DESK.copy(gallery = false), onCode)
            // Mesa vazia: ler é o que vem agora, então o botão leva a cor. Depois ele cede a vez ao de confirmar.
            Button(
                onClick = scan, enabled = !state.saving, shape = EducShapes.control,
                colors = if (state.isEmpty) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(containerColor = LibrarySurface, contentColor = LibraryForestDeep),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("camera_balcao")
            ) {
                Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(22.dp))
                Text("Ler carteirinha ou livro", modifier = Modifier.padding(start = 10.dp))
            }
        }
    )
}
