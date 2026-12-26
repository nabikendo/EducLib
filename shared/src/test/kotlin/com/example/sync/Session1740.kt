package com.example.sync

import com.example.data.BackupFormat
import com.example.data.BackupPayload
import com.example.data.MergeReport
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer

/**
 * A sessão das versões 17.4.1 (celular) e 1.9.0 (computador), copiada como foi publicada, para testar um aparelho que
 * ainda não atualizou conversando com a versão atual. A única mudança é deixar de fora o inventário, que ela não conhecia.
 * Não corrija nem atualize: ela existe para ficar igual à que está nos aparelhos.
 */
internal class Session1740(
    private val store: SyncStateStore,
    private val name: String,
    private val library: SyncLibrary,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Quantas fotos já passaram e quantas são. Chamado fora da thread principal. */
    private val onPhoto: (Int, Int) -> Unit = { _, _ -> }
) {
    /** O lado do celular: quem procura o computador e começa a conversa. */
    fun asClient(input: InputStream, output: OutputStream, prompt: SyncPrompt): SyncResult {
        var state = store.load()
        val hand = SyncHandshake.asClient(Frames(input, output), state.identity, name)
        val channel = hand.channel
        val peer = SyncIdentity.fingerprintOf(hand.peerKey)
        return guarded(channel) {
            val knowIt = state.trusts(hand.peerKey)
            channel.send(SecureChannel.TRUST, byteArrayOf(if (knowIt) 1 else 0))
            val knowsMe = channel.receive(SecureChannel.TRUST).flag()
            val pairing = !knowIt || !knowsMe
            if (pairing) state = pair(channel, hand, state, prompt)

            val mine = library.read(peer)
            channel.sendJson(SecureChannel.DATA, SyncExtras(mine.base.missingIn(mine.data), !mine.base.isEmpty).attachTo(json(mine.data, clock())))
            val there = channel.receive(SecureChannel.RESULT).counts()
            val text = channel.receive(SecureChannel.DATA, BackupFormat.MAX_BACKUP_BYTES).toString(Charsets.UTF_8)
            val theirs = payload(text)
            if (there.size == OLD_COUNTS) {
                val here = mergeOnly(peer, theirs, preferIncoming = true)
                channel.send(SecureChannel.RESULT, counts(here.added, here.updated))
                store.save(state.synced(hand.peerKey, clock()))
                return@guarded SyncResult(hand.peerName, pairing, here, there[0], there[1])
            }
            val extras = SyncExtras.readFrom(text) ?: throw SyncException("Resposta inválida do outro aparelho.")
            val allowed = mayRemove(peer, hand.peerName, extras.deleted, prompt)
            val sent = SyncBase.of(mine.data)
            val done = library.update(peer) { view ->
                val merge = SyncMerge.run(view, theirs, if (allowed) extras.deleted else emptySet(), ours = sent, preferIncoming = true, now = clock())
                SyncWrite(merge.data, SyncBase.agreed(theirs.toSnapshot(), merge.data, sent).withInventoryIf(false).keepingPhotos(view.base), merge)
            }
            channel.send(SecureChannel.RESULT, counts(done.report.added, done.report.updated, done.removed.size, done.kept.size))
            store.save(state.synced(hand.peerKey, clock()))
            result(hand, pairing, done, there, allowed) { SyncPhotos.asClient(channel, library, peer, onPhoto) }
        }
    }

    /** O lado do computador. Com [allowPairing] falso, só fala com aparelhos já pareados. */
    fun asServer(input: InputStream, output: OutputStream, allowPairing: Boolean, prompt: SyncPrompt): SyncResult {
        var state = store.load()
        val hand = SyncHandshake.asServer(Frames(input, output), state.identity, name)
        val channel = hand.channel
        val peer = SyncIdentity.fingerprintOf(hand.peerKey)
        return guarded(channel) {
            val knowsMe = channel.receive(SecureChannel.TRUST).flag()
            val knowIt = state.trusts(hand.peerKey)
            if (!knowIt && !allowPairing) {
                throw SyncException("Este aparelho ainda não foi pareado com ${SyncState.cleanName(name)}. Lá, abra a sincronização e toque em Parear um celular novo.")
            }
            channel.send(SecureChannel.TRUST, byteArrayOf(if (knowIt) 1 else 0))
            val pairing = !knowIt || !knowsMe
            if (pairing) state = pair(channel, hand, state, prompt)

            val text = channel.receive(SecureChannel.DATA, BackupFormat.MAX_BACKUP_BYTES).toString(Charsets.UTF_8)
            val theirs = payload(text)
            val extras = SyncExtras.readFrom(text)
            if (extras == null) {
                val here = mergeOnly(peer, theirs, preferIncoming = false)
                channel.send(SecureChannel.RESULT, counts(here.added, here.updated))
                channel.sendJson(SecureChannel.DATA, json(library.read(peer).data, clock()))
                val there = channel.receive(SecureChannel.RESULT).counts()
                store.save(state.synced(hand.peerKey, clock()))
                return@guarded SyncResult(hand.peerName, pairing, here, there[0], there[1])
            }
            val allowed = mayRemove(peer, hand.peerName, extras.deleted, prompt)
            val done = library.update(peer) { view ->
                // Um celular sem base não apagaria nada do que foi apagado aqui: o que ele tem volta, e a base começa agora.
                val ours = if (extras.hasBase) view.base else SyncBase.EMPTY
                val merge = SyncMerge.run(view, theirs, if (allowed) extras.deleted else emptySet(), ours, preferIncoming = false, now = clock())
                SyncWrite(merge.data, null, merge)
            }
            channel.send(SecureChannel.RESULT, counts(done.report.added, done.report.updated, done.removed.size, done.kept.size))
            val sent = library.read(peer).data
            channel.sendJson(SecureChannel.DATA, SyncExtras(done.toRemoveThere, true).attachTo(json(sent, clock())))
            val there = channel.receive(SecureChannel.RESULT).counts()
            if (there.size == OLD_COUNTS) throw SyncException("Resposta inválida do outro aparelho.")
            // Só agora se sabe que o celular gravou: antes disto, a base continua a da sincronização anterior.
            library.update(peer) { view -> SyncWrite(view.data, SyncBase.of(sent).withInventoryIf(false).keepingPhotos(view.base), Unit) }
            store.save(state.synced(hand.peerKey, clock()))
            result(hand, pairing, done, there, allowed) { SyncPhotos.asServer(channel, library, peer, onPhoto) }
        }
    }

    /** A junção da 17.3.0: soma os dois lados, sem exclusões e sem mexer na base. */
    private fun mergeOnly(peer: String, theirs: BackupPayload, preferIncoming: Boolean): MergeReport = library.update(peer) { view ->
        SyncMerge.join(view.data, theirs, preferIncoming, clock()).let { SyncWrite(it.snapshot, null, it.report) }
    }

    private fun mayRemove(peer: String, peerName: String, deleted: Set<SyncKey>, prompt: SyncPrompt): Boolean {
        val plan = library.read(peer).let { SyncDeletions.apply(it.data, it.base, deleted) }
        return !plan.isLarge || prompt.confirmRemoval(peerName, plan.removed.describe())
    }

    private fun result(hand: Handshake, pairing: Boolean, done: SyncMerge, there: List<Int>, allowed: Boolean, photos: () -> PhotoReport): SyncResult {
        // Os dados já estão gravados dos dois lados: um problema nas fotos não pode parecer que nada foi sincronizado.
        val moved = runCatching(photos)
        return SyncResult(
            hand.peerName, pairing, done.report, there[0], there[1], complete = true, removedHere = done.removed.size, thereRemoved = there[2],
            kept = done.kept.size + there[3], refusedRemoval = !allowed, photos = moved.getOrNull(),
            photoProblem = moved.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
        )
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

    private fun payload(text: String): BackupPayload {
        val payload = BackupFormat.fromJson(text) ?: throw SyncException("O outro aparelho mandou dados que não são do EducLib.")
        BackupFormat.validate(payload)?.let { throw SyncException("Os dados do outro aparelho têm um problema: $it") }
        // Caminhos de foto só valem no aparelho de origem; as fotos vão à parte.
        return payload.copy(
            inventory = null,
            books = payload.books?.map { it.copy(photoPath = null) },
            borrowers = payload.borrowers?.map { b -> b.copy(photoUri = b.photoUri?.takeIf { it.startsWith("avatar:") }) }
        )
    }

    /** Dois números na 17.3.0 (novos e atualizados); quatro na sincronização completa (e apagados e mantidos). */
    private fun counts(vararg n: Int): ByteArray = ByteBuffer.allocate(4 * n.size).apply { n.forEach { putInt(it) } }.array()

    private fun ByteArray.counts(): List<Int> {
        if (size != 4 * OLD_COUNTS && size != 4 * COUNTS) throw SyncException("Resposta inválida do outro aparelho.")
        return ByteBuffer.wrap(this).let { b -> List(size / 4) { b.int } }
    }

    private fun SecureChannel.sendJson(type: Int, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        if (bytes.size > BackupFormat.MAX_BACKUP_BYTES) throw SyncException("Os dados passam de ${BackupFormat.MAX_BACKUP_BYTES / (1024 * 1024)} MB e não cabem numa sincronização.")
        send(type, bytes)
    }

    private companion object {
        const val OLD_COUNTS = 2
        const val COUNTS = 4
    }

    /** Ela não conhecia o inventário: não o mandava, e o ignorava ao receber. */
    private fun json(data: com.example.data.BackupSnapshot, at: Long) =
        BackupFormat.toJson(data.copy(inventory = null), at).replace(",\"inventory\":null", "").also { check("inventory" !in it) }
}
