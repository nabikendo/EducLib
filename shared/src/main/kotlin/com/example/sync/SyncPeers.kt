package com.example.sync

/** Um aparelho pareado: o nome que ele informou e a chave pública dele. */
data class SyncPeer(val name: String, val publicKey: ByteArray, val pairedAt: Long, val lastSyncAt: Long? = null) {
    val fingerprint: String get() = SyncIdentity.fingerprintOf(publicKey)

    override fun equals(other: Any?) = other is SyncPeer && name == other.name && publicKey.contentEquals(other.publicKey) &&
        pairedAt == other.pairedAt && lastSyncAt == other.lastSyncAt

    override fun hashCode() = publicKey.contentHashCode()
}

/**
 * O que cada aparelho guarda da sincronização: a própria identidade e os aparelhos pareados.
 * Fica junto com os dados cifrados, nunca em texto.
 */
data class SyncState(val identity: SyncIdentity, val peers: List<SyncPeer> = emptyList()) {
    fun trusts(publicKey: ByteArray) = peers.any { it.publicKey.contentEquals(publicKey) }

    /** Pareia de novo quem já estava pareado: o nome pode ter mudado. */
    fun withPeer(peer: SyncPeer) = copy(peers = peers.filterNot { it.publicKey.contentEquals(peer.publicKey) } + peer)

    fun withoutPeer(fingerprint: String) = copy(peers = peers.filterNot { it.fingerprint == fingerprint })

    fun synced(publicKey: ByteArray, at: Long) = copy(peers = peers.map { if (it.publicKey.contentEquals(publicKey)) it.copy(lastSyncAt = at) else it })

    /** Uma linha por item: a identidade e depois um aparelho por linha. O nome vai em hexadecimal. */
    fun encode(): String = buildString {
        append("educlib-sync 1\n")
        append(identity.encode()).append('\n')
        peers.forEach { append(hex(it.name.toByteArray(Charsets.UTF_8))).append(' ').append(hex(it.publicKey)).append(' ').append(it.pairedAt).append(' ').append(it.lastSyncAt ?: -1).append('\n') }
    }

    companion object {
        fun create() = SyncState(SyncIdentity.create())

        fun decode(text: String): SyncState {
            val lines = text.lines().filter { it.isNotBlank() }
            require(lines.firstOrNull() == "educlib-sync 1" && lines.size >= 2) { "Dados de sincronização inválidos." }
            val peers = lines.drop(2).map { line ->
                val p = line.split(' ')
                require(p.size == 4) { "Dados de sincronização inválidos." }
                val key = unhex(p[1])
                readPublicKey(key)
                SyncPeer(unhex(p[0]).toString(Charsets.UTF_8), key, p[2].toLong(), p[3].toLong().takeIf { it >= 0 })
            }
            return SyncState(SyncIdentity.decode(lines[1]), peers)
        }

        /** Nome que aparece no outro aparelho: sem quebras de linha nem caracteres de controle, e curto. */
        fun cleanName(name: String): String =
            name.filter { !it.isISOControl() }.trim().take(MAX_NAME).ifBlank { "Aparelho sem nome" }

        const val MAX_NAME = 60
    }
}
