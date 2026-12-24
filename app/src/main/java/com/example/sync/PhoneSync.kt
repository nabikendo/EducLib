package com.example.sync

import android.os.Build
import com.example.data.BackupFormat
import com.example.data.BackupPayload
import com.example.data.LibraryRepository
import com.example.data.MergeReport
import kotlinx.coroutines.runBlocking

/**
 * A sincronização do lado do celular. As chamadas bloqueiam e devem rodar fora da thread principal
 * (o ViewModel usa Dispatchers.IO). A identidade e os computadores pareados ficam no banco cifrado.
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

    private val library = object : SyncLibrary {
        override fun exportJson(): String = runBlocking { BackupFormat.toJson(repository.createBackupSnapshot()) }
        override fun merge(payload: BackupPayload, preferIncoming: Boolean): MergeReport = runBlocking { repository.mergeBackup(payload, preferIncoming) }
    }

    fun search(): List<FoundComputer> = SyncNetwork.search()

    fun sync(host: String, port: Int, prompt: SyncPrompt): SyncResult =
        SyncNetwork.sync(host, port, SyncSession(state, deviceName(), library), prompt)

    fun computers(): List<SyncPeer> = state.load().peers

    fun forget(fingerprint: String) = state.save(state.load().withoutPeer(fingerprint))

    companion object {
        private const val KEY = "sync_state"

        fun deviceName(): String = SyncState.cleanName("Celular ${Build.MODEL ?: ""}".trim())
    }
}
