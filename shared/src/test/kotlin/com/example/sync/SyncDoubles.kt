package com.example.sync

import com.example.data.BackupSnapshot
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Biblioteca em memória, com as mesmas obrigações do celular e do computador. [clock] é o relógio deste aparelho. */
internal class MemoryLibrary(var data: BackupSnapshot, val clock: () -> Long) : SyncLibrary {
    val bases = mutableMapOf<String, SyncBase>()
    val photos = mutableMapOf<SyncKey, ByteArray>()
    /** Fotos que uma pessoa tirou, como o banco do celular mostra: sem caminho de foto. */
    val removedPhotos = mutableSetOf<SyncKey>()
    val untouchable = mutableSetOf<SyncKey>()
    /** Chamado antes de cada gravação: simula alguém usando o app no meio da sincronização. */
    var beforeUpdate: (() -> Unit)? = null

    override fun read(peer: String) = SyncView(data, bases[peer] ?: SyncBase.EMPTY)

    override fun <T> update(peer: String, change: (SyncView) -> SyncWrite<T>): T {
        beforeUpdate?.let { beforeUpdate = null; it() }
        val before = data
        val write = change(read(peer))
        data = write.data
        bases.replaceAll { _, base -> base.renamed(before, data) }
        // Ida e volta pelo texto guardado, como nos aparelhos.
        write.base?.let { bases[peer] = SyncBase.decode(it.encode()) }
        val people = (data.books.map { SyncKey(SyncKind.BOOK, it.uid) } + data.borrowers.map { SyncKey(SyncKind.READER, it.uid) }).toSet()
        photos.keys.retainAll(people)
        return write.result
    }

    override fun photos(): Map<SyncKey, LocalPhoto> =
        photos.mapValues { LocalPhoto(photoHash(it.value)) } + removedPhotos.filter { it !in photos }.associateWith { LocalPhoto(null, removed = true) } +
            untouchable.associateWith { LocalPhoto(null, untouchable = true) }

    override fun readPhoto(key: SyncKey) = photos[key]

    override fun replacePhoto(key: SyncKey, expected: String?, bytes: ByteArray?): Boolean {
        if (data.records(key.kind).none { it.uid == key.uid } || photos[key]?.let(::photoHash) != expected) return false
        if (bytes == null) { photos -= key; removedPhotos += key } else { photos[key] = bytes; removedPhotos -= key }
        return true
    }
}

internal class MemoryState(var state: SyncState? = null) : SyncStateStore {
    override fun load() = state ?: SyncState.create().also { state = it }
    override fun save(state: SyncState) { this.state = state }
}

internal class Run(val phone: Result<SyncResult>, val computer: Result<SyncResult>)

/** Liga um celular e um computador por canos em memória e roda os dois lados ao mesmo tempo. */
internal fun connect(phone: (InputStream, OutputStream) -> SyncResult, computer: (InputStream, OutputStream) -> SyncResult): Run {
    val toComputer = PipedInputStream(1 shl 20)
    val fromPhone = PipedOutputStream(toComputer)
    val toPhone = PipedInputStream(1 shl 20)
    val fromComputer = PipedOutputStream(toPhone)
    val pool = Executors.newFixedThreadPool(2)
    try {
        val c = pool.submit(Callable { runCatching { computer(toComputer, fromComputer) }.also { fromComputer.close() } })
        val p = pool.submit(Callable { runCatching { phone(toPhone, fromPhone) }.also { fromPhone.close() } })
        return Run(p.get(30, TimeUnit.SECONDS), c.get(30, TimeUnit.SECONDS))
    } finally {
        pool.shutdownNow()
    }
}
