package com.example.sync

import com.example.data.BackupFormat
import com.example.data.BackupPayload
import com.example.data.MergeReport
import com.example.tools.InventoryChange
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer

/** Onde cada aparelho guarda a identidade e os pareados (sempre cifrado). */
interface SyncStateStore {
    /** Cria uma identidade nova se ainda não houver. */
    fun load(): SyncState
    fun save(state: SyncState)
}

/** Pergunta à pessoa se o código desta tela é igual ao do outro aparelho. Pode esperar a resposta. */
fun interface SyncPrompt {
    fun confirmPairing(peerName: String, code: String): Boolean

    /**
     * O outro aparelho apagou muita coisa de uma vez ([what], por exemplo "120 leitores e 3 livros"). Apagar aqui também?
     * Sem resposta, vale não: os registros ficam.
     */
    fun confirmRemoval(peerName: String, what: String): Boolean = false
}

/** O inventário do acervo no fim de uma sincronização. */
enum class InventorySync {
    /** Nenhum dos dois tem inventário. */
    NONE,
    SHARED,
    /** Há um diferente em andamento em cada aparelho: cada um ficou com o seu. */
    DIFFERENT,
    /** Há um aqui, mas o outro aparelho é de uma versão que não o recebe. */
    OLD_PEER
}

/**
 * Como terminou uma sincronização. [here] é o que mudou neste aparelho; os campos `there` são do outro.
 * [complete] é falso quando o outro aparelho tem a versão 17.3.0 ou anterior: só os dados novos e editados passaram.
 */
data class SyncResult(
    val peerName: String, val newlyPaired: Boolean, val here: MergeReport, val thereAdded: Int, val thereUpdated: Int,
    val complete: Boolean = false,
    val removedHere: Int = 0, val thereRemoved: Int = 0,
    /** Apagados em um lado, mas mudados ou em uso no outro: continuam nos dois. */
    val kept: Int = 0,
    /** A pessoa não quis apagar aqui o que o outro aparelho apagou. */
    val refusedRemoval: Boolean = false,
    /** null se as fotos não chegaram a ser trocadas; aí [photoProblem] diz por quê. */
    val photos: PhotoReport? = null, val photoProblem: String? = null,
    val inventory: InventorySync = InventorySync.NONE
)

/**
 * A troca de dados, depois do aperto de mão:
 *
 * 1. Cada lado diz se já conhece o outro. Se algum não conhece, as duas telas mostram o código e as duas pessoas
 *    (ou a mesma pessoa nos dois aparelhos) confirmam. O computador só aceita um aparelho novo com o pareamento aberto.
 * 2. O celular manda os dados dele e a lista do que foi apagado nele desde a última vez ([SyncExtras]). O computador
 *    aplica as exclusões, pelas regras de [SyncDeletions], e junta o resto como na importação de uma cópia, mantendo
 *    os daqui quando não dá para saber qual edição é a mais nova.
 * 3. O computador manda os dados já juntados e o que foi apagado nele; o celular faz o mesmo. No fim os dois ficam iguais,
 *    e cada um guarda a base ([SyncBase]) para reconhecer as exclusões da próxima vez.
 *    O inventário vai junto: duas pessoas podem conferir estantes diferentes, uma em cada aparelho.
 * 4. Por último, as fotos ([SyncPhotos]). Se elas falharem, os dados já estão gravados e as fotos continuam na próxima.
 *
 * Quando o outro aparelho tem a versão 17.3.0, faltam os extras: nada é apagado e as fotos não vão, como era nela.
 */
