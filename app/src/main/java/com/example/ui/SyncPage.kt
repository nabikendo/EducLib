package com.example.ui

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.sync.FoundComputer
import com.example.sync.SyncNetwork
import com.example.sync.SyncPeer
import com.example.sync.summary
import com.example.ui.theme.LibraryMuted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** Uma pergunta que a sincronização espera a pessoa responder: conferir o [code] ou, sem ele, apagar aqui [what]. */
private class SyncQuestion(val computer: String, val code: String? = null, val what: String = "", val answer: CompletableFuture<Boolean> = CompletableFuture())

/** A partir do Android 17, falar com outro aparelho da rede local pede esta permissão (grupo "Dispositivos próximos"). */
private const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

/** Faz a ação depois de ter a permissão da rede local, pedindo se for preciso. [onDenied] é chamado se a pessoa negar. */
@Composable
internal fun rememberLocalNetwork(onDenied: () -> Unit): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val next = afterPermission
        afterPermission = null
        if (granted) next?.invoke() else onDenied()
    }
    return { action ->
        if (Build.VERSION.SDK_INT >= 37 && ContextCompat.checkSelfPermission(context, LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) {
            afterPermission = action
            launcher.launch(LOCAL_NETWORK)
        } else action()
    }
}

/**
 * Sincronização com o computador pelo Wi-Fi. O computador precisa estar com a janela de sincronização aberta.
 * Na primeira vez, as duas telas mostram o mesmo código de seis dígitos e a pessoa confere antes de qualquer dado sair.
 */
