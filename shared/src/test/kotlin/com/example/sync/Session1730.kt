package com.example.sync

import com.example.data.BackupFormat
import com.example.data.BackupPayload
import com.example.data.MergeReport
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer

internal interface Library1730 {
    fun exportJson(): String
    fun merge(payload: BackupPayload, preferIncoming: Boolean): MergeReport
}

/**
 * A sessão da versão 17.3.0, copiada como foi publicada, para testar um aparelho que ainda não atualizou conversando
 * com a versão atual. Não corrija nem atualize: ela existe para ficar igual à que está nos celulares.
 */
internal class Session1730(
    private val store: SyncStateStore,
    private val name: String,
    private val library: Library1730,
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
