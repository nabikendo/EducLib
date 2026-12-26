package com.example.sync

import android.os.Build
import com.example.data.BackupSnapshot
import com.example.data.LibraryRepository
import com.example.data.PhotoVault
import java.io.File
import kotlinx.coroutines.runBlocking

/**
 * A sincronização do lado do celular. As chamadas bloqueiam e devem rodar fora da thread principal
 * (o ViewModel usa Dispatchers.IO). A identidade, os computadores pareados e a base com cada um ficam no banco cifrado.
 */
class PhoneSync(private val repository: LibraryRepository) {
    val state: SyncStateStore = object : SyncStateStore {
        override fun load(): SyncState = synchronized(this) {
            runBlocking { repository.privateSetting(KEY) }?.let(SyncState::decode) ?: SyncState.create().also(::save)
        }

        override fun save(state: SyncState) = synchronized(this) {
            runBlocking { repository.setPrivateSetting(KEY, state.encode()) }
        }
    }

    fun search(): List<FoundComputer> = SyncNetwork.search()

    /** [filesDir] é a pasta privada do app, onde as fotos ficam; [vault] cifra e abre as dos leitores. */
    fun sync(filesDir: File, vault: PhotoVault, host: String, port: Int, prompt: SyncPrompt, onPhoto: (Int, Int) -> Unit = { _, _ -> }): SyncResult =
        SyncNetwork.sync(host, port, SyncSession(state, deviceName(), PhoneLibrary(repository, filesDir, vault), onPhoto = onPhoto), prompt)

    fun computers(): List<SyncPeer> = state.load().peers

    fun forget(fingerprint: String) {
        state.save(state.load().withoutPeer(fingerprint))
        runBlocking { repository.forgetSyncBase(fingerprint) }
    }

    companion object {
        private const val KEY = "sync_state"

        fun deviceName(): String = SyncState.cleanName("Celular ${Build.MODEL ?: ""}".trim())
    }
}

/** Os dados e as fotos deste celular, vistos pela sincronização. */
class PhoneLibrary(private val repository: LibraryRepository, private val filesDir: File, private val vault: PhotoVault) : SyncLibrary {
    override fun read(peer: String): SyncView = runBlocking { repository.syncView(peer) }

    override fun <T> update(peer: String, change: (SyncView) -> SyncWrite<T>): T = runBlocking {
        val before = repository.createBackupSnapshot().photoPaths().values
        repository.syncUpdate(peer, change).also { discard(before.filterNotNull()) }
    }

    override fun photos(): Map<SyncKey, LocalPhoto> = paths().mapValues { (_, path) ->
        when {
            // O caminho fica no mesmo banco dos dados: vazio (ou um avatar) quer dizer que a foto não existe ou foi tirada.
            path.isNullOrBlank() || path.startsWith("avatar:") -> LocalPhoto(null, removed = true)
            path.startsWith("http", ignoreCase = true) || path.startsWith("content://", ignoreCase = true) -> LocalPhoto(null, untouchable = true)
            // Há caminho e o arquivo sumiu: aceita a foto do computador e não pede para apagar a de lá.
            else -> LocalPhoto(bytesAt(path)?.let(::photoHash))
        }
    }

    override fun readPhoto(key: SyncKey): ByteArray? = paths()[key]?.let(::bytesAt)

    override fun replacePhoto(key: SyncKey, expected: String?, bytes: ByteArray?): Boolean {
        val paths = paths()
        if (key !in paths) return false
        val old = paths[key]
        if (old?.let(::bytesAt)?.let(::photoHash) != expected) return false
        val file = bytes?.let {
            val (folder, prefix) = if (key.kind == SyncKind.BOOK) "book_photos" to "book" else "reader_photos" to "reader"
            File(File(filesDir, folder).apply { mkdirs() }, "${prefix}_${System.nanoTime()}.jpg").apply { if (key.kind == SyncKind.READER) vault.save(this, it) else writeBytes(it) }
        }
        val replaced = runBlocking { repository.replacePhotoPath(key, old, file?.absolutePath) }
        if (!replaced) file?.delete() else discard(listOfNotNull(old))
        return replaced
    }

    private fun paths() = runBlocking { repository.createBackupSnapshot() }.photoPaths()

    private fun BackupSnapshot.photoPaths(): Map<SyncKey, String?> =
        books.associate { SyncKey(SyncKind.BOOK, it.uid) to it.photoPath } + borrowers.associate { SyncKey(SyncKind.READER, it.uid) to it.photoUri }

    private fun fileOf(path: String) = File(path.removePrefix("file://"))

    /** Só arquivos da pasta do app: um caminho estranho nunca é lido para mandar a outro aparelho. */
    private fun bytesAt(path: String): ByteArray? = fileOf(path).takeIf { it.isMine() }?.let(vault::read)

    private fun File.isMine() = runCatching { canonicalPath.startsWith(filesDir.canonicalPath + File.separator) }.getOrDefault(false)

    /** Apaga as fotos que ninguém mais usa. Só mexe na pasta do app. */
    private fun discard(paths: List<String>) {
        if (paths.isEmpty()) return
        val used = runBlocking { repository.photoPathsInUse() }
        paths.filter { it !in used }.map(::fileOf).filter { it.isMine() }.forEach { it.delete() }
    }
}
