package com.example.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*
import java.nio.file.Path
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Os dados não abriram: diz o motivo e, se houver uma versão anterior que abre, oferece voltar a ela. */
@Composable
internal fun StartupProblem(error: Throwable, dataDir: Path, earlier: EarlierVersion?, onRestore: (EarlierVersion) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(LibraryPaper).verticalScroll(rememberScrollState()).padding(32.dp).widthIn(max = 680.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Não foi possível abrir os dados da biblioteca", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LibraryInk)
        Text(error.message ?: error.javaClass.simpleName, color = LibraryInk)
        Text("Pasta: $dataDir", color = LibraryMuted)
        if (earlier != null) {
            val made = earlier.preview.createdAt?.let { SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale.forLanguageTag("pt-BR")).format(Date(it)) }
            Text(
                "Há uma versão anterior que abre" + (if (made != null) ", de $made" else "") + ": ${earlier.preview.bookCount} livros, " +
                    "${earlier.preview.borrowerCount} leitores e ${earlier.preview.loanCount} empréstimos. " +
                    "O que foi feito depois dela precisa ser refeito. O arquivo danificado continua guardado na pasta.",
                color = LibraryInk
            )
            Button(onClick = { onRestore(earlier) }) { Text("Abrir a versão anterior") }
        }
    }
}

/** Uma tarefa demorada por vez (gravar ou abrir uma cópia com fotos), fora da linha da tela. */
internal class BusyWork(private val scope: CoroutineScope) {
    var label by mutableStateOf<String?>(null)
        private set

    fun <T> run(label: String, task: () -> T, done: (Result<T>) -> Unit) {
        if (this.label != null) return
        this.label = label
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching(task) }
            this@BusyWork.label = null
            done(result)
        }
    }
}

@Composable
internal fun rememberBusyWork(): BusyWork {
    val scope = rememberCoroutineScope()
    return remember { BusyWork(scope) }
}

@Composable
internal fun BusyDialog(work: BusyWork) {
    val label = work.label ?: return
    AlertDialog(
        onDismissRequest = {},
        title = { Text(label) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CircularProgressIndicator(Modifier.size(28.dp))
                Text("Com muitas fotos, pode levar alguns minutos. Não feche o EducLib.")
            }
        },
        confirmButton = {}
    )
}
