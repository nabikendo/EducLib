package com.example.sync

/** Como terminou a troca de fotos. [different] são as que mudaram nos dois lados: cada aparelho ficou com a sua. */
data class PhotoReport(val received: Int, val sent: Int, val removedHere: Int, val removedThere: Int, val different: Int, val failed: Int)

/**
 * As fotos, depois dos dados. O celular diz que fotos tem; o computador compara com as dele e com o que cada lado tinha
 * na última sincronização, e só viaja o que falta ou mudou:
 *
 * - só um lado tem foto: ela vai para o outro, a menos que o outro a tenha tirado e ela não tenha mudado desde então;
 * - a foto mudou só de um lado: vale a nova;
 * - são diferentes e não dá para saber qual vale: cada aparelho fica com a sua.
 */
internal object SyncPhotos {
    const val MAX_PHOTO = 12 * 1024 * 1024
    private const val MAX_LIST = 16 * 1024 * 1024

    /** Situação de uma foto em relação à base. */
    internal enum class State(val code: Char) {
        /** A mesma da última sincronização. */ SAME('='),
        /** Trocada ou posta desde a última. */ NEW('+'),
        /** Há foto, mas ela nunca foi comparada com o outro aparelho. */ UNKNOWN('?'),
        /** Havia na última e uma pessoa tirou. */ REMOVED('x'),
        /** Sem foto. */ NONE('-'),
        /** Não mexer. */ UNTOUCHABLE('!');

        val has get() = this == SAME || this == NEW || this == UNKNOWN
    }

    internal data class Item(val state: State, val hash: String?)

    internal fun state(photo: LocalPhoto, seen: String?): Item = when {
        photo.untouchable -> Item(State.UNTOUCHABLE, null)
        photo.hash == null -> Item(if (photo.removed && seen != null && seen != Seen.NO_PHOTO) State.REMOVED else State.NONE, null)
        seen == null -> Item(State.UNKNOWN, photo.hash)
        else -> Item(if (seen == photo.hash) State.SAME else State.NEW, photo.hash)
    }

    internal enum class Step(val code: Char) { TO_SERVER('>'), TO_CLIENT('<'), REMOVE_ON_CLIENT('c'), REMOVE_ON_SERVER('s'), DIFFERENT('d') }

    /** O que fazer com uma foto; null se já está certo. */
    internal fun decide(client: Item, server: Item): Step? {
        val c = client.state
        val s = server.state
        return when {
            c == State.UNTOUCHABLE || s == State.UNTOUCHABLE -> null
            c.has && s.has -> when {
                client.hash == server.hash -> null
                c == State.NEW && s == State.SAME -> Step.TO_SERVER
                s == State.NEW && c == State.SAME -> Step.TO_CLIENT
                // As duas iguais à última vez: já eram diferentes, e isso já foi dito.
                c == State.SAME && s == State.SAME -> null
                else -> Step.DIFFERENT
            }
            c.has -> if (s == State.REMOVED && c == State.SAME) Step.REMOVE_ON_CLIENT else Step.TO_SERVER
            s.has -> if (c == State.REMOVED && s == State.SAME) Step.REMOVE_ON_SERVER else Step.TO_CLIENT
            else -> null
        }
    }

    private fun mine(library: SyncLibrary, peer: String): Map<SyncKey, Item> {
        val base = library.read(peer).base
        return library.photos().mapValues { (key, photo) -> state(photo, base.records[key]?.photo) }.filterValues { it.state != State.NONE }
    }

    private val none = Item(State.NONE, null)

    fun asClient(channel: SecureChannel, library: SyncLibrary, peer: String, progress: (Int, Int) -> Unit): PhotoReport {
        val mine = mine(library, peer)
        channel.send(SecureChannel.PHOTOS, mine.entries.joinToString("\n") { (key, item) -> "${key.encode()} ${item.state.code}${item.hash.orEmpty()}" })
        val plan = channel.receive(SecureChannel.PHOTOS, MAX_LIST).toString(Charsets.UTF_8).lines().filter { it.isNotEmpty() }.map { line ->
            val key = SyncKey.decode(line.substring(1).substringBefore(' '))
            val step = Step.entries.firstOrNull { it.code == line[0] }
            if (key == null || step == null) throw SyncException("Resposta inválida do outro aparelho.")
            Triple(step, key, line.substringAfter(' ', ""))
        }
        fun of(step: Step) = plan.filter { it.first == step }
        val end = mine.mapValuesTo(HashMap()) { it.value.hash }
        val total = of(Step.TO_SERVER).size + of(Step.TO_CLIENT).size
        var done = 0
        of(Step.TO_SERVER).forEach { (_, key, _) -> send(channel, library, key, mine[key]?.hash); progress(++done, total) }
        var received = 0
        of(Step.TO_CLIENT).forEach { (_, key, hash) ->
            if (receive(channel, library, key, mine[key]?.hash, hash)) { received++; end[key] = hash }
            progress(++done, total)
        }
        var removed = 0
        of(Step.REMOVE_ON_CLIENT).forEach { (_, key, _) -> if (library.replacePhoto(key, mine[key]?.hash, null)) { removed++; end[key] = null } }
        channel.send(SecureChannel.RESULT, "$received $removed")
        val there = finalCounts(channel)
        val unsure = of(Step.TO_SERVER).unless(there.first) + of(Step.REMOVE_ON_SERVER).unless(there.second)
        finish(library, peer, mine, end, unsure.mapTo(HashSet()) { it.second })
        return PhotoReport(received, there.first, removed, there.second, of(Step.DIFFERENT).size, total - received - there.first)
    }