@Composable
fun SyncPage(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    var computers by remember { mutableStateOf<List<SyncPeer>>(emptyList()) }
    var found by remember { mutableStateOf<List<FoundComputer>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var question by remember { mutableStateOf<SyncQuestion?>(null) }
    var photosDone by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var forgetting by remember { mutableStateOf<SyncPeer?>(null) }

    LaunchedEffect(Unit) { viewModel.pairedComputers { computers = it } }
    // Saiu da tela no meio do pareamento: vale como "não confirmei".
    DisposableEffect(Unit) { onDispose { question?.answer?.complete(false) } }

    val withNetwork = rememberLocalNetwork { problem = "Sem a permissão de dispositivos próximos, o EducLib não consegue achar o computador na rede. Ela pode ser dada em Configurações > Apps > EducLib > Permissões." }

    fun search() = withNetwork {
        searching = true
        problem = null
        viewModel.searchComputers { list, error ->
            searching = false
            found = list
            problem = error ?: if (list.isEmpty()) {
                "Nenhum computador respondeu. Abra Ajustes > Sincronizar com o celular no computador, confira se os dois estão no mesmo Wi-Fi ou digite o endereço que aparece lá."
            } else null
        }
    }

    fun sync(host: String, port: Int) = withNetwork {
        syncing = true
        problem = null
        result = null
        photosDone = null
        fun ask(q: SyncQuestion): Boolean {
            question = q
            return try {
                q.answer.get(SyncNetwork.READ_TIMEOUT - 30_000L, TimeUnit.MILLISECONDS)
            } catch (_: Exception) {
                false
            } finally {
                question = null
            }
        }
        val prompt = object : com.example.sync.SyncPrompt {
            override fun confirmPairing(peerName: String, code: String) = ask(SyncQuestion(peerName, code = code))
            override fun confirmRemoval(peerName: String, what: String) = ask(SyncQuestion(peerName, what = what))
        }
        viewModel.syncWithComputer(context, host, port, prompt, onPhoto = { done, total -> photosDone = done to total }) { done, error ->
            syncing = false
            photosDone = null
            result = done?.summary("no computador")
            problem = error
            viewModel.pairedComputers { computers = it }
        }
    }

    fun typedAddress(): Pair<String, Int>? {
        val text = address.trim()
        if (text.isEmpty()) return null
        val host = text.substringBefore(':').trim()
        val port = text.substringAfter(':', "").trim().ifEmpty { SyncNetwork.SYNC_PORT.toString() }.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        return host.takeIf { it.isNotEmpty() }?.let { it to port }
    }

    val busy = searching || syncing
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        SettingsGroup(
            footer = "Os dados vão direto do celular para o computador pelo Wi-Fi da escola, cifrados, sem internet e sem nuvem. " +
                "No computador, abra Ajustes > Sincronizar com o celular e deixe a janela aberta."
        ) {
            SettingsRow(
                icon = Icons.Outlined.Wifi,
                title = if (searching) "Procurando…" else "Procurar computador",
                showChevron = false,
                onClick = if (busy) null else ({ search() }),
                trailing = if (searching) ({ EducLoading() }) else null
            )
        }

        found?.takeIf { it.isNotEmpty() }?.let { list ->
            SettingsGroup(title = "Nesta rede", footer = "Toque para sincronizar.") {
                list.forEachIndexed { i, pc ->
                    if (i > 0) SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.Computer,
                        title = pc.name,
                        subtitle = pc.host,
                        showChevron = false,
                        onClick = if (busy) null else ({ sync(pc.host, pc.port) }),
                        trailing = if (syncing) ({ EducLoading() }) else ({ androidx.compose.material3.Icon(Icons.Outlined.Sync, contentDescription = "Sincronizar") })
                    )
                }
            }
        }

        SettingsGroup(title = "Ou digite o endereço", footer = "Ele aparece na janela de sincronização do computador, por exemplo 192.168.0.10:${SyncNetwork.SYNC_PORT}.") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EducField(
                    label = "Endereço do computador",
                    value = address,
                    onValueChange = { address = it.filter { c -> c.isDigit() || c == '.' || c == ':' }.take(21) },
                    placeholder = "192.168.0.10:${SyncNetwork.SYNC_PORT}",
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri
                )
                Button(enabled = !busy && typedAddress() != null, onClick = { typedAddress()?.let { (h, p) -> sync(h, p) } }) {
                    Text(if (syncing) "Sincronizando…" else "Sincronizar")
                }
            }
        }

        if (result != null || problem != null || photosDone != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                photosDone?.let { (done, total) -> Text("Passando as fotos: $done de $total. Deixe o app aberto.", style = MaterialTheme.typography.bodyMedium) }
                result?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                problem?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = com.example.ui.theme.StatusOverdueRedText) }
            }
        }

        SettingsGroup(
            title = "Computadores pareados",
            footer = "Os dois aparelhos ficam com os mesmos dados e fotos. O que foi apagado em um sai do outro na próxima sincronização, " +
                "a menos que tenha sido mudado, emprestado ou reservado nele: aí fica nos dois. A primeira sincronização só junta, sem apagar nada."
        ) {
            if (computers.isEmpty()) {
                SettingsRow(icon = Icons.Outlined.Computer, title = "Nenhum ainda", subtitle = "O pareamento acontece na primeira sincronização.")
            }
            computers.forEachIndexed { i, pc ->
                if (i > 0) SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Computer,
                    title = pc.name,
                    subtitle = pc.lastSyncAt?.let { "Última sincronização: ${dateTime(it)}" } ?: "Pareado em ${dateTime(pc.pairedAt)}",
                    trailing = { TextButton(enabled = !busy, onClick = { forgetting = pc }) { Text("Esquecer") } }
                )
            }
        }
    }

    question?.let { q ->
        EducDialog(
            onDismiss = { q.answer.complete(false) },
            title = if (q.code != null) "Conferir o código" else "Apagar aqui também?",
            subtitle = q.computer,
            maxWidth = 420.dp,
            actions = {
                TextButton(onClick = { q.answer.complete(false) }) { Text(if (q.code != null) "É diferente" else "Manter tudo") }
                Button(onClick = { q.answer.complete(true) }) { Text(if (q.code != null) "É o mesmo" else "Apagar aqui") }
            }
        ) {
            if (q.code == null) {
                Text("No computador foram apagados ${q.what} desde a última sincronização.", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Se foi de propósito, como na virada de ano, apague aqui também. Se você não reconhece, mantenha: eles voltam para o computador.",
                    style = MaterialTheme.typography.bodySmall, color = LibraryMuted
                )
            } else {
                Text("O computador mostra este mesmo código?", style = MaterialTheme.typography.bodyMedium)
                Text(q.code, fontSize = 40.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 12.dp))
                Text(
                    "Se for diferente, alguém pode estar no meio da conexão. Nada é enviado antes de você e o computador confirmarem.",
                    style = MaterialTheme.typography.bodySmall, color = LibraryMuted
                )
            }
        }
    }

    forgetting?.let { pc ->
        EducDialog(
            onDismiss = { forgetting = null },
            title = "Esquecer ${pc.name}?",
            maxWidth = 420.dp,
            actions = {
                TextButton(onClick = { forgetting = null }) { Text("Cancelar") }
                Button(onClick = {
                    forgetting = null
                    viewModel.forgetComputer(pc.fingerprint) { viewModel.pairedComputers { computers = it } }
                }) { Text("Esquecer") }
            }
        ) {
            Text("Os dados não mudam. Para sincronizar de novo com este computador, será preciso parear outra vez.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun dateTime(millis: Long) = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")).format(Date(millis))
