package com.example.sync

import com.example.data.BackupFormat
import com.example.data.BackupPayload
import com.example.data.MergeReport
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer

/** Os dados de um aparelho, vistos pela sincronização: exportar como no backup e juntar como na importação. */
interface SyncLibrary {
    fun exportJson(): String
    fun merge(payload: BackupPayload, preferIncoming: Boolean): MergeReport
}

/** Onde cada aparelho guarda a identidade e os pareados (sempre cifrado). */
interface SyncStateStore {
    /** Cria uma identidade nova se ainda não houver. */
    fun load(): SyncState
    fun save(state: SyncState)
}

/** Pergunta à pessoa se o código desta tela é igual ao do outro aparelho. Pode esperar a resposta. */
fun interface SyncPrompt {
    fun confirmPairing(peerName: String, code: String): Boolean
}

/** Como terminou uma sincronização. [here] é o que mudou neste aparelho; [thereAdded] e [thereUpdated], no outro. */
data class SyncResult(val peerName: String, val newlyPaired: Boolean, val here: MergeReport, val thereAdded: Int, val thereUpdated: Int)

/**
 * A troca de dados, depois do aperto de mão:
 *
 * 1. Cada lado diz se já conhece o outro. Se algum não conhece, as duas telas mostram o código e as duas pessoas
 *    (ou a mesma pessoa nos dois aparelhos) confirmam. O computador só aceita um aparelho novo com o pareamento aberto.
 * 2. O celular manda os dados dele; o computador junta aos seus, como na importação de uma cópia, mantendo os daqui
 *    quando não dá para saber qual edição é a mais nova.
 * 3. O computador manda os dados já juntados; o celular junta aos seus. No fim os dois ficam iguais.
 *
 * Nada é apagado: a junção é a mesma da importação de cópias ([com.example.data.BackupMerge]).
 */