    fun asServer(channel: SecureChannel, library: SyncLibrary, peer: String, progress: (Int, Int) -> Unit): PhotoReport {
        val theirs = channel.receive(SecureChannel.PHOTOS, MAX_LIST).toString(Charsets.UTF_8).lines().filter { it.isNotEmpty() }.associate { line ->
            val key = SyncKey.decode(line.substringBefore(' '))
            val text = line.substringAfter(' ', "")
            val state = State.entries.firstOrNull { it.code == text.firstOrNull() }
            if (key == null || state == null) throw SyncException("Mensagem inválida do outro aparelho.")
            key to Item(state, text.drop(1).ifEmpty { null })
        }
        val mine = mine(library, peer)
        val known = library.read(peer).data.let { d -> (d.books.map { SyncKey(SyncKind.BOOK, it.uid) } + d.borrowers.map { SyncKey(SyncKind.READER, it.uid) }).toSet() }
        val plan = (mine.keys + theirs.keys).filter { it in known && SyncKey.isSafe(it.uid) }
            .mapNotNull { key -> decide(theirs[key] ?: none, mine[key] ?: none)?.let { key to it } }
        fun of(step: Step) = plan.filter { it.second == step }.map { it.first }
        channel.send(SecureChannel.PHOTOS, plan.joinToString("\n") { (key, step) -> "${step.code}${key.encode()} ${if (step == Step.TO_CLIENT) mine.getValue(key).hash else ""}" })
        val end = mine.mapValuesTo(HashMap()) { it.value.hash }
        val total = of(Step.TO_SERVER).size + of(Step.TO_CLIENT).size
        var done = 0
        var received = 0
        of(Step.TO_SERVER).forEach { key ->
            val hash = theirs.getValue(key).hash.orEmpty()
            if (receive(channel, library, key, mine[key]?.hash, hash)) { received++; end[key] = hash }
            progress(++done, total)
        }
        of(Step.TO_CLIENT).forEach { key -> send(channel, library, key, mine[key]?.hash); progress(++done, total) }
        val there = finalCounts(channel)
        var removed = 0
        of(Step.REMOVE_ON_SERVER).forEach { key -> if (library.replacePhoto(key, mine[key]?.hash, null)) { removed++; end[key] = null } }
        channel.send(SecureChannel.RESULT, "$received $removed")
        finish(library, peer, mine, end, (of(Step.TO_CLIENT).unless(there.first) + of(Step.REMOVE_ON_CLIENT).unless(there.second)).toSet())
        return PhotoReport(received, there.first, removed, there.second, of(Step.DIFFERENT).size, total - received - there.first)
    }

    /** Se o outro lado não aplicou todas, não se sabe quais faltaram: a base delas fica como estava, e a próxima vez tenta de novo. */
    private fun <T> List<T>.unless(applied: Int): List<T> = if (applied == size) emptyList() else this

    /** Vazio quer dizer que a foto sumiu ou mudou no meio do caminho; ela vai na próxima. */
    private fun send(channel: SecureChannel, library: SyncLibrary, key: SyncKey, hash: String?) {
        val bytes = library.readPhoto(key)?.takeIf { it.size <= MAX_PHOTO && photoHash(it) == hash }
        channel.send(SecureChannel.PHOTO, bytes ?: ByteArray(0))
    }

    private fun receive(channel: SecureChannel, library: SyncLibrary, key: SyncKey, expected: String?, hash: String): Boolean {
        val bytes = channel.receive(SecureChannel.PHOTO, MAX_PHOTO)
        return bytes.isNotEmpty() && photoHash(bytes) == hash && library.replacePhoto(key, expected, bytes)
    }

    private fun finalCounts(channel: SecureChannel): Pair<Int, Int> {
        val parts = channel.receive(SecureChannel.RESULT).toString(Charsets.UTF_8).split(' ').map { it.toIntOrNull() ?: -1 }
        if (parts.size != 2 || parts.any { it < 0 }) throw SyncException("Resposta inválida do outro aparelho.")
        return parts[0] to parts[1]
    }

    /** Grava na base a foto que cada registro tem agora. O que não se pôde ler fica como estava. */
    private fun finish(library: SyncLibrary, peer: String, mine: Map<SyncKey, Item>, end: Map<SyncKey, String?>, unsure: Set<SyncKey>) = library.update(peer) { view ->
        val all = view.base.records.keys
            .filter { (it.kind == SyncKind.BOOK || it.kind == SyncKind.READER) && it !in unsure && mine[it]?.state != State.UNTOUCHABLE }
            .associateWith { end[it] }
        SyncWrite(view.data, view.base.withPhotos(all), Unit)
    }
}
