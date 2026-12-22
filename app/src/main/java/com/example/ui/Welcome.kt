package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.reminders.LoanReminderSettings
import com.example.security.AppLock
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.LibraryTerracotta
import com.example.ui.theme.StatusBorrowedAmberText
import kotlinx.coroutines.CompletableDeferred

/** Apresentação do Android: aparece uma vez, e só com o que ainda não está ligado. */
object Welcome {
    private const val PREFS = "educlib_boas_vindas"
    private const val KEY = "concluida"
    internal const val REMINDERS = "avisos"
    internal const val LOCK = "bloqueio"
    internal const val CAMERA = "camera"

    var visible by mutableStateOf(false)
        private set

    fun load(context: Context) {
        val done = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
        if (!done && !visible) visible = pending(context).isNotEmpty()
    }

    fun reopen() { visible = true }

    fun finish(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, true).apply()
        visible = false
    }

    /** O que ainda faz sentido perguntar neste aparelho. */
    fun pending(context: Context): List<String> = buildList {
        if (!LoanReminderSettings.isEnabled(context)) add(REMINDERS)
        if (!AppLock.enabled && AppLock.isAvailable(context)) add(LOCK)
        if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) && !granted(context, Manifest.permission.CAMERA)) add(CAMERA)
    }

    internal fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

@Composable
fun WelcomeScreen() {
    val context = LocalContext.current
    val activity = LocalActivity.current as? FragmentActivity
    // A lista é fixada ao abrir: ligar uma opção não pode encolher o baralho no meio.
    val ids = androidx.compose.runtime.saveable.rememberSaveable { ArrayList(Welcome.pending(context)) }
    var answer by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { answer?.complete(it) }

    suspend fun ask(name: String): Boolean {
        if (Welcome.granted(context, name)) return true
        val waiting = CompletableDeferred<Boolean>().also { answer = it }
        permission.launch(name)
        return waiting.await()
    }

    val cards = ids.map { id ->
        when (id) {
            Welcome.REMINDERS -> DeckCard(
                id, Icons.Outlined.Notifications, StatusBorrowedAmberText, "Lembrar das devoluções",
                "Todo dia às 9h, um resumo diz quantos livros vencem hoje e quantos estão atrasados. Sem nomes de alunos.",
                "Ligar lembretes", "Lembretes ligados", "O Android não permitiu os avisos. Você pode liberar em Ajustes › Lembretes de devolução."
            )
            Welcome.LOCK -> DeckCard(
                id, Icons.Outlined.Lock, LibraryForest, "Proteger os dados dos alunos",
                "O EducLib pede a digital, o rosto ou o PIN deste aparelho ao abrir e depois de 1 minuto fora do app.",
                "Ligar bloqueio", "Bloqueio ligado", "O bloqueio não foi ligado. Você pode tentar de novo em Ajustes › Bloqueio do app."
            )
            else -> DeckCard(
                id, Icons.Outlined.QrCodeScanner, LibraryTerracotta, "Ler códigos com a câmera",
                "Aponte para o código de barras do livro ou para a carteirinha, em vez de digitar. A câmera só liga na hora de ler.",
                "Permitir câmera", "Câmera liberada", "A câmera não foi liberada. O app pergunta de novo quando você for ler um código."
            )
        }
    }
    WelcomeDeck(
        cards = cards,
        onAccept = { card ->
            when (card.id) {
                Welcome.REMINDERS -> {
                    val allowed = Build.VERSION.SDK_INT < 33 || ask(Manifest.permission.POST_NOTIFICATIONS)
                    if (allowed) LoanReminderSettings.setEnabled(context, true)
                    allowed
                }
                Welcome.LOCK -> {
                    val waiting = CompletableDeferred<Boolean>()
                    if (activity == null) false
                    else { AppLock.change(activity, true, onProblem = {}, onResult = { waiting.complete(it) }); waiting.await() }
                }
                else -> ask(Manifest.permission.CAMERA)
            }
        },
        onFinished = { Welcome.finish(context) },
        modifier = Modifier.background(LibraryPaper).safeDrawingPadding(),
        cardShape = EducShapes.card,
        buttonShape = EducShapes.control
    )
}