class SyncSession(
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
            channel.sendJson(SecureChannel.DATA, SyncExtras(mine.base.missingIn(mine.data), !mine.base.isEmpty, mine.base.inventory != null).attachTo(BackupFormat.toJson(mine.data, clock())))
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
            // Ele já juntou o que este celular mandou: daqui, só falta o que mudou enquanto ele respondia.
            val sent = SyncBase.of(mine.data)
            val counting = extras.inventoryIn(theirs)
            val counted = if (counting == true) theirs else theirs.copy(inventory = null)
            val done = library.update(peer) { view ->
                val merge = SyncMerge.run(view, counted, if (allowed) extras.deleted else emptySet(), sent.withInventoryIf(counting == true), preferIncoming = true, now = clock())
                val agreed = SyncBase.agreed(counted.toSnapshot(), merge.data, sent).withInventoryIf(counting == true && merge.report.inventory != InventoryChange.DIFFERENT)
                SyncWrite(merge.data, agreed.keepingPhotos(view.base), merge)
            }
            channel.send(SecureChannel.RESULT, counts(done.report.added, done.report.updated, done.removed.size, done.kept.size))
            store.save(state.synced(hand.peerKey, clock()))
            result(hand, pairing, done, there, allowed, counting) { SyncPhotos.asClient(channel, library, peer, onPhoto) }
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
                channel.sendJson(SecureChannel.DATA, BackupFormat.toJson(library.read(peer).data, clock()))
                val there = channel.receive(SecureChannel.RESULT).counts()
                store.save(state.synced(hand.peerKey, clock()))
                return@guarded SyncResult(hand.peerName, pairing, here, there[0], there[1])
            }
            val allowed = mayRemove(peer, hand.peerName, extras.deleted, prompt)
            val counting = extras.inventoryIn(theirs)
            val counted = if (counting == null) theirs.copy(inventory = null) else theirs
            val done = library.update(peer) { view ->
                // Um celular sem base não apagaria nada do que foi apagado aqui: o que ele tem volta, e a base começa agora.
                val ours = (if (extras.hasBase) view.base else SyncBase.EMPTY).withInventoryIf(counting == true)
                val merge = SyncMerge.run(view, counted, if (allowed) extras.deleted else emptySet(), ours, preferIncoming = false, now = clock())
                SyncWrite(merge.data, null, merge)
            }
            channel.send(SecureChannel.RESULT, counts(done.report.added, done.report.updated, done.removed.size, done.kept.size))
            val shared = counting != null && done.report.inventory != InventoryChange.DIFFERENT
            val sent = library.read(peer).data
            channel.sendJson(SecureChannel.DATA, SyncExtras(done.toRemoveThere, true, shared).attachTo(BackupFormat.toJson(sent, clock())))
            val there = channel.receive(SecureChannel.RESULT).counts()
            if (there.size == OLD_COUNTS) throw SyncException("Resposta inválida do outro aparelho.")
            // Só agora se sabe que o celular gravou: antes disto, a base continua a da sincronização anterior.
            library.update(peer) { view -> SyncWrite(view.data, SyncBase.of(sent).withInventoryIf(shared).keepingPhotos(view.base), Unit) }
            store.save(state.synced(hand.peerKey, clock()))
            result(hand, pairing, done, there, allowed, counting?.let { shared }) { SyncPhotos.asServer(channel, library, peer, onPhoto) }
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

    private fun result(hand: Handshake, pairing: Boolean, done: SyncMerge, there: List<Int>, allowed: Boolean, shared: Boolean?, photos: () -> PhotoReport): SyncResult {
        // Os dados já estão gravados dos dois lados: um problema nas fotos não pode parecer que nada foi sincronizado.
        val moved = runCatching(photos)
        return SyncResult(
            hand.peerName, pairing, done.report, there[0], there[1], complete = true, removedHere = done.removed.size, thereRemoved = there[2],
            kept = done.kept.size + there[3], refusedRemoval = !allowed, photos = moved.getOrNull(),
            photoProblem = moved.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName },
            inventory = when {
                shared == false || done.report.inventory == InventoryChange.DIFFERENT -> InventorySync.DIFFERENT
                done.data.inventory == null -> InventorySync.NONE
                shared == null -> InventorySync.OLD_PEER
                else -> InventorySync.SHARED
            }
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

    /** Um inventário que este aparelho não sabe ler (de uma versão mais nova) não pode passar por "foi descartado". */
    private fun SyncExtras.inventoryIn(data: BackupPayload): Boolean? = inventory.takeIf { data.inventory == null || data.inventoryState() != null }

    private fun ByteArray.flag(): Boolean {
        if (size != 1 || this[0] !in 0..1) throw SyncException("Resposta inválida do outro aparelho.")
        return this[0] == 1.toByte()
    }

    private fun payload(text: String): BackupPayload {
        val payload = BackupFormat.fromJson(text) ?: throw SyncException("O outro aparelho mandou dados que não são do EducLib.")
        BackupFormat.validate(payload)?.let { throw SyncException("Os dados do outro aparelho têm um problema: $it") }
        // Caminhos de foto só valem no aparelho de origem; as fotos vão à parte.
        return payload.copy(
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
}

private fun changes(added: Int, updated: Int, removed: Int): String? = listOfNotNull(
    "$added novos".takeIf { added > 0 || updated > 0 }, "$updated atualizados".takeIf { added > 0 || updated > 0 }, "$removed apagados".takeIf { removed > 0 }
).takeIf { it.isNotEmpty() }?.let { parts -> if (parts.size < 2) parts.single() else parts.dropLast(1).joinToString() + " e " + parts.last() }

/** Umas poucas frases sobre o que mudou nos dois lados. [there] é como chamar o outro lado: "no celular", "no computador". */
fun SyncResult.summary(there: String): String = buildList {
    val mine = changes(here.added, here.updated, removedHere)?.let { "aqui, $it" } ?: "aqui nada mudou"
    val theirs = changes(thereAdded, thereUpdated, thereRemoved)?.let { "$there, $it" } ?: "$there nada mudou"
    add("Sincronizado com $peerName: $mine; $theirs.")
    if (here.conflicts.isNotEmpty()) add("${here.conflicts.size} registros estavam diferentes nos dois lados sem como saber o mais novo; ficou a versão do computador.")
    if (kept > 0) add(if (kept == 1) "1 registro apagado em um lado tinha mudado ou estava em uso no outro e foi mantido." else "$kept registros apagados em um lado tinham mudado ou estavam em uso no outro e foram mantidos.")
    when (inventory) {
        InventorySync.NONE -> Unit
        InventorySync.SHARED -> add("O inventário está igual nos dois.")
        InventorySync.DIFFERENT -> add("Há um inventário diferente em cada aparelho; cada um continua com o seu.")
        InventorySync.OLD_PEER -> add("O inventário só passa quando os dois aparelhos têm a versão nova do EducLib. Atualize o outro.")
    }
    if (refusedRemoval) add("O que foi apagado $there continua aqui e volta para lá.")
    if (!complete) add("Fotos e exclusões só passam quando os dois aparelhos têm a versão nova do EducLib. Atualize o outro.")
    photos?.run {
        if (received + sent > 0) add("Fotos: $received recebidas e $sent enviadas.")
        if (removedHere + removedThere > 0) add("Fotos tiradas: ${removedHere + removedThere}.")
        if (different > 0) add("$different fotos são diferentes nos dois lados; cada aparelho ficou com a sua.")
        if (failed > 0) add("$failed fotos não passaram e vão na próxima vez.")
    }
    photoProblem?.let { add("Os dados foram sincronizados, mas as fotos não terminaram: $it Sincronize de novo para continuar.") }
}.joinToString(" ")
