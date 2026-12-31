package com.example.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sync.SyncNetwork
import com.example.sync.SyncPeer
import com.example.sync.SyncPrompt
import com.example.sync.SyncServer
import com.example.sync.SyncSession
import com.example.sync.summary
import com.example.ui.theme.LibraryMuted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Nome com que este computador aparece no celular. */
internal fun computerName(): String {
    val host = System.getenv("COMPUTERNAME") ?: runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull()
    return if (host.isNullOrBlank()) "Computador da biblioteca" else "Computador $host"
}

/** Uma pergunta que a sincronização espera a pessoa responder: conferir o [code] ou, sem ele, apagar aqui [what]. */
private class SyncQuestion(val phone: String, val code: String? = null, val what: String = "", val answer: CompletableFuture<Boolean> = CompletableFuture())

private val whenFormat = SimpleDateFormat("dd/MM/yyyy HH:mm")

/**
 * Enquanto esta janela está aberta, o computador escuta o celular na rede local. Fechou, parou de escutar.
 * Celular novo só entra com "Parear um celular novo" ligado e com o código conferido nas duas telas.
 */
@Composable
internal fun SyncDialog(store: LibraryStore, onClose: () -> Unit) {
    val name = remember { computerName() }
    val pairingOpen = remember { AtomicBoolean(false) }
    var pairing by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf<SyncQuestion?>(null) }
    var photosDone by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var peers by remember { mutableStateOf(runCatching { store.syncState.load().peers }.getOrDefault(emptyList())) }
    var server by remember { mutableStateOf<SyncServer?>(null) }
    var serverProblem by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val started = runCatching {
            SyncServer(
                SyncSession(store.syncState, name, store.syncLibrary, onPhoto = { done, total -> photosDone = done to total }), name,
                allowPairing = { pairingOpen.get() },
                prompt = object : SyncPrompt {
                    override fun confirmPairing(peerName: String, code: String) = ask(SyncQuestion(peerName, code = code))
                    override fun confirmRemoval(peerName: String, what: String) = ask(SyncQuestion(peerName, what = what))

                    private fun ask(q: SyncQuestion): Boolean {
                        question = q
                        return try {
                            q.answer.get(SyncNetwork.READ_TIMEOUT - 30_000L, TimeUnit.MILLISECONDS)
                        } catch (_: Exception) {
                            false
                        } finally {
                            question = null
                        }
                    }
                },
                onResult = { result ->
                    problem = null
                    photosDone = null
                    status = SimpleDateFormat("HH:mm").format(Date()) + " · " + result.summary("no celular")
                    if (result.newlyPaired) { pairingOpen.set(false); pairing = false }
                    peers = runCatching { store.syncState.load().peers }.getOrDefault(peers)
                },
                onError = { message -> problem = message; photosDone = null }
            )
        }
        started.onSuccess { server = it }.onFailure { serverProblem = "Não deu para abrir a sincronização: ${it.message}" }
        onDispose {
            question?.answer?.complete(false)
            started.getOrNull()?.close()
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Sincronizar com o celular") },
        text = {
            Column(Modifier.widthIn(min = 460.dp, max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "No celular, abra Ajustes > Segurança e dados > Sincronizar com o computador. Os dois precisam estar no mesmo Wi-Fi. " +
                        "Os dados vão direto de um aparelho ao outro, cifrados, sem passar pela internet. Esta janela precisa ficar aberta.",
                    fontSize = 13.sp, color = LibraryMuted
                )
                serverProblem?.let { Text(it, color = com.example.ui.theme.StatusOverdueRedText) }
                server?.let { s ->
                    val addresses = SyncNetwork.localAddresses()
                    Text("Este computador: $name", fontWeight = FontWeight.Bold)
                    Text(
                        if (addresses.isEmpty()) "Não achei um endereço de rede local. Confira se o Wi-Fi está ligado."
                        else "Se o celular não achar este computador, digite lá: ${addresses.joinToString(" ou ") { "$it:${s.port}" }}",
                        fontSize = 13.sp
                    )
                    if (!s.discoverable) Text("A procura automática não abriu (há outro EducLib aberto?). Use o endereço acima.", fontSize = 13.sp, color = LibraryMuted)
                    Text("Se o Windows perguntar, permita o EducLib em redes privadas.", fontSize = 12.sp, color = LibraryMuted)
                }

                question?.let { q ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (q.code != null) {
                                Text("“${q.phone}” quer parear com este computador", fontWeight = FontWeight.Bold, modifier = Modifier.padding12())
                                Text("O código no celular é este?", modifier = Modifier.padding12())
                                Text(q.code, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding12())
                            } else {
                                Text("Apagar aqui também?", fontWeight = FontWeight.Bold, modifier = Modifier.padding12())
                                Text(
                                    "Em “${q.phone}” foram apagados ${q.what} desde a última sincronização. Se foi de propósito, como na virada de ano, " +
                                        "apague aqui também. Se você não reconhece, mantenha: eles voltam para o celular.",
                                    modifier = Modifier.padding12()
                                )
                            }
                            Row(Modifier.padding12(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { q.answer.complete(true) }) { Text(if (q.code != null) "É o mesmo código" else "Apagar aqui") }
                                OutlinedButton(onClick = { q.answer.complete(false) }) { Text(if (q.code != null) "É diferente" else "Manter tudo") }
                            }
                        }
                    }
                }

                photosDone?.let { (done, total) -> Text("Passando as fotos: $done de $total. Deixe esta janela aberta.") }
                status?.let { Text(it) }
                problem?.let { Text(it, color = com.example.ui.theme.StatusOverdueRedText) }

                HorizontalDivider()
                Text("Celulares pareados", fontWeight = FontWeight.Bold)
                if (peers.isEmpty()) Text("Nenhum ainda.", color = LibraryMuted)
                peers.forEach { peer -> PeerRow(peer) { store.syncState.save(store.syncState.load().withoutPeer(peer.fingerprint)); peers = store.syncState.load().peers } }
                if (pairing) {
                    Text("Pareamento aberto. No celular, toque em Sincronizar e confira o código que aparecer aqui.", fontSize = 13.sp)
                    OutlinedButton(onClick = { pairingOpen.set(false); pairing = false }) { Text("Fechar o pareamento") }
                } else {
                    OutlinedButton(enabled = server != null, onClick = { pairingOpen.set(true); pairing = true }) { Text("Parear um celular novo") }
                }
                Text(
                    "Os dois aparelhos ficam com os mesmos dados e fotos. O que foi apagado em um sai do outro na próxima sincronização, " +
                        "a menos que tenha sido mudado, emprestado ou reservado nele: aí fica nos dois. A primeira sincronização só junta, sem apagar nada.",
                    fontSize = 12.sp, color = LibraryMuted
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Fechar") } }
    )
}

private fun Modifier.padding12() = this.padding(horizontal = 12.dp, vertical = 4.dp)

@Composable
private fun PeerRow(peer: SyncPeer, onForget: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(peer.name)
            Text(
                "Pareado em ${whenFormat.format(Date(peer.pairedAt))}" + (peer.lastSyncAt?.let { " · última sincronização em ${whenFormat.format(Date(it))}" } ?: ""),
                fontSize = 12.sp, color = LibraryMuted
            )
        }
        if (confirming) {
            TextButton(onClick = { confirming = false; onForget() }) { Text("Confirmar") }
            TextButton(onClick = { confirming = false }) { Text("Cancelar") }
        } else {
            TextButton(onClick = { confirming = true }) { Text("Esquecer") }
        }
    }
}