class SyncSession(
    private val store: SyncStateStore,
    private val name: String,
    private val library: SyncLibrary,
    private val clock: () -> Long = System::currentTimeMillis
) {
    /** O lado do celular: quem procura o computador e começa a conversa. */
    fun asClient(input: InputStream, output: OutputStream, prompt: SyncPrompt): SyncResult {
        var state = store.load()
        val hand = SyncHandshake.asClient(Frames(input, output), state.identity, name)
        val channel = hand.channel
        return guarded(channel) {
            val knowIt = state.trusts(hand.peerKey)
            channel.send(SecureChannel.TRUST, byteArrayOf(if (knowIt) 1 else 0))
            val knowsMe = channel.receive(SecureChannel.TRUST).flag()
            val pairing = !knowIt || !knowsMe
            if (pairing) state = pair(channel, hand, state, prompt)

            channel.sendJson(SecureChannel.DATA, library.exportJson())
            val counts = ByteBuffer.wrap(channel.receive(SecureChannel.RESULT).also { if (it.size != 8) throw SyncException("Resposta inválida do outro aparelho.") })
            val thereAdded = counts.int
            val thereUpdated = counts.int
            val theirs = payload(channel.receive(SecureChannel.DATA, BackupFormat.MAX_BACKUP_BYTES))
            val here = library.merge(theirs, preferIncoming = true)
            channel.send(SecureChannel.RESULT, counts(here))
            store.save(state.synced(hand.peerKey, clock()))
            SyncResult(hand.peerName, pairing, here, thereAdded, thereUpdated)
        }
    }

    /** O lado do computador. Com [allowPairing] falso, só fala com aparelhos já pareados. */
    fun asServer(input: InputStream, output: OutputStream, allowPairing: Boolean, prompt: SyncPrompt): SyncResult {
        var state = store.load()
        val hand = SyncHandshake.asServer(Frames(input, output), state.identity, name)
        val channel = hand.channel
        return guarded(channel) {
            val knowsMe = channel.receive(SecureChannel.TRUST).flag()
            val knowIt = state.trusts(hand.peerKey)
            if (!knowIt && !allowPairing) {
                throw SyncException("Este aparelho ainda não foi pareado com ${SyncState.cleanName(name)}. Lá, abra a sincronização e toque em Parear um celular novo.")
            }
            channel.send(SecureChannel.TRUST, byteArrayOf(if (knowIt) 1 else 0))
            val pairing = !knowIt || !knowsMe
            if (pairing) state = pair(channel, hand, state, prompt)

            val theirs = payload(channel.receive(SecureChannel.DATA, BackupFormat.MAX_BACKUP_BYTES))
            val here = library.merge(theirs, preferIncoming = false)
            channel.send(SecureChannel.RESULT, counts(here))
            channel.sendJson(SecureChannel.DATA, library.exportJson())
            val counts = ByteBuffer.wrap(channel.receive(SecureChannel.RESULT).also { if (it.size != 8) throw SyncException("Resposta inválida do outro aparelho.") })
            store.save(state.synced(hand.peerKey, clock()))
            SyncResult(hand.peerName, pairing, here, counts.int, counts.int)
        }
    }

    private fun pair(channel: SecureChannel, hand: Handshake, state: SyncState, prompt: SyncPrompt): SyncState {
        val ok = prompt.confirmPairing(hand.peerName, hand.code)
        channel.send(SecureChannel.PAIR, byteArrayOf(if (ok) 1 else 0))
        if (!ok) throw SyncException("Pareamento cancelado. Nenhum dado foi trocado.")
        if (!channel.receive(SecureChannel.PAIR).flag()) throw SyncException("O pareamento não foi confirmado no outro aparelho. Nenhum dado foi trocado.")
        val paired = state.withPeer(SyncPeer(hand.peerName, hand.peerKey, clock()))
        store.save(paired)
        return paired
    }

    /** Avisa o outro lado antes de desistir, para ele não ficar esperando. */
    private fun <T> guarded(channel: SecureChannel, block: () -> T): T = try {
        block()
    } catch (e: Exception) {
        val message = (e as? SyncException)?.message ?: "O outro aparelho não conseguiu terminar: ${e.message ?: e.javaClass.simpleName}"
        runCatching { channel.send(SecureChannel.ERROR, message) }
        throw if (e is SyncException) e else SyncException(e.message ?: "A sincronização falhou.", e)
    }

    private fun ByteArray.flag(): Boolean {
        if (size != 1 || this[0] !in 0..1) throw SyncException("Resposta inválida do outro aparelho.")
        return this[0] == 1.toByte()
    }

    private fun payload(bytes: ByteArray): BackupPayload {
        val payload = BackupFormat.fromJson(bytes.toString(Charsets.UTF_8)) ?: throw SyncException("O outro aparelho mandou dados que não são do EducLib.")
        BackupFormat.validate(payload)?.let { throw SyncException("Os dados do outro aparelho têm um problema: $it") }
        return payload
    }

    private fun counts(report: MergeReport) = ByteBuffer.allocate(8).putInt(report.added).putInt(report.updated).array()

    private fun SecureChannel.sendJson(type: Int, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        if (bytes.size > BackupFormat.MAX_BACKUP_BYTES) throw SyncException("Os dados passam de ${BackupFormat.MAX_BACKUP_BYTES / (1024 * 1024)} MB e não cabem numa sincronização.")
        send(type, bytes)
    }
}

/** Uma frase sobre o que mudou nos dois lados. [there] é como chamar o outro lado: "no celular", "no computador". */
fun SyncResult.summary(there: String): String {
    val mine = if (here.added == 0 && here.updated == 0) "aqui nada mudou" else "aqui, ${here.added} novos e ${here.updated} atualizados"
    val theirs = if (thereAdded == 0 && thereUpdated == 0) "$there nada mudou" else "$there, $thereAdded novos e $thereUpdated atualizados"
    val conflicts = here.conflicts.size.takeIf { it > 0 }?.let { " $it registros estavam diferentes nos dois lados sem como saber o mais novo; ficou a versão do computador." } ?: ""
    return "Sincronizado com $peerName: $mine; $theirs.$conflicts"
}
